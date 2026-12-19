package com.example.freepdf.model

enum class ToolWorkspaceTab {
    VIEW,
    ANNOTATE,
    EDIT,
    ORGANIZE,
    CONVERT,
    FORMS,
    PROTECT
}

enum class CompressionPreset(val label: String, val targetDpi: Int, val jpegQuality: Int, val description: String) {
    LOW("Small File (72 DPI)", 96, 55, "Best for email & chat sharing"),
    MEDIUM("Balanced (144 DPI)", 144, 75, "Good clarity with solid size reduction"),
    HIGH("Print Quality (220 DPI)", 220, 88, "Minimal compression, sharpest images")
}

enum class SplitMode(val label: String) {
    RANGES("Page Ranges"),
    EVERY_N_PAGES("Every N Pages"),
    MAX_SIZE("Max File Size (KB)"),
    BOOKMARKS("By Bookmarks")
}

enum class ExportImageFormat(val label: String, val ext: String) {
    PNG("PNG (Lossless)", "png"),
    JPG("JPG (Compact)", "jpg")
}

enum class OfficeExportFormat(val label: String, val ext: String, val mimeType: String) {
    WORD("Word (.docx)", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    EXCEL("Excel (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    POWERPOINT("PowerPoint (.pptx)", "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation")
}

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Color"),
    ENHANCED("Enhanced"),
    BLACK_AND_WHITE("B&W Doc")
}

enum class AnnotationTool {
    NONE,
    HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH,
    INK,
    RECTANGLE,
    ELLIPSE,
    LINE,
    ARROW,
    TEXT_BOX,
    STICKY_NOTE,
    STAMP,
    IMAGE,
    SIGNATURE,
    EDIT_TEXT,
    ADD_TEXT,
    EDIT_IMAGE,
    ADD_LINK,
    FORM_TEXT,
    FORM_CHECKBOX,
    FORM_RADIO,
    FORM_DROPDOWN,
    REDACT
}

enum class MarkupKind {
    HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH
}

enum class ShapeKind {
    RECTANGLE,
    ELLIPSE,
    LINE,
    ARROW
}

enum class FormFieldType {
    TEXT,
    CHECKBOX,
    RADIO,
    DROPDOWN
}

enum class PdfFontFamily(val displayName: String) {
    HELVETICA("Helvetica"),
    TIMES_ROMAN("Times Serif"),
    COURIER("Courier Mono")
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

sealed interface PdfAnnotation {
    val id: String
    val pageIndex: Int

    data class TextMarkup(
        override val id: String,
        override val pageIndex: Int,
        val kind: MarkupKind,
        val rects: List<NormalizedRect>,
        val colorArgb: Long = 0xFFFACC15L
    ) : PdfAnnotation

    data class Ink(
        override val id: String,
        override val pageIndex: Int,
        val strokes: List<List<NormalizedPoint>>,
        val colorArgb: Long = 0xFFE11D48L,
        val strokeWidthPt: Float = 2.5f,
        val strokePressures: List<List<Float>> = emptyList()
    ) : PdfAnnotation

    data class Shape(
        override val id: String,
        override val pageIndex: Int,
        val shapeKind: ShapeKind,
        val start: NormalizedPoint,
        val end: NormalizedPoint,
        val colorArgb: Long = 0xFF2563EBL,
        val strokeWidthPt: Float = 2.5f
    ) : PdfAnnotation

    data class TextBox(
        override val id: String,
        override val pageIndex: Int,
        val bounds: NormalizedRect,
        val text: String,
        val colorArgb: Long = 0xFF0F172AL,
        val fontSizePt: Float = 14f
    ) : PdfAnnotation

    data class StickyNote(
        override val id: String,
        override val pageIndex: Int,
        val position: NormalizedPoint,
        val comment: String,
        val colorArgb: Long = 0xFFF59E0BL
    ) : PdfAnnotation

    data class Stamp(
        override val id: String,
        override val pageIndex: Int,
        val bounds: NormalizedRect,
        val label: String,
        val colorArgb: Long = 0xFFD92D46L
    ) : PdfAnnotation

    data class ImageItem(
        override val id: String,
        override val pageIndex: Int,
        val bounds: NormalizedRect,
        val imagePath: String,
        val isSignature: Boolean = false
    ) : PdfAnnotation
}

data class PdfTextBlockEdit(
    val id: String,
    val pageIndex: Int,
    val originalBounds: NormalizedRect,
    val currentBounds: NormalizedRect,
    val originalText: String,
    val newText: String,
    val fontFamily: PdfFontFamily = PdfFontFamily.HELVETICA,
    val fontSizePt: Float = 12f,
    val colorArgb: Long = 0xFF0F172AL,
    val isNewText: Boolean = false
)

data class PdfEmbeddedImageItem(
    val id: String,
    val pageIndex: Int,
    val originalBounds: NormalizedRect,
    val currentBounds: NormalizedRect,
    val deleted: Boolean = false
)

data class HeaderFooterConfig(
    val headerLeft: String = "",
    val headerCenter: String = "",
    val headerRight: String = "",
    val footerLeft: String = "",
    val footerCenter: String = "",
    val footerRight: String = "",
    val pageNumberEnabled: Boolean = false,
    val batesEnabled: Boolean = false,
    val batesPrefix: String = "DOC-",
    val batesStartNumber: Int = 1,
    val batesDigits: Int = 6,
    val fontSizePt: Float = 9f,
    val colorArgb: Long = 0xFF475569L
) {
    val hasAnyContent: Boolean
        get() = pageNumberEnabled ||
            batesEnabled ||
            headerLeft.isNotBlank() ||
            headerCenter.isNotBlank() ||
            headerRight.isNotBlank() ||
            footerLeft.isNotBlank() ||
            footerCenter.isNotBlank() ||
            footerRight.isNotBlank()
}

data class WatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "CONFIDENTIAL",
    val fontSizePt: Float = 44f,
    val opacity: Float = 0.2f,
    val rotationDeg: Float = -35f,
    val colorArgb: Long = 0xFFDC2626L
)

data class BackgroundConfig(
    val enabled: Boolean = false,
    val colorArgb: Long = 0xFFFEF9C3L,
    val opacity: Float = 0.35f
)

sealed interface LinkTarget {
    data class ExternalUrl(val url: String) : LinkTarget
    data class InternalPage(val targetPageIndex: Int) : LinkTarget
}

data class PdfLinkItem(
    val id: String,
    val pageIndex: Int,
    val bounds: NormalizedRect,
    val label: String,
    val target: LinkTarget,
    val isCustomCreated: Boolean = false,
    val deleted: Boolean = false
)

data class PdfFormFieldItem(
    val id: String,
    val name: String,
    val pageIndex: Int,
    val type: FormFieldType,
    val bounds: NormalizedRect,
    val value: String = "",
    val checked: Boolean = false,
    val options: List<String> = emptyList(),
    val isCustomCreated: Boolean = false
)

data class SavedSignature(
    val id: String,
    val name: String,
    val imagePath: String,
    val createdEpochMs: Long
)
