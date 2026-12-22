package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.fredonne.core.music.ChromaticTuner
import fr.fredonne.core.music.Clef
import fr.fredonne.core.music.StaffHeader
import fr.fredonne.core.music.BRAVURA_LICENSE
import fr.fredonne.core.music.MeasureAccidentals
import fr.fredonne.core.music.MxlArchive
import fr.fredonne.core.music.StaffSymbol
import fr.fredonne.core.music.hasPossiblePickup
import fr.fredonne.core.music.measureCompletion
import fr.fredonne.core.music.suggestRangeAdaptation
import fr.fredonne.core.music.staffMark
import fr.fredonne.core.music.StaffOutline
import androidx.compose.ui.graphics.drawscope.translate
import fr.fredonne.core.music.Direction
import fr.fredonne.core.music.DoubleAlterationOnHarp
import fr.fredonne.core.music.Durations
import fr.fredonne.core.music.EnsemblePart
import fr.fredonne.core.music.ScorePdfGenerator
import fr.fredonne.core.music.ensembleParts
import fr.fredonne.core.music.Fraction
import fr.fredonne.core.music.HarpPedals
import fr.fredonne.core.music.HighRoughnessInterval
import fr.fredonne.core.music.Instrument
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.Key
import fr.fredonne.core.music.LeverChangeRequired
import fr.fredonne.core.music.MeasureTooLong
import fr.fredonne.core.music.MeasureTooShort
import fr.fredonne.core.music.Melody
import fr.fredonne.core.music.Issue
import fr.fredonne.core.music.Measure
import fr.fredonne.core.music.MetronomeEngine
import fr.fredonne.core.music.Mode
import fr.fredonne.core.music.MusicTheory
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.OutOfRange
import fr.fredonne.core.music.ParallelFifths
import fr.fredonne.core.music.ParallelOctaves
import fr.fredonne.core.music.PedalChangeRequired
import fr.fredonne.core.music.Pitch
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.QrChunker
import fr.fredonne.core.music.QrCodeEncoder
import fr.fredonne.core.music.Rest
import fr.fredonne.core.music.Step
import fr.fredonne.core.music.TapTempoTracker
import fr.fredonne.core.music.TunerReading
import fr.fredonne.core.music.TuningStatus
import fr.fredonne.core.music.VoiceCrossing
import fr.fredonne.core.music.beamGroups
import fr.fredonne.core.music.beamStemUp
import fr.fredonne.core.music.flagCount
import fr.fredonne.core.music.layoutBeam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeSource


private val FredonneLightColorScheme = lightColorScheme(
    primary = Color(0xFF285D4D),
    onPrimary = Color.White,
    background = Color(0xFFFAF8F4),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1E1D1A),
    onSurface = Color(0xFF1E1D1A),
    surfaceVariant = Color(0xFFEEECE6),
    onSurfaceVariant = Color(0xFF6B675E),
)

private val FredonneDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8DC2AE),
    onPrimary = Color(0xFF10231C),
    background = Color(0xFF1C1B18),
    surface = Color(0xFF262420),
    onBackground = Color(0xFFECE8DD),
    onSurface = Color(0xFFECE8DD),
    surfaceVariant = Color(0xFF34312B),
    onSurfaceVariant = Color(0xFFB0AB9F),
)

/** Suit le réglage du système ; les écrans lisent la palette, qui suit `dark`. */
@Composable
fun FredonneTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalFredonnePalette provides FredonnePalette(dark)) {
        MaterialTheme(
            colorScheme = if (dark) FredonneDarkColorScheme else FredonneLightColorScheme,
            content = content,
        )
    }
}

private const val AUTOSAVE_DELAY_MS = 700L

private const val MIC_TOOL_TUNER = "tuner"
private const val MIC_TOOL_HUM = "hum"
private const val MIC_TOOL_PLAY_ALONG = "playalong"

/** Sous cette hauteur, la saisie des paroles clavier ouvert passe en disposition compacte. */
private val COMPACT_LYRICS_MAX_HEIGHT = 520.dp

