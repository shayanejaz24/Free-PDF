package com.example.freepdf.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.freepdf.engine.CompressionResult
import com.example.freepdf.engine.PagePlanEntry
import com.example.freepdf.engine.PdfAndroidCompressHelper
import com.example.freepdf.engine.PdfContentEditEngine
import com.example.freepdf.engine.PdfConvertEngine
import com.example.freepdf.engine.PdfEngine
import com.example.freepdf.engine.PdfOrganizeEngine
import com.example.freepdf.engine.PdfPasswordRequiredException
import com.example.freepdf.model.CompressionPreset
import com.example.freepdf.model.ExportImageFormat
import com.example.freepdf.model.OfficeExportFormat
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfBookmarkNode
import com.example.freepdf.model.PdfDocumentTab
import com.example.freepdf.model.PdfEditAction
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.SavedSignature
import com.example.freepdf.model.ScanFilterMode
import com.example.freepdf.model.ScrollMode
import com.example.freepdf.model.SplitMode
import com.example.freepdf.model.ThemeMode
import com.example.freepdf.model.ZoomMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

private val Context.freePdfDataStore by preferencesDataStore(name = "freepdf_prefs")

sealed interface MergeSourceSpec {
    data class OpenTab(val tab: PdfDocumentTab) : MergeSourceSpec
    data class ExternalUri(val uri: Uri, val displayName: String) : MergeSourceSpec
}

data class PersistedPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val nightInkMode: Boolean = false,
    val activeTabId: String? = null,
    val sessionJson: String = "",
    val signaturesJson: String = ""
)

class SessionRepository(private val context: Context) {

    private val workspaceDir: File
        get() = File(context.filesDir, "workspace").apply { mkdirs() }

    private val imagesDir: File
        get() = File(context.filesDir, "images").apply { mkdirs() }

    private val signaturesDir: File
        get() = File(context.filesDir, "signatures").apply { mkdirs() }

    private val scansDir: File
        get() = File(context.filesDir, "scans").apply { mkdirs() }

    private val splitsDir: File
        get() = File(context.filesDir, "splits").apply { mkdirs() }

