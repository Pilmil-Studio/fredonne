package fr.fredonne.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.Articulation
import fr.fredonne.core.music.Clef
import fr.fredonne.core.music.DoubleAlterationOnHarp
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.HighRoughnessInterval
import fr.fredonne.core.music.Issue
import fr.fredonne.core.music.LeverChangeRequired
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.MeasureAccidentals
import fr.fredonne.core.music.MeasureTooLong
import fr.fredonne.core.music.MeasureTooShort
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.MusicTheory
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.OutOfRange
import fr.fredonne.core.music.OutOfScaleNote
import fr.fredonne.core.music.ParallelFifths
import fr.fredonne.core.music.ParallelOctaves
import fr.fredonne.core.music.PedalChangeRequired
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.StaffHeader
import fr.fredonne.core.music.StaffOutline
import fr.fredonne.core.music.StaffSymbol
import fr.fredonne.core.music.VoiceCrossing
import fr.fredonne.core.music.applyCapoToChordSymbol
import fr.fredonne.core.music.beamGroups
import fr.fredonne.core.music.beamStemUp
import fr.fredonne.core.music.flagCount
import fr.fredonne.core.music.layoutBeam
import fr.fredonne.core.music.staffMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private data class StaffMetrics(
    val spaceAbove: Float,
    val chordOffsetFromTop: Float,
    val lyricOffset: Float,
    val pedalOffset: Float,
    val textBottomOffset: Float,
    val warningOffset: Float,
    val spaceBelow: Float,
)

private data class MeasureLayout(
    val index: Int,
    val systemIndex: Int,
    val startX: Float,
    val endX: Float,
    val eventXs: List<Float>,
    val lowerEventXs: List<Float>? = null,
)

private data class SystemLayout(
    val systemIndex: Int,
    val measures: List<MeasureLayout>,
)

