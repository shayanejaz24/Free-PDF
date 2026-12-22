package com.freepdf.desktop

import java.awt.image.BufferedImage
import java.io.File
import java.util.UUID

enum class ToolTab(val label: String) {
    VIEW("View"),
    ANNOTATE("Annotate"),
    EDIT("Edit"),
    ORGANIZE("Organize"),
    CONVERT("Convert"),
    PROTECT("Protect")
}

enum class DesktopTool(val label: String) {
    SELECT("Select"),
    HIGHLIGHT("Highlight"),
    INK("Draw"),
    RECTANGLE("Rect"),
    ELLIPSE("Ellipse"),
    LINE("Line"),
    ARROW("Arrow"),
    TEXT_BOX("Text Box"),
    STICKY_NOTE("Note"),
    STAMP("Stamp"),
    REDACT("Redact")
}

enum class SidebarMode {
    THUMBNAILS,
    BOOKMARKS
}

enum class CompressionLevel(val label: String, val dpi: Float, val quality: Float) {
    LOW("Small (96 DPI)", 96f, 0.50f),
    MEDIUM("Balanced (144 DPI)", 144f, 0.72f),
    HIGH("High (200 DPI)", 200f, 0.86f)
}

data class NPoint(val x: Float, val y: Float)

data class NRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.001f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.001f)
}

data class DesktopAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val tool: DesktopTool,
    val colorArgb: Long = 0xFF2563EB,
    val strokeWidth: Float = 2.5f,
    val rect: NRect? = null,
    val points: List<NPoint> = emptyList(),
    val text: String = "",
    val fontSize: Float = 14f,
    val imagePath: String? = null
)

data class BookmarkEntry(
    val title: String,
    val pageIndex: Int,
    val level: Int = 0
)

data class SearchHit(
    val pageIndex: Int,
    val snippet: String
)

data class SignatureSummary(
    val fieldName: String,
    val signerName: String,
    val reason: String,
    val location: String,
    val subFilter: String
)

data class SecuritySummary(
    val isEncrypted: Boolean = false,
    val metadataCount: Int = 0,
    val hasXmp: Boolean = false,
    val hasOpenAction: Boolean = false,
    val annotationCount: Int = 0,
    val bookmarkCount: Int = 0,
    val signatures: List<SignatureSummary> = emptyList()
)

data class PermissionsConfig(
    val canPrint: Boolean = true,
    val canModify: Boolean = false,
    val canCopy: Boolean = false,
    val canAnnotate: Boolean = true,
    val canFillForms: Boolean = true,
    val canAssemble: Boolean = false,
    val useAes256: Boolean = true
)

data class SanitizeConfig(
    val removeInfo: Boolean = true,
    val removeXmp: Boolean = true,
    val removeActions: Boolean = true,
    val removeAnnotations: Boolean = false,
    val removeBookmarks: Boolean = false
)

data class DiffResult(
    val pageIndex: Int,
    val diffImage: BufferedImage?,
    val changedPercent: Double,
    val diffLines: List<Pair<Char, String>>
)

data class WorkspaceTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val sourceFile: File? = null,
    val workingBytes: ByteArray,
    val pageCount: Int,
    val currentPage: Int = 0,
    val zoom: Float = 1.25f,
    val isDirty: Boolean = false,
    val password: String = "",
    val annotations: List<DesktopAnnotation> = emptyList(),
    val undoStack: List<ByteArray> = emptyList(),
    val redoStack: List<ByteArray> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val searchQuery: String = "",
    val searchHits: List<SearchHit> = emptyList(),
    val currentHitIndex: Int = -1
)
