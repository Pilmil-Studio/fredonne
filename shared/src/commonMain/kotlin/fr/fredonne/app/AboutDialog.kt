package fr.fredonne.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.BRAVURA_LICENSE

@Composable
internal fun AboutDialog(onDismiss: () -> Unit) {
    val palette = LocalFredonnePalette.current
    var showLicense by remember { mutableStateOf(false) }
    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Bravura · SIL Open Font License") },
            text = { Text(BRAVURA_LICENSE, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = { showLicense = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Retour", "Back"))
                }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PilmilLegalSection(
                    appName = "Fredonne",
                    appSummary = tr(
                        "Carnet mélodique 1 ou 2 voix, dictée locale, mode pupitre et partage d’ensemble, 100 % hors ligne.",
                        "1- or 2-voice melody notepad, local dictation, music stand mode and ensemble sharing, 100% offline.",
                    ),
                )
                HorizontalDivider(color = palette.divider)
                Text(
                    text = tr("Sources et licences embarquées", "Bundled sources and licenses"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                )
                Text(
                    text = tr(
                        "Notation : glyphes vectoriels Bravura (Steinberg, SIL Open Font License 1.1).\nÉchantillons acoustiques : VSCO 2 Community Edition (CC0 1.0 Domaine public, 7 échantillons μ-law 16 kHz embarqués hors ligne).",
                        "Notation: Bravura vector glyphs (Steinberg, SIL Open Font License 1.1).\nAcoustic samples: VSCO 2 Community Edition (CC0 1.0 Public Domain, 7 embedded 16 kHz μ-law samples offline).",
                    ),
                    fontSize = 12.sp,
                    color = palette.muted,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { showLicense = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Licence Bravura", "Bravura license"))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Fermer", "Close"))
            }
        },
    )
}
