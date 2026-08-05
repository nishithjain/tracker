package com.example.dailymobilitytracker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.*
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberSnackbarHostState
import androidx.lifecycle.ViewModelProvider
import com.example.dailymobilitytracker.core.AppContainer
import com.example.dailymobilitytracker.ui.navigation.AppNavHost
import com.example.dailymobilitytracker.ui.theme.DailyMobilityTrackerTheme
import java.io.File
import java.io.FileOutputStream
import androidx.core.content.FileProvider
import androidx.compose.material3.ExperimentalMaterial3Api

class MainActivity : ComponentActivity() {
    private val container: AppContainer by lazy {
        (application as DailyMobilityApplication).container
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val createCsvLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                exportPendingUri?.let { pending ->
                    writeCsvToUri(uri, pending.content)
                    if (pending.share) {
                        shareCsv(uri, pending.filename)
                    }
                }
            }
        }

        var exportPendingUri: ExportPending? = null

        setContent {
            val snackbarHostState = rememberSnackbarHostState()
            DailyMobilityTrackerTheme {
                AppNavHost(
                    container = container,
                    onExportRequested = { filename, content, share ->
                        exportPendingUri = ExportPending(filename, content, share)
                        createCsvLauncher.launch(filename)
                    },
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }

    private fun writeCsvToUri(uri: Uri, content: String) {
        contentResolver.openOutputStream(uri)?.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    private fun shareCsv(uri: Uri, filename: String) {
        val shareUri = FileProvider.getUriForFile(
            this,
            "com.example.dailymobilitytracker.fileprovider",
            File(cacheDir, filename)
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share CSV"))
    }

    private data class ExportPending(val filename: String, val content: String, val share: Boolean)
}
