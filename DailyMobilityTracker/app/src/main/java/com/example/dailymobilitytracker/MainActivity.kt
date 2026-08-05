package com.example.dailymobilitytracker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.core.content.FileProvider
import com.example.dailymobilitytracker.core.AppContainer
import com.example.dailymobilitytracker.ui.navigation.AppNavHost
import com.example.dailymobilitytracker.ui.theme.DailyMobilityTrackerTheme
import java.io.File

class MainActivity : ComponentActivity() {
    private val container: AppContainer by lazy {
        (application as DailyMobilityApplication).container
    }

    private var exportPending: ExportPending? = null
    private var importCallback: ((String) -> Unit)? = null

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val pending = exportPending
        exportPending = null
        if (uri == null || pending == null) {
            return@registerForActivityResult
        }
        try {
            writeBytesToUri(uri, pending.bytes)
            if (pending.share) {
                shareFile(pending.filename, pending.mimeType, pending.bytes)
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to save export", exception)
        }
    }

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val callback = importCallback
        importCallback = null
        if (uri == null || callback == null) {
            return@registerForActivityResult
        }
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes()
            } ?: error("Unable to read selected file.")
            if (bytes.size > 1 * 1024 * 1024) {
                Log.e(TAG, "Import file too large: ${bytes.size}")
                return@registerForActivityResult
            }
            callback(bytes.toString(Charsets.UTF_8))
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to read import", exception)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val snackbarHostState = remember { SnackbarHostState() }
            DailyMobilityTrackerTheme {
                AppNavHost(
                    container = container,
                    onExportRequested = { filename, bytes, mimeType, share ->
                        if (share) {
                            try {
                                shareFile(filename, mimeType, bytes)
                            } catch (exception: Exception) {
                                Log.e(TAG, "Share failed", exception)
                            }
                        } else {
                            exportPending = ExportPending(filename, bytes, mimeType, share)
                            createDocumentLauncher.launch(filename)
                        }
                    },
                    onImportJsonRequested = { onText ->
                        importCallback = onText
                        openDocumentLauncher.launch(
                            arrayOf("application/json", "text/json", "text/plain", "*/*")
                        )
                    },
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }

    private fun writeBytesToUri(uri: Uri, bytes: ByteArray) {
        contentResolver.openOutputStream(uri)?.use { output ->
            output.write(bytes)
        } ?: error("Unable to open output stream.")
    }

    private fun shareFile(filename: String, mimeType: String, bytes: ByteArray) {
        val cacheFile = File(cacheDir, filename)
        cacheFile.writeBytes(bytes)
        val shareUri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            cacheFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share export"))
    }

    private data class ExportPending(
        val filename: String,
        val bytes: ByteArray,
        val mimeType: String,
        val share: Boolean
    )

    companion object {
        private const val TAG = "MainActivity"
    }
}