@Composable
internal fun StaffCanvas(
    state: EditorState,
    issues: List<Issue>,
    lowerIssues: List<Issue>,
    playingPosition: Pair<Int, Int>?,
    onSelectCursor: (Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    zoom: Float = 1f,
    editable: Boolean = true,
    showNoteNames: Boolean = false,
    onMoveNote: (EditorState) -> Unit = {},
    onPreviewPitch: (Pitch) -> Unit = {},
    onLongPressNote: ((voice: Int, measure: Int, eventIndex: Int) -> Unit)? = null,
    onPinchZoom: ((Float) -> Unit)? = null,
    pageTurnEvents: Flow<PageTurnDirection>? = null,
    pedalMode: PedalActionMode = PedalActionMode.PAGE_TURN,
    autoScrollSpeed: Int = 0,
    isPlaying: Boolean = false,
    readingMode: Boolean = false,
) {
    val palette = LocalFredonnePalette.current
    val melody = remember(state.melody, state.instrument, state.concertPitchView) { state.displayedMelody }
    val lowerMelody = remember(state.lowerVoice, state.instrument, state.concertPitchView) { state.displayedLowerVoice }
    val textMeasurer = rememberTextMeasurer()
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val staffFocusRequester = remember { FocusRequester() }
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val lineSpacingDp = (if (isLargeScreen()) 14.dp else 10.dp) * zoom
    val lineSpacing = with(density) { lineSpacingDp.toPx() }
    val staffScale = lineSpacingDp / 10.dp
    val clef = remember(melody, state.instrument) { Clef.resolveFor(melody, state.instrument) }
    val header = remember(clef, melody.key.fifths) { StaffHeader(clef, melody.key.fifths) }
    val lowerClef = remember(lowerMelody, state.instrument) {
        lowerMelody?.let { Clef.resolveForLowerVoice(it, state.instrument) }
    }
    val lowerHeader = remember(lowerClef, lowerMelody?.key?.fifths) {
        val f = lowerMelody?.key?.fifths
        if (lowerClef != null && f != null) StaffHeader(lowerClef, f) else null
    }
    val paths = remember(lineSpacing) {
        val scale = lineSpacing / 250f
        StaffSymbol.entries.associateWith { symbol ->
            val path = Path()
            symbol.draw(object : StaffOutline {
                override fun moveTo(x: Int, y: Int) = path.moveTo(x * scale, -y * scale)
                override fun lineTo(x: Int, y: Int) = path.lineTo(x * scale, -y * scale)
                override fun curveTo(a: Int, b: Int, c: Int, d: Int, x: Int, y: Int) =
                    path.cubicTo(a * scale, -b * scale, c * scale, -d * scale, x * scale, -y * scale)
                override fun closePath() = path.close()
            })
            path
        }
    }

    val glyphBoldStyle = remember(density, lineSpacing, palette.ink) {
        TextStyle(
            color = palette.ink,
            fontSize = with(density) { (lineSpacing * 2.5f).toSp() },
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
        )
    }
    val breathStyle = remember(density, lineSpacing, palette.sage) {
        TextStyle(
            color = palette.sage,
            fontSize = with(density) { (lineSpacing * 2.1f).toSp() },
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
        )
    }
    val chordStyle = remember(lineSpacingDp, palette.sage) {
        TextStyle(
            color = palette.sage,
            fontSize = (lineSpacingDp.value * 1.15f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
    val dynamicStyle = remember(lineSpacingDp, palette.ink) {
        TextStyle(
            color = palette.ink,
            fontSize = (lineSpacingDp.value * 1.15f).sp,
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Bold,
        )
    }
    val tupletStyle = remember(lineSpacingDp, palette.ink) {
        TextStyle(
            color = palette.ink,
            fontSize = (lineSpacingDp.value * 1.0f).sp,
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.SemiBold,
        )
    }
    val lyricStyle = remember(lineSpacingDp, palette.ink) {
        TextStyle(color = palette.ink, fontSize = (lineSpacingDp.value * 1.15f).sp, fontWeight = FontWeight.Medium)
    }
    val noteNameStyle = remember(lineSpacingDp, palette.muted) {
        TextStyle(color = palette.muted, fontSize = (lineSpacingDp.value * 0.9f).sp, fontWeight = FontWeight.Medium)
    }
    val pedalStyle = remember(lineSpacingDp, palette.warnAmber) {
        TextStyle(color = palette.warnAmber, fontSize = (lineSpacingDp.value * 1.05f).sp, fontWeight = FontWeight.Bold)
    }
    val numberStyle = remember(lineSpacingDp, palette.muted) {
        TextStyle(color = palette.muted, fontSize = (lineSpacingDp.value * 0.95f).sp, fontWeight = FontWeight.Normal)
    }
    val voltaStyle = remember(lineSpacingDp, palette.sage) {
        TextStyle(color = palette.sage, fontSize = (lineSpacingDp.value * 0.95f).sp, fontWeight = FontWeight.Bold)
    }

    val textCache = remember(textMeasurer, glyphBoldStyle, breathStyle, chordStyle, dynamicStyle, tupletStyle, lyricStyle, noteNameStyle, pedalStyle, numberStyle, voltaStyle) {
        HashMap<Pair<String, Int>, TextLayoutResult>()
    }
    fun cachedText(text: String, style: TextStyle, bucket: Int): TextLayoutResult {
        val key = text to bucket
        return textCache.getOrPut(key) {
            textMeasurer.measure(text = text, style = style, softWrap = false, maxLines = 1)
        }
    }

    val beatsLayout = remember(melody.time.beats, textCache) { cachedText("${melody.time.beats}", glyphBoldStyle, 1) }
    val unitLayout = remember(melody.time.unit, textCache) { cachedText("${melody.time.unit}", glyphBoldStyle, 1) }
    val breathLayout = remember(textCache) { cachedText("'", breathStyle, 2) }
    val rangeUpLayout = remember(textCache) { cachedText("↑", pedalStyle.copy(color = palette.warnRed), 10) }
    val rangeDownLayout = remember(textCache) { cachedText("↓", pedalStyle.copy(color = palette.warnRed), 11) }

    val timeWidth = maxOf(beatsLayout.size.width, unitLayout.size.width).toFloat()
    val staffStartX = lineSpacing * 0.8f
    val clefX = staffStartX + lineSpacing * 0.35f
    val timeX = clefX + maxOf(header.width, lowerHeader?.width ?: 0f) * lineSpacing
    val clefAreaPx = timeX + timeWidth + lineSpacing * 0.5f

    val numberHeight = remember(textCache) { cachedText("123", numberStyle, 3).size.height }
    val lyricLineH = remember(textCache) { cachedText("Ag", lyricStyle, 4).size.height }
    val chordLineH = remember(textCache) { cachedText("Dmaj7", chordStyle, 6).size.height }
    val pedalLineH = remember(textCache) { cachedText("Ag", pedalStyle, 5).size.height }

    val upperMetrics = remember(melody, clef, issues, lineSpacing, showNoteNames, numberHeight, lyricLineH, chordLineH, pedalLineH) {
        computeStaffMetrics(melody, clef, issues, lineSpacing, numberHeight, lyricLineH, chordLineH, pedalLineH, withNumbers = true, showNoteNames = showNoteNames)
    }
    val lowerMetrics = remember(lowerMelody, lowerClef, lowerIssues, lineSpacing, showNoteNames, numberHeight, lyricLineH, chordLineH, pedalLineH) {
        if (lowerMelody != null && lowerClef != null) {
            computeStaffMetrics(lowerMelody, lowerClef, lowerIssues, lineSpacing, numberHeight, lyricLineH, chordLineH, pedalLineH, withNumbers = false, showNoteNames = showNoteNames)
        } else null
    }
    val spaceAbove = upperMetrics.spaceAbove
    val upperBand = StaffBand(upperMetrics.spaceAbove, upperMetrics.spaceBelow)
    val systemHeightPx = systemHeight(lineSpacing, upperBand, lowerMetrics?.let { StaffBand(it.spaceAbove, it.spaceBelow) })
    val lowerOffsetPx = lowerBlockOffset(lineSpacing, upperBand)

    // Description accessible synthétique pour TalkBack / VoiceOver (règle Pilmil-Ergonomie)
    val staffDescription = remember(melody, lowerMelody, state.cursorMeasure, state.cursorEventIndex, issues.size, state.instrument, state.concertPitchView) {
        val noteCount = melody.measures.sumOf { m -> m.events.count { it is Note } }
        val activeNote = melody.measures.getOrNull(state.cursorMeasure)
            ?.events?.getOrNull((state.cursorEventIndex - 1).coerceAtLeast(0)) as? Note
        val notePart = activeNote?.let { pitchDisplayName(it.pitch) } ?: tr("aucune note sélectionnée", "no note selected")
        val modePart = if (state.isTransposingInstrument && !state.concertPitchView) {
            tr("notes écrites", "written pitch")
        } else {
            tr("sons réels", "concert pitch")
        }
        trf(
            "Partition {0} {1}/{2} ({3}), {4} mesures, {5} notes. Curseur mesure {6}, {7}. {8} alerte(s).",
            "Score {0} {1}/{2} ({3}), {4} bars, {5} notes. Cursor bar {6}, {7}. {8} alert(s).",
            formatKeyDisplay(melody.key),
            melody.time.beats,
            melody.time.unit,
            modePart,
            melody.measures.size,
            noteCount,
            state.cursorMeasure + 1,
            notePart,
            issues.size,
        )
    }

    var dragLoupeLabel by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val eventStepPx = with(density) { 42.dp.toPx() } * staffScale
        val measurePadPx = with(density) { 20.dp.toPx() } * staffScale
        val minMeasureWidthPx = with(density) { 112.dp.toPx() } * staffScale
        val rightMarginPx = with(density) { 16.dp.toPx() }

        val systemLayouts = remember(melody, lowerMelody, viewportWidthPx, clefAreaPx, eventStepPx, measurePadPx, minMeasureWidthPx, rightMarginPx, lyricStyle, textCache) {
            val usableLineWidth = (viewportWidthPx - clefAreaPx - rightMarginPx).coerceAtLeast(minMeasureWidthPx)

            data class RawMeasureSpec(
                val index: Int,
                val eventSteps: List<Float>,
                val ownWidth: Float,
                val lowerSteps: List<Float>?,
                val lowerOwnWidth: Float,
                val naturalWidth: Float,
            )

            fun stepsOf(staffMelody: Melody, mIdx: Int): Pair<List<Float>, Float> {
                val measure = staffMelody.measures.getOrNull(mIdx) ?: Measure(emptyList())
                val steps = measure.events.map { event ->
                    val note = event as? Note
                    val lyric = note?.lyric?.trim().orEmpty()
                    val lyricWidth = if (lyric.isEmpty()) 0f else cachedText(lyric, lyricStyle, 4).size.width.toFloat()
                    val chord = note?.chordSymbol?.trim()?.takeIf { it.isNotEmpty() }
                        ?.let { applyCapoToChordSymbol(it, state.capoFret) }.orEmpty()
                    val chordW = if (chord.isEmpty()) 0f else cachedText(chord, chordStyle, 6).size.width.toFloat()
                    maxOf(
                        eventStepPx * MusicTheory.gourlaySpacingFactor(event.length),
                        lineSpacing * 3.1f,
                        lyricWidth + lineSpacing * 0.6f,
                        chordW + lineSpacing * 0.6f,
                    )
                }
                return steps to maxOf(minMeasureWidthPx, steps.sum() + measurePadPx * 2f)
            }

            val specs = melody.measures.indices.map { mIdx ->
                val (steps, ownW) = stepsOf(melody, mIdx)
                val lower = lowerMelody?.let { stepsOf(it, mIdx) }
                RawMeasureSpec(mIdx, steps, ownW, lower?.first, lower?.second ?: ownW, commonMeasureWidth(ownW, lower?.second))
            }

            val rows = mutableListOf<MutableList<RawMeasureSpec>>()
            var currentRow = mutableListOf<RawMeasureSpec>()
            var currentRowWidth = 0f
            for (spec in specs) {
                if (currentRow.isNotEmpty() && currentRowWidth + spec.naturalWidth > usableLineWidth) {
                    rows += currentRow
                    currentRow = mutableListOf(spec)
                    currentRowWidth = spec.naturalWidth
                } else {
                    currentRow += spec
                    currentRowWidth += spec.naturalWidth
                }
            }
            if (currentRow.isNotEmpty()) rows += currentRow

            rows.mapIndexed { sysIdx, rowSpecs ->
                val rawSum = rowSpecs.sumOf { it.naturalWidth.toDouble() }.toFloat().coerceAtLeast(1f)
                val stretch = if (rowSpecs.size > 1 || rawSum > usableLineWidth * 0.75f) {
                    (usableLineWidth / rawSum).coerceIn(1f, 1.35f)
                } else {
                    1.0f
                }
                var x = clefAreaPx
                val layouts = rowSpecs.map { spec ->
                    val startX = x
                    val mWidth = spec.naturalWidth * stretch
                    val pad = measurePadPx * stretch
                    fun placeEvents(steps: List<Float>, ownWidth: Float): List<Float> {
                        val fill = spec.naturalWidth / ownWidth
                        var cursorOffset = startX + pad * fill
                        return steps.map { stepW ->
                            val scaledStep = stepW * stretch * fill
                            val cx = cursorOffset + scaledStep * 0.5f
                            cursorOffset += scaledStep
                            cx
                        }
                    }
                    val eventXs = placeEvents(spec.eventSteps, spec.ownWidth)
                    val lowerEventXs = spec.lowerSteps?.let { placeEvents(it, spec.lowerOwnWidth) }
                    val endX = startX + mWidth
                    x = endX
                    MeasureLayout(spec.index, sysIdx, startX, endX, eventXs, lowerEventXs)
                }
                SystemLayout(sysIdx, layouts)
            }
        }

        val canvasWidth = maxOf(viewportWidthPx, (systemLayouts.maxOfOrNull { it.measures.last().endX } ?: 0f) + rightMarginPx)
        val canvasWidthDp = with(density) { canvasWidth.toDp() }
        val systemsHeightPx = systemLayouts.size * systemHeightPx
        val bottomPadPx = lineSpacing * 0.6f
        val contentTopPx = ((viewportHeightPx - systemsHeightPx - bottomPadPx) * 0.35f).coerceAtLeast(0f)
        val totalCanvasHeightDp = with(density) { (contentTopPx + systemsHeightPx + bottomPadPx).toDp() }

        // Défilement automatique anticipé (lookahead) pendant la lecture ou saisie
        val activeMeasureIndex = playingPosition?.first ?: state.cursorMeasure
        val activeEventIndex = playingPosition?.second ?: state.cursorEventIndex
        LaunchedEffect(activeMeasureIndex, activeEventIndex, systemLayouts, viewportWidthPx) {
            val layout = systemLayouts.firstNotNullOfOrNull { row -> row.measures.firstOrNull { it.index == activeMeasureIndex } }
                ?: return@LaunchedEffect
            withFrameNanos { }
            val focusXs = if (playingPosition == null && lowerMelody != null && state.activeVoice == 1) {
                layout.lowerEventXs.orEmpty()
            } else {
                layout.eventXs
            }
            val focus = focusXs.getOrNull(activeEventIndex) ?: focusXs.lastOrNull() ?: layout.startX
            val left = horizontalScrollState.value
            val margin = minOf(viewportWidthPx / 4f, eventStepPx)
            if (layout.endX <= viewportWidthPx) {
                horizontalScrollState.scrollTo(0)
            } else if (focus < left + margin || focus > left + viewportWidthPx - margin) {
                horizontalScrollState.scrollTo((focus - viewportWidthPx / 2f).roundToInt().coerceAtLeast(0))
            }
        }
        LaunchedEffect(activeMeasureIndex, activeEventIndex, systemLayouts.size, systemHeightPx, viewportHeightPx) {
            val activeSystemIdx = systemLayouts.indexOfFirst { sys -> sys.measures.any { it.index == activeMeasureIndex } }
            if (activeSystemIdx >= 0) {
                withFrameNanos { }
                val sysTop = contentTopPx + activeSystemIdx * systemHeightPx
                val lookaheadBottom = if (playingPosition != null) sysTop + systemHeightPx * 1.45f else sysTop + systemHeightPx
                val viewTop = verticalScrollState.value
                val viewBottom = viewTop + viewportHeightPx.roundToInt()
                if (lookaheadBottom.roundToInt() > viewBottom) {
                    val target = (sysTop - viewportHeightPx * 0.18f).roundToInt().coerceIn(0, verticalScrollState.maxValue)
                    verticalScrollState.animateScrollTo(target)
                } else if (sysTop.roundToInt() < viewTop) {
                    verticalScrollState.animateScrollTo(sysTop.roundToInt().coerceAtLeast(0))
                }
            }
        }

        // Défilement continu automatique pour le jeu acoustique en mode pupitre
        LaunchedEffect(autoScrollSpeed, readingMode, isPlaying, verticalScrollState.maxValue) {
            if (readingMode && autoScrollSpeed > 0 && !isPlaying && verticalScrollState.maxValue > 0) {
                val pxPerTick = (autoScrollSpeed * systemHeightPx / 60f) * 0.06f
                var accum = 0f
                while (true) {
                    delay(60L)
                    accum += pxPerTick
                    val step = accum.toInt()
                    if (step >= 1) {
                        accum -= step
                        val next = (verticalScrollState.value + step).coerceAtMost(verticalScrollState.maxValue)
                        verticalScrollState.scrollTo(next)
                        if (next >= verticalScrollState.maxValue) break
                    }
                }
            }
        }

        // Tourne-page commandé par pédale Bluetooth ou boutons Page − / Page +
        val latestSystemCount by rememberUpdatedState(systemLayouts.size)
        val latestSystemHeightPx by rememberUpdatedState(systemHeightPx)
        val latestContentTopPx by rememberUpdatedState(contentTopPx)
        val latestViewportHeightPx by rememberUpdatedState(viewportHeightPx)
        val latestPedalMode by rememberUpdatedState(pedalMode)

        fun scrollPage(direction: PageTurnDirection) {
            val target = if (latestPedalMode == PedalActionMode.HALF_PAGE_TURN) {
                computeHalfPageTurnTargetPx(
                    currentScrollPx = verticalScrollState.value,
                    maxScrollPx = verticalScrollState.maxValue,
                    viewportHeightPx = latestViewportHeightPx,
                    direction = direction,
                )
            } else {
                computePageTurnTargetPx(
                    currentScrollPx = verticalScrollState.value,
                    maxScrollPx = verticalScrollState.maxValue,
                    viewportHeightPx = latestViewportHeightPx,
                    systemHeightPx = latestSystemHeightPx,
                    contentTopPx = latestContentTopPx,
                    systemCount = latestSystemCount,
                    direction = direction,
                )
            }
            if (target != verticalScrollState.value) {
                scrollScope.launch { verticalScrollState.animateScrollTo(target) }
            }
        }

        LaunchedEffect(readingMode) {
            if (readingMode) staffFocusRequester.requestFocus()
        }
        LaunchedEffect(pageTurnEvents) {
            pageTurnEvents?.collect(::scrollPage)
        }

        val currentState by rememberUpdatedState(state)
        val currentLayouts by rememberUpdatedState(systemLayouts)
        val currentOnMoveNote by rememberUpdatedState(onMoveNote)
        val currentOnPreviewPitch by rememberUpdatedState(onPreviewPitch)

        fun selectedNoteIndex(s: EditorState): Int? {
            val idx = s.cursorEventIndex - 1
            val shown = if (s.activeVoice == 1) s.displayedLowerVoice else s.displayedMelody
            val note = shown?.measures?.getOrNull(s.cursorMeasure)?.events?.getOrNull(idx)
            return if (note is Note) idx else null
        }

        fun selectedNoteCenter(s: EditorState): Offset? {
            val idx = selectedNoteIndex(s) ?: return null
            val onLower = s.activeVoice == 1 && lowerMelody != null && lowerClef != null
            val shown = if (onLower) s.displayedLowerVoice ?: return null else s.displayedMelody
            val activeClef = if (onLower) lowerClef!! else clef
            val activeMetrics = if (onLower) lowerMetrics!! else upperMetrics
            val note = shown.measures[s.cursorMeasure].events[idx] as Note
            val system = currentLayouts.firstOrNull { sys -> sys.measures.any { it.index == s.cursorMeasure } } ?: return null
            val mLayout = system.measures.first { it.index == s.cursorMeasure }
            val x = (if (onLower) mLayout.lowerEventXs else mLayout.eventXs)?.getOrNull(idx) ?: return null
            val sysTop = contentTopPx + system.systemIndex * systemHeightPx + if (onLower) lowerOffsetPx else 0f
            val bottomLineY = sysTop + activeMetrics.spaceAbove + 4 * lineSpacing
            return Offset(x, bottomLineY - (note.pitch.diatonic - activeClef.bottomLinePitch.diatonic) * lineSpacing / 2f)
        }

        fun moveSelectedByDegrees(degrees: Int): Boolean {
            val s = currentState
            val idx = selectedNoteIndex(s) ?: return false
            val moved = s.movePitchByDegrees(s.cursorMeasure, idx, degrees)
            if (moved === s) return false
            currentOnMoveNote(moved)
            val mList = if (moved.activeVoice == 1) moved.lowerVoice?.measures else moved.melody.measures
            (mList?.getOrNull(moved.cursorMeasure)?.events?.getOrNull(idx) as? Note)?.let { currentOnPreviewPitch(it.pitch) }
            return true
        }

        val selectedNoteActions = if (editable && selectedNoteIndex(state) != null) {
            listOf(
                CustomAccessibilityAction(tr("Monter d'un degré", "Up one step")) { moveSelectedByDegrees(1) },
                CustomAccessibilityAction(tr("Descendre d'un degré", "Down one step")) { moveSelectedByDegrees(-1) },
            )
        } else {
            emptyList()
        }

        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(staffFocusRequester)
                    .focusable()
                    .then(
                        if (onPinchZoom != null) {
                            Modifier.pointerInput(onPinchZoom) {
                                detectTransformGestures { _, _, gestureZoom, _ ->
                                    if (abs(gestureZoom - 1f) > 0.03f) {
                                        onPinchZoom(gestureZoom)
                                    }
                                }
                            }
                        } else Modifier,
                    )
                    .verticalScroll(verticalScrollState)
                    .horizontalScroll(horizontalScrollState),
            ) {
                Canvas(
                    modifier = Modifier
                        .width(canvasWidthDp)
                        .height(totalCanvasHeightDp)
                        .semantics {
                            contentDescription = staffDescription
                            customActions = selectedNoteActions
                        }
                        .then(
                            if (editable) Modifier.pointerInput(lineSpacing, systemHeightPx, contentTopPx, spaceAbove, clef, lowerClef) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val origin = currentState
                                    val center = selectedNoteCenter(origin) ?: return@awaitEachGesture
                                    val reach = lineSpacing * 1.4f
                                    if (abs(down.position.x - center.x) > reach || abs(down.position.y - center.y) > reach) {
                                        return@awaitEachGesture
                                    }
                                    val idx = selectedNoteIndex(origin) ?: return@awaitEachGesture
                                    val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                        ?: return@awaitEachGesture
                                    val stepPx = lineSpacing / 2f
                                    var applied = 0
                                    var travelled = slop.position.y - down.position.y
                                    fun follow() {
                                        val degrees = (-travelled / stepPx).roundToInt()
                                        if (degrees == applied) return
                                        val moved = if (degrees == 0) origin else origin.movePitchByDegrees(origin.cursorMeasure, idx, degrees)
                                        applied = degrees
                                        currentOnMoveNote(moved)
                                        val shownList = if (moved.activeVoice == 1) moved.displayedLowerVoice?.measures else moved.displayedMelody.measures
                                        val shownNote = shownList?.getOrNull(moved.cursorMeasure)?.events?.getOrNull(idx) as? Note
                                        if (shownNote != null) {
                                            dragLoupeLabel = pitchDisplayName(shownNote.pitch)
                                        }
                                        val rawList = if (moved.activeVoice == 1) moved.lowerVoice?.measures else moved.melody.measures
                                        (rawList?.getOrNull(moved.cursorMeasure)?.events?.getOrNull(idx) as? Note)
                                            ?.let { currentOnPreviewPitch(it.pitch) }
                                    }
                                    try {
                                        follow()
                                        verticalDrag(slop.id) { change ->
                                            travelled = change.position.y - down.position.y
                                            change.consume()
                                            follow()
                                        }
                                    } finally {
                                        dragLoupeLabel = null
                                    }
                                }
                            } else Modifier,
                        )
                        .then(
                            if (editable) Modifier.pointerInput(systemLayouts, melody, lowerMelody, systemHeightPx, contentTopPx, lowerOffsetPx, onLongPressNote) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        staffFocusRequester.requestFocus()
                                        val sysIdx = ((offset.y - contentTopPx) / systemHeightPx).toInt()
                                            .coerceIn(0, (systemLayouts.size - 1).coerceAtLeast(0))
                                        val system = systemLayouts.getOrNull(sysIdx)
                                        val tappedVoice = if (lowerMelody != null && offset.y - contentTopPx - sysIdx * systemHeightPx >= lowerOffsetPx) 1 else 0
                                        val clickedMeasure = system?.measures?.firstOrNull { offset.x in it.startX..it.endX }
                                            ?: system?.measures?.lastOrNull()
                                        if (clickedMeasure != null) {
                                            val events = if (tappedVoice == 1) clickedMeasure.lowerEventXs.orEmpty() else clickedMeasure.eventXs
                                            val targetEvent = if (events.isEmpty()) 0 else {
                                                val idx = events.indexOfFirst { offset.x < it }
                                                if (idx == -1) events.size else idx
                                            }
                                            onSelectCursor(tappedVoice, clickedMeasure.index, targetEvent)
                                        }
                                    },
                                    onLongPress = { offset ->
                                        if (onLongPressNote == null) return@detectTapGestures
                                        val sysIdx = ((offset.y - contentTopPx) / systemHeightPx).toInt()
                                            .coerceIn(0, (systemLayouts.size - 1).coerceAtLeast(0))
                                        val system = systemLayouts.getOrNull(sysIdx) ?: return@detectTapGestures
                                        val tappedVoice = if (lowerMelody != null && offset.y - contentTopPx - sysIdx * systemHeightPx >= lowerOffsetPx) 1 else 0
                                        val clickedMeasure = system.measures.firstOrNull { offset.x in it.startX..it.endX } ?: return@detectTapGestures
                                        val events = if (tappedVoice == 1) clickedMeasure.lowerEventXs.orEmpty() else clickedMeasure.eventXs
                                        if (events.isEmpty()) return@detectTapGestures
                                        val nearest = events.indices.minByOrNull { abs(events[it] - offset.x) } ?: return@detectTapGestures
                                        onSelectCursor(tappedVoice, clickedMeasure.index, nearest + 1)
                                        onLongPressNote(tappedVoice, clickedMeasure.index, nearest)
                                    },
                                )
                            } else Modifier.pointerInput(viewportWidthPx, latestPedalMode) {
                                // Zones tactiles tourne-page discrètes en mode pupitre (style forScore)
                                detectTapGestures { offset ->
                                    if (offset.x < size.width * 0.28f) {
                                        scrollPage(PageTurnDirection.PREVIOUS)
                                    } else if (offset.x > size.width * 0.72f) {
                                        scrollPage(PageTurnDirection.NEXT)
                                    }
                                }
                            },
                        ),
                ) {
                    val stepHalf = lineSpacing / 2f
                    val thinStroke = lineSpacing * 0.1f

                    fun drawStaff(
                        voice: Int,
                        staffMelody: Melody,
                        staffClef: Clef,
                        staffHeader: StaffHeader,
                        staffIssues: List<Issue>,
                        metrics: StaffMetrics,
                        system: SystemLayout,
                        sysTopOffset: Float,
                    ) {
                        val bottomLineDiatonic = staffClef.bottomLinePitch.diatonic
                        val activeStaff = if (lowerMelody == null) 0 else state.activeVoice
                        fun xsOf(l: MeasureLayout): List<Float> = if (voice == 0) l.eventXs else l.lowerEventXs.orEmpty()
                        val staffTop = sysTopOffset + metrics.spaceAbove
                        val bottomLineY = staffTop + 4 * lineSpacing
                        val systemEndX = system.measures.lastOrNull()?.endX ?: (size.width - staffStartX)

                        fun yForPitch(pitch: Pitch): Float = bottomLineY - (pitch.diatonic - bottomLineDiatonic) * stepHalf

                        for (line in 0..4) {
                            val y = staffTop + line * lineSpacing
                            drawLine(palette.ink.copy(alpha = 0.78f), Offset(staffStartX, y), Offset(systemEndX, y), thinStroke)
                        }
                        val barAccent = if (lowerMelody != null && activeStaff == voice) palette.sage else palette.sage.copy(alpha = 0.55f)
                        val barWidth = if (lowerMelody != null && activeStaff == voice) lineSpacing * 0.24f else lineSpacing * 0.13f
                        drawLine(barAccent, Offset(staffStartX, staffTop), Offset(staffStartX, bottomLineY), barWidth)
                        if (voice == 0 && state.capoFret > 0 && system.systemIndex == 0) {
                            val capoText = cachedText("CAPO ${state.capoFret}", numberStyle.copy(color = palette.sage, fontWeight = FontWeight.Bold), 15)
                            drawText(textLayoutResult = capoText, topLeft = Offset(staffStartX, sysTopOffset))
                        }

                        for (mark in staffHeader.symbols) {
                            translate(clefX + mark.x * lineSpacing, bottomLineY - mark.y * lineSpacing) {
                                drawPath(paths.getValue(mark.symbol), color = palette.ink)
                            }
                        }
                        if (system.systemIndex == 0) {
                            val timeCenterX = timeX + timeWidth / 2f
                            drawTextOnBaseline(beatsLayout, timeCenterX - beatsLayout.size.width / 2f, staffTop + lineSpacing * 1.95f)
                            drawTextOnBaseline(unitLayout, timeCenterX - unitLayout.size.width / 2f, staffTop + lineSpacing * 3.95f)
                        }

                        system.measures.forEach { layout ->
                            val measure = staffMelody.measures.getOrNull(layout.index) ?: return@forEach
                            val measureIssues = staffIssues.filter { it.measure == layout.index }
                            val hasLengthIssue = measureIssues.any { it is MeasureTooShort || it is MeasureTooLong }
                            val hasTwoVoiceIssue = voice == 0 && measureIssues.any {
                                it is ParallelFifths || it is ParallelOctaves || it is VoiceCrossing || it is HighRoughnessInterval
                            }

                            if (state.selectedMeasureRange?.contains(layout.index) == true) {
                                drawRect(
                                    color = palette.sage.copy(alpha = 0.10f),
                                    topLeft = Offset(layout.startX, staffTop - lineSpacing * 0.4f),
                                    size = Size(layout.endX - layout.startX, (bottomLineY - staffTop) + lineSpacing * 0.8f),
                                )
                            }

                            if ((hasLengthIssue || hasTwoVoiceIssue) && measure.events.isNotEmpty()) {
                                drawLine(
                                    color = palette.warnAmber.copy(alpha = 0.82f),
                                    start = Offset(layout.startX + lineSpacing * 0.2f, bottomLineY + metrics.warningOffset),
                                    end = Offset(layout.endX - lineSpacing * 0.2f, bottomLineY + metrics.warningOffset),
                                    strokeWidth = lineSpacing * 0.18f,
                                )
                            }

                            // Barres de reprise / double barre finale / barre simple
                            if (measure.repeatStart) {
                                drawLine(palette.ink, Offset(layout.startX + lineSpacing * 0.1f, staffTop), Offset(layout.startX + lineSpacing * 0.1f, bottomLineY), lineSpacing * 0.22f)
                                drawLine(palette.ink, Offset(layout.startX + lineSpacing * 0.42f, staffTop), Offset(layout.startX + lineSpacing * 0.42f, bottomLineY), thinStroke)
                                drawCircle(palette.ink, lineSpacing * 0.13f, Offset(layout.startX + lineSpacing * 0.72f, staffTop + lineSpacing * 1.5f))
                                drawCircle(palette.ink, lineSpacing * 0.13f, Offset(layout.startX + lineSpacing * 0.72f, staffTop + lineSpacing * 2.5f))
                            }
                            if (measure.repeatEnd) {
                                drawCircle(palette.ink, lineSpacing * 0.13f, Offset(layout.endX - lineSpacing * 0.72f, staffTop + lineSpacing * 1.5f))
                                drawCircle(palette.ink, lineSpacing * 0.13f, Offset(layout.endX - lineSpacing * 0.72f, staffTop + lineSpacing * 2.5f))
                                drawLine(palette.ink, Offset(layout.endX - lineSpacing * 0.42f, staffTop), Offset(layout.endX - lineSpacing * 0.42f, bottomLineY), thinStroke)
                                drawLine(palette.ink, Offset(layout.endX, staffTop), Offset(layout.endX, bottomLineY), lineSpacing * 0.22f)
                            } else if (layout.index == staffMelody.measures.lastIndex) {
                                drawLine(palette.ink, Offset(layout.endX - lineSpacing * 0.35f, staffTop), Offset(layout.endX - lineSpacing * 0.35f, bottomLineY), thinStroke)
                                drawLine(palette.ink, Offset(layout.endX, staffTop), Offset(layout.endX, bottomLineY), lineSpacing * 0.22f)
                            } else {
                                drawLine(palette.ink.copy(alpha = 0.7f), Offset(layout.endX, staffTop), Offset(layout.endX, bottomLineY), thinStroke)
                            }

                            if (voice == 0) {
                                drawTextOnBaseline(cachedText("${layout.index + 1}", numberStyle, 3), layout.startX + lineSpacing * 0.3f, sysTopOffset + numberHeight)
                                measure.metricModulation?.let { mod ->
                                    val modLayout = cachedText(mod.label(), voltaStyle, 14)
                                    drawText(textLayoutResult = modLayout, topLeft = Offset(layout.startX + lineSpacing * 2.2f, sysTopOffset + 1f))
                                }
                                measure.voltaEnding?.let { volta ->
                                    val vy = sysTopOffset + numberHeight * 0.5f
                                    drawLine(palette.sage, Offset(layout.startX + 2f, vy), Offset(layout.startX + 2f, vy + lineSpacing), thinStroke)
                                    drawLine(palette.sage, Offset(layout.startX + 2f, vy), Offset(layout.endX - 2f, vy), thinStroke)
                                    drawText(textLayoutResult = cachedText("$volta.", voltaStyle, 9), topLeft = Offset(layout.startX + lineSpacing * 0.4f, vy + 1f))
                                }
                            }

                            val beamedStems = mutableMapOf<Int, Pair<Boolean, Float>>()
                            val beamLayouts = staffMelody.beamGroups(layout.index).map { group ->
                                val notes = group.map { measure.events[it.eventIndex] as Note }
                                val stemUp = beamStemUp(notes.map { it.pitch.diatonic - bottomLineDiatonic - 4 })
                                val stemOffset = lineSpacing * (0.62f - 0.07f) * if (stemUp) 1f else -1f
                                val beam = layoutBeam(
                                    notes = group,
                                    stemXs = group.map { xsOf(layout)[it.eventIndex] + stemOffset },
                                    headYs = notes.map { -yForPitch(it.pitch) },
                                    stemUp = stemUp,
                                    spacing = lineSpacing,
                                    stemLength = lineSpacing * 2.75f,
                                    stemWidth = lineSpacing * 0.115f,
                                )
                                group.forEachIndexed { i, note -> beamedStems[note.eventIndex] = stemUp to -beam.stemEndYs[i] }
                                beam
                            }

                            val accidentals = MeasureAccidentals(staffMelody.key)
                            val eventXs = xsOf(layout)
                            measure.events.forEachIndexed { eIdx, event ->
                                val cx = eventXs[eIdx]
                                val isPlayingNow = voice == 0 && playingPosition == (layout.index to eIdx)
                                val outOfRangeIssue = measureIssues.filterIsInstance<OutOfRange>().firstOrNull { it.eventIndex == eIdx }
                                val isDoubleAlt = measureIssues.any { it is DoubleAlterationOnHarp && it.eventIndex == eIdx }
                                val isLeverChange = measureIssues.any { it is LeverChangeRequired && it.eventIndex == eIdx }
                                val pedalIssue = measureIssues.filterIsInstance<PedalChangeRequired>().firstOrNull { it.eventIndex == eIdx }
                                val isOutOfScale = measureIssues.any { it is OutOfScaleNote && it.eventIndex == eIdx }

                                when (event) {
                                    is Note -> {
                                        val cy = yForPitch(event.pitch)
                                        // Les notes hors gamme gardent leur couleur d'encre normale (jamais rouge !)
                                        val noteColor = when {
                                            isPlayingNow -> palette.cursorTeal
                                            outOfRangeIssue != null || isDoubleAlt -> palette.warnRed
                                            isLeverChange || pedalIssue != null -> palette.warnAmber
                                            else -> palette.ink
                                        }
                                        val d = event.pitch.diatonic
                                        val rx = lineSpacing * 0.60f
                                        val ry = lineSpacing * 0.42f
                                        val ledgerHalfW = rx * 1.55f
                                        val lowLineD = bottomLineDiatonic
                                        val highLineD = bottomLineDiatonic + 8
                                        if (d <= lowLineD - 2) {
                                            var ld = lowLineD - 2
                                            while (ld >= d) {
                                                val ly = bottomLineY - (ld - bottomLineDiatonic) * stepHalf
                                                drawLine(palette.ink, Offset(cx - ledgerHalfW, ly), Offset(cx + ledgerHalfW, ly), thinStroke)
                                                ld -= 2
                                            }
                                        } else if (d >= highLineD + 2) {
                                            var ld = highLineD + 2
                                            while (ld <= d) {
                                                val ly = bottomLineY - (ld - bottomLineDiatonic) * stepHalf
                                                drawLine(palette.ink, Offset(cx - ledgerHalfW, ly), Offset(cx + ledgerHalfW, ly), thinStroke)
                                                ld += 2
                                            }
                                        }

                                        accidentals.next(event.pitch)?.let { symbol ->
                                            val offset = if (symbol == StaffSymbol.DOUBLE_FLAT) 2.45f else 1.8f
                                            translate(cx - lineSpacing * offset, cy) {
                                                drawPath(paths.getValue(symbol), color = noteColor)
                                            }
                                        }

                                        val isWhole = event.written >= Durations.WHOLE
                                        val isHalf = event.written >= Durations.HALF && event.written < Durations.WHOLE
                                        rotate(degrees = if (isWhole) 0f else -16f, pivot = Offset(cx, cy)) {
                                            if (isWhole || isHalf) {
                                                drawOval(noteColor, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), style = Stroke(lineSpacing * 0.14f))
                                            } else {
                                                drawOval(noteColor, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))
                                            }
                                        }

                                        if (!isWhole) {
                                            val beamed = beamedStems[eIdx]
                                            val stemUp = beamed?.first ?: (d < bottomLineDiatonic + 4)
                                            val stemInset = lineSpacing * 0.08f
                                            val stemX = if (stemUp) cx + rx - stemInset else cx - rx + stemInset
                                            val stemEndY = beamed?.second ?: if (stemUp) cy - lineSpacing * 2.75f else cy + lineSpacing * 2.75f
                                            drawLine(noteColor, Offset(stemX, cy), Offset(stemX, stemEndY), lineSpacing * 0.115f)
                                            val flags = if (beamed == null) flagCount(event.written) else 0
                                            repeat(flags) { f ->
                                                val flagStep = f * lineSpacing * 0.45f
                                                val fy = if (stemUp) stemEndY + flagStep else stemEndY - flagStep
                                                val flagDir = if (stemUp) lineSpacing else -lineSpacing
                                                val flagPath = Path().apply {
                                                    moveTo(stemX, fy)
                                                    quadraticTo(stemX + lineSpacing * 0.65f, fy + flagDir * 0.4f, stemX + lineSpacing * 0.4f, fy + flagDir * 0.9f)
                                                }
                                                drawPath(flagPath, noteColor, style = Stroke(lineSpacing * 0.11f))
                                            }
                                        }

                                        // Point de prolongation (y compris ronde pointée 3/2)
                                        if (event.written.numerator == 3L && event.written.denominator >= 2L) {
                                            drawCircle(noteColor, lineSpacing * 0.16f, Offset(cx + rx + lineSpacing * 0.35f, cy - lineSpacing * 0.12f))
                                        }

                                        // Soulignement doux façon correcteur orthographique pour note hors gamme
                                        if (isOutOfScale && !isPlayingNow) {
                                            val underlineY = cy + ry + lineSpacing * 0.32f
                                            drawLine(
                                                color = palette.scaleHint,
                                                start = Offset(cx - rx * 1.15f, underlineY),
                                                end = Offset(cx + rx * 1.15f, underlineY),
                                                strokeWidth = lineSpacing * 0.16f,
                                                pathEffect = dashEffect,
                                            )
                                        }

                                        // Flèche discrète hors tessiture (WCAG 1.4.1 : couleur jamais seul porteur)
                                        outOfRangeIssue?.let { oor ->
                                            val arrow = if (oor.tooLow) rangeDownLayout else rangeUpLayout
                                            drawText(textLayoutResult = arrow, topLeft = Offset(cx - arrow.size.width / 2f, staffTop - lineSpacing * 1.6f))
                                        }

                                        // Articulation
                                        when (event.articulation) {
                                            Articulation.STACCATO -> drawCircle(noteColor, lineSpacing * 0.15f, Offset(cx, cy + lineSpacing * 0.9f))
                                            Articulation.TENUTO -> drawLine(noteColor, Offset(cx - rx * 0.85f, cy + lineSpacing * 0.9f), Offset(cx + rx * 0.85f, cy + lineSpacing * 0.9f), lineSpacing * 0.13f)
                                            Articulation.ACCENT -> {
                                                drawLine(noteColor, Offset(cx - rx * 0.8f, cy + lineSpacing * 0.72f), Offset(cx + rx * 0.8f, cy + lineSpacing * 0.98f), lineSpacing * 0.12f)
                                                drawLine(noteColor, Offset(cx - rx * 0.8f, cy + lineSpacing * 1.24f), Offset(cx + rx * 0.8f, cy + lineSpacing * 0.98f), lineSpacing * 0.12f)
                                            }
                                            Articulation.NONE -> Unit
                                        }

                                        // Liaison de prolongation (tie)
                                        if (event.tieStart && eIdx + 1 < eventXs.size) {
                                            val nextX = eventXs[eIdx + 1]
                                            val midX = (cx + nextX) / 2f
                                            val tiePath = Path().apply {
                                                moveTo(cx + rx * 0.3f, cy + ry * 0.9f)
                                                quadraticTo(midX, cy + lineSpacing * 1.45f, nextX - rx * 0.3f, cy + ry * 0.9f)
                                            }
                                            drawPath(tiePath, palette.ink, style = Stroke(lineSpacing * 0.10f))
                                        }

                                        // Liaison d'expression (slur)
                                        if (event.slurStart) {
                                            val endIdx = ((eIdx + 1) until measure.events.size).firstOrNull { (measure.events[it] as? Note)?.slurEnd == true }
                                            if (endIdx != null) {
                                                val nextX = eventXs[endIdx]
                                                val midX = (cx + nextX) / 2f
                                                val slurPath = Path().apply {
                                                    moveTo(cx, staffTop - lineSpacing * 0.25f)
                                                    quadraticTo(midX, staffTop - lineSpacing * 1.55f, nextX, staffTop - lineSpacing * 0.25f)
                                                }
                                                drawPath(slurPath, palette.sage, style = Stroke(lineSpacing * 0.11f))
                                            }
                                        }

                                        // Accord au-dessus de la portée (couloir dédié sous les numéros, au-dessus des notes/liaisons)
                                        event.chordSymbol?.takeIf { it.isNotBlank() }?.let { rawChord ->
                                            val chord = applyCapoToChordSymbol(rawChord, state.capoFret)
                                            val layoutChord = cachedText(chord, chordStyle, 6)
                                            val chordX = (cx - layoutChord.size.width / 2f).coerceAtLeast(layout.startX + lineSpacing * 0.25f)
                                            drawText(textLayoutResult = layoutChord, topLeft = Offset(chordX, sysTopOffset + metrics.chordOffsetFromTop))
                                        }

                                        // Triolet / tuplet imbriqué
                                        event.tuplet?.let { tup ->
                                            val tupLayout = cachedText(tup.displayLabel, tupletStyle, 7)
                                            drawText(textLayoutResult = tupLayout, topLeft = Offset(cx - tupLayout.size.width / 2f, staffTop - lineSpacing * 1.25f))
                                        }

                                        // Nuance
                                        event.dynamic?.let { dyn ->
                                            val dynLayout = cachedText(dyn.label, dynamicStyle, 8)
                                            drawText(textLayoutResult = dynLayout, topLeft = Offset(cx - dynLayout.size.width / 2f, bottomLineY + metrics.textBottomOffset - lineSpacing * 0.2f))
                                        }

                                        if (pedalIssue != null) {
                                            val pedal = cachedText(pedalIssue.pedalLabel, pedalStyle, 5)
                                            drawText(textLayoutResult = pedal, topLeft = Offset(cx - pedal.size.width / 2f, bottomLineY + metrics.pedalOffset))
                                        }

                                        if (event.breathMark) {
                                            drawText(textLayoutResult = breathLayout, topLeft = Offset(cx + rx + lineSpacing * 0.2f, sysTopOffset))
                                        }

                                        if (showNoteNames) {
                                            val nameLayout = cachedText(pitchShortStepLabel(event.pitch), noteNameStyle, 12)
                                            drawText(textLayoutResult = nameLayout, topLeft = Offset(cx - nameLayout.size.width / 2f, bottomLineY + metrics.lyricOffset - lineSpacing * 0.95f))
                                        }

                                        val lyricText = event.lyric?.trim().orEmpty()
                                        if (lyricText.isNotEmpty()) {
                                            val lyric = cachedText(lyricText, lyricStyle, 4)
                                            drawText(textLayoutResult = lyric, topLeft = Offset(cx - lyric.size.width / 2f, bottomLineY + metrics.lyricOffset))
                                        }
                                    }
                                    is Rest -> {
                                        val restColor = if (isPlayingNow) palette.cursorTeal else palette.muted
                                        val rest = event.staffMark()
                                        translate(cx + rest.x * lineSpacing, bottomLineY - rest.y * lineSpacing) {
                                            drawPath(paths.getValue(rest.symbol), color = restColor)
                                        }
                                    }
                                }
                            }

                            for (beamLayout in beamLayouts) {
                                val half = beamLayout.thickness / 2f
                                for (segment in beamLayout.segments) {
                                    val path = Path().apply {
                                        moveTo(segment.startX, -segment.startY - half)
                                        lineTo(segment.endX, -segment.endY - half)
                                        lineTo(segment.endX, -segment.endY + half)
                                        lineTo(segment.startX, -segment.startY + half)
                                        close()
                                    }
                                    drawPath(path, palette.ink)
                                }
                            }

                            if (playingPosition != null) {
                                if (voice == 1) {
                                    if (playingPosition.first == layout.index) {
                                        val upperMeasure = melody.measures.getOrNull(layout.index)
                                        val targetOnset = upperMeasure?.events?.take(playingPosition.second.coerceAtLeast(0))
                                            ?.fold(Fraction.ZERO) { acc, ev -> acc + ev.length } ?: Fraction.ZERO
                                        var acc = Fraction.ZERO
                                        val lowerIdx = measure.events.indexOfFirst { ev ->
                                            val next = acc + ev.length
                                            val match = targetOnset >= acc && targetOnset < next
                                            acc = next
                                            match
                                        }.takeIf { it >= 0 }
                                        drawRect(
                                            color = palette.cursorTeal.copy(alpha = 0.08f),
                                            topLeft = Offset(layout.startX, staffTop - lineSpacing * 0.85f),
                                            size = Size(layout.endX - layout.startX, (bottomLineY - staffTop) + lineSpacing * 1.7f),
                                        )
                                        if (lowerIdx != null && xsOf(layout).isNotEmpty()) {
                                            val playX = xsOf(layout)[lowerIdx.coerceIn(0, xsOf(layout).lastIndex)]
                                            drawLine(palette.cursorTeal, Offset(playX, staffTop - lineSpacing * 0.8f), Offset(playX, bottomLineY + lineSpacing * 0.8f), lineSpacing * 0.12f)
                                        }
                                    }
                                } else if (playingPosition.first == layout.index && xsOf(layout).isNotEmpty()) {
                                    val playIdx = playingPosition.second.coerceIn(0, xsOf(layout).lastIndex)
                                    val playX = xsOf(layout)[playIdx]
                                    val bandHalfW = (eventStepPx * 0.36f).coerceIn(lineSpacing * 0.5f, lineSpacing * 0.9f)
                                    drawRect(
                                        color = palette.cursorTeal.copy(alpha = 0.14f),
                                        topLeft = Offset(playX - bandHalfW, staffTop - lineSpacing * 0.85f),
                                        size = Size(bandHalfW * 2f, (bottomLineY - staffTop) + lineSpacing * 1.7f),
                                    )
                                    drawLine(palette.cursorTeal, Offset(playX, staffTop - lineSpacing * 0.9f), Offset(playX, bottomLineY + lineSpacing * 0.9f), lineSpacing * 0.15f)
                                    drawCircle(palette.cursorTeal, lineSpacing * 0.22f, Offset(playX, staffTop - lineSpacing * 0.95f))
                                }
                            } else if (editable && state.cursorMeasure == layout.index && activeStaff == voice) {
                                val cursorX = when {
                                    measure.events.isEmpty() -> layout.startX + measurePadPx
                                    state.cursorEventIndex == 0 -> xsOf(layout).first() - eventStepPx * 0.42f
                                    state.cursorEventIndex >= measure.events.size -> xsOf(layout).last() + eventStepPx * 0.42f
                                    else -> (xsOf(layout)[state.cursorEventIndex - 1] + xsOf(layout)[state.cursorEventIndex]) / 2f
                                }
                                drawLine(palette.cursorTeal, Offset(cursorX, staffTop - lineSpacing * 0.85f), Offset(cursorX, bottomLineY + lineSpacing * 0.85f), lineSpacing * 0.15f)
                            }
                        }
                    }

                    systemLayouts.forEach { system ->
                        val sysTopOffset = contentTopPx + system.systemIndex * systemHeightPx
                        drawStaff(0, melody, clef, header, issues, upperMetrics, system, sysTopOffset)
                        if (lowerMelody != null && lowerClef != null && lowerHeader != null && lowerMetrics != null) {
                            val lowerTopOffset = sysTopOffset + lowerOffsetPx
                            drawStaff(1, lowerMelody, lowerClef, lowerHeader, lowerIssues, lowerMetrics, system, lowerTopOffset)
                            val upperBottom = sysTopOffset + spaceAbove + 4 * lineSpacing
                            val lowerTop = lowerTopOffset + lowerMetrics.spaceAbove
                            drawLine(palette.sage.copy(alpha = 0.85f), Offset(staffStartX, upperBottom), Offset(staffStartX, lowerTop), lineSpacing * 0.13f)
                            // Accolade piano sobre à gauche du grand système
                            val topY = sysTopOffset + spaceAbove
                            val botY = lowerTop + 4 * lineSpacing
                            val midY = (topY + botY) / 2f
                            val bracePath = Path().apply {
                                moveTo(staffStartX - lineSpacing * 0.15f, topY)
                                cubicTo(
                                    staffStartX - lineSpacing * 0.85f, topY + lineSpacing * 1.2f,
                                    staffStartX - lineSpacing * 0.1f, midY - lineSpacing * 1.0f,
                                    staffStartX - lineSpacing * 0.65f, midY,
                                )
                                cubicTo(
                                    staffStartX - lineSpacing * 0.1f, midY + lineSpacing * 1.0f,
                                    staffStartX - lineSpacing * 0.85f, botY - lineSpacing * 1.2f,
                                    staffStartX - lineSpacing * 0.15f, botY,
                                )
                            }
                            drawPath(bracePath, palette.sage, style = Stroke(width = lineSpacing * 0.14f))

                            // Repères verticaux en direct pour Verifier.checkTwoVoices
                            val markerY = (upperBottom + lowerTop) / 2f - lineSpacing * 0.5f
                            system.measures.forEach { layout ->
                                val verticalAlerts = issues.filter {
                                    it.measure == layout.index && (
                                        it is ParallelFifths || it is ParallelOctaves ||
                                            it is VoiceCrossing || it is HighRoughnessInterval
                                        )
                                }
                                verticalAlerts.forEach { alert ->
                                    val (marker, beatOffset) = when (alert) {
                                        is ParallelFifths -> "5∥" to alert.beatOffset
                                        is ParallelOctaves -> "8∥" to alert.beatOffset
                                        is VoiceCrossing -> "×" to alert.beatOffset
                                        is HighRoughnessInterval -> "~" to alert.beatOffset
                                        else -> return@forEach
                                    }
                                    val upperM = melody.measures.getOrNull(layout.index)
                                    var acc = Fraction.ZERO
                                    val evIdx = upperM?.events?.indexOfFirst { ev ->
                                        val next = acc + ev.length
                                        val hit = beatOffset >= acc && beatOffset < next
                                        acc = next
                                        hit
                                    }?.takeIf { it >= 0 } ?: 0
                                    val mx = layout.eventXs.getOrNull(evIdx) ?: (layout.startX + lineSpacing)
                                    val badge = cachedText(marker, pedalStyle.copy(color = if (alert is VoiceCrossing) palette.warnRed else palette.warnAmber), 16)
                                    drawText(textLayoutResult = badge, topLeft = Offset(mx - badge.size.width / 2f, markerY))
                                }
                            }
                        }
                    }
                }
            }

            // Loupe flottante pendant le glisser vertical d'une note
            dragLoupeLabel?.let { label ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.sage)
                        .border(1.dp, palette.onSage.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.onSage)
                }
            }
        }
    }
}

