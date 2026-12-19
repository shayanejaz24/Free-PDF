package com.example.freepdf.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.freepdf.model.CompressionPreset
import com.example.freepdf.model.ExportImageFormat
import com.example.freepdf.model.ScanFilterMode
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Android Bitmap-backed PDF utilities for Phase 4:
 * - Downsampling embedded PDImageXObjects during compression
 * - Rasterizing PDF pages to PNG / JPG ZIP archive via PdfRenderer
 * - Building multi-page PDFs from Photos or Camera scans with optional document filters
 */
object PdfAndroidCompressHelper {

    fun downsampleImageXObject(
        doc: PDDocument,
        xObj: PDImageXObject,
        preset: CompressionPreset
    ): PDImageXObject? {
        val srcBmp = runCatching { xObj.image }.getOrNull() ?: return null
        return try {
            val maxDim = when (preset) {
                CompressionPreset.LOW -> 900
                CompressionPreset.MEDIUM -> 1400
                CompressionPreset.HIGH -> 2000
            }
            val w = srcBmp.width
            val h = srcBmp.height
            val longest = max(w, h)
            val scaledBmp = if (longest > maxDim) {
                val scale = maxDim.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    srcBmp,
                    max(1, (w * scale).roundToInt()),
                    max(1, (h * scale).roundToInt()),
                    true
                )
            } else {
                srcBmp
            }
            val jpegQuality = (preset.jpegQuality / 100f).coerceIn(0.35f, 0.95f)
            val reencoded = JPEGFactory.createFromImage(doc, scaledBmp, jpegQuality)
            if (scaledBmp !== srcBmp) scaledBmp.recycle()
            reencoded
        } finally {
            srcBmp.recycle()
        }
    }

    fun exportPdfToImagesZip(
        sourcePdf: File,
        format: ExportImageFormat,
        renderWidthPx: Int,
        outputStream: OutputStream
    ): Int {
        val pfd = ParcelFileDescriptor.open(sourcePdf, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        var pageCountExported = 0
        try {
            ZipOutputStream(outputStream).use { zip ->
                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    val targetW = renderWidthPx.coerceIn(400, 2400)
                    val aspect = page.height.toFloat() / max(1, page.width).toFloat()
                    val targetH = max(1, (targetW * aspect).roundToInt())
                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    page.close()

                    val entryName = "page_${(i + 1).toString().padStart(3, '0')}.${format.ext}"
                    zip.putNextEntry(ZipEntry(entryName))
                    val compressFmt = if (format == ExportImageFormat.PNG) {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                    bmp.compress(compressFmt, 90, zip)
                    zip.closeEntry()
                    bmp.recycle()
                    pageCountExported++
                }
            }
        } finally {
            renderer.close()
            pfd.close()
        }
        return pageCountExported
    }

    fun applyScanFilter(source: Bitmap, mode: ScanFilterMode): Bitmap {
        if (mode == ScanFilterMode.ORIGINAL) return source
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val matrix = ColorMatrix()
        when (mode) {
            ScanFilterMode.ENHANCED -> {
                val contrast = 1.38f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 12f
                matrix.set(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            ScanFilterMode.BLACK_AND_WHITE -> {
                val sat = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.65f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 18f
                val contMat = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(contMat)
                matrix.set(sat)
            }
            ScanFilterMode.ORIGINAL -> {}
        }
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    fun imagesToPdf(
        imageBitmapsOrFiles: List<File>,
        targetPdf: File,
        filterMode: ScanFilterMode = ScanFilterMode.ORIGINAL
    ) {
        if (imageBitmapsOrFiles.isEmpty()) error("No images selected.")
        PDDocument().use { doc ->
            for (imgFile in imageBitmapsOrFiles) {
                val raw = android.graphics.BitmapFactory.decodeFile(imgFile.absolutePath)
                    ?: continue
                val filtered = applyScanFilter(raw, filterMode)
                val maxSide = 2200
                val longest = max(filtered.width, filtered.height)
                val finalBmp = if (longest > maxSide) {
                    val s = maxSide.toFloat() / longest.toFloat()
                    Bitmap.createScaledBitmap(
                        filtered,
                        max(1, (filtered.width * s).roundToInt()),
                        max(1, (filtered.height * s).roundToInt()),
                        true
                    )
                } else {
                    filtered
                }

                try {
                    val pageSize = if (finalBmp.width > finalBmp.height) {
                        PDRectangle(PDRectangle.LETTER.height, PDRectangle.LETTER.width)
                    } else {
                        PDRectangle.LETTER
                    }
                    val page = PDPage(pageSize)
                    doc.addPage(page)

                    val baos = ByteArrayOutputStream()
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                    val pdImage = JPEGFactory.createFromStream(doc, ByteArrayInputStream(baos.toByteArray()))

                    val margin = 18f
                    val availW = pageSize.width - margin * 2
                    val availH = pageSize.height - margin * 2
                    val scale = min(availW / finalBmp.width.toFloat(), availH / finalBmp.height.toFloat())
                    val drawW = finalBmp.width * scale
                    val drawH = finalBmp.height * scale
                    val drawX = (pageSize.width - drawW) / 2f
                    val drawY = (pageSize.height - drawH) / 2f

                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                } finally {
                    if (finalBmp !== filtered) finalBmp.recycle()
                    if (filtered !== raw) filtered.recycle()
                    raw.recycle()
                }
            }
            if (doc.numberOfPages == 0) error("None of the selected images could be decoded.")
            targetPdf.parentFile?.mkdirs()
            doc.save(targetPdf)
        }
    }

    fun saveScanBitmapToTempFile(bmp: Bitmap, targetFile: File): File {
        targetFile.parentFile?.mkdirs()
        FileOutputStream(targetFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return targetFile
    }
}
