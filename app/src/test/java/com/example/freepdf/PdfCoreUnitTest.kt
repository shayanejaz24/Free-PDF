package com.example.freepdf

import com.example.freepdf.engine.PagePlanEntry
import com.example.freepdf.engine.PdfAnnotationEngine
import com.example.freepdf.engine.PdfContentEditEngine
import com.example.freepdf.engine.PdfConvertEngine
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfOrganizeEngine
import com.example.freepdf.engine.PdfOcrAndCompareEngine
import com.example.freepdf.engine.UndoRedoEngine
import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.CompressionPreset
import com.example.freepdf.model.DiffKind
import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.MarkupKind
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PageDimension
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfBookmarkNode
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEditAction
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.PdfTextWord
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.ShapeKind
import com.example.freepdf.model.WatermarkConfig
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

class PdfCoreUnitTest {

    @Test
    fun normalizeRotation_wrapsNegativeAndMultiTurnAngles() {
        assertEquals(0, PdfEngine.normalizeRotation(0))
        assertEquals(90, PdfEngine.normalizeRotation(90))
        assertEquals(270, PdfEngine.normalizeRotation(-90))
        assertEquals(0, PdfEngine.normalizeRotation(360))
        assertEquals(180, PdfEngine.normalizeRotation(540))
    }

    @Test
    fun rotateNormalizedRect_transformsCoordinatesClockwise() {
        val rect = NormalizedRect(left = 0.1f, top = 0.2f, right = 0.3f, bottom = 0.4f)
        val rot90 = PdfEngine.rotateNormalizedRect(rect, 90)
        assertEquals(0.6f, rot90.left, 0.001f)
        assertEquals(0.1f, rot90.top, 0.001f)
        assertEquals(0.8f, rot90.right, 0.001f)
        assertEquals(0.3f, rot90.bottom, 0.001f)

        val rot180 = PdfEngine.rotateNormalizedRect(rect, 180)
        assertEquals(0.7f, rot180.left, 0.001f)
        assertEquals(0.6f, rot180.top, 0.001f)
        assertEquals(0.9f, rot180.right, 0.001f)
        assertEquals(0.8f, rot180.bottom, 0.001f)

        assertEquals(rect, PdfEngine.rotateNormalizedRect(rect, 360))
    }

    @Test
    fun findMatchesInWords_findsMultiWordPhraseAndMergesSameLineRects() {
        val words = listOf(
            PdfTextWord("Privacy", NormalizedRect(0.1f, 0.1f, 0.2f, 0.14f)),
            PdfTextWord("first", NormalizedRect(0.22f, 0.1f, 0.3f, 0.14f)),
            PdfTextWord("PDF", NormalizedRect(0.32f, 0.1f, 0.4f, 0.14f)),
            PdfTextWord("editor", NormalizedRect(0.42f, 0.1f, 0.52f, 0.14f))
        )
        val matches = PdfEngine.findMatchesInWords(0, words, "first pdf")
        assertEquals(1, matches.size)
        assertEquals(0, matches.first().pageIndex)
        assertEquals(1, matches.first().rects.size)
        assertEquals(0.22f, matches.first().rects.first().left, 0.001f)
        assertEquals(0.4f, matches.first().rects.first().right, 0.001f)
    }

