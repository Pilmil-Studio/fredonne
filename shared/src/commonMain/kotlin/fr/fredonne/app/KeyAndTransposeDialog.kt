package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Direction
import fr.fredonne.core.music.Instrument
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.Step

internal class TranspositionTrial(
    val original: EditorState,
    val preview: EditorState = original,
) {
    fun update(change: EditorState.() -> EditorState): TranspositionTrial {
        val next = preview.change()
        if (next.melody == original.melody && next.lowerVoice == original.lowerVoice) {
            return TranspositionTrial(original)
        }
        return TranspositionTrial(original, if (preview === original) next else next.copy(undoStack = preview.undoStack))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyAndTransposeDialog(
    original: EditorState,
    onDismiss: () -> Unit,
    onApply: (EditorState) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var trial by remember(original) { mutableStateOf(TranspositionTrial(original)) }
    val state = trial.preview
    fun edit(change: EditorState.() -> EditorState) { trial = trial.update(change) }
    val changed = state !== trial.original
    var selectedDirection by remember { mutableStateOf(Direction.NEAREST) }
    val keys = listOf(
        Triple(Step.C, 0, tr("Do majeur", "C major")),
        Triple(Step.G, 0, tr("Sol majeur (1♯)", "G major (1♯)")),
        Triple(Step.D, 0, tr("Ré majeur (2♯)", "D major (2♯)")),
        Triple(Step.A, 0, tr("La majeur (3♯)", "A major (3♯)")),
        Triple(Step.F, 0, tr("Fa majeur (1♭)", "F major (1♭)")),
        Triple(Step.B, -1, tr("Si♭ majeur (2♭)", "B♭ major (2♭)")),
        Triple(Step.E, -1, tr("Mi♭ majeur (3♭)", "E♭ major (3♭)")),
    )
    val signatures = listOf(4 to 4, 3 to 4, 2 to 4, 6 to 8, 5 to 4, 7 to 8, 12 to 8)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (changed) trf("Essai · {0}", "Preview · {0}", formatKeyDisplay(state.soundingKey))
                else tr("Tonalité et mesure", "Key and meter"),
                fontSize = 20.sp,
                color = palette.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                fun summary(editor: EditorState): String {
                    val first = editor.melody.measures.asSequence().flatMap { it.events.asSequence() }
                        .filterIsInstance<Note>().firstOrNull()
                    val time = editor.melody.time
                    return formatKeyDisplay(editor.soundingKey) + " · ${time.beats}/${time.unit}" +
                        (first?.let { " · ${pitchDisplayName(it.pitch)}" } ?: "")
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.paperTint, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(tr("Sons réels · tonalité, mesure, première note", "Concert pitch · key, meter, first note"), color = palette.muted, fontSize = 13.sp)
                    if (changed) Text(trf("Avant · {0}", "Before · {0}", summary(original)), color = palette.muted)
                    Text(summary(state), color = palette.ink, fontWeight = FontWeight.SemiBold)
                    if (state.isTransposingInstrument) {
                        Text(trf("Écrit · {0}", "Written · {0}", formatKeyDisplay(state.writtenKey)), color = palette.sage)
                    }
                }
                Text(
                    tr("Seul le bouton « Appliquer » modifie la partition.", "Only Apply changes the score."),
                    color = palette.ink,
                    fontSize = 13.sp,
                )
                Text(
                    tr("Ajuster la hauteur à l'oreille :", "Adjust pitch by ear:"),
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-2 to "−1 ton", -1 to "−½", 1 to "+½", 2 to "+1 ton").forEach { (semi, label) ->
                        OutlinedButton(
                            onClick = { edit { transposeSemitones(semi) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, palette.borderStrong),
                        ) { Text(label, fontSize = 12.sp) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { edit { transposeOctave(up = false) } },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.borderStrong),
                    ) { Text("−1 octave") }
                    OutlinedButton(
                        onClick = { edit { transposeOctave(up = true) } },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.borderStrong),
                    ) { Text("+1 octave") }
                }
                HorizontalDivider(color = palette.divider)
                Text(tr("Transposer la mélodie vers une tonalité :", "Transpose melody to a key:"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Direction.NEAREST to tr("Plus proche", "Nearest"),
                        Direction.UP to tr("Monter ↑", "Up ↑"),
                        Direction.DOWN to tr("Descendre ↓", "Down ↓"),
                    ).forEach { (dir, label) ->
                        FilterChip(
                            selected = selectedDirection == dir,
                            onClick = { selectedDirection = dir },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                keys.forEach { (step, alter, label) ->
                    val isCurrent = state.melody.key.tonicStep == step && state.melody.key.tonicAlter == alter
                    OutlinedButton(
                        onClick = { edit { transposeToKey(step, alter, selectedDirection) } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { selected = isCurrent },
                        border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) palette.sage else palette.borderStrong),
                    ) {
                        Text(
                            if (state.melody.key.mode == Mode.MINOR) formatKeyDisplay(Key(step, alter, Mode.MINOR)) else label,
                            color = if (isCurrent) palette.sage else palette.ink,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { edit { applyDetectedKey() } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, palette.sage),
                ) {
                    Text(
                        trf("Tonalité estimée : {0}", "Estimated key: {0}", formatKeyDisplay(state.detectedKey)),
                        color = palette.sage,
                        fontSize = 12.sp,
                    )
                }
                HorizontalDivider(color = palette.divider)
                Text(tr("Chiffrage de mesure :", "Time signature:"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    signatures.forEach { (b, u) ->
                        FilterChip(
                            selected = state.melody.time.beats == b && state.melody.time.unit == u,
                            onClick = { edit { setTimeSignature(b, u) } },
                            label = { Text("$b/$u") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                if (state.instrument?.id == "guitar" || state.capoFret > 0) {
                    HorizontalDivider(color = palette.divider)
                    Text(trf("Capodastre (indicatif) : case {0}", "Capo (reference): fret {0}", state.capoFret), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = state.capoFret > 0,
                            onClick = { edit { copy(capoFret = (capoFret - 1).coerceAtLeast(0)) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("−1") }
                        OutlinedButton(
                            enabled = state.capoFret < 12,
                            onClick = { edit { copy(capoFret = (capoFret + 1).coerceAtMost(12)) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("+1") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = changed,
                onClick = { onApply(state) },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            ) { Text(tr("Appliquer", "Apply")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (changed) tr("Annuler", "Cancel") else tr("Fermer", "Close"))
            }
        },
    )
}

@Composable
internal fun InstrumentDialog(
    current: Instrument?,
    onSelect: (Instrument?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val options: List<Instrument?> = listOf(null) + Instruments.ALL
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Instrument & transposition écrite", "Instrument & written transposition")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { inst ->
                    val isSelected = current?.id == inst?.id
                    OutlinedButton(
                        onClick = { onSelect(inst) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { selected = isSelected },
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) palette.sage else palette.borderStrong),
                    ) {
                        Text(
                            text = inst?.let { instrumentDisplayLabel(it) } ?: tr("Concert (Ut, sons réels)", "Concert (C, concert pitch)"),
                            color = if (isSelected) palette.sage else palette.ink,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Fermer", "Close"))
            }
        },
    )
}
