package io.github.pezmax.one.data

import io.github.pezmax.one.core.json.parseJsonOrNull
import io.github.pezmax.one.core.net.Endpoints
import io.github.pezmax.one.core.net.PezMaxClient
import io.github.pezmax.one.core.update.AppVersion
import io.github.pezmax.one.core.update.UpdateChecker
import io.github.pezmax.one.core.update.UpdateInfo
import io.github.pezmax.one.core.update.UpdatePlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * 应用内更新：GitHub Releases 是唯一真源；不看 Latest 徽章、不看数组顺序，
 * 只在资产名上按 `pezmax-one-android-universal-<版本>.apk` 扫（docs/RELEASES.md）。
 * 24 小时节流，手动检查可绕过。
 */
class UpdateRepository(
    private val client: PezMaxClient,
    private val settings: AppSettings,
    private val localStore: LocalStore,
    private val currentVersion: String,
) {
    suspend fun check(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - settings.lastUpdateCheck < THROTTLE_MS) return@withContext null
        settings.lastUpdateCheck = now
        val request = Request.Builder()
            .url(Endpoints.GITHUB_RELEASES)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PezMax-One-Android")
            .build()
        val body = runCatching {
            client.raw.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string().orEmpty()
            }
        }.getOrNull() ?: return@withContext null
        val releases = UpdateChecker.parseReleases(parseJsonOrNull(body))
        val current = AppVersion.parse(currentVersion) ?: return@withContext null
        UpdateChecker.select(
            releases = releases,
            currentVersion = current,
            platform = UpdatePlatform.Android,
            arch = "universal",
            mirrorBase = if (settings.mirrorEnabled) settings.mirrorBase else null,
        )
    }

    /** 断点下载 APK 到缓存目录；返回可安装的文件。签名与 versionCode 校验交给系统安装器与后续版本。 */
    suspend fun downloadApk(url: String, onProgress: (Long, Long) -> Unit): File? = withContext(Dispatchers.IO) {
        val target = File(localStore.cacheDir(), "pezmax-one-update.apk")
        val request = Request.Builder().url(url).header("User-Agent", "PezMax-One-Android").build()
        runCatching {
            client.raw.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                val total = body.contentLength()
                var written = 0L
                FileOutputStream(target).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            onProgress(written, total)
                        }
                    }
                }
                target
            }
        }.getOrNull()
    }

    private companion object {
        const val THROTTLE_MS = 24L * 60 * 60 * 1000
    }
}
