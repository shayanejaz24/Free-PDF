package com.example.freepdf.engine

import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEditAction

/**
 * Pure, deterministic undo/redo state transition engine for Phase 1–3 PDF tab edits.
 */
object UndoRedoEngine {

    fun executeAction(tab: PdfDocumentTab, action: PdfEditAction): PdfDocumentTab {
        val updated = applyForward(tab, action)
        return updated.copy(
            undoStack = tab.undoStack + action,
            redoStack = emptyList(),
            isDirty = true
        )
    }

    fun undo(tab: PdfDocumentTab): PdfDocumentTab {
        val last = tab.undoStack.lastOrNull() ?: return tab
        val reverted = applyReverse(tab, last)
        val remainingUndo = tab.undoStack.dropLast(1)
        return reverted.copy(
            undoStack = remainingUndo,
            redoStack = tab.redoStack + last,
            isDirty = remainingUndo.isNotEmpty()
        )
    }

    fun redo(tab: PdfDocumentTab): PdfDocumentTab {
        val next = tab.redoStack.lastOrNull() ?: return tab
        val reapplied = applyForward(tab, next)
        return reapplied.copy(
            undoStack = tab.undoStack + next,
            redoStack = tab.redoStack.dropLast(1),
            isDirty = true
        )
    }

    private fun applyForward(tab: PdfDocumentTab, action: PdfEditAction): PdfDocumentTab {
        return when (action) {
            is PdfEditAction.RotatePage -> {
                val map = tab.pageRotations.toMutableMap()
                val norm = PdfEngine.normalizeRotation(action.newDelta)
                if (norm == 0) map.remove(action.pageIndex) else map[action.pageIndex] = norm
                tab.copy(pageRotations = map)
            }
            is PdfEditAction.RotateAllPages -> tab.copy(pageRotations = action.newRotations)
            is PdfEditAction.AddBookmark -> {
                if (tab.userBookmarks.any { it.id == action.bookmark.id }) tab
                else tab.copy(userBookmarks = tab.userBookmarks + action.bookmark)
            }
            is PdfEditAction.RemoveBookmark -> {
                tab.copy(userBookmarks = tab.userBookmarks.filterNot { it.id == action.bookmark.id })
            }
            is PdfEditAction.AddAnnotation -> {
                if (tab.annotations.any { it.id == action.annotation.id }) tab
                else tab.copy(annotations = tab.annotations + action.annotation)
            }
            is PdfEditAction.UpdateAnnotation -> {
                tab.copy(
                    annotations = tab.annotations.map {
                        if (it.id == action.updated.id) action.updated else it
                    }
                )
            }
            is PdfEditAction.RemoveAnnotation -> {
                tab.copy(annotations = tab.annotations.filterNot { it.id == action.annotation.id })
            }
            is PdfEditAction.AddFormField -> {
                if (tab.formFields.any { it.id == action.field.id }) tab
                else tab.copy(formFields = tab.formFields + action.field)
            }
            is PdfEditAction.UpdateFormFieldValue -> {
                tab.copy(
                    formFields = tab.formFields.map { field ->
                        if (field.id == action.fieldId) {
                            field.copy(value = action.newValue, checked = action.newChecked)
                        } else {
                            field
                        }
                    }
                )
            }
            is PdfEditAction.SetFlattenForms -> tab.copy(flattenFormsOnExport = action.next)
            is PdfEditAction.AddTextEdit -> {
                if (tab.textBlockEdits.any { it.id == action.edit.id }) tab
                else tab.copy(textBlockEdits = tab.textBlockEdits + action.edit)
            }
            is PdfEditAction.UpdateTextEdit -> {
                tab.copy(
                    textBlockEdits = tab.textBlockEdits.map {
                        if (it.id == action.updated.id) action.updated else it
                    }
                )
            }
            is PdfEditAction.RemoveTextEdit -> {
                tab.copy(textBlockEdits = tab.textBlockEdits.filterNot { it.id == action.edit.id })
            }
            is PdfEditAction.UpdateEmbeddedImage -> {
                tab.copy(
                    embeddedImages = tab.embeddedImages.map {
                        if (it.id == action.updated.id) action.updated else it
                    }
                )
            }
            is PdfEditAction.SetHeaderFooter -> tab.copy(headerFooter = action.next)
            is PdfEditAction.SetWatermark -> tab.copy(watermark = action.next)
            is PdfEditAction.SetBackground -> tab.copy(background = action.next)
            is PdfEditAction.AddLink -> {
                if (tab.links.any { it.id == action.link.id }) tab
                else tab.copy(links = tab.links + action.link)
            }
            is PdfEditAction.UpdateLink -> {
                tab.copy(
                    links = tab.links.map {
                        if (it.id == action.updated.id) action.updated else it
                    }
                )
            }
            is PdfEditAction.RemoveLink -> {
                tab.copy(links = tab.links.filterNot { it.id == action.link.id })
            }
            is PdfEditAction.AddRedactionMark -> {
                if (tab.redactionMarks.any { it.id == action.mark.id }) tab
                else tab.copy(redactionMarks = tab.redactionMarks + action.mark)
            }
            is PdfEditAction.RemoveRedactionMark -> {
                tab.copy(redactionMarks = tab.redactionMarks.filterNot { it.id == action.mark.id })
            }
            is PdfEditAction.UpdateRedactionMark -> {
                tab.copy(
                    redactionMarks = tab.redactionMarks.map {
                        if (it.id == action.updated.id) action.updated else it
                    }
                )
            }
            is PdfEditAction.ReplaceWorkingFileSnapshot -> {
                tab.copy(
                    workingFilePath = action.newFilePath,
                    fileSizeBytes = action.newFileSizeBytes,
                    pageCount = action.newPageCount,
                    currentPage = action.newCurrentPage,
                    pageSizes = action.newPageSizes,
                    pageRotations = action.newPageRotations,
                    annotations = action.newAnnotations,
                    formFields = action.newFormFields,
                    textBlockEdits = action.newTextEdits,
                    embeddedImages = action.newEmbeddedImages,
                    links = action.newLinks,
                    redactionMarks = action.newRedactionMarks
                )
            }
        }
    }

