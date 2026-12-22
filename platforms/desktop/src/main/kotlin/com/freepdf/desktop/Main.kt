package com.freepdf.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "FreePDF Desktop",
        state = rememberWindowState(width = 1100.dp, height = 760.dp)
    ) {
        MaterialTheme {
            FreePdfDesktopApp()
        }
    }
}

@Composable
private fun FreePdfDesktopApp() {
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var document by remember { mutableStateOf<PDDocument?>(null) }
    var currentPage by remember { mutableStateOf(0) }
    var pageCount by remember { mutableStateOf(0) }
    var zoom by remember { mutableStateOf(1.5f) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(document) {
        val doc = document
        onDispose {
            doc?.close()
        }
    }

    val renderedBitmap = remember(document, currentPage, zoom) {
        val doc = document ?: return@remember null
        if (currentPage !in 0 until doc.numberOfPages) return@remember null
        runCatching {
            val renderer = PDFRenderer(doc)
            renderer.renderImage(currentPage, zoom).toComposeImageBitmap()
        }.getOrNull()
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF3F4F6))) {
        Surface(tonalElevation = 2.dp, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(onClick = {
                    val chooser = JFileChooser().apply {
                        fileFilter = FileNameExtensionFilter("PDF Documents (*.pdf)", "pdf")
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        val file = chooser.selectedFile
                        runCatching {
                            Loader.loadPDF(file)
                        }.onSuccess { loaded ->
                            document = loaded
                            selectedFile = file
                            currentPage = 0
                            pageCount = loaded.numberOfPages
                            errorMessage = null
                        }.onFailure { err ->
                            errorMessage = "Could not open PDF: ${err.message}"
                        }
                    }
                }) {
                    Text("Open PDF")
                }

                if (pageCount > 0) {
                    OutlinedButton(
                        enabled = currentPage > 0,
                        onClick = { currentPage = (currentPage - 1).coerceAtLeast(0) }
                    ) { Text("Prev") }

                    Text("Page ${currentPage + 1} / $pageCount", style = MaterialTheme.typography.bodyMedium)

                    OutlinedButton(
                        enabled = currentPage < pageCount - 1,
                        onClick = { currentPage = (currentPage + 1).coerceAtMost(pageCount - 1) }
                    ) { Text("Next") }

                    Spacer(Modifier.width(12.dp))

                    OutlinedButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(0.5f) }) { Text("−") }
                    Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(3.5f) }) { Text("+") }
                }

                Spacer(Modifier.weight(1f))
                Text(
                    selectedFile?.name ?: "No file opened",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (errorMessage != null) {
            Text(
                errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        }

        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            if (renderedBitmap != null) {
                Surface(shadowElevation = 6.dp) {
                    Image(
                        bitmap = renderedBitmap,
                        contentDescription = "PDF page ${currentPage + 1}"
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(top = 120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("FreePDF Desktop", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Open a local PDF to view pages on Windows or macOS.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
