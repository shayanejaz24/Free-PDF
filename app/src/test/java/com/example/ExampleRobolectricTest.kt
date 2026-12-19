package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.freepdf.engine.DigitalSignRequest
import com.example.freepdf.engine.PdfConvertEngine
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfOcrAndCompareEngine
import com.example.freepdf.engine.PdfOrganizeEngine
import com.example.freepdf.engine.PdfRedactionEngine
import com.example.freepdf.engine.PdfSecurityEngine
import com.example.freepdf.model.EncryptionKeyLength
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfPermissionsConfig
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.SanitizeOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `merge pdfs and convert html csv docx xlsx pptx round trip`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    PDFBoxResourceLoader.init(context)
    val tempDir = Files.createTempDirectory("freepdf_robo_p4").toFile()
    val htmlIn = File(tempDir, "sample.html").apply {
      writeText("<html><body><h1>Invoice Summary</h1><p>Privacy first PDF editor</p></body></html>")
    }
    val csvIn = File(tempDir, "data.csv").apply {
      writeText("Item,Qty,Price\nNotebook,2,10.00")
    }
    val pdfA = File(tempDir, "a.pdf")
    val pdfB = File(tempDir, "b.pdf")
    val merged = File(tempDir, "merged.pdf")
    val docxFile = File(tempDir, "reimport.docx")
    val xlsxFile = File(tempDir, "reimport.xlsx")
    val fromDocxPdf = File(tempDir, "from_docx.pdf")
    val fromXlsxPdf = File(tempDir, "from_xlsx.pdf")

    try {
      PdfConvertEngine.convertDocumentFileToPdf(htmlIn, "sample.html", pdfA)
      PdfConvertEngine.convertDocumentFileToPdf(csvIn, "data.csv", pdfB)
      assertEquals(1, PdfEngine.loadDocumentInfo(pdfA).pageCount)
      assertEquals(1, PdfEngine.loadDocumentInfo(pdfB).pageCount)

      PdfOrganizeEngine.mergePdfs(listOf(pdfA, pdfB), merged)
      assertEquals(2, PdfEngine.loadDocumentInfo(merged).pageCount)

      val text = PdfConvertEngine.exportPdfToText(merged)
      assertTrue(text.contains("Invoice Summary"))
      assertTrue(text.contains("Notebook"))

      // DOCX export + re-convert back to PDF
      docxFile.outputStream().use { out -> PdfConvertEngine.exportPdfToDocx(merged, out) }
      val docxParas = docxFile.inputStream().use { PdfConvertEngine.docxZipToParagraphs(it) }
      assertTrue(docxParas.any { it.contains("Invoice Summary") })
      PdfConvertEngine.convertDocumentFileToPdf(docxFile, "reimport.docx", fromDocxPdf)
      assertTrue(PdfConvertEngine.exportPdfToText(fromDocxPdf).contains("Invoice Summary"))

      // XLSX export + re-convert back to PDF
      xlsxFile.outputStream().use { out -> PdfConvertEngine.exportPdfToXlsx(merged, out) }
      val xlsxRows = xlsxFile.inputStream().use { PdfConvertEngine.xlsxZipToTextRows(it) }
      assertTrue(xlsxRows.flatten().any { it.contains("Notebook") })
      PdfConvertEngine.convertDocumentFileToPdf(xlsxFile, "reimport.xlsx", fromXlsxPdf)
      assertTrue(PdfConvertEngine.exportPdfToText(fromXlsxPdf).contains("Notebook"))

      // PPTX export structure check
      val pptxBytes = ByteArrayOutputStream()
      PdfConvertEngine.exportPdfToPptx(merged, pptxBytes)
      val pptEntries = mutableListOf<String>()
      ZipInputStream(ByteArrayInputStream(pptxBytes.toByteArray())).use { zip ->
        var e = zip.nextEntry
        while (e != null) {
          pptEntries.add(e.name)
          e = zip.nextEntry
        }
      }
      assertTrue(pptEntries.contains("ppt/slides/slide1.xml"))
      assertTrue(pptEntries.contains("ppt/slides/slide2.xml"))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun `phase 5 aes256 encryption redaction sanitize pkcs12 sign and compare`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    PDFBoxResourceLoader.init(context)
    val tempDir = Files.createTempDirectory("freepdf_robo_p5").toFile()

    val basePdf = File(tempDir, "base.pdf")
    val editedPdf = File(tempDir, "edited_v2.pdf")
    val redactedPdf = File(tempDir, "redacted.pdf")
    val sanitizedPdf = File(tempDir, "sanitized.pdf")
    val encryptedPdf = File(tempDir, "encrypted.pdf")
    val unlockedPdf = File(tempDir, "unlocked.pdf")
    val certFile = File(tempDir, "signer.p12")
    val signedPdf = File(tempDir, "signed.pdf")

    try {
      // Build base.pdf with two distinct lines + metadata
      PDDocument().use { doc ->
        doc.documentInformation.title = "Confidential Contract"
        doc.documentInformation.author = "Internal Counsel"
        doc.documentCatalog.cosObject.setString(COSName.METADATA, "<x:xmpmeta/>")
        val page = PDPage(PDRectangle.LETTER)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { cs ->
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
          cs.newLineAtOffset(72f, 700f)
          cs.showText("Top Secret Token")
          cs.endText()

          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA, 14f)
          cs.newLineAtOffset(72f, 600f)
          cs.showText("Public Record Clause")
          cs.endText()
        }
        doc.save(basePdf)
      }

      // Build edited_v2.pdf for comparison
      PDDocument().use { doc ->
        val page = PDPage(PDRectangle.LETTER)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { cs ->
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA, 14f)
          cs.newLineAtOffset(72f, 600f)
          cs.showText("Public Record Clause")
          cs.endText()

          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA, 14f)
          cs.newLineAtOffset(72f, 540f)
          cs.showText("Added Addendum Line")
          cs.endText()
        }
        doc.save(editedPdf)
      }

      // 1. True Permanent Redaction strips glyphs under box while keeping surrounding text
      val redactMark = RedactionMark(
        id = "r1",
        pageIndex = 0,
        // Top of Letter (792pt): y=700pt is normY ~= (792 - 700)/792 = 0.116
        bounds = NormalizedRect(left = 0.08f, top = 0.08f, right = 0.55f, bottom = 0.15f)
      )
      val redRes = PdfRedactionEngine.applyPermanentRedactions(basePdf, redactedPdf, listOf(redactMark))
      assertTrue("Expected removed glyphs > 0", redRes.removedGlyphsCount > 0)
      val postRedactText = PdfConvertEngine.exportPdfToText(redactedPdf)
      assertFalse("Redacted text must not remain in stream", postRedactText.contains("Secret"))
      assertFalse("Redacted text must not remain in stream", postRedactText.contains("Token"))
      assertTrue("Surrounding unredacted text must stay intact", postRedactText.contains("Public Record Clause"))

      // 2. Metadata Sanitization
      val beforeSan = PdfSecurityEngine.inspectSecurity(basePdf)
      assertTrue(beforeSan.metadataFieldCount > 0)
      assertTrue(beforeSan.hasXmpMetadata)
      PdfSecurityEngine.sanitizeDocument(basePdf, sanitizedPdf, SanitizeOptions())
      val afterSan = PdfSecurityEngine.inspectSecurity(sanitizedPdf)
      assertEquals(0, afterSan.metadataFieldCount)
      assertFalse(afterSan.hasXmpMetadata)

      // 3. AES-256 Encryption & Unlock Round-Trip
      encryptedPdf.outputStream().use { out ->
        PdfSecurityEngine.protectPdf(
          sourceFile = sanitizedPdf,
          outputStream = out,
          userPassword = "open-pass",
          ownerPassword = "admin-pass",
          keyLength = EncryptionKeyLength.AES_256,
          permissions = PdfPermissionsConfig(canPrint = true, canCopyContent = false, canModify = false)
        )
      }
      assertTrue(PdfSecurityEngine.isUserPasswordProtected(encryptedPdf))
      PdfSecurityEngine.decryptPdfFile(encryptedPdf, unlockedPdf, "open-pass")
      assertFalse(PdfSecurityEngine.isUserPasswordProtected(unlockedPdf))
      assertTrue(PdfConvertEngine.exportPdfToText(unlockedPdf).contains("Public Record Clause"))

      // 4. PKCS#12 Self-Signed Cert + Cryptographic Digital Signature
      val certInfo = PdfSecurityEngine.createSelfSignedPkcs12(
        outputFile = certFile,
        commonName = "Ada Lovelace",
        organization = "FreePDF Labs",
        password = "p12-secret"
      )
      val sigInfo = PdfSecurityEngine.signPdfWithCertificate(
        sourceFile = unlockedPdf,
        targetFile = signedPdf,
        request = DigitalSignRequest(
          pkcs12File = certFile,
          keystorePassword = "p12-secret",
          alias = certInfo.alias,
          signerDisplayName = "Ada Lovelace",
          reason = "Contract Verified",
          location = "On-Device",
          placeVisibleStamp = true,
          visiblePageIndex = 0
        )
      )
      assertTrue(sigInfo.coversWholeDocument)
      val signedInspection = PdfSecurityEngine.inspectSecurity(signedPdf)
      assertEquals(1, signedInspection.digitalSignatures.size)
      assertTrue(signedInspection.digitalSignatures.first().coversWholeDocument)

      // 5. Compare Two PDFs
      val report = PdfOcrAndCompareEngine.comparePdfs(
        leftFile = basePdf,
        rightFile = editedPdf,
        leftTitle = "v1.pdf",
        rightTitle = "v2.pdf"
      )
      assertEquals(1, report.changedPagesCount)
      assertTrue(report.totalRemovals >= 1)
      assertTrue(report.totalAdditions >= 1)
    } finally {
      tempDir.deleteRecursively()
    }
  }
}