/** Sous cette hauteur, la barre de titre est masquée elle aussi. */
private val COMPACT_LYRICS_HIDE_TITLE_HEIGHT = 360.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FredonneApp(
    initialOnboarded: Boolean? = null,
    initialEditorState: EditorState? = null,
) {
    val palette = LocalFredonnePalette.current
    val prefs = rememberFredonnePrefs()
    // Appliquée avant le premier texte ; null = automatique (langue du système).
    var languagePref by remember {
        Strings.language = AppLanguage.fromPreference(prefs.language)
        mutableStateOf(prefs.language)
    }
    val sessionStoreHolder = rememberSessionStore()
    val libraryStoreHolder = rememberScoreFolderStore(SCORES_FOLDER)
    val trashStoreHolder = rememberScoreFolderStore(TRASH_FOLDER)
    val historyStoreHolder = rememberScoreFolderStore(HISTORY_FOLDER)
    var onboarded by rememberSaveable { mutableStateOf(initialOnboarded ?: prefs.onboarded) }
    val sessionRepository = remember { SessionRepository(sessionStoreHolder) }
    val libraryRepository = remember {
        ScoreLibraryRepository(libraryStoreHolder, trashStoreHolder, ScoreHistory(historyStoreHolder))
    }
    val autosaver = remember { ScoreAutosaver(sessionRepository, libraryRepository) }
    // Le fichier de session fait foi pour le contenu comme pour l'identifiant.
    val restored = remember { if (initialEditorState == null) autosaver.restore() else null }
    var currentScoreId by remember { mutableStateOf(restored?.id) }
    var showSaveError by rememberSaveable { mutableStateOf(false) }
    var lastWriteFailed by rememberSaveable { mutableStateOf(false) }
    var showSavedBriefly by remember { mutableStateOf(false) }
    var lastSavedSnapshot by remember {
        mutableStateOf(restored?.state?.copy(undoStack = emptyList(), redoStack = emptyList()))
    }
    var showLibraryScreen by rememberSaveable { mutableStateOf(false) }
    // Relue d'emblée si la bibliothèque était ouverte avant une rotation.
    var libraryEntries by remember {
        mutableStateOf(if (showLibraryScreen) libraryRepository.list() else emptyList())
    }
    // Null : corbeille illisible.
    var deletedEntries by remember {
        mutableStateOf(if (showLibraryScreen) libraryRepository.deleted() else emptyList())
    }
    var libraryError by rememberSaveable { mutableStateOf<String?>(null) }
    var state by remember {
        mutableStateOf(
            initialEditorState
                ?: restored?.state
                ?: EditorState(instrument = prefs.preferredInstrumentId?.let(Instruments::byId))
        )
    }

    // Désactivé quand l'état initial est imposé (captures d'écran, tests).
    val persistenceEnabled = initialEditorState == null

    fun applyResult(result: AutosaveResult): Boolean {
        val hadFailed = lastWriteFailed
        currentScoreId = result.score.id
        lastWriteFailed = !result.saved
        if (lastWriteFailed) {
            showSavedBriefly = false
            showSaveError = true
        } else {
            showSaveError = false
            val snapshot = result.score.state.copy(undoStack = emptyList(), redoStack = emptyList())
            val changed = lastSavedSnapshot != snapshot
            lastSavedSnapshot = snapshot
            if (persistenceEnabled && onboarded && (hadFailed || (changed && result.score.id != null))) {
                showSavedBriefly = true
            }
        }
        return result.saved
    }

    fun persist(): Boolean = !persistenceEnabled || !onboarded ||
        applyResult(autosaver.save(CurrentScore(currentScoreId, state)))

    LaunchedEffect(showSavedBriefly) {
        if (showSavedBriefly) {
            delay(2500L)
            showSavedBriefly = false
        }
    }

    // Enregistrement automatique : regroupé sur un court délai, forcé à la mise en arrière-plan.
    val persistable = state.copy(undoStack = emptyList(), redoStack = emptyList())
    LaunchedEffect(persistable, onboarded) {
        delay(AUTOSAVE_DELAY_MS)
        persist()
    }
    OnAppBackground { persist() }

    var showTunerDialog by rememberSaveable { mutableStateOf(false) }
    var showHumDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayAlong by rememberSaveable { mutableStateOf(false) }
    // Outil micro demandé avant l'autorisation : ouvert si elle est accordée, message sinon.
    var pendingMicTool by rememberSaveable { mutableStateOf<String?>(null) }
    var showMicDeniedDialog by rememberSaveable { mutableStateOf(false) }
    val micPermission = rememberMicPermissionState { granted ->
        val tool = pendingMicTool
        if (tool != null) {
            pendingMicTool = null
            if (!granted) {
                showMicDeniedDialog = true
            } else if (tool == MIC_TOOL_TUNER) {
                showTunerDialog = true
            } else if (tool == MIC_TOOL_PLAY_ALONG) {
                showPlayAlong = true
            } else {
                showHumDialog = true
            }
        }
    }

    var showKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showFormatsDialog by rememberSaveable { mutableStateOf(false) }
    var formatsStartInImport by rememberSaveable { mutableStateOf(false) }
    if (!onboarded) {
        OnboardingScreen { action ->
            state = startEditorState(action, state.instrument)
            currentScoreId = null
            prefs.onboarded = true
            onboarded = true
            when (action) {
                StartAction.HUM -> if (micPermission.granted) {
                    showHumDialog = true
                } else {
                    pendingMicTool = MIC_TOOL_HUM
                    micPermission.request()
                }
                StartAction.WRITE -> showKeyDialog = true
                StartAction.IMPORT -> {
                    formatsStartInImport = true
                    showFormatsDialog = true
                }
                StartAction.LIBRARY -> {
                    libraryEntries = libraryRepository.list()
                    deletedEntries = libraryRepository.deleted()
                    showLibraryScreen = true
                }
                StartAction.PLAY, StartAction.SAMPLE -> Unit
            }
        }
        return
    }

    val player = remember { TonePlayer() }
    val exporter = rememberScoreExporter()
    var isPlaying by remember { mutableStateOf(false) }
    var playingPosition by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    var showInstrumentDialog by rememberSaveable { mutableStateOf(false) }
    var showRehearsalDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showConfirmClearDialog by rememberSaveable { mutableStateOf(false) }
    var showOverflowMenu by rememberSaveable { mutableStateOf(false) }
    var readingMode by rememberSaveable { mutableStateOf(false) }
    var lyricsInputMode by rememberSaveable { mutableStateOf(false) }
    var baseOctave by rememberSaveable { mutableIntStateOf(4) }
    var playbackGeneration by remember { mutableIntStateOf(0) }
    val playbackScope = rememberCoroutineScope()

    fun launchPlayback(firstPass: Boolean = true) {
        val generation = ++playbackGeneration
        val current = state
        val melody = current.playbackMelody
        if (melody.measures.none { it.events.isNotEmpty() }) {
            isPlaying = false
            playingPosition = null
            return
        }
        var reachedFirstEvent = false
        val loopOffset = current.activeLoop?.startMeasure ?: 0
        player.playMelody(
            melody = melody,
            bpm = current.effectivePlaybackBpm,
            onEventPlaying = { m, e ->
                playbackScope.launch(Dispatchers.Main.immediate) {
                    if (!isPlaying || generation != playbackGeneration) return@launch
                    reachedFirstEvent = true
                    val globalMeasure = m + loopOffset
                    playingPosition = globalMeasure to e
                    state = state.setCursor(globalMeasure, e + 1)
                }
            },
            onFinished = {
                playbackScope.launch(Dispatchers.Main.immediate) {
                    if (!isPlaying || generation != playbackGeneration) return@launch
                    if (state.loopEnabled && reachedFirstEvent) {
                        launchPlayback(firstPass = false)
                    } else {
                        isPlaying = false
                        playingPosition = null
                    }
                }
            },
            timbre = ToneSynthesizer.timbreForInstrument(current.instrument),
            referenceA4Hz = current.tunerReferenceA4Hz,
            click = ClickOptions(
                countInBars = if (firstPass && current.countInBeforePlayback) 1 else 0,
                metronome = current.metronomeDuringPlayback,
            ),
            lowerVoice = current.playbackLowerVoice,
        )
    }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    fun stopPlayback() {
        playbackGeneration++
        isPlaying = false
        playingPosition = null
        player.stop()
    }

    fun togglePlayback() {
        if (isPlaying) {
            stopPlayback()
        } else {
            isPlaying = true
            launchPlayback()
        }
    }

    /** Change de partition après enregistrement de la courante ; ne change rien en cas d'échec. */
    fun switchTo(next: CurrentScore): Boolean {
        val result = if (persistenceEnabled) {
            autosaver.switch(CurrentScore(currentScoreId, state), next)
        } else {
            AutosaveResult(next, saved = true)
        }
        if (!applyResult(result)) return false
        stopPlayback()
        state = result.score.state
        return true
    }

    /** Import ou exemple : une partition déjà enregistrée est conservée, le contenu en ouvre une autre. */
    fun openContent(content: EditorState) {
        switchTo(CurrentScore(null, content.copy(title = "", undoStack = emptyList(), redoStack = emptyList())))
    }

    fun refreshLibrary() {
        libraryEntries = libraryRepository.list()
        deletedEntries = libraryRepository.deleted()
    }

    fun openLibrary() {
        stopPlayback()
        persist()
        refreshLibrary()
        showLibraryScreen = true
    }

    SystemBackHandler(enabled = readingMode) { readingMode = false }
    SystemBackHandler(enabled = showLibraryScreen) { showLibraryScreen = false }
    if (showSaveError) {
        AlertDialog(
            onDismissRequest = { showSaveError = false },
            title = { Text(tr("Enregistrement impossible", "Could not save")) },
            text = {
                Text(
                    tr("La partition reste ouverte. Vérifiez l’espace disponible avant de réessayer. ", "The score stays open. Check the available storage before trying again. ") +
                        tr("Le bouton ci-dessous enregistre uniquement la partition en cours.", "The button below saves only the current score."),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveError = false
                        persist()
                    },
                ) { Text(tr("Enregistrer à nouveau", "Save again")) }
            },
            dismissButton = { TextButton(onClick = { showSaveError = false }) { Text(tr("Fermer", "Close")) } },
        )
    }

    if (readingMode) {
        PupitreScreen(
            state = state,
            isPlaying = isPlaying,
            subtitle = "${formatKeyLabel(state.displayedMelody.key)} · ${state.effectivePlaybackBpm} BPM" +
                (state.instrument?.let { " · ${instrumentLabel(it)}" } ?: ""),
            onTogglePlay = ::togglePlayback,
            onUpdateState = { updated ->
                val restart = isPlaying
                if (restart) stopPlayback()
                state = updated
                if (restart) {
                    isPlaying = true
                    launchPlayback(firstPass = false)
                }
            },
            onDismiss = { readingMode = false },
        ) { modifier, zoom ->
            StaffCanvas(
                state = state,
                playingPosition = playingPosition,
                onSelectCursor = { _, _, _ -> },
                modifier = modifier,
                zoom = zoom,
                editable = false,
            )
        }
        return
    }

    // Clavier système ouvert pendant la saisie des paroles : on libère de la hauteur pour la portée.
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    var lyricsFieldFocused by remember { mutableStateOf(false) }
    val windowWidth = with(LocalDensity.current) { windowSize.width.toDp() }
    val windowHeight = with(LocalDensity.current) { windowSize.height.toDp() }
    val compactLyrics = lyricsInputMode && lyricsFieldFocused &&
        windowSize.height > 0 && windowHeight < COMPACT_LYRICS_MAX_HEIGHT
    val hideTitle = compactLyrics && windowHeight < COMPACT_LYRICS_HIDE_TITLE_HEIGHT

    Scaffold(
        modifier = Modifier.onSizeChanged { windowSize = it },
        containerColor = palette.paper,
        topBar = {
            if (!hideTitle) TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.paper,
                    titleContentColor = palette.ink,
                ),
                title = {
                    Column(
                        modifier = if (lastWriteFailed) {
                            Modifier
                                .heightIn(min = 48.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = tr("Enregistrer à nouveau", "Save again"),
                                ) { persist() }
                        } else {
                            Modifier
                        },
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.title.ifBlank { "Fredonne" },
                            color = palette.ink,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (lastWriteFailed) {
                                tr("Échec de l’enregistrement", "Save failed") + " · " + tr("Réessayer", "Retry")
                            } else {
                                (if (showSavedBriefly) tr("Enregistré", "Saved") + " · " else "") +
                                    (
                                        if (state.isTransposingInstrument) {
                                            tr("Écrit : ${formatKeyLabel(state.writtenKey)}", "Written: ${formatKeyLabel(state.writtenKey)}") +
                                                tr(" · Réel : ${formatKeyLabel(state.soundingKey)}", " · Concert: ${formatKeyLabel(state.soundingKey)}")
                                        } else {
                                            formatKeyLabel(state.displayedMelody.key)
                                        }
                                        ) + " · ${state.melody.time.beats}/${state.melody.time.unit}" +
                                    (state.instrument?.let { " · ${instrumentLabel(it)}" } ?: tr(" · Sons réels (Ut)", " · Concert pitch (C)"))
                            },
                            fontSize = 12.sp,
                            color = if (lastWriteFailed) palette.warnAmber else if (showSavedBriefly) palette.sage else palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { openLibrary() }) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = tr("Mes partitions", "My scores"),
                            tint = palette.ink,
                        )
                    }
                    IconButton(
                        onClick = ::togglePlayback,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) tr("Arrêter", "Stop") else tr("Écouter", "Play"),
                            tint = palette.sage,
                        )
                    }
                    IconButton(
                        onClick = { state = state.undo() },
                        enabled = state.canUndo && !isPlaying,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = tr("Annuler l’action", "Undo"))
                    }
                    IconButton(
                        onClick = { state = state.redo() },
                        enabled = state.canRedo && !isPlaying,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = tr("Rétablir", "Redo"))
                    }
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(androidx.compose.material.icons.Icons.Default.MoreVert, contentDescription = "Menu")
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Mes partitions", "My scores")) },
                            onClick = {
                                showOverflowMenu = false
                                openLibrary()
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Mode pupitre", "Music stand mode")) },
                            onClick = {
                                showOverflowMenu = false
                                readingMode = true
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Joue avec moi", "Play along")) },
                            onClick = {
                                showOverflowMenu = false
                                if (micPermission.granted) {
                                    showPlayAlong = true
                                } else {
                                    pendingMicTool = MIC_TOOL_PLAY_ALONG
                                    micPermission.request()
                                }
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(if (state.lowerVoice == null) tr("Ajouter une voix 2", "Add voice 2") else tr("Retirer la voix 2", "Remove voice 2")) },
                            onClick = {
                                showOverflowMenu = false
                                state = if (state.lowerVoice == null) state.enableLowerVoice() else state.disableLowerVoice()
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Réglages & Micro", "Settings & Microphone")) },
                            onClick = {
                                showOverflowMenu = false
                                showSettingsDialog = true
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Charger l'exemple (Frère Jacques)", "Load the example (Frère Jacques)")) },
                            onClick = {
                                showOverflowMenu = false
                                openContent(state.loadSampleMelody())
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("Effacer la portée", "Clear the staff")) },
                            onClick = {
                                showOverflowMenu = false
                                showConfirmClearDialog = true
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(tr("À propos", "About")) },
                            onClick = {
                                showOverflowMenu = false
                                showAboutDialog = true
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.sage.copy(alpha = 0.08f),
                            palette.paper,
                            palette.paperTint,
                        ),
                    )
                )
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactLyrics) 6.dp else 8.dp),
        ) {
            if (!compactLyrics) {
                // Barre de réglages : Tonalité / Transposition, Instrument, Exemple / Vider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AssistChip(
                        onClick = {
                            stopPlayback()
                            showKeyDialog = true
                        },
                        label = {
                            Text(tr("Sons réels · ${formatKeyLabel(state.melody.key)} (${state.melody.time.beats}/${state.melody.time.unit})", "Concert pitch · ${formatKeyLabel(state.melody.key)} (${state.melody.time.beats}/${state.melody.time.unit})"))
                        },
                    )
                    AssistChip(
                        onClick = { showInstrumentDialog = true },
                        label = {
                            Text(state.instrument?.let { instrumentLabel(it) } ?: tr("Instrument : En Ut (standard)", "Instrument: in C (standard)"))
                        },
                    )
                    if (state.isTransposingInstrument) {
                        FilterChip(
                            selected = state.concertPitchView,
                            onClick = { state = state.toggleConcertPitchView() },
                            label = { Text(if (state.concertPitchView) tr("Sons réels", "Concert pitch") else tr("Notes écrites", "Written notes")) },
                            modifier = Modifier.semantics {
                                contentDescription = if (state.concertPitchView) {
                                    tr("Affichage et saisie en sons réels. Passer aux notes écrites pour l'instrument", "Display and input in concert pitch. Switch to the instrument's written notes")
                                } else {
                                    tr("Affichage et saisie en notes écrites pour l'instrument. Passer aux sons réels", "Display and input in the instrument's written notes. Switch to concert pitch")
                                }
                            },
                        )
                    }
                    AssistChip(
                        onClick = {
                            formatsStartInImport = false
                            showFormatsDialog = true
                        },
                        label = { Text(tr("Exporter · Importer", "Export · Import")) },
                    )
                    AssistChip(
                        onClick = { showRehearsalDialog = true },
                        label = {
                            val suffix = buildString {
                                if (state.loopEnabled) append(" · M${state.loopStartMeasure + 1}-${state.loopEndMeasure + 1}")
                                if (state.playbackSpeed != 1.0) append(" · ${state.playbackSpeed}×")
                            }
                            Text(tr("Répéter$suffix", "Practice$suffix"))
                        },
                    )
                    AssistChip(
                        onClick = {
                            if (micPermission.granted) {
                                showTunerDialog = true
                            } else {
                                pendingMicTool = MIC_TOOL_TUNER
                                micPermission.request()
                            }
                        },
                        label = { Text(tr("Accordeur", "Tuner")) },
                    )
                    AssistChip(
                        onClick = {
                            if (micPermission.granted) {
                                showHumDialog = true
                            } else {
                                pendingMicTool = MIC_TOOL_HUM
                                micPermission.request()
                            }
                        },
                        label = { Text(tr("Fredonner", "Hum")) },
                    )
                    FilterChip(
                        selected = !lyricsInputMode,
                        onClick = { lyricsInputMode = false },
                        label = { Text("Notes") },
                    )
                    FilterChip(
                        selected = lyricsInputMode,
                        onClick = {
                            state = state.ensureNoteSelectedForLyrics()
                            lyricsInputMode = true
                        },
                        label = {
                            val note = state.noteBeforeCursor
                            val detail = buildString {
                                if (!note?.lyric.isNullOrBlank()) append(" : ${note?.lyric}")
                                if (note?.breathMark == true) append(" '")
                            }
                            Text(tr("Paroles$detail", "Lyrics$detail"))
                        },
                    )
                    FilterChip(
                        selected = state.lowerVoice != null,
                        onClick = {
                            state = if (state.lowerVoice == null) state.enableLowerVoice() else state.disableLowerVoice()
                        },
                        label = { Text(tr("Voix 2", "Voice 2")) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                            contentDescription = if (state.lowerVoice == null) {
                                tr("Ajouter une deuxième voix", "Add a second voice")
                            } else {
                                tr("Deuxième voix activée. La retirer", "Second voice on. Remove it")
                            }
                        },
                    )
                    if (state.lowerVoice != null) {
                        FilterChip(
                            selected = state.activeVoice == 0,
                            onClick = { state = state.selectVoice(0) },
                            label = { Text(tr("Voix 1", "Voice 1")) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics {
                                contentDescription = tr("Écrire sur la voix 1", "Edit voice 1")
                            },
                        )
                        FilterChip(
                            selected = state.activeVoice == 1,
                            onClick = { state = state.selectVoice(1) },
                            label = { Text(tr("Voix 2", "Voice 2")) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics {
                                contentDescription = tr("Écrire sur la voix 2", "Edit voice 2")
                            },
                        )
                    }
                }
            }

            val scorePanel: @Composable (Modifier) -> Unit = { panelModifier ->
                Surface(
                    modifier = panelModifier,
                    shape = RoundedCornerShape(14.dp),
                    color = palette.card,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StaffCanvas(
                            state = state,
                            playingPosition = playingPosition,
                            onSelectCursor = { voice, m, e -> state = state.selectVoice(voice).setCursor(m, e) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            onMoveNote = { state = it },
                            onPreviewPitch = { pitch ->
                                player.playSingleNote(
                                    midi = pitch.midi,
                                    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                    referenceA4Hz = state.tunerReferenceA4Hz,
                                )
                            },
                        )
                        if (!compactLyrics && state.lowerVoice != null) {
                            val lowerIssues = state.lowerVoiceIssues
                            Text(
                                text = tr(
                                    "Voix 2 active${if (state.activeVoice == 1) " (édition)" else ""}.",
                                    "Voice 2 on${if (state.activeVoice == 1) " (editing)" else ""}.",
                                ) + if (lowerIssues.isEmpty()) "" else tr(
                                    " Voix 2 : ${lowerIssues.size} point(s) à revoir, dès la mesure ${lowerIssues.minOf { it.measure } + 1}.",
                                    " Voice 2: ${lowerIssues.size} issue(s) to review, from measure ${lowerIssues.minOf { it.measure } + 1}.",
                                ),
                                color = palette.muted,
                                fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        if (!compactLyrics) {
                            HorizontalDivider(color = palette.divider)
                            VerifierBar(
                                state = state,
                                player = player,
                                onStopMainPlayback = { stopPlayback() },
                                onComplete = { issue, extend -> state = state.completeMeasure(issue, extend) },
                                onAdaptRange = { shift -> state = state.adaptRangeOctave(shift) },
                            )
                        }
                    }
                }

            }
            val controls: @Composable ColumnScope.() -> Unit = {
                if (!compactLyrics) {
                    // Barre de tempo compacte + déplacement du curseur
                    Row(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Tempo ${state.tempoBpm}", fontSize = 12.sp, color = palette.muted, modifier = Modifier.width(72.dp))
                        Slider(
                            value = state.tempoBpm.toFloat(),
                            onValueChange = { state = state.setTempo(it.roundToInt()) },
                            valueRange = 50f..160f,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { state = state.moveCursorLeft() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Curseur gauche", "Cursor left"))
                        }
                        IconButton(
                            onClick = { state = state.moveCursorRight() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Curseur droit", "Cursor right"))
                        }
                        val backspaceInteraction = remember { MutableInteractionSource() }
                        val isBackspacePressed by backspaceInteraction.collectIsPressedAsState()
                        val latestDelete by rememberUpdatedState { state = state.deleteAtCursor() }
                        // Appui simple : une note (action TalkBack nommée) ; appui maintenu : effacement en continu.
                        LaunchedEffect(isBackspacePressed) {
                            if (isBackspacePressed) {
                                delay(360L)
                                while (isBackspacePressed) {
                                    latestDelete()
                                    delay(90L)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    interactionSource = backspaceInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = tr("Supprimer la note avant le curseur", "Delete the note before the cursor"),
                                    onLongClickLabel = tr("Effacer en continu", "Keep deleting"),
                                    // Au toucher, la boucle ci-dessus gère l'appui long ; l'action d'accessibilité supprime une note.
                                    onLongClick = { if (!isBackspacePressed) latestDelete() },
                                    onClick = { latestDelete() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = tr("Supprimer la note. Maintenir l'appui pour effacer en continu.", "Delete the note. Press and hold to keep deleting."),
                            )
                        }
                    }
                }

                if (!lyricsInputMode) {
                    // Barre de durées + silence + point + mesure
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally),
                    ) {
                        DurationToolbar(
                            selectedDuration = state.selectedDuration,
                            dotted = state.dotted,
                            onSelectDuration = { state = state.setDuration(it) },
                            onToggleDotted = { state = state.toggleDotted() },
                            onInsertRest = { state = state.insertRest() },
                            onAddMeasure = { state = state.addMeasure() },
                        )
                    }

                    // Mini clavier piano pour saisie directe avec retour sonore immédiat
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally),
                    ) {
                        var keyboardOctaves by remember { mutableStateOf(prefs.keyboardOctaves) }
                        PianoKeyboard(
                            baseOctave = baseOctave,
                            octavesChoice = keyboardOctaves,
                            onChooseOctaves = {
                                keyboardOctaves = it
                                prefs.keyboardOctaves = it
                                if (it == 2) baseOctave = baseOctave.coerceAtMost(5)
                            },
                            onShiftOctave = { delta -> baseOctave = (baseOctave + delta).coerceIn(1, 6) },
                            onKeyPressed = { pitch ->
                                player.playSingleNote(
                                    midi = state.soundingPitchFor(pitch).midi,
                                    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                    referenceA4Hz = state.tunerReferenceA4Hz,
                                )
                                state = state.insertDisplayedNote(pitch)
                            },
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally),
                    ) {
                        LyricsInputBar(
                            state = state,
                            onCommitLyric = { lyric -> state = state.setNoteLyricBeforeCursor(lyric) },
                            onToggleBreath = { state = state.toggleBreathMarkBeforeCursor() },
                            onPrevNote = { state = state.moveToPreviousNote() },
                            onNextNote = { state = state.moveToNextNote() },
                            onSwitchToNotes = { lyricsInputMode = false },
                            onFieldFocusChange = { lyricsFieldFocused = it },
                            compact = compactLyrics,
                            singleRow = compactLyrics && windowWidth >= 600.dp,
                        )
                    }
                }
            }

            val wideEditor = !compactLyrics && (
                windowWidth >= 900.dp || (windowWidth >= 640.dp && windowHeight in 1.dp..460.dp)
            )
            if (wideEditor) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    scorePanel(Modifier.weight(1f).fillMaxHeight())
                    Column(
                        modifier = Modifier
                            .width((windowWidth * 0.44f).coerceIn(280.dp, 520.dp))
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = controls,
                    )
                }
            } else {
                scorePanel(Modifier.fillMaxWidth().weight(1f))
                controls()
            }
        }
    }

    if (showKeyDialog) {
        KeyAndTransposeDialog(
            original = state,
            onDismiss = { showKeyDialog = false },
            onApply = {
                state = it
                showKeyDialog = false
            },
        )
    }

    if (showInstrumentDialog) {
        InstrumentDialog(
            current = state.instrument,
            onSelect = { inst ->
                state = state.setInstrument(inst)
                if (persistenceEnabled) prefs.preferredInstrumentId = inst?.id
                if (inst != null) {
                    baseOctave = when (inst.id) {
                        "bass_electric", "contrabass" -> 1
                        "voice_bass", "trombone" -> 2
                        "voice_tenor", "harp_celtic", "guitar", "horn_f", "sax_baritone" -> 3
                        else -> 4
                    }
                }
                showInstrumentDialog = false
            },
            onDismiss = { showInstrumentDialog = false },
        )
    }

    if (showFormatsDialog) {
        FormatsDialog(
            state = state,
            exporter = exporter,
            startInImport = formatsStartInImport,
            onUpdateState = {
                openContent(it)
                showFormatsDialog = false
            },
            onDismiss = { showFormatsDialog = false },
        )
    }

    if (showRehearsalDialog) {
        RehearsalDialog(
            state = state,
            player = player,
            onUpdateState = { state = it },
            onDismiss = { showRehearsalDialog = false },
        )
    }

    if (showLyricDialog) {
        val targetNote = state.noteBeforeCursor
        if (targetNote != null) {
            LyricAndBreathDialog(
                note = targetNote,
                onSave = { lyric, breath ->
                    var updated = state.setNoteLyricBeforeCursor(lyric)
                    if (updated.noteBeforeCursor?.breathMark != breath) {
                        updated = updated.toggleBreathMarkBeforeCursor()
                    }
                    state = updated
                    showLyricDialog = false
                },
                onDismiss = { showLyricDialog = false },
            )
        } else {
            showLyricDialog = false
        }
    }

    if (showTunerDialog && micPermission.granted) {
        TunerDialog(
            referenceA4Hz = state.tunerReferenceA4Hz,
            onDismiss = { showTunerDialog = false },
        )
    }

    if (showMicDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showMicDeniedDialog = false },
            title = { Text(tr("Micro refusé", "Microphone denied")) },
            text = { Text(tr("L'accordeur et « Fredonner » ont besoin du micro. Vous pouvez l'autoriser dans les réglages du système.", "The tuner and “Hum” need the microphone. You can allow it in the system settings.")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMicDeniedDialog = false
                        micPermission.openSettings()
                    },
                ) { Text(tr("Réglages système", "System settings")) }
            },
            dismissButton = { TextButton(onClick = { showMicDeniedDialog = false }) { Text(tr("Fermer", "Close")) } },
        )
    }

    if (showHumDialog && micPermission.granted) {
        HumDialog(
            state = state,
            player = player,
            onStopMainPlayback = { stopPlayback() },
            onApplyMelody = { transcribed, bpm ->
                state = state.applyTranscribedMelody(transcribed, bpm)
                showHumDialog = false
            },
            onDismiss = { showHumDialog = false },
        )
    }

    if (showPlayAlong && micPermission.granted) {
        PlayAlongDialog(
            state = state,
            player = player,
            onStopMainPlayback = { stopPlayback() },
            onWorkLoop = { loop ->
                val looped = state.setLoopRange(loop.startMeasure, loop.endMeasure).setPlaybackSpeed(loop.speedFactor)
                state = if (looped.loopEnabled) looped else looped.toggleLoop()
                showPlayAlong = false
            },
            onDismiss = { showPlayAlong = false },
        )
    }

    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDialog = false },
            title = { Text(tr("Effacer la portée ?", "Clear the staff?")) },
            text = { Text(tr("Toutes les notes saisies seront supprimées (vous pourrez encore utiliser Annuler).", "All entered notes will be deleted (you can still use Undo).")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        stopPlayback()
                        state = state.clearAll()
                        showConfirmClearDialog = false
                    },
                ) { Text(tr("Effacer", "Clear")) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }) { Text(tr("Annuler", "Cancel")) }
            },
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            referenceA4Hz = state.tunerReferenceA4Hz,
            onChangeReferenceA4 = { hz -> state = state.setTunerReferenceA4Hz(hz) },
            micPermission = micPermission,
            languagePref = languagePref,
            onChangeLanguage = {
                languagePref = it
                prefs.language = it
                Strings.language = AppLanguage.fromPreference(it)
            },
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showLibraryScreen) {
        ScoreLibraryScreen(
            currentState = state,
            currentScoreId = currentScoreId,
            entries = libraryEntries,
            deletedEntries = deletedEntries,
            loadVersions = libraryRepository::versions,
            onSaveCurrent = { titleInput, asNew ->
                val updated = state.copy(title = titleInput.trim())
                if (asNew) {
                    switchTo(CurrentScore(libraryRepository.newId(), updated))
                } else {
                    currentScoreId = currentScoreId ?: libraryRepository.newId()
                    state = updated
                    persist()
                }
                refreshLibrary()
            },
            onOpenEntry = { entry ->
                // La partition ouverte reste telle qu'à l'écran : la liste peut être en retard.
                if (entry.id == currentScoreId || switchTo(CurrentScore(entry.id, entry.state))) {
                    showLibraryScreen = false
                }
            },
            onNewScore = {
                if (switchTo(CurrentScore(null, EditorState(instrument = prefs.preferredInstrumentId?.let(Instruments::byId))))) {
                    showLibraryScreen = false
                }
            },
            onDeleteEntry = { entry ->
                val wasOpen = entry.id == currentScoreId
                val blank = EditorState(instrument = prefs.preferredInstrumentId?.let(Instruments::byId))
                val result = autosaver.delete(entry.id, CurrentScore(currentScoreId, state), blank)
                if (!result.saved) {
                    libraryError = tr("La partition n’a pas été mise à la corbeille. Vérifiez l’espace disponible, puis réessayez.", "The score was not moved to the trash. Check the available storage, then try again.")
                } else if (wasOpen && applyResult(result)) {
                    stopPlayback()
                    state = result.score.state
                }
                refreshLibrary()
            },
            onRestoreVersion = { version ->
                val result = autosaver.openVersion(CurrentScore(currentScoreId, state), version)
                if (applyResult(result)) {
                    stopPlayback()
                    state = result.score.state
                    showLibraryScreen = false
                }
                refreshLibrary()
            },
            onRestoreDeleted = { entry ->
                if (!libraryRepository.restoreDeleted(entry.id)) {
                    libraryError = tr("Restauration impossible. La partition reste dans la corbeille. Vérifiez l’espace disponible, puis réessayez.", "Could not restore. The score stays in the trash. Check the available storage, then try again.")
                }
                refreshLibrary()
            },
            onDeleteForever = { entry ->
                if (!libraryRepository.deleteForever(entry.id)) {
                    libraryError = tr("Suppression impossible. La partition reste dans la corbeille.", "Could not delete. The score stays in the trash.")
                }
                refreshLibrary()
            },
            onDismiss = { showLibraryScreen = false },
        )
    }

    libraryError?.let { message ->
        AlertDialog(
            onDismissRequest = { libraryError = null },
            title = { Text(tr("Action impossible", "Action not possible")) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { libraryError = null }) { Text(tr("Fermer", "Close")) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScoreLibraryScreen(
    currentState: EditorState,
    currentScoreId: String?,
    entries: List<SavedScoreEntry>,
    deletedEntries: List<SavedScoreEntry>?,
    loadVersions: (id: String) -> List<ScoreVersion>?,
    onSaveCurrent: (title: String, asNew: Boolean) -> Unit,
    onOpenEntry: (SavedScoreEntry) -> Unit,
    onNewScore: () -> Unit,
    onDeleteEntry: (SavedScoreEntry) -> Unit,
    onRestoreVersion: (ScoreVersion) -> Unit,
    onRestoreDeleted: (SavedScoreEntry) -> Unit,
    onDeleteForever: (SavedScoreEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var titleDraft by remember(currentScoreId, currentState.title) {
        mutableStateOf(currentState.title)
    }
    var pendingDelete by remember { mutableStateOf<SavedScoreEntry?>(null) }
    var pendingPurge by remember { mutableStateOf<SavedScoreEntry?>(null) }
    var historyId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleted by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.paper,
    ) {
        Scaffold(
            containerColor = palette.paper,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.paper,
                        titleContentColor = palette.ink,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = tr("Fermer", "Close"))
                        }
                    },
                    title = {
                        Text(
                            text = tr("Mes partitions", "My scores"),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 19.sp,
                        )
                    },
                    actions = {
                        TextButton(onClick = onNewScore) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = palette.sage,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Nouvelle", "New"), color = palette.sage, fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.sage.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (currentScoreId != null) tr("Partition ouverte (enregistrement automatique)", "Open score (saved automatically)") else tr("Partition en cours", "Current score"),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = palette.sage,
                        )
                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            label = { Text(tr("Titre de la partition", "Score title")) },
                            placeholder = { Text(tr("Ex. Valse en La mineur", "E.g. Waltz in A minor")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = { onSaveCurrent(titleDraft, false) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.sage),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (currentScoreId != null) tr("Mettre à jour", "Update") else tr("Enregistrer", "Save"))
                            }
                            if (currentScoreId != null) {
                                OutlinedButton(
                                    onClick = { onSaveCurrent(titleDraft, true) },
                                ) {
                                    Text(tr("Copie", "Copy"))
                                }
                            }
                        }
                    }
                }

                Text(
                    text = tr("Partitions enregistrées (${entries.size})", "Saved scores (${entries.size})"),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = palette.ink,
                )

                if (entries.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.muted.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = tr("Aucune partition enregistrée pour l'instant. Donnez un titre ci-dessus puis touchez « Enregistrer ».", "No saved score yet. Enter a title above, then tap “Save”."),
                            color = palette.muted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    entries.forEach { entry ->
                        val isOpen = entry.id == currentScoreId
                        val s = entry.state
                        val subtitle = buildString {
                            append(formatKeyLabel(s.displayedMelody.key))
                            append(" · ")
                            append("${s.melody.time.beats}/${s.melody.time.unit}")
                            append(" · ")
                            val count = s.melody.measures.size
                            append(if (count > 1) tr("$count mesures", "$count measures") else tr("1 mesure", "1 measure"))
                            s.instrument?.let {
                                append(" · ")
                                append(instrumentLabel(it))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            border = BorderStroke(
                                width = if (isOpen) 1.5.dp else 1.dp,
                                color = if (isOpen) palette.sage else palette.muted.copy(alpha = 0.2f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenEntry(entry) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = s.title.ifBlank { tr("Sans titre", "Untitled") },
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isOpen) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = palette.sage.copy(alpha = 0.14f),
                                            ) {
                                                Text(
                                                    text = tr("Ouverte", "Open"),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.sage,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = subtitle,
                                        fontSize = 12.sp,
                                        color = palette.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { historyId = entry.id }) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = tr("Historique de ${s.title.ifBlank { "Sans titre" }}", "History of ${s.title.ifBlank { "Untitled" }}"),
                                        tint = palette.sage,
                                    )
                                }
                                IconButton(onClick = { pendingDelete = entry }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = tr("Mettre à la corbeille ${s.title.ifBlank { "Sans titre" }}", "Move ${s.title.ifBlank { "Untitled" }} to the trash"),
                                        tint = palette.warnRed,
                                    )
                                }
                            }
                        }
                    }
                }

                if (deletedEntries == null) {
                    Text(
                        text = tr("La corbeille ne peut pas être lue pour le moment. Fermez puis rouvrez cet écran.", "The trash cannot be read right now. Close and reopen this screen."),
                        color = palette.muted,
                        fontSize = 14.sp,
                    )
                } else if (deletedEntries.isNotEmpty()) {
                    TextButton(onClick = { showDeleted = !showDeleted }) {
                        Text(
                            text = if (showDeleted) {
                                tr("Masquer la corbeille (${deletedEntries.size})", "Hide the trash (${deletedEntries.size})")
                            } else {
                                tr("Afficher la corbeille (${deletedEntries.size})", "Show the trash (${deletedEntries.size})")
                            },
                            color = palette.sage,
                        )
                    }
                    if (showDeleted) {
                        deletedEntries.forEach { entry ->
                            val name = entry.state.title.ifBlank { tr("Sans titre", "Untitled") }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.muted.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = palette.ink)
                                    Text(scoreSummary(entry.state), fontSize = 12.sp, color = palette.muted)
                                    TextButton(onClick = { onRestoreDeleted(entry) }) {
                                        Text(tr("Restaurer", "Restore"), color = palette.sage)
                                    }
                                    TextButton(onClick = { pendingPurge = entry }) {
                                        Text(tr("Supprimer définitivement", "Delete permanently"), color = palette.warnRed)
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

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Mettre à la corbeille ?", "Move to the trash?")) },
            text = {
                Text(tr("Vous pourrez restaurer « ${target.state.title.ifBlank { "Sans titre" }} » depuis la corbeille.", "You can restore “${target.state.title.ifBlank { "Untitled" }}” from the trash."))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(target)
                        pendingDelete = null
                    },
                ) {
                    Text(tr("Mettre à la corbeille", "Move to the trash"), color = palette.warnRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(tr("Annuler", "Cancel"))
                }
            },
        )
    }

    pendingPurge?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPurge = null },
            title = { Text(tr("Supprimer définitivement ?", "Delete permanently?")) },
            text = {
                Text(tr("« ${target.state.title.ifBlank { "Sans titre" }} » et son historique seront effacés. Impossible d’annuler.", "“${target.state.title.ifBlank { "Untitled" }}” and its history will be erased. This cannot be undone."))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteForever(target)
                        pendingPurge = null
                    },
                ) {
                    Text(tr("Supprimer définitivement", "Delete permanently"), color = palette.warnRed)
                }
            },
            dismissButton = { TextButton(onClick = { pendingPurge = null }) { Text(tr("Annuler", "Cancel")) } },
        )
    }

    historyId?.let { id ->
        val versions = remember(id, entries) { loadVersions(id) }
        val now = remember(id) { epochMillis() }
        AlertDialog(
            onDismissRequest = { historyId = null },
            title = { Text(tr("Historique", "History")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when {
                        versions == null -> Text(tr("L’historique ne peut pas être lu pour le moment.", "The history cannot be read right now."))
                        versions.isEmpty() -> Text(
                            tr("Aucune version antérieure. Fredonne en garde quand le contenu change, ", "No earlier version. Fredonne keeps one when the content changes, ") +
                                tr("en les espaçant d’au moins 10 minutes sauf effacement important.", "at least 10 minutes apart unless a large part is erased."),
                        )
                        else -> {
                            Text(tr("Restaurer ouvre une copie : la partition actuelle est conservée.", "Restoring opens a copy: the current score is kept."))
                            versions.forEach { version ->
                                HorizontalDivider()
                                Column {
                                    Text(
                                        text = tr("Avant la modification faite ${formatAge(now, version.archivedAtMs)}", "Before the change made ${formatAge(now, version.archivedAtMs)}"),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(version.state.title.ifBlank { tr("Sans titre", "Untitled") }, fontSize = 13.sp)
                                    Text(scoreSummary(version.state), fontSize = 12.sp, color = palette.muted)
                                    TextButton(
                                        onClick = {
                                            historyId = null
                                            onRestoreVersion(version)
                                        },
                                    ) {
                                        Text(tr("Restaurer en copie", "Restore as a copy"), color = palette.sage)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyId = null }) { Text(tr("Fermer", "Close")) } },
        )
    }
}

private fun scoreSummary(state: EditorState): String {
    val measures = state.melody.measures.size
    val notes = state.noteCount
    return "$measures ${if (measures > 1) "mesures" else "mesure"} · " +
        "$notes ${if (notes > 1) "notes" else "note"} · tempo ${state.tempoBpm}"
}

@Composable
private fun StaffCanvas(
    state: EditorState,
    playingPosition: Pair<Int, Int>?,
    onSelectCursor: (Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    zoom: Float = 1f,
    editable: Boolean = true,
    onMoveNote: (EditorState) -> Unit = {},
    onPreviewPitch: (Pitch) -> Unit = {},
) {
    val palette = LocalFredonnePalette.current
    val melody = state.displayedMelody
    val lowerMelody = state.displayedLowerVoice
    val issues = state.issues
    val lowerIssues = if (lowerMelody != null) state.lowerVoiceIssues else emptyList()
    val textMeasurer = rememberTextMeasurer()
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val density = LocalDensity.current

    // Interligne : toutes les cotes de la portée en dérivent.
    val lineSpacingDp = (if (isLargeScreen()) 14.dp else 10.dp) * zoom
    val lineSpacing = with(density) { lineSpacingDp.toPx() }
    val staffScale = lineSpacingDp / 10.dp
    val clef = Clef.resolveFor(melody, state.instrument)
    val header = remember(clef, melody.key.fifths) { StaffHeader(clef, melody.key.fifths) }
    val lowerClef = lowerMelody?.let { Clef.resolveFor(it, state.instrument) }
    val lowerKeyFifths = lowerMelody?.key?.fifths
    val lowerHeader = remember(lowerClef, lowerKeyFifths) {
        if (lowerClef != null && lowerKeyFifths != null) StaffHeader(lowerClef, lowerKeyFifths) else null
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

    // Les signes musicaux suivent la portée ; les textes suivent aussi la taille de police du système.
    fun glyphStyle(em: Float, color: Color, family: FontFamily = FontFamily.Default) = TextStyle(
        color = color,
        fontSize = with(density) { (lineSpacing * em).toSp() },
        fontFamily = family,
        fontWeight = FontWeight.Bold,
    )
    fun labelStyle(em: Float, color: Color, weight: FontWeight = FontWeight.Medium) = TextStyle(
        color = color,
        fontSize = (lineSpacingDp.value * em).sp,
        fontWeight = weight,
    )
    fun measureText(text: String, style: TextStyle) =
        textMeasurer.measure(text = text, style = style, softWrap = false, maxLines = 1)

    val beatsLayout = measureText("${melody.time.beats}", glyphStyle(2.6f, palette.ink))
    val unitLayout = measureText("${melody.time.unit}", glyphStyle(2.6f, palette.ink))
    val timeWidth = maxOf(beatsLayout.size.width, unitLayout.size.width).toFloat()
    val staffStartX = lineSpacing * 0.8f
    val clefX = staffStartX + lineSpacing * 0.35f
    val timeX = clefX + maxOf(header.width, lowerHeader?.width ?: 0f) * lineSpacing
    val clefAreaPx = timeX + timeWidth + lineSpacing * 0.5f

    // Hauteur d'une ligne : place réservée aux notes réellement présentes, puis aux paroles sous la portée.
    val lyricStyle = labelStyle(1.2f, palette.ink)
    val pedalStyle = labelStyle(1.1f, palette.warnAmber, FontWeight.Bold)
    val numberStyle = labelStyle(1f, palette.muted, FontWeight.Normal)
    val numberHeight = measureText("123", numberStyle).size.height
    fun staffMetrics(staffMelody: Melody, staffClef: Clef, voiceIssues: List<Issue>, withNumbers: Boolean): StaffMetrics {
        val notePositions = staffMelody.measures.flatMap { it.events }
            .filterIsInstance<Note>()
            .map { it.pitch.diatonic - staffClef.bottomLinePitch.diatonic }
        val highestPosition = notePositions.maxOrNull() ?: 0
        val lowestPosition = notePositions.minOrNull() ?: 0
        // Distances mesurées depuis la ligne supérieure (au-dessus) et la ligne inférieure (en dessous).
        val above = lineSpacing * maxOf(2f, (highestPosition - 8) * 0.5f + 1.65f) + if (withNumbers) numberHeight else 0
        val lyric = lineSpacing * maxOf(2f, -lowestPosition * 0.5f + 1.6f)
        val pedal = lyric + measureText("Ag", lyricStyle).size.height
        val textBottom = if (voiceIssues.any { it is PedalChangeRequired }) {
            pedal + measureText("Ag", pedalStyle).size.height
        } else {
            pedal
        }
        val warning = textBottom + lineSpacing * 0.35f
        return StaffMetrics(above, lyric, pedal, textBottom, warning, maxOf(lineSpacing * 3f, warning + lineSpacing * 0.5f))
    }
    val upperMetrics = staffMetrics(melody, clef, issues, withNumbers = true)
    val spaceAbove = upperMetrics.spaceAbove
    val lowerMetrics = if (lowerMelody != null && lowerClef != null) {
        staffMetrics(lowerMelody, lowerClef, lowerIssues, withNumbers = false)
    } else {
        null
    }
    val upperBand = StaffBand(upperMetrics.spaceAbove, upperMetrics.spaceBelow)
    val systemHeightPx = systemHeight(lineSpacing, upperBand, lowerMetrics?.let { StaffBand(it.spaceAbove, it.spaceBelow) })
    val lowerOffsetPx = lowerBlockOffset(lineSpacing, upperBand)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val eventStepPx = with(density) { 42.dp.toPx() } * staffScale
        val measurePadPx = with(density) { 20.dp.toPx() } * staffScale
        val minMeasureWidthPx = with(density) { 112.dp.toPx() } * staffScale
        val rightMarginPx = with(density) { 16.dp.toPx() }

        // Découpage automatique en lignes de portée (systèmes) dès qu'une mesure dépasse la largeur de l'écran
        val systemLayouts = remember(
            melody,
            lowerMelody,
            viewportWidthPx,
            clefAreaPx,
            eventStepPx,
            measurePadPx,
            minMeasureWidthPx,
            rightMarginPx,
            lyricStyle,
            textMeasurer,
        ) {
            val usableLineWidth = (viewportWidthPx - clefAreaPx - rightMarginPx).coerceAtLeast(minMeasureWidthPx)

            data class RawMeasureSpec(
                val index: Int,
                val eventSteps: List<Float>,
                val ownWidth: Float,
                val lowerSteps: List<Float>?,
                val lowerOwnWidth: Float,
                val naturalWidth: Float,
            )

            // Pas entre événements et largeur propre de chaque mesure d'une voix.
            fun stepsOf(staffMelody: Melody, mIdx: Int): Pair<List<Float>, Float> {
                val measure = staffMelody.measures.getOrNull(mIdx) ?: Measure(emptyList())
                val steps = measure.events.map { event ->
                    val lyric = (event as? Note)?.lyric?.trim().orEmpty()
                    val lyricWidth = if (lyric.isEmpty()) 0f else measureText(lyric, lyricStyle).size.width.toFloat()
                    maxOf(
                        eventStepPx * MusicTheory.gourlaySpacingFactor(event.length),
                        lineSpacing * 3.1f,
                        lyricWidth + lineSpacing * 0.6f,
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
                // Si la ligne comporte plusieurs mesures ou remplit plus de 75 % de la largeur, on l'étire jusqu'à la marge droite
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
                    // Une voix plus étroite que la largeur commune répartit ses événements sur toute la mesure.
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

        // Une mesure dense peut dépasser la fenêtre sans comprimer ses paroles.
        val canvasWidth = maxOf(viewportWidthPx, (systemLayouts.maxOfOrNull {
            it.measures.last().endX
        } ?: 0f) + rightMarginPx)
        val canvasWidthDp = with(density) { canvasWidth.toDp() }

        // Une mélodie courte est centrée (un peu au-dessus du milieu) plutôt que collée en haut.
        val systemsHeightPx = systemLayouts.size * systemHeightPx
        val bottomPadPx = lineSpacing * 0.6f
        val contentTopPx = ((viewportHeightPx - systemsHeightPx - bottomPadPx) * 0.4f).coerceAtLeast(0f)
        val totalCanvasHeightDp = with(density) {
            (contentTopPx + systemsHeightPx + bottomPadPx).toDp()
        }

        // Autoscroll vertical vers la ligne de portée active lors de la saisie, de la lecture
        // ou quand la hauteur visible change (clavier système).
        val activeMeasureIndex = playingPosition?.first ?: state.cursorMeasure
        val activeEventIndex = playingPosition?.second ?: state.cursorEventIndex
        LaunchedEffect(activeMeasureIndex, activeEventIndex, systemLayouts, viewportWidthPx) {
            val layout = systemLayouts.firstNotNullOfOrNull { row ->
                row.measures.firstOrNull { it.index == activeMeasureIndex }
            } ?: return@LaunchedEffect
            withFrameNanos { }
            val focusXs = if (playingPosition == null && lowerMelody != null && state.activeVoice == 1) {
                layout.lowerEventXs.orEmpty()
            } else {
                layout.eventXs
            }
            val focus = focusXs.getOrNull(activeEventIndex)
                ?: focusXs.lastOrNull() ?: layout.startX
            val left = horizontalScrollState.value
            val margin = minOf(viewportWidthPx / 4f, eventStepPx)
            if (layout.endX <= viewportWidthPx) {
                horizontalScrollState.scrollTo(0)
            } else if (focus < left + margin || focus > left + viewportWidthPx - margin) {
                horizontalScrollState.scrollTo((focus - viewportWidthPx / 2f).roundToInt().coerceAtLeast(0))
            }
        }
        LaunchedEffect(
            activeMeasureIndex,
            activeEventIndex,
            systemLayouts.size,
            systemHeightPx,
            viewportHeightPx,
        ) {
            val activeSystemIdx = systemLayouts.indexOfFirst { sys ->
                sys.measures.any { it.index == activeMeasureIndex }
            }
            if (activeSystemIdx >= 0) {
                // Attend la mise en page : la course de défilement dépend de la nouvelle hauteur.
                withFrameNanos { }
                val sysTop = contentTopPx + activeSystemIdx * systemHeightPx
                var top = sysTop
                var bottom = sysTop + systemHeightPx
                if (systemHeightPx > viewportHeightPx) {
                    // Ligne plus haute que la zone visible : portée et paroles en priorité.
                    val onLower = playingPosition == null && lowerMetrics != null && state.activeVoice == 1
                    val staff = if (onLower) lowerMetrics!! else upperMetrics
                    val staffOrigin = sysTop + if (onLower) lowerOffsetPx else 0f
                    top = staffOrigin + staff.spaceAbove - lineSpacing
                    bottom = staffOrigin + staff.spaceAbove + lineSpacing * 4f + staff.textBottomOffset
                    if (bottom - top > viewportHeightPx) top = bottom - viewportHeightPx
                }
                val viewTop = verticalScrollState.value
                val viewBottom = viewTop + viewportHeightPx.roundToInt()
                if (bottom.roundToInt() > viewBottom) {
                    verticalScrollState.animateScrollTo((bottom - viewportHeightPx).roundToInt().coerceAtLeast(0))
                } else if (top.roundToInt() < viewTop) {
                    verticalScrollState.animateScrollTo(top.roundToInt().coerceAtLeast(0))
                }
            }
        }

        // Note « sélectionnée » : celle qui précède le curseur d'insertion (dernière saisie ou touchée).
        val currentState by rememberUpdatedState(state)
        val currentLayouts by rememberUpdatedState(systemLayouts)
        val currentOnMoveNote by rememberUpdatedState(onMoveNote)
        val currentOnPreviewPitch by rememberUpdatedState(onPreviewPitch)
        fun selectedNoteIndex(s: EditorState): Int? {
            // Le glisser et les actions de déplacement ne concernent que la voix 1 : pas pendant l'édition de la voix 2.
            if (s.activeVoice == 1) return null
            val idx = s.cursorEventIndex - 1
            val note = s.displayedMelody.measures.getOrNull(s.cursorMeasure)?.events?.getOrNull(idx)
            return if (note is Note) idx else null
        }
        fun selectedNoteCenter(s: EditorState): Offset? {
            val idx = selectedNoteIndex(s) ?: return null
            val note = s.displayedMelody.measures[s.cursorMeasure].events[idx] as Note
            val system = currentLayouts.firstOrNull { sys -> sys.measures.any { it.index == s.cursorMeasure } } ?: return null
            val x = system.measures.first { it.index == s.cursorMeasure }.eventXs.getOrNull(idx) ?: return null
            val bottomLineY = contentTopPx + system.systemIndex * systemHeightPx + spaceAbove + 4 * lineSpacing
            return Offset(x, bottomLineY - (note.pitch.diatonic - clef.bottomLinePitch.diatonic) * lineSpacing / 2f)
        }
        fun moveSelectedByDegrees(degrees: Int): Boolean {
            val s = currentState
            val idx = selectedNoteIndex(s) ?: return false
            val moved = s.movePitchByDegrees(s.cursorMeasure, idx, degrees)
            if (moved === s) return false
            currentOnMoveNote(moved)
            (moved.melody.measures[moved.cursorMeasure].events[idx] as? Note)?.let { currentOnPreviewPitch(it.pitch) }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(verticalScrollState)
                .horizontalScroll(horizontalScrollState),
        ) {
            Canvas(
                modifier = Modifier
                    .width(canvasWidthDp)
                    .height(totalCanvasHeightDp)
                    .semantics { customActions = selectedNoteActions }
                    .then(if (editable) Modifier.pointerInput(lineSpacing, systemHeightPx, contentTopPx, spaceAbove, clef) {
                        // Glisser vertical depuis la tête de la note sélectionnée ; ailleurs, le défilement garde la main.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val origin = currentState
                            val center = selectedNoteCenter(origin) ?: return@awaitEachGesture
                            val reach = lineSpacing * 1.3f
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
                                // Chaque pas repart de l'état initial : un seul pas d'annulation par geste.
                                val moved = if (degrees == 0) origin else origin.movePitchByDegrees(origin.cursorMeasure, idx, degrees)
                                applied = degrees
                                currentOnMoveNote(moved)
                                (moved.melody.measures[moved.cursorMeasure].events[idx] as? Note)
                                    ?.let { currentOnPreviewPitch(it.pitch) }
                            }
                            follow()
                            verticalDrag(slop.id) { change ->
                                travelled = change.position.y - down.position.y
                                change.consume()
                                follow()
                            }
                        }
                    } else Modifier)
                    .then(if (editable) Modifier.pointerInput(systemLayouts, melody, lowerMelody, systemHeightPx, contentTopPx, lowerOffsetPx) {
                        detectTapGestures { offset ->
                            val sysIdx = ((offset.y - contentTopPx) / systemHeightPx).toInt()
                                .coerceIn(0, (systemLayouts.size - 1).coerceAtLeast(0))
                            val system = systemLayouts.getOrNull(sysIdx)
                            val tappedVoice = if (lowerMelody != null && offset.y - contentTopPx - sysIdx * systemHeightPx >= lowerOffsetPx) 1 else 0
                            val clickedMeasure = system?.measures?.firstOrNull { offset.x in it.startX..it.endX }
                                ?: system?.measures?.lastOrNull()
                            if (clickedMeasure != null) {
                                val events = if (tappedVoice == 1) clickedMeasure.lowerEventXs.orEmpty() else clickedMeasure.eventXs
                                val targetEvent = if (events.isEmpty()) {
                                    0
                                } else {
                                    var idx = events.indexOfFirst { offset.x < it }
                                    if (idx == -1) idx = events.size
                                    idx
                                }
                                onSelectCursor(tappedVoice, clickedMeasure.index, targetEvent)
                            }
                        }
                    } else Modifier),
            ) {
                val stepHalf = lineSpacing / 2f
                val thinStroke = lineSpacing * 0.1f
                // Dessine une portée : voix 0 (voix 1, origine verticale [sysTopOffset]) ou voix 1 (voix 2, sous la première).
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

                    fun yForPitch(pitch: Pitch): Float {
                        val delta = pitch.diatonic - bottomLineDiatonic
                        return bottomLineY - delta * stepHalf
                    }

                    // 5 lignes de la portée pour ce système
                    for (line in 0..4) {
                        val y = staffTop + line * lineSpacing
                        drawLine(
                            color = palette.ink.copy(alpha = 0.78f),
                            start = Offset(staffStartX, y),
                            end = Offset(systemEndX, y),
                            strokeWidth = thinStroke,
                        )
                    }

                    // Barre de début de système
                    drawLine(
                        color = palette.sage.copy(alpha = 0.85f),
                        start = Offset(staffStartX, staffTop),
                        end = Offset(staffStartX, bottomLineY),
                        strokeWidth = lineSpacing * 0.13f,
                    )

                    // Clé (Sol, Sol 8vb, Fa, Ut 3 ou Ut 4) + armure + chiffrage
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

                    // Mesures, barres, notes, silences et curseur
                    system.measures.forEach { layout ->
                        val measure = staffMelody.measures.getOrNull(layout.index) ?: return@forEach
                        val measureIssues = staffIssues.filter { it.measure == layout.index }
                        val hasLengthIssue = measureIssues.any { it is MeasureTooShort || it is MeasureTooLong }

                        if (hasLengthIssue && measure.events.isNotEmpty()) {
                            drawLine(
                                color = palette.warnAmber.copy(alpha = 0.75f),
                                start = Offset(layout.startX + lineSpacing * 0.2f, bottomLineY + metrics.warningOffset),
                                end = Offset(layout.endX - lineSpacing * 0.2f, bottomLineY + metrics.warningOffset),
                                strokeWidth = lineSpacing * 0.18f,
                            )
                        }

                        // Barre de mesure à droite
                        drawLine(
                            color = palette.ink.copy(alpha = 0.7f),
                            start = Offset(layout.endX, staffTop),
                            end = Offset(layout.endX, bottomLineY),
                            strokeWidth = if (layout.index == staffMelody.measures.lastIndex) lineSpacing * 0.18f else thinStroke,
                        )

                        // Numéro de mesure
                        if (voice == 0) {
                            drawTextOnBaseline(
                                measureText("${layout.index + 1}", numberStyle),
                                layout.startX + lineSpacing * 0.3f,
                                sysTopOffset + numberHeight,
                            )
                        }

                        // Ligatures : sens et extrémité des hampes communs à chaque groupe (axe écran vers le bas).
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
                        measure.events.forEachIndexed { eIdx, event ->
                            val cx = xsOf(layout)[eIdx]
                            val isPlayingNow = voice == 0 && playingPosition == (layout.index to eIdx)
                            val isOutOfRange = measureIssues.any {
                                (it is OutOfRange && it.eventIndex == eIdx) ||
                                    (it is DoubleAlterationOnHarp && it.eventIndex == eIdx)
                            }
                            val isLeverChange = measureIssues.any { it is LeverChangeRequired && it.eventIndex == eIdx }
                            val pedalIssue = measureIssues.filterIsInstance<PedalChangeRequired>().firstOrNull { it.eventIndex == eIdx }

                            when (event) {
                                is Note -> {
                                    val cy = yForPitch(event.pitch)
                                    val noteColor = when {
                                        isPlayingNow -> palette.cursorTeal
                                        isOutOfRange -> palette.warnRed
                                        isLeverChange || pedalIssue != null -> palette.warnAmber
                                        else -> palette.ink
                                    }
                                    val d = event.pitch.diatonic
                                    val rx = lineSpacing * 0.62f
                                    val ry = lineSpacing * 0.44f
                                    // Les lignes supplémentaires dépassent de part et d'autre de la tête.
                                    val ledgerHalfW = rx * 1.55f
                                    val lowLineD = bottomLineDiatonic
                                    val highLineD = bottomLineDiatonic + 8
                                    if (d <= lowLineD - 2) {
                                        var ld = lowLineD - 2
                                        while (ld >= d) {
                                            val ly = bottomLineY - (ld - bottomLineDiatonic) * stepHalf
                                            drawLine(
                                                color = palette.ink,
                                                start = Offset(cx - ledgerHalfW, ly),
                                                end = Offset(cx + ledgerHalfW, ly),
                                                strokeWidth = thinStroke,
                                            )
                                            ld -= 2
                                        }
                                    } else if (d >= highLineD + 2) {
                                        var ld = highLineD + 2
                                        while (ld <= d) {
                                            val ly = bottomLineY - (ld - bottomLineDiatonic) * stepHalf
                                            drawLine(
                                                color = palette.ink,
                                                start = Offset(cx - ledgerHalfW, ly),
                                                end = Offset(cx + ledgerHalfW, ly),
                                                strokeWidth = thinStroke,
                                            )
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

                                    if (isWhole || isHalf) {
                                        drawOval(
                                            color = noteColor,
                                            topLeft = Offset(cx - rx, cy - ry),
                                            size = Size(rx * 2, ry * 2),
                                            style = Stroke(width = lineSpacing * 0.14f),
                                        )
                                    } else {
                                        drawOval(
                                            color = noteColor,
                                            topLeft = Offset(cx - rx, cy - ry),
                                            size = Size(rx * 2, ry * 2),
                                        )
                                    }

                                    if (!isWhole) {
                                        val beamed = beamedStems[eIdx]
                                        val stemUp = beamed?.first ?: (d < bottomLineDiatonic + 4)
                                        val stemInset = lineSpacing * 0.07f
                                        val stemX = if (stemUp) cx + rx - stemInset else cx - rx + stemInset
                                        val stemEndY = beamed?.second
                                            ?: if (stemUp) cy - lineSpacing * 2.75f else cy + lineSpacing * 2.75f
                                        drawLine(noteColor, Offset(stemX, cy), Offset(stemX, stemEndY), strokeWidth = lineSpacing * 0.115f)

                                        val flags = if (beamed == null) flagCount(event.written) else 0
                                        repeat(flags) { f ->
                                            val flagStep = f * lineSpacing * 0.45f
                                            val fy = if (stemUp) stemEndY + flagStep else stemEndY - flagStep
                                            val flagDir = if (stemUp) lineSpacing else -lineSpacing
                                            val path = Path().apply {
                                                moveTo(stemX, fy)
                                                quadraticTo(
                                                    stemX + lineSpacing * 0.65f,
                                                    fy + flagDir * 0.4f,
                                                    stemX + lineSpacing * 0.4f,
                                                    fy + flagDir * 0.9f,
                                                )
                                            }
                                            drawPath(path, color = noteColor, style = Stroke(width = lineSpacing * 0.11f))
                                        }
                                    }

                                    if (event.written.numerator == 3L && event.written.denominator >= 4L) {
                                        drawCircle(
                                            noteColor,
                                            radius = lineSpacing * 0.16f,
                                            center = Offset(cx + rx + lineSpacing * 0.35f, cy - lineSpacing * 0.12f),
                                        )
                                    }

                                    if (pedalIssue != null) {
                                        val pedal = measureText(pedalIssue.pedalLabel, pedalStyle)
                                        drawText(
                                            textLayoutResult = pedal,
                                            topLeft = Offset(cx - pedal.size.width / 2f, bottomLineY + metrics.pedalOffset),
                                        )
                                    }

                                    if (event.breathMark) {
                                        drawText(
                                            textLayoutResult = measureText("'", glyphStyle(2.1f, palette.sage)),
                                            topLeft = Offset(cx + rx + lineSpacing * 0.2f, sysTopOffset),
                                        )
                                    }

                                    val lyricText = event.lyric?.trim().orEmpty()
                                    if (lyricText.isNotEmpty()) {
                                        val lyric = measureText(lyricText, lyricStyle)
                                        drawText(
                                            textLayoutResult = lyric,
                                            topLeft = Offset(cx - lyric.size.width / 2f, bottomLineY + metrics.lyricOffset),
                                        )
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
                                drawPath(path, color = palette.ink)
                            }
                        }

                        // Curseur : tête de lecture sur la note courante pendant l'écoute, ou curseur d'insertion à l'arrêt
                        if (playingPosition != null) {
                            if (voice == 1) {
                            if (playingPosition.first == layout.index) {
                                drawRect(
                                    color = palette.cursorTeal.copy(alpha = 0.1f),
                                    topLeft = Offset(layout.startX, staffTop - lineSpacing * 0.85f),
                                    size = Size(layout.endX - layout.startX, (bottomLineY - staffTop) + lineSpacing * 1.7f),
                                )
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
                                drawLine(
                                    color = palette.cursorTeal,
                                    start = Offset(playX, staffTop - lineSpacing * 0.9f),
                                    end = Offset(playX, bottomLineY + lineSpacing * 0.9f),
                                    strokeWidth = lineSpacing * 0.15f,
                                )
                                drawCircle(
                                    color = palette.cursorTeal,
                                    radius = lineSpacing * 0.22f,
                                    center = Offset(playX, staffTop - lineSpacing * 0.95f),
                                )
                            }
                        } else if (editable && state.cursorMeasure == layout.index && activeStaff == voice) {
                            val cursorX = when {
                                measure.events.isEmpty() -> layout.startX + measurePadPx
                                state.cursorEventIndex == 0 -> xsOf(layout).first() - eventStepPx * 0.42f
                                state.cursorEventIndex >= measure.events.size -> xsOf(layout).last() + eventStepPx * 0.42f
                                else -> (xsOf(layout)[state.cursorEventIndex - 1] + xsOf(layout)[state.cursorEventIndex]) / 2f
                            }
                            drawLine(
                                color = palette.cursorTeal,
                                start = Offset(cursorX, staffTop - lineSpacing * 0.85f),
                                end = Offset(cursorX, bottomLineY + lineSpacing * 0.85f),
                                strokeWidth = lineSpacing * 0.15f,
                            )
                        }
                    }
                }
                systemLayouts.forEach { system ->
                    val sysTopOffset = contentTopPx + system.systemIndex * systemHeightPx
                    drawStaff(0, melody, clef, header, issues, upperMetrics, system, sysTopOffset)
                    if (lowerMelody != null && lowerClef != null && lowerHeader != null && lowerMetrics != null) {
                        val lowerTopOffset = sysTopOffset + lowerOffsetPx
                        drawStaff(1, lowerMelody, lowerClef, lowerHeader, lowerIssues, lowerMetrics, system, lowerTopOffset)
                        // Ligne de début commune aux deux portées
                        drawLine(
                            color = palette.sage.copy(alpha = 0.85f),
                            start = Offset(staffStartX, sysTopOffset + spaceAbove + 4 * lineSpacing),
                            end = Offset(staffStartX, lowerTopOffset + lowerMetrics.spaceAbove),
                            strokeWidth = lineSpacing * 0.13f,
                        )
                    }
                }
            }
            if (lowerMetrics != null) {
                val upperLabel = tr("Portée voix 1", "Voice 1 staff")
                val lowerLabel = tr("Portée voix 2", "Voice 2 staff")
                systemLayouts.forEach { system ->
                    val sysTop = contentTopPx + system.systemIndex * systemHeightPx
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, sysTop.roundToInt()) }
                            .size(canvasWidthDp, with(density) { lowerOffsetPx.toDp() })
                            .semantics { contentDescription = upperLabel },
                    )
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, (sysTop + lowerOffsetPx).roundToInt()) }
                            .size(canvasWidthDp, with(density) { (systemHeightPx - lowerOffsetPx).toDp() })
                            .semantics { contentDescription = lowerLabel },
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTextOnBaseline(layout: TextLayoutResult, x: Float, baselineY: Float) {
    drawText(textLayoutResult = layout, topLeft = Offset(x, baselineY - layout.firstBaseline))
}

private data class MeasureLayout(
    val index: Int,
    val systemIndex: Int,
    val startX: Float,
    val endX: Float,
    val eventXs: List<Float>,
    val lowerEventXs: List<Float>? = null,
)

/** Cotes verticales d'une portée, en pixels depuis le haut de son bloc. */
private class StaffMetrics(
    val spaceAbove: Float,
    val lyricOffset: Float,
    val pedalOffset: Float,
    val textBottomOffset: Float,
    val warningOffset: Float,
    val spaceBelow: Float,
)

private data class SystemLayout(
    val systemIndex: Int,
    val measures: List<MeasureLayout>,
)

private fun describeDuration(value: Fraction): String = when (value) {
    Durations.WHOLE -> tr("une ronde", "a whole note")
    Durations.HALF -> tr("une blanche", "a half note")
    Durations.QUARTER -> tr("une noire", "a quarter note")
    Durations.EIGHTH -> tr("une croche", "an eighth note")
    Durations.SIXTEENTH -> tr("une double croche", "a sixteenth note")
    Durations.THIRTY_SECOND -> tr("une triple croche", "a thirty-second note")
    Durations.dotted(Durations.HALF) -> tr("une blanche pointée", "a dotted half note")
    Durations.dotted(Durations.QUARTER) -> tr("une noire pointée", "a dotted quarter note")
    Durations.dotted(Durations.EIGHTH) -> tr("une croche pointée", "a dotted eighth note")
    else -> tr("$value de ronde", "$value of a whole note")
}

@Composable
private fun VerifierBar(
    state: EditorState,
    player: TonePlayer,
    onStopMainPlayback: () -> Unit,
    onComplete: (MeasureTooShort, Boolean) -> Unit,
    onAdaptRange: (Int) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val issues = state.issues
    val possiblePickup = state.melody.hasPossiblePickup()
    val first = issues.firstOrNull { it is MeasureTooShort && it.measure == state.cursorMeasure }
        ?: issues.firstOrNull { !(possiblePickup && it is MeasureTooShort && it.measure == 0) }
        ?: issues.firstOrNull()
    val shortMeasure = first as? MeasureTooShort
    val completion = shortMeasure?.let { state.melody.measureCompletion(it.measure) }
    val rangeIssue = first as? OutOfRange
    val instrument = state.instrument
    val rangeAdaptation = if (rangeIssue != null && instrument != null) {
        state.melody.suggestRangeAdaptation(instrument)
    } else {
        null
    }
    var showHelp by remember(shortMeasure, state.melody) { mutableStateOf(false) }
    var showRangeHelp by remember(rangeIssue, state.melody, instrument) { mutableStateOf(false) }
    val message = when (first) {
        null -> tr("Mesures et tessiture conformes · ${state.tempoBpm} BPM", "Measures and range are fine · ${state.tempoBpm} BPM")
        is MeasureTooShort -> if (possiblePickup && first.measure == 0) {
            tr("Mesure 1 · Levée possible ou mesure incomplète", "Measure 1 · Possible pickup or incomplete measure")
        } else {
            tr("Mesure ${first.measure + 1} : il manque ${describeDuration(first.missing)}", "Measure ${first.measure + 1}: missing ${describeDuration(first.missing)}")
        }
        is MeasureTooLong -> tr("Mesure ${first.measure + 1} : dépassement de ${first.excess.numerator}/${first.excess.denominator}", "Measure ${first.measure + 1}: over by ${first.excess.numerator}/${first.excess.denominator}")
        is OutOfRange -> tr("Mesure ${first.measure + 1} : note ${if (first.tooLow) "trop grave" else "trop aiguë"} pour l'instrument", "Measure ${first.measure + 1}: note too ${if (first.tooLow) "low" else "high"} for the instrument")
        is DoubleAlterationOnHarp -> tr("Mesure ${first.measure + 1} : double altération impossible à la harpe", "Measure ${first.measure + 1}: double accidental not possible on the harp")
        is LeverChangeRequired -> tr("Mesure ${first.measure + 1} : altération hors armure (changement de levier requis)", "Measure ${first.measure + 1}: accidental outside the key signature (lever change required)")
        is PedalChangeRequired -> tr("Mesure ${first.measure + 1} : pédale ${first.pedalLabel} (toutes les octaves)", "Measure ${first.measure + 1}: pedal ${first.pedalLabel} (all octaves)")
        is ParallelFifths -> tr("Mesure ${first.measure + 1} : quintes parallèles détectées", "Measure ${first.measure + 1}: parallel fifths detected")
        is ParallelOctaves -> tr("Mesure ${first.measure + 1} : octaves parallèles détectées", "Measure ${first.measure + 1}: parallel octaves detected")
        is VoiceCrossing -> tr("Mesure ${first.measure + 1} : croisement de voix", "Measure ${first.measure + 1}: voice crossing")
        is HighRoughnessInterval -> tr("Mesure ${first.measure + 1} : intervalle à forte rugosité acoustique", "Measure ${first.measure + 1}: acoustically harsh interval")
    }
    val textColor = when (first) {
        null -> palette.sage
        is OutOfRange, is ParallelFifths, is ParallelOctaves -> palette.warnRed
        else -> palette.warnAmber
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = message,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (completion != null) {
            TextButton(
                onClick = { showHelp = true },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Aide", "Help")) }
        } else if (rangeAdaptation != null) {
            TextButton(
                onClick = {
                    onStopMainPlayback()
                    showRangeHelp = true
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Aide", "Help")) }
        }
        if (issues.size > 1) {
            Text(
                text = "+${issues.size - 1}",
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    if (showHelp && shortMeasure != null && completion != null) {
        val time = state.melody.time
        val measure = state.melody.measures[shortMeasure.measure]
        val close = { showHelp = false }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(tr("Mesure ${shortMeasure.measure + 1} incomplète", "Measure ${shortMeasure.measure + 1} is incomplete")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("En ${time.beats}/${time.unit}, les notes et les silences doivent ", "In ${time.beats}/${time.unit}, the notes and rests must ") +
                            tr("durer au total ${describeDuration(time.measureLength)}. Il manque ${describeDuration(completion.missing)}.", "add up to ${describeDuration(time.measureLength)}. Missing: ${describeDuration(completion.missing)}."),
                    )
                    if (shortMeasure.measure == 0 && measure.events.isNotEmpty()) {
                        Text(tr("Si le morceau commence par une levée, cette première mesure peut rester courte.", "If the piece starts with a pickup, this first measure can stay short."))
                    }
                    if (shortMeasure.measure == state.cursorMeasure) {
                        Text(tr("Vous pouvez continuer à saisir la mesure et revenir à cette aide ensuite.", "You can keep entering the measure and come back to this help later."))
                    }
                    if (completion.appendedRests != null) {
                        TextButton(onClick = {
                            onComplete(shortMeasure, false)
                            close()
                        }) { Text(tr("Ajouter les silences manquants", "Add the missing rests")) }
                    }
                    if (completion.extendedLastNote != null) {
                        TextButton(onClick = {
                            onComplete(shortMeasure, true)
                            close()
                        }) { Text(tr("Prolonger la dernière note", "Extend the last note")) }
                    }
                    if (completion.appendedRests == null && completion.extendedLastNote == null) {
                        Text(tr("Les valeurs écrites disponibles ne couvrent pas exactement la durée manquante.", "The available note values do not exactly cover the missing duration."))
                    }
                }
            },
            confirmButton = { TextButton(onClick = close) { Text(tr("Fermer", "Close")) } },
        )
    }

    if (showRangeHelp && rangeAdaptation != null && instrument != null) {
        val scope = rememberCoroutineScope()
        var previewPlaying by remember { mutableStateOf(false) }
        var previewToken by remember { mutableIntStateOf(0) }

        fun stopPreview() {
            previewToken++
            if (previewPlaying) {
                previewPlaying = false
                player.stop()
            }
        }

        DisposableEffect(Unit) {
            onDispose { stopPreview() }
        }

        val close = {
            stopPreview()
            showRangeHelp = false
        }
        val shift = rangeAdaptation.octaveShift
        val shiftSign = if (shift > 0) "+" else "-"
        val shiftCount = abs(shift)
        val octaveUnit = if (shiftCount == 1) tr("octave", "octave") else tr("octaves", "octaves")
        val shiftLabel = "$shiftSign$shiftCount $octaveUnit"
        val outCountText = if (rangeAdaptation.outOfRangeCount == 1) {
            tr("1 note dépasse la tessiture de l’instrument.", "1 note is outside the instrument’s range.")
        } else {
            "${rangeAdaptation.outOfRangeCount} " + tr("notes dépassent la tessiture de l’instrument.", "notes are outside the instrument’s range.")
        }

        AlertDialog(
            onDismissRequest = close,
            title = { Text(tr("Tessiture dépassée", "Out of instrument range")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${instrumentLabel(instrument)} · ${tr("Tessiture", "Range")} : " +
                            "${formatHumPitchFrench(instrument.soundingLow)} – ${formatHumPitchFrench(instrument.soundingHigh)}",
                    )
                    Text(outCountText)
                    if (shift != 0) {
                        val outcomeText = when (rangeAdaptation.remainingOutOfRange) {
                            0 -> tr("toutes les notes entrent dans la tessiture.", "all notes fit within the range.")
                            1 -> tr("1 note restera hors tessiture.", "1 note will remain out of range.")
                            else -> "${rangeAdaptation.remainingOutOfRange} " + tr("notes resteront hors tessiture.", "notes will remain out of range.")
                        }
                        Text("${tr("Proposition :", "Suggestion:")} $shiftLabel — $outcomeText")
                        Text(
                            text = tr("L’action reste annulable en une fois.", "This action can be undone in one step."),
                            color = palette.muted,
                            fontSize = 12.sp,
                        )
                        OutlinedButton(
                            onClick = {
                                if (previewPlaying) {
                                    stopPreview()
                                } else {
                                    onStopMainPlayback()
                                    val token = ++previewToken
                                    previewPlaying = true
                                    player.playMelody(
                                        melody = rangeAdaptation.adaptedMelody,
                                        bpm = state.effectivePlaybackBpm,
                                        onEventPlaying = { _, _ -> },
                                        onFinished = {
                                            scope.launch(Dispatchers.Main.immediate) {
                                                if (previewToken == token) {
                                                    previewPlaying = false
                                                }
                                            }
                                        },
                                        timbre = ToneSynthesizer.timbreForInstrument(instrument),
                                        referenceA4Hz = state.tunerReferenceA4Hz,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = if (previewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (previewPlaying) {
                                    tr("Arrêter la préécoute", "Stop the preview")
                                } else {
                                    tr("Préécouter le décalage", "Preview the octave shift")
                                },
                            )
                        }
                    } else {
                        Text(tr("Aucun décalage d’octave ne réduit le nombre de notes hors tessiture.", "No octave shift reduces the number of out-of-range notes."))
                    }
                }
            },
            confirmButton = {
                if (shift != 0) {
                    Button(
                        onClick = {
                            stopPreview()
                            onStopMainPlayback()
                            onAdaptRange(shift)
                            showRangeHelp = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("${tr("Décaler la mélodie", "Shift the melody")} ($shiftLabel)")
                    }
                } else {
                    TextButton(
                        onClick = close,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(tr("Fermer", "Close")) }
                }
            },
            dismissButton = if (shift != 0) {
                {
                    TextButton(
                        onClick = close,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(tr("Annuler", "Cancel")) }
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun DurationToolbar(
    selectedDuration: Fraction,
    dotted: Boolean,
    onSelectDuration: (Fraction) -> Unit,
    onToggleDotted: () -> Unit,
    onInsertRest: () -> Unit,
    onAddMeasure: () -> Unit,
) {
    val durations = listOf(
        Durations.WHOLE to tr("Ronde", "Whole"),
        Durations.HALF to tr("Blanche", "Half"),
        Durations.QUARTER to tr("Noire", "Quarter"),
        Durations.EIGHTH to tr("Croche", "Eighth"),
        Durations.SIXTEENTH to tr("Double", "16th"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        durations.forEach { (dur, label) ->
            FilterChip(
                selected = selectedDuration == dur,
                onClick = { onSelectDuration(dur) },
                label = { Text(label, fontSize = 12.sp) },
            )
        }
        FilterChip(
            selected = dotted,
            onClick = onToggleDotted,
            label = { Text(tr("Pointée", "Dotted"), fontSize = 12.sp) },
        )
        OutlinedButton(
            onClick = onInsertRest,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(tr("Silence", "Rest"), fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = onAddMeasure,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(tr("Mesure", "Measure"), fontSize = 12.sp)
        }
    }
}

@Composable
private fun PianoKeyboard(
    baseOctave: Int,
    octavesChoice: Int?,
    onChooseOctaves: (Int) -> Unit,
    onShiftOctave: (Int) -> Unit,
    onKeyPressed: (Pitch) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Sans choix explicite : une octave sur écran étroit pour garder des touches larges.
        val octaves = octavesChoice ?: if (maxWidth < 600.dp) 1 else 2
        val whiteSteps = listOf(Step.C, Step.D, Step.E, Step.F, Step.G, Step.A, Step.B)
        val whiteKeys = (0 until octaves).flatMap { octOffset ->
            whiteSteps.map { step -> Pitch(step, baseOctave + octOffset) }
        }
        // Touches noires positionnées entre les touches blanches (index de la touche blanche à gauche)
        val blackKeys = (0 until octaves).flatMap { octOffset ->
            listOf(0, 1, 3, 4, 5).map { stepIdx ->
                (octOffset * 7 + stepIdx) to Pitch(whiteSteps[stepIdx], baseOctave + octOffset, 1)
            }
        }
        val lastOctave = baseOctave + octaves - 1

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = tr("Clavier : Do$baseOctave – Si$lastOctave", "Keyboard: C$baseOctave – B$lastOctave"),
                fontSize = 12.sp,
                color = palette.muted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onShiftOctave(-1) },
                    enabled = baseOctave > 1,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = tr("Clavier une octave plus bas", "Keyboard one octave lower") },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text("-1 oct.", fontSize = 12.sp)
                }
                TextButton(
                    onClick = { onShiftOctave(+1) },
                    enabled = lastOctave < 6,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = tr("Clavier une octave plus haut", "Keyboard one octave higher") },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text("+1 oct.", fontSize = 12.sp)
                }
                TextButton(
                    onClick = { onChooseOctaves(if (octaves == 1) 2 else 1) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = if (octaves == 1) {
                                tr("Étendue du clavier : une octave. Passer à deux octaves", "Keyboard range: one octave. Switch to two octaves")
                            } else {
                                tr("Étendue du clavier : deux octaves. Passer à une octave", "Keyboard range: two octaves. Switch to one octave")
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text(if (octaves == 1) "1 oct." else "2 oct.", fontSize = 12.sp)
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .shadow(3.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.borderStrong, RoundedCornerShape(10.dp))
                    .semantics { isTraversalGroup = true },
            ) {
                val whiteWidth: Dp = maxWidth / whiteKeys.size
                val blackWidth = whiteWidth * 0.62f
                // Toutes les touches sont sœurs : le parcours TalkBack suit l'ordre chromatique (numéro MIDI).
                whiteKeys.forEachIndexed { idx, pitch ->
                    PianoKey(
                        description = "${frenchNoteName(pitch.step)} ${pitch.octave}",
                        label = frenchNoteName(pitch.step) + if (pitch.step == Step.C) "${pitch.octave}" else "",
                        black = false,
                        traversal = pitch.midi.toFloat(),
                        modifier = Modifier
                            .offset(x = whiteWidth * idx)
                            .width(whiteWidth)
                            .fillMaxHeight(),
                        onClick = { onKeyPressed(pitch) },
                    )
                }
                blackKeys.forEach { (leftWhiteIdx, pitch) ->
                    val flatName = frenchNoteName(whiteSteps[(pitch.step.ordinal + 1) % 7])
                    PianoKey(
                        description = tr("${frenchNoteName(pitch.step)} dièse ${pitch.octave} / $flatName bémol ${pitch.octave}", "${frenchNoteName(pitch.step)} sharp ${pitch.octave} / $flatName flat ${pitch.octave}"),
                        label = "",
                        black = true,
                        traversal = pitch.midi.toFloat(),
                        modifier = Modifier
                            .offset(x = whiteWidth * (leftWhiteIdx + 1) - blackWidth / 2)
                            .width(blackWidth)
                            .fillMaxHeight(0.58f),
                        onClick = { onKeyPressed(pitch) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PianoKey(
    description: String,
    label: String,
    black: Boolean,
    traversal: Float,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = if (black) RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp) else RoundedCornerShape(0.dp)
    val colors = when {
        black && pressed -> palette.blackKeyPressed
        black -> palette.blackKey
        pressed -> palette.whiteKeyPressed
        else -> palette.whiteKey
    }
    Box(
        modifier = modifier
            .then(if (black) Modifier.shadow(2.dp, shape) else Modifier)
            .clip(shape)
            .background(Brush.verticalGradient(colors = colors))
            .then(if (black) Modifier else Modifier.border(0.5.dp, palette.keyBorder))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                traversalIndex = traversal
            }
            .padding(bottom = 6.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = Color(0xFF25231E),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

internal class TranspositionTrial(
    val original: EditorState,
    val preview: EditorState = original,
) {
    fun update(change: EditorState.() -> EditorState): TranspositionTrial {
        val next = preview.change()
        if (next.melody == original.melody && next.lowerVoice == original.lowerVoice) {
            return TranspositionTrial(original)
        }
        // Seule la première modification fournit le point de retour de tout l’essai.
        return TranspositionTrial(original, if (preview === original) next else next.copy(undoStack = preview.undoStack))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun KeyAndTransposeDialog(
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
        Triple(Step.G, 0, tr("Sol majeur (1#)", "G major (1#)")),
        Triple(Step.D, 0, tr("Ré majeur (2#)", "D major (2#)")),
        Triple(Step.A, 0, tr("La majeur (3#)", "A major (3#)")),
        Triple(Step.F, 0, tr("Fa majeur (1b)", "F major (1b)")),
        Triple(Step.B, -1, tr("Sib majeur (2b)", "Bb major (2b)")),
        Triple(Step.E, -1, tr("Mib majeur (3b)", "Eb major (3b)")),
    )
    val signatures = listOf(4 to 4, 3 to 4, 2 to 4, 6 to 8)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                if (changed) tr("Essai · ${formatKeyLabel(state.soundingKey)}", "Preview · ${formatKeyLabel(state.soundingKey)}")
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
                    return formatKeyLabel(editor.soundingKey) + " · ${time.beats}/${time.unit}" +
                        (first?.let { " · ${formatHumPitchFrench(it.pitch)}" } ?: "")
                }
                Column(
                    modifier = Modifier.fillMaxWidth().background(palette.paperTint, RoundedCornerShape(12.dp))
                        .padding(12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(tr("Sons réels · tonalité, mesure, première note", "Concert pitch · key, meter, first note"), color = palette.muted, fontSize = 13.sp)
                    if (changed) Text(tr("Avant · ", "Before · ") + summary(original), color = palette.muted)
                    Text(summary(state), color = palette.ink, fontWeight = FontWeight.SemiBold)
                    if (state.isTransposingInstrument) {
                        Text(tr("Écrit · ", "Written · ") + formatKeyLabel(state.writtenKey), color = palette.sage)
                    }
                }
                Text(
                    tr("Seul le bouton « Appliquer » modifie la partition.", "Only Apply changes the score."),
                    color = palette.ink,
                    fontSize = 14.sp,
                )
                Text(
                    tr("Ajuster la hauteur à l'oreille (voix / confort) :", "Adjust the pitch by ear (voice / comfort):"),
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = { edit { transposeSemitones(-2) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(tr("-1 ton", "-1 tone"), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { edit { transposeSemitones(-1) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(tr("-½ ton", "-½ tone"), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { edit { transposeSemitones(1) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(tr("+½ ton", "+½ tone"), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { edit { transposeSemitones(2) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(tr("+1 ton", "+1 tone"), fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { edit { transposeOctave(up = false) } },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("-1 octave")
                    }
                    OutlinedButton(
                        onClick = { edit { transposeOctave(up = true) } },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("+1 octave")
                    }
                }
                HorizontalDivider()
                Text(tr("Transposer la mélodie vers une tonalité :", "Transpose the melody to a key:"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Direction.NEAREST to tr("Plus proche", "Nearest"),
                        Direction.UP to tr("Monter ↑", "Up ↑"),
                        Direction.DOWN to tr("Descendre ↓", "Down ↓"),
                    ).forEach { (dir, label) ->
                        FilterChip(
                            selected = selectedDirection == dir,
                            onClick = { selectedDirection = dir },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
                keys.forEach { (step, alter, label) ->
                    val isCurrent = state.melody.key.tonicStep == step && state.melody.key.tonicAlter == alter
                    OutlinedButton(
                        onClick = { edit { transposeToKey(step, alter, selectedDirection) } },
                        modifier = Modifier.fillMaxWidth().semantics { selected = isCurrent },
                        border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) palette.sage else palette.borderStrong),
                    ) {
                        Text(
                            if (state.melody.key.mode == Mode.MINOR) {
                                formatKeyLabel(Key(step, alter, Mode.MINOR))
                            } else label,
                            color = if (isCurrent) palette.sage else palette.ink,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { edit { applyDetectedKey() } },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, palette.sage.copy(alpha = 0.6f)),
                ) {
                    Text(
                        tr("Tonalité estimée : ${formatKeyLabel(state.detectedKey)} (adapter l'armure)", "Estimated key: ${formatKeyLabel(state.detectedKey)} (adapt the key signature)"),
                        color = palette.sage,
                        fontSize = 12.sp,
                    )
                }
                HorizontalDivider()
                Text(tr("Chiffrage de mesure :", "Time signature:"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    signatures.forEach { (b, u) ->
                        FilterChip(
                            selected = state.melody.time.beats == b && state.melody.time.unit == u,
                            onClick = { edit { setTimeSignature(b, u) } },
                            label = { Text("$b/$u") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = changed, onClick = { onApply(state) }) { Text(tr("Appliquer", "Apply")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (changed) tr("Annuler", "Cancel") else tr("Fermer", "Close"))
            }
        },
    )
}

@Composable
private fun InstrumentDialog(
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
                    val selected = current?.id == inst?.id
                    OutlinedButton(
                        onClick = { onSelect(inst) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, if (selected) palette.sage else palette.borderStrong),
                    ) {
                        Text(
                            text = inst?.let { instrumentLabel(it) } ?: tr("Concert (Ut, sons réels)", "Concert (C, concert pitch)"),
                            color = if (selected) palette.sage else palette.ink,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

@Composable
private fun OnboardingScreen(onStart: (StartAction) -> Unit) {
    val palette = LocalFredonnePalette.current
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.sage.copy(alpha = 0.12f), palette.paper, palette.paperTint)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Fredonne", style = MaterialTheme.typography.headlineLarge, color = palette.ink)
            Text(tr("Notez une mélodie, écoutez-la et transposez-la. Tout reste sur cet appareil.", "Write down a melody, listen to it and transpose it. Everything stays on this device."), color = palette.muted)
            Button(
                onClick = { onStart(StartAction.HUM) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr("Fredonner une idée", "Hum an idea"))
            }
            OutlinedButton(
                onClick = { onStart(StartAction.PLAY) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr("Jouer une mélodie", "Play a melody"))
            }
            OutlinedButton(
                onClick = { onStart(StartAction.WRITE) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr("Écrire une partition", "Write a score"))
            }
            HorizontalDivider(color = palette.divider)
            TextButton(onClick = { onStart(StartAction.SAMPLE) }) { Text(tr("Ouvrir un exemple", "Open an example")) }
            TextButton(onClick = { onStart(StartAction.IMPORT) }) { Text(tr("Importer une partition", "Import a score")) }
            TextButton(onClick = { onStart(StartAction.LIBRARY) }) { Text(tr("Mes partitions", "My scores")) }
        }
    }
}

private enum class FormatsTab { EXPORT, IMPORT }

@Composable
private fun FormatsDialog(
    state: EditorState,
    exporter: ScoreExporter,
    startInImport: Boolean,
    onUpdateState: (EditorState) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var importTab by rememberSaveable(startInImport) { mutableStateOf(startInImport) }
    val activeTab = if (importTab) FormatsTab.IMPORT else FormatsTab.EXPORT
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showOmrCamera by remember { mutableStateOf(false) }
    var pendingOmrResult by remember { mutableStateOf<OmrRecognitionResult?>(null) }
    val handleOmrResult: (OmrRecognitionResult) -> Unit = { result ->
        val hasNotes = state.melody.measures.any { it.events.isNotEmpty() }
        if (hasNotes) {
            pendingOmrResult = result
        } else {
            val updated = state.importMelody(result.decoded.melody)
            onUpdateState(updated)
            val invalidCount = result.decoded.invalidMeasures.size
            statusMessage = if (invalidCount > 0) {
                tr(
                    "${result.detectedStaves} portées lues (${updated.melody.measures.size} mesures) — $invalidCount mesure(s) à vérifier.",
                    "${result.detectedStaves} staves read (${updated.melody.measures.size} measures) — $invalidCount measure(s) to check.",
                )
            } else {
                tr(
                    "Partition lue depuis l'image (${result.detectedStaves} portées, ${updated.melody.measures.size} mesures).",
                    "Score read from image (${result.detectedStaves} staves, ${updated.melody.measures.size} measures).",
                )
            }
        }
    }
    val ocrRecognizer = rememberStaffOcrRecognizer(
        onRecognized = handleOmrResult,
        onError = { message -> statusMessage = message },
    )
    val importer = rememberScoreImporter(
        onFileLoaded = { file ->
            val isMidi = file.fileName.endsWith(".mid", ignoreCase = true) ||
                file.fileName.endsWith(".midi", ignoreCase = true) ||
                (file.bytes.size >= 4 &&
                    file.bytes[0] == 'M'.code.toByte() &&
                    file.bytes[1] == 'T'.code.toByte() &&
                    file.bytes[2] == 'h'.code.toByte() &&
                    file.bytes[3] == 'd'.code.toByte())
            val isMxl = file.fileName.endsWith(".mxl", ignoreCase = true) || MxlArchive.isZip(file.bytes)
            runCatching {
                if (isMidi) {
                    state.importMidi(file.bytes)
                } else if (isMxl) {
                    state.importShareCode(MxlArchive.extractScoreXml(file.bytes))
                } else {
                    state.importShareCode(file.bytes.decodeToString())
                }
            }.onSuccess { updated ->
                onUpdateState(updated)
                statusMessage = tr("Fichier « ${file.fileName} » importé (${updated.melody.measures.size} mesures)", "File “${file.fileName}” imported (${updated.melody.measures.size} measures)")
            }.onFailure { err ->
                statusMessage = tr("Erreur d'import (${file.fileName}) : ${err.message ?: "format non reconnu"}", "Import error (${file.fileName}): ${err.message ?: "unrecognized format"}")
            }
        },
        onError = { message ->
            statusMessage = message
        },
    )

    if (showQrScanner) {
        QrScannerDialog(
            onPayloadAssembled = { payload ->
                showQrScanner = false
                runCatching { state.importShareCode(payload) }
                    .onSuccess { updated ->
                        onUpdateState(updated)
                        statusMessage = tr("Partition importée depuis le QR code (${updated.melody.measures.size} mesures)", "Score imported from the QR code (${updated.melody.measures.size} measures)")
                    }
                    .onFailure {
                        statusMessage = tr("QR lu mais format invalide : ${it.message ?: "format non reconnu"}", "QR code read but invalid format: ${it.message ?: "unrecognized format"}")
                    }
            },
            onDismiss = { showQrScanner = false },
        )
    }

    if (showOmrCamera) {
        OmrCameraDialog(
            onRecognized = { result ->
                showOmrCamera = false
                handleOmrResult(result)
            },
            onDismiss = { showOmrCamera = false },
        )
    }

    pendingOmrResult?.let { omr ->
        AlertDialog(
            onDismissRequest = { pendingOmrResult = null },
            title = { Text(tr("Remplacer la partition ?", "Replace current score?")) },
            text = {
                Text(
                    tr(
                        "La lecture de l'image a trouvé ${omr.detectedStaves} portée(s) et ${omr.decoded.melody.measures.size} mesure(s). Remplacer la partition actuelle ?",
                        "Image reading found ${omr.detectedStaves} staff(ves) and ${omr.decoded.melody.measures.size} measure(s). Replace the current score?",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = state.importMelody(omr.decoded.melody)
                        onUpdateState(updated)
                        val invalidCount = omr.decoded.invalidMeasures.size
                        statusMessage = if (invalidCount > 0) {
                            tr(
                                "${omr.detectedStaves} portées importées ($invalidCount mesure(s) à vérifier).",
                                "${omr.detectedStaves} staves imported ($invalidCount measure(s) to check).",
                            )
                        } else {
                            tr(
                                "Partition importée depuis l'image (${omr.detectedStaves} portées).",
                                "Score imported from image (${omr.detectedStaves} staves).",
                            )
                        }
                        pendingOmrResult = null
                    },
                ) { Text(tr("Remplacer", "Replace")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingOmrResult = null }) { Text(tr("Annuler", "Cancel")) }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Exporter & Importer", "Export & Import")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = activeTab == FormatsTab.EXPORT,
                        onClick = { importTab = false },
                        label = { Text(tr("Exporter", "Export")) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = activeTab == FormatsTab.IMPORT,
                        onClick = { importTab = true },
                        label = { Text(tr("Importer", "Import")) },
                        modifier = Modifier.weight(1f),
                    )
                }

                when (activeTab) {
                    FormatsTab.EXPORT -> ExportTabContent(
                        state = state,
                        exporter = exporter,
                        onStatus = { statusMessage = it },
                    )
                    FormatsTab.IMPORT -> ImportTabContent(
                        state = state,
                        onPickFile = { importer.pickFile() },
                        onScanQr = { showQrScanner = true },
                        onPickPageImage = { ocrRecognizer.pickPageImage() },
                        onCapturePageImage = { showOmrCamera = true },
                        onImported = { updated, msg ->
                            onUpdateState(updated)
                            statusMessage = msg
                        },
                        onError = { statusMessage = it },
                    )
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        color = palette.sage,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

@Composable
private fun ExportTabContent(
    state: EditorState,
    exporter: ScoreExporter,
    onStatus: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val shareCodeText = remember(state.melody, state.instrument, state.tempoBpm) {
        state.exportShareCode()
    }
    val qrChunks = remember(shareCodeText) { QrChunker.split(shareCodeText) }
    var qrPageIndex by remember(qrChunks) { mutableStateOf(0) }
    val currentChunk = qrChunks.getOrNull(qrPageIndex).orEmpty()
    val qrMatrix = remember(currentChunk) {
        if (currentChunk.isEmpty()) null else QrCodeEncoder.encodeOrNull(currentChunk)
    }

    val pdfFileName = state.title.trim()
        .takeIf { it.isNotEmpty() }
        ?.replace(Regex("[^A-Za-z0-9_-]"), "_")
        ?.let { "$it.pdf" }
        ?: "fredonne_partition.pdf"

    Text(tr("PDF A4 (imprimable)", "A4 PDF (printable)"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = {
                val pdf = runCatching { state.exportPdf() }.getOrNull()
                if (pdf == null) {
                    onStatus(tr("Impossible de créer le PDF", "Could not create the PDF"))
                } else {
                    exporter.saveBytes(
                        fileName = pdfFileName,
                        mimeType = "application/pdf",
                        bytes = pdf,
                    ) { result ->
                        onStatus(
                            when (result) {
                                is ExportResult.Done ->
                                    tr("PDF enregistré", "PDF saved") + result.location?.let { " ($it)" }.orEmpty()
                                ExportResult.Cancelled -> tr("Enregistrement du PDF annulé", "PDF saving cancelled")
                                ExportResult.Opened, ExportResult.Failed -> tr("Impossible d'enregistrer le PDF", "Could not save the PDF")
                            },
                        )
                    }
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.sage),
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Enregistrer", "Save"), maxLines = 1, softWrap = false, fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = {
                val pdf = runCatching { state.exportPdf() }.getOrNull()
                if (pdf == null) {
                    onStatus(tr("Impossible de créer le PDF", "Could not create the PDF"))
                } else {
                    exporter.shareBytes(
                        fileName = pdfFileName,
                        mimeType = "application/pdf",
                        bytes = pdf,
                    ) { result ->
                        onStatus(
                            when (result) {
                                is ExportResult.Done -> tr("PDF A4 partagé", "A4 PDF shared")
                                ExportResult.Opened -> tr("Partage du PDF ouvert", "PDF sharing opened")
                                ExportResult.Cancelled -> tr("Partage du PDF annulé", "PDF sharing cancelled")
                                ExportResult.Failed -> tr("Impossible de partager le PDF", "Could not share the PDF")
                            },
                        )
                    }
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Partager", "Share"), maxLines = 1, softWrap = false, fontSize = 13.sp)
        }
    }
    Text(
        text = tr("Partition A4 avec transposition et QR code de reprise.", "A4 score with transposition and a QR code to reload it."),
        fontSize = 12.sp,
        color = palette.muted,
    )

    HorizontalDivider()
    Text(tr("Parties pour un ensemble (PDF)", "Parts for an ensemble (PDF)"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
    val ensembleChoices = listOf(
        Instruments.FLUTE, Instruments.CLARINET_BB, Instruments.SAX_ALTO,
        Instruments.SAX_TENOR, Instruments.TRUMPET_BB, Instruments.HORN_F,
    )
    var ensembleIds by remember { mutableStateOf(emptySet<String>()) }
    ensembleChoices.forEach { choice ->
        val checked = choice.id in ensembleIds
        val toggle = { ensembleIds = if (checked) ensembleIds - choice.id else ensembleIds + choice.id }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = toggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text(instrumentLabel(choice), fontSize = 13.sp)
        }
    }
    fun shareEnsembleParts(parts: List<EnsemblePart>, index: Int, baseName: String, title: String) {
        val part = parts.getOrNull(index) ?: run {
            onStatus(tr("${parts.size} parties partagées", "${parts.size} parts shared"))
            return
        }
        val label = part.instrument?.let { instrumentLabel(it) } ?: tr("Sons réels", "Concert pitch")
        val pdf = runCatching {
            ScorePdfGenerator.generate(part.melody, part.instrument, state.tempoBpm, "$title - $label")
        }.getOrNull()
        if (pdf == null) {
            onStatus(tr("Impossible de créer le PDF ($label)", "Could not create the PDF ($label)"))
            return
        }
        val suffix = part.instrument?.id ?: "sons_reels"
        exporter.shareBytes("${baseName}_$suffix.pdf", "application/pdf", pdf) { result ->
            when (result) {
                is ExportResult.Done, ExportResult.Opened ->
                    shareEnsembleParts(parts, index + 1, baseName, title)
                ExportResult.Cancelled -> onStatus(tr("Partage des parties annulé ($label)", "Parts sharing cancelled ($label)"))
                ExportResult.Failed -> onStatus(tr("Impossible de partager le PDF ($label)", "Could not share the PDF ($label)"))
            }
        }
    }
    OutlinedButton(
        onClick = {
            val chosen = ensembleChoices.filter { it.id in ensembleIds }
            val title = state.title.trim().ifBlank { tr("Partition Fredonne", "Fredonne score") }
            val parts = runCatching { ensembleParts(state.melody, chosen) }.getOrNull()
            if (parts == null) {
                onStatus(tr("Impossible de créer les parties", "Could not create the parts"))
            } else {
                shareEnsembleParts(parts, 0, pdfFileName.removeSuffix(".pdf"), title)
            }
        },
        enabled = ensembleIds.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    ) { Text(tr("Partager les parties", "Share the parts"), maxLines = 1, softWrap = false, fontSize = 13.sp) }
    Text(
        text = tr("Un PDF par instrument, calé sur sa tessiture, plus la partition en sons réels. Partagés l'un après l'autre.", "One PDF per instrument, fitted to its range, plus the score in concert pitch. Shared one after the other."),
        fontSize = 12.sp,
        color = palette.muted,
    )

    HorizontalDivider()
    Text(tr("Partager à l'écran (QR Code)", "Share on screen (QR code)"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
    if (qrMatrix != null) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(144.dp)
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .border(1.dp, palette.borderStrong, RoundedCornerShape(8.dp))
                    .padding(8.dp),
            ) {
                val cellW = size.width / qrMatrix.size
                val cellH = size.height / qrMatrix.size
                for (y in 0 until qrMatrix.size) {
                    for (x in 0 until qrMatrix.size) {
                        if (qrMatrix[x, y]) {
                            drawRect(
                                color = Color(0xFF1E1D1A), // QR : modules sombres sur blanc, quel que soit le thème
                                topLeft = Offset(x * cellW, y * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f),
                            )
                        }
                    }
                }
            }
        }
        if (qrChunks.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { if (qrPageIndex > 0) qrPageIndex-- },
                    enabled = qrPageIndex > 0,
                ) { Text(tr("Précédent", "Previous")) }
                Text(
                    text = "QR ${qrPageIndex + 1} / ${qrChunks.size}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.muted,
                )
                TextButton(
                    onClick = { if (qrPageIndex < qrChunks.lastIndex) qrPageIndex++ },
                    enabled = qrPageIndex < qrChunks.lastIndex,
                ) { Text(tr("Suivant", "Next")) }
            }
        }
    } else {
        Text(
            text = tr("Mélodie trop longue pour un QR code : exportez en PDF ou MusicXML.", "Melody too long for a QR code: export as PDF or MusicXML."),
            fontSize = 12.sp,
            color = palette.muted,
        )
    }

    HorizontalDivider()
    fun shareFormat(format: String, fileName: String, mimeType: String, encode: () -> ByteArray) {
        val bytes = runCatching(encode).getOrNull()
        if (bytes == null) {
            onStatus(tr("Impossible de créer le fichier $format", "Could not create the $format file"))
            return
        }
        exporter.shareBytes(fileName, mimeType, bytes) { result ->
            onStatus(when (result) {
                is ExportResult.Done -> tr("Fichier $format partagé", "$format file shared")
                ExportResult.Opened -> tr("Partage du fichier $format ouvert", "$format file sharing opened")
                ExportResult.Cancelled -> tr("Partage du fichier $format annulé", "$format file sharing cancelled")
                ExportResult.Failed -> tr("Impossible de partager le fichier $format", "Could not share the $format file")
            })
        }
    }

    val audioScope = rememberCoroutineScope()
    var audioRendering by remember { mutableStateOf(false) }
    fun shareAudio() {
        if (audioRendering) return
        audioRendering = true
        onStatus(tr("Préparation de l'audio…", "Preparing the audio…"))
        val snapshot = state
        audioScope.launch {
            val rendered = withContext(Dispatchers.Default) {
                runCatching { renderMelodyWav(snapshot) }
            }
            audioRendering = false
            rendered.onSuccess { wav ->
                exporter.shareBytes("fredonne_melodie.wav", "audio/wav", wav) { result ->
                    onStatus(when (result) {
                        is ExportResult.Done -> tr("Fichier audio partagé", "Audio file shared")
                        ExportResult.Opened -> tr("Partage du fichier audio ouvert", "Audio file sharing opened")
                        ExportResult.Cancelled -> tr("Partage du fichier audio annulé", "Audio file sharing cancelled")
                        ExportResult.Failed -> tr("Impossible de partager le fichier audio", "Could not share the audio file")
                    })
                }
            }.onFailure { error ->
                onStatus(
                    (error as? AudioExportException)?.message
                        ?: tr("Impossible de créer le fichier audio", "Could not create the audio file"),
                )
            }
        }
    }

    Text(tr("Autres formats de fichier", "Other file formats"), fontWeight = FontWeight.Medium, fontSize = 13.sp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = {
                shareFormat("MusicXML", "fredonne_partition.musicxml", "application/vnd.recordare.musicxml+xml") {
                    state.exportMusicXml().encodeToByteArray()
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) { Text("MusicXML", maxLines = 1, softWrap = false, fontSize = 13.sp) }
        OutlinedButton(
            onClick = {
                shareFormat("MIDI", "fredonne_melodie.mid", "audio/midi") {
                    state.exportMidi()
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) { Text("MIDI", maxLines = 1, softWrap = false, fontSize = 13.sp) }
        OutlinedButton(
            onClick = {
                shareFormat("ABC", "fredonne_partition.abc", "text/vnd.abc") {
                    state.exportAbc().encodeToByteArray()
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) { Text("ABC", maxLines = 1, softWrap = false, fontSize = 13.sp) }
    }
    if (state.lowerVoice != null) {
        Text(
            text = tr("ABC : voix 1 seulement", "ABC: voice 1 only"),
            fontSize = 12.sp,
            color = palette.muted,
        )
    }
    OutlinedButton(
        onClick = { shareAudio() },
        enabled = !audioRendering,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Text(
            if (audioRendering) tr("Préparation de l'audio…", "Preparing the audio…") else "Audio (WAV)",
            maxLines = 1,
            softWrap = false,
            fontSize = 13.sp,
        )
    }
    Text(
        text = tr("Écoute de la mélodie avec le son de l'instrument choisi.", "Listen to the melody with the chosen instrument's sound."),
        fontSize = 12.sp,
        color = palette.muted,
    )
}

@Composable
private fun ImportTabContent(
    state: EditorState,
    onPickFile: () -> Unit,
    onScanQr: () -> Unit,
    onPickPageImage: () -> Unit,
    onCapturePageImage: () -> Unit,
    onImported: (EditorState, String) -> Unit,
    onError: (String) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var showAdvancedPaste by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }

    Button(
        onClick = onPickFile,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = palette.sage),
    ) {
        Text(tr("Ouvrir un fichier", "Open a file"))
    }
    Text(
        text = tr("Formats acceptés : .musicxml, .mxl, .mid, .abc", "Accepted formats: .musicxml, .mxl, .mid, .abc"),
        fontSize = 12.sp,
        color = palette.muted,
    )

    OutlinedButton(
        onClick = onScanQr,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, palette.sage),
    ) {
        Text(tr("Scanner un QR code", "Scan a QR code"), color = palette.sage)
    }
    Text(
        text = tr("Depuis une partition papier ou l'écran d'un autre musicien.", "From a paper score or another musician's screen."),
        fontSize = 12.sp,
        color = palette.muted,
    )

    OutlinedButton(
        onClick = onPickPageImage,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, palette.sage),
    ) {
        Text(tr("Importer une photo de partition (bêta)", "Import a score photo (beta)"), color = palette.sage)
    }
    OutlinedButton(
        onClick = onCapturePageImage,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, palette.sage),
    ) {
        Text(tr("Photographier une partition", "Photograph a score"), color = palette.sage)
    }
    Text(
        text = tr("Page entière monophonique hors-ligne, puis relecture dans l'éditeur.", "Offline monophonic full page, then review in the editor."),
        fontSize = 12.sp,
        color = palette.muted,
    )

    HorizontalDivider()
    TextButton(
        onClick = { showAdvancedPaste = !showAdvancedPaste },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (showAdvancedPaste) tr("Masquer le collage de texte", "Hide text pasting") else tr("Avancé : coller du texte (ABC, MusicXML)…", "Advanced: paste text (ABC, MusicXML)…"),
            fontSize = 12.sp,
            color = palette.muted,
        )
    }
    if (showAdvancedPaste) {
        OutlinedTextField(
            value = pasteText,
            onValueChange = { pasteText = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp),
            placeholder = { Text(tr("Collez ici du texte ABC ou MusicXML…", "Paste ABC or MusicXML text here…"), fontSize = 12.sp) },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
        )
        OutlinedButton(
            onClick = {
                val trimmed = pasteText.trim()
                if (trimmed.isEmpty()) {
                    onError(tr("Collez d'abord un texte à importer.", "Paste some text to import first."))
                    return@OutlinedButton
                }
                val result = if (trimmed.startsWith("<")) {
                    runCatching { state.importMusicXml(trimmed) }
                } else {
                    runCatching { state.importShareCode(trimmed) }
                }
                result
                    .onSuccess { updated ->
                        onImported(updated, tr("Partition importée (${updated.melody.measures.size} mesures)", "Score imported (${updated.melody.measures.size} measures)"))
                    }
                    .onFailure { err ->
                        onError(tr("Format non reconnu : ${err.message ?: "vérifiez le texte collé"}", "Unrecognized format: ${err.message ?: "check the pasted text"}"))
                    }
            },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, palette.sage),
        ) {
            Text(tr("Importer ce texte", "Import this text"), color = palette.sage)
        }
    }
}

@Composable
private fun RehearsalDialog(
    state: EditorState,
    player: TonePlayer,
    onUpdateState: (EditorState) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val tracker = remember { TapTempoTracker() }
    val clockStart = remember { TimeSource.Monotonic.markNow() }
    var metronomeRunning by remember { mutableStateOf(false) }
    var currentBeat by remember { mutableIntStateOf(-1) }

    LaunchedEffect(metronomeRunning, state.tempoBpm, state.melody.time) {
        if (!metronomeRunning) {
            currentBeat = -1
            return@LaunchedEffect
        }
        val beatsPerBar = state.melody.time.beats.coerceAtLeast(1)
        var beatIdx = 0
        while (metronomeRunning) {
            currentBeat = beatIdx % beatsPerBar
            player.playSingleNote(
                midi = if (currentBeat == 0) 96 else 91,
                durationMs = 40,
            )
            val intervalMs = MetronomeEngine.beatIntervalMs(state.tempoBpm).roundToInt().toLong()
            delay(intervalMs)
            beatIdx++
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Outils de répétition", "Practice tools")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr("Métronome & battue manuelle", "Metronome & tap tempo"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val nowMs = clockStart.elapsedNow().inWholeMilliseconds
                            tracker.tap(nowMs)?.let { bpm -> onUpdateState(state.setTempo(bpm)) }
                        },
                    ) {
                        Text(tr("Battre (${state.tempoBpm})", "Tap (${state.tempoBpm})"))
                    }
                    FilterChip(
                        selected = metronomeRunning,
                        onClick = { metronomeRunning = !metronomeRunning },
                        label = { Text(if (metronomeRunning) tr("Arrêter", "Stop") else tr("Métronome", "Metronome")) },
                    )
                }
                if (metronomeRunning) {
                    val beatsPerBar = state.melody.time.beats.coerceAtLeast(1)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (b in 0 until beatsPerBar) {
                            val active = b == currentBeat
                            val color = when {
                                active && b == 0 -> palette.sage
                                active -> palette.cursorTeal
                                else -> palette.border
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (b == 0) 16.dp else 12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(color),
                            )
                        }
                    }
                }

                RehearsalSwitchRow(
                    label = tr("Décompte d’une mesure avant la lecture", "One-measure count-in before playback"),
                    checked = state.countInBeforePlayback,
                    onToggle = { onUpdateState(state.toggleCountIn()) },
                )
                RehearsalSwitchRow(
                    label = tr("Métronome pendant la lecture", "Metronome during playback"),
                    checked = state.metronomeDuringPlayback,
                    onToggle = { onUpdateState(state.toggleMetronomeDuringPlayback()) },
                )

                HorizontalDivider()

                Text(tr("Boucle & Vitesse", "Loop & Speed"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.loopEnabled,
                        onClick = { onUpdateState(state.toggleLoop()) },
                        label = { Text(if (state.loopEnabled) tr("Boucle active", "Loop on") else tr("Activer la boucle", "Turn on the loop")) },
                    )
                    if (state.loopEnabled && state.melody.measures.isNotEmpty()) {
                        Text(
                            tr("Mesures ${state.loopStartMeasure + 1} à ${state.loopEndMeasure + 1}", "Measures ${state.loopStartMeasure + 1} to ${state.loopEndMeasure + 1}"),
                            fontSize = 13.sp,
                            color = palette.sage,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (state.loopEnabled && state.melody.measures.isNotEmpty()) {
                    val maxIdx = state.melody.measures.lastIndex
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                val prevStart = (state.loopStartMeasure - 1).coerceAtLeast(0)
                                onUpdateState(state.setLoopRange(prevStart, state.loopEndMeasure))
                            },
                            enabled = state.loopStartMeasure > 0,
                        ) { Text(tr("Début −", "Start −")) }
                        TextButton(
                            onClick = {
                                val nextStart = (state.loopStartMeasure + 1).coerceAtMost(state.loopEndMeasure)
                                onUpdateState(state.setLoopRange(nextStart, state.loopEndMeasure))
                            },
                            enabled = state.loopStartMeasure < state.loopEndMeasure,
                        ) { Text(tr("Début +", "Start +")) }
                        TextButton(
                            onClick = {
                                val prevEnd = (state.loopEndMeasure - 1).coerceAtLeast(state.loopStartMeasure)
                                onUpdateState(state.setLoopRange(state.loopStartMeasure, prevEnd))
                            },
                            enabled = state.loopEndMeasure > state.loopStartMeasure,
                        ) { Text(tr("Fin −", "End −")) }
                        TextButton(
                            onClick = {
                                val nextEnd = (state.loopEndMeasure + 1).coerceAtMost(maxIdx)
                                onUpdateState(state.setLoopRange(state.loopStartMeasure, nextEnd))
                            },
                            enabled = state.loopEndMeasure < maxIdx,
                        ) { Text(tr("Fin +", "End +")) }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PracticeLoop.PRESET_SPEEDS.forEach { spd ->
                        FilterChip(
                            selected = state.playbackSpeed == spd,
                            onClick = { onUpdateState(state.setPlaybackSpeed(spd)) },
                            label = { Text("${spd}×") },
                        )
                    }
                }

                HorizontalDivider()

                Text(tr("Diapason (La)", "Reference pitch (A)"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(440.0, 442.0).forEach { hz ->
                        FilterChip(
                            selected = state.tunerReferenceA4Hz == hz,
                            onClick = { onUpdateState(state.setTunerReferenceA4Hz(hz)) },
                            label = { Text("${hz.toInt()} Hz") },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            player.playSingleNote(
                                midi = 69,
                                durationMs = 1100,
                                timbre = InstrumentTimbre.FLUTE,
                                referenceA4Hz = state.tunerReferenceA4Hz,
                            )
                        },
                    ) {
                        Text(tr("Écouter le La", "Play the A"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

@Composable
private fun RehearsalSwitchRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Switch, onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LyricsInputBar(
    state: EditorState,
    onCommitLyric: (String?) -> Unit,
    onToggleBreath: () -> Unit,
    onPrevNote: () -> Unit,
    onNextNote: () -> Unit,
    onSwitchToNotes: () -> Unit,
    onFieldFocusChange: (Boolean) -> Unit,
    compact: Boolean,
    singleRow: Boolean,
) {
    val palette = LocalFredonnePalette.current
    val note = state.noteBeforeCursor
    var draft by remember(state.cursorMeasure, state.cursorEventIndex, note?.lyric) {
        mutableStateOf(note?.lyric.orEmpty())
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.sage.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 8.dp),
        ) {
            val noteLabel = if (note != null) {
                tr("${frenchNoteName(note.pitch.step)}${note.pitch.octave} · mes. ${state.cursorMeasure + 1}", "${frenchNoteName(note.pitch.step)}${note.pitch.octave} · m. ${state.cursorMeasure + 1}")
            } else {
                tr("Aucune note sélectionnée", "No note selected")
            }
            // Respiration et retour au clavier : en-tête, ou fin de la ligne de saisie en mode compact large.
            val actions: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (note != null) {
                        FilterChip(
                            selected = note.breathMark,
                            onClick = {
                                onCommitLyric(draft)
                                onToggleBreath()
                            },
                            label = { Text(tr("Resp. (')", "Breath (')"), fontSize = 12.sp) },
                        )
                    }
                    TextButton(
                        onClick = {
                            if (note != null) onCommitLyric(draft)
                            onSwitchToNotes()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(tr("Clavier", "Keyboard"), fontSize = 12.sp, color = palette.sage)
                    }
                }
            }
            if (!singleRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = noteLabel,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = palette.sage,
                    )
                    actions()
                }
            }

            if (note != null) {
                // Le champ disparaît avec la barre ou la note : il ne signale alors plus de focus.
                DisposableEffect(Unit) {
                    onDispose { onFieldFocusChange(false) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = {
                            onCommitLyric(draft)
                            onPrevNote()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Note précédente", "Previous note"))
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { incoming ->
                            when {
                                incoming.endsWith(" ") -> {
                                    val committed = incoming.dropLast(1).trim()
                                    draft = committed
                                    onCommitLyric(committed)
                                    onNextNote()
                                }
                                incoming.endsWith("-") && incoming.length > draft.length -> {
                                    val committed = incoming.trim()
                                    draft = committed
                                    onCommitLyric(committed)
                                    onNextNote()
                                }
                                else -> draft = incoming
                            }
                        },
                        label = { Text(if (singleRow) noteLabel else tr("Syllabe (espace ou - pour avancer)", "Syllable (space or - to advance)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                onCommitLyric(draft)
                                onNextNote()
                            },
                            onDone = {
                                onCommitLyric(draft)
                                onNextNote()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { onFieldFocusChange(it.isFocused) },
                    )
                    IconButton(
                        onClick = {
                            onCommitLyric(draft)
                            onNextNote()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Note suivante", "Next note"))
                    }
                    if (singleRow) actions()
                }
            } else {
                Text(
                    text = tr("Ajoutez d'abord des notes en mode Notes, ou touchez une note sur la portée.", "First add notes in Notes mode, or tap a note on the staff."),
                    fontSize = 13.sp,
                    color = palette.muted,
                )
            }
        }
    }
}

@Composable
private fun LyricAndBreathDialog(
    note: Note,
    onSave: (lyric: String?, breathMark: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var lyricText by remember(note) { mutableStateOf(note.lyric.orEmpty()) }
    var breath by remember(note) { mutableStateOf(note.breathMark) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Paroles & respiration", "Lyrics & breath")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = lyricText,
                    onValueChange = { lyricText = it },
                    label = { Text(tr("Syllabe sous la note", "Syllable under the note")) },
                    singleLine = true,
                )
                FilterChip(
                    selected = breath,
                    onClick = { breath = !breath },
                    label = { Text(if (breath) tr("Respiration (') activée", "Breath mark (') on") else tr("Ajouter une respiration (')", "Add a breath mark (')")) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(lyricText, breath) }) { Text(tr("Enregistrer", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Annuler", "Cancel")) }
        },
    )
}

@Composable
private fun TunerDialog(
    referenceA4Hz: Double,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    val tuner = remember(referenceA4Hz) { ChromaticTuner(referenceA4Hz = referenceA4Hz) }
    var reading by remember { mutableStateOf<TunerReading?>(null) }

    var micAvailable by remember(tuner) { mutableStateOf(true) }
    DisposableEffect(tuner) {
        val session = createLiveMicSession()
        val ring = FloatArray(2048)
        var filled = 0
        micAvailable = session?.start(16_000) { chunk ->
            for (s in chunk) {
                if (filled < ring.size) {
                    ring[filled++] = s
                } else {
                    ring.copyInto(ring, destinationOffset = 0, startIndex = 1)
                    ring[ring.lastIndex] = s
                }
            }
            if (filled >= 1024) {
                reading = tuner.analyzeSamples(ring.copyOf(filled), 16_000)
            }
        } == true
        onDispose { session?.stop() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Accordeur (La = ${referenceA4Hz.toInt()} Hz)", "Tuner (A = ${referenceA4Hz.toInt()} Hz)")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val r = reading
                if (!micAvailable) {
                    Text(tr("Impossible de démarrer le microphone.", "Could not start the microphone."), color = palette.warnAmber)
                } else if (r == null) {
                    Text(tr("Jouez ou fredonnez une note…", "Play or hum a note…"), color = palette.muted)
                } else {
                    val noteName = frenchNoteName(r.nearestPitch.step) + when (r.nearestPitch.alter) {
                        1 -> "#"
                        -1 -> "b"
                        else -> ""
                    } + r.nearestPitch.octave
                    Text(noteName, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = palette.sage)
                    val cents = kotlin.math.round(r.centsOffset).toInt()
                    val statusLabel = when (r.status) {
                        TuningStatus.IN_TUNE -> tr("Juste", "In tune")
                        TuningStatus.FLAT -> tr("Trop bas ($cents cents)", "Too low ($cents cents)")
                        TuningStatus.SHARP -> tr("Trop haut (+$cents cents)", "Too high (+$cents cents)")
                    }
                    Text(statusLabel, fontWeight = FontWeight.SemiBold)
                    Text("${kotlin.math.round(r.frequencyHz * 10) / 10.0} Hz", fontSize = 13.sp, color = palette.muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HumDialog(
    state: EditorState,
    player: TonePlayer,
    onStopMainPlayback: () -> Unit,
    onApplyMelody: (Melody, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var recording by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(tr("Appuyez sur Enregistrer puis fredonnez une courte phrase.", "Tap Record, then hum a short phrase.")) }
    var busy by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<HumCapture?>(null) }
    var session by remember { mutableStateOf<LiveMicSession?>(null) }
    var transcriptionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var analysis by remember { mutableStateOf<HumAnalysis?>(null) }
    var tempo by remember { mutableIntStateOf(state.tempoBpm.coerceIn(30, 240)) }
    var grid by remember { mutableStateOf(HumGrid.EIGHTH) }
    var doubtfulAccepted by remember { mutableStateOf(false) }
    var previewMelody by remember { mutableStateOf<Melody?>(null) }
    var doubtfulCandidate by remember { mutableStateOf<Melody?>(null) }
    var previewPlaying by remember { mutableStateOf(false) }
    var previewPlayingPos by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var previewToken by remember { mutableIntStateOf(0) }
    var countIn by remember { mutableStateOf(true) }
    var countdownBeat by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val liveFlow = remember(capture) {
        capture?.live ?: kotlinx.coroutines.flow.MutableStateFlow<HumLiveReading?>(null)
    }
    val liveReading by liveFlow.collectAsState()

    fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownBeat = 0
    }

    fun stopPreviewPlayback() {
        previewToken++
        previewPlaying = false
        previewPlayingPos = null
        player.stop()
    }

    fun stopMicAndCapture() {
        recording = false
        session?.stop()
        session = null
        capture?.cancel()
        capture = null
    }

    fun clearTranscription() {
        analysis = null
        doubtfulAccepted = false
        previewMelody = null
        doubtfulCandidate = null
    }

    fun showTranscription(outcome: HumTranscriptionOutcome) {
        doubtfulCandidate = (outcome as? HumTranscriptionOutcome.Unreliable)?.candidate
        previewMelody = (outcome as? HumTranscriptionOutcome.Success)?.melody
            ?: doubtfulCandidate.takeIf { doubtfulAccepted }
        status = if (outcome is HumTranscriptionOutcome.Unreliable && previewMelody != null) {
            tr("Transcription incertaine : écoutez-la et vérifiez les notes avant de remplacer la portée.", "Uncertain transcription: listen to it and check the notes before replacing the staff.")
        } else {
            humOutcomeMessage(outcome)
        }
    }

    fun adjustRhythm(newTempo: Int, newGrid: HumGrid) {
        val prepared = analysis ?: return
        if (tempo == newTempo && grid == newGrid) return
        if (previewPlaying) stopPreviewPlayback()
        tempo = newTempo
        grid = newGrid
        showTranscription(prepared.transcribe(grid, tempo))
    }

    fun startRecording() {
        val mic = createLiveMicSession()
        if (mic == null) {
            status = tr("Capture micro indisponible sur cet appareil.", "Microphone capture is not available on this device.")
            return
        }
        clearTranscription()
        session = mic
        val current = HumCapture(scope)
        capture = current
        recording = mic.start(HUM_SAMPLE_RATE) { chunk -> current.offer(chunk) }
        if (recording) {
            status = tr("Fredonnez jusqu’à 20 secondes puis appuyez sur Terminer.", "Hum for up to 20 seconds, then tap Finish.")
        } else {
            stopMicAndCapture()
            status = tr("Impossible de démarrer le microphone. Réessayez.", "Could not start the microphone. Try again.")
        }
    }

    fun startCountdownThenRecord() {
        val beats = state.melody.time.beats.coerceAtLeast(1)
        val beatMs = (60_000L / tempo.coerceAtLeast(1)).coerceAtLeast(1L)
        clearTranscription()
        status = tr("Décompte… fredonnez dès la fin des clics.", "Count-in… start humming when the clicks end.")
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

    fun cancelAllAudioAndTasks() {
        stopCountdown()
        transcriptionJob?.cancel()
        transcriptionJob = null
        busy = false
        clearTranscription()
        stopMicAndCapture()
        stopPreviewPlayback()
    }

    OnAppBackground {
        if (countdownJob != null) {
            stopCountdown()
            player.stop()
            status = tr("Décompte interrompu. Réessayez.", "Count-in interrupted. Try again.")
        }
        if (recording) {
            stopMicAndCapture()
            status = tr("Enregistrement interrompu. Réessayez.", "Recording interrupted. Try again.")
        }
        if (previewPlaying) stopPreviewPlayback()
    }

    LaunchedEffect(Unit) {
        onStopMainPlayback()
    }

    DisposableEffect(Unit) {
        onDispose {
            countdownJob?.cancel()
            transcriptionJob?.cancel()
            session?.stop()
            capture?.cancel()
            player.stop()
        }
    }

    AlertDialog(
        onDismissRequest = {
            cancelAllAudioAndTasks()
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
                Text(status, fontSize = 14.sp, color = palette.muted)

                if (analysis != null && !recording && !busy) {
                    Text(tr("Tempo de la partition · $tempo BPM", "Score tempo · $tempo BPM"), fontSize = 14.sp, color = palette.ink)
                    Slider(
                        value = tempo.toFloat(),
                        onValueChange = { adjustRhythm(it.roundToInt(), grid) },
                        valueRange = 30f..240f,
                        modifier = Modifier.semantics { contentDescription = tr("Tempo de la partition", "Score tempo") },
                    )
                    Text(tr("Précision du rythme", "Rhythm precision"), fontSize = 14.sp, color = palette.ink)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HumGrid.entries.forEach { option ->
                            FilterChip(
                                selected = grid == option,
                                onClick = { adjustRhythm(tempo, option) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
                val preview = previewMelody
                if (preview == null || recording || busy) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            if (countdownJob != null) {
                                stopCountdown()
                                player.stop()
                                status = tr("Appuyez sur Enregistrer puis fredonnez une courte phrase.", "Tap Record, then hum a short phrase.")
                            } else if (!recording) {
                                stopPreviewPlayback()
                                onStopMainPlayback()
                                if (countIn) startCountdownThenRecord() else startRecording()
                            } else {
                                recording = false
                                session?.stop()
                                session = null
                                val finished = capture
                                capture = null
                                busy = true
                                status = tr("Transcription en cours…", "Transcribing…")
                                val bpm = tempo
                                val time = state.melody.time
                                val key = state.melody.key
                                val selectedGrid = grid
                                transcriptionJob = scope.launch {
                                    try {
                                        val samples = finished?.finish() ?: FloatArray(0)
                                        val (prepared, outcome) = withContext(Dispatchers.Default) {
                                            val prepared = analyzeHumSamples(samples, bpm, time, key)
                                            prepared to prepared.transcribe(selectedGrid)
                                        }
                                        analysis = prepared.takeIf { outcome is HumTranscriptionOutcome.Success || outcome is HumTranscriptionOutcome.Unreliable }
                                        showTranscription(outcome)
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        status = tr("La transcription a échoué. Réessayez.", "Transcription failed. Try again.")
                                    } finally {
                                        busy = false
                                        transcriptionJob = null
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when {
                                recording -> tr("Terminer et transcrire", "Finish and transcribe")
                                countdownJob != null -> tr("Annuler le décompte", "Cancel the count-in")
                                else -> tr("Enregistrer", "Save")
                            },
                        )
                    }
                    if (!recording && !busy && countdownJob == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("Décompte d’une mesure", "One-measure count-in"), modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Switch(checked = countIn, onCheckedChange = { countIn = it })
                        }
                    }
                    if (countdownJob != null) {
                        val beats = state.melody.time.beats.coerceAtLeast(1)
                        Text(
                            text = (1..beats).joinToString(" ") { if (it <= countdownBeat) "$it…" else "·" },
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.sage,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (recording) {
                        val reading = liveReading
                        Text(
                            text = reading?.midi?.let { humLiveNoteLabel(it) } ?: "…",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.sage,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                        LinearProgressIndicator(
                            progress = { reading?.level ?: 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = tr("Niveau du micro", "Microphone level") },
                        )
                    }
                    val candidate = doubtfulCandidate
                    if (candidate != null && !recording && !busy) {
                        OutlinedButton(
                            onClick = {
                                doubtfulAccepted = true
                                showTranscription(HumTranscriptionOutcome.Unreliable(candidate))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("Afficher quand même", "Show anyway"))
                        }
                    }
                } else {
                    val displayedPreview = remember(preview, state.instrument) {
                        previewMelodyForDisplay(preview, state.instrument)
                    }
                    val noteCount = remember(preview) { preview.transcribedNoteCount() }
                    val measureCount = preview.measures.size
                    val previewNotesText = remember(displayedPreview) {
                        formatHumPreviewNotes(displayedPreview)
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.paper,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "$noteCount ${if (noteCount > 1) "notes" else "note"} · $measureCount ${if (measureCount > 1) "mesures" else "mesure"}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ink,
                            )
                            if (previewNotesText.isNotEmpty()) {
                                Text(
                                    text = tr("Notes : $previewNotesText", "Notes: $previewNotesText"),
                                    fontSize = 13.sp,
                                    color = palette.muted,
                                )
                            }
                            val activePos = previewPlayingPos
                            if (previewPlaying && activePos != null) {
                                val activeEvent = displayedPreview.measures
                                    .getOrNull(activePos.first)
                                    ?.events
                                    ?.getOrNull(activePos.second)
                                val playingLabel = when (activeEvent) {
                                    is Note -> tr("Lecture : ${formatHumPitchFrench(activeEvent.pitch)} (mes. ${activePos.first + 1})", "Playing: ${formatHumPitchFrench(activeEvent.pitch)} (m. ${activePos.first + 1})")
                                    is Rest -> tr("Lecture : silence (mes. ${activePos.first + 1})", "Playing: rest (m. ${activePos.first + 1})")
                                    null -> tr("Lecture en cours…", "Playing…")
                                }
                                Text(
                                    text = playingLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.sage,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (previewPlaying) {
                                        stopPreviewPlayback()
                                    } else {
                                        val token = ++previewToken
                                        previewPlaying = true
                                        previewPlayingPos = null
                                        player.playMelody(
                                            melody = preview,
                                            bpm = tempo,
                                            onEventPlaying = { m, e ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    if (previewToken == token && previewPlaying) {
                                                        previewPlayingPos = m to e
                                                    }
                                                }
                                            },
                                            onFinished = {
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    if (previewToken == token) {
                                                        previewPlaying = false
                                                        previewPlayingPos = null
                                                    }
                                                }
                                            },
                                            timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                            referenceA4Hz = state.tunerReferenceA4Hz,
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = if (previewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (previewPlaying) tr("Arrêter la préécoute", "Stop the preview") else tr("Écouter la transcription", "Listen to the transcription"))
                            }
                        }
                    }

                    if (state.melody.hasTranscribedNotes()) {
                        Text(
                            text = tr("Valider remplacera la portée actuelle (annulable ensuite avec Annuler).", "Confirming will replace the current staff (you can undo it afterwards)."),
                            fontSize = 13.sp,
                            color = palette.muted,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            stopPreviewPlayback()
                            clearTranscription()
                            status = tr("Appuyez sur Enregistrer puis fredonnez une courte phrase.", "Tap Record, then hum a short phrase.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Réessayer", "Try again"))
                    }
                }
            }
        },
        confirmButton = {
            val preview = previewMelody
            if (preview != null && !recording && !busy && preview.hasTranscribedNotes()) {
                Button(
                    onClick = {
                        cancelAllAudioAndTasks()
                        onApplyMelody(preview, tempo)
                    },
                ) {
                    Text(tr("Remplacer la portée", "Replace the staff"))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    cancelAllAudioAndTasks()
                    onDismiss()
                },
            ) { Text(tr("Annuler", "Cancel")) }
        },
    )
}

private fun formatHumPitchFrench(pitch: Pitch): String {
    val alter = when (pitch.alter) {
        2 -> "##"
        1 -> "#"
        -1 -> "b"
        -2 -> "bb"
        else -> ""
    }
    return "${frenchNoteName(pitch.step)}$alter${pitch.octave}"
}

private fun formatHumPreviewNotes(melody: Melody, maxNotes: Int = 16): String {
    val notes = melody.measures.flatMap { it.events }.filterIsInstance<Note>()
    if (notes.isEmpty()) return ""
    val shown = notes.take(maxNotes).joinToString(" · ") { formatHumPitchFrench(it.pitch) }
    return if (notes.size > maxNotes) "$shown…" else shown
}

@Composable
private fun SettingsDialog(
    referenceA4Hz: Double,
    onChangeReferenceA4: (Double) -> Unit,
    micPermission: MicPermissionState,
    languagePref: String?,
    onChangeLanguage: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Réglages", "Settings")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Microphone & Accordeur", "Microphone & Tuner"), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.ink)
                if (micPermission.granted) {
                    Text(
                        tr("Microphone autorisé : l'accordeur et la dictée « Fredonner » sont actifs dans la barre d'outils.", "Microphone allowed: the tuner and the “Hum” dictation are active in the toolbar."),
                        fontSize = 13.sp,
                        color = palette.muted,
                    )
                } else {
                    Text(
                        tr("Microphone non autorisé : l'accordeur et la dictée vocale demanderont l'autorisation à leur premier usage.", "Microphone not allowed: the tuner and voice dictation will ask for permission on first use."),
                        fontSize = 13.sp,
                        color = palette.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(onClick = micPermission.request) {
                            Text(tr("Autoriser le micro", "Allow the microphone"))
                        }
                        OutlinedButton(onClick = micPermission.openSettings) {
                            Text(tr("Réglages système", "System settings"))
                        }
                    }
                }
                HorizontalDivider(color = palette.divider)
                Text(tr("Diapason (La)", "Reference pitch (A)"), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(440.0, 442.0).forEach { hz ->
                        FilterChip(
                            selected = kotlin.math.abs(referenceA4Hz - hz) < 0.5,
                            onClick = { onChangeReferenceA4(hz) },
                            label = { Text("${hz.toInt()} Hz") },
                        )
                    }
                }
                HorizontalDivider(color = palette.divider)
                Text(tr("Langue", "Language"), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.ink)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        null to tr("Automatique", "Automatic"),
                        AppLanguage.FR.code to "Français",
                        AppLanguage.EN.code to "English",
                        AppLanguage.ES.code to "Español",
                        AppLanguage.DE.code to "Deutsch",
                        AppLanguage.IT.code to "Italiano",
                        AppLanguage.PT.code to "Português",
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = languagePref == code,
                            onClick = { onChangeLanguage(code) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    var showLicense by remember { mutableStateOf(false) }
    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Bravura · SIL Open Font License") },
            text = { Text(BRAVURA_LICENSE, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showLicense = false }) { Text(tr("Retour", "Back")) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            PilmilLegalSection(
                appName = "Fredonne",
                appSummary = tr("Bloc-notes mélodique à une voix, 100 % hors-ligne.", "Single-voice melody notepad, 100% offline."),
            )
        },
        dismissButton = { TextButton(onClick = { showLicense = true }) { Text(tr("Licence Bravura", "Bravura license")) } },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fermer", "Close")) }
        },
    )
}

/** Nom de note selon la langue : Do, Ré… en français ; C, D… en anglais. */
private fun frenchNoteName(step: Step): String = when (step) {
    Step.C -> tr("Do", "C")
    Step.D -> tr("Ré", "D")
    Step.E -> tr("Mi", "E")
    Step.F -> tr("Fa", "F")
    Step.G -> tr("Sol", "G")
    Step.A -> tr("La", "A")
    Step.B -> tr("Si", "B")
}

private fun formatKeyLabel(key: Key): String {
    val alter = when {
        key.tonicAlter > 0 -> "#"
        key.tonicAlter < 0 -> "b"
        else -> ""
    }
    val mode = if (key.mode == Mode.MAJOR) "maj" else "min"
    return "${frenchNoteName(key.tonicStep)}$alter $mode"
}

private fun instrumentLabel(instrument: Instrument): String = when (instrument.id) {
    "flute" -> tr("Flûte (Ut)", "Flute (C)")
    "oboe" -> tr("Hautbois (Ut)", "Oboe (C)")
    "clarinet_bb" -> tr("Clarinette (Sib)", "Clarinet (Bb)")
    "sax_soprano" -> tr("Saxophone soprano (Sib)", "Soprano saxophone (Bb)")
    "sax_alto" -> tr("Saxophone alto (Mib)", "Alto saxophone (Eb)")
    "sax_tenor" -> tr("Saxophone ténor (Sib)", "Tenor saxophone (Bb)")
    "sax_baritone" -> tr("Saxophone baryton (Mib)", "Baritone saxophone (Eb)")
    "trumpet_bb" -> tr("Trompette (Sib)", "Trumpet (Bb)")
    "horn_f" -> tr("Cor (Fa)", "Horn (F)")
    "trombone" -> tr("Trombone (Ut, Clé de Fa)", "Trombone (C, bass clef)")
    "violin" -> tr("Violon (Ut)", "Violin (C)")
    "harp_celtic" -> tr("Harpe celtique (Ut, diatonique)", "Celtic harp (C, diatonic)")
    "harp_pedal" -> tr("Harpe à pédales (Concert, 47 cordes)", "Pedal harp (concert, 47 strings)")
    "guitar" -> tr("Guitare (Ut, 8va)", "Guitar (C, 8va)")
    "bass_electric" -> tr("Basse électrique (Clé de Fa, 8vb)", "Electric bass (bass clef, 8vb)")
    "contrabass" -> tr("Contrebasse (Clé de Fa, 8vb)", "Double bass (bass clef, 8vb)")
    "voice_soprano" -> tr("Voix Soprano", "Soprano voice")
    "voice_alto" -> tr("Voix Alto", "Alto voice")
    "voice_tenor" -> tr("Voix Ténor (Sol 8vb)", "Tenor voice (G, 8vb)")
    "voice_bass" -> tr("Voix Basse (Clé de Fa)", "Bass voice (bass clef)")
    else -> instrument.id
}
