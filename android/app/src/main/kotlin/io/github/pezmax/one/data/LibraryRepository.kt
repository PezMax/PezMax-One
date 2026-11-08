package io.github.pezmax.one.data

import io.github.pezmax.one.core.cache.CacheAction
import io.github.pezmax.one.core.cache.CacheEntry
import io.github.pezmax.one.core.cache.LocalCacheState
import io.github.pezmax.one.core.cache.StateResponse
import io.github.pezmax.one.core.cache.decideCacheAction
import io.github.pezmax.one.core.cache.encodeCache
import io.github.pezmax.one.core.cache.loadCache
import io.github.pezmax.one.core.cache.normalizeServerKey
import io.github.pezmax.one.core.json.arrayOrNull
import io.github.pezmax.one.core.json.objectOrNull
import io.github.pezmax.one.core.model.BookmarkPayload
import io.github.pezmax.one.core.model.EbookPayload
import io.github.pezmax.one.core.model.FilePayload
import io.github.pezmax.one.core.model.RankEntry
import io.github.pezmax.one.core.model.SubjectCount
import io.github.pezmax.one.core.model.toEbookPayload
import io.github.pezmax.one.core.model.toFilePayload
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.net.Endpoints
import io.github.pezmax.one.core.net.PageQuery
import io.github.pezmax.one.core.net.PezMaxClient
import io.github.pezmax.one.core.net.normalizePageQuery
import io.github.pezmax.one.core.tree.FileTree
import io.github.pezmax.one.core.tree.TreeNode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

data class FilePage(val rows: List<FilePayload>, val total: Int)

data class TreeLoad(
    val nodes: List<TreeNode>,
    /** 用的是本地旧缓存（503 / 断网时继续显示）。 */
    val fromCache: Boolean = false,
    val error: ApiResult? = null,
)

/**
 * 资料 / 电子书 / 书签的读接口。树的哈希缓存落在 `cacheDir/pezmax`，
 * `unchanged=true` 沿用本地，换了服务器地址自然未命中（键里带 serverUrl）。
 */
