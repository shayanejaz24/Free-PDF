package com.example.freepdf.data

import android.content.Context
import android.net.Uri
import com.example.freepdf.engine.CertificateAliasInfo
import com.example.freepdf.engine.DigitalSignRequest
import com.example.freepdf.engine.OcrRunResult
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfOcrAndCompareEngine
import com.example.freepdf.engine.PdfRedactionEngine
import com.example.freepdf.engine.PdfSecurityEngine
import com.example.freepdf.engine.PixelDiffResult
import com.example.freepdf.engine.RedactionResult
import com.example.freepdf.model.DigitalSignatureInfo
import com.example.freepdf.model.EncryptionKeyLength
import com.example.freepdf.model.OcrScriptLanguage
import com.example.freepdf.model.PdfComparisonReport
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEditAction
import com.example.freepdf.model.PdfPermissionsConfig
import com.example.freepdf.model.PdfSecurityInspection
import com.example.freepdf.model.SanitizeOptions
import com.example.freepdf.model.SavedCertVaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * Handles Phase 5 file-level operations cleanly separated from core session persistence:
 * - Encrypted PDF unlocking
 * - AES-256 / AES-128 export protection & permission locking
 * - True permanent redactions
 * - Metadata & hidden-data sanitization
 * - Multi-language ML Kit OCR -> searchable PDF
 * - Side-by-side PDF comparison
 * - Local PKCS#12 certificate creation/import & PDF digital signing
 */
class Phase5SecurityRepository(private val context: Context) {

    private val workspaceDir: File
        get() = File(context.filesDir, "workspace").apply { mkdirs() }

    private val certsDir: File
        get() = File(context.filesDir, "certs").apply { mkdirs() }

    private val compareDir: File
        get() = File(context.filesDir, "compare").apply { mkdirs() }

    private val certVault by lazy { CertificateVaultManager(context) }

    suspend fun listSavedCerts(): List<SavedCertVaultEntry> = withContext(Dispatchers.IO) {
        certVault.listEntries()
    }

