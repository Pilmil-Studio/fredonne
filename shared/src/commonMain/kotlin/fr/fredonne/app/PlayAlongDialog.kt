package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PlayAlongReport
import fr.fredonne.core.music.PlayAlongScorer
import fr.fredonne.core.music.PlayAlongVerdict
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.PracticeSessionPlan
import fr.fredonne.core.music.PracticeSessionPlanner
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
    onStartPracticePlan: (PracticeSessionPlan) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val melody = state.melody
    val displayedMelody = state.displayedMelody
    val bpm = state.tempoBpm.coerceAtLeast(1)
    val totalMs = remember(melody, bpm) { playAlongDurationMs(melody, bpm) }
    val idleStatus = tr("Appuyez sur Démarrer : un décompte d’une mesure, puis jouez ou chantez la mélodie.", "Tap Start: a one-measure count-in, then play or sing the melody.")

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
        status = tr("Analyse en cours…", "Analyzing…")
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
                status = tr("Aucun son capté. Rapprochez-vous du micro et réessayez.", "No sound captured. Move closer to the microphone and try again.")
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
            status = tr("Capture micro indisponible sur cet appareil.", "Microphone capture is not available on this device.")
            return
        }
        session = mic
        val current = HumCapture(scope, maxSamples = ((totalMs + 3 * PLAY_ALONG_TAIL_MS) * HUM_SAMPLE_RATE / 1000).toInt())
        capture = current
        val started = mic.start(HUM_SAMPLE_RATE) { chunk -> current.offer(chunk) }
        if (!started) {
            stopMicAndCapture()
            phase = PlayAlongPhase.IDLE
            status = tr("Impossible de démarrer le microphone. Réessayez.", "Could not start the microphone. Try again.")
            return
        }
        phase = PlayAlongPhase.RECORDING
        status = tr("Jouez la mélodie. L’analyse démarre à la fin, ou appuyez sur Terminer.", "Play the melody. The analysis starts at the end, or tap Finish.")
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
        status = tr("Décompte… jouez dès la fin des clics.", "Count-in… start playing when the clicks end.")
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
            status = tr("Décompte interrompu. Réessayez.", "Count-in interrupted. Try again.")
        }
        if (phase == PlayAlongPhase.RECORDING) {
            progressJob?.cancel()
            progressJob = null
            stopMicAndCapture()
            phase = PlayAlongPhase.IDLE
            status = tr("Enregistrement interrompu. Réessayez.", "Recording interrupted. Try again.")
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
        title = { Text(tr("Joue avec moi", "Play along")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (status.isNotEmpty()) {
                    Text(
                        status,
                        fontSize = 14.sp,
                        color = palette.muted,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                when (phase) {
                    PlayAlongPhase.COUNTDOWN -> Text(
                        trf("Temps {0} / {1}", "Beat {0} / {1}", countdownBeat, melody.time.beats),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.sage,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    PlayAlongPhase.RECORDING -> {
                        val measure = playAlongMeasureAt(melody, bpm, elapsedMs)
                        val shown = displayedMelody.measures.getOrNull(measure)
                            ?.events?.filterIsInstance<Note>()
                            ?.joinToString("  ") { humLiveNoteLabel(it.pitch.midi) }
                            .orEmpty()
                        Text(
                            trf("Mesure {0} / {1}", "Measure {0} / {1}", measure + 1, melody.measures.size),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.cursorTeal,
                        )
                        if (shown.isNotEmpty()) Text(shown, fontSize = 16.sp, color = palette.ink)
                        LinearProgressIndicator(
                            progress = { (elapsedMs.toFloat() / totalMs.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = tr("Avancement dans la mélodie", "Progress through the melody") },
                            color = palette.cursorTeal,
                        )
                    }
                    PlayAlongPhase.SCORING -> LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = tr("Analyse en cours", "Analyzing") },
                        color = palette.sage,
                    )
                    PlayAlongPhase.RESULT -> report?.let { r ->
                        PlayAlongResult(
                            report = r,
                            onWorkLoop = { loop -> onWorkLoop(loop) },
                            onStartPracticePlan = { plan -> onStartPracticePlan(plan) },
                        )
                    }
                    PlayAlongPhase.IDLE -> Unit
                }

                if (melody.measures.isEmpty() && phase == PlayAlongPhase.IDLE) {
                    Text(tr("La portée est vide : saisissez d’abord une mélodie.", "The staff is empty: enter a melody first."), color = palette.warnAmber)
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
                                contentDescription = if (phase == PlayAlongPhase.RESULT) tr("Rejouer", "Play again") else tr("Démarrer le décompte", "Start the count-in")
                            },
                    ) { Text(if (phase == PlayAlongPhase.RESULT) tr("Recommencer", "Start over") else tr("Démarrer", "Start")) }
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
                            .semantics { contentDescription = tr("Annuler le décompte", "Cancel the count-in") },
                    ) { Text(tr("Annuler", "Cancel")) }
                    PlayAlongPhase.RECORDING -> Button(
                        onClick = { finishRecording() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = tr("Terminer et analyser", "Finish and analyze") },
                    ) { Text(tr("Terminer", "Finish")) }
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
            ) { Text(tr("Fermer", "Close")) }
        },
    )
}

