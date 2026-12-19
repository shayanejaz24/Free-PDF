package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.freepdf.ai.configureAppCheck
import com.example.freepdf.ui.FreePdfWorkspaceScreen
import com.example.freepdf.ui.PdfWorkspaceViewModel

class MainActivity : ComponentActivity() {

    private val workspaceViewModel: PdfWorkspaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            FreePdfWorkspaceScreen(viewModel = workspaceViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri: Uri? = intent.data
        if (uri != null) {
            workspaceViewModel.openUris(listOf(uri))
        }
    }
}