    private val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    private val cameraInsertDir: File
        get() = File(context.cacheDir, "camera_insert").apply { mkdirs() }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NIGHT_INK = booleanPreferencesKey("night_ink")
        val ACTIVE_TAB_ID = stringPreferencesKey("active_tab_id")
        val SESSION_JSON = stringPreferencesKey("session_json")
        val SIGNATURES_JSON = stringPreferencesKey("signatures_json")
    }

    val preferencesFlow: Flow<PersistedPreferences> = context.freePdfDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        PersistedPreferences(
            themeMode = theme,
            nightInkMode = prefs[Keys.NIGHT_INK] ?: false,
            activeTabId = prefs[Keys.ACTIVE_TAB_ID],
            sessionJson = prefs[Keys.SESSION_JSON] ?: "",
            signaturesJson = prefs[Keys.SIGNATURES_JSON] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.freePdfDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNightInkMode(enabled: Boolean) {
        context.freePdfDataStore.edit { it[Keys.NIGHT_INK] = enabled }
    }

    suspend fun importUriToWorkspace(uri: Uri): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val id = UUID.randomUUID().toString()
            val displayName = resolveDisplayName(uri) ?: "Document_${id.take(6)}.pdf"
            val targetFile = File(workspaceDir, "$id.pdf")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Could not read selected PDF stream.")

            if (targetFile.length() == 0L) {
                targetFile.delete()
                error("Selected PDF file is empty.")
            }

            val parsed = try {
                PdfEngine.loadDocumentInfo(targetFile)
            } catch (pwdEx: InvalidPasswordException) {
                throw PdfPasswordRequiredException(targetFile, displayName, pwdEx)
            }

            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val canWriteOriginal = hasWriteAccessForUri(uri)

            PdfDocumentTab(
                id = id,
                displayName = displayName,
                workingFilePath = targetFile.absolutePath,
                fileSizeBytes = targetFile.length(),
                pageCount = parsed.pageCount,
                outline = parsed.outline,
                formFields = parsed.formFields,
                embeddedImages = parsed.embeddedImages,
                links = parsed.links,
                metadata = parsed.metadata,
                pageSizes = parsed.pageSizes,
                sourceUriString = uri.toString(),
                hasPersistableWriteAccess = canWriteOriginal
            )
        }
    }

    suspend fun importImageUriToLocal(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val target = File(imagesDir, "$id.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Could not read selected image.")
            if (target.length() == 0L) {
                target.delete()
                error("Selected image is empty.")
            }
            target.absolutePath
        }
    }

    suspend fun saveBitmapAsSignature(name: String, bitmap: Bitmap): Result<SavedSignature> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = UUID.randomUUID().toString()
                val file = File(signaturesDir, "sig_$id.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val sig = SavedSignature(
                    id = id,
                    name = name.ifBlank { "Signature" },
                    imagePath = file.absolutePath,
                    createdEpochMs = System.currentTimeMillis()
                )
                val existing = loadSavedSignatures().filter { File(it.imagePath).exists() }
                persistSavedSignatures(existing + sig)
                sig
            }
        }

    suspend fun loadSavedSignatures(): List<SavedSignature> = withContext(Dispatchers.IO) {
        val raw = preferencesFlow.first().signaturesJson
        if (raw.isBlank()) return@withContext emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return@withContext emptyList()
        val list = mutableListOf<SavedSignature>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val path = o.optString("imagePath")
            if (File(path).exists()) {
                list.add(
                    SavedSignature(
                        id = o.optString("id"),
                        name = o.optString("name", "Signature"),
                        imagePath = path,
                        createdEpochMs = o.optLong("createdEpochMs", 0L)
                    )
                )
            }
        }
        list
    }

    suspend fun deleteSavedSignature(sigId: String): List<SavedSignature> = withContext(Dispatchers.IO) {
        val current = loadSavedSignatures()
        val target = current.firstOrNull { it.id == sigId }
        if (target != null) {
            runCatching { File(target.imagePath).delete() }
        }
        val remaining = current.filterNot { it.id == sigId }
        persistSavedSignatures(remaining)
        remaining
    }

    private suspend fun persistSavedSignatures(list: List<SavedSignature>) {
        val arr = JSONArray()
        list.forEach { sig ->
            arr.put(JSONObject().apply {
                put("id", sig.id)
                put("name", sig.name)
                put("imagePath", sig.imagePath)
                put("createdEpochMs", sig.createdEpochMs)
            })
        }
        context.freePdfDataStore.edit { it[Keys.SIGNATURES_JSON] = arr.toString() }
    }

    suspend fun createSampleWorkspaceTab(): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val id = UUID.randomUUID().toString()
            val targetFile = File(workspaceDir, "$id.pdf")
            PdfEngine.createSamplePdf(targetFile)
            val parsed = PdfEngine.loadDocumentInfo(targetFile)
            PdfDocumentTab(
                id = id,
                displayName = "FreePDF_Field_Guide.pdf",
                workingFilePath = targetFile.absolutePath,
                fileSizeBytes = targetFile.length(),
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

    suspend fun insertBlankPageSnapshot(
        tab: PdfDocumentTab,
        insertAfterIndex: Int
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_snap_${UUID.randomUUID().toString().take(8)}.pdf")
            PdfContentEditEngine.insertBlankPage(source, nextFile, insertAfterIndex)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)

            val shiftAfter = insertAfterIndex
            val shiftedRotations = tab.pageRotations.mapKeys { (idx, _) ->
                if (idx > shiftAfter) idx + 1 else idx
            }
            val shiftedAnns = shiftAnnotationsOnInsert(tab.annotations, shiftAfter)
            val shiftedForms = shiftFormsOnInsert(tab.formFields, shiftAfter)
            val shiftedTexts = shiftTextEditsOnInsert(tab.textBlockEdits, shiftAfter)
            val shiftedLinks = shiftLinksOnInsert(tab.links, shiftAfter)

            PdfEditAction.ReplaceWorkingFileSnapshot(
                label = "Insert blank page",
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
                newFilePath = nextFile.absolutePath,
                newFileSizeBytes = nextFile.length(),
                newPageCount = parsed.pageCount,
                newCurrentPage = (insertAfterIndex + 1).coerceIn(0, max(0, parsed.pageCount - 1)),
                newPageSizes = parsed.pageSizes,
                newPageRotations = shiftedRotations,
                newAnnotations = shiftedAnns,
                newFormFields = shiftedForms,
                newTextEdits = shiftedTexts,
                newEmbeddedImages = parsed.embeddedImages,
                newLinks = mergeCustomLinksAfterInsert(shiftedLinks, parsed.links)
            )
        }
    }

    suspend fun deletePageSnapshot(
        tab: PdfDocumentTab,
        pageIndex: Int
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_snap_${UUID.randomUUID().toString().take(8)}.pdf")
            PdfContentEditEngine.deletePage(source, nextFile, pageIndex)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)

            val shiftedRotations = buildMap {
                tab.pageRotations.forEach { (idx, deg) ->
                    when {
                        idx < pageIndex -> put(idx, deg)
                        idx > pageIndex -> put(idx - 1, deg)
                    }
                }
            }
            val shiftedAnns = shiftAnnotationsOnDelete(tab.annotations, pageIndex)
            val shiftedForms = shiftFormsOnDelete(tab.formFields, pageIndex)
            val shiftedTexts = shiftTextEditsOnDelete(tab.textBlockEdits, pageIndex)
            val shiftedLinks = shiftLinksOnDelete(tab.links, pageIndex)

            PdfEditAction.ReplaceWorkingFileSnapshot(
                label = "Delete page ${pageIndex + 1}",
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
                newFilePath = nextFile.absolutePath,
                newFileSizeBytes = nextFile.length(),
                newPageCount = parsed.pageCount,
                newCurrentPage = pageIndex.coerceIn(0, max(0, parsed.pageCount - 1)),
                newPageSizes = parsed.pageSizes,
                newPageRotations = shiftedRotations,
                newAnnotations = shiftedAnns,
                newFormFields = shiftedForms,
                newTextEdits = shiftedTexts,
                newEmbeddedImages = parsed.embeddedImages,
                newLinks = mergeCustomLinksAfterInsert(shiftedLinks, parsed.links)
            )
        }
    }

    suspend fun replacePageSnapshot(
        tab: PdfDocumentTab,
        pageIndex: Int,
        replacementUri: Uri
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val tempRep = File(workspaceDir, "tmp_rep_${UUID.randomUUID().toString().take(8)}.pdf")
            try {
                context.contentResolver.openInputStream(replacementUri)?.use { input ->
                    FileOutputStream(tempRep).use { output -> input.copyTo(output) }
                } ?: error("Could not read replacement PDF.")
                val source = File(tab.workingFilePath)
                val nextFile = File(workspaceDir, "${tab.id}_snap_${UUID.randomUUID().toString().take(8)}.pdf")
                PdfContentEditEngine.replacePageFromPdf(source, tempRep, nextFile, pageIndex)
                val parsed = PdfEngine.loadDocumentInfo(nextFile)

                val keptAnns = tab.annotations.filterNot { it.pageIndex == pageIndex }
                val keptForms = tab.formFields.filterNot { it.pageIndex == pageIndex }
                val keptTexts = tab.textBlockEdits.filterNot { it.pageIndex == pageIndex }
                val keptLinks = tab.links.filterNot { it.pageIndex == pageIndex }

                PdfEditAction.ReplaceWorkingFileSnapshot(
                    label = "Replace page ${pageIndex + 1}",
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
                    newFilePath = nextFile.absolutePath,
                    newFileSizeBytes = nextFile.length(),
                    newPageCount = parsed.pageCount,
                    newCurrentPage = pageIndex.coerceIn(0, max(0, parsed.pageCount - 1)),
                    newPageSizes = parsed.pageSizes,
                    newPageRotations = tab.pageRotations - pageIndex,
                    newAnnotations = keptAnns,
                    newFormFields = keptForms,
                    newTextEdits = keptTexts,
                    newEmbeddedImages = parsed.embeddedImages,
                    newLinks = mergeCustomLinksAfterInsert(keptLinks, parsed.links)
                )
            } finally {
                tempRep.delete()
            }
        }
    }

    suspend fun cropPagesSnapshot(
        tab: PdfDocumentTab,
        pageIndexOrNull: Int?,
        leftInset: Float,
        topInset: Float,
        rightInset: Float,
        bottomInset: Float
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_snap_${UUID.randomUUID().toString().take(8)}.pdf")
            PdfContentEditEngine.cropPages(
                sourceFile = source,
                targetFile = nextFile,
                pageIndexOrNull = pageIndexOrNull,
                leftInsetFraction = leftInset,
                topInsetFraction = topInset,
                rightInsetFraction = rightInset,
                bottomInsetFraction = bottomInset
            )
            val parsed = PdfEngine.loadDocumentInfo(nextFile)

            PdfEditAction.ReplaceWorkingFileSnapshot(
                label = if (pageIndexOrNull != null) "Crop page ${pageIndexOrNull + 1}" else "Crop all pages",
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
                newFilePath = nextFile.absolutePath,
                newFileSizeBytes = nextFile.length(),
                newPageCount = parsed.pageCount,
                newCurrentPage = tab.currentPage.coerceIn(0, max(0, parsed.pageCount - 1)),
                newPageSizes = parsed.pageSizes,
                newPageRotations = tab.pageRotations,
                newAnnotations = tab.annotations,
                newFormFields = tab.formFields,
                newTextEdits = tab.textBlockEdits,
                newEmbeddedImages = parsed.embeddedImages,
                newLinks = tab.links
            )
        }
    }

    suspend fun exportTabToUri(tab: PdfDocumentTab, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                PdfEngine.ensureInitialized(context)
                val source = File(tab.workingFilePath)
                if (!source.exists()) error("Working PDF file no longer exists.")
                val out = runCatching {
                    context.contentResolver.openOutputStream(destinationUri, "wt")
                }.getOrNull() ?: context.contentResolver.openOutputStream(destinationUri)
                    ?: error("Could not open export destination.")
                out.use { stream ->
                    PdfEngine.saveEditedPdf(
                        sourceFile = source,
                        outputStream = stream,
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
            }
        }

    suspend fun saveTabInPlace(tab: PdfDocumentTab): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uriStr = tab.sourceUriString ?: error("No original file URI is linked to this tab.")
            val uri = Uri.parse(uriStr)
            if (!hasWriteAccessForUri(uri)) {
                error("Write permission to original file is unavailable.")
            }
            exportTabToUri(tab, uri).getOrThrow()
        }
    }

    suspend fun saveTabToDownloads(tab: PdfDocumentTab): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw UnsupportedOperationException("Scoped Downloads save requires Android 10+; use Export As.")
            }
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            if (!source.exists()) error("Working PDF file no longer exists.")

            val baseName = sanitizePdfFilename(tab.displayName)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, baseName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FreePDF")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create Downloads entry.")

            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    PdfEngine.saveEditedPdf(
                        sourceFile = source,
                        outputStream = out,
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
                } ?: error("Could not write to Downloads.")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(insertedUri, doneValues, null, null)
                baseName
            } catch (t: Throwable) {
                runCatching { resolver.delete(insertedUri, null, null) }
                throw t
            }
        }
    }

    suspend fun prepareShareablePdfUri(tab: PdfDocumentTab): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            if (!source.exists()) error("Working PDF file no longer exists.")
            val safeName = sanitizePdfFilename(tab.displayName)
            val exportFile = File(exportsDir, safeName)
            FileOutputStream(exportFile).use { out ->
                PdfEngine.saveEditedPdf(
                    sourceFile = source,
                    outputStream = out,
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
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        }
    }

    fun createInsertImageTempUri(): Uri {
        val file = File(cameraInsertDir, "insert_${UUID.randomUUID().toString().take(8)}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun hasWriteAccessForUri(uri: Uri): Boolean {
        val hasPersisted = runCatching {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        }.getOrDefault(false)
        if (hasPersisted) return true
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun sanitizePdfFilename(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "FreePDF_Export.pdf" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    }

    fun deleteWorkingFile(tab: PdfDocumentTab) {
        runCatching {
            File(tab.workingFilePath).takeIf { it.exists() }?.delete()
            (tab.undoStack + tab.redoStack).filterIsInstance<PdfEditAction.ReplaceWorkingFileSnapshot>()
                .forEach { snap ->
                    File(snap.previousFilePath).takeIf { it.exists() }?.delete()
                    File(snap.newFilePath).takeIf { it.exists() }?.delete()
                }
        }
    }

    suspend fun saveSession(tabs: List<PdfDocumentTab>, activeTabId: String?) {
        val json = withContext(Dispatchers.Default) { serializeTabs(tabs) }
        context.freePdfDataStore.edit { prefs ->
            prefs[Keys.SESSION_JSON] = json
            if (activeTabId != null) {
                prefs[Keys.ACTIVE_TAB_ID] = activeTabId
            } else {
                prefs.remove(Keys.ACTIVE_TAB_ID)
            }
        }
    }

    suspend fun restoreSession(): Pair<List<PdfDocumentTab>, String?> = withContext(Dispatchers.IO) {
        PdfEngine.ensureInitialized(context)
        val prefs = preferencesFlow.first()
        if (prefs.sessionJson.isBlank()) return@withContext emptyList<PdfDocumentTab>() to null

        val restored = mutableListOf<PdfDocumentTab>()
        val arr = runCatching { JSONArray(prefs.sessionJson) }.getOrNull()
            ?: return@withContext emptyList<PdfDocumentTab>() to null

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val path = obj.optString("workingFilePath")
            val file = File(path)
            if (!file.exists() || file.length() == 0L) continue

            val parsed = runCatching { PdfEngine.loadDocumentInfo(file) }.getOrNull() ?: continue
            val rotMap = mutableMapOf<Int, Int>()
            obj.optJSONObject("pageRotations")?.let { rotObj ->
                val keys = rotObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val pageIdx = k.toIntOrNull()
                    if (pageIdx != null) rotMap[pageIdx] = rotObj.optInt(k, 0)
                }
            }

            val userBookmarks = mutableListOf<PdfBookmarkNode>()
            obj.optJSONArray("userBookmarks")?.let { bmArr ->
                for (b in 0 until bmArr.length()) {
                    val bmObj = bmArr.optJSONObject(b) ?: continue
                    userBookmarks.add(
                        PdfBookmarkNode(
                            id = bmObj.optString("id", UUID.randomUUID().toString()),
                            title = bmObj.optString("title", "Bookmark"),
                            pageIndex = bmObj.optInt("pageIndex", 0)
                                .coerceIn(0, (parsed.pageCount - 1).coerceAtLeast(0)),
                            level = 0,
                            isUserAdded = true
                        )
                    )
                }
            }

            val annotations = SessionJsonCodec.deserializeAnnotations(obj.optJSONArray("annotations"))
            val savedForms = SessionJsonCodec.deserializeFormFields(obj.optJSONArray("formFields"))
            val mergedForms = if (savedForms.isNotEmpty()) savedForms else parsed.formFields
            val textEdits = SessionJsonCodec.deserializeTextEdits(obj.optJSONArray("textBlockEdits"))
            val savedEmb = SessionJsonCodec.deserializeEmbeddedImages(obj.optJSONArray("embeddedImages"))
            val mergedEmb = if (savedEmb.isNotEmpty()) savedEmb else parsed.embeddedImages
            val savedLinks = SessionJsonCodec.deserializeLinks(obj.optJSONArray("links"))
            val mergedLinks = if (savedLinks.isNotEmpty()) savedLinks else parsed.links

            val restoredUriStr = obj.optString("sourceUriString").takeIf { it.isNotBlank() }
            val restoredWriteAccess = if (restoredUriStr != null && obj.optBoolean("hasPersistableWriteAccess", false)) {
                hasWriteAccessForUri(Uri.parse(restoredUriStr))
            } else {
                false
            }

            restored.add(
                PdfDocumentTab(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    displayName = obj.optString("displayName", file.name),
                    workingFilePath = path,
                    fileSizeBytes = file.length(),
                    pageCount = parsed.pageCount,
                    currentPage = obj.optInt("currentPage", 0)
                        .coerceIn(0, (parsed.pageCount - 1).coerceAtLeast(0)),
                    zoomScale = obj.optDouble("zoomScale", 1.0).toFloat().coerceIn(0.4f, 4.0f),
                    zoomMode = runCatching { ZoomMode.valueOf(obj.optString("zoomMode")) }
                        .getOrDefault(ZoomMode.FIT_WIDTH),
                    scrollMode = runCatching { ScrollMode.valueOf(obj.optString("scrollMode")) }
                        .getOrDefault(ScrollMode.CONTINUOUS),
                    pageRotations = rotMap,
                    outline = parsed.outline,
                    userBookmarks = userBookmarks,
                    annotations = annotations,
                    formFields = mergedForms,
                    flattenFormsOnExport = obj.optBoolean("flattenFormsOnExport", false),
                    textBlockEdits = textEdits,
                    embeddedImages = mergedEmb,
                    headerFooter = SessionJsonCodec.deserializeHeaderFooter(obj.optJSONObject("headerFooter")),
                    watermark = SessionJsonCodec.deserializeWatermark(obj.optJSONObject("watermark")),
                    background = SessionJsonCodec.deserializeBackground(obj.optJSONObject("background")),
                    links = mergedLinks,
                    redactionMarks = SessionJsonCodec.deserializeRedactionMarks(obj.optJSONArray("redactionMarks")),
                    metadata = parsed.metadata,
                    pageSizes = parsed.pageSizes,
                    isDirty = obj.optBoolean("isDirty", false),
                    sourceUriString = restoredUriStr,
                    hasPersistableWriteAccess = restoredWriteAccess
                )
            )
        }
        val activeId = prefs.activeTabId?.takeIf { id -> restored.any { it.id == id } }
            ?: restored.firstOrNull()?.id
        restored to activeId
    }

    private fun serializeTabs(tabs: List<PdfDocumentTab>): String {
        val arr = JSONArray()
        for (tab in tabs) {
            val obj = JSONObject().apply {
                put("id", tab.id)
                put("displayName", tab.displayName)
                put("workingFilePath", tab.workingFilePath)
                put("currentPage", tab.currentPage)
                put("zoomScale", tab.zoomScale.toDouble())
                put("zoomMode", tab.zoomMode.name)
                put("scrollMode", tab.scrollMode.name)
                put("flattenFormsOnExport", tab.flattenFormsOnExport)
                put("isDirty", tab.isDirty)
                if (tab.sourceUriString != null) put("sourceUriString", tab.sourceUriString)
                put("hasPersistableWriteAccess", tab.hasPersistableWriteAccess)

                val rotObj = JSONObject()
                tab.pageRotations.forEach { (k, v) -> if (v % 360 != 0) rotObj.put(k.toString(), v) }
                put("pageRotations", rotObj)

                val bmArr = JSONArray()
                tab.userBookmarks.forEach { bm ->
                    bmArr.put(JSONObject().apply {
                        put("id", bm.id)
                        put("title", bm.title)
                        put("pageIndex", bm.pageIndex)
                    })
                }
                put("userBookmarks", bmArr)
                put("annotations", SessionJsonCodec.serializeAnnotations(tab.annotations))
                put("formFields", SessionJsonCodec.serializeFormFields(tab.formFields))
                put("textBlockEdits", SessionJsonCodec.serializeTextEdits(tab.textBlockEdits))
                put("embeddedImages", SessionJsonCodec.serializeEmbeddedImages(tab.embeddedImages))
                put("headerFooter", SessionJsonCodec.serializeHeaderFooter(tab.headerFooter))
                put("watermark", SessionJsonCodec.serializeWatermark(tab.watermark))
                put("background", SessionJsonCodec.serializeBackground(tab.background))
                put("links", SessionJsonCodec.serializeLinks(tab.links))
                put("redactionMarks", SessionJsonCodec.serializeRedactionMarks(tab.redactionMarks))
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun shiftAnnotationsOnInsert(list: List<PdfAnnotation>, afterIdx: Int): List<PdfAnnotation> {
        return list.map { ann ->
            val np = if (ann.pageIndex > afterIdx) ann.pageIndex + 1 else ann.pageIndex
            when (ann) {
                is PdfAnnotation.TextMarkup -> ann.copy(pageIndex = np)
                is PdfAnnotation.Ink -> ann.copy(pageIndex = np)
                is PdfAnnotation.Shape -> ann.copy(pageIndex = np)
                is PdfAnnotation.TextBox -> ann.copy(pageIndex = np)
                is PdfAnnotation.StickyNote -> ann.copy(pageIndex = np)
                is PdfAnnotation.Stamp -> ann.copy(pageIndex = np)
                is PdfAnnotation.ImageItem -> ann.copy(pageIndex = np)
            }
        }
    }

    private fun shiftAnnotationsOnDelete(list: List<PdfAnnotation>, deletedIdx: Int): List<PdfAnnotation> {
        return list.filterNot { it.pageIndex == deletedIdx }.map { ann ->
            val np = if (ann.pageIndex > deletedIdx) ann.pageIndex - 1 else ann.pageIndex
            when (ann) {
                is PdfAnnotation.TextMarkup -> ann.copy(pageIndex = np)
                is PdfAnnotation.Ink -> ann.copy(pageIndex = np)
                is PdfAnnotation.Shape -> ann.copy(pageIndex = np)
                is PdfAnnotation.TextBox -> ann.copy(pageIndex = np)
                is PdfAnnotation.StickyNote -> ann.copy(pageIndex = np)
                is PdfAnnotation.Stamp -> ann.copy(pageIndex = np)
                is PdfAnnotation.ImageItem -> ann.copy(pageIndex = np)
            }
        }
    }

    private fun shiftFormsOnInsert(list: List<PdfFormFieldItem>, afterIdx: Int): List<PdfFormFieldItem> =
        list.map { if (it.pageIndex > afterIdx) it.copy(pageIndex = it.pageIndex + 1) else it }

    private fun shiftFormsOnDelete(list: List<PdfFormFieldItem>, deletedIdx: Int): List<PdfFormFieldItem> =
        list.filterNot { it.pageIndex == deletedIdx }
            .map { if (it.pageIndex > deletedIdx) it.copy(pageIndex = it.pageIndex - 1) else it }

    private fun shiftTextEditsOnInsert(list: List<PdfTextBlockEdit>, afterIdx: Int): List<PdfTextBlockEdit> =
        list.map { if (it.pageIndex > afterIdx) it.copy(pageIndex = it.pageIndex + 1) else it }

    private fun shiftTextEditsOnDelete(list: List<PdfTextBlockEdit>, deletedIdx: Int): List<PdfTextBlockEdit> =
        list.filterNot { it.pageIndex == deletedIdx }
            .map { if (it.pageIndex > deletedIdx) it.copy(pageIndex = it.pageIndex - 1) else it }

    private fun shiftLinksOnInsert(list: List<PdfLinkItem>, afterIdx: Int): List<PdfLinkItem> =
        list.map { if (it.pageIndex > afterIdx) it.copy(pageIndex = it.pageIndex + 1) else it }

    private fun shiftLinksOnDelete(list: List<PdfLinkItem>, deletedIdx: Int): List<PdfLinkItem> =
        list.filterNot { it.pageIndex == deletedIdx }
            .map { if (it.pageIndex > deletedIdx) it.copy(pageIndex = it.pageIndex - 1) else it }

    private fun mergeCustomLinksAfterInsert(shiftedExisting: List<PdfLinkItem>, parsedLinks: List<PdfLinkItem>): List<PdfLinkItem> {
        val customOnly = shiftedExisting.filter { it.isCustomCreated }
        return parsedLinks + customOnly
    }

    fun resolveUriDisplayName(uri: Uri): String =
        resolveDisplayName(uri) ?: "Document"

    fun createScanTempFile(): File =
        File(scansDir, "scan_${UUID.randomUUID().toString().take(8)}.jpg")

    suspend fun applyPageManagerSnapshot(
        tab: PdfDocumentTab,
        pagePlan: List<PagePlanEntry>
    ): Result<PdfEditAction.ReplaceWorkingFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_snap_${UUID.randomUUID().toString().take(8)}.pdf")
            val effectivePlan = pagePlan.map { entry ->
                val priorExtra = tab.pageRotations[entry.sourcePageIndex] ?: 0
                entry.copy(extraRotationCw = PdfEngine.normalizeRotation(priorExtra + entry.extraRotationCw))
            }
            PdfOrganizeEngine.applyPageManagerPlan(source, nextFile, effectivePlan)
            val parsed = PdfEngine.loadDocumentInfo(nextFile)

            val remappedAnns = remapAnnotationsForPagePlan(tab.annotations, effectivePlan)
            val remappedForms = remapFormsForPagePlan(tab.formFields, effectivePlan)
            val remappedTexts = remapTextEditsForPagePlan(tab.textBlockEdits, effectivePlan)
            val remappedCustomLinks = remapCustomLinksForPagePlan(tab.links, effectivePlan)

            PdfEditAction.ReplaceWorkingFileSnapshot(
                label = "Organize pages",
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
                newFilePath = nextFile.absolutePath,
                newFileSizeBytes = nextFile.length(),
                newPageCount = parsed.pageCount,
                newCurrentPage = tab.currentPage.coerceIn(0, max(0, parsed.pageCount - 1)),
                newPageSizes = parsed.pageSizes,
                newPageRotations = emptyMap(),
                newAnnotations = remappedAnns,
                newFormFields = remappedForms,
                newTextEdits = remappedTexts,
                newEmbeddedImages = parsed.embeddedImages,
                newLinks = parsed.links + remappedCustomLinks
            )
        }
    }

    suspend fun extractPagesAsNewTab(
        tab: PdfDocumentTab,
        zeroBasedIndices: List<Int>
    ): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val cleanIndices = zeroBasedIndices.distinct().sorted()
            if (cleanIndices.isEmpty()) error("Select at least one page to extract.")
            val id = UUID.randomUUID().toString()
            val targetFile = File(workspaceDir, "$id.pdf")
            val plan = cleanIndices.map { idx ->
                PagePlanEntry(
                    sourcePageIndex = idx,
                    extraRotationCw = tab.extraRotationForPage(idx)
                )
            }
            PdfOrganizeEngine.applyPageManagerPlan(File(tab.workingFilePath), targetFile, plan)
            val parsed = PdfEngine.loadDocumentInfo(targetFile)
            val base = tab.displayName.removeSuffix(".pdf").removeSuffix(".PDF")
            val suffix = if (cleanIndices.size == 1) "p${cleanIndices.first() + 1}" else "${cleanIndices.size}pages"
            PdfDocumentTab(
                id = id,
                displayName = "${base}_extracted_$suffix.pdf",
                workingFilePath = targetFile.absolutePath,
                fileSizeBytes = targetFile.length(),
                pageCount = parsed.pageCount,
                outline = parsed.outline,
                formFields = parsed.formFields,
                embeddedImages = parsed.embeddedImages,
                links = parsed.links,
                metadata = parsed.metadata,
                pageSizes = parsed.pageSizes,
                isDirty = true
            )
        }
    }

    suspend fun mergeSourcesToNewTab(
        sources: List<MergeSourceSpec>,
        outputDisplayName: String
    ): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            if (sources.size < 2) error("Select at least 2 PDFs to merge.")
            val tempCopies = mutableListOf<File>()
            val sourceFiles = mutableListOf<File>()
            try {
                for (spec in sources) {
                    when (spec) {
                        is MergeSourceSpec.OpenTab -> {
                            val tab = spec.tab
                            val src = File(tab.workingFilePath)
                            if (tab.isDirty || tab.pageRotations.isNotEmpty() || tab.annotations.isNotEmpty()) {
                                val baked = File(workspaceDir, "tmp_merge_${UUID.randomUUID().toString().take(8)}.pdf")
                                baked.outputStream().use { out ->
                                    PdfEngine.saveEditedPdf(
                                        sourceFile = src,
                                        outputStream = out,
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
                                tempCopies.add(baked)
                                sourceFiles.add(baked)
                            } else {
                                sourceFiles.add(src)
                            }
                        }
                        is MergeSourceSpec.ExternalUri -> {
                            val tmp = File(workspaceDir, "tmp_ext_${UUID.randomUUID().toString().take(8)}.pdf")
                            context.contentResolver.openInputStream(spec.uri)?.use { input ->
                                FileOutputStream(tmp).use { output -> input.copyTo(output, 32 * 1024) }
                            } ?: error("Could not read ${spec.displayName}.")
                            if (tmp.length() == 0L) {
                                tmp.delete()
                                error("File '${spec.displayName}' is empty.")
                            }
                            tempCopies.add(tmp)
                            sourceFiles.add(tmp)
                        }
                    }
                }
                val id = UUID.randomUUID().toString()
                val targetFile = File(workspaceDir, "$id.pdf")
                PdfOrganizeEngine.mergePdfs(sourceFiles, targetFile)
                val parsed = PdfEngine.loadDocumentInfo(targetFile)
                val finalName = outputDisplayName.trim().ifEmpty { "Merged_Document.pdf" }
                    .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
                PdfDocumentTab(
                    id = id,
                    displayName = finalName,
                    workingFilePath = targetFile.absolutePath,
                    fileSizeBytes = targetFile.length(),
                    pageCount = parsed.pageCount,
                    outline = parsed.outline,
                    formFields = parsed.formFields,
                    embeddedImages = parsed.embeddedImages,
                    links = parsed.links,
                    metadata = parsed.metadata,
                    pageSizes = parsed.pageSizes,
                    isDirty = true
                )
            } finally {
                tempCopies.forEach { runCatching { it.delete() } }
            }
        }
    }

    suspend fun splitTabToTempPdfs(
        tab: PdfDocumentTab,
        mode: SplitMode,
        rangeSpec: String,
        everyN: Int,
        maxSizeKb: Int
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val batchDir = File(splitsDir, "split_${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }
            val source = File(tab.workingFilePath)
            val baseName = tab.displayName.removeSuffix(".pdf").removeSuffix(".PDF")
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "split" }
            when (mode) {
                SplitMode.RANGES -> {
                    val ranges = PdfOrganizeEngine.parsePageRanges(rangeSpec, tab.pageCount)
                    PdfOrganizeEngine.splitByRanges(source, ranges, batchDir, baseName)
                }
                SplitMode.EVERY_N_PAGES -> {
                    PdfOrganizeEngine.splitByFixedPageCount(source, everyN.coerceAtLeast(1), batchDir, baseName)
                }
                SplitMode.MAX_SIZE -> {
                    PdfOrganizeEngine.splitByMaxSizeBytes(source, maxSizeKb.coerceAtLeast(16) * 1024L, batchDir, baseName)
                }
                SplitMode.BOOKMARKS -> {
                    PdfOrganizeEngine.splitByBookmarks(source, batchDir, baseName)
                }
            }
        }
    }

    suspend fun packageFilesAsZip(files: List<File>, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    PdfConvertEngine.zipFiles(files, out)
                } ?: error("Could not open ZIP destination.")
            }
        }

    suspend fun openFilesAsTabs(files: List<File>): Result<List<PdfDocumentTab>> =
        withContext(Dispatchers.IO) {
            runCatching {
                PdfEngine.ensureInitialized(context)
                files.filter { it.exists() && it.length() > 0L }.map { srcFile ->
                    val id = UUID.randomUUID().toString()
                    val destFile = File(workspaceDir, "$id.pdf")
                    srcFile.copyTo(destFile, overwrite = true)
                    val parsed = PdfEngine.loadDocumentInfo(destFile)
                    PdfDocumentTab(
                        id = id,
                        displayName = srcFile.name,
                        workingFilePath = destFile.absolutePath,
                        fileSizeBytes = destFile.length(),
                        pageCount = parsed.pageCount,
                        outline = parsed.outline,
                        formFields = parsed.formFields,
                        embeddedImages = parsed.embeddedImages,
                        links = parsed.links,
                        metadata = parsed.metadata,
                        pageSizes = parsed.pageSizes,
                        isDirty = true
                    )
                }
            }
        }

    suspend fun compressTabSnapshot(
        tab: PdfDocumentTab,
        preset: CompressionPreset
    ): Result<Pair<PdfEditAction.ReplaceWorkingFileSnapshot, CompressionResult>> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            val nextFile = File(workspaceDir, "${tab.id}_cmp_${UUID.randomUUID().toString().take(8)}.pdf")
            val result = PdfOrganizeEngine.compressPdf(
                sourceFile = source,
                targetFile = nextFile,
                preset = preset,
                imageRecompressor = PdfAndroidCompressHelper::downsampleImageXObject
            )
            val parsed = PdfEngine.loadDocumentInfo(nextFile)
            val snapshot = PdfEditAction.ReplaceWorkingFileSnapshot(
                label = "Compress (${preset.label})",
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
                newFilePath = nextFile.absolutePath,
                newFileSizeBytes = nextFile.length(),
                newPageCount = parsed.pageCount,
                newCurrentPage = tab.currentPage.coerceIn(0, max(0, parsed.pageCount - 1)),
                newPageSizes = parsed.pageSizes,
                newPageRotations = tab.pageRotations,
                newAnnotations = tab.annotations,
                newFormFields = tab.formFields,
                newTextEdits = tab.textBlockEdits,
                newEmbeddedImages = parsed.embeddedImages,
                newLinks = tab.links
            )
            snapshot to result
        }
    }

    suspend fun exportPdfToImagesZip(
        tab: PdfDocumentTab,
        format: ExportImageFormat,
        renderWidthPx: Int,
        destinationUri: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                PdfAndroidCompressHelper.exportPdfToImagesZip(
                    sourcePdf = File(tab.workingFilePath),
                    format = format,
                    renderWidthPx = renderWidthPx,
                    outputStream = out
                )
            } ?: error("Could not open ZIP export destination.")
        }
    }

    suspend fun importMultipleImagesToNewTab(
        uris: List<Uri>,
        filterMode: ScanFilterMode = ScanFilterMode.ORIGINAL,
        customTitle: String = "Images_Bundle.pdf"
    ): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val tempImages = mutableListOf<File>()
            try {
                uris.forEachIndexed { idx, uri ->
                    val tmp = File(scansDir, "img_${idx}_${UUID.randomUUID().toString().take(6)}.tmp")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmp).use { output -> input.copyTo(output, 16 * 1024) }
                    }
                    if (tmp.exists() && tmp.length() > 0L) tempImages.add(tmp) else tmp.delete()
                }
                if (tempImages.isEmpty()) error("Could not read selected images.")
                val id = UUID.randomUUID().toString()
                val targetPdf = File(workspaceDir, "$id.pdf")
                PdfAndroidCompressHelper.imagesToPdf(tempImages, targetPdf, filterMode)
                val parsed = PdfEngine.loadDocumentInfo(targetPdf)
                PdfDocumentTab(
                    id = id,
                    displayName = customTitle,
                    workingFilePath = targetPdf.absolutePath,
                    fileSizeBytes = targetPdf.length(),
                    pageCount = parsed.pageCount,
                    outline = parsed.outline,
                    formFields = parsed.formFields,
                    embeddedImages = parsed.embeddedImages,
                    links = parsed.links,
                    metadata = parsed.metadata,
                    pageSizes = parsed.pageSizes,
                    isDirty = true
                )
            } finally {
                tempImages.forEach { runCatching { it.delete() } }
            }
        }
    }

    suspend fun importScanFilesToNewTab(
        scanFiles: List<File>,
        filterMode: ScanFilterMode,
        customTitle: String = "Scanned_Document.pdf"
    ): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val valid = scanFiles.filter { it.exists() && it.length() > 0L }
            if (valid.isEmpty()) error("Capture at least one page before creating PDF.")
            val id = UUID.randomUUID().toString()
            val targetPdf = File(workspaceDir, "$id.pdf")
            PdfAndroidCompressHelper.imagesToPdf(valid, targetPdf, filterMode)
            val parsed = PdfEngine.loadDocumentInfo(targetPdf)
            valid.forEach { runCatching { it.delete() } }
            PdfDocumentTab(
                id = id,
                displayName = customTitle,
                workingFilePath = targetPdf.absolutePath,
                fileSizeBytes = targetPdf.length(),
                pageCount = parsed.pageCount,
                outline = parsed.outline,
                formFields = parsed.formFields,
                embeddedImages = parsed.embeddedImages,
                links = parsed.links,
                metadata = parsed.metadata,
                pageSizes = parsed.pageSizes,
                isDirty = true
            )
        }
    }

    suspend fun convertUriDocumentToNewTab(uri: Uri): Result<PdfDocumentTab> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val displayName = resolveDisplayName(uri) ?: "Converted_Document.txt"
            val ext = displayName.substringAfterLast('.', "txt").lowercase()
            val tempInput = File(workspaceDir, "tmp_conv_${UUID.randomUUID().toString().take(8)}.$ext")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempInput).use { output -> input.copyTo(output, 16 * 1024) }
                } ?: error("Could not read '$displayName'.")
                if (tempInput.length() == 0L) error("Selected file is empty.")

                val id = UUID.randomUUID().toString()
                val targetPdf = File(workspaceDir, "$id.pdf")
                PdfConvertEngine.convertDocumentFileToPdf(tempInput, displayName, targetPdf)
                val parsed = PdfEngine.loadDocumentInfo(targetPdf)
                val outTitle = "${displayName.substringBeforeLast('.', displayName)}.pdf"
                PdfDocumentTab(
                    id = id,
                    displayName = outTitle,
                    workingFilePath = targetPdf.absolutePath,
                    fileSizeBytes = targetPdf.length(),
                    pageCount = parsed.pageCount,
                    outline = parsed.outline,
                    formFields = parsed.formFields,
                    embeddedImages = parsed.embeddedImages,
                    links = parsed.links,
                    metadata = parsed.metadata,
                    pageSizes = parsed.pageSizes,
                    isDirty = true
                )
            } finally {
                tempInput.delete()
            }
        }
    }

    suspend fun extractTextForTab(tab: PdfDocumentTab): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            PdfConvertEngine.exportPdfToText(File(tab.workingFilePath))
        }
    }

    suspend fun saveTextToUri(text: String, destinationUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("Could not write text file.")
        }
    }

    suspend fun exportOfficeFormat(
        tab: PdfDocumentTab,
        format: OfficeExportFormat,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            PdfEngine.ensureInitialized(context)
            val source = File(tab.workingFilePath)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                when (format) {
                    OfficeExportFormat.WORD -> PdfConvertEngine.exportPdfToDocx(source, out)
                    OfficeExportFormat.EXCEL -> PdfConvertEngine.exportPdfToXlsx(source, out)
                    OfficeExportFormat.POWERPOINT -> PdfConvertEngine.exportPdfToPptx(source, out)
                }
            } ?: error("Could not open ${format.label} export destination.")
        }
    }

    private fun remapAnnotationsForPagePlan(
        list: List<PdfAnnotation>,
        plan: List<PagePlanEntry>
    ): List<PdfAnnotation> {
        val out = mutableListOf<PdfAnnotation>()
        val seenIds = mutableSetOf<String>()
        plan.forEachIndexed { newIdx, entry ->
            list.filter { it.pageIndex == entry.sourcePageIndex }.forEach { ann ->
                val nextId = if (seenIds.add(ann.id)) ann.id else UUID.randomUUID().toString()
                out.add(
                    when (ann) {
                        is PdfAnnotation.TextMarkup -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.Ink -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.Shape -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.TextBox -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.StickyNote -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.Stamp -> ann.copy(id = nextId, pageIndex = newIdx)
                        is PdfAnnotation.ImageItem -> ann.copy(id = nextId, pageIndex = newIdx)
                    }
                )
            }
        }
        return out
    }

    private fun remapFormsForPagePlan(
        list: List<PdfFormFieldItem>,
        plan: List<PagePlanEntry>
    ): List<PdfFormFieldItem> {
        val out = mutableListOf<PdfFormFieldItem>()
        val seenIds = mutableSetOf<String>()
        plan.forEachIndexed { newIdx, entry ->
            list.filter { it.pageIndex == entry.sourcePageIndex }.forEach { item ->
                val nextId = if (seenIds.add(item.id)) item.id else UUID.randomUUID().toString()
                out.add(item.copy(id = nextId, pageIndex = newIdx))
            }
        }
        return out
    }

    private fun remapTextEditsForPagePlan(
        list: List<PdfTextBlockEdit>,
        plan: List<PagePlanEntry>
    ): List<PdfTextBlockEdit> {
        val out = mutableListOf<PdfTextBlockEdit>()
        val seenIds = mutableSetOf<String>()
        plan.forEachIndexed { newIdx, entry ->
            list.filter { it.pageIndex == entry.sourcePageIndex }.forEach { item ->
                val nextId = if (seenIds.add(item.id)) item.id else UUID.randomUUID().toString()
                out.add(item.copy(id = nextId, pageIndex = newIdx))
            }
        }
        return out
    }

    private fun remapCustomLinksForPagePlan(
        list: List<PdfLinkItem>,
        plan: List<PagePlanEntry>
    ): List<PdfLinkItem> {
        val out = mutableListOf<PdfLinkItem>()
        val seenIds = mutableSetOf<String>()
        plan.forEachIndexed { newIdx, entry ->
            list.filter { it.isCustomCreated && !it.deleted && it.pageIndex == entry.sourcePageIndex }.forEach { item ->
                val nextId = if (seenIds.add(item.id)) item.id else UUID.randomUUID().toString()
                out.add(item.copy(id = nextId, pageIndex = newIdx))
            }
        }
        return out
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }
}
