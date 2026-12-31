package fr.fredonne.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PlaybackCursorState
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.PracticeStepKind
import fr.fredonne.core.music.formatPlaybackTime
import fr.fredonne.core.music.playbackCursorAt
import fr.fredonne.core.music.playbackDurationMs
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

private const val ZOOM_MIN = 75
private const val ZOOM_MAX = 200
private const val ZOOM_STEP = 25
private val TargetHeight = 52.dp

/**
 * Navigation de liste de concert connectée au pupitre.
 */
internal data class PupitreSetlistNav(
    val setlistName: String,
    val positionIndex: Int,
    val totalCount: Int,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)

/**
 * Lecture plein écran pour jouer en répétition ou en concert : palette nocturne WCAG AA,
 * tourne-page tactile + pédale Bluetooth HID + boutons explicites `Page −` / `Page +`,
 * défilement automatique continu facultatif, accompagnement et accès direct accordeur / Joue avec moi.
 */
@Composable
internal fun PupitreScreen(
    state: EditorState,
    isPlaying: Boolean,
    playingPosition: Pair<Int, Int>?,
    playbackEventTick: Int,
    subtitle: String,
    nightMode: Boolean,
    onToggleNightMode: () -> Unit,
    withAccompaniment: Boolean,
    onToggleAccompaniment: () -> Unit,
    autoScrollSpeed: Int,
    onCycleAutoScroll: () -> Unit,
    saveStatus: SaveStatus,
    onRetrySave: () -> Unit,
    onTogglePlay: () -> Unit,
    onUpdateState: (EditorState) -> Unit,
    onPageTurn: (PageTurnDirection) -> Unit,
    onOpenTuner: () -> Unit,
    onOpenPlayAlong: () -> Unit,
    setlistNav: PupitreSetlistNav? = null,
    pedalStatusText: String? = null,
    onDismiss: () -> Unit,
    staff: @Composable (Modifier, Float) -> Unit,
) {
    val basePalette = LocalFredonnePalette.current
    val activePalette = if (nightMode) FredonnePalette.nocturnal() else basePalette
    val activeColorScheme = if (nightMode) FredonneNocturnalColorScheme else MaterialTheme.colorScheme
    KeepScreenOn()
    SystemBarsAppearance(darkBackground = nightMode || basePalette.dark)

    val defaultZoom = if (isLargeScreen()) 125 else 100
    var zoomPercent by rememberSaveable { mutableIntStateOf(defaultZoom) }
    var controlsExpanded by rememberSaveable { mutableStateOf(true) }
    val lastMeasure = (state.melody.measures.size - 1).coerceAtLeast(0)
    val fontScale = LocalDensity.current.fontScale

    val loop = state.activeLoop
    val rangeStart = loop?.startMeasure ?: 0
    val rangeEnd = loop?.endMeasure ?: lastMeasure
    val bpm = state.effectivePlaybackBpm
    val displayedMelody = remember(state.melody, state.instrument, state.concertPitchView) {
        state.displayedMelody
    }
    val cursor = remember(playingPosition, state.melody, bpm, rangeStart, rangeEnd) {
        playingPosition?.let { (m, e) ->
            state.melody.playbackCursorAt(m, e, bpm, rangeStart, rangeEnd)
        }
    }
    val totalDurationMs = remember(state.melody, bpm, rangeStart, rangeEnd) {
        state.melody.playbackDurationMs(bpm, rangeStart, rangeEnd)
    }

    var withinEventMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying, playingPosition, playbackEventTick, cursor?.eventDurationMs) {
        withinEventMs = 0L
        val dur = cursor?.eventDurationMs ?: return@LaunchedEffect
        if (!isPlaying || dur <= 0L) return@LaunchedEffect
        val mark = TimeSource.Monotonic.markNow()
        while (true) {
            val elapsed = mark.elapsedNow().inWholeMilliseconds
            withinEventMs = elapsed.coerceIn(0L, dur)
            if (elapsed >= dur) break
            delay(48L)
        }
    }

    CompositionLocalProvider(LocalFredonnePalette provides activePalette) {
        MaterialTheme(colorScheme = activeColorScheme, typography = FredonneTypography) {
            val palette = LocalFredonnePalette.current
            Surface(modifier = Modifier.fillMaxSize(), color = palette.paper) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    val isNarrowOrLargeFont = maxWidth < 460.dp || fontScale >= 1.5f
                    val isShortScreen = maxHeight < 500.dp
                    val controlsMaxHeight = maxHeight * if (isShortScreen) 0.50f else 0.42f

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Barre supérieure du pupitre
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.paperTint)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.title.ifBlank { tr("Sans titre", "Untitled") },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.semantics { heading() },
                                    )
                                    if (!isShortScreen || fontScale < 1.5f) {
                                        Text(
                                            text = subtitle,
                                            fontSize = 12.sp,
                                            color = palette.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!isNarrowOrLargeFont) {
                                        PupitreSaveBadge(status = saveStatus, onRetrySave = onRetrySave)
                                    }
                                }
                                if (!isNarrowOrLargeFont) {
                                    PupitreBeatIndicator(
                                        state = state,
                                        isPlaying = isPlaying,
                                        cursor = cursor,
                                        playbackEventTick = playbackEventTick,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { controlsExpanded = !controlsExpanded },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .widthIn(min = 48.dp)
                                        .semantics {
                                            contentDescription = if (controlsExpanded) {
                                                tr("Masquer les commandes", "Hide controls")
                                            } else {
                                                tr("Afficher les commandes", "Show controls")
                                            }
                                        },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    border = BorderStroke(1.dp, palette.borderStrong),
                                ) {
                                    Icon(
                                        imageVector = if (controlsExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                        contentDescription = null,
                                        tint = palette.ink,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, palette.borderStrong),
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = if (isNarrowOrLargeFont) tr("Fermer", "Close") else null,
                                        tint = palette.ink,
                                    )
                                    if (!isNarrowOrLargeFont) {
                                        Text(tr("Fermer", "Close"), color = palette.ink, maxLines = 1)
                                    }
                                }
                            }

                            if (isNarrowOrLargeFont) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        PupitreSaveBadge(status = saveStatus, onRetrySave = onRetrySave)
                                    }
                                    PupitreBeatIndicator(
                                        state = state,
                                        isPlaying = isPlaying,
                                        cursor = cursor,
                                        playbackEventTick = playbackEventTick,
                                    )
                                }
                            }

                            if (setlistNav != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = setlistNav.onPrevious,
                                        enabled = setlistNav.positionIndex > 0,
                                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        border = BorderStroke(1.dp, palette.borderStrong),
                                    ) {
                                        Icon(Icons.Default.ChevronLeft, contentDescription = tr("Morceau précédent", "Previous piece"))
                                    }
                                    Text(
                                        text = "${setlistNav.setlistName} · ${setlistNav.positionIndex + 1}/${setlistNav.totalCount}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = setlistNav.onNext,
                                        enabled = setlistNav.positionIndex + 1 < setlistNav.totalCount,
                                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        border = BorderStroke(1.dp, palette.borderStrong),
                                    ) {
                                        Icon(Icons.Default.ChevronRight, contentDescription = tr("Morceau suivant", "Next piece"))
                                    }
                                }
                            }
                        }

                        PupitrePlaybackStrip(
                            state = state,
                            displayedNote = cursor?.let { c ->
                                displayedMelody.measures.getOrNull(c.measureIndex)
                                    ?.events?.getOrNull(c.eventIndex) as? Note
                            },
                            isPlaying = isPlaying,
                            cursor = cursor,
                            withinEventMs = withinEventMs,
                            totalDurationMs = totalDurationMs,
                            compact = isNarrowOrLargeFont,
                        )

                        if (!pedalStatusText.isNullOrBlank()) {
                            Text(
                                text = pedalStatusText,
                                fontSize = 12.sp,
                                color = palette.scaleHint,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.scaleHintContainer)
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }

                        // Portée avec zones tactiles discrètes gauche/droite (tourne-page style forScore)
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            staff(Modifier.fillMaxSize(), zoomPercent / 100f)
                        }

                        HorizontalDivider(color = palette.divider)

                        // Commandes explicites repliables manuellement (jamais d'auto-masquage temporisé).
                        AnimatedVisibility(
                            visible = controlsExpanded,
                            enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.paperTint)
                                    .heightIn(max = controlsMaxHeight)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ControlRow(palette.paperTint) {
                                    Button(
                                        onClick = onTogglePlay,
                                        enabled = isPlaying || state.playbackMelody.measures.any { it.events.isNotEmpty() },
                                        modifier = Modifier.heightIn(min = TargetHeight).widthIn(min = 124.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.sage,
                                            contentColor = palette.onSage,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                        )
                                        Text(
                                            if (isPlaying) tr("Arrêter", "Stop") else tr("Lire", "Play"),
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    PupitreAction(
                                        label = tr("Page −", "Page −"),
                                        description = tr("Page précédente", "Previous page"),
                                        enabled = true,
                                    ) { onPageTurn(PageTurnDirection.PREVIOUS) }
                                    PupitreAction(
                                        label = tr("Page +", "Page +"),
                                        description = tr("Page suivante", "Next page"),
                                        enabled = true,
                                    ) { onPageTurn(PageTurnDirection.NEXT) }
                                    PupitreToggle(
                                        label = if (nightMode) tr("Jour", "Day") else tr("Nocturne", "Night"),
                                        selected = nightMode,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (nightMode) Icons.Default.WbSunny else Icons.Default.NightlightRound,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = onToggleNightMode,
                                    )
                                    PupitreAction(
                                        label = "A−",
                                        description = tr("Réduire la portée", "Zoom out the staff"),
                                        enabled = zoomPercent > ZOOM_MIN,
                                    ) { zoomPercent = (zoomPercent - ZOOM_STEP).coerceAtLeast(ZOOM_MIN) }
                                    PupitreAction(
                                        label = "A+",
                                        description = trf("Agrandir la portée ({0} %)", "Zoom in the staff ({0}%)", zoomPercent),
                                        enabled = zoomPercent < ZOOM_MAX,
                                    ) { zoomPercent = (zoomPercent + ZOOM_STEP).coerceAtMost(ZOOM_MAX) }
                                }

                                ControlRow(palette.paperTint) {
                                    PupitreToggle(tr("Boucle", "Loop"), state.loopEnabled) {
                                        onUpdateState(state.toggleLoop())
                                    }
                                    PupitreToggle(tr("Métronome", "Metronome"), state.metronomeDuringPlayback) {
                                        onUpdateState(state.toggleMetronomeDuringPlayback())
                                    }
                                    PupitreToggle(tr("Décompte", "Count-in"), state.countInBeforePlayback) {
                                        onUpdateState(state.toggleCountIn())
                                    }
                                    PupitreToggle(tr("Accompagnement", "Accompaniment"), withAccompaniment) {
                                        onToggleAccompaniment()
                                    }
                                    if (state.isTransposingInstrument) {
                                        PupitreToggle(
                                            label = if (state.concertPitchView) tr("Sons réels", "Concert") else tr("Écrit", "Written"),
                                            selected = state.concertPitchView,
                                        ) { onUpdateState(state.toggleConcertPitchView()) }
                                    }
                                    PupitreToggle(
                                        label = if (autoScrollSpeed == 0) {
                                            tr("Défil. auto", "Auto-scroll")
                                        } else {
                                            trf("Défil. {0}×", "Scroll {0}×", autoScrollSpeed)
                                        },
                                        selected = autoScrollSpeed > 0,
                                        onClick = onCycleAutoScroll,
                                    )
                                }

                                ControlRow(palette.paperTint) {
                                    Text("${state.tempoBpm} BPM", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                                    PupitreAction("−5", tr("Réduire le tempo de 5 BPM", "Decrease tempo by 5 BPM"), state.tempoBpm > 30) {
                                        onUpdateState(state.setTempo((state.tempoBpm - 5).coerceAtLeast(30)))
                                    }
                                    PupitreAction("+5", tr("Augmenter le tempo de 5 BPM", "Increase tempo by 5 BPM"), state.tempoBpm < 240) {
                                        onUpdateState(state.setTempo((state.tempoBpm + 5).coerceAtMost(240)))
                                    }
                                    PracticeLoop.PRESET_SPEEDS.forEach { speed ->
                                        PupitreToggle("${speed}×", state.playbackSpeed == speed) {
                                            onUpdateState(state.setPlaybackSpeed(speed))
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onOpenTuner,
                                        modifier = Modifier.heightIn(min = TargetHeight),
                                        border = BorderStroke(1.dp, palette.borderStrong),
                                    ) {
                                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.ink)
                                        Text(tr("Accordeur", "Tuner"), color = palette.ink, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenPlayAlong,
                                        modifier = Modifier.heightIn(min = TargetHeight),
                                        border = BorderStroke(1.dp, palette.borderStrong),
                                    ) {
                                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.ink)
                                        Text(tr("Joue avec moi", "Play along"), color = palette.ink, maxLines = 1)
                                    }
                                }

                                val activePlan = state.activePracticePlan
                                if (activePlan != null && !activePlan.isEmpty) {
                                    val stepIdx = state.activePracticeStepIndex.coerceIn(0, activePlan.steps.lastIndex)
                                    val step = activePlan.steps[stepIdx]
                                    val haptic = LocalHapticFeedback.current
                                    val pct = (step.speedFactor * 100).toInt()
                                    val rangeLabel = if (step.startMeasure == step.endMeasure) {
                                        "M.${step.startMeasure + 1}"
                                    } else {
                                        "M.${step.startMeasure + 1}–${step.endMeasure + 1}"
                                    }
                                    val kindLabel = when (step.kind) {
                                        PracticeStepKind.SLOW_ISOLATED -> tr("Passage lent", "Slow pass")
                                        PracticeStepKind.INTERLEAVED_RETURN -> tr("Retour entrelacé", "Interleaved return")
                                        PracticeStepKind.TEMPO_STEP -> tr("Palier tempo", "Tempo step")
                                        PracticeStepKind.CONTEXT_RUN -> tr("En contexte", "In context")
                                    }
                                    val sectionTitle = if (activePlan.isInterleaved) {
                                        tr("SÉANCE ENTRELACÉE", "INTERLEAVED SESSION")
                                    } else {
                                        tr("RAMPE DE TEMPO", "TEMPO RAMP")
                                    }
                                    HorizontalDivider(thickness = 1.dp, color = palette.border)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .semantics { liveRegion = LiveRegionMode.Polite },
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            sectionTitle,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 0.08.em,
                                            color = palette.muted,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "${stepIdx + 1}/${activePlan.steps.size} · $rangeLabel · $pct % · ${step.toLoop().effectiveBpm(state.tempoBpm)} BPM",
                                                fontSize = 13.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = palette.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                kindLabel,
                                                fontSize = 13.sp,
                                                color = palette.muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        ControlRow(palette.paperTint) {
                                            OutlinedButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onUpdateState(state.stepPracticePlan(-1))
                                                },
                                                enabled = stepIdx > 0,
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier.heightIn(min = TargetHeight),
                                                border = BorderStroke(1.dp, palette.borderStrong),
                                            ) { Text(tr("Précédent", "Previous"), color = palette.ink, maxLines = 1) }
                                            Button(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (stepIdx < activePlan.steps.lastIndex) {
                                                        onUpdateState(state.stepPracticePlan(1))
                                                    } else {
                                                        onUpdateState(state.clearPracticePlan())
                                                    }
                                                },
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier.heightIn(min = TargetHeight),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = palette.sage,
                                                    contentColor = palette.onSage,
                                                ),
                                            ) {
                                                Text(
                                                    if (stepIdx < activePlan.steps.lastIndex) tr("Suivant", "Next") else tr("Terminer", "Finish"),
                                                    maxLines = 1,
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onUpdateState(state.clearPracticePlan())
                                                },
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier.heightIn(min = TargetHeight),
                                                border = BorderStroke(1.dp, palette.borderStrong),
                                            ) { Text(tr("Arrêter", "Stop"), color = palette.muted, maxLines = 1) }
                                        }
                                    }
                                }

                                if (state.loopEnabled) {
                                    ControlRow(palette.paperTint) {
                                        Text(
                                            trf(
                                                "Mesures {0} à {1}",
                                                "Measures {0} to {1}",
                                                state.loopStartMeasure + 1,
                                                state.loopEndMeasure + 1,
                                            ),
                                            fontSize = 14.sp,
                                            color = palette.muted,
                                        )
                                        PupitreAction(
                                            tr("Début −", "Start −"),
                                            tr("Reculer le début de la boucle", "Move the loop start back"),
                                            state.loopStartMeasure > 0,
                                        ) { onUpdateState(state.setLoopRange(state.loopStartMeasure - 1, state.loopEndMeasure)) }
                                        PupitreAction(
                                            tr("Début +", "Start +"),
                                            tr("Avancer le début de la boucle", "Move the loop start forward"),
                                            state.loopStartMeasure < state.loopEndMeasure,
                                        ) { onUpdateState(state.setLoopRange(state.loopStartMeasure + 1, state.loopEndMeasure)) }
                                        PupitreAction(
                                            tr("Fin −", "End −"),
                                            tr("Reculer la fin de la boucle", "Move the loop end back"),
                                            state.loopEndMeasure > state.loopStartMeasure,
                                        ) { onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure - 1)) }
                                        PupitreAction(
                                            tr("Fin +", "End +"),
                                            tr("Avancer la fin de la boucle", "Move the loop end forward"),
                                            state.loopEndMeasure < lastMeasure,
                                        ) { onUpdateState(state.setLoopRange(state.loopStartMeasure, state.loopEndMeasure + 1)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlRow(backgroundColor: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadeEdge(scroll, backgroundColor)
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun PupitreSaveBadge(
    status: SaveStatus,
    onRetrySave: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val (label, color) = when (status) {
        SaveStatus.DRAFT -> tr("Brouillon local", "Local draft") to palette.muted
        SaveStatus.SAVING -> tr("Enregistrement…", "Saving…") to palette.muted
        SaveStatus.SAVED -> tr("Enregistré", "Saved") to palette.sage
        SaveStatus.ERROR -> tr("Échec · Réessayer", "Failed · Retry") to palette.warnRed
    }
    if (status == SaveStatus.ERROR) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onRetrySave)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    } else {
        Text(text = label, fontSize = 12.sp, color = color)
    }
}

@Composable
private fun PupitrePlaybackStrip(
    state: EditorState,
    displayedNote: Note?,
    isPlaying: Boolean,
    cursor: PlaybackCursorState?,
    withinEventMs: Long,
    totalDurationMs: Long,
    compact: Boolean,
) {
    val palette = LocalFredonnePalette.current
    val progress = cursor?.progressAt(withinEventMs) ?: 0f
    val elapsed = cursor?.elapsedAt(withinEventMs) ?: 0L
    val measureLabel = if (cursor != null) {
        trf("Mes. {0}/{1}", "Bar {0}/{1}", cursor.measureNumber, cursor.totalMeasures)
    } else {
        trf("{0} mes.", "{0} bars", state.melody.measures.size)
    }
    val beatLabel = if (cursor != null) {
        trf("Temps {0}/{1}", "Beat {0}/{1}", cursor.beatIndex + 1, cursor.pulsesInMeasure)
    } else {
        tr("Prêt", "Ready")
    }
    val noteLabel = when {
        !isPlaying -> ""
        displayedNote != null -> humLiveNoteLabel(displayedNote.pitch.midi)
        cursor != null -> tr("Silence", "Rest")
        else -> ""
    }
    val timeText = "${formatPlaybackTime(elapsed)} / ${formatPlaybackTime(totalDurationMs)}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.paperTint)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(measureLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                Text(beatLabel, fontSize = 12.sp, color = palette.muted)
                if (noteLabel.isNotEmpty()) {
                    Text(
                        text = noteLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.cursorTeal,
                    )
                }
            }
            if (!compact) {
                Text(timeText, fontSize = 12.sp, color = palette.muted)
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .semantics {
                    contentDescription = tr("Progression de la lecture", "Playback progress")
                },
            color = palette.cursorTeal,
            trackColor = palette.border,
        )
    }
}

