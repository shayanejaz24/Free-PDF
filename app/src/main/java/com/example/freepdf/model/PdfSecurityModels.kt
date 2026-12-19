package com.example.freepdf.model

data class RedactionMark(
    val id: String,
    val pageIndex: Int,
    val bounds: NormalizedRect
)

enum class EncryptionKeyLength(val bits: Int, val label: String, val description: String) {
    AES_256(256, "AES-256", "256-bit AES encryption (strongest security)"),
    AES_128(128, "AES-128", "128-bit AES encryption (broad legacy support)")
}

data class PdfPermissionsConfig(
    val canPrint: Boolean = true,
    val canModify: Boolean = false,
    val canCopyContent: Boolean = false,
    val canFillForms: Boolean = true,
    val canAnnotate: Boolean = true,
    val canExtractAccessibility: Boolean = true,
    val canAssemble: Boolean = false
)

enum class SignatureTrustStatus(val label: String) {
    TRUSTED_CA("Trusted CA"),
    VALID_SELF_SIGNED("Valid (Self-Signed)"),
    INVALID_TAMPERED("Invalid / Tampered"),
    UNVERIFIED("Unverified")
}

data class DigitalSignatureInfo(
    val fieldName: String,
    val signerName: String,
    val reason: String,
    val location: String,
    val signDateEpochMs: Long?,
    val subFilter: String,
    val filter: String,
    val coversWholeDocument: Boolean,
    val trustStatus: SignatureTrustStatus = SignatureTrustStatus.UNVERIFIED,
    val hasTimestamp: Boolean = false,
    val verificationSummary: String = ""
)

data class SavedCertVaultEntry(
    val id: String,
    val alias: String,
    val displayLabel: String,
    val subjectDn: String,
    val issuerDn: String,
    val validUntilEpochMs: Long,
    val p12Path: String
)

data class SanitizeOptions(
    val removeDocumentInfo: Boolean = true,
    val removeXmpMetadata: Boolean = true,
    val removeAnnotations: Boolean = false,
    val removeBookmarks: Boolean = false,
    val removeJavaScriptAndActions: Boolean = true,
    val removeEmbeddedAttachments: Boolean = true,
    val removePageThumbnails: Boolean = true
)

data class PdfSecurityInspection(
    val isEncrypted: Boolean = false,
    val keyLengthBits: Int = 0,
    val canPrint: Boolean = true,
    val canModify: Boolean = true,
    val canCopyContent: Boolean = true,
    val canFillForms: Boolean = true,
    val metadataFieldCount: Int = 0,
    val hasXmpMetadata: Boolean = false,
    val hasJavaScriptOrActions: Boolean = false,
    val attachmentCount: Int = 0,
    val annotationCount: Int = 0,
    val bookmarkCount: Int = 0,
    val digitalSignatures: List<DigitalSignatureInfo> = emptyList()
)

enum class OcrScriptLanguage(val displayName: String, val shortCode: String) {
    LATIN("Latin / English & European", "Latin"),
    CHINESE("Chinese (Simplified / Traditional)", "Chinese"),
    DEVANAGARI("Devanagari (Hindi / Marathi / Sanskrit)", "Hindi"),
    JAPANESE("Japanese", "Japanese"),
    KOREAN("Korean", "Korean")
}

enum class DiffKind {
    UNCHANGED,
    ADDED,
    REMOVED
}

data class DiffLine(
    val kind: DiffKind,
    val text: String,
    val leftLineNumber: Int? = null,
    val rightLineNumber: Int? = null
)

data class PageDiffSummary(
    val pageIndex: Int,
    val diffLines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int
) {
    val hasChanges: Boolean get() = addedCount > 0 || removedCount > 0
}

data class PdfComparisonReport(
    val leftTitle: String,
    val rightTitle: String,
    val leftFilePath: String,
    val rightFilePath: String,
    val leftPageCount: Int,
    val rightPageCount: Int,
    val pageDiffs: List<PageDiffSummary>,
    val totalAdditions: Int,
    val totalRemovals: Int
) {
    val changedPagesCount: Int get() = pageDiffs.count { it.hasChanges }
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)