    @Test
    fun undoRedoEngine_reversesAndReappliesRotationsBookmarksAnnotationsAndForms() {
        val baseTab = PdfDocumentTab(
            id = "tab-1",
            displayName = "test.pdf",
            workingFilePath = "/tmp/test.pdf",
            fileSizeBytes = 1024L,
            pageCount = 3,
            pageSizes = listOf(
                PageDimension(612f, 792f),
                PageDimension(612f, 792f),
                PageDimension(612f, 792f)
            )
        )

        val rotated = UndoRedoEngine.executeAction(
            baseTab,
            PdfEditAction.RotatePage(pageIndex = 1, previousDelta = 0, newDelta = 90)
        )
        assertEquals(90, rotated.extraRotationForPage(1))
        assertEquals(792f, rotated.effectiveSizeForPage(1).widthPt, 0.01f)
        assertEquals(612f, rotated.effectiveSizeForPage(1).heightPt, 0.01f)
        assertTrue(rotated.canUndo)
        assertFalse(rotated.canRedo)
        assertTrue(rotated.isDirty)

        val stamp = PdfAnnotation.Stamp(
            id = "ann-1",
            pageIndex = 0,
            bounds = NormalizedRect(0.2f, 0.2f, 0.45f, 0.28f),
            label = "APPROVED"
        )
        val withStamp = UndoRedoEngine.executeAction(rotated, PdfEditAction.AddAnnotation(stamp))
        assertEquals(1, withStamp.annotations.size)

        val formField = PdfFormFieldItem(
            id = "fld-1",
            name = "FullName",
            pageIndex = 0,
            type = FormFieldType.TEXT,
            bounds = NormalizedRect(0.1f, 0.4f, 0.5f, 0.45f),
            isCustomCreated = true
        )
        val withForm = UndoRedoEngine.executeAction(withStamp, PdfEditAction.AddFormField(formField))
        val filledForm = UndoRedoEngine.executeAction(
            withForm,
            PdfEditAction.UpdateFormFieldValue(
                fieldId = "fld-1",
                previousValue = "",
                previousChecked = false,
                newValue = "Ada Lovelace",
                newChecked = false
            )
        )
        assertEquals("Ada Lovelace", filledForm.formFields.first().value)

        val undoneFill = UndoRedoEngine.undo(filledForm)
        assertEquals("", undoneFill.formFields.first().value)

        val undoneField = UndoRedoEngine.undo(undoneFill)
        assertTrue(undoneField.formFields.isEmpty())

        val undoneStamp = UndoRedoEngine.undo(undoneField)
        assertTrue(undoneStamp.annotations.isEmpty())

        val redoneStamp = UndoRedoEngine.redo(undoneStamp)
        assertEquals(1, redoneStamp.annotations.size)
    }

