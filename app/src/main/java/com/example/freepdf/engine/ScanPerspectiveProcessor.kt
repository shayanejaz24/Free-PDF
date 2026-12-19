package com.example.freepdf.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.ScanFilterMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ScanCorners(
    val topLeft: NormalizedPoint = NormalizedPoint(0.08f, 0.08f),
    val topRight: NormalizedPoint = NormalizedPoint(0.92f, 0.08f),
    val bottomRight: NormalizedPoint = NormalizedPoint(0.92f, 0.92f),
    val bottomLeft: NormalizedPoint = NormalizedPoint(0.08f, 0.92f)
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)
}

/**
 * Pure-Kotlin/Android on-device document corner detector & 4-point perspective warp processor.
 */
object ScanPerspectiveProcessor {

    fun detectDocumentCorners(source: Bitmap): ScanCorners {
        if (source.width < 16 || source.height < 16) return ScanCorners()

        val targetW = 180
        val scale = targetW.toFloat() / source.width.toFloat()
        val targetH = max(16, (source.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(source, targetW, targetH, true)

        try {
            val pixels = IntArray(targetW * targetH)
            small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            val luma = IntArray(pixels.size)
            for (i in pixels.indices) {
                val c = pixels[i]
                luma[i] = ((Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000)
            }

            // Estimate high-gradient edge pixels via fast 2x2 Sobel-style magnitude
            var bestTl = NormalizedPoint(0.08f, 0.08f)
            var bestTr = NormalizedPoint(0.92f, 0.08f)
            var bestBr = NormalizedPoint(0.92f, 0.92f)
            var bestBl = NormalizedPoint(0.08f, 0.92f)

            var minSum = Int.MAX_VALUE
            var maxDiff = Int.MIN_VALUE
            var maxSum = Int.MIN_VALUE
            var minDiff = Int.MAX_VALUE

            var strongEdgeCount = 0
            val edgeThreshold = 38

            for (y in 2 until (targetH - 2)) {
                for (x in 2 until (targetW - 2)) {
                    val idx = y * targetW + x
                    val gx = abs(luma[idx + 1] - luma[idx - 1])
                    val gy = abs(luma[idx + targetW] - luma[idx - targetW])
                    val grad = gx + gy
                    if (grad >= edgeThreshold) {
                        strongEdgeCount++
                        val sum = x + y
                        val diff = x - y
                        if (sum < minSum) {
                            minSum = sum
                            bestTl = NormalizedPoint(x.toFloat() / targetW, y.toFloat() / targetH)
                        }
                        if (diff > maxDiff) {
                            maxDiff = diff
                            bestTr = NormalizedPoint(x.toFloat() / targetW, y.toFloat() / targetH)
                        }
                        if (sum > maxSum) {
                            maxSum = sum
                            bestBr = NormalizedPoint(x.toFloat() / targetW, y.toFloat() / targetH)
                        }
                        if (diff < minDiff) {
                            minDiff = diff
                            bestBl = NormalizedPoint(x.toFloat() / targetW, y.toFloat() / targetH)
                        }
                    }
                }
            }

            if (strongEdgeCount < 24) return ScanCorners()

            // Sanity-check quad span so flat textures don't collapse to tiny corners
            val widthRatio = min(bestTr.x - bestTl.x, bestBr.x - bestBl.x)
            val heightRatio = min(bestBl.y - bestTl.y, bestBr.y - bestTr.y)
            if (widthRatio < 0.28f || heightRatio < 0.28f) {
                return ScanCorners()
            }

            return ScanCorners(
                topLeft = clampCorner(bestTl),
                topRight = clampCorner(bestTr),
                bottomRight = clampCorner(bestBr),
                bottomLeft = clampCorner(bestBl)
            )
        } finally {
            if (small !== source) small.recycle()
        }
    }

    fun warpAndFilter(
        source: Bitmap,
        corners: ScanCorners,
        filterMode: ScanFilterMode
    ): Bitmap {
        val w = source.width.toFloat().coerceAtLeast(1f)
        val h = source.height.toFloat().coerceAtLeast(1f)

        val tlX = corners.topLeft.x * w
        val tlY = corners.topLeft.y * h
        val trX = corners.topRight.x * w
        val trY = corners.topRight.y * h
        val brX = corners.bottomRight.x * w
        val brY = corners.bottomRight.y * h
        val blX = corners.bottomLeft.x * w
        val blY = corners.bottomLeft.y * h

        val topWidth = hypot(trX - tlX, trY - tlY)
        val bottomWidth = hypot(brX - blX, brY - blY)
        val leftHeight = hypot(blX - tlX, blY - tlY)
        val rightHeight = hypot(brX - trX, brY - trY)

        val dstW = max(64, max(topWidth, bottomWidth).roundToInt()).coerceAtMost(2400)
        val dstH = max(64, max(leftHeight, rightHeight).roundToInt()).coerceAtMost(3200)

        val warped = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        warped.eraseColor(Color.WHITE)

        val srcPts = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
        val dstPts = floatArrayOf(0f, 0f, dstW.toFloat(), 0f, dstW.toFloat(), dstH.toFloat(), 0f, dstH.toFloat())

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        val canvas = Canvas(warped)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (ok) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            val scaled = Bitmap.createScaledBitmap(source, dstW, dstH, true)
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            scaled.recycle()
        }

        val filtered = PdfAndroidCompressHelper.applyScanFilter(warped, filterMode)
        if (filtered !== warped) {
            warped.recycle()
        }
        return filtered
    }

    private fun clampCorner(pt: NormalizedPoint): NormalizedPoint =
        NormalizedPoint(pt.x.coerceIn(0.02f, 0.98f), pt.y.coerceIn(0.02f, 0.98f))
}
