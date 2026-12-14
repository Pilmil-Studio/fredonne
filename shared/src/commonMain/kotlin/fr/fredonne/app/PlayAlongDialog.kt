package fr.fredonne.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PlayAlongReport
import fr.fredonne.core.music.PlayAlongScorer
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.PracticeLoop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeSource

private enum class PlayAlongPhase { IDLE, COUNTDOWN, RECORDING, SCORING, RESULT }

private const val PLAY_ALONG_TAIL_MS = 1_000L

@Composable
internal fun PlayAlongDialog(
    state: EditorState,
    player: TonePlayer,
    onStopMainPlayback: () -> Unit,
    onWorkLoop: (PracticeLoop) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val melody = state.melody
    val bpm = state.tempoBpm.coerceAtLeast(1)
    val totalMs = remember(melody, bpm) { playAlongDurationMs(melody, bpm) }
    val idleStatus = "Appuyez sur Démarrer : un décompte d’une mesure, puis jouez ou chantez la mélodie."

    var phase by remember { mutableStateOf(PlayAlongPhase.IDLE) }
    var status by remember { mutableStateOf(idleStatus) }
    var countdownBeat by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var report by remember { mutableStateOf<PlayAlongReport?>(null) }
    var capture by remember { mutableStateOf<HumCapture?>(null) }
    var session by remember { mutableStateOf<LiveMicSession?>(null) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var progressJob by remember { mutableStateOf<Job?>(null) }
    var scoringJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun stopMicAndCapture() {
        session?.stop()
        session = null
        capture?.cancel()
        capture = null
    }

    fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownBeat = 0
    }

    fun cancelAll() {
        stopCountdown()
        progressJob?.cancel()
        progressJob = null
        scoringJob?.cancel()
        scoringJob = null
        stopMicAndCapture()
        player.stop()
    }

    fun finishRecording() {
        progressJob?.cancel()
        progressJob = null
        session?.stop()
        session = null
        val finished = capture
        capture = null
        phase = PlayAlongPhase.SCORING
        status = "Analyse en cours…"
        scoringJob = scope.launch {
            val samples = finished?.finish() ?: FloatArray(0)
            val result = withContext(Dispatchers.Default) {
                var peak = 0f
                for (s in samples) if (s.isFinite() && abs(s) > peak) peak = abs(s)
                if (samples.size < MIN_HUM_SAMPLES || peak < MIN_HUM_PEAK) {
                    null
                } else {
                    PlayAlongScorer(melody, bpm).score(estimatePlayAlong(samples))
                }
            }
            scoringJob = null
            if (result == null) {
                phase = PlayAlongPhase.IDLE
                status = "Aucun son capté. Rapprochez-vous du micro et réessayez."
            } else {
                report = result
                phase = PlayAlongPhase.RESULT
                status = ""
            }
        }
    }

    fun startRecording() {
        val mic = createLiveMicSession()
        if (mic == null) {
            phase = PlayAlongPhase.IDLE
            status = "Capture micro indisponible sur cet appareil."
            return
        }
        session = mic
        val current = HumCapture(scope, maxSamples = ((totalMs + 3 * PLAY_ALONG_TAIL_MS) * HUM_SAMPLE_RATE / 1000).toInt())
        capture = current
        val started = mic.start(HUM_SAMPLE_RATE) { chunk -> current.offer(chunk) }
        if (!started) {
            stopMicAndCapture()
            phase = PlayAlongPhase.IDLE
            status = "Impossible de démarrer le microphone. Réessayez."
            return
        }
        phase = PlayAlongPhase.RECORDING
        status = "Jouez la mélodie. L’analyse démarre à la fin, ou appuyez sur Terminer."
        elapsedMs = 0L
        val mark = TimeSource.Monotonic.markNow()
        progressJob = scope.launch {
            while (elapsedMs < totalMs + PLAY_ALONG_TAIL_MS) {
                elapsedMs = mark.elapsedNow().inWholeMilliseconds
                delay(50)
            }
            finishRecording()
        }
    }

    fun startCountdownThenRecord() {
        val beats = melody.time.beats.coerceAtLeast(1)
        val beatMs = (60_000L / bpm).coerceAtLeast(1L)
        report = null
        phase = PlayAlongPhase.COUNTDOWN
        status = "Décompte… jouez dès la fin des clics."
        countdownJob = scope.launch {
            try {
                for (beat in 1..beats) {
                    countdownBeat = beat
                    player.playSingleNote(
                        midi = if (beat == 1) 88 else 84,
                        durationMs = 60,
                        timbre = InstrumentTimbre.WARM_KEYS,
                        referenceA4Hz = state.tunerReferenceA4Hz,
                    )
                    delay(beatMs)
                }
                countdownBeat = 0
                countdownJob = null
                startRecording()
            } finally {
                countdownBeat = 0
            }
        }
    }

    OnAppBackground {
        if (countdownJob != null) {
            stopCountdown()
            player.stop()
            phase = PlayAlongPhase.IDLE
            status = "Décompte interrompu. Réessayez."
        }
        if (phase == PlayAlongPhase.RECORDING) {
            progressJob?.cancel()
            progressJob = null
            stopMicAndCapture()
            phase = PlayAlongPhase.IDLE
            status = "Enregistrement interrompu. Réessayez."
        }
    }

    LaunchedEffect(Unit) {
        onStopMainPlayback()
    }

    DisposableEffect(Unit) {
        onDispose {
            countdownJob?.cancel()
            progressJob?.cancel()
            scoringJob?.cancel()
            session?.stop()
            capture?.cancel()
            player.stop()
        }
    }

    AlertDialog(
        onDismissRequest = {
            cancelAll()
            onDismiss()
        },
        title = { Text("Joue avec moi") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (status.isNotEmpty()) Text(status, fontSize = 14.sp, color = palette.muted)

                when (phase) {
                    PlayAlongPhase.COUNTDOWN -> Text(
                        "Temps $countdownBeat / ${melody.time.beats}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.sage,
                    )
                    PlayAlongPhase.RECORDING -> {
                        val measure = playAlongMeasureAt(melody, bpm, elapsedMs)
                        val shown = melody.measures.getOrNull(measure)
                            ?.events?.filterIsInstance<Note>()
                            ?.joinToString("  ") { humLiveNoteLabel(it.pitch.midi) }
                            .orEmpty()
                        Text(
                            "Mesure ${measure + 1} / ${melody.measures.size}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.cursorTeal,
                        )
                        if (shown.isNotEmpty()) Text(shown, fontSize = 16.sp, color = palette.ink)
                        LinearProgressIndicator(
                            progress = { (elapsedMs.toFloat() / totalMs.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Avancement dans la mélodie" },
                            color = palette.cursorTeal,
                        )
                    }
                    PlayAlongPhase.SCORING -> LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Analyse en cours" },
                        color = palette.sage,
                    )
                    PlayAlongPhase.RESULT -> report?.let { r ->
                        PlayAlongResult(r, onWorkLoop = { loop -> onWorkLoop(loop) })
                    }
                    PlayAlongPhase.IDLE -> Unit
                }

                if (melody.measures.isEmpty() && phase == PlayAlongPhase.IDLE) {
                    Text("La portée est vide : saisissez d’abord une mélodie.", color = palette.warnAmber)
                }

                val canStart = melody.measures.isNotEmpty() && totalMs > 0
                when (phase) {
                    PlayAlongPhase.IDLE, PlayAlongPhase.RESULT -> Button(
                        enabled = canStart,
                        onClick = {
                            onStopMainPlayback()
                            startCountdownThenRecord()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = if (phase == PlayAlongPhase.RESULT) "Rejouer" else "Démarrer le décompte"
                            },
                    ) { Text(if (phase == PlayAlongPhase.RESULT) "Recommencer" else "Démarrer") }
                    PlayAlongPhase.COUNTDOWN -> OutlinedButton(
                        onClick = {
                            stopCountdown()
                            player.stop()
                            phase = PlayAlongPhase.IDLE
                            status = idleStatus
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Annuler le décompte" },
                    ) { Text("Annuler") }
                    PlayAlongPhase.RECORDING -> Button(
                        onClick = { finishRecording() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Terminer et analyser" },
                    ) { Text("Terminer") }
                    PlayAlongPhase.SCORING -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    cancelAll()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Fermer") }
        },
    )
}

@Composable
private fun PlayAlongResult(report: PlayAlongReport, onWorkLoop: (PracticeLoop) -> Unit) {
    val palette = LocalFredonnePalette.current
    val percent = report.justPercent.roundToInt()
    Text(
        "$percent % de notes justes",
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        color = if (percent >= 80) palette.sage else palette.warnAmber,
    )
    Text(
        "${report.justCount} justes · ${report.wrongCount} fausses · ${report.missedCount} manquées sur ${report.notes.size}",
        fontSize = 14.sp,
        color = palette.muted,
    )
    val late = report.notes.count { it.verdict != PlayAlongVerdict.MANQUEE && it.onTime == false && (it.onsetErrorMs ?: 0L) > 0L }
    val early = report.notes.count { it.verdict != PlayAlongVerdict.MANQUEE && it.onTime == false && (it.onsetErrorMs ?: 0L) < 0L }
    if (late + early > 0) {
        Text("Rythme : $late en retard, $early en avance", fontSize = 14.sp, color = palette.muted)
    }

    val faulty = report.notes.filter { !it.isClean }.groupBy { it.measureIndex }
    if (faulty.isEmpty()) {
        Text("Aucune erreur : bravo !", color = palette.sage, fontWeight = FontWeight.SemiBold)
    } else {
        faulty.forEach { (measure, notes) ->
            Text("Mesure ${measure + 1}", fontWeight = FontWeight.SemiBold, color = palette.ink)
            notes.forEach { note ->
                val line = playAlongNoteLine(note) ?: return@forEach
                val color = if (note.verdict == PlayAlongVerdict.JUSTE) palette.muted else palette.warnRed
                Text(line, fontSize = 14.sp, color = color)
            }
        }
    }

    val loop = report.suggestedLoop()
    if (loop != null) {
        val label = "Travailler la mesure la plus difficile"
        Button(
            onClick = { onWorkLoop(loop) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = "$label : mesure ${loop.startMeasure + 1}, vitesse ${(loop.speedFactor * 100).roundToInt()} %"
                },
        ) { Text(label) }
    }
}
