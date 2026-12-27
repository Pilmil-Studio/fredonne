package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Articulation
import fr.fredonne.core.music.DynamicMark
import fr.fredonne.core.music.Interval
import fr.fredonne.core.music.Note

/**
 * Feuille d'actions contextuelles sur la note/mesure sélectionnée :
 * équivalents tactiles en un appui au glisser vertical, enharmonie, altérations,
 * liaisons, articulations, nuances, chiffrage d'accord, reprises, sélection multi-mesures.
 */
@Composable
internal fun NoteActionsDialog(
    state: EditorState,
    onUpdateState: (EditorState) -> Unit,
    onPreviewNote: (Note) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val mIdx = state.cursorMeasure.coerceIn(0, (state.melody.measures.size - 1).coerceAtLeast(0))
    val measure = state.melody.measures.getOrNull(mIdx)
    val note = state.noteBeforeCursor
    var chordText by remember(note) { mutableStateOf(note?.chordSymbol.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val label = note?.let { pitchDisplayName(it.pitch) } ?: trf("Mesure {0}", "Measure {0}", mIdx + 1)
            Text(trf("Options · {0}", "Options · {0}", label))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (note != null) {
                    Text(tr("Hauteur et altération", "Pitch & accidental"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = state.shiftPitchBySemitones(-1)
                                onUpdateState(next)
                                next.noteBeforeCursor?.let(onPreviewNote)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.borderStrong),
                        ) { Text("↓ ½") }
                        OutlinedButton(
                            onClick = {
                                val next = state.shiftPitchBySemitones(1)
                                onUpdateState(next)
                                next.noteBeforeCursor?.let(onPreviewNote)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.borderStrong),
                        ) { Text("↑ ½") }
                        OutlinedButton(
                            onClick = { onUpdateState(state.swapEnharmonicAtCursor()) },
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.borderStrong),
                        ) { Text("♯ ↔ ♭") }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(-1 to "♭", 0 to "♮", 1 to "♯").forEach { (alt, sym) ->
                            FilterChip(
                                selected = note.pitch.alter == alt,
                                onClick = {
                                    val next = state.setNoteAccidentalAtCursor(alt)
                                    onUpdateState(next)
                                    next.noteBeforeCursor?.let(onPreviewNote)
                                },
                                label = { Text(sym, fontSize = 16.sp) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                        FilterChip(
                            selected = note.keepAccidental,
                            onClick = { onUpdateState(state.ignoreOutOfScaleAtCursor()) },
                            label = { Text(tr("Garder", "Keep")) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }

                    HorizontalDivider(color = palette.divider)
                    Text(tr("Expression et gravure", "Expression & engraving"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.ink)
                    val exprScroll = rememberScrollState()
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(exprScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = note.tieStart,
                            onClick = { onUpdateState(state.toggleTieAtCursor()) },
                            label = { Text(tr("Liaison prol.", "Tie")) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = note.slurStart || note.slurEnd,
                            onClick = { onUpdateState(state.toggleSlurAtCursor()) },
                            label = {
                                Text(
                                    when {
                                        note.slurStart -> tr("Début phrasé", "Slur start")
                                        note.slurEnd -> tr("Fin phrasé", "Slur end")
                                        else -> tr("Phrasé", "Slur")
                                    },
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = note.tuplet != null,
                            onClick = { onUpdateState(state.toggleTupletAtCursor()) },
                            label = { Text(tr("Triolet 3:2", "Triplet")) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = note.breathMark,
                            onClick = { onUpdateState(state.toggleBreathMarkBeforeCursor()) },
                            label = { Text(tr("Respiration '", "Breath '")) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = note.articulation != Articulation.NONE,
                            onClick = { onUpdateState(state.cycleArticulationAtCursor()) },
                            label = {
                                val lbl = when (note.articulation) {
                                    Articulation.NONE -> tr("Articulation", "Articulation")
                                    Articulation.STACCATO -> "Staccato (.)"
                                    Articulation.TENUTO -> "Tenuto (—)"
                                    Articulation.ACCENT -> "Accent (>)"
                                }
                                Text(lbl)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }

                    val dynScroll = rememberScrollState()
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(dynScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = note.dynamic == null,
                            onClick = { onUpdateState(state.setDynamicAtCursor(null)) },
                            label = { Text("—") },
                            modifier = Modifier.heightIn(min = 48.dp).semantics {
                                contentDescription = tr("Sans nuance", "No dynamic")
                            },
                        )
                        DynamicMark.entries.forEach { dyn ->
                            FilterChip(
                                selected = note.dynamic == dyn,
                                onClick = { onUpdateState(state.setDynamicAtCursor(dyn)) },
                                label = { Text(dyn.label) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = chordText,
                            onValueChange = { chordText = it },
                            label = { Text(tr("Accord (ex. C, Am7, G7/B)", "Chord (e.g. C, Am7)")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { onUpdateState(state.setChordSymbolAtCursor(chordText)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) { Text(tr("Poser", "Set")) }
                    }
                }

                if (measure != null) {
                    HorizontalDivider(color = palette.divider)
                    Text(trf("Mesure {0} (reprises & édition)", "Measure {0} (repeats & edit)", mIdx + 1), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.ink)
                    val repScroll = rememberScrollState()
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(repScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = measure.repeatStart,
                            onClick = { onUpdateState(state.toggleRepeatStart(mIdx)) },
                            label = { Text("|:") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = measure.repeatEnd,
                            onClick = { onUpdateState(state.toggleRepeatEnd(mIdx)) },
                            label = { Text(":|") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = measure.voltaEnding != null,
                            onClick = { onUpdateState(state.cycleVoltaEnding(mIdx)) },
                            label = { Text(measure.voltaEnding?.let { trf("Boîte {0}.", "Volta {0}.", it) } ?: tr("Boîte 1./2.", "Volta 1./2.")) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }

                    val rangeSelected = state.selectedMeasureRange
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val nextRange = if (rangeSelected == null) mIdx..mIdx
                                else minOf(rangeSelected.first, mIdx)..maxOf(rangeSelected.last, mIdx)
                                onUpdateState(state.selectMeasureRange(nextRange))
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(if (rangeSelected == null) tr("Sélectionner", "Select") else tr("Étendre", "Extend"), fontSize = 12.sp) }
                        if (rangeSelected != null) {
                            OutlinedButton(
                                onClick = { onUpdateState(state.copySelectedMeasures()) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text(tr("Copier", "Copy"), fontSize = 12.sp) }
                        }
                        if (state.clipboardMeasures.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onUpdateState(state.pasteMeasuresAtCursor()) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text(tr("Coller", "Paste"), fontSize = 12.sp) }
                        }
                    }
                    if (rangeSelected != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onUpdateState(state.transposeSelectedMeasures(Interval(-1, -2))) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text("−1 ton", fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = { onUpdateState(state.transposeSelectedMeasures(Interval(1, 2))) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text("+1 ton", fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = { onUpdateState(state.deleteSelectedMeasures()) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text(tr("Suppr.", "Delete"), color = palette.warnRed, fontSize = 12.sp) }
                        }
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
