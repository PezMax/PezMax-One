package io.github.pezmax.one.data

import android.content.Context
import android.util.Log
import io.github.pezmax.one.core.download.AfterDecision
import io.github.pezmax.one.core.download.DownloadAction
import io.github.pezmax.one.core.download.DownloadPlanner
import io.github.pezmax.one.core.download.DownloadRecordsCodec
import io.github.pezmax.one.core.download.LocalDownloadRecord
import io.github.pezmax.one.core.download.LocalDownloadStatus
import io.github.pezmax.one.core.download.PartState
import io.github.pezmax.one.core.download.ResponseHeaders
import io.github.pezmax.one.core.json.parseJsonOrNull
import io.github.pezmax.one.core.net.Endpoints
import io.github.pezmax.one.core.net.PezMaxClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 下载队列：核心是**串行**（edge 每 IP 只允许 1 个连接，并发只会互抢）。
 *
 * 决策全部交给 core 的 [DownloadPlanner]：这里只做字节搬运、`.part` 落盘、记录与状态。
 * 401 保留半成品并通知会话失效；5xx / 断网保留半成品可重试；只有「重下」才删 `.part`。
 */
class DownloadManager(
    context: Context,
    private val client: PezMaxClient,
    private val localStore: LocalStore,
) {
    enum class Status(val wire: String) {
        Queued("queued"),
        Running("running"),
        Paused("part"),
        Done("done"),
        Failed("failed"),
    }

    /**
     * 下载失败原因的稳定代码：数据层只给代码与可选细节（HTTP 状态码、原始异常信息），
     * 文案由页面翻译（ui/component 的 downloadFailureText），数据层不写界面文字。
     */
    enum class Failure { Network, SessionExpired, Http, NoBody, Write, Rename, Interrupted, UntrustedLength, Retries, Unknown }

    data class Item(
        val kind: String,
        val id: Long,
        val name: String,
        val format: String,
        val status: Status,
        val bytes: Long = 0,
        val total: Long = 0,
        val failure: Failure? = null,
        val failureDetail: String? = null,
        val localPath: String? = null,
    ) {
        val key: String get() = "$kind:$id"
        val progress: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = ArrayDeque<String>()
    private val queueLock = Any()
    private val cancelled = mutableSetOf<String>()
    private var worker: Job? = null
    private val appContext = context.applicationContext

    private val _items = MutableStateFlow(loadRecords())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    fun itemFor(kind: String, id: Long): Item? = _items.value.firstOrNull { it.kind == kind && it.id == id }

    fun localFile(kind: String, id: Long): File? =
        itemFor(kind, id)?.localPath?.let(::File)?.takeIf { it.isFile }

    fun enqueue(kind: String, id: Long, name: String, format: String) {
        Log.i("PezMaxDL", "enqueue $kind:$id $name ($format)")
        synchronized(queueLock) {
            val existing = _items.value.firstOrNull { it.kind == kind && it.id == id }
            if (existing != null) {
                when (existing.status) {
                    Status.Done -> if (existing.localPath?.let { File(it).isFile } == true) return
                    Status.Running, Status.Queued -> return
                    else -> Unit
                }
            }
            upsert(
                Item(
                    kind = kind,
                    id = id,
                    name = name,
                    format = format,
                    status = Status.Queued,
                    localPath = existing?.localPath,
                ),
            )
            queue.addLast("$kind:$id")
        }
        startWorker()
    }

    fun retry(kind: String, id: Long) {
        val existing = itemFor(kind, id) ?: return
        enqueue(kind, id, existing.name, existing.format)
    }

    fun cancel(kind: String, id: Long) {
        synchronized(queueLock) { cancelled += "$kind:$id" }
        val existing = itemFor(kind, id)
        if (existing != null && existing.status == Status.Queued) {
            update(kind, id) { it.copy(status = Status.Paused) }
        }
    }

    fun remove(kind: String, id: Long) {
        _items.value = _items.value.filterNot { it.kind == kind && it.id == id }
        persist()
    }

    private fun startWorker() {
        // 前台服务把进程钉住：退到桌面 / 锁屏后下载继续，通知栏报进度（缺口 #3）。
        // enqueue 都来自前台界面，不踩 12+ 的「后台启动前台服务」限制。
        runCatching { DownloadService.ensureRunning(appContext) }
            .onFailure { Log.w("PezMaxDL", "foreground service not started", it) }
        if (worker?.isActive == true) {
            Log.i("PezMaxDL", "worker alive, queued")
            return
        }
        Log.i("PezMaxDL", "worker start")
        worker = scope.launch { drain() }
    }

    private suspend fun drain() {
        Log.i("PezMaxDL", "drain begin")
        while (true) {
            val next = synchronized(queueLock) { queue.removeFirstOrNull() }
            if (next == null) {
                Log.i("PezMaxDL", "drain queue empty")
                return
            }
            val split = next.split(':', limit = 2)
            if (split.size != 2) continue
            val kind = split[0]
            val id = split[1].toLongOrNull() ?: continue
            // 注意：MutableSet.remove 返回 Boolean，不能用 `!= null` 判断是否真的取消过。
            val wasCancelled = synchronized(queueLock) { cancelled.remove(next) }
            if (wasCancelled) {
                update(kind, id) { it.copy(status = Status.Paused) }
                continue
            }
            try {
                download(kind, id)
            } catch (t: Throwable) {
                Log.e("PezMaxDL", "download failed $kind:$id", t)
                fail(kind, id, Failure.Unknown, t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private suspend fun download(kind: String, id: Long) {
        val item = itemFor(kind, id) ?: run {
            return
        }
        Log.i("PezMaxDL", "start $kind:$id ${item.name}")
        update(kind, id) { it.copy(status = Status.Running, failure = null, failureDetail = null) }
        val dir = localStore.downloadDir()
        val safeName = safeFileName(item.name, item.format)
        val part = File(dir, "$safeName.part")
        val meta = File(dir, "$safeName.part.json")
        val target = File(dir, safeName)
        var etag = readEtag(meta)
        val path = if (kind == "ebook") Endpoints.DOWNLOAD_EBOOK else Endpoints.DOWNLOAD_FILE
        val query = if (kind == "ebook") mapOf("ebookId" to id.toString()) else mapOf("fileId" to id.toString())

        var attempts = 0
        while (attempts < 3) {
            attempts++
            if (isCancelled(kind, id)) {
                update(kind, id) { it.copy(status = Status.Paused) }
                persist()
                return
            }
            if (target.isFile && etag != null) {
                finish(item, target, etag)
                return
            }
            val before = DownloadPlanner.before(PartState(size = part.length(), etag = etag))
            if (before.discardPart) {
                part.delete()
                meta.delete()
                etag = null
            }
            val headers = buildMap {
                put("Accept-Encoding", "identity")
                before.range?.let { put("Range", it) }
                before.ifRange?.let { put("If-Range", it) }
            }
            val response = client.stream(path, query, headers)
            if (response == null) {
                fail(kind, id, Failure.Network)
                return
            }
            response.use { proceed(item, it, part, meta, target) { newEtag -> etag = newEtag } }
                .let { outcome ->
                    when (outcome) {
                        Outcome.Done -> return
                        Outcome.Stop -> return
                        Outcome.Retry -> {
                            part.delete()
                            meta.delete()
                            etag = null
                        }
                    }
                }
        }
        fail(kind, id, Failure.Retries)
    }

    private enum class Outcome { Done, Retry, Stop }

    private suspend fun proceed(
        item: Item,
        response: Response,
        part: File,
        meta: File,
        target: File,
        setEtag: (String?) -> Unit,
    ): Outcome {
        val kind = item.kind
        val id = item.id
        val responseEtag = response.header("ETag")
        val decision = DownloadPlanner.onResponse(
            part = PartState(size = part.length(), etag = readEtag(meta)),
            headers = ResponseHeaders(
                status = response.code,
                etag = responseEtag,
                contentLength = response.body?.contentLength() ?: 0,
                contentRange = response.header("Content-Range"),
            ),
        )
        when (decision.action) {
            DownloadAction.SessionExpired -> {
                fail(kind, id, Failure.SessionExpired)
                SessionEvents.notifyExpired()
                return Outcome.Stop
            }
            DownloadAction.Fail -> {
                fail(kind, id, Failure.Http, response.code.toString())
                return Outcome.Stop
            }
            DownloadAction.Restart -> return Outcome.Retry
            DownloadAction.Start, DownloadAction.Resume -> Unit
            else -> return Outcome.Stop
        }

        val append = decision.action == DownloadAction.Resume
        if (!append) part.delete()
        responseEtag?.let {
            setEtag(it)
            writeEtag(meta, it)
        }
        val total = decision.total
        var written = part.length()
        update(kind, id) { it.copy(bytes = written, total = total, status = Status.Running) }

        val body = response.body ?: run {
            fail(kind, id, Failure.NoBody)
            return Outcome.Stop
        }
        var lastPersist = System.currentTimeMillis()
        try {
            FileOutputStream(part, append).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled(kind, id)) {
                            update(kind, id) { it.copy(status = Status.Paused, bytes = written) }
                            persist()
                            return Outcome.Stop
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        update(kind, id) { it.copy(bytes = written) }
                        val now = System.currentTimeMillis()
                        if (now - lastPersist > 1000) {
                            lastPersist = now
                            persist()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            fail(kind, id, Failure.Write, e.message ?: e.javaClass.simpleName)
            return Outcome.Stop
        }

        val after: AfterDecision = DownloadPlanner.after(written = part.length(), total = total)
        return when (after.action) {
            DownloadAction.Complete -> {
                if (target.exists()) target.delete()
                if (part.renameTo(target)) {
                    finish(item, target, readEtag(meta))
                    Outcome.Done
                } else {
                    fail(kind, id, Failure.Rename)
                    Outcome.Stop
                }
            }
            DownloadAction.Continue -> if (total == 0L) {
                // 总大小未知：流正常结束就是完成，不能拿字节数判。
                if (target.exists()) target.delete()
                if (part.renameTo(target)) {
                    finish(item, target, readEtag(meta))
                    Outcome.Done
                } else {
                    fail(kind, id, Failure.Rename)
                    Outcome.Stop
                }
            } else {
                fail(kind, id, Failure.Interrupted)
                Outcome.Stop
            }
            DownloadAction.Fail -> {
                part.delete()
                fail(kind, id, Failure.UntrustedLength)
                Outcome.Stop
            }
            else -> {
                fail(kind, id, Failure.Unknown)
                Outcome.Stop
            }
        }
    }

    private fun finish(item: Item, target: File, etag: String?) {
        update(item.kind, item.id) {
            it.copy(
                status = Status.Done,
                localPath = target.absolutePath,
                bytes = target.length(),
                total = target.length(),
                failure = null,
                failureDetail = null,
            )
        }
        writeRecord(item, target, etag, LocalDownloadStatus.Done)
        persist()
    }

    private fun fail(kind: String, id: Long, failure: Failure, detail: String? = null) {
        val item = itemFor(kind, id) ?: return
        update(kind, id) { it.copy(status = Status.Failed, failure = failure, failureDetail = detail) }
        val part = localStore.downloadDir().listFiles()?.firstOrNull {
            it.name.startsWith(safeFileName(item.name, item.format)) && it.name.endsWith(".part")
        }
        writeRecord(
            item.copy(status = Status.Failed),
            part,
            readEtag(File(localStore.downloadDir(), "${safeFileName(item.name, item.format)}.part.json")),
            LocalDownloadStatus.Failed,
        )
        persist()
    }

    private fun update(kind: String, id: Long, transform: (Item) -> Item) {
        _items.value = _items.value.map { if (it.kind == kind && it.id == id) transform(it) else it }
    }

    private fun upsert(item: Item) {
        _items.value = _items.value.filterNot { it.kind == item.kind && it.id == item.id } + item
        persist()
    }

    private fun isCancelled(kind: String, id: Long): Boolean =
        synchronized(queueLock) { "$kind:$id" in cancelled }

    private fun readEtag(meta: File): String? = runCatching {
        if (!meta.isFile) return null
        (parseJsonOrNull(meta.readText()) as? JsonObject)?.get("etag")
            ?.let { (it as? JsonPrimitive)?.content }
    }.getOrNull()

    private fun writeEtag(meta: File, etag: String) {
        runCatching { meta.writeText("{\"etag\":\"${etag.replace("\"", "\\\"")}\"}") }
    }

    private fun persist() {
        val records = _items.value.map { item ->
            LocalDownloadRecord(
                kind = item.kind,
                id = item.id,
                fileName = item.name,
                localPath = item.localPath.orEmpty(),
                size = item.total,
                bytesReceived = item.bytes,
                etag = null,
                status = when (item.status) {
                    Status.Done -> LocalDownloadStatus.Done
                    Status.Paused, Status.Running, Status.Queued -> LocalDownloadStatus.Part
                    Status.Failed -> LocalDownloadStatus.Failed
                },
                updatedAt = nowIso(),
            )
        }
        localStore.writeJson(localStore.downloadsFile, DownloadRecordsCodec.encode(records))
    }

    private fun writeRecord(item: Item, file: File?, etag: String?, status: LocalDownloadStatus) {
        val records = DownloadRecordsCodec.decode(localStore.readJson(localStore.downloadsFile))
            .filterNot { it.kind == item.kind && it.id == item.id } + LocalDownloadRecord(
            kind = item.kind,
            id = item.id,
            fileName = item.name,
            localPath = file?.absolutePath.orEmpty(),
            size = file?.length() ?: item.total,
            bytesReceived = file?.length() ?: item.bytes,
            etag = etag,
            status = status,
            updatedAt = nowIso(),
        )
        localStore.writeJson(localStore.downloadsFile, DownloadRecordsCodec.encode(records))
    }

    private fun loadRecords(): List<Item> {
        val stored = DownloadRecordsCodec.decode(localStore.readJson(localStore.downloadsFile))
        return stored.map { record ->
            Item(
                kind = record.kind,
                id = record.id,
                name = record.fileName,
                format = record.fileName.substringAfterLast('.', ""),
                status = when (record.status) {
                    LocalDownloadStatus.Done -> Status.Done
                    LocalDownloadStatus.Part -> Status.Paused
                    LocalDownloadStatus.Failed -> Status.Failed
                },
                bytes = record.bytesReceived,
                total = record.size,
                localPath = record.localPath.takeIf { it.isNotBlank() },
            )
        }
    }

    fun localRecords(): List<LocalDownloadRecord> =
        DownloadRecordsCodec.decode(localStore.readJson(localStore.downloadsFile))

    private fun safeFileName(name: String, format: String): String {
        var base = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "download" }
        if (format.isNotBlank() && !base.endsWith(".$format", ignoreCase = true)) {
            base = "$base.$format"
        }
        return base.take(120)
    }

    private fun nowIso(): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))

    /** 供阅读器等待下载完成：冷启动时把「有半成品」的记录恢复成列表项。 */
    suspend fun restorePartials() = withContext(Dispatchers.IO) {
        val records = DownloadRecordsCodec.decode(localStore.readJson(localStore.downloadsFile))
        records.filter { it.status != LocalDownloadStatus.Done }.forEach { record ->
            if (itemFor(record.kind, record.id) == null) {
                upsert(
                    Item(
                        kind = record.kind,
                        id = record.id,
                        name = record.fileName,
                        format = record.fileName.substringAfterLast('.', ""),
                        status = Status.Paused,
                        bytes = record.bytesReceived,
                        total = record.size,
                        localPath = record.localPath.takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
    }
}

