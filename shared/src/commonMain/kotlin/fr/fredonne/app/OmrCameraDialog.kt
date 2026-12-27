package fr.fredonne.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Poignée de déclenchement : l'implémentation plateforme y branche sa prise de vue. */
class OmrCameraHandle {
    internal var trigger: (() -> Unit)? = null

    fun capture() {
        trigger?.invoke()
    }
}

/**
 * Aperçu caméra plein cadre. [handle] déclenche une prise de vue page entière ;
 * la page est ensuite lue par [runFullPageOmrPipeline] (hors ligne, modèles ONNX embarqués).
 */
@Composable
expect fun OmrCameraPreview(
    modifier: Modifier,
    handle: OmrCameraHandle,
    onBusyChange: (Boolean) -> Unit,
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
)

@Composable
fun OmrCameraDialog(
    onRecognized: (OmrRecognitionResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val handle = remember { OmrCameraHandle() }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf(
            tr(
                "Cadrez la page entière, bien à plat et bien éclairée, puis photographiez.",
                "Frame the whole page, flat and well lit, then take the photo.",
            ),
        )
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(tr("Photographier une partition", "Photograph a score")) },
        text = {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val previewMaxHeight = (maxHeight * 0.55f).coerceIn(140.dp, 300.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = previewMaxHeight)
                            .clip(RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        OmrCameraPreview(
                            modifier = Modifier.fillMaxSize(),
                            handle = handle,
                            onBusyChange = { isBusy ->
                                busy = isBusy
                                if (isBusy) {
                                    statusText = tr("Lecture de la partition en cours…", "Reading the score…")
                                }
                            },
                            onRecognized = onRecognized,
                            onError = { message ->
                                busy = false
                                statusText = message
                            },
                        )
                    }
                    if (busy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = statusText,
                        fontSize = 12.sp,
                        color = LocalFredonnePalette.current.muted,
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { handle.capture() },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(tr("Photographier", "Take photo"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(tr("Fermer", "Close"))
            }
        },
    )
}
