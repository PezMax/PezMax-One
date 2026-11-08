package io.github.pezmax.one.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.core.reading.PageSize
import io.github.pezmax.one.core.reading.PdfGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * PDF 页渲染与缓存：`PdfRenderer` 不线程安全，渲染串行；位图按显示尺寸渲染，
 * LRU 内存缓存 + 磁盘 PNG（缓存键来自 core 的 [PdfGeometry.cacheKey]）。
 *
 * 页面文件落在 `cacheDir/pezmax/pdf/{fileId}/`，清缓存不影响登录与下载记录。
 */
class PdfPageCache(
    private val file: File,
    private val cacheDir: File,
) : AutoCloseable {
    private val descriptor: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(descriptor)
    private val lock = Mutex()

    private val memory = object : LruCache<String, Bitmap>(maxMemoryKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    val pageCount: Int get() = renderer.pageCount

    fun size(index: Int): PageSize = lock.run {
        // 页面尺寸很小、只在布局时读一次，同步打开即可。
        synchronized(this@PdfPageCache) {
            if (index !in 0 until renderer.pageCount) return PageSize(0f, 0f)
            renderer.openPage(index).use { page ->
                PageSize(page.width.toFloat(), page.height.toFloat())
            }
        }
    }

    /**
     * @param widthPx 目标像素宽；高度按页面比例。
     * @param scale 只用于缓存键（同一宽度 + 缩放共用一个键）。
     */
    suspend fun load(index: Int, widthPx: Int, scale: Float): Bitmap? = withContext(Dispatchers.IO) {
        val key = PdfGeometry.cacheKey(index, scale) + "_w${widthPx}"
        memory.get(key)?.let { return@withContext it }
        val disk = File(cacheDir, "$key.png")
        if (disk.isFile) {
            BitmapFactory.decodeFile(disk.absolutePath)?.let {
                memory.put(key, it)
                return@withContext it
            }
        }
        lock.withLock {
            memory.get(key)?.let { return@withLock it }
            val bitmap = render(index, widthPx) ?: return@withLock null
            memory.put(key, bitmap)
            runCatching {
                cacheDir.mkdirs()
                FileOutputStream(disk).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 90, out) }
            }
            bitmap
        }
    }

    private fun render(index: Int, widthPx: Int): Bitmap? = runCatching {
        if (index !in 0 until renderer.pageCount) return null
        renderer.openPage(index).use { page ->
            val safeWidth = widthPx.coerceIn(120, 2400)
            val height = (safeWidth.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(safeWidth, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            // PdfRenderer 把页面渲染进目标位图（缩放由目标尺寸决定）。
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }.getOrNull()

    override fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
        memory.evictAll()
    }

    private companion object {
        fun maxMemoryKb(): Int {
            val max = Runtime.getRuntime().maxMemory() / 1024
            return (max / 8).toInt().coerceAtLeast(16 * 1024)
        }
    }
}

/** 解码图片并按屏幕宽度下采样，避免大图直接 OOM。 */
fun decodeSampledBitmap(file: File, targetWidthPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > targetWidthPx * 2) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}