    private fun applyReverse(tab: PdfDocumentTab, action: PdfEditAction): PdfDocumentTab {
        return when (action) {
            is PdfEditAction.RotatePage -> {
                val map = tab.pageRotations.toMutableMap()
                val norm = PdfEngine.normalizeRotation(action.previousDelta)
                if (norm == 0) map.remove(action.pageIndex) else map[action.pageIndex] = norm
                tab.copy(pageRotations = map)
            }
            is PdfEditAction.RotateAllPages -> tab.copy(pageRotations = action.previousRotations)
            is PdfEditAction.AddBookmark -> {
                tab.copy(userBookmarks = tab.userBookmarks.filterNot { it.id == action.bookmark.id })
            }
            is PdfEditAction.RemoveBookmark -> {
                tab.copy(userBookmarks = tab.userBookmarks + action.bookmark)
            }
            is PdfEditAction.AddAnnotation -> {
                tab.copy(annotations = tab.annotations.filterNot { it.id == action.annotation.id })
            }
            is PdfEditAction.UpdateAnnotation -> {
                tab.copy(
                    annotations = tab.annotations.map {
                        if (it.id == action.previous.id) action.previous else it
                    }
                )
            }
            is PdfEditAction.RemoveAnnotation -> {
                tab.copy(annotations = tab.annotations + action.annotation)
            }
            is PdfEditAction.AddFormField -> {
                tab.copy(formFields = tab.formFields.filterNot { it.id == action.field.id })
            }
            is PdfEditAction.UpdateFormFieldValue -> {
                tab.copy(
                    formFields = tab.formFields.map { field ->
                        if (field.id == action.fieldId) {
                            field.copy(value = action.previousValue, checked = action.previousChecked)
                        } else {
                            field
                        }
                    }
                )
            }
            is PdfEditAction.SetFlattenForms -> tab.copy(flattenFormsOnExport = action.previous)
            is PdfEditAction.AddTextEdit -> {
                tab.copy(textBlockEdits = tab.textBlockEdits.filterNot { it.id == action.edit.id })
            }
            is PdfEditAction.UpdateTextEdit -> {
                tab.copy(
                    textBlockEdits = tab.textBlockEdits.map {
                        if (it.id == action.previous.id) action.previous else it
                    }
                )
            }
            is PdfEditAction.RemoveTextEdit -> {
                tab.copy(textBlockEdits = tab.textBlockEdits + action.edit)
            }
            is PdfEditAction.UpdateEmbeddedImage -> {
                tab.copy(
                    embeddedImages = tab.embeddedImages.map {
                        if (it.id == action.previous.id) action.previous else it
                    }
                )
            }
            is PdfEditAction.SetHeaderFooter -> tab.copy(headerFooter = action.previous)
            is PdfEditAction.SetWatermark -> tab.copy(watermark = action.previous)
            is PdfEditAction.SetBackground -> tab.copy(background = action.previous)
            is PdfEditAction.AddLink -> {
                tab.copy(links = tab.links.filterNot { it.id == action.link.id })
            }
            is PdfEditAction.UpdateLink -> {
                tab.copy(
                    links = tab.links.map {
                        if (it.id == action.previous.id) action.previous else it
                    }
                )
            }
            is PdfEditAction.RemoveLink -> {
                tab.copy(links = tab.links + action.link)
            }
            is PdfEditAction.AddRedactionMark -> {
                tab.copy(redactionMarks = tab.redactionMarks.filterNot { it.id == action.mark.id })
            }
            is PdfEditAction.RemoveRedactionMark -> {
                tab.copy(redactionMarks = tab.redactionMarks + action.mark)
            }
            is PdfEditAction.UpdateRedactionMark -> {
                tab.copy(
                    redactionMarks = tab.redactionMarks.map {
                        if (it.id == action.previous.id) action.previous else it
                    }
                )
            }
            is PdfEditAction.ReplaceWorkingFileSnapshot -> {
                tab.copy(
                    workingFilePath = action.previousFilePath,
                    fileSizeBytes = action.previousFileSizeBytes,
                    pageCount = action.previousPageCount,
                    currentPage = action.previousCurrentPage,
                    pageSizes = action.previousPageSizes,
                    pageRotations = action.previousPageRotations,
                    annotations = action.previousAnnotations,
                    formFields = action.previousFormFields,
                    textBlockEdits = action.previousTextEdits,
                    embeddedImages = action.previousEmbeddedImages,
                    links = action.previousLinks,
                    redactionMarks = action.previousRedactionMarks
                )
            }
        }
    }
}
