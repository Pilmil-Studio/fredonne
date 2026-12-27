package fr.fredonne.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.QrChunker

@Composable
expect fun QrScannerCameraPreview(
    modifier: Modifier = Modifier,
    onQrDetected: (String) -> Unit,
)

@Composable
fun QrScannerDialog(
    onPayloadAssembled: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val assembler = remember { QrChunker.Assembler() }
    var statusText by remember {
        mutableStateOf(
            tr(
                "Visez le QR code sur une partition PDF ou un autre écran (format ABC ou FR1).",
                "Aim at the QR code on a PDF score or another screen (ABC or FR1 format).",
            ),
        )
    }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastRaw by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Scanner un QR code", "Scan a QR code")) },
        text = {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val previewMaxHeight = (maxHeight * 0.55f).coerceIn(140.dp, 260.dp)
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
                        QrScannerCameraPreview(
                            modifier = Modifier.fillMaxSize(),
                            onQrDetected = { raw ->
                                if (raw == lastRaw) return@QrScannerCameraPreview
                                lastRaw = raw
                                when (val res = assembler.accept(raw)) {
                                    is QrChunker.AssemblyResult.Complete -> {
                                        onPayloadAssembled(res.payload)
                                    }
                                    is QrChunker.AssemblyResult.Partial -> {
                                        progress = res.collected to res.total
                                        statusText = trf(
                                            "Fragment {0}/{1} capturé — passez au QR code suivant.",
                                            "Fragment {0}/{1} captured — move on to the next QR code.",
                                            res.collected,
                                            res.total,
                                        )
                                    }
                                    is QrChunker.AssemblyResult.Invalid -> {
                                        statusText = res.reason
                                    }
                                }
                            },
                        )
                    }

                    progress?.let { (collected, total) ->
                        LinearProgressIndicator(
                            progress = { collected.toFloat() / total.toFloat().coerceAtLeast(1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Text(
                        text = statusText,
                        fontSize = 12.sp,
                        fontWeight = if (progress != null) FontWeight.Medium else FontWeight.Normal,
                        color = palette.muted,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(tr("Fermer", "Close"))
            }
        },
    )
}
