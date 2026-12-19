package com.example.freepdf.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Hardware-fast, memory-bounded lazy PDF renderer backed by Android's PdfRenderer.
 * Supports 500+ page PDFs via LRU bitmap caching and single-page-at-a-time synchronized access.
 */
class PdfBitmapRenderer {

    private class RendererHolder(
        val fileDescriptor: ParcelFileDescriptor,
        val renderer: PdfRenderer,
        val mutex: Mutex = Mutex()
    ) {
        fun close() {
            try {
                renderer.close()
            } catch (_: Exception) {
            }
            try {
                fileDescriptor.close()
            } catch (_: Exception) {
            }
        }
    }

    private val holders = ConcurrentHashMap<String, RendererHolder>()
    private val openMutex = Mutex()

    // Allocate ~1/6th of available JVM heap (capped at 64 MB) for rendered PDF page & thumbnail bitmaps.
    private val maxCacheBytes: Int = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemKb / 6).coerceIn(16 * 1024, 64 * 1024)
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return max(1, value.allocationByteCount / 1024)
        }
    }

    private val invertPaint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    private suspend fun getOrOpenHolder(tabId: String, file: File): RendererHolder? {
        holders[tabId]?.let { return it }
        return openMutex.withLock {
            holders[tabId]?.let { return@withLock it }
            if (!file.exists()) return@withLock null
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                RendererHolder(pfd, renderer).also { holders[tabId] = it }
            }.getOrNull()
        }
    }

    suspend fun renderPage(
        tabId: String,
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        extraRotationCw: Int,
        nightInk: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(72, 2400)
        val normRot = PdfEngine.normalizeRotation(extraRotationCw)
        val cacheKey = "${tabId}_p${pageIndex}_w${safeWidth}_r${normRot}_n${nightInk}"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        val holder = getOrOpenHolder(tabId, file) ?: return@withContext null
        holder.mutex.withLock {
            // Re-check cache after acquiring lock
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            if (pageIndex < 0 || pageIndex >= holder.renderer.pageCount) return@withLock null

            runCatching {
                holder.renderer.openPage(pageIndex).use { page ->
                    val rawW = max(1, page.width)
                    val rawH = max(1, page.height)
                    val rotatedSwap = normRot == 90 || normRot == 270
                    val displayRatio = if (rotatedSwap) rawW.toFloat() / rawH else rawH.toFloat() / rawW
                    val outW = safeWidth
                    val outH = max(1, (outW * displayRatio).roundToInt())

                    val renderW = if (rotatedSwap) outH else outW
                    val renderH = if (rotatedSwap) outW else outH

                    val baseBitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                    baseBitmap.eraseColor(Color.WHITE)
                    page.render(baseBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    var finalBitmap = if (normRot != 0) {
                        val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
                        val rotated = Bitmap.createBitmap(
                            baseBitmap,
                            0,
                            0,
                            baseBitmap.width,
                            baseBitmap.height,
                            matrix,
                            true
                        )
                        if (rotated !== baseBitmap) baseBitmap.recycle()
                        rotated
                    } else {
                        baseBitmap
                    }

                    if (nightInk) {
                        val inverted = Bitmap.createBitmap(
                            finalBitmap.width,
                            finalBitmap.height,
                            Bitmap.Config.ARGB_8888
                        )
                        Canvas(inverted).drawBitmap(finalBitmap, 0f, 0f, invertPaint)
                        finalBitmap.recycle()
                        finalBitmap = inverted
                    }

                    bitmapCache.put(cacheKey, finalBitmap)
                    finalBitmap
                }
            }.getOrNull()
        }
    }

    fun evictTab(tabId: String) {
        holders.remove(tabId)?.close()
        val keys = bitmapCache.snapshot().keys.filter { it.startsWith("${tabId}_") }
        for (key in keys) {
            bitmapCache.remove(key)
        }
    }

    fun closeAll() {
        holders.values.forEach { it.close() }
        holders.clear()
        bitmapCache.evictAll()
    }
}
