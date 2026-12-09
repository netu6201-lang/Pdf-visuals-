package com.example.pdf_reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Thread-safe Android PdfRenderer session with LRU bitmap caching for smooth vertical reading.
 */
class PdfRenderSession(private val context: Context) {
    private val mutex = Mutex()
    private var currentUri: String? = null
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 48000)
    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun open(uriString: String): Result<Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (currentUri == uriString && renderer != null) {
                return@withContext Result.success(renderer!!.pageCount)
            }
            closeInternal()
            runCatching {
                val uri = Uri.parse(uriString)
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("Unable to open PDF file. Re-import it from storage if permissions expired.")
                val pdfRenderer = PdfRenderer(pfd)
                fileDescriptor = pfd
                renderer = pdfRenderer
                currentUri = uriString
                pdfRenderer.pageCount
            }
        }
    }

    suspend fun renderPage(pageIndexZeroBased: Int, targetWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val safeWidth = targetWidthPx.coerceIn(480, 1800)
            val cacheKey = "${currentUri}_${pageIndexZeroBased}_${safeWidth}"
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withContext cached
            }

            mutex.withLock {
                bitmapCache.get(cacheKey)?.let { cached ->
                    if (!cached.isRecycled) return@withContext cached
                }
                val activeRenderer = renderer ?: return@withContext null
                if (pageIndexZeroBased < 0 || pageIndexZeroBased >= activeRenderer.pageCount) {
                    return@withContext null
                }
                runCatching {
                    activeRenderer.openPage(pageIndexZeroBased).use { page ->
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val heightPx = (safeWidth * aspect).toInt().coerceIn(320, 2800)
                        val bitmap = Bitmap.createBitmap(safeWidth, heightPx, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmapCache.put(cacheKey, bitmap)
                        bitmap
                    }
                }.getOrNull()
            }
        }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock { closeInternal() }
    }

    private fun closeInternal() {
        runCatching { renderer?.close() }
        runCatching { fileDescriptor?.close() }
        renderer = null
        fileDescriptor = null
        currentUri = null
        bitmapCache.evictAll()
    }
}