@Composable
private fun PupitreBeatIndicator(
    state: EditorState,
    isPlaying: Boolean,
    cursor: PlaybackCursorState?,
    playbackEventTick: Int,
) {
    val palette = LocalFredonnePalette.current
    val time = state.melody.time
    val pulses = (if (time.isCompound()) time.beats / 3 else time.beats).coerceAtLeast(1)
    val bpm = state.effectivePlaybackBpm
    var activeBeat by remember { mutableIntStateOf(-1) }

    LaunchedEffect(isPlaying, playbackEventTick, cursor?.beatIndex, pulses, bpm, time) {
        if (!isPlaying) {
            activeBeat = -1
            return@LaunchedEffect
        }
        val baseBeat = cursor?.beatIndex ?: 0
        val pulseMs = (measureDurationMs(time, bpm) / pulses).coerceAtLeast(120.0)
        // Un événement tombe parfois au milieu d'un temps : le prochain temps arrive après le reste de la pulsation.
        val offsetMs = (cursor?.beatOffsetMs ?: 0L).toDouble().coerceIn(0.0, pulseMs - 1.0)
        val start = TimeSource.Monotonic.markNow()
        activeBeat = baseBeat % pulses
        var step = 1L
        while (true) {
            val boundaryMs = (pulseMs - offsetMs) + (step - 1) * pulseMs
            val waitMs = (boundaryMs - start.elapsedNow().inWholeMilliseconds).toLong().coerceAtLeast(12L)
            delay(waitMs)
            activeBeat = ((baseBeat + step) % pulses).toInt()
            step++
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
                    .background(if (on) palette.sage else palette.borderStrong.copy(alpha = 0.35f)),
            )
        }
    }
}

@Composable
private fun PupitreToggle(
    label: String,
    selected: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val modifier = Modifier
        .heightIn(min = TargetHeight)
        .semantics { stateDescription = if (selected) tr("activé", "on") else tr("désactivé", "off") }
    if (selected) {
        Button(
            onClick = onClick,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Box(Modifier.size(6.dp))
            }
            Text(label, fontSize = 15.sp, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            border = BorderStroke(1.dp, palette.borderStrong),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Box(Modifier.size(6.dp))
            }
            Text(label, color = palette.ink, fontSize = 15.sp, maxLines = 1)
        }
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
            .widthIn(min = 48.dp)
            .semantics { contentDescription = description },
        border = BorderStroke(1.dp, if (enabled) palette.borderStrong else palette.border),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(label, color = if (enabled) palette.ink else palette.muted, fontSize = 15.sp, maxLines = 1) }
}
