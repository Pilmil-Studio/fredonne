package fr.fredonne.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun SettingsDialog(
    state: EditorState,
    languagePreference: String?,
    onSelectLanguage: (String?) -> Unit,
    showNoteNamesOnStaff: Boolean,
    onToggleShowNoteNames: () -> Unit,
    playNoteOnTap: Boolean,
    onTogglePlayNoteOnTap: () -> Unit,
    pedalConfig: PedalConfig,
    onUpdatePedalConfig: (PedalConfig) -> Unit,
    lastPedalDiagnostic: PedalDiagnostic?,
    onPreviewPedalKey: (KeyEvent) -> Boolean = { false },
    midiStatus: MidiInputStatus = MidiInputStatus(supported = false),
    lastMidiNoteLabel: String? = null,
    onUpdateState: (EditorState) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val dialogFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        dialogFocusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Réglages", "Settings")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(dialogFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent(onPreviewPedalKey)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("Langue", "Language"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.ink)
                val langScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(langScroll, palette.card)
                        .horizontalScroll(langScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        null to tr("Système", "System"),
                        "fr" to "FR",
                        "en" to "EN",
                        "es" to "ES",
                        "de" to "DE",
                        "it" to "IT",
                        "pt" to "PT",
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = languagePreference == code,
                            onClick = { onSelectLanguage(code) },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                HorizontalDivider(color = palette.divider)

                Text(tr("Notation et lecture", "Notation & playback"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.ink)
                AccessibleSwitchRow(
                    label = tr("Signaler les notes hors gamme (doux)", "Highlight out-of-key notes (soft)"),
                    checked = state.scaleCheckEnabled,
                    onToggle = { onUpdateState(state.copy(scaleCheckEnabled = !state.scaleCheckEnabled)) },
                )
                AccessibleSwitchRow(
                    label = tr("Afficher les noms des notes sous la portée", "Show note names under the staff"),
                    checked = showNoteNamesOnStaff,
                    onToggle = onToggleShowNoteNames,
                )
                AccessibleSwitchRow(
                    label = tr("Écouter une note quand on la sélectionne", "Hear a note when selecting it"),
                    checked = playNoteOnTap,
                    onToggle = onTogglePlayNoteOnTap,
                )
                AccessibleSwitchRow(
                    label = tr("Variation humaine à la lecture", "Humanized playback feel"),
                    checked = state.humanizePlayback,
                    onToggle = { onUpdateState(state.copy(humanizePlayback = !state.humanizePlayback)) },
                )

                Text(
                    trf("Réverbération : {0} %", "Reverb: {0}%", (state.reverbLevel * 100f / 0.35f).roundToInt()),
                    fontSize = 13.sp,
                    color = palette.muted,
                )
                Slider(
                    value = state.reverbLevel,
                    onValueChange = { onUpdateState(state.copy(reverbLevel = it)) },
                    valueRange = 0f..0.35f,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = palette.divider)

                Text(tr("Pédale Bluetooth", "Bluetooth pedal"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.ink)
                val pedalScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(pedalScroll, palette.card)
                        .horizontalScroll(pedalScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        PedalActionMode.PAGE_TURN to tr("Page", "Page"),
                        PedalActionMode.HALF_PAGE_TURN to tr("Demi-page", "Half page"),
                        PedalActionMode.PLAY_PAUSE_AND_NEXT to tr("Lire / Suiv.", "Play / Next"),
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = pedalConfig.mode == mode,
                            onClick = { onUpdatePedalConfig(pedalConfig.copy(mode = mode)) },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                AccessibleSwitchRow(
                    label = tr("Inverser gauche / droite", "Swap left / right"),
                    checked = pedalConfig.swapDirection,
                    onToggle = { onUpdatePedalConfig(pedalConfig.copy(swapDirection = !pedalConfig.swapDirection)) },
                )
                AccessibleSwitchRow(
                    label = tr("Accepter les touches Volume", "Allow Volume keys"),
                    checked = pedalConfig.allowVolumeKeys,
                    onToggle = { onUpdatePedalConfig(pedalConfig.copy(allowVolumeKeys = !pedalConfig.allowVolumeKeys)) },
                )

                // Widget de diagnostic en direct « Tester ma pédale »
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.scaleHintContainer)
                        .border(1.dp, palette.scaleHint.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                        .padding(10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(tr("Tester ma pédale", "Test my pedal"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.scaleHint)
                    val diagText = if (lastPedalDiagnostic == null) {
                        tr("Appuyez sur votre pédale Bluetooth ou une touche PageUp / PageDown.", "Press your Bluetooth pedal or PageUp / PageDown.")
                    } else {
                        val actionName = when (lastPedalDiagnostic.action) {
                            PedalAction.NextPage -> tr("Page suivante", "Next page")
                            PedalAction.PreviousPage -> tr("Page précédente", "Previous page")
                            PedalAction.TogglePlayPause -> tr("Lire / Arrêter", "Play / Stop")
                        }
                        trf("Reçu : {0} → {1}", "Received: {0} → {1}", lastPedalDiagnostic.keyLabel, actionName)
                    }
                    Text(diagText, fontSize = 12.sp, color = palette.ink)
                }

                HorizontalDivider(color = palette.divider)

                Text(
                    tr("ENTRÉE MIDI", "MIDI INPUT"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 0.08.em,
                    color = palette.muted,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.surfaceVariant)
                        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val deviceSummary = when {
                        !midiStatus.supported -> tr("Non disponible sur cet appareil", "Unavailable on this device")
                        midiStatus.connectedDevices.isEmpty() -> tr("Aucun clavier MIDI connecté", "No MIDI keyboard connected")
                        else -> midiStatus.connectedDevices.joinToString(", ")
                    }
                    Text(deviceSummary, fontSize = 12.sp, color = palette.ink)
                    if (lastMidiNoteLabel != null) {
                        Text(
                            trf("Dernière note : {0}", "Last note: {0}", lastMidiNoteLabel),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = palette.sage,
                        )
                    }
                }

                HorizontalDivider(color = palette.divider)

                Text(
                    tr("RACCOURCIS CLAVIER", "KEYBOARD SHORTCUTS"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 0.08.em,
                    color = palette.muted,
                )
                Text(
                    tr(
                        "A-G : note · R/0 : silence · 1-5 : durée · . : point · T : triolet · V : voix · M : mesure · Espace : lecture · Ctrl/Cmd+Z/Y : annuler/rétablir",
                        "A-G: note · R/0: rest · 1-5: duration · .: dot · T: triplet · V: voice · M: bar · Space: play · Ctrl/Cmd+Z/Y: undo/redo",
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = palette.muted,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Fermer", "Close"))
            }
        },
    )
}

/** Interrupteur WCAG / TalkBack complet annonçant son état (activé/désactivé). */
@Composable
internal fun AccessibleSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(4.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = palette.ink,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
