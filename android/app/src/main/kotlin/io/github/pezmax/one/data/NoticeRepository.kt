package io.github.pezmax.one.data

import io.github.pezmax.one.core.cache.CacheEntry
import io.github.pezmax.one.core.cache.encodeCache
import io.github.pezmax.one.core.cache.loadCache
import io.github.pezmax.one.core.json.arrayOrNull
import io.github.pezmax.one.core.json.parseJsonOrNull
import io.github.pezmax.one.core.json.stringOrNull
import io.github.pezmax.one.core.net.ApiResult
import io.github.pezmax.one.core.net.Endpoints
import io.github.pezmax.one.core.net.PezMaxClient
import io.github.pezmax.one.core.notification.Notice
import io.github.pezmax.one.core.notification.NoticeState
import io.github.pezmax.one.core.notification.NotificationLogic
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 通知：服务端筛通道与可见窗口，客户端只判「弹不弹、已读、缓存」。
 * 两个通道各一份 hash 缓存；本地已读 / 已弹过写 `notice_reads.json`。
 */
class NoticeRepository(
    private val client: PezMaxClient,
    private val settings: AppSettings,
    private val localStore: LocalStore,
) {
    var state: NoticeState = NotificationLogic.decodeState(localStore.readJson(localStore.noticeFile)?.toString())
        private set

    private val userId: Long get() = settings.userId

    fun unreadCount(rows: List<Notice>): Int = rows.count { !state.isRead(userId, it.notifyId) }

    fun markRead(notifyId: Long) {
        state = state.markRead(userId, notifyId)
        persist()
    }

    fun markPopped(notifyId: Long) {
        state = state.markPopped(userId, notifyId)
        persist()
    }

    fun markAllRead(rows: List<Notice>) {
        rows.forEach { state = state.markRead(userId, it.notifyId) }
        persist()
    }

    suspend fun popupFeed(): List<Notice> = feed(Endpoints.NOTIFY_POPUP, "popup")

    suspend fun scrollFeed(): List<Notice> = feed(Endpoints.NOTIFY_SCROLL, "scroll")

    /** 通知列表（分页接口）。 */
    suspend fun list(): List<Notice> = when (val result = client.get(Endpoints.NOTIFY_LIST, mapOf("pageSize" to "50"))) {
        is ApiResult.ListSuccess -> NotificationLogic.noticesFromArray(JsonArray(result.rows))
        else -> emptyList()
    }

    private suspend fun feed(path: String, channel: String): List<Notice> {
        val cacheFile = localStore.noticeCacheFile(channel)
        val cached = loadCache(localStore.readJson(cacheFile)?.toString())
        val cachedRows = cached?.payload as? JsonArray
        val query = mapOf(
            "userId" to userId.takeIf { it > 0 }?.toString(),
            "hash" to cached?.hash,
        )
        return when (val result = client.get(path, query)) {
            is ApiResult.State -> {
                when {
                    result.unchanged && cachedRows != null -> NotificationLogic.noticesFromArray(cachedRows)
                    result.unchanged -> {
                        // 本地 payload 不可用：**不带 hash** 再取一次，不能拿同一份空缓存递归。
                        when (val fresh = client.get(path, mapOf("userId" to userId.takeIf { it > 0 }?.toString()))) {
                            is ApiResult.State -> {
                                val payload = fresh.data as? JsonArray ?: JsonArray(emptyList())
                                writeCache(cacheFile, fresh.hash, payload)
                                NotificationLogic.noticesFromArray(payload)
                            }
                            is ApiResult.Success -> {
                                val payload = fresh.data as? JsonArray ?: JsonArray(emptyList())
                                writeCache(cacheFile, "", payload)
                                NotificationLogic.noticesFromArray(payload)
                            }
                            else -> emptyList()
                        }
                    }
                    result.data is JsonArray -> {
                        writeCache(cacheFile, result.hash, result.data as JsonArray)
                        NotificationLogic.noticesFromArray(result.data as JsonArray)
                    }
                    else -> cachedRows?.let(NotificationLogic::noticesFromArray) ?: emptyList()
                }
            }
            is ApiResult.Success -> {
                val payload = result.data as? JsonArray ?: JsonArray(emptyList())
                writeCache(cacheFile, "", payload)
                NotificationLogic.noticesFromArray(payload)
            }
            else -> cachedRows?.let(NotificationLogic::noticesFromArray) ?: emptyList()
        }
    }

    private fun writeCache(file: java.io.File, hash: String, payload: JsonArray) {
        val encoded = encodeCache(CacheEntry(serverUrl = client.baseUrl(), resource = "notice", hash = hash, payload = payload))
        parseJsonOrNull(encoded)?.let { localStore.writeJson(file, it) }
    }

    private fun persist() {
        localStore.writeJson(
            localStore.noticeFile,
            parseJsonOrNull(NotificationLogic.encodeState(state)) ?: JsonObject(emptyMap()),
        )
    }

    /** 滚动条文案：标题为空时用内容；都为空给一个空串，由界面兜底。 */
    fun scrollText(notice: Notice): String = notice.title.ifBlank { notice.content }

    fun isPopupOneShot(notice: Notice): Boolean = notice.notifyType == "1" || notice.notifyType == "4"

    fun hashOf(element: JsonObject): String = element.stringOrNull("hash").orEmpty()

    @Suppress("unused")
    private fun primitive(value: String) = JsonPrimitive(value)
}
