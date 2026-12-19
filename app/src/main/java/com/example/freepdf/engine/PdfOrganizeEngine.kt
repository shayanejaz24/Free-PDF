package com.example.freepdf.engine

import com.example.freepdf.model.CompressionPreset
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import java.io.File
import kotlin.math.max

data class PagePlanEntry(
    val sourcePageIndex: Int,
    val extraRotationCw: Int = 0
)

data class CompressionResult(
    val originalBytes: Long,
    val compressedBytes: Long,
    val recompressedImages: Int
)

/**
 * Pure on-device Phase 4 PDF organization engine:
 * - Page Manager (reorder, rotate, duplicate, delete, extract)
 * - Merge multiple PDFs
 * - Split by page ranges, fixed count, max file size, or bookmarks
 * - Compress PDFs with quality presets
 */
object PdfOrganizeEngine {

    fun applyPageManagerPlan(
        sourceFile: File,
        targetFile: File,
        pagePlan: List<PagePlanEntry>
    ) {
        if (pagePlan.isEmpty()) error("Document must retain at least 1 page.")
        PDDocument.load(sourceFile).use { srcDoc ->
            val maxIdx = srcDoc.numberOfPages - 1
            PDDocument().use { destDoc ->
                destDoc.documentInformation = srcDoc.documentInformation
                for (entry in pagePlan) {
                    if (entry.sourcePageIndex !in 0..maxIdx) {
                        error("Invalid page index ${entry.sourcePageIndex + 1}.")
                    }
                    val srcPage = srcDoc.getPage(entry.sourcePageIndex)
                    val imported = destDoc.importPage(srcPage)
                    if (entry.extraRotationCw != 0) {
                        imported.rotation = PdfEngine.normalizeRotation(
                            imported.rotation + entry.extraRotationCw
                        )
                    }
                }
                targetFile.parentFile?.mkdirs()
                destDoc.save(targetFile)
            }
        }
    }

    fun extractPages(
        sourceFile: File,
        targetFile: File,
        zeroBasedIndices: List<Int>
    ) {
        val clean = zeroBasedIndices.distinct()
        if (clean.isEmpty()) error("Select at least one page to extract.")
        applyPageManagerPlan(
            sourceFile = sourceFile,
            targetFile = targetFile,
            pagePlan = clean.map { PagePlanEntry(sourcePageIndex = it) }
        )
    }

    fun mergePdfs(
        sourceFiles: List<File>,
        targetFile: File
    ) {
        val valid = sourceFiles.filter { it.exists() && it.length() > 0L }
        if (valid.size < 2) error("Select at least 2 PDF files to merge.")
        targetFile.parentFile?.mkdirs()
        val merger = PDFMergerUtility().apply {
            valid.forEach { addSource(it) }
            destinationFileName = targetFile.absolutePath
        }
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
    }