private fun computeStaffMetrics(
    staffMelody: Melody,
    staffClef: Clef,
    voiceIssues: List<Issue>,
    lineSpacing: Float,
    numberHeight: Int,
    lyricLineH: Int,
    chordLineH: Int,
    pedalLineH: Int,
    withNumbers: Boolean,
    showNoteNames: Boolean,
): StaffMetrics {
    val notes = staffMelody.measures.flatMap { it.events }.filterIsInstance<Note>()
    val positions = notes.map { it.pitch.diatonic - staffClef.bottomLinePitch.diatonic }
    val highest = positions.maxOrNull() ?: 0
    val lowest = positions.minOrNull() ?: 0
    val hasChords = notes.any { !it.chordSymbol.isNullOrBlank() } ||
        staffMelody.measures.any { it.voltaEnding != null || it.metricModulation != null }
    val hasDynamics = notes.any { it.dynamic != null }
    val chordOffsetFromTop = (if (withNumbers) numberHeight.toFloat() else 0f) + lineSpacing * 0.25f
    val above = lineSpacing * maxOf(2.2f, (highest - 8) * 0.5f + 1.65f) +
        (if (withNumbers) numberHeight else 0) +
        (if (hasChords) chordLineH + lineSpacing * 0.45f else 0f)
    val baseLow = lineSpacing * maxOf(2.0f, -lowest * 0.5f + 1.6f)
    val lyric = baseLow + if (showNoteNames) lyricLineH * 0.9f else 0f
    val pedal = lyric + lyricLineH
    val textBottom = pedal +
        (if (voiceIssues.any { it is PedalChangeRequired }) pedalLineH else 0) +
        (if (hasDynamics) lyricLineH * 0.9f else 0f)
    val warning = textBottom + lineSpacing * 0.35f
    return StaffMetrics(above, chordOffsetFromTop, lyric, pedal, textBottom, warning, maxOf(lineSpacing * 3.1f, warning + lineSpacing * 0.5f))
}

private fun DrawScope.drawTextOnBaseline(layout: TextLayoutResult, x: Float, baselineY: Float) {
    drawText(textLayoutResult = layout, topLeft = Offset(x, baselineY - layout.firstBaseline))
}
