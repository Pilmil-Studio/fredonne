package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.DoubleAlterationOnHarp
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.HighRoughnessInterval
import fr.fredonne.core.music.Issue
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.LeverChangeRequired
import fr.fredonne.core.music.MeasureTooLong
import fr.fredonne.core.music.MeasureTooShort
import fr.fredonne.core.music.OutOfRange
import fr.fredonne.core.music.OutOfScaleNote
import fr.fredonne.core.music.ParallelFifths
import fr.fredonne.core.music.ParallelOctaves
import fr.fredonne.core.music.PedalChangeRequired
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.VoiceCrossing
import fr.fredonne.core.music.hasPossiblePickup
import fr.fredonne.core.music.measureCompletion
import fr.fredonne.core.music.suggestRangeAdaptation

/**
 * Barre de vérification navigable :
 * - Signale les mesures incomplètes/trop longues, tessiture, harpe et contrepoint 2 voix.
 * - Signale les notes hors gamme (`OutOfScaleNote`) en bleu doux non culpabilisant avec
 *   les actions « Préécouter », « Corriger », « Ignorer » (cette note) et « Garder tous les [note] ».
 */
@Composable
internal fun VerifierBar(
    issues: List<Issue>,
    state: EditorState,
    onJumpToIssue: (measure: Int, eventIndex: Int?) -> Unit,
    onCompleteMeasure: (MeasureTooShort, Boolean) -> Unit,
    onAdaptRange: (Int) -> Unit,
    onPreviewAdaptation: (Int) -> Unit,
    onPreviewPitch: (Pitch) -> Unit,
    onApplyScaleSuggestion: (measure: Int, eventIndex: Int, pitch: Pitch) -> Unit,
    onIgnoreScaleNote: (measure: Int, eventIndex: Int) -> Unit,
    onIgnoreScalePitchClass: (Int) -> Unit,
    onChangeKey: (Key) -> Unit,
    onResolveVoiceCrossing: (measure: Int) -> Unit = {},
    onStopPreview: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var helpMeasureIssue by remember { mutableStateOf<MeasureTooShort?>(null) }
    var helpRangeOpen by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(0) }

    val safeIndex = if (issues.isEmpty()) 0 else currentIndex.coerceIn(0, issues.lastIndex)
    val first = issues.getOrNull(safeIndex)
    val isSoftScaleOnly = first is OutOfScaleNote

    val bgColor = when {
        first == null -> palette.surfaceVariant
        isSoftScaleOnly -> palette.scaleHintContainer
        first is OutOfRange || first is DoubleAlterationOnHarp -> palette.warnRedContainer
        else -> palette.amberContainer
    }
    val fgColor = when {
        first == null -> palette.sage
        isSoftScaleOnly -> palette.scaleHint
        first is OutOfRange || first is DoubleAlterationOnHarp -> palette.onWarnRedContainer
        else -> palette.onAmberContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(1.dp, if (isSoftScaleOnly) palette.scaleHint.copy(alpha = 0.35f) else palette.border, RoundedCornerShape(4.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = first != null, role = Role.Button) {
                    first?.let { jumpTarget(it, state, onJumpToIssue) }
                }
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when {
                    first == null -> Icons.Default.CheckCircle
                    isSoftScaleOnly -> Icons.Default.Info
                    else -> Icons.Default.Warning
                },
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (first == null) {
                    tr("Mesures, gamme et tessiture conformes", "Measures, scale and range look good")
                } else {
                    describeIssue(first)
                },
                fontSize = 13.sp,
                fontWeight = if (first != null) FontWeight.Medium else FontWeight.Normal,
                color = fgColor,
                modifier = Modifier.weight(1f),
            )

            if (issues.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button) {
                                val next = (safeIndex - 1).mod(issues.size)
                                currentIndex = next
                                issues[next].let { jumpTarget(it, state, onJumpToIssue) }
                            }
                            .semantics { contentDescription = tr("Alerte précédente", "Previous alert") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = fgColor)
                    }
                    Text("${safeIndex + 1}/${issues.size}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fgColor)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button) {
                                val next = (safeIndex + 1) % issues.size
                                currentIndex = next
                                issues[next].let { jumpTarget(it, state, onJumpToIssue) }
                            }
                            .semantics { contentDescription = tr("Alerte suivante", "Next alert") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = fgColor)
                    }
                }
            }

            if (first is MeasureTooShort) {
                TextButton(
                    onClick = { helpMeasureIssue = first },
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(tr("Aide", "Help"), color = fgColor, fontWeight = FontWeight.SemiBold) }
            }
            if (first is OutOfRange && state.instrument != null && state.activeMelody.suggestRangeAdaptation(state.instrument) != null) {
                TextButton(
                    onClick = { helpRangeOpen = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(tr("Octave", "Octave"), color = fgColor, fontWeight = FontWeight.SemiBold) }
            }
            if (first is VoiceCrossing && state.lowerVoice != null) {
                TextButton(
                    onClick = {
                        onResolveVoiceCrossing(first.measure)
                        onShowMessage(tr("Voix 2 baissée d’une octave", "Voice 2 lowered one octave"))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(tr("−1 oct V2", "−1 oct V2"), color = fgColor, fontWeight = FontWeight.SemiBold) }
            }
        }

        // Actions douces façon « Ignorer dans Word » pour une note hors gamme
        if (first is OutOfScaleNote) {
            val actionScroll = rememberScrollState()
            val noteLabel = pitchShortStepLabel(first.pitch)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalFadeEdge(actionScroll, bgColor)
                    .horizontalScroll(actionScroll)
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                first.suggestions.take(2).forEach { sug ->
                    val sugLabel = pitchShortStepLabel(sug)
                    OutlinedButton(
                        onClick = { onPreviewPitch(sug) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.scaleHint),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.scaleHint)
                        Text(sugLabel, color = palette.scaleHint, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            onApplyScaleSuggestion(first.measure, first.eventIndex, sug)
                            onShowMessage(trf("Note ajustée en {0}", "Note adjusted to {0}", sugLabel))
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) { Text(trf("→ {0}", "→ {0}", sugLabel), fontSize = 12.sp) }
                }

                OutlinedButton(
                    onClick = {
                        onIgnoreScaleNote(first.measure, first.eventIndex)
                        onShowMessage(trf("{0} conservé sur cette note", "Kept {0} on this note", noteLabel))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, palette.scaleHint),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) { Text(tr("Ignorer", "Ignore"), color = palette.scaleHint, fontSize = 12.sp) }

                OutlinedButton(
                    onClick = {
                        onIgnoreScalePitchClass(first.pitch.midi.mod(12))
                        onShowMessage(trf("Tous les {0} sont gardés dans ce morceau", "All {0} notes kept in this score", noteLabel))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, palette.scaleHint),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) { Text(trf("Garder les {0}", "Keep all {0}", noteLabel), color = palette.scaleHint, fontSize = 12.sp) }

                first.suggestedKey?.let { altKey ->
                    val keyLabel = formatKeyDisplay(altKey)
                    OutlinedButton(
                        onClick = {
                            onChangeKey(altKey)
                            onShowMessage(trf("Tonalité passée en {0}", "Key switched to {0}", keyLabel))
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.amberAccent),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) { Text(trf("Passer en {0}", "Switch to {0}", keyLabel), color = palette.amberAccent, fontSize = 12.sp) }
                }
            }
        }
    }

    helpMeasureIssue?.let { issue ->
        val completion = state.activeMelody.measureCompletion(issue.measure)
        val pickup = state.activeMelody.hasPossiblePickup() && issue.measure == 0
        AlertDialog(
            onDismissRequest = { helpMeasureIssue = null },
            title = { Text(trf("Mesure {0} incomplète", "Incomplete measure {0}", issue.measure + 1)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        trf(
                            "Il manque {0} dans cette mesure.",
                            "This measure is missing {0}.",
                            formatFractionLabel(issue.missing),
                        ),
                    )
                    if (pickup) {
                        Text(
                            tr("Si c'est une anacrouse (levée), vous pouvez laisser la première mesure courte.", "If this is a pickup bar (anacrusis), you may keep the first measure short."),
                            fontSize = 13.sp,
                            color = palette.muted,
                        )
                    }
                    if (completion?.appendedRests != null) {
                        Button(
                            onClick = {
                                onCompleteMeasure(issue, false)
                                helpMeasureIssue = null
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(tr("Compléter par des silences", "Fill with rests")) }
                    }
                    if (completion?.extendedLastNote != null) {
                        OutlinedButton(
                            onClick = {
                                onCompleteMeasure(issue, true)
                                helpMeasureIssue = null
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(tr("Prolonger la dernière note", "Extend the last note")) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { helpMeasureIssue = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(tr("Fermer", "Close")) }
            },
        )
    }

    if (helpRangeOpen && state.instrument != null) {
        val suggestion = state.activeMelody.suggestRangeAdaptation(state.instrument)
        AlertDialog(
            onDismissRequest = {
                onStopPreview()
                helpRangeOpen = false
            },
            title = { Text(tr("Adapter la tessiture", "Adapt range")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (suggestion != null) {
                        val octLabel = if (suggestion.octaveShift > 0) "+${suggestion.octaveShift}" else "${suggestion.octaveShift}"
                        Text(
                            trf(
                                "Décaler toute la mélodie de {0} octave(s) réduit les notes hors tessiture de {1} à {2}.",
                                "Shifting the melody by {0} octave(s) reduces out-of-range notes from {1} to {2}.",
                                octLabel,
                                suggestion.outOfRangeCount,
                                suggestion.remainingOutOfRange,
                            ),
                        )
                        OutlinedButton(
                            onClick = { onPreviewAdaptation(suggestion.octaveShift) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text(tr("Préécouter", "Preview"))
                        }
                        Button(
                            onClick = {
                                onStopPreview()
                                onAdaptRange(suggestion.octaveShift)
                                helpRangeOpen = false
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(trf("Appliquer {0} octave(s)", "Apply {0} octave(s)", octLabel)) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onStopPreview()
                        helpRangeOpen = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(tr("Annuler", "Cancel")) }
            },
        )
    }
}

private fun eventIndexAtOffset(state: EditorState, measure: Int, offset: Fraction): Int? {
    val events = state.activeMelody.measures.getOrNull(measure)?.events ?: return null
    var cur = Fraction.ZERO
    events.forEachIndexed { idx, ev ->
        val next = cur + ev.length
        if (offset >= cur && offset < next) return idx
        cur = next
    }
    return events.lastIndex.takeIf { it >= 0 }
}

private fun jumpTarget(issue: Issue, state: EditorState, onJump: (Int, Int?) -> Unit) {
    val ev = when (issue) {
        is OutOfScaleNote -> issue.eventIndex
        is OutOfRange -> issue.eventIndex
        is LeverChangeRequired -> issue.eventIndex
        is PedalChangeRequired -> issue.eventIndex
        is DoubleAlterationOnHarp -> issue.eventIndex
        is ParallelFifths -> eventIndexAtOffset(state, issue.measure, issue.beatOffset)
        is ParallelOctaves -> eventIndexAtOffset(state, issue.measure, issue.beatOffset)
        is VoiceCrossing -> eventIndexAtOffset(state, issue.measure, issue.beatOffset)
        is HighRoughnessInterval -> eventIndexAtOffset(state, issue.measure, issue.beatOffset)
        else -> null
    }
    onJump(issue.measure, ev)
}

private fun describeIssue(issue: Issue): String = when (issue) {
    is OutOfScaleNote -> trf(
        "Mes. {0} · Note hors gamme : {1} ({2})",
        "Bar {0} · Out of key: {1} ({2})",
        issue.measure + 1,
        pitchDisplayName(issue.pitch),
        formatKeyDisplay(issue.key),
    )
    is MeasureTooShort -> trf(
        "Mes. {0} trop courte (−{1})",
        "Bar {0} too short (−{1})",
        issue.measure + 1,
        formatFractionLabel(issue.missing),
    )
    is MeasureTooLong -> trf(
        "Mes. {0} trop longue (+{1})",
        "Bar {0} too long (+{1})",
        issue.measure + 1,
        formatFractionLabel(issue.excess),
    )
    is OutOfRange -> trf(
        "Mes. {0} · {1} {2}",
        "Bar {0} · {1} {2}",
        issue.measure + 1,
        pitchDisplayName(issue.pitch),
        if (issue.tooLow) tr("trop grave", "too low") else tr("trop aiguë", "too high"),
    )
    is LeverChangeRequired -> trf(
        "Mes. {0} · Levier harpe : {1}",
        "Bar {0} · Harp lever: {1}",
        issue.measure + 1,
        pitchDisplayName(issue.pitch),
    )
    is PedalChangeRequired -> trf(
        "Mes. {0} · Pédale harpe : {1}",
        "Bar {0} · Harp pedal: {1}",
        issue.measure + 1,
        issue.pedalLabel,
    )
    is DoubleAlterationOnHarp -> trf(
        "Mes. {0} · Double altération impossible sur harpe",
        "Bar {0} · Double accidental not playable on harp",
        issue.measure + 1,
    )
    is ParallelFifths -> trf("Mes. {0} · Quintes parallèles (2 voix)", "Bar {0} · Parallel fifths (2 voices)", issue.measure + 1)
    is ParallelOctaves -> trf("Mes. {0} · Octaves parallèles (2 voix)", "Bar {0} · Parallel octaves (2 voices)", issue.measure + 1)
    is VoiceCrossing -> trf("Mes. {0} · Croisement de voix", "Bar {0} · Voice crossing", issue.measure + 1)
    is HighRoughnessInterval -> trf("Mes. {0} · Intervalle dissonant (2 voix)", "Bar {0} · High-roughness interval (2 voices)", issue.measure + 1)
}

internal fun formatFractionLabel(f: Fraction): String = "${f.numerator}/${f.denominator}"

internal fun formatKeyDisplay(key: Key): String {
    val root = pitchShortStepLabel(Pitch(key.tonicStep, 4, key.tonicAlter))
    val mode = if (key.mode == fr.fredonne.core.music.Mode.MAJOR) tr("maj", "maj") else tr("min", "min")
    return "$root $mode"
}
