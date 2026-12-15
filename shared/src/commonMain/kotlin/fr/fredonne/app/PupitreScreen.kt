package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.PracticeLoop
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

private const val ZOOM_MIN = 100
private const val ZOOM_MAX = 200
private const val ZOOM_STEP = 25
private val TargetHeight = 56.dp

/**
 * Lecture plein écran pour jouer, téléphone ou tablette posé sur le pupitre : pas d'édition.
 * Les commandes restent affichées en permanence (un masquage automatique piégerait les lecteurs d'écran).
 * Le suivi de la mesure jouée est fait par la portée elle‑même ; le zoom agrandit la portée.
 */
@Composable
internal fun PupitreScreen(
    state: EditorState,
    isPlaying: Boolean,
    subtitle: String,
    onTogglePlay: () -> Unit,
    onUpdateState: (EditorState) -> Unit,
    onDismiss: () -> Unit,
    staff: @Composable (Modifier, Float) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    KeepScreenOn()
    var zoomPercent by rememberSaveable { mutableIntStateOf(125) }
    val lastMeasure = (state.melody.measures.size - 1).coerceAtLeast(0)

    Surface(modifier = Modifier.fillMaxSize(), color = palette.paper) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title.ifBlank { tr("Sans titre", "Untitled") },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(text = subtitle, fontSize = 12.sp, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PupitreBeatIndicator(state, isPlaying)
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Text(tr("Fermer", "Close"))
                    }
                }

                staff(Modifier.weight(1f).fillMaxWidth(), zoomPercent / 100f)

                HorizontalDivider(color = palette.muted.copy(alpha = 0.3f))
                // Bornée en hauteur : à grande police ou en paysage, la barre défile au lieu de manger la portée.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = this@BoxWithConstraints.maxHeight * 0.45f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ControlRow {
                        Button(
                            onClick = onTogglePlay,
                            enabled = isPlaying || state.playbackMelody.measures.any { it.events.isNotEmpty() },
                            modifier = Modifier.heightIn(min = TargetHeight).widthIn(min = 132.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                            )
                            Text(if (isPlaying) tr("Arrêter", "Stop") else tr("Lire", "Play"), fontSize = 18.sp)
                        }
                        PupitreToggle(tr("Boucle", "Loop"), state.loopEnabled) { onUpdateState(state.toggleLoop()) }
                        PupitreToggle(tr("Métronome", "Metronome"), state.metronomeDuringPlayback) {
                            onUpdateState(state.toggleMetronomeDuringPlayback())
                        }
                        PupitreToggle(tr("Décompte", "Count-in"), state.countInBeforePlayback) {
                            onUpdateState(state.toggleCountIn())
                        }
                        PupitreAction(
                            label = "A−",
                            description = tr("Réduire la portée", "Zoom out the staff"),
                            enabled = zoomPercent > ZOOM_MIN,
                        ) { zoomPercent = (zoomPercent - ZOOM_STEP).coerceAtLeast(ZOOM_MIN) }
                        PupitreAction(
                            label = "A+",
                            description = tr("Agrandir la portée, $zoomPercent %", "Zoom in the staff, $zoomPercent %"),
                            enabled = zoomPercent < ZOOM_MAX,
                        ) { zoomPercent = (zoomPercent + ZOOM_STEP).coerceAtMost(ZOOM_MAX) }
                    }

                    ControlRow {
                        Text(tr("Vitesse", "Speed"), fontSize = 14.sp, color = palette.muted)
                        PracticeLoop.PRESET_SPEEDS.forEach { speed ->
                            PupitreToggle("${speed}×", state.playbackSpeed == speed) {
                                onUpdateState(state.setPlaybackSpeed(speed))
                            }
                        }
                    }

                    if (state.loopEnabled) {
                        ControlRow {
                            Text(
                                tr("Mesures ${state.loopStartMeasure + 1} à ${state.loopEndMeasure + 1}", "Measures ${state.loopStartMeasure + 1} to ${state.loopEndMeasure + 1}"),
                                fontSize = 14.sp,
                                color = palette.muted,
                            )
                            PupitreAction(tr("Début −", "Start −"), tr("Reculer le début de la boucle", "Move the loop start back"), state.loopStartMeasure > 0) {
                                onUpdateState(state.setLoopRange(state.loopStartMeasure - 1, state.loopEndMeasure))
                            }
                            PupitreAction(tr("Début +", "Start +"), tr("Avancer le début de la boucle", "Move the loop start forward"), state.loopStartMeasure < state.loopEndMeasure) {
                                onUpdateState(state.setLoopRange(state.loopStartMeasure + 1, state.loopEndMeasure))
                            }
                            PupitreAction(tr("Fin −", "End −"), tr("Reculer la fin de la boucle", "Move the loop end back"), state.loopEndMeasure > state.loopStartMeasure) {
                                onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure - 1))
                            }
                            PupitreAction(tr("Fin +", "End +"), tr("Avancer la fin de la boucle", "Move the loop end forward"), state.loopEndMeasure < lastMeasure) {
                                onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure + 1))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * Pulsation visuelle discrète : un point par temps de la mesure (par noire pointée en mesure composée),
 * le premier temps en relief. Horloge propre calée sur le tempo à l'instant où la lecture démarre ;
 * le décompte et les reprises de boucle durent des mesures entières, donc la phase est conservée.
 * Décoratif : masqué pour les lecteurs d'écran.
 */
@Composable
private fun PupitreBeatIndicator(state: EditorState, isPlaying: Boolean) {
    val palette = LocalFredonnePalette.current
    val time = state.melody.time
    val pulses = (if (time.isCompound()) time.beats / 3 else time.beats).coerceAtLeast(1)
    val bpm = state.effectivePlaybackBpm
    var activeBeat by remember { mutableIntStateOf(-1) }

    LaunchedEffect(isPlaying, pulses, bpm, time) {
        if (!isPlaying) {
            activeBeat = -1
            return@LaunchedEffect
        }
        val pulseMs = measureDurationMs(time, bpm) / pulses
        val start = TimeSource.Monotonic.markNow()
        var index = 0L
        while (true) {
            activeBeat = (index % pulses).toInt()
            index++
            val waitMs = index * pulseMs - start.elapsedNow().inWholeMilliseconds
            delay(waitMs.toLong().coerceAtLeast(1L))
        }
    }

    Row(
        modifier = Modifier.clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pulses) { beat ->
            val on = beat == activeBeat
            val dotSize = if (beat == 0) 14.dp else 10.dp
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(if (on) palette.sage else palette.muted.copy(alpha = 0.25f)),
            )
        }
    }
}

/** Interrupteur à grande cible : plein quand actif, et l'état est aussi dit au lecteur d'écran. */
@Composable
private fun PupitreToggle(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalFredonnePalette.current
    val modifier = Modifier
        .heightIn(min = TargetHeight)
        .semantics { stateDescription = if (selected) tr("activé", "on") else tr("désactivé", "off") }
    if (selected) {
        Button(
            onClick = onClick,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
        ) { Text(label, fontSize = 16.sp) }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            border = BorderStroke(1.dp, palette.sage),
        ) { Text(label, color = palette.ink, fontSize = 16.sp) }
    }
}

@Composable
private fun PupitreAction(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalFredonnePalette.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .heightIn(min = TargetHeight)
            .semantics { contentDescription = description },
        border = BorderStroke(1.dp, if (enabled) palette.sage else palette.muted.copy(alpha = 0.4f)),
    ) { Text(label, color = palette.ink, fontSize = 16.sp) }
}