    suspend fun unlockVaultCert(
        entry: SavedCertVaultEntry
    ): Result<Triple<File, CertificateAliasInfo, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val pwd = certVault.decryptPassword(entry.id)
                ?: error("Could not unlock saved certificate passphrase from Android Keystore.")
            val p12File = File(entry.p12Path)
            val info = PdfSecurityEngine.inspectPkcs12(p12File, pwd)
            Triple(p12File, info, pwd)
        }
    }

    suspend fun deleteVaultCert(entryId: String): List<SavedCertVaultEntry> = withContext(Dispatchers.IO) {
        certVault.deleteEntry(entryId)
    }

    suspend fun computePagePixelDiff(
        leftFilePath: String,
        rightFilePath: String,
        pageIndex: Int
    ): PixelDiffResult? = withContext(Dispatchers.IO) {
        PdfOcrAndCompareEngine.computePagePixelDiffBitmap(
            leftFile = File(leftFilePath),
            rightFile = File(rightFilePath),
            pageIndex = pageIndex
        )
    }

    suspend fun unlockEncryptedFileToTab(
        encryptedFile: File,
        displayName: String,
        password: String
    ): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val id = UUID.randomUUID().toString()
            val unlockedFile = File(workspaceDir, "$id.pdf")
            PdfSecurityEngine.decryptPdfFile(encryptedFile, unlockedFile, password)
            runCatching { encryptedFile.delete() }
            val parsed = PdfEngine.loadDocumentInfo(unlockedFile)
            PdfDocumentTab(
                id = id,
                displayName = displayName,
                workingFilePath = unlockedFile.absolutePath,
                fileSizeBytes = unlockedFile.length(),
                pageCount = parsed.pageCount,
                outline = parsed.outline,
                formFields = parsed.formFields,
                embeddedImages = parsed.embeddedImages,
                links = parsed.links,
                metadata = parsed.metadata,
                pageSizes = parsed.pageSizes
            )
        }
    }

    suspend fun inspectTabSecurity(tab: PdfDocumentTab): Result<PdfSecurityInspection> =
        withContext(Dispatchers.IO) {
            runCatching {
                PdfEngine.ensureInitialized(context)
                PdfSecurityEngine.inspectSecurity(File(tab.workingFilePath))
            }
        }

    suspend fun exportEncryptedTab(
        tab: PdfDocumentTab,
        destinationUri: Uri,
        userPassword: String,
        ownerPassword: String,
        keyLength: EncryptionKeyLength,
        permissions: PdfPermissionsConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val tempBaked = File(workspaceDir, "tmp_enc_src_${UUID.randomUUID().toString().take(8)}.pdf")
            try {
                FileOutputStream(tempBaked).use { tmpOut ->
                    PdfEngine.saveEditedPdf(
                        sourceFile = source,
                        outputStream = tmpOut,
                        extraPageRotations = tab.pageRotations,
                        userBookmarks = tab.userBookmarks,
                        annotations = tab.annotations,
                        formFields = tab.formFields,
                        flattenForms = tab.flattenFormsOnExport,
                        textBlockEdits = tab.textBlockEdits,
                        embeddedImages = tab.embeddedImages,
                        headerFooter = tab.headerFooter,
                        watermark = tab.watermark,
                        background = tab.background,
                        links = tab.links
                    )
                }
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    PdfSecurityEngine.protectPdf(
                        sourceFile = tempBaked,
                        outputStream = out,
                        userPassword = userPassword,
                        ownerPassword = ownerPassword,
                        keyLength = keyLength,
                        permissions = permissions
                    )
                } ?: error("Could not open encrypted export destination.")
            } finally {
                runCatching { tempBaked.delete() }
            }
        }
    }

    suspend fun removeEncryptionSnapshot(
        tab: PdfDocumentTab,
        password: String
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_unlock_${UUID.randomUUID().toString().take(8)}.pdf")
            PdfSecurityEngine.decryptPdfFile(source, nextFile, password)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            buildSnapshot(
                label = "Remove PDF security",
                tab = tab,
                nextFile = nextFile,
                parsedPageCount = parsed.pageCount,
                parsedPageSizes = parsed.pageSizes,
                parsedEmbeddedImages = parsed.embeddedImages,
                newAnnotations = tab.annotations,
                newRedactions = tab.redactionMarks
            )
        }
    }

    suspend fun applyRedactionsSnapshot(
        tab: PdfDocumentTab
    ): Result<Pair<PdfEditAction.ReplaceWorkingFileSnapshot, RedactionResult>> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_redact_${UUID.randomUUID().toString().take(8)}.pdf")
            val result = PdfRedactionEngine.applyPermanentRedactions(source, nextFile, tab.redactionMarks)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            val snap = buildSnapshot(
                label = "Apply ${result.redactedRegionsCount} redaction(s)",
                tab = tab,
                nextFile = nextFile,
                parsedPageCount = parsed.pageCount,
                parsedPageSizes = parsed.pageSizes,
                parsedEmbeddedImages = parsed.embeddedImages,
                newAnnotations = tab.annotations,
                newRedactions = emptyList()
            )
            snap to result
        }
    }

    suspend fun sanitizeTabSnapshot(
        tab: PdfDocumentTab,
        options: SanitizeOptions
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_clean_${UUID.randomUUID().toString().take(8)}.pdf")
            PdfSecurityEngine.sanitizeDocument(source, nextFile, options)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            val keptAnnotations = if (options.removeAnnotations) emptyList() else tab.annotations
            buildSnapshot(
                label = "Sanitize document",
                tab = tab,
                nextFile = nextFile,
                parsedPageCount = parsed.pageCount,
                parsedPageSizes = parsed.pageSizes,
                parsedEmbeddedImages = parsed.embeddedImages,
                newAnnotations = keptAnnotations,
                newRedactions = tab.redactionMarks
            )
        }
    }

    suspend fun runOcrSnapshot(
        tab: PdfDocumentTab,
        language: OcrScriptLanguage,
        pageIndices: List<Int>?,
        onProgress: (done: Int, total: Int) -> Unit
    ): Result<Pair<PdfEditAction.ReplaceWorkingFileSnapshot, OcrRunResult>> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_ocr_${UUID.randomUUID().toString().take(8)}.pdf")
            val ocrRes = PdfOcrAndCompareEngine.runOcrToSearchablePdf(
                sourceFile = source,
                targetFile = nextFile,
                language = language,
                pageIndices = pageIndices,
                onProgress = onProgress
            )
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            val snap = buildSnapshot(
                label = "OCR (${language.shortCode})",
                tab = tab,
                nextFile = nextFile,
                parsedPageCount = parsed.pageCount,
                parsedPageSizes = parsed.pageSizes,
                parsedEmbeddedImages = parsed.embeddedImages,
                newAnnotations = tab.annotations,
                newRedactions = tab.redactionMarks
            )
            snap to ocrRes
        }
    }

    suspend fun compareTabsOrUri(
        leftTab: PdfDocumentTab,
        rightTab: PdfDocumentTab?,
        rightUri: Uri?,
        rightDisplayName: String
    ): Result<PdfComparisonReport> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val rightFile: File = if (rightTab != null) {
                File(rightTab.workingFilePath)
            } else if (rightUri != null) {
                val target = File(compareDir, "cmp_${UUID.randomUUID().toString().take(8)}.pdf")
                context.contentResolver.openInputStream(rightUri)?.use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out, 32 * 1024) }
                } ?: error("Could not read comparison PDF.")
                if (target.length() == 0L) {
                    target.delete()
                    error("Comparison PDF is empty.")
                }
                target
            } else {
                error("Select a second PDF to compare.")
            }

            PdfOcrAndCompareEngine.comparePdfs(
                leftFile = File(leftTab.workingFilePath),
                rightFile = rightFile,
                leftTitle = leftTab.displayName,
                rightTitle = rightTab?.displayName ?: rightDisplayName
            )
        }
    }

    suspend fun generateSelfSignedCert(
        commonName: String,
        organization: String,
        password: String
    ): Result<Pair<File, CertificateAliasInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = File(certsDir, "freepdf_self_${UUID.randomUUID().toString().take(6)}.p12")
            val info = PdfSecurityEngine.createSelfSignedPkcs12(outFile, commonName, organization, password)
            runCatching { certVault.saveCertificate(outFile, info, password) }
            outFile to info
        }
    }

    suspend fun importPkcs12Uri(uri: Uri, password: String): Result<Pair<File, CertificateAliasInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outFile = File(certsDir, "imported_${UUID.randomUUID().toString().take(6)}.p12")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { out -> input.copyTo(out, 16 * 1024) }
                } ?: error("Could not read certificate file.")
                val info = try {
                    PdfSecurityEngine.inspectPkcs12(outFile, password)
                } catch (e: Exception) {
                    outFile.delete()
                    throw e
                }
                runCatching { certVault.saveCertificate(outFile, info, password) }
                outFile to info
            }
        }

    suspend fun signTabSnapshot(
        tab: PdfDocumentTab,
        request: DigitalSignRequest
    ): Result<Pair<PdfEditAction.ReplaceWorkingFileSnapshot, DigitalSignatureInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_sig_${UUID.randomUUID().toString().take(8)}.pdf")
            val sigInfo = PdfSecurityEngine.signPdfWithCertificate(source, nextFile, request)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            val snap = buildSnapshot(
                label = "Sign PDF (${sigInfo.signerName.take(18)})",
                tab = tab,
                nextFile = nextFile,
                parsedPageCount = parsed.pageCount,
                parsedPageSizes = parsed.pageSizes,
                parsedEmbeddedImages = parsed.embeddedImages,
                newAnnotations = tab.annotations,
                newRedactions = tab.redactionMarks
            )
            snap to sigInfo
        }
    }

    private fun buildSnapshot(
        label: String,
        tab: PdfDocumentTab,
        nextFile: File,
        parsedPageCount: Int,
        parsedPageSizes: List<com.example.freepdf.model.PageDimension>,
        parsedEmbeddedImages: List<com.example.freepdf.model.PdfEmbeddedImageItem>,
        newAnnotations: List<com.example.freepdf.model.PdfAnnotation>,
        newRedactions: List<com.example.freepdf.model.RedactionMark>
    ): PdfEditAction.ReplaceWorkingFileSnapshot {
        return PdfEditAction.ReplaceWorkingFileSnapshot(
            label = label,
            previousFilePath = tab.workingFilePath,
            previousFileSizeBytes = tab.fileSizeBytes,
            previousPageCount = tab.pageCount,
            previousCurrentPage = tab.currentPage,
            previousPageSizes = tab.pageSizes,
            previousPageRotations = tab.pageRotations,
            previousAnnotations = tab.annotations,
            previousFormFields = tab.formFields,
            previousTextEdits = tab.textBlockEdits,
            previousEmbeddedImages = tab.embeddedImages,
            previousLinks = tab.links,
            previousRedactionMarks = tab.redactionMarks,
            newFilePath = nextFile.absolutePath,
            newFileSizeBytes = nextFile.length(),
            newPageCount = parsedPageCount,
            newCurrentPage = tab.currentPage.coerceIn(0, max(0, parsedPageCount - 1)),
            newPageSizes = parsedPageSizes,
            newPageRotations = tab.pageRotations,
            newAnnotations = newAnnotations,
            newFormFields = tab.formFields,
            newTextEdits = tab.textBlockEdits,
            newEmbeddedImages = parsedEmbeddedImages,
            newLinks = tab.links,
            newRedactionMarks = newRedactions
        )
    }
}
