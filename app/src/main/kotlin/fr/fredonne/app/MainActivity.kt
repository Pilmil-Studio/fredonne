package fr.fredonne.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var pendingImport by mutableStateOf<ImportedFile?>(null)
    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            incomingUri = extractUri(intent)
        }
        setContent {
            val uri = incomingUri
            LaunchedEffect(uri) {
                if (uri != null) {
                    val loaded = withContext(Dispatchers.IO) { readIncomingFile(uri) }
                    if (loaded != null) pendingImport = loaded
                    incomingUri = null
                }
            }
            FredonneTheme {
                FredonneApp(
                    initialIncomingImport = pendingImport,
                    onIncomingImportConsumed = { consumed ->
                        if (pendingImport === consumed) pendingImport = null
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incomingUri = extractUri(intent)
    }

    @Suppress("DEPRECATION")
    private fun extractUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        else -> null
    }

    private fun readIncomingFile(uri: Uri): ImportedFile? = runCatching {
        val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "partition.musicxml"
        val stream = contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            val buf = ByteArray(minOf(MAX_IMPORT_FILE_BYTES + 1, 65536))
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_IMPORT_FILE_BYTES) return null
                out.write(buf, 0, read)
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) null else ImportedFile(fileName = name, bytes = bytes)
        }
    }.getOrNull()

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
