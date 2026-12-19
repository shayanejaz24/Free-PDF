package com.example.freepdf.model

enum class ZoomMode {
    CUSTOM,
    FIT_WIDTH,
    FIT_PAGE
}

enum class ScrollMode {
    CONTINUOUS,
    SINGLE_PAGE
}

enum class SidebarTab {
    THUMBNAILS,
    BOOKMARKS
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class PageDimension(
    val widthPt: Float,
    val heightPt: Float
)

/**
 * Normalized [0f..1f] rectangle in top-left origin page space.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class PdfTextWord(
    val text: String,
    val bounds: NormalizedRect
)

data class SearchMatch(
    val id: String,
    val pageIndex: Int,
    val snippet: String,
    val rects: List<NormalizedRect>
)

data class PdfBookmarkNode(
    val id: String,
    val title: String,
    val pageIndex: Int,
    val level: Int = 0,
    val isUserAdded: Boolean = false
)

data class PdfMetadata(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val creator: String = "",
    val producer: String = "",
    val pdfVersion: String = "1.4"
)

sealed interface PdfEditAction {
    val label: String

    data class RotatePage(
        val pageIndex: Int,
        val previousDelta: Int,
        val newDelta: Int
    ) : PdfEditAction {
        override val label: String = "Rotate page ${pageIndex + 1}"
    }

    data class RotateAllPages(
        val previousRotations: Map<Int, Int>,
        val newRotations: Map<Int, Int>
    ) : PdfEditAction {
        override val label: String = "Rotate all pages"
    }

    data class AddBookmark(
        val bookmark: PdfBookmarkNode
    ) : PdfEditAction {
        override val label: String = "Add bookmark"
    }

    data class RemoveBookmark(
        val bookmark: PdfBookmarkNode
    ) : PdfEditAction {
        override val label: String = "Remove bookmark"
    }

    data class AddAnnotation(
        val annotation: PdfAnnotation
    ) : PdfEditAction {
        override val label: String = "Add annotation"
    }

    data class UpdateAnnotation(
        val previous: PdfAnnotation,
        val updated: PdfAnnotation
    ) : PdfEditAction {
        override val label: String = "Edit annotation"
    }

    data class RemoveAnnotation(
        val annotation: PdfAnnotation
    ) : PdfEditAction {
        override val label: String = "Delete annotation"
    }

    data class AddFormField(
        val field: PdfFormFieldItem
    ) : PdfEditAction {
        override val label: String = "Add form field"
    }

    data class UpdateFormFieldValue(
        val fieldId: String,
        val previousValue: String,
        val previousChecked: Boolean,
        val newValue: String,
        val newChecked: Boolean
    ) : PdfEditAction {
        override val label: String = "Fill form field"
    }

    data class SetFlattenForms(
        val previous: Boolean,
        val next: Boolean
    ) : PdfEditAction {
        override val label: String = if (next) "Enable form flattening" else "Disable form flattening"
    }

    // Phase 3 Content Editing Actions
    data class AddTextEdit(
        val edit: PdfTextBlockEdit
    ) : PdfEditAction {
        override val label: String = if (edit.isNewText) "Add text" else "Edit text"
    }

    data class UpdateTextEdit(
        val previous: PdfTextBlockEdit,
        val updated: PdfTextBlockEdit
    ) : PdfEditAction {
        override val label: String = "Modify text"
    }

    data class RemoveTextEdit(
        val edit: PdfTextBlockEdit
    ) : PdfEditAction {
        override val label: String = "Delete text"
    }

    data class UpdateEmbeddedImage(
        val previous: PdfEmbeddedImageItem,
        val updated: PdfEmbeddedImageItem
    ) : PdfEditAction {
        override val label: String = if (updated.deleted && !previous.deleted) "Delete embedded image" else "Edit embedded image"
    }

    data class SetHeaderFooter(
        val previous: HeaderFooterConfig,
        val next: HeaderFooterConfig
    ) : PdfEditAction {
        override val label: String = "Update header/footer"
    }

    data class SetWatermark(
        val previous: WatermarkConfig,
        val next: WatermarkConfig
    ) : PdfEditAction {
        override val label: String = if (next.enabled) "Apply watermark" else "Remove watermark"
    }

    data class SetBackground(
        val previous: BackgroundConfig,
        val next: BackgroundConfig
    ) : PdfEditAction {
        override val label: String = if (next.enabled) "Apply background" else "Remove background"
    }

    data class AddLink(
        val link: PdfLinkItem
    ) : PdfEditAction {
        override val label: String = "Add link"
    }

    data class UpdateLink(
        val previous: PdfLinkItem,
        val updated: PdfLinkItem
    ) : PdfEditAction {
        override val label: String = if (updated.deleted && !previous.deleted) "Delete link" else "Edit link"
    }

    data class RemoveLink(
        val link: PdfLinkItem
    ) : PdfEditAction {
        override val label: String = "Delete link"
    }

    data class AddRedactionMark(
        val mark: RedactionMark
    ) : PdfEditAction {
        override val label: String = "Mark redaction"
    }

    data class RemoveRedactionMark(
        val mark: RedactionMark
    ) : PdfEditAction {
        override val label: String = "Remove redaction mark"
    }

    data class UpdateRedactionMark(
        val previous: RedactionMark,
        val updated: RedactionMark
    ) : PdfEditAction {
        override val label: String = "Adjust redaction mark"
    }

    data class ReplaceWorkingFileSnapshot(
        override val label: String,
        val previousFilePath: String,
        val previousFileSizeBytes: Long,
        val previousPageCount: Int,
        val previousCurrentPage: Int,
        val previousPageSizes: List<PageDimension>,
        val previousPageRotations: Map<Int, Int>,
        val previousAnnotations: List<PdfAnnotation> = emptyList(),
        val previousFormFields: List<PdfFormFieldItem> = emptyList(),
        val previousTextEdits: List<PdfTextBlockEdit> = emptyList(),
        val previousEmbeddedImages: List<PdfEmbeddedImageItem> = emptyList(),
        val previousLinks: List<PdfLinkItem> = emptyList(),
        val previousRedactionMarks: List<RedactionMark> = emptyList(),
        val newFilePath: String,
        val newFileSizeBytes: Long,
        val newPageCount: Int,
        val newCurrentPage: Int,
        val newPageSizes: List<PageDimension>,
        val newPageRotations: Map<Int, Int>,
        val newAnnotations: List<PdfAnnotation> = emptyList(),
        val newFormFields: List<PdfFormFieldItem> = emptyList(),
        val newTextEdits: List<PdfTextBlockEdit> = emptyList(),
        val newEmbeddedImages: List<PdfEmbeddedImageItem> = emptyList(),
        val newLinks: List<PdfLinkItem> = emptyList(),
        val newRedactionMarks: List<RedactionMark> = emptyList()
    ) : PdfEditAction
}

data class PdfDocumentTab(
    val id: String,
    val displayName: String,
    val workingFilePath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val currentPage: Int = 0,
    val zoomScale: Float = 1.0f,
    val zoomMode: ZoomMode = ZoomMode.FIT_WIDTH,
    val scrollMode: ScrollMode = ScrollMode.CONTINUOUS,
    val pageRotations: Map<Int, Int> = emptyMap(),
    val outline: List<PdfBookmarkNode> = emptyList(),
    val userBookmarks: List<PdfBookmarkNode> = emptyList(),
    val annotations: List<PdfAnnotation> = emptyList(),
    val formFields: List<PdfFormFieldItem> = emptyList(),
    val flattenFormsOnExport: Boolean = false,
    val textBlockEdits: List<PdfTextBlockEdit> = emptyList(),
    val embeddedImages: List<PdfEmbeddedImageItem> = emptyList(),
    val headerFooter: HeaderFooterConfig = HeaderFooterConfig(),
    val watermark: WatermarkConfig = WatermarkConfig(),
    val background: BackgroundConfig = BackgroundConfig(),
    val links: List<PdfLinkItem> = emptyList(),
    val redactionMarks: List<RedactionMark> = emptyList(),
    val metadata: PdfMetadata = PdfMetadata(),
    val pageSizes: List<PageDimension> = emptyList(),
    val undoStack: List<PdfEditAction> = emptyList(),
    val redoStack: List<PdfEditAction> = emptyList(),
    val isDirty: Boolean = false,
    val lastOpenedEpochMs: Long = System.currentTimeMillis(),
    val sourceUriString: String? = null,
    val hasPersistableWriteAccess: Boolean = false
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun extraRotationForPage(pageIndex: Int): Int =
        ((pageRotations[pageIndex] ?: 0) % 360 + 360) % 360

    fun effectiveSizeForPage(pageIndex: Int): PageDimension {
        val base = pageSizes.getOrNull(pageIndex) ?: PageDimension(612f, 792f)
        val extra = extraRotationForPage(pageIndex)
        return if (extra == 90 || extra == 270) {
            PageDimension(base.heightPt, base.widthPt)
        } else {
            base
        }
    }
}

data class TextSelectionState(
    val pageIndex: Int = -1,
    val selectedWordIndices: Set<Int> = emptySet(),
    val selectedText: String = ""
)
