package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.HumSensitivity
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Note
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Dictée mélodique au micro (jusqu'à 60 s, 100 % locale) :
 * - Conservation de la prise brute pour recalculer grille, tempo, sensibilité et durée minimale
 *   sans rechanter, ET pour réécouter la voix originale à côté de la partition restituée.
 * - Notes incertaines marquées en ambre avec `?`.
 * - Propositions de tonalité et de tempo détectés en un appui.
 * - Validation au choix : Remplacer, Ajouter à la suite ou Nouvelle partition.
 */
@Composable
internal fun HumDialog(
    state: EditorState,
    player: TonePlayer,
    onReplaceMelody: (Melody, Int, Key?) -> Unit,
    onAppendMelody: (Melody, Int) -> Unit,
    onCreateNewFromMelody: (Melody, Int, Key?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var analyzing by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var playingRawVoice by remember { mutableStateOf(false) }
    var showUnreliableCandidate by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var grid by remember { mutableStateOf(HumGrid.EIGHTH) }
    var sensitivity by remember { mutableStateOf(HumSensitivity.NORMAL) }
    var minNote by remember { mutableStateOf(HumMinNote.NORMAL) }
    var targetBpm by remember { mutableIntStateOf(state.tempoBpm.coerceIn(30, 240)) }
    var analysis by remember { mutableStateOf<HumAnalysis?>(null) }
    var rawSamples by remember { mutableStateOf<FloatArray?>(null) }
    var outcome by remember { mutableStateOf<HumTranscriptionOutcome?>(null) }
    var activeKey by remember { mutableStateOf(state.melody.key) }
    var statusText by remember {
        mutableStateOf(
            tr(
                "Fredonnez ou jouez une mélodie jusqu’à 60 secondes. Traitement local uniquement.",
                "Hum or play a melody for up to 60 seconds. Local processing only.",
            ),
        )
    }

    var micSession by remember { mutableStateOf<LiveMicSession?>(null) }
    var humCapture by remember { mutableStateOf<HumCapture?>(null) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    val liveReading by (humCapture?.live?.collectAsState() ?: remember { mutableStateOf(null) })

    fun stopAll() {
        timerJob?.cancel()
        timerJob = null
        micSession?.stop()
        micSession = null
        humCapture?.cancel()
        humCapture = null
        recording = false
        player.stop()
        previewing = false
        playingRawVoice = false
    }

    DisposableEffect(Unit) {
        onDispose { stopAll() }
    }

    fun recompute(a: HumAnalysis? = analysis) {
        if (a == null) return
        val next = a.transcribe(grid, targetBpm, sensitivity, minNote.frames)
        outcome = next
        statusText = humOutcomeMessage(next)
        showUnreliableCandidate = false
    }

    fun finishCapture() {
        if (!recording) return
        timerJob?.cancel()
        timerJob = null
        micSession?.stop()
        micSession = null
        val cap = humCapture
        humCapture = null
        recording = false
        analyzing = true
        statusText = tr("Analyse de la mélodie…", "Analyzing melody…")
        scope.launch {
            val samples = cap?.finish() ?: FloatArray(0)
            rawSamples = samples
            val a = withContext(Dispatchers.Default) {
                analyzeHumSamples(samples, targetBpm, state.melody.time, activeKey)
            }
            analysis = a
            val res = withContext(Dispatchers.Default) {
                a.transcribe(grid, targetBpm, sensitivity, minNote.frames)
            }
            outcome = res
            analyzing = false
            statusText = humOutcomeMessage(res)
        }
    }

    fun startCapture() {
        player.stop()
        previewing = false
        playingRawVoice = false
        val mic = createLiveMicSession()
        if (mic == null) {
            statusText = tr("Micro indisponible sur cet appareil.", "Microphone unavailable on this device.")
            return
        }
        val cap = HumCapture(scope, maxSamples = HUM_SAMPLE_RATE * HUM_MAX_SECONDS)
        if (!mic.start(HUM_SAMPLE_RATE) { chunk -> cap.offer(chunk) }) {
            cap.cancel()
            statusText = tr("Impossible de démarrer le microphone.", "Could not start the microphone.")
            return
        }
        humCapture = cap
        micSession = mic
        recording = true
        elapsedSec = 0
        outcome = null
        analysis = null
        statusText = tr("Écoute en cours… chantez ou jouez puis appuyez sur Arrêter.", "Listening… sing or play then tap Stop.")
        timerJob = scope.launch {
            while (elapsedSec < HUM_MAX_SECONDS) {
                delay(1000L)
                elapsedSec++
            }
            finishCapture()
        }
    }

    OnAppBackground {
        if (recording) finishCapture()
    }

    LaunchedEffect(grid, sensitivity, minNote, targetBpm) {
        if (analysis != null) recompute()
    }

    val currentOutcome = outcome
    val previewMelody = when (currentOutcome) {
        is HumTranscriptionOutcome.Success -> currentOutcome.melody
        is HumTranscriptionOutcome.Unreliable -> if (showUnreliableCandidate) currentOutcome.candidate else null
        else -> null
    }
    val uncertainSet = when (currentOutcome) {
        is HumTranscriptionOutcome.Success -> currentOutcome.uncertainNoteIndices
        is HumTranscriptionOutcome.Unreliable -> currentOutcome.uncertainNoteIndices
        else -> emptySet()
    }
    val detectedKey = when (currentOutcome) {
        is HumTranscriptionOutcome.Success -> currentOutcome.detectedKey
        is HumTranscriptionOutcome.Unreliable -> currentOutcome.detectedKey
        else -> null
    }
    val estimatedBpm = when (currentOutcome) {
        is HumTranscriptionOutcome.Success -> currentOutcome.estimatedBpm
        is HumTranscriptionOutcome.Unreliable -> currentOutcome.estimatedBpm
        else -> null
    }

    AlertDialog(
        onDismissRequest = {
            stopAll()
            onDismiss()
        },
        title = { Text(tr("Fredonner une mélodie", "Hum a melody")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    color = palette.muted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )

                if (recording) {
                    val live = liveReading
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.sageContainer)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = live?.midi?.let { humLiveNoteLabel(it) } ?: "—",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onSageContainer,
                        )
                        Text(
                            text = "${elapsedSec}s / ${HUM_MAX_SECONDS}s",
                            fontSize = 14.sp,
                            color = palette.onSageContainer,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { live?.level ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = palette.sage,
                    )
                }

                Button(
                    enabled = !analyzing,
                    onClick = { if (recording) finishCapture() else startCapture() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (recording) palette.warnRed else palette.sage,
                        contentColor = palette.onSage,
                    ),
                ) {
                    Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        when {
                            recording -> tr("Arrêter et transcrire", "Stop and transcribe")
                            outcome != null -> tr("Nouvelle prise", "Record again")
                            else -> tr("Capturer", "Record")
                        },
                    )
                }

                if (analyzing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.sage)
                }

                if (currentOutcome is HumTranscriptionOutcome.Unreliable && currentOutcome.candidate != null && !showUnreliableCandidate) {
                    OutlinedButton(
                        onClick = { showUnreliableCandidate = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.warnAmber),
                    ) { Text(tr("Afficher quand même", "Show anyway"), color = palette.warnAmber) }
                }

                if (analysis != null) {
                    HorizontalDivider(color = palette.divider)
                    Text(tr("Affiner sans rechanter", "Refine without re-singing"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                    Text(trf("Tempo : {0} BPM", "Tempo: {0} BPM", targetBpm), fontSize = 12.sp, color = palette.muted)
                    Slider(
                        value = targetBpm.toFloat(),
                        onValueChange = { targetBpm = it.roundToInt() },
                        valueRange = 30f..240f,
                    )

                    val gridScroll = rememberScrollState()
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(gridScroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HumGrid.entries.forEach { g ->
                            FilterChip(
                                selected = grid == g,
                                onClick = { grid = g },
                                label = { Text(g.label) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    val sensScroll = rememberScrollState()
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(sensScroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            HumSensitivity.STRICT to tr("Stricte", "Strict"),
                            HumSensitivity.NORMAL to tr("Normale", "Normal"),
                            HumSensitivity.TOLERANT to tr("Tolérante", "Tolerant"),
                        ).forEach { (s, lbl) ->
                            FilterChip(
                                selected = sensitivity == s,
                                onClick = { sensitivity = s },
                                label = { Text(lbl) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                        HumMinNote.entries.forEach { mn ->
                            FilterChip(
                                selected = minNote == mn,
                                onClick = { minNote = mn },
                                label = { Text(mn.label) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    if ((detectedKey != null && detectedKey != activeKey) || (estimatedBpm != null && estimatedBpm != targetBpm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            if (detectedKey != null && detectedKey != activeKey) {
                                OutlinedButton(
                                    onClick = { activeKey = detectedKey },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    border = BorderStroke(1.dp, palette.amberAccent),
                                ) { Text(trf("Tonalité : {0}", "Key: {0}", formatKeyDisplay(detectedKey)), fontSize = 11.sp) }
                            }
                            if (estimatedBpm != null && estimatedBpm != targetBpm) {
                                OutlinedButton(
                                    onClick = { targetBpm = estimatedBpm },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    border = BorderStroke(1.dp, palette.amberAccent),
                                ) { Text(trf("Tempo : {0}", "Tempo: {0}", estimatedBpm), fontSize = 11.sp) }
                            }
                        }
                    }
                }

                if (previewMelody != null) {
                    val shown = remember(previewMelody, state.instrument) {
                        previewMelodyForDisplay(previewMelody, state.instrument)
                    }
                    val notes = shown.measures.flatMap { it.events }.filterIsInstance<Note>()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceVariant)
                            .border(1.dp, palette.borderStrong, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            trf("{0} note(s) · {1} mesure(s)", "{0} note(s) · {1} bar(s)", notes.size, shown.measures.size),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                        )
                        val summaryLine = notes.take(20).mapIndexed { idx, n ->
                            val lbl = pitchShortStepLabel(n.pitch)
                            if (idx in uncertainSet) "$lbl?" else lbl
                        }.joinToString("  ")
                        Text(summaryLine, fontSize = 14.sp, color = palette.ink)
                        if (uncertainSet.isNotEmpty()) {
                            Text(
                                trf("{0} note(s) marquée(s) ? sont à vérifier.", "{0} note(s) marked ? should be checked.", uncertainSet.size),
                                fontSize = 11.sp,
                                color = palette.warnAmber,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (previewing) {
                                    player.stop()
                                    previewing = false
                                } else {
                                    previewing = true
                                    player.playMelody(
                                        melody = previewMelody,
                                        bpm = targetBpm,
                                        onEventPlaying = { _, _ -> },
                                        onFinished = { previewing = false },
                                        timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                        referenceA4Hz = state.tunerReferenceA4Hz,
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.sage),
                        ) {
                            Icon(if (previewing) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (previewing) tr("Arrêter", "Stop") else tr("Partition", "Score"), fontSize = 12.sp)
                        }
                        if (rawSamples != null && rawSamples!!.size >= MIN_HUM_SAMPLES) {
                            OutlinedButton(
                                onClick = {
                                    if (playingRawVoice) {
                                        player.stop()
                                        playingRawVoice = false
                                    } else {
                                        val samples = rawSamples ?: return@OutlinedButton
                                        val peak = samples.maxOfOrNull { if (it.isFinite()) kotlin.math.abs(it) else 0f }?.coerceAtLeast(0.001f) ?: 1f
                                        val norm = (0.78f / peak).coerceAtMost(8f)
                                        val pcm16 = ShortArray(samples.size) { i ->
                                            val v = (if (samples[i].isFinite()) samples[i] else 0f) * norm
                                            (v.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                                        }
                                        previewing = false
                                        playingRawVoice = true
                                        player.playPcm16(pcm16, sampleRate = HUM_SAMPLE_RATE) {
                                            playingRawVoice = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, palette.borderStrong),
                            ) {
                                Icon(if (playingRawVoice) Icons.Default.Stop else Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (playingRawVoice) tr("Arrêter", "Stop") else tr("Ma voix", "My voice"), fontSize = 12.sp)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                stopAll()
                                onReplaceMelody(previewMelody, targetBpm, detectedKey)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                        ) { Text(tr("Remplacer", "Replace"), fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                stopAll()
                                onAppendMelody(previewMelody, targetBpm)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.sage),
                        ) { Text(tr("Ajouter", "Append"), fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                stopAll()
                                onCreateNewFromMelody(previewMelody, targetBpm, detectedKey)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, palette.borderStrong),
                        ) { Text(tr("Nouvelle", "New"), fontSize = 12.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    stopAll()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Fermer", "Close")) }
        },
    )
}
