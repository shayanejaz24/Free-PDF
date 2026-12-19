package com.example.freepdf.engine

import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfTextWord
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.max

data class StyledDocLine(
    val text: String,
    val isHeading: Boolean = false
)

/**
 * Pure on-device Phase 4 PDF conversion engine:
 * - PDF -> Plain Text (.txt)
 * - PDF -> Word (.docx) (OOXML)
 * - PDF -> Excel (.xlsx) (OOXML)
 * - PDF -> PowerPoint (.pptx) (OOXML)
 * - HTML / TXT / CSV / DOCX / XLSX -> PDF (best-effort layout)
 * - Multi-file ZIP packaging
 */
object PdfConvertEngine {

    fun exportPdfToText(sourceFile: File): String {
        PDDocument.load(sourceFile).use { doc ->
            val sb = StringBuilder()
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (i in 0 until doc.numberOfPages) {
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                val pageText = stripper.getText(doc).trim()
                if (doc.numberOfPages > 1) {
                    sb.appendLine("=== Page ${i + 1} ===")
                }
                sb.appendLine(pageText)
                if (i < doc.numberOfPages - 1) sb.appendLine()
            }
            return sb.toString().trim()
        }
    }

    fun exportPdfToDocx(sourceFile: File, outputStream: OutputStream) {
        val pageBlocks: List<List<DocxBlock>> = PDDocument.load(sourceFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            (0 until doc.numberOfPages).map { pageIdx ->
                val words = runCatching { PdfEngine.extractPageWords(sourceFile, pageIdx) }.getOrDefault(emptyList())
                if (words.isNotEmpty()) {
                    rowsToDocxBlocks(wordsToTableRows(words))
                } else {
                    stripper.startPage = pageIdx + 1
                    stripper.endPage = pageIdx + 1
                    val fallbackLines = stripper.getText(doc)
                        .lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    fallbackLines.map { DocxBlock.Paragraph(it) }
                }
            }
        }
        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
            )
            writeZipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip,
                "word/_rels/document.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"/>"""
            )

            val bodyXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
                pageBlocks.forEachIndexed { pageIdx, blocks ->
                    if (blocks.isEmpty()) {
                        append("<w:p/>")
                    } else {
                        for (block in blocks) {
                            when (block) {
                                is DocxBlock.Paragraph -> {
                                    append("<w:p><w:r><w:t xml:space=\"preserve\">")
                                    append(escapeXml(block.text))
                                    append("</w:t></w:r></w:p>")
                                }
                                is DocxBlock.Table -> {
                                    val colCount = max(1, block.rows.maxOfOrNull { it.size } ?: 1)
                                    val colWidthDxa = (9360 / colCount).coerceAtLeast(600)
                                    append("<w:tbl>")
                                    append(
                                        """<w:tblPr><w:tblW w:w="9360" w:type="dxa"/><w:tblBorders>""" +
                                            """<w:top w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """<w:left w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """<w:bottom w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """<w:right w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""" +
                                            """</w:tblBorders></w:tblPr>"""
                                    )
                                    append("<w:tblGrid>")
                                    repeat(colCount) { append("""<w:gridCol w:w="$colWidthDxa"/>""") }
                                    append("</w:tblGrid>")
                                    for (row in block.rows) {
                                        append("<w:tr>")
                                        for (cIdx in 0 until colCount) {
                                            val cellText = row.getOrNull(cIdx).orEmpty()
                                            append("""<w:tc><w:tcPr><w:tcW w:w="$colWidthDxa" w:type="dxa"/></w:tcPr>""")
                                            append("<w:p><w:r><w:t xml:space=\"preserve\">")
                                            append(escapeXml(cellText))
                                            append("</w:t></w:r></w:p></w:tc>")
                                        }
                                        append("</w:tr>")
                                    }
                                    append("</w:tbl><w:p/>")
                                }
                            }
                        }
                    }
                    if (pageIdx < pageBlocks.lastIndex) {
                        append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                    }
                }
                append("""<w:sectPr><w:pgSz w:w="12240" w:h="15840"/></w:sectPr></w:body></w:document>""")
            }
            writeZipEntry(zip, "word/document.xml", bodyXml)
        }
    }

    fun exportPdfToXlsx(sourceFile: File, outputStream: OutputStream) {
        val pageTables = PDDocument.load(sourceFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val maxPages = minOf(doc.numberOfPages, 250)
            (0 until maxPages).map { idx ->
                val words = runCatching { PdfEngine.extractPageWords(sourceFile, idx) }.getOrDefault(emptyList())
                if (words.isNotEmpty()) {
                    wordsToTableRows(words)
                } else {
                    stripper.startPage = idx + 1
                    stripper.endPage = idx + 1
                    stripper.getText(doc)
                        .lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { line -> line.split(Regex("\\s{2,}|\\t")).filter { it.isNotBlank() } }
                }
            }
        }

        val sheetCount = max(1, pageTables.size)
        ZipOutputStream(outputStream).use { zip ->
            val contentTypes = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
                append("""<Default Extension="xml" ContentType="application/xml"/>""")
                append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
                for (s in 1..sheetCount) {
                    append("""<Override PartName="/xl/worksheets/sheet$s.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
                }
                append("""</Types>""")
            }
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            val wbRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                for (s in 1..sheetCount) {
                    append("""<Relationship Id="rId$s" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$s.xml"/>""")
                }
                append("""</Relationships>""")
            }
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", wbRels)

            val wbXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
                for (s in 1..sheetCount) {
                    append("""<sheet name="Page_$s" sheetId="$s" r:id="rId$s"/>""")
                }
                append("""</sheets></workbook>""")
            }
            writeZipEntry(zip, "xl/workbook.xml", wbXml)

            for (s in 1..sheetCount) {
                val rows = pageTables.getOrNull(s - 1).orEmpty()
                val sheetXml = buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                    rows.forEachIndexed { rIdx, cols ->
                        val rowNum = rIdx + 1
                        append("""<row r="$rowNum">""")
                        cols.forEachIndexed { cIdx, cellVal ->
                            val ref = "${columnLetter(cIdx)}$rowNum"
                            append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">""")
                            append(escapeXml(cellVal))
                            append("""</t></is></c>""")
                        }
                        append("""</row>""")
                    }
                    append("""</sheetData></worksheet>""")
                }
                writeZipEntry(zip, "xl/worksheets/sheet$s.xml", sheetXml)
            }
        }
    }

    fun exportPdfToPptx(sourceFile: File, outputStream: OutputStream) {
        val pagesText = extractPagesParagraphs(sourceFile)
        val slideCount = max(1, pagesText.size)

        ZipOutputStream(outputStream).use { zip ->
            val types = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
                append("""<Default Extension="xml" ContentType="application/xml"/>""")
                append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
                append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
                append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
                for (i in 1..slideCount) {
                    append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
                }
                append("""</Types>""")
            }
            writeZipEntry(zip, "[Content_Types].xml", types)
            writeZipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
            )
            val presRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                append("""<Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
                for (i in 1..slideCount) {
                    append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
                }
                append("""</Relationships>""")
            }
            writeZipEntry(zip, "ppt/_rels/presentation.xml.rels", presRels)

            val presXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
                append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster1"/></p:sldMasterIdLst>""")
                append("""<p:sldIdLst>""")
                for (i in 1..slideCount) {
                    append("""<p:sldId id="${255 + i}" r:id="rId$i"/>""")
                }
                append("""</p:sldIdLst>""")
                append("""<p:sldSz cx="12192000" cy="6858000" type="screen16x9"/>""")
                append("""<p:notesSz cx="6858000" cy="9144000"/>""")
                append("""</p:presentation>""")
            }
            writeZipEntry(zip, "ppt/presentation.xml", presXml)

            writeZipEntry(
                zip,
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip,
                "ppt/slideMasters/slideMaster1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""
            )
            writeZipEntry(
                zip,
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip,
                "ppt/slideLayouts/slideLayout1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>"""
            )

            for (i in 1..slideCount) {
                val lines = pagesText.getOrNull(i - 1).orEmpty()
                val titleLine = lines.firstOrNull()?.take(120) ?: "Slide $i"
                val bodyLines = if (lines.size > 1) lines.drop(1) else emptyList()

                writeZipEntry(
                    zip,
                    "ppt/slides/_rels/slide$i.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""
                )

                val slideXml = buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
                    append("""<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>""")
                    // Title box
                    append("""<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""")
                    append("""<p:spPr><a:xfrm><a:off x="609600" y="381000"/><a:ext cx="10972800" cy="914400"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>""")
                    append("""<p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="2400" b="1"/><a:t>${escapeXml(titleLine)}</a:t></a:r></a:p></p:txBody></p:sp>""")
                    // Body box
                    append("""<p:sp><p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""")
                    append("""<p:spPr><a:xfrm><a:off x="609600" y="1371600"/><a:ext cx="10972800" cy="5029200"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>""")
                    append("""<p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>""")
                    if (bodyLines.isEmpty()) {
                        append("""<a:p><a:r><a:rPr lang="en-US" sz="1400"/><a:t/></a:r></a:p>""")
                    } else {
                        for (line in bodyLines.take(40)) {
                            append("""<a:p><a:r><a:rPr lang="en-US" sz="1400"/><a:t>${escapeXml(line)}</a:t></a:r></a:p>""")
                        }
                    }
                    append("""</p:txBody></p:sp>""")
                    append("""</p:spTree></p:cSld></p:sld>""")
                }
                writeZipEntry(zip, "ppt/slides/slide$i.xml", slideXml)
            }
        }
    }

    fun convertDocumentFileToPdf(
        inputFile: File,
        displayName: String,
        targetFile: File
    ) {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val styledLines: List<StyledDocLine> = when (ext) {
            "html", "htm" -> htmlToStyledLines(inputFile.readText(Charsets.UTF_8))
            "docx" -> inputFile.inputStream().use { docxZipToParagraphs(it) }.map {
                StyledDocLine(it, isHeading = false)
            }
            "xlsx" -> inputFile.inputStream().use { xlsxZipToTextRows(it) }.map { row ->
                StyledDocLine(row.joinToString("  |  "), isHeading = false)
            }
            "csv" -> inputFile.readLines(Charsets.UTF_8).map { line ->
                StyledDocLine(parseCsvRow(line).joinToString("  |  "), isHeading = false)
            }
            else -> inputFile.readLines(Charsets.UTF_8).map { line ->
                val trimmed = line.trimStart()
                if (trimmed.startsWith("#")) {
                    StyledDocLine(trimmed.trimStart('#', ' '), isHeading = true)
                } else {
                    StyledDocLine(line, isHeading = false)
                }
            }
        }
        renderStyledLinesToPdf(styledLines, displayName, targetFile)
    }

    fun htmlToStyledLines(html: String): List<StyledDocLine> {
        val cleaned = html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|tr|h1|h2|h3|h4|h5|h6|blockquote)>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("(?i)<td[^>]*>"), "  |  ")
            .replace(Regex("(?i)<h[1-3][^>]*>"), "\n##HEADING##")
            .replace(Regex("<[^>]+>"), " ")
        val decoded = decodeHtmlEntities(cleaned)
        return decoded.lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                if (line.startsWith("##HEADING##")) {
                    StyledDocLine(line.removePrefix("##HEADING##").trim(), isHeading = true)
                } else {
                    StyledDocLine(line, isHeading = false)
                }
            }
    }

    fun docxZipToParagraphs(inputStream: InputStream): List<String> {
        var docXmlBytes: ByteArray? = null
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    docXmlBytes = zip.readBytes()
                    break
                }
                entry = zip.nextEntry
            }
        }
        val bytes = docXmlBytes ?: error("Not a valid .docx file (missing word/document.xml).")
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(bytes))
        val pNodes = doc.getElementsByTagName("w:p")
        val paragraphs = mutableListOf<String>()
        for (i in 0 until pNodes.length) {
            val pText = pNodes.item(i).textContent?.trim().orEmpty()
            if (pText.isNotEmpty()) paragraphs.add(pText)
        }
        return paragraphs
    }

    fun xlsxZipToTextRows(inputStream: InputStream): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "xl/sharedStrings.xml" || entry.name.startsWith("xl/worksheets/sheet")) {
                    entries[entry.name] = zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        val sharedStrings = mutableListOf<String>()
        entries["xl/sharedStrings.xml"]?.let { ssBytes ->
            val ssDoc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                .newDocumentBuilder()
                .parse(ByteArrayInputStream(ssBytes))
            val siNodes = ssDoc.getElementsByTagName("si")
            for (i in 0 until siNodes.length) {
                sharedStrings.add(siNodes.item(i).textContent.orEmpty())
            }
        }

        val sheetNames = entries.keys.filter { it.startsWith("xl/worksheets/sheet") }.sorted()
        if (sheetNames.isEmpty()) error("Not a valid .xlsx file (no worksheets found).")

        val rowsOut = mutableListOf<List<String>>()
        for (sheetName in sheetNames) {
            val xml = entries[sheetName] ?: continue
            val sDoc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
                .newDocumentBuilder()
                .parse(ByteArrayInputStream(xml))
            val rowNodes = sDoc.getElementsByTagName("row")
            for (r in 0 until rowNodes.length) {
                val rowEl = rowNodes.item(r)
                val rowCells = mutableListOf<String>()
                val children = rowEl.childNodes
                for (c in 0 until children.length) {
                    val cell = children.item(c)
                    if (cell.nodeName != "c") continue
                    val typeAttr = cell.attributes?.getNamedItem("t")?.nodeValue.orEmpty()
                    val rawVal = cell.textContent?.trim().orEmpty()
                    val resolved = when (typeAttr) {
                        "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: rawVal
                        else -> rawVal
                    }
                    if (resolved.isNotEmpty()) rowCells.add(resolved)
                }
                if (rowCells.isNotEmpty()) rowsOut.add(rowCells)
            }
        }
        return rowsOut
    }

    fun zipFiles(files: List<File>, outputStream: OutputStream) {
        ZipOutputStream(outputStream).use { zip ->
            val usedNames = mutableSetOf<String>()
            for (file in files) {
                if (!file.exists()) continue
                var name = file.name
                var n = 2
                while (!usedNames.add(name)) {
                    val dot = file.name.lastIndexOf('.')
                    name = if (dot > 0) {
                        "${file.name.substring(0, dot)}_$n${file.name.substring(dot)}"
                    } else {
                        "${file.name}_$n"
                    }
                    n++
                }
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun renderStyledLinesToPdf(
        lines: List<StyledDocLine>,
        title: String,
        targetFile: File
    ) {
        PDDocument().use { doc ->
            doc.documentInformation.title = title
            val box = PDRectangle.LETTER
            val marginX = 52f
            val topY = box.height - 54f
            val bottomY = 50f
            val usableWidth = box.width - marginX * 2

            var page = PDPage(box)
            doc.addPage(page)
            var cs = PDPageContentStream(doc, page)
            var cursorY = topY

            fun newPage() {
                cs.close()
                page = PDPage(box)
                doc.addPage(page)
                cs = PDPageContentStream(doc, page)
                cursorY = topY
            }

            val effectiveLines = lines.ifEmpty { listOf(StyledDocLine("(Empty document)")) }
            for (item in effectiveLines) {
                val font = PdfFontProvider.resolveFontForText(
                    doc = doc,
                    text = item.text,
                    preferredFamily = PdfFontFamily.HELVETICA,
                    bold = item.isHeading
                )
                val fontSize = if (item.isHeading) 14f else 11f
                val leading = fontSize * 1.38f
                if (item.isHeading && cursorY < topY - 12f) cursorY -= 6f

                val encodable = PdfFontProvider.filterEncodableText(font, item.text)
                val wrapped = wrapLine(encodable, font, fontSize, usableWidth)
                for (wLine in wrapped) {
                    if (cursorY - leading < bottomY) newPage()
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.setNonStrokingColor(20, 28, 45)
                    cs.newLineAtOffset(marginX, cursorY)
                    cs.showText(wLine)
                    cs.endText()
                    cursorY -= leading
                }
                cursorY -= 3f
            }
            cs.close()
            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    private fun wrapLine(text: String, font: PDFont, fontSize: Float, maxWidth: Float): List<String> {
        if (text.isBlank()) return listOf("")
        val words = text.split(' ')
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (w in words) {
            val candidate = if (cur.isEmpty()) w else "$cur $w"
            val width = runCatching { (font.getStringWidth(candidate) / 1000f) * fontSize }.getOrDefault(maxWidth)
            if (width > maxWidth && cur.isNotEmpty()) {
                out.add(cur.toString())
                cur.clear()
                cur.append(w)
            } else if (width > maxWidth && cur.isEmpty()) {
                // Break long unbroken tokens (such as CJK sentences or long URLs)
                var tokenBuf = StringBuilder()
                for (ch in w) {
                    val next = "$tokenBuf$ch"
                    val wPx = runCatching { (font.getStringWidth(next) / 1000f) * fontSize }.getOrDefault(0f)
                    if (wPx > maxWidth && tokenBuf.isNotEmpty()) {
                        out.add(tokenBuf.toString())
                        tokenBuf = StringBuilder().append(ch)
                    } else {
                        tokenBuf.append(ch)
                    }
                }
                cur.append(tokenBuf)
            } else {
                cur.clear()
                cur.append(candidate)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun extractPagesParagraphs(sourceFile: File): List<List<String>> {
        PDDocument.load(sourceFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            return (0 until doc.numberOfPages).map { idx ->
                stripper.startPage = idx + 1
                stripper.endPage = idx + 1
                stripper.getText(doc)
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
        }
    }

    private sealed interface DocxBlock {
        data class Paragraph(val text: String) : DocxBlock
        data class Table(val rows: List<List<String>>) : DocxBlock
    }

    private fun rowsToDocxBlocks(rows: List<List<String>>): List<DocxBlock> {
        val out = mutableListOf<DocxBlock>()
        val tableBuffer = mutableListOf<List<String>>()

        fun flushTable() {
            if (tableBuffer.size >= 2) {
                out.add(DocxBlock.Table(tableBuffer.toList()))
            } else {
                for (row in tableBuffer) {
                    val joined = row.filter { it.isNotBlank() }.joinToString("  |  ")
                    if (joined.isNotBlank()) out.add(DocxBlock.Paragraph(joined))
                }
            }
            tableBuffer.clear()
        }

        for (row in rows) {
            val populatedCols = row.count { it.isNotBlank() }
            if (populatedCols >= 2) {
                tableBuffer.add(row)
            } else {
                flushTable()
                val text = row.firstOrNull { it.isNotBlank() }.orEmpty()
                if (text.isNotBlank()) out.add(DocxBlock.Paragraph(text))
            }
        }
        flushTable()
        return out
    }

    internal fun wordsToTableRows(words: List<PdfTextWord>): List<List<String>> {
        val sorted = words.sortedWith(compareBy<PdfTextWord> { (it.bounds.top + it.bounds.bottom) / 2f }.thenBy { it.bounds.left })
        val lines = mutableListOf<MutableList<PdfTextWord>>()
        for (w in sorted) {
            val midY = (w.bounds.top + w.bounds.bottom) / 2f
            val h = max(0.008f, w.bounds.bottom - w.bounds.top)
            val row = lines.lastOrNull { line ->
                val refMidY = line.map { (it.bounds.top + it.bounds.bottom) / 2f }.average().toFloat()
                abs(midY - refMidY) <= max(0.014f, h * 0.65f)
            }
            if (row != null) row.add(w) else lines.add(mutableListOf(w))
        }

        // First segment each line into spatial cell runs (gap > 0.032 normalized units = new cell)
        data class CellSpan(val leftX: Float, val text: String)
        val rowSpans: List<List<CellSpan>> = lines.map { rowWords ->
            val ordered = rowWords.sortedBy { it.bounds.left }
            val spans = mutableListOf<CellSpan>()
            val curText = StringBuilder()
            var spanLeft = -1f
            var prevRight = -1f
            for (w in ordered) {
                if (prevRight >= 0f && (w.bounds.left - prevRight) > 0.032f) {
                    val t = curText.toString().trim()
                    if (t.isNotEmpty()) spans.add(CellSpan(spanLeft, t))
                    curText.clear()
                    spanLeft = w.bounds.left
                } else {
                    if (spanLeft < 0f) spanLeft = w.bounds.left
                    if (curText.isNotEmpty()) curText.append(' ')
                }
                curText.append(w.text)
                prevRight = w.bounds.right
            }
            val tail = curText.toString().trim()
            if (tail.isNotEmpty() && spanLeft >= 0f) {
                spans.add(CellSpan(spanLeft, tail))
            }
            spans
        }

        // Cluster page-wide X-column anchors from multi-cell rows so sparse rows stay column-aligned
        val multiCellSpans = rowSpans.filter { it.size >= 2 }.flatten().sortedBy { it.leftX }
        val colAnchors = mutableListOf<Float>()
        for (sp in multiCellSpans) {
            val matchingIdx = colAnchors.indexOfFirst { anchor -> abs(anchor - sp.leftX) <= 0.055f }
            if (matchingIdx >= 0) {
                colAnchors[matchingIdx] = (colAnchors[matchingIdx] + sp.leftX) / 2f
            } else {
                colAnchors.add(sp.leftX)
            }
        }
        colAnchors.sort()

        if (colAnchors.size < 2) {
            return rowSpans.map { spans -> spans.map { it.text } }
        }

        return rowSpans.map { spans ->
            val aligned = MutableList(colAnchors.size) { "" }
            for (sp in spans) {
                var bestIdx = 0
                var bestDist = Float.MAX_VALUE
                colAnchors.forEachIndexed { idx, anchor ->
                    val d = abs(anchor - sp.leftX)
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = idx
                    }
                }
                aligned[bestIdx] = if (aligned[bestIdx].isEmpty()) {
                    sp.text
                } else {
                    "${aligned[bestIdx]} ${sp.text}"
                }
            }
            // Trim trailing empty cells while preserving intermediate blank column placeholders
            while (aligned.size > 1 && aligned.last().isEmpty()) {
                aligned.removeAt(aligned.lastIndex)
            }
            aligned
        }
    }

    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    cells.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        cells.add(cur.toString().trim())
        return cells
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    private fun columnLetter(zeroBasedIndex: Int): String {
        var idx = zeroBasedIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String {
        return buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> if (ch.code >= 32 || ch == '\t') append(ch)
                }
            }
        }
    }
}