    @Test
    fun undoRedoEngine_supportsPhase3TextEditsImagesWatermarksLinksAndSnapshots() {
        val emb = PdfEmbeddedImageItem(
            id = "emb_0_0",
            pageIndex = 0,
            originalBounds = NormalizedRect(0.1f, 0.1f, 0.4f, 0.3f),
            currentBounds = NormalizedRect(0.1f, 0.1f, 0.4f, 0.3f)
        )
        val tab = PdfDocumentTab(
            id = "t3",
            displayName = "phase3.pdf",
            workingFilePath = "/tmp/v1.pdf",
            fileSizeBytes = 2048L,
            pageCount = 2,
            embeddedImages = listOf(emb),
            pageSizes = listOf(PageDimension(612f, 792f), PageDimension(612f, 792f))
        )

        val textEdit = PdfTextBlockEdit(
            id = "te1",
            pageIndex = 0,
            originalBounds = NormalizedRect(0.1f, 0.2f, 0.5f, 0.24f),
            currentBounds = NormalizedRect(0.1f, 0.2f, 0.5f, 0.24f),
            originalText = "Old Headline",
            newText = "Updated Headline",
            fontFamily = PdfFontFamily.TIMES_ROMAN,
            fontSizePt = 16f
        )
        val s1 = UndoRedoEngine.executeAction(tab, PdfEditAction.AddTextEdit(textEdit))
        assertEquals("Updated Headline", s1.textBlockEdits.first().newText)

        val movedEmb = emb.copy(currentBounds = NormalizedRect(0.25f, 0.25f, 0.55f, 0.45f))
        val s2 = UndoRedoEngine.executeAction(s1, PdfEditAction.UpdateEmbeddedImage(emb, movedEmb))
        assertEquals(0.25f, s2.embeddedImages.first().currentBounds.left, 0.001f)

        val hf = HeaderFooterConfig(pageNumberEnabled = true, batesEnabled = true, batesPrefix = "EX-")
        val s3 = UndoRedoEngine.executeAction(s2, PdfEditAction.SetHeaderFooter(s2.headerFooter, hf))
        assertTrue(s3.headerFooter.batesEnabled)

        val wm = WatermarkConfig(enabled = true, text = "DRAFT")
        val s4 = UndoRedoEngine.executeAction(s3, PdfEditAction.SetWatermark(s3.watermark, wm))
        assertTrue(s4.watermark.enabled)

        val link = PdfLinkItem(
            id = "l1",
            pageIndex = 0,
            bounds = NormalizedRect(0.1f, 0.5f, 0.35f, 0.54f),
            label = "Go to p.2",
            target = LinkTarget.InternalPage(1),
            isCustomCreated = true
        )
        val s5 = UndoRedoEngine.executeAction(s4, PdfEditAction.AddLink(link))
        assertEquals(1, s5.links.size)

        val s6 = UndoRedoEngine.executeAction(
            s5,
            PdfEditAction.ReplaceWorkingFileSnapshot(
                label = "Insert blank page",
                previousFilePath = "/tmp/v1.pdf",
                previousFileSizeBytes = 2048L,
                previousPageCount = 2,
                previousCurrentPage = 0,
                previousPageSizes = s5.pageSizes,
                previousPageRotations = emptyMap(),
                newFilePath = "/tmp/v2.pdf",
                newFileSizeBytes = 2560L,
                newPageCount = 3,
                newCurrentPage = 1,
                newPageSizes = s5.pageSizes + PageDimension(612f, 792f),
                newPageRotations = emptyMap()
            )
        )
        assertEquals(3, s6.pageCount)
        assertEquals("/tmp/v2.pdf", s6.workingFilePath)

        val undoneSnap = UndoRedoEngine.undo(s6)
        assertEquals(2, undoneSnap.pageCount)
        assertEquals("/tmp/v1.pdf", undoneSnap.workingFilePath)

        val redoneSnap = UndoRedoEngine.redo(undoneSnap)
        assertEquals(3, redoneSnap.pageCount)
    }

    @Test
    fun groupWordsIntoLineBlocks_clustersSameBaselineAndEstimatesFontSize() {
        val words = listOf(
            PdfTextWord("Hello", NormalizedRect(0.1f, 0.10f, 0.18f, 0.13f)),
            PdfTextWord("World", NormalizedRect(0.20f, 0.102f, 0.29f, 0.132f)),
            PdfTextWord("Second", NormalizedRect(0.1f, 0.20f, 0.21f, 0.22f)),
            PdfTextWord("Line", NormalizedRect(0.23f, 0.20f, 0.30f, 0.22f))
        )
        val lines = PdfContentEditEngine.groupWordsIntoLineBlocks(words, pageHeightPt = 792f)
        assertEquals(2, lines.size)
        assertEquals("Hello World", lines[0].text)
        assertEquals("Second Line", lines[1].text)
        assertTrue(lines[0].estimatedFontSizePt > lines[1].estimatedFontSizePt)
    }

