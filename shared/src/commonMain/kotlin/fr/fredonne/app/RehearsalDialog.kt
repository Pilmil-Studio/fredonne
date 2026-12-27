package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.ChromaticTuner
import fr.fredonne.core.music.PracticeExercise
import fr.fredonne.core.music.PracticeExercises
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.TapTempoTracker
import fr.fredonne.core.music.TunerReading
import fr.fredonne.core.music.TuningStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Hub unifié « Répéter » :
 * - Métronome, tap tempo, boucle A–B, vitesse & accélération progressive
 * - Accordeur chromatique (tampon circulaire O(1) thread-safe)
 * - Joue avec moi (accès direct)
 * - Exercices courts hors ligne
 */
@Composable
internal fun RehearsalHubDialog(
    state: EditorState,
    initialTab: Int = 0,
    progressiveTempoRamp: Boolean = false,
    onToggleProgressiveTempoRamp: () -> Unit = {},
    onUpdateState: (EditorState) -> Unit,
    onStartPlayAlong: () -> Unit,
    onLoadExercise: (PracticeExercise) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var tab by remember { mutableIntStateOf(initialTab) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Répéter", "Practice")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val tabScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(tabScroll, palette.card)
                        .horizontalScroll(tabScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        tr("Métronome & Boucle", "Metronome & Loop"),
                        tr("Accordeur", "Tuner"),
                        tr("Exercices", "Exercises"),
                    ).forEachIndexed { idx, label ->
                        FilterChip(
                            selected = tab == idx,
                            onClick = { tab = idx },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                when (tab) {
                    0 -> MetronomeAndLoopSection(
                        state = state,
                        progressiveTempoRamp = progressiveTempoRamp,
                        onToggleProgressiveTempoRamp = onToggleProgressiveTempoRamp,
                        onUpdateState = onUpdateState,
                        onStartPlayAlong = onStartPlayAlong,
                    )
                    1 -> TunerEmbeddedSection(
                        referenceA4Hz = state.tunerReferenceA4Hz,
                        onReferenceChange = { hz -> onUpdateState(state.setTunerReferenceA4Hz(hz)) },
                    )
                    else -> ExercisesSection(onLoadExercise = onLoadExercise)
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

@Composable
private fun MetronomeAndLoopSection(
    state: EditorState,
    progressiveTempoRamp: Boolean,
    onToggleProgressiveTempoRamp: () -> Unit,
    onUpdateState: (EditorState) -> Unit,
    onStartPlayAlong: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val tapTracker = remember { TapTempoTracker() }
    val lastMeasure = (state.melody.measures.size - 1).coerceAtLeast(0)

    Text(trf("Tempo : {0} BPM", "Tempo: {0} BPM", state.tempoBpm), fontWeight = FontWeight.SemiBold, color = palette.ink)
    Slider(
        value = state.tempoBpm.toFloat(),
        onValueChange = { onUpdateState(state.setTempo(it.roundToInt())) },
        valueRange = 30f..240f,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                val bpm = tapTracker.tap(epochMillis())
                if (bpm != null) onUpdateState(state.setTempo(bpm))
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            border = BorderStroke(1.dp, palette.sage),
        ) { Text(tr("Tap tempo", "Tap tempo")) }
        Button(
            onClick = onStartPlayAlong,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
        ) {
            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(tr("Joue avec moi", "Play along"), fontSize = 12.sp)
        }
    }

    AccessibleSwitchRow(
        label = tr("Décompte d’une mesure avant lecture", "One-measure count-in"),
        checked = state.countInBeforePlayback,
        onToggle = { onUpdateState(state.toggleCountIn()) },
    )
    AccessibleSwitchRow(
        label = tr("Métronome audible pendant la lecture", "Metronome click during playback"),
        checked = state.metronomeDuringPlayback,
        onToggle = { onUpdateState(state.toggleMetronomeDuringPlayback()) },
    )

    HorizontalDivider(color = palette.divider)

    Text(tr("Vitesse de travail", "Practice speed"), fontWeight = FontWeight.SemiBold, color = palette.ink)
    val speedScroll = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(speedScroll),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PracticeLoop.PRESET_SPEEDS.forEach { spd ->
            FilterChip(
                selected = state.playbackSpeed == spd,
                onClick = { onUpdateState(state.setPlaybackSpeed(spd)) },
                label = { Text("${spd}×") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    AccessibleSwitchRow(
        label = tr("Boucle A–B active", "A–B loop enabled"),
        checked = state.loopEnabled,
        onToggle = { onUpdateState(state.toggleLoop()) },
    )
    if (state.loopEnabled) {
        AccessibleSwitchRow(
            label = tr("Accélération progressive (+5 BPM toutes les 2 boucles)", "Progressive speed-up (+5 BPM every 2 loops)"),
            checked = progressiveTempoRamp,
            onToggle = onToggleProgressiveTempoRamp,
        )
        Text(
            trf(
                "Mesures {0} à {1} ({2} BPM effectifs)",
                "Measures {0} to {1} ({2} effective BPM)",
                state.loopStartMeasure + 1,
                state.loopEndMeasure + 1,
                state.effectivePlaybackBpm,
            ),
            fontSize = 13.sp,
            color = palette.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                enabled = state.loopStartMeasure > 0,
                onClick = { onUpdateState(state.setLoopRange(state.loopStartMeasure - 1, state.loopEndMeasure)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(tr("Déb. −", "Start −"), fontSize = 12.sp) }
            OutlinedButton(
                enabled = state.loopStartMeasure < state.loopEndMeasure,
                onClick = { onUpdateState(state.setLoopRange(state.loopStartMeasure + 1, state.loopEndMeasure)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(tr("Déb. +", "Start +"), fontSize = 12.sp) }
            OutlinedButton(
                enabled = state.loopEndMeasure > state.loopStartMeasure,
                onClick = { onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure - 1)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(tr("Fin −", "End −"), fontSize = 12.sp) }
            OutlinedButton(
                enabled = state.loopEndMeasure < lastMeasure,
                onClick = { onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure + 1)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(tr("Fin +", "End +"), fontSize = 12.sp) }
        }
    }
}

@Composable
internal fun TunerEmbeddedSection(
    referenceA4Hz: Double,
    onReferenceChange: (Double) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val scope = rememberCoroutineScope()
    val micPerm = rememberMicPermissionState()
    var running by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<TunerReading?>(null) }
    var status by remember { mutableStateOf(tr("Appuyez sur Démarrer pour accorder au micro.", "Tap Start to tune with the microphone.")) }
    var micSession by remember { mutableStateOf<LiveMicSession?>(null) }

    fun stopMic() {
        micSession?.stop()
        micSession = null
        running = false
    }

    DisposableEffect(Unit) {
        onDispose { stopMic() }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf(440.0, 442.0).forEach { hz ->
            FilterChip(
                selected = referenceA4Hz == hz,
                onClick = { onReferenceChange(hz) },
                label = { Text("La ${hz.roundToInt()} Hz") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceVariant)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(12.dp))
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        val r = reading
        if (r == null) {
            Text(status, fontSize = 13.sp, color = palette.muted)
        } else {
            val color = when (r.status) {
                TuningStatus.IN_TUNE -> palette.sage
                else -> palette.warnAmber
            }
            val label = when (r.status) {
                TuningStatus.FLAT -> tr("Trop bas", "Flat")
                TuningStatus.IN_TUNE -> tr("Juste", "In tune")
                TuningStatus.SHARP -> tr("Trop haut", "Sharp")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = pitchDisplayName(r.nearestPitch),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                val cents = r.centsOffset.roundToInt()
                Text(
                    text = "${if (cents > 0) "+" else ""}$cents cents · $label · ${r.frequencyHz.roundToInt()} Hz",
                    fontSize = 14.sp,
                    color = palette.ink,
                )
            }
        }
    }

    Button(
        onClick = {
            if (running) {
                stopMic()
                status = tr("Accordeur arrêté.", "Tuner stopped.")
            } else {
                if (!micPerm.granted) {
                    micPerm.request()
                    status = tr("Autorisez le microphone puis appuyez sur Démarrer.", "Grant microphone permission then tap Start.")
                    return@Button
                }
                val mic = createLiveMicSession()
                if (mic == null) {
                    status = tr("Micro indisponible sur cet appareil.", "Microphone unavailable on this device.")
                    return@Button
                }
                // Tampon circulaire O(1) — évite la copie par échantillon sur le fil audio.
                val ring = FloatArray(2048)
                var ringPos = 0
                var filled = 0
                var since = 0
                val tuner = ChromaticTuner(referenceA4Hz = referenceA4Hz)
                val started = mic.start(16_000) { chunk ->
                    for (s in chunk) {
                        ring[ringPos] = if (s.isFinite()) s else 0f
                        ringPos = (ringPos + 1) % ring.size
                        if (filled < ring.size) filled++
                    }
                    since += chunk.size
                    if (since >= 512 && filled >= 1024) {
                        since = 0
                        val start = if (filled < ring.size) 0 else ringPos
                        val win = FloatArray(filled) { ring[(start + it) % ring.size] }
                        val next = tuner.analyzeSamples(win)
                        scope.launch(Dispatchers.Main) {
                            reading = next
                        }
                    }
                }
                if (started) {
                    micSession = mic
                    running = true
                    status = tr("Écoute en cours…", "Listening…")
                } else {
                    status = tr("Impossible de démarrer le microphone.", "Could not start the microphone.")
                }
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
    ) {
        Icon(Icons.Default.GraphicEq, contentDescription = null)
        Spacer(Modifier.size(6.dp))
        Text(if (running) tr("Arrêter", "Stop") else tr("Démarrer l’accordeur", "Start tuner"))
    }
}

@Composable
private fun ExercisesSection(
    onLoadExercise: (PracticeExercise) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val exercises = remember { PracticeExercises.all() }

    Text(
        tr("Chargez un exercice court dans l’éditeur pour l’écouter, le boucler ou le transposer.", "Load a short exercise to listen, loop, or transpose."),
        fontSize = 13.sp,
        color = palette.muted,
    )
    exercises.forEach { ex ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr(ex.titleFr, ex.titleEn), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                Text(
                    "${tr(ex.subtitleFr, ex.subtitleEn)} · ${ex.recommendedBpm} BPM",
                    fontSize = 12.sp,
                    color = palette.muted,
                )
            }
            OutlinedButton(
                onClick = { onLoadExercise(ex) },
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(1.dp, palette.sage),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(2.dp))
                Text(tr("Ouvrir", "Load"), fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun OnboardingScreen(onStart: (StartAction) -> Unit) {
    val palette = LocalFredonnePalette.current
    Surface(modifier = Modifier.fillMaxSize(), color = palette.paper) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Fredonne",
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = tr(
                    "Fredonnez, jouez ou écrivez une mélodie. Hors ligne, sans compte, pour tous vos instruments.",
                    "Hum, play or write a melody. Offline, no account, for any instrument.",
                ),
                fontSize = 16.sp,
                color = palette.muted,
            )
            Spacer(Modifier.size(8.dp))
            Button(
                onClick = { onStart(StartAction.HUM) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            ) { Text(tr("Fredonner une idée", "Hum an idea"), fontSize = 16.sp) }
            OutlinedButton(
                onClick = { onStart(StartAction.PLAY) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                border = BorderStroke(1.dp, palette.borderStrong),
            ) { Text(tr("Jouer une mélodie", "Play a melody"), fontSize = 16.sp, color = palette.ink) }
            OutlinedButton(
                onClick = { onStart(StartAction.WRITE) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                border = BorderStroke(1.dp, palette.borderStrong),
            ) { Text(tr("Écrire une partition", "Write a score"), fontSize = 16.sp, color = palette.ink) }
            Spacer(Modifier.size(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onStart(StartAction.SAMPLE) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(tr("Exemple", "Sample"))
                }
                TextButton(onClick = { onStart(StartAction.IMPORT) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(tr("Importer", "Import"))
                }
                TextButton(onClick = { onStart(StartAction.LIBRARY) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(tr("Partitions", "Library"))
                }
            }
        }
    }
}