    fun parsePageRanges(spec: String, totalPages: Int): List<IntRange> {
        if (totalPages <= 0) return emptyList()
        val tokens = spec.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) error("Enter at least one page or range (e.g. 1-3, 4-6).")
        val result = mutableListOf<IntRange>()
        for (token in tokens) {
            if (token.contains('-')) {
                val parts = token.split('-', limit = 2).map { it.trim() }
                val startOne = parts[0].toIntOrNull()
                    ?: error("Invalid range '$token'.")
                val endOne = parts[1].toIntOrNull()
                    ?: error("Invalid range '$token'.")
                val start = minOf(startOne, endOne).coerceIn(1, totalPages) - 1
                val end = maxOf(startOne, endOne).coerceIn(1, totalPages) - 1
                result.add(start..end)
            } else {
                val single = token.toIntOrNull() ?: error("Invalid page '$token'.")
                val zeroIdx = single.coerceIn(1, totalPages) - 1
                result.add(zeroIdx..zeroIdx)
            }
        }
        return result
    }

    fun splitByRanges(
        sourceFile: File,
        ranges: List<IntRange>,
        outputDir: File,
        baseName: String = "part"
    ): List<File> {
        if (ranges.isEmpty()) error("No split ranges provided.")
        outputDir.mkdirs()
        val outFiles = mutableListOf<File>()
        PDDocument.load(sourceFile).use { srcDoc ->
            val maxPage = srcDoc.numberOfPages - 1
            ranges.forEachIndexed { idx, range ->
                val clampedStart = range.first.coerceIn(0, maxPage)
                val clampedEnd = range.last.coerceIn(clampedStart, maxPage)
                val outFile = File(outputDir, "${baseName}_${idx + 1}_p${clampedStart + 1}-${clampedEnd + 1}.pdf")
                PDDocument().use { partDoc ->
                    for (p in clampedStart..clampedEnd) {
                        partDoc.importPage(srcDoc.getPage(p))
                    }
                    partDoc.save(outFile)
                }
                outFiles.add(outFile)
            }
        }
        return outFiles
    }

    fun splitByFixedPageCount(
        sourceFile: File,
        pagesPerChunk: Int,
        outputDir: File,
        baseName: String = "part"
    ): List<File> {
        val chunk = pagesPerChunk.coerceAtLeast(1)
        val total = PdfEngine.loadDocumentInfo(sourceFile).pageCount
        val ranges = mutableListOf<IntRange>()
        var start = 0
        while (start < total) {
            val end = minOf(total - 1, start + chunk - 1)
            ranges.add(start..end)
            start = end + 1
        }
        return splitByRanges(sourceFile, ranges, outputDir, baseName)
    }

    fun splitByMaxSizeBytes(
        sourceFile: File,
        maxBytes: Long,
        outputDir: File,
        baseName: String = "size_part"
    ): List<File> {
        val limit = max(8_192L, maxBytes)
        outputDir.mkdirs()
        val outFiles = mutableListOf<File>()
        PDDocument.load(sourceFile).use { srcDoc ->
            val total = srcDoc.numberOfPages
            if (total == 0) return emptyList()
            var startIdx = 0
            var partIndex = 1
            while (startIdx < total) {
                var endIdx = startIdx
                var lastValidFile: File? = null
                while (endIdx < total) {
                    val candidateFile = File(outputDir, "${baseName}_tmp.pdf")
                    PDDocument().use { candDoc ->
                        for (p in startIdx..endIdx) {
                            candDoc.importPage(srcDoc.getPage(p))
                        }
                        candDoc.save(candidateFile)
                    }
                    if (candidateFile.length() <= limit || endIdx == startIdx) {
                        lastValidFile?.delete()
                        val finalFile = File(outputDir, "${baseName}_${partIndex}_p${startIdx + 1}-${endIdx + 1}.pdf")
                        candidateFile.renameTo(finalFile)
                        lastValidFile = finalFile
                        endIdx++
                        if (finalFile.length() > limit) break
                    } else {
                        candidateFile.delete()
                        break
                    }
                }
                lastValidFile?.let { outFiles.add(it) }
                startIdx = endIdx
                partIndex++
            }
        }
        return outFiles
    }

    fun splitByBookmarks(
        sourceFile: File,
        outputDir: File,
        baseName: String = "chapter"
    ): List<File> {
        val startPages = PDDocument.load(sourceFile).use { doc ->
            val total = doc.numberOfPages
            val root = doc.documentCatalog?.documentOutline
            val collected = sortedSetOf<Int>()
            var item: PDOutlineItem? = root?.firstChild
            while (item != null) {
                val dest = item.destination
                val pageDest: PDPageDestination? = when {
                    dest is PDPageDestination -> dest
                    item.action is PDActionGoTo -> (item.action as PDActionGoTo).destination as? PDPageDestination
                    else -> null
                }
                val targetPage = pageDest?.page ?: runCatching { item.findDestinationPage(doc) }.getOrNull()
                val idx = if (targetPage != null) doc.pages.indexOf(targetPage) else -1
                if (idx in 0 until total) collected.add(idx)
                item = item.nextSibling
            }
            if (collected.isEmpty()) {
                (0 until total).toList()
            } else {
                collected.add(0)
                collected.toList()
            }
        }
        val total = PdfEngine.loadDocumentInfo(sourceFile).pageCount
        val ranges = startPages.mapIndexed { idx, start ->
            val end = if (idx + 1 < startPages.size) startPages[idx + 1] - 1 else total - 1
            start..max(start, end)
        }
        return splitByRanges(sourceFile, ranges, outputDir, baseName)
    }

    fun compressPdf(
        sourceFile: File,
        targetFile: File,
        preset: CompressionPreset,
        imageRecompressor: ((PDDocument, PDImageXObject, CompressionPreset) -> PDImageXObject?)? = null
    ): CompressionResult {
        val origSize = sourceFile.length()
        var recompressedCount = 0
        PDDocument.load(sourceFile).use { doc ->
            doc.documentCatalog.cosObject.removeItem(COSName.METADATA)
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                page.cosObject.removeItem(COSName.THUMB)
                if (imageRecompressor != null) {
                    val res = page.resources ?: continue
                    val names = res.xObjectNames?.toList().orEmpty()
                    for (name in names) {
                        val xObj = runCatching { res.getXObject(name) }.getOrNull()
                        if (xObj is PDImageXObject) {
                            val replacement = runCatching {
                                imageRecompressor(doc, xObj, preset)
                            }.getOrNull()
                            if (replacement != null) {
                                res.put(name, replacement)
                                recompressedCount++
                            }
                        }
                    }
                }
            }
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
        return CompressionResult(
            originalBytes = origSize,
            compressedBytes = targetFile.length(),
            recompressedImages = recompressedCount
        )
    }
}