    @Test
    fun pdfContentEditEngine_insertDeleteReplaceCropPagesAndLinksRoundTrip() {
        val tempDir = Files.createTempDirectory("freepdf_p3_test").toFile()
        val src = File(tempDir, "src.pdf")
        val rep = File(tempDir, "rep.pdf")
        val withBlank = File(tempDir, "with_blank.pdf")
        val afterDelete = File(tempDir, "after_delete.pdf")
        val afterReplace = File(tempDir, "after_replace.pdf")
        val afterCrop = File(tempDir, "after_crop.pdf")
        val withLinksAndBg = File(tempDir, "links_bg.pdf")

        try {
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.LETTER))
                doc.addPage(PDPage(PDRectangle.LETTER))
                doc.save(src)
            }
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.A4))
                doc.save(rep)
            }

            // 1. Insert blank page after page 0
            PdfContentEditEngine.insertBlankPage(src, withBlank, insertAfterIndex = 0)
            assertEquals(3, PdfEngine.loadDocumentInfo(withBlank).pageCount)

            // 2. Delete page 1
            PdfContentEditEngine.deletePage(withBlank, afterDelete, pageIndex = 1)
            assertEquals(2, PdfEngine.loadDocumentInfo(afterDelete).pageCount)

            // 3. Replace page 1 with A4 page from rep.pdf
            PdfContentEditEngine.replacePageFromPdf(afterDelete, rep, afterReplace, pageIndex = 1)
            val replacedInfo = PdfEngine.loadDocumentInfo(afterReplace)
            assertEquals(2, replacedInfo.pageCount)
            assertEquals(PDRectangle.A4.width, replacedInfo.pageSizes[1].widthPt, 1f)

            // 4. Crop page 0 by 10% on each edge
            PdfContentEditEngine.cropPages(
                sourceFile = afterReplace,
                targetFile = afterCrop,
                pageIndexOrNull = 0,
                leftInsetFraction = 0.1f,
                topInsetFraction = 0.1f,
                rightInsetFraction = 0.1f,
                bottomInsetFraction = 0.1f
            )
            val croppedInfo = PdfEngine.loadDocumentInfo(afterCrop)
            assertEquals(PDRectangle.LETTER.width * 0.8f, croppedInfo.pageSizes[0].widthPt, 1f)
            assertEquals(PDRectangle.LETTER.height * 0.8f, croppedInfo.pageSizes[0].heightPt, 1f)

            // 5. Save Background tint + URL and Internal links, then reload and verify links
            val links = listOf(
                PdfLinkItem(
                    id = "url1",
                    pageIndex = 0,
                    bounds = NormalizedRect(0.1f, 0.2f, 0.4f, 0.25f),
                    label = "FreePDF",
                    target = LinkTarget.ExternalUrl("https://example.org"),
                    isCustomCreated = true
                ),
                PdfLinkItem(
                    id = "int1",
                    pageIndex = 0,
                    bounds = NormalizedRect(0.1f, 0.3f, 0.4f, 0.35f),
                    label = "Jump to Page 2",
                    target = LinkTarget.InternalPage(1),
                    isCustomCreated = true
                )
            )
            withLinksAndBg.outputStream().use { out ->
                PdfEngine.saveEditedPdf(
                    sourceFile = afterCrop,
                    outputStream = out,
                    extraPageRotations = emptyMap(),
                    userBookmarks = emptyList(),
                    background = BackgroundConfig(enabled = true, colorArgb = 0xFFFEF9C3L, opacity = 0.4f),
                    links = links
                )
            }
            val reloaded = PdfEngine.loadDocumentInfo(withLinksAndBg)
            assertEquals(2, reloaded.links.size)
            assertTrue(reloaded.links.any { it.target == LinkTarget.ExternalUrl("https://example.org") })
            assertTrue(reloaded.links.any { it.target == LinkTarget.InternalPage(1) })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pdfEngine_loadAndSaveRotationsBookmarksAnnotationsAndFormsRoundTrip() {
        val tempDir = Files.createTempDirectory("freepdf_test").toFile()
        val sourcePdf = File(tempDir, "source.pdf")
        val editedPdf = File(tempDir, "edited.pdf")

        try {
            PDDocument().use { doc ->
                doc.documentInformation.title = "RoundTrip Spec"
                doc.addPage(PDPage(PDRectangle.LETTER))
                doc.addPage(PDPage(PDRectangle.A4))
                doc.save(sourcePdf)
            }

            val parsed = PdfEngine.loadDocumentInfo(sourcePdf)
            assertEquals(2, parsed.pageCount)
            assertEquals("RoundTrip Spec", parsed.metadata.title)

            val annotations = listOf(
                PdfAnnotation.TextMarkup(
                    id = "m1",
                    pageIndex = 0,
                    kind = MarkupKind.HIGHLIGHT,
                    rects = listOf(NormalizedRect(0.1f, 0.1f, 0.4f, 0.14f))
                ),
                PdfAnnotation.Ink(
                    id = "i1",
                    pageIndex = 0,
                    strokes = listOf(listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.35f, 0.25f)))
                ),
                PdfAnnotation.Shape(
                    id = "s1",
                    pageIndex = 0,
                    shapeKind = ShapeKind.ARROW,
                    start = NormalizedPoint(0.1f, 0.3f),
                    end = NormalizedPoint(0.4f, 0.35f)
                ),
                PdfAnnotation.StickyNote(
                    id = "n1",
                    pageIndex = 0,
                    position = NormalizedPoint(0.6f, 0.2f),
                    comment = "Check section 2"
                )
            )

            editedPdf.outputStream().use { out ->
                PdfEngine.saveEditedPdf(
                    sourceFile = sourcePdf,
                    outputStream = out,
                    extraPageRotations = mapOf(0 to 90),
                    userBookmarks = listOf(
                        PdfBookmarkNode("u-1", "Saved Bookmark", pageIndex = 1, isUserAdded = true)
                    ),
                    annotations = annotations,
                    formFields = emptyList(),
                    flattenForms = false
                )
            }

            val reloaded = PdfEngine.loadDocumentInfo(editedPdf)
            assertEquals(2, reloaded.pageCount)
            assertTrue(reloaded.pageSizes[0].widthPt > reloaded.pageSizes[0].heightPt)
            assertTrue(reloaded.outline.any { it.title == "Saved Bookmark" && it.pageIndex == 1 })

            PDDocument.load(editedPdf).use { doc ->
                assertTrue(doc.getPage(0).annotations.any { it.contents == "Check section 2" })
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pdfRectCoordinateConversion_roundTripsCleanly() {
        val pageBox = PDRectangle.LETTER
        val norm = NormalizedRect(0.2f, 0.25f, 0.6f, 0.45f)
        val pdfRect = PdfAnnotationEngine.normalizedToPdfRect(norm, pageBox)
        val back = PdfAnnotationEngine.pdfRectToNormalized(pdfRect, pageBox)
        assertEquals(norm.left, back.left, 0.001f)
        assertEquals(norm.top, back.top, 0.001f)
        assertEquals(norm.right, back.right, 0.001f)
        assertEquals(norm.bottom, back.bottom, 0.001f)
    }

    @Test
    fun pdfOrganizeEngine_pageManagerSplitAndCompressRoundTrip() {
        val tempDir = Files.createTempDirectory("freepdf_p4_org").toFile()
        val src = File(tempDir, "src.pdf")
        val organized = File(tempDir, "organized.pdf")
        val extracted = File(tempDir, "extracted.pdf")
        val compressed = File(tempDir, "compressed.pdf")

        try {
            // Create 4-page PDF with distinct sizes + outline bookmarks on page 0 and page 2
            PDDocument().use { doc ->
                val p0 = PDPage(PDRectangle.LETTER)
                val p1 = PDPage(PDRectangle.A4)
                val p2 = PDPage(PDRectangle.LEGAL)
                val p3 = PDPage(PDRectangle.LETTER)
                doc.addPage(p0)
                doc.addPage(p1)
                doc.addPage(p2)
                doc.addPage(p3)

                val outline = PDDocumentOutline()
                val bm1 = PDOutlineItem().apply {
                    title = "Chapter 1"
                    destination = PDPageFitDestination().apply { page = p0 }
                }
                val bm2 = PDOutlineItem().apply {
                    title = "Chapter 2"
                    destination = PDPageFitDestination().apply { page = p2 }
                }
                outline.addLast(bm1)
                outline.addLast(bm2)
                doc.documentCatalog.documentOutline = outline
                doc.documentCatalog.cosObject.setString(COSName.METADATA, "dummy-meta")
                doc.save(src)
            }

            // 1. Page Manager: reorder [2, 0], duplicate 0, rotate index 0 CW 90, delete 1 & 3
            PdfOrganizeEngine.applyPageManagerPlan(
                sourceFile = src,
                targetFile = organized,
                pagePlan = listOf(
                    PagePlanEntry(sourcePageIndex = 2, extraRotationCw = 90),
                    PagePlanEntry(sourcePageIndex = 0),
                    PagePlanEntry(sourcePageIndex = 0)
                )
            )
            val orgInfo = PdfEngine.loadDocumentInfo(organized)
            assertEquals(3, orgInfo.pageCount)
            assertTrue(orgInfo.pageSizes[0].widthPt > orgInfo.pageSizes[0].heightPt)

            // 2. Extract pages [1, 3]
            PdfOrganizeEngine.extractPages(src, extracted, listOf(1, 3))
            val extInfo = PdfEngine.loadDocumentInfo(extracted)
            assertEquals(2, extInfo.pageCount)
            assertEquals(PDRectangle.A4.width, extInfo.pageSizes[0].widthPt, 1f)

            // 3. Split by ranges
            val ranges = PdfOrganizeEngine.parsePageRanges("1-2, 3-4", 4)
            val rangeParts = PdfOrganizeEngine.splitByRanges(src, ranges, File(tempDir, "split_rng"))
            assertEquals(2, rangeParts.size)
            assertEquals(2, PdfEngine.loadDocumentInfo(rangeParts[0]).pageCount)
            assertEquals(2, PdfEngine.loadDocumentInfo(rangeParts[1]).pageCount)

            // 4. Split every N pages
            val fixedParts = PdfOrganizeEngine.splitByFixedPageCount(organized, 2, File(tempDir, "split_fix"))
            assertEquals(2, fixedParts.size)
            assertEquals(1, PdfEngine.loadDocumentInfo(fixedParts[1]).pageCount)

            // 5. Split by max size (bytes): bulky pages with high-entropy content split across parts
            val bulkyPdf = File(tempDir, "bulky.pdf")
            PDDocument().use { doc ->
                repeat(3) { pageNum ->
                    val rng = java.util.Random(1000L + pageNum)
                    val p = PDPage(PDRectangle.LETTER)
                    doc.addPage(p)
                    com.tom_roush.pdfbox.pdmodel.PDPageContentStream(doc, p).use { cs ->
                        for (k in 0 until 2200) {
                            val x1 = 20f + rng.nextFloat() * 550f
                            val y1 = 20f + rng.nextFloat() * 740f
                            val x2 = 20f + rng.nextFloat() * 550f
                            val y2 = 20f + rng.nextFloat() * 740f
                            cs.moveTo(x1, y1)
                            cs.lineTo(x2, y2)
                            cs.stroke()
                        }
                    }
                }
                doc.save(bulkyPdf)
            }
            val sizeParts = PdfOrganizeEngine.splitByMaxSizeBytes(bulkyPdf, 16_384L, File(tempDir, "split_sz"))
            assertTrue("Expected >= 2 split parts, got ${sizeParts.size}", sizeParts.size >= 2)
            assertEquals(3, sizeParts.sumOf { PdfEngine.loadDocumentInfo(it).pageCount })

            // 6. Split by bookmarks (page 0..1 and page 2..3)
            val bmParts = PdfOrganizeEngine.splitByBookmarks(src, File(tempDir, "split_bm"))
            assertEquals(2, bmParts.size)
            assertEquals(2, PdfEngine.loadDocumentInfo(bmParts[0]).pageCount)
            assertEquals(2, PdfEngine.loadDocumentInfo(bmParts[1]).pageCount)

            // 7. Compress strips metadata
            val cmpRes = PdfOrganizeEngine.compressPdf(src, compressed, CompressionPreset.LOW)
            assertTrue(cmpRes.compressedBytes > 0L)
            PDDocument.load(compressed).use { doc ->
                assertFalse(doc.documentCatalog.cosObject.containsKey(COSName.METADATA))
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pdfConvertEngine_htmlParsingAndZipDeduplicationWork() {
        val tempDir = Files.createTempDirectory("freepdf_p4_conv").toFile()
        val f1 = File(tempDir, "a.txt").apply { writeText("hello") }
        val f2 = File(tempDir, "b.txt").apply { writeText("world") }

        try {
            // HTML styled lines parser
            val htmlLines = PdfConvertEngine.htmlToStyledLines(
                "<html><body><h1>Title &amp; Scope</h1><p>Line one<br/>Line two</p></body></html>"
            )
            assertTrue(htmlLines.any { it.isHeading && it.text == "Title & Scope" })
            assertTrue(htmlLines.any { !it.isHeading && it.text == "Line one" })

            // ZIP utility deduplicates colliding names
            val zipOut = ByteArrayOutputStream()
            PdfConvertEngine.zipFiles(listOf(f1, f1, f2), zipOut)
            val zippedNames = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(zipOut.toByteArray())).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    zippedNames.add(e.name)
                    e = zip.nextEntry
                }
            }
            assertEquals(listOf("a.txt", "a_2.txt", "b.txt"), zippedNames)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun phase5_computeLineDiffAndRedactionUndoRedoWorkCorrectly() {
        val diff = PdfOcrAndCompareEngine.computeLineDiff(
            leftLines = listOf("Alpha", "Old Clause", "Gamma"),
            rightLines = listOf("Alpha", "Revised Clause", "Gamma", "Delta")
        )
        assertEquals(2, diff.count { it.kind == DiffKind.UNCHANGED })
        assertTrue(diff.any { it.kind == DiffKind.REMOVED && it.text == "Old Clause" })
        assertTrue(diff.any { it.kind == DiffKind.ADDED && it.text == "Revised Clause" })
        assertTrue(diff.any { it.kind == DiffKind.ADDED && it.text == "Delta" })

        val baseTab = PdfDocumentTab(
            id = "tab-redact",
            displayName = "redact.pdf",
            workingFilePath = "/tmp/redact.pdf",
            fileSizeBytes = 512L,
            pageCount = 1,
            pageSizes = listOf(PageDimension(612f, 792f))
        )
        val mark = RedactionMark(
            id = "red-1",
            pageIndex = 0,
            bounds = NormalizedRect(0.1f, 0.2f, 0.4f, 0.25f)
        )
        val added = UndoRedoEngine.executeAction(baseTab, PdfEditAction.AddRedactionMark(mark))
        assertEquals(1, added.redactionMarks.size)

        val resized = mark.copy(bounds = NormalizedRect(0.15f, 0.22f, 0.5f, 0.30f))
        val updated = UndoRedoEngine.executeAction(added, PdfEditAction.UpdateRedactionMark(mark, resized))
        assertEquals(0.15f, updated.redactionMarks.first().bounds.left, 0.001f)

        val undoneResize = UndoRedoEngine.undo(updated)
        assertEquals(0.1f, undoneResize.redactionMarks.first().bounds.left, 0.001f)

        val undone = UndoRedoEngine.undo(undoneResize)
        assertTrue(undone.redactionMarks.isEmpty())
        val redone = UndoRedoEngine.redo(undone)
        assertEquals(1, redone.redactionMarks.size)
    }

    @Test
    fun pdfConvertEngine_wordsToTableRowsAlignsSparseColumns() {
        val words = listOf(
            PdfTextWord("Item", NormalizedRect(0.10f, 0.10f, 0.18f, 0.13f)),
            PdfTextWord("Qty", NormalizedRect(0.45f, 0.10f, 0.51f, 0.13f)),
            PdfTextWord("Total", NormalizedRect(0.75f, 0.10f, 0.83f, 0.13f)),
            PdfTextWord("Subtotal", NormalizedRect(0.10f, 0.20f, 0.22f, 0.23f)),
            PdfTextWord("$99", NormalizedRect(0.75f, 0.20f, 0.82f, 0.23f))
        )
        val alignedRows = PdfConvertEngine.wordsToTableRows(words)
        assertEquals(2, alignedRows.size)
        assertEquals(listOf("Item", "Qty", "Total"), alignedRows[0])
        assertEquals(listOf("Subtotal", "", "$99"), alignedRows[1])
    }
}
