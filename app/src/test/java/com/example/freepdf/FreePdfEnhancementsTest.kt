package com.example.freepdf

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.freepdf.data.CertificateVaultManager
import com.example.freepdf.data.SessionJsonCodec
import com.example.freepdf.data.VaultSecretCipher
import com.example.freepdf.engine.DigitalSignRequest
import com.example.freepdf.engine.PdfConvertEngine
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfFontProvider
import com.example.freepdf.engine.PdfSecurityEngine
import com.example.freepdf.engine.ScanCorners
import com.example.freepdf.engine.ScanPerspectiveProcessor
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.ScanFilterMode
import com.example.freepdf.model.SignatureTrustStatus
import com.example.freepdf.ui.FreePdfWorkspaceScreen
import com.example.freepdf.ui.PdfWorkspaceViewModel
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FreePdfEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pdfFontProvider_embedsUnicodeAndCjkSubsetsWithoutDroppingGlyphs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        PdfFontProvider.init(context)

        val tempDir = Files.createTempDirectory("freepdf_unicode").toFile()
        val src = File(tempDir, "blank.pdf")
        val out = File(tempDir, "unicode_out.pdf")
        try {
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.LETTER))
                assertTrue(PdfFontProvider.resolveFontForText(doc, "Café €50 — naïve") is PDType0Font)
                assertTrue(PdfFontProvider.resolveFontForText(doc, "नमस्ते") is PDType0Font)
                assertTrue(PdfFontProvider.resolveFontForText(doc, "こんにちは") is PDType0Font)
                assertTrue(PdfFontProvider.resolveFontForText(doc, "안녕하세요") is PDType0Font)
                assertTrue(PdfFontProvider.resolveFontForText(doc, "你好世界") is PDType0Font)
                assertTrue(PdfFontProvider.resolveOcrFont(doc, OcrScriptLanguage.JAPANESE) is PDType0Font)
                doc.save(src)
            }

            val annotations = listOf(
                PdfAnnotation.TextBox(
                    id = "tb-uni",
                    pageIndex = 0,
                    bounds = NormalizedRect(0.1f, 0.2f, 0.7f, 0.28f),
                    text = "Euro €50 · 日本語 · 中文",
                    colorArgb = 0xFF0F172AL,
                    fontSizePt = 14f
                )
            )
            val edits = listOf(
                PdfTextBlockEdit(
                    id = "ed-uni",
                    pageIndex = 0,
                    originalBounds = NormalizedRect(0.1f, 0.35f, 0.7f, 0.42f),
                    currentBounds = NormalizedRect(0.1f, 0.35f, 0.7f, 0.42f),
                    originalText = "",
                    newText = "한국어",
                    fontFamily = PdfFontFamily.HELVETICA,
                    fontSizePt = 14f
                ),
                PdfTextBlockEdit(
                    id = "ed-dev",
                    pageIndex = 0,
                    originalBounds = NormalizedRect(0.1f, 0.46f, 0.7f, 0.52f),
                    currentBounds = NormalizedRect(0.1f, 0.46f, 0.7f, 0.52f),
                    originalText = "",
                    newText = "नमस्ते",
                    fontFamily = PdfFontFamily.HELVETICA,
                    fontSizePt = 14f
                )
            )

            out.outputStream().use { stream ->
                PdfEngine.saveEditedPdf(
                    sourceFile = src,
                    outputStream = stream,
                    extraPageRotations = emptyMap(),
                    userBookmarks = emptyList(),
                    annotations = annotations,
                    textBlockEdits = edits
                )
            }
            val extracted = PdfConvertEngine.exportPdfToText(out)
            assertTrue("Expected Unicode Euro sign preserved in PDF: $extracted", extracted.contains("€50"))
            assertTrue("Expected Devanagari preserved in PDF: $extracted", extracted.contains("नमस्ते"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun scanPerspectiveProcessor_detectsDocumentCornersAndWarps() {
        val src = Bitmap.createBitmap(320, 440, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(30, 30, 30))
        val canvas = Canvas(src)
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val quad = Path().apply {
            moveTo(40f, 50f)
            lineTo(285f, 42f)
            lineTo(295f, 395f)
            lineTo(32f, 385f)
            close()
        }
        canvas.drawPath(quad, paperPaint)

        val corners: ScanCorners = ScanPerspectiveProcessor.detectDocumentCorners(src)
        assertTrue(corners.topRight.x - corners.topLeft.x > 0.5f)
        assertTrue(corners.bottomLeft.y - corners.topLeft.y > 0.5f)

        val warped = ScanPerspectiveProcessor.warpAndFilter(
            source = src,
            corners = ScanCorners(
                topLeft = NormalizedPoint(40f / 320f, 50f / 440f),
                topRight = NormalizedPoint(285f / 320f, 42f / 440f),
                bottomRight = NormalizedPoint(295f / 320f, 395f / 440f),
                bottomLeft = NormalizedPoint(32f / 320f, 385f / 440f)
            ),
            filterMode = ScanFilterMode.BLACK_AND_WHITE
        )
        assertTrue(warped.width >= 100)
        assertTrue(warped.height >= 100)
        val centerPixel = warped.getPixel(warped.width / 2, warped.height / 2)
        assertTrue(Color.red(centerPixel) > 200)
        src.recycle()
        warped.recycle()
    }

    @Test
    fun pdfConvertEngine_emitsBorderedDocxOoxmlTables() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        val tempDir = Files.createTempDirectory("freepdf_docx_tbl").toFile()
        val pdfFile = File(tempDir, "table.pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.LETTER)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.beginText()
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("ColA")
                    cs.endText()
                    cs.beginText()
                    cs.newLineAtOffset(320f, 700f)
                    cs.showText("ColB")
                    cs.endText()
                    cs.beginText()
                    cs.newLineAtOffset(72f, 675f)
                    cs.showText("Val1")
                    cs.endText()
                    cs.beginText()
                    cs.newLineAtOffset(320f, 675f)
                    cs.showText("Val2")
                    cs.endText()
                }
                doc.save(pdfFile)
            }

            val docxBytes = ByteArrayOutputStream()
            PdfConvertEngine.exportPdfToDocx(pdfFile, docxBytes)
            var docXml = ""
            ZipInputStream(ByteArrayInputStream(docxBytes.toByteArray())).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        docXml = zip.bufferedReader().readText()
                        break
                    }
                    entry = zip.nextEntry
                }
            }
            assertTrue("Expected <w:tbl> in DOCX output", docXml.contains("<w:tbl>"))
            assertTrue("Expected bordered <w:tblBorders> in DOCX", docXml.contains("<w:tblBorders>"))
            assertTrue("Expected <w:tc> cells in DOCX", docXml.contains("<w:tc>"))
            assertTrue(docXml.contains("ColA"))
            assertTrue(docXml.contains("Val2"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pdfSecurityEngine_cmsSignatureVerifyAndTamperDetection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        val tempDir = Files.createTempDirectory("freepdf_cms_verify").toFile()
        val src = File(tempDir, "doc.pdf")
        val p12 = File(tempDir, "id.p12")
        val signed = File(tempDir, "signed.pdf")
        val tampered = File(tempDir, "tampered.pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.LETTER)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("Original Signed Payload")
                    cs.endText()
                }
                doc.save(src)
            }
            val certInfo = PdfSecurityEngine.createSelfSignedPkcs12(p12, "Grace Hopper", "FreePDF", "pw123")
            PdfSecurityEngine.signPdfWithCertificate(
                sourceFile = src,
                targetFile = signed,
                request = DigitalSignRequest(
                    pkcs12File = p12,
                    keystorePassword = "pw123",
                    alias = certInfo.alias,
                    signerDisplayName = "Grace Hopper",
                    reason = "Approval",
                    location = "Lab",
                    placeVisibleStamp = true,
                    visiblePageIndex = 0
                )
            )

            val okInspection = PdfSecurityEngine.inspectSecurity(signed)
            assertEquals(1, okInspection.digitalSignatures.size)
            assertEquals(SignatureTrustStatus.VALID_SELF_SIGNED, okInspection.digitalSignatures.first().trustStatus)

            val bytes = signed.readBytes()
            val marker = "Original Signed Payload".toByteArray(Charsets.US_ASCII)
            val idx = (0..(bytes.size - marker.size)).firstOrNull { offset ->
                marker.indices.all { j -> bytes[offset + j] == marker[j] }
            }
            if (idx != null) {
                bytes[idx] = 'X'.code.toByte()
            } else {
                bytes[120] = (bytes[120].toInt() xor 0x01).toByte()
            }
            tampered.writeBytes(bytes)

            val tamperedInspection = PdfSecurityEngine.inspectSecurity(tampered)
            assertEquals(1, tamperedInspection.digitalSignatures.size)
            assertEquals(
                SignatureTrustStatus.INVALID_TAMPERED,
                tamperedInspection.digitalSignatures.first().trustStatus
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sessionJsonCodec_preservesInkStrokePressures() {
        val ink = PdfAnnotation.Ink(
            id = "ink-stylus",
            pageIndex = 0,
            strokes = listOf(
                listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.3f, 0.4f))
            ),
            colorArgb = 0xFFE11D48L,
            strokeWidthPt = 3f,
            strokePressures = listOf(listOf(0.25f, 0.92f))
        )
        val json = SessionJsonCodec.serializeAnnotations(listOf(ink))
        val restored = SessionJsonCodec.deserializeAnnotations(json)
        assertEquals(1, restored.size)
        val restoredInk = restored.first() as PdfAnnotation.Ink
        assertEquals(1, restoredInk.strokePressures.size)
        assertEquals(0.25f, restoredInk.strokePressures[0][0], 0.001f)
        assertEquals(0.92f, restoredInk.strokePressures[0][1], 0.001f)
    }

    @Test
    fun certificateVaultManager_storesDecryptsAndDeletesEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = Files.createTempDirectory("freepdf_vault").toFile()
        val p12 = File(tempDir, "temp.p12")
        try {
            val info = PdfSecurityEngine.createSelfSignedPkcs12(p12, "Vault Signer", "FreePDF", "vault-pass-99")
            val testCipher = object : VaultSecretCipher {
                override fun encrypt(plainText: String): Pair<String, String> {
                    val b64 = Base64.getEncoder().encodeToString(plainText.toByteArray(Charsets.UTF_8))
                    return "iv-fixed" to b64
                }

                override fun decrypt(ivBase64: String, cipherTextBase64: String): String {
                    assertEquals("iv-fixed", ivBase64)
                    return String(Base64.getDecoder().decode(cipherTextBase64), Charsets.UTF_8)
                }
            }

            val vault = CertificateVaultManager(context, testCipher)
            val saved = vault.saveCertificate(p12, info, "vault-pass-99")
            assertTrue(File(saved.p12Path).exists())

            val entries = vault.listEntries()
            assertTrue(entries.any { it.id == saved.id && it.displayLabel == "Vault Signer" })
            assertEquals("vault-pass-99", vault.decryptPassword(saved.id))

            val afterDelete = vault.deleteEntry(saved.id)
            assertFalse(afterDelete.any { it.id == saved.id })
            assertFalse(File(saved.p12Path).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun composeWorkspace_insertImageChoiceDialogAndQuickSaveMenuAppear() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = PdfWorkspaceViewModel(app)
        viewModel.openSampleDocument()

        composeRule.setContent {
            FreePdfWorkspaceScreen(viewModel = viewModel)
        }

        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.onAllNodes(hasTestTag("tool_tab_edit"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("save_pdf_button").performClick()
        composeRule.onNodeWithTag("save_menu_downloads").assertIsDisplayed()
        composeRule.onNodeWithTag("save_menu_share").assertIsDisplayed()
        composeRule.onNodeWithTag("save_menu_export_as").assertIsDisplayed()

        composeRule.onNodeWithTag("tool_tab_edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_tab_edit").performScrollTo().performClick()
        composeRule.onNodeWithTag("edit_tool_add_image").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("insert_image_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("insert_image_gallery_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("insert_image_camera_btn").assertIsDisplayed()
    }
}
