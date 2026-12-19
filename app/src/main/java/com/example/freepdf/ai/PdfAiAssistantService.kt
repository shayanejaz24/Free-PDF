package com.example.freepdf.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.File

private const val TAG = "PdfAiAssistantService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Optional Gemini AI Assistant powered by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Strictly opt-in: document text leaves the device ONLY when the user explicitly requests
 * a summary or sends a question inside the optional AI Sidebar.
 */
class PdfAiAssistantService {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a concise, accurate PDF document analyst inside FreePDF. " +
                        "Answer strictly based on the provided PDF page excerpts. " +
                        "Cite page numbers like [Page 3] when referencing facts. " +
                        "If information is not present in the provided text, say so clearly."
                )
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamAnswer(
        documentTitle: String,
        extractedDocumentText: String,
        currentPageNumber: Int,
        question: String,
        onPartialText: (String) -> Unit
    ): String {
        val prompt = buildString {
            appendLine("Document Title: $documentTitle")
            appendLine("User is currently viewing Page $currentPageNumber.")
            appendLine()
            appendLine("--- PDF TEXT EXCERPTS ---")
            appendLine(extractedDocumentText.ifBlank { "(No extractable text layer found in this PDF. Run OCR first on scanned PDFs.)" })
            appendLine("--- END EXCERPTS ---")
            appendLine()
            appendLine("User Request: $question")
        }

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString().ifBlank {
                "No text response was generated for this request."
            }
        }
    }

    companion object {
        fun extractDocumentContext(
            file: File,
            currentPageIndex: Int,
            maxChars: Int = 42_000
        ): String {
            return PDDocument.load(file).use { doc ->
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                val total = doc.numberOfPages
                val sb = StringBuilder()

                // Prioritize current page first if beyond page 1, then iterate from page 0..N-1
                val orderedPages = LinkedHashSet<Int>()
                if (currentPageIndex in 0 until total) orderedPages.add(currentPageIndex)
                for (i in 0 until total) orderedPages.add(i)

                for (p in orderedPages) {
                    if (sb.length >= maxChars) break
                    stripper.startPage = p + 1
                    stripper.endPage = p + 1
                    val pageText = stripper.getText(doc).orEmpty().trim()
                    if (pageText.isNotEmpty()) {
                        val header = "[Page ${p + 1} of $total]\n"
                        val remaining = maxChars - sb.length - header.length - 4
                        if (remaining <= 0) break
                        sb.append(header)
                        sb.append(pageText.take(remaining))
                        sb.append("\n\n")
                    }
                }
                sb.toString().trim()
            }
        }
    }
}