class LibraryRepository(
    private val client: PezMaxClient,
    private val localStore: LocalStore,
) {
    suspend fun fileDetail(fileId: Long): FilePayload? {
        val result = client.get(Endpoints.fileDetail(fileId))
        return result.dataObjectOrNull()?.toFilePayload()
    }

    suspend fun loadTree(forceRefresh: Boolean = false): TreeLoad {
        val cached = loadCache(localStore.readJson(localStore.treeCacheFile)?.toString())
            ?.takeIf { normalizeServerKey(it.serverUrl) == normalizeServerKey(client.baseUrl()) }
        val cachedPayload = cached?.payload as? JsonArray
        val hash = if (forceRefresh) null else cached?.hash
        val result = client.get(Endpoints.FILE_TREE, mapOf("hash" to hash))
        return when (result) {
            is ApiResult.State -> {
                val previous = LocalCacheState(hash = cached?.hash.orEmpty(), usable = cachedPayload != null)
                val response = StateResponse(
                    success = true,
                    unchanged = result.unchanged,
                    hash = result.hash,
                    data = result.data,
                )
                when (val action = decideCacheAction(previous, response)) {
                    is CacheAction.Store -> {
                        val payload = action.payload as? JsonArray
                        if (payload == null) {
                            loadTreeFresh()
                        } else {
                            writeTreeCache(action.hash, payload)
                            TreeLoad(FileTree.parse(payload))
                        }
                    }
                    is CacheAction.Keep -> TreeLoad(FileTree.parse(cachedPayload), fromCache = true)
                    CacheAction.Refetch -> loadTreeFresh()
                }
            }
            is ApiResult.Success -> {
                val payload = result.data as? JsonArray ?: JsonArray(emptyList())
                writeTreeCache("", payload)
                TreeLoad(FileTree.parse(payload))
            }
            is ApiResult.ListSuccess -> TreeLoad(FileTree.parse(JsonArray(result.rows)))
            is ApiResult.TransportError, is ApiResult.BusinessError -> TreeLoad(
                nodes = FileTree.parse(cachedPayload),
                fromCache = cachedPayload != null,
                error = result,
            )
            is ApiResult.SessionExpired -> TreeLoad(emptyList(), error = result)
            is ApiResult.Stream -> TreeLoad(emptyList())
        }
    }

    private suspend fun loadTreeFresh(): TreeLoad = loadTree(forceRefresh = true)

    private fun writeTreeCache(hash: String, payload: JsonArray) {
        localStore.writeJson(
            localStore.treeCacheFile,
            io.github.pezmax.one.core.json.parseJsonOrNull(
                encodeCache(CacheEntry(serverUrl = client.baseUrl(), resource = "tree", hash = hash, payload = payload)),
            ) ?: return,
        )
    }

    suspend fun listFiles(query: Map<String, String?>): FilePage? {
        val page = normalizePageQuery(query)
        val merged = query + mapOf("pageNum" to page.page.toString(), "pageSize" to page.pageSize.toString())
        return when (val result = client.get(Endpoints.FILE_LIST, merged)) {
            is ApiResult.ListSuccess -> FilePage(result.rows.mapNotNull { (it as? JsonObject)?.toFilePayload() }, result.total)
            is ApiResult.Success -> {
                val rows = (result.data as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toFilePayload() }
                rows?.let { FilePage(it, it.size) }
            }
            else -> null
        }
    }

    suspend fun search(keyword: String): List<FilePayload> {
        if (keyword.isBlank()) return emptyList()
        val result = client.get(Endpoints.FILE_SEARCH, mapOf("keyword" to keyword))
        return (result.dataArrayOrNull()?.mapNotNull { (it as? JsonObject)?.toFilePayload() }) ?: emptyList()
    }

    suspend fun subjects(): List<SubjectCount> =
        (client.get(Endpoints.FILE_SUBJECTS).dataArrayOrNull() ?: JsonArray(emptyList()))
            .mapNotNull { (it as? JsonObject)?.let(SubjectCount::fromJson) }

    suspend fun ebooks(keyword: String? = null, subject: String? = null): List<EbookPayload> =
        when (val result = client.get(Endpoints.EBOOK_LIST, mapOf("keyword" to keyword, "subject" to subject))) {
            is ApiResult.ListSuccess -> result.rows.mapNotNull { (it as? JsonObject)?.toEbookPayload() }
            is ApiResult.Success -> result.dataArrayOrNull()?.mapNotNull { (it as? JsonObject)?.toEbookPayload() } ?: emptyList()
            else -> emptyList()
        }

    suspend fun bookmarks(keyword: String? = null): List<BookmarkPayload> =
        when (val result = client.get(Endpoints.BOOKMARK_LIST, mapOf("keyword" to keyword))) {
            is ApiResult.ListSuccess -> result.rows.mapNotNull { (it as? JsonObject)?.let(BookmarkPayload::fromJson) }
            else -> emptyList()
        }

    suspend fun rank(): List<RankEntry> {
        val cached = localStore.readJson(localStore.rankCacheFile)
        val result = client.get(Endpoints.RANK, mapOf("hash" to cached?.stringOrNull("hash")))
        return when (result) {
            is ApiResult.State -> {
                if (result.unchanged) {
                    (cached?.get("payload") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(RankEntry::fromJson) }
                        ?: emptyList()
                } else {
                    val payload = result.data as? JsonArray ?: JsonArray(emptyList())
                    localStore.writeJson(
                        localStore.rankCacheFile,
                        io.github.pezmax.one.core.json.parseJsonOrNull(
                            encodeCache(CacheEntry(client.baseUrl(), "rank", result.hash, payload)),
                        ) ?: JsonObject(emptyMap()),
                    )
                    payload.mapNotNull { (it as? JsonObject)?.let(RankEntry::fromJson) }
                }
            }
            is ApiResult.Success -> result.dataArrayOrNull()?.mapNotNull { (it as? JsonObject)?.let(RankEntry::fromJson) } ?: emptyList()
            else -> (cached?.get("payload") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(RankEntry::fromJson) } ?: emptyList()
        }
    }

    /** 电子书 / 资料的收藏状态；匿名恒 false。 */
    suspend fun favoriteStatus(kind: String, id: Long): Boolean {
        val path = when (kind) {
            "ebook" -> Endpoints.EBOOK_FAVORITE
            else -> Endpoints.favoriteStatus(id)
        }
        val result = if (kind == "ebook") client.get(path, mapOf("ebookId" to id.toString())) else client.get(path)
        val obj = result.dataObjectOrNull() ?: return false
        return obj["favorited"]?.let { it !is JsonNull && it.toString() == "true" } ?: false
    }

    suspend fun toggleFavorite(kind: String, id: Long, userId: Long, favorite: Boolean): ApiResult {
        val body = favoriteBody(kind, id, userId)
        return if (favorite) {
            when (kind) {
                "ebook" -> client.post(Endpoints.EBOOK_FAVORITE, body)
                else -> client.post(Endpoints.FAVORITE, body)
            }
        } else {
            when (kind) {
                "ebook" -> client.delete("/datum/ebook/favorite/$id")
                else -> client.delete("/datum/desktop/favorite/$userId/$id")
            }
        }
    }

    suspend fun myFavoriteFiles(userId: Long): List<FilePayload> =
        pagedRows(Endpoints.myFileFavorites(userId)).mapNotNull { (it as? JsonObject)?.toFilePayload() }

    suspend fun myDownloadRows(userId: Long): List<FilePayload> =
        pagedRows(Endpoints.myDownloads(userId)).mapNotNull { (it as? JsonObject)?.toFilePayload() }

    suspend fun myUploads(userId: Long): FilePage? = listFiles(mapOf("userId" to userId.toString(), "pageSize" to "100"))

    private suspend fun pagedRows(path: String): List<JsonElement> {
        val all = mutableListOf<JsonElement>()
        var page = 1
        while (page <= 50) {
            val result = client.get(path, mapOf("pageNum" to page.toString(), "pageSize" to PageQuery.MAX_PAGE_SIZE.toString()))
            val rows = (result as? ApiResult.ListSuccess)?.rows ?: break
            all += rows
            // 上游 total 与 rows 口径不一致（我的下载），分页只看 rows 条数。
            if (rows.size < PageQuery.MAX_PAGE_SIZE) break
            page++
        }
        return all
    }

    private fun favoriteBody(kind: String, id: Long, userId: Long): JsonObject = buildJsonObject {
        put("userId", userId)
        if (kind == "ebook") put("ebookId", id) else put("fileId", id)
    }

    private fun ApiResult.dataObjectOrNull(): JsonObject? =
        (this as? ApiResult.Success)?.data?.objectOrNull2()

    private fun ApiResult.dataArrayOrNull(): JsonArray? =
        (this as? ApiResult.Success)?.data?.let { it as? JsonArray }

    private fun JsonElement.objectOrNull2(): JsonObject? = this as? JsonObject

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull()
}

private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
    if (this is JsonNull) null else content