@Composable
fun PlayAlongResult(
    report: PlayAlongReport,
    onWorkLoop: (PracticeLoop) -> Unit,
    onStartPracticePlan: (PracticeSessionPlan) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val haptic = LocalHapticFeedback.current
    val percent = report.justPercent.roundToInt()
    Text(
        "$percent %",
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        color = palette.ink,
    )
    Text(
        trf(
            "Justes : {0} · Fausses : {1} · Manquées : {2} / {3}",
            "Correct: {0} · Wrong: {1} · Missed: {2} / {3}",
            report.justCount,
            report.wrongCount,
            report.missedCount,
            report.notes.size,
        ),
        fontSize = 13.sp,
        color = palette.muted,
    )
    if (report.hasSystematicTuningDrift) {
        val offset = report.medianCentsOffset?.roundToInt() ?: 0
        val sign = if (offset > 0) "+" else "−"
        HorizontalDivider(thickness = 1.dp, color = palette.border)
        Text(
            tr("DÉRIVE D’ACCORDAGE", "TUNING DRIFT"),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.08.em,
            color = palette.muted,
        )
        Text(
            "${sign}${abs(offset)} cents · ${report.driftCorrectedJustCount}/${report.voicedCount}",
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            color = palette.ink,
        )
        Text(
            tr(
                "Intervalles cohérents malgré le décalage : vérifiez l’accordage de référence ou la note de départ.",
                "Consistent intervals despite the offset: check the reference tuning or your starting pitch.",
            ),
            fontSize = 13.sp,
            color = palette.muted,
        )
    }
    val late = report.notes.count { it.verdict != PlayAlongVerdict.MANQUEE && it.onTime == false && (it.onsetErrorMs ?: 0L) > 0L }
    val early = report.notes.count { it.verdict != PlayAlongVerdict.MANQUEE && it.onTime == false && (it.onsetErrorMs ?: 0L) < 0L }
    if (late + early > 0) {
        Text(
            trf("Rythme : {0} en retard, {1} en avance", "Rhythm: {0} late, {1} early", late, early),
            fontSize = 13.sp,
            color = palette.muted,
        )
    }

    val faulty = report.notes.filter { !it.isClean }.groupBy { it.measureIndex }
    if (faulty.isEmpty()) {
        Text(tr("Aucune erreur.", "No mistakes."), color = palette.ink, fontWeight = FontWeight.SemiBold)
    } else {
        HorizontalDivider(thickness = 1.dp, color = palette.border)
        faulty.forEach { (measure, notes) ->
            Text(trf("Mesure {0}", "Measure {0}", measure + 1), fontWeight = FontWeight.SemiBold, color = palette.ink)
            notes.forEach { note ->
                val line = playAlongNoteLine(note) ?: return@forEach
                val color = if (note.verdict == PlayAlongVerdict.JUSTE) palette.muted else palette.ink
                Text(line, fontSize = 14.sp, color = color)
            }
        }
    }

    val plan = remember(report) { PracticeSessionPlanner.plan(report) }
    val loop = report.suggestedLoop()
    if (!plan.isEmpty) {
        HorizontalDivider(thickness = 1.dp, color = palette.border)
        val planHeader = if (plan.isInterleaved) {
            trf(
                "SÉANCE ENTRELACÉE · {0} ÉTAPES",
                "INTERLEAVED SESSION · {0} STEPS",
                plan.steps.size,
            )
        } else {
            trf(
                "RAMPE DE TEMPO · {0} ÉTAPES",
                "TEMPO RAMP · {0} STEPS",
                plan.steps.size,
            )
        }
        Text(
            planHeader,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.08.em,
            color = palette.muted,
        )
        val targetsLabel = plan.targetMeasures.joinToString(", ") { "M.${it + 1}" }
        val stackButtons = LocalDensity.current.fontScale >= 1.5f
        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStartPracticePlan(plan)
                    },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = trf(
                                "Lancer la séance sur {0} ({1} étapes)",
                                "Start the practice plan on {0} ({1} steps)",
                                targetsLabel,
                                plan.steps.size,
                            )
                        },
                ) { Text(tr("Séance", "Session"), maxLines = 1) }
                if (loop != null) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onWorkLoop(loop)
                        },
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, palette.borderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = trf(
                                    "Boucler la mesure {0} à {1} %",
                                    "Loop measure {0} at {1} %",
                                    loop.startMeasure + 1,
                                    (loop.speedFactor * 100).roundToInt(),
                                )
                            },
                    ) { Text(tr("Boucle", "Loop"), color = palette.ink, maxLines = 1) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStartPracticePlan(plan)
                    },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = trf(
                                "Lancer la séance sur {0} ({1} étapes)",
                                "Start the practice plan on {0} ({1} steps)",
                                targetsLabel,
                                plan.steps.size,
                            )
                        },
                ) { Text(tr("Séance", "Session"), maxLines = 1) }
                if (loop != null) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onWorkLoop(loop)
                        },
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, palette.borderStrong),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = trf(
                                    "Boucler la mesure {0} à {1} %",
                                    "Loop measure {0} at {1} %",
                                    loop.startMeasure + 1,
                                    (loop.speedFactor * 100).roundToInt(),
                                )
                            },
                    ) { Text(tr("Boucle", "Loop"), color = palette.ink, maxLines = 1) }
                }
            }
        }
    }
}
