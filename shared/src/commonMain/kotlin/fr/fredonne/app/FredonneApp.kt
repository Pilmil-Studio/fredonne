package fr.fredonne.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import fr.fredonne.core.music.Instruments
import fr.fredonne.core.music.MidiInputEvent
import fr.fredonne.core.music.Note
import fr.fredonne.core.music.PracticeLoop
import fr.fredonne.core.music.chordSymbolToMidiVoicing
import fr.fredonne.core.music.suggestRangeAdaptation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val AUTOSAVE_DELAY_MS = 700L
private const val MIC_TOOL_TUNER = "tuner"
private const val MIC_TOOL_HUM = "hum"
private const val MIC_TOOL_PLAY_ALONG = "playalong"
private val COMPACT_LYRICS_MAX_HEIGHT = 520.dp
private val COMPACT_LYRICS_HIDE_TITLE_HEIGHT = 360.dp

private enum class ActiveScreen { ONBOARDING, LIBRARY, PUPITRE, EDITOR }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FredonneApp(
    initialOnboarded: Boolean? = null,
    initialEditorState: EditorState? = null,
    initialReadingMode: Boolean = false,
    initialPupitreNightMode: Boolean? = null,
    initialIncomingImport: ImportedFile? = null,
    onIncomingImportConsumed: (ImportedFile) -> Unit = {},
    initialQuickHumTrigger: Int = 0,
    onQuickHumConsumed: () -> Unit = {},
) {
    val palette = LocalFredonnePalette.current
    val prefs = rememberFredonnePrefs()
    val ioScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var languagePref by remember {
        Strings.language = AppLanguage.fromPreference(prefs.language)
        mutableStateOf(prefs.language)
    }
    var keyboardOctaves by remember { mutableStateOf(prefs.keyboardOctaves) }
    var keyboardScaleOnly by remember { mutableStateOf(prefs.keyboardScaleOnly) }
    var pupitreNightMode by remember { mutableStateOf(initialPupitreNightMode ?: prefs.pupitreNightMode) }
    var showNoteNamesOnStaff by remember { mutableStateOf(prefs.showNoteNamesOnStaff) }
    var playNoteOnTap by remember { mutableStateOf(prefs.playNoteOnTap) }
    var pedalConfig by remember {
        mutableStateOf(
            PedalConfig(
                mode = PedalActionMode.fromPref(prefs.pedalMode),
                swapDirection = prefs.pedalSwapDirection,
                allowVolumeKeys = prefs.pedalAllowVolumeKeys,
            ),
        )
    }
    var lastPedalDiagnostic by remember { mutableStateOf<PedalDiagnostic?>(null) }
    var libraryMeta by remember { mutableStateOf(ScoreLibraryMeta.decode(prefs.libraryMetaSerialized)) }

    val sessionStoreHolder = rememberSessionStore()
    val libraryStoreHolder = rememberScoreFolderStore(SCORES_FOLDER)
    val trashStoreHolder = rememberScoreFolderStore(TRASH_FOLDER)
    val historyStoreHolder = rememberScoreFolderStore(HISTORY_FOLDER)
    val sessionRepository = remember { SessionRepository(sessionStoreHolder) }
    val libraryRepository = remember {
        ScoreLibraryRepository(libraryStoreHolder, trashStoreHolder, ScoreHistory(historyStoreHolder))
    }
    val autosaver = remember { ScoreAutosaver(sessionRepository, libraryRepository) }
    val sessionCoordinator = remember(autosaver, libraryRepository) {
        ScoreSessionCoordinator(autosaver, libraryRepository::newId) { block ->
            withContext(ioDispatcher) { block() }
        }
    }
    val persistenceEnabled = initialEditorState == null

    var onboarded by rememberSaveable { mutableStateOf(initialOnboarded ?: prefs.onboarded) }
    var isRestoring by remember { mutableStateOf(persistenceEnabled) }
    var currentScoreId by remember { mutableStateOf<String?>(null) }
    var state by remember {
        mutableStateOf(
            initialEditorState ?: EditorState(
                instrument = prefs.preferredInstrumentId?.let(Instruments::byId),
                scaleCheckEnabled = prefs.scaleCheckEnabled,
            ),
        )
    }
    var lastSavedSnapshot by remember { mutableStateOf<EditorState?>(state.withoutTransientState()) }
    var lastWriteFailed by rememberSaveable { mutableStateOf(false) }
    var showSaveError by rememberSaveable { mutableStateOf(false) }
    var keptSession by rememberSaveable { mutableStateOf<String?>(null) }
    var showSavedBriefly by remember { mutableStateOf(false) }
    var showLibraryScreen by rememberSaveable { mutableStateOf(false) }
    var readingMode by rememberSaveable { mutableStateOf(initialReadingMode) }
    var libraryEntries by remember { mutableStateOf<List<SavedScoreEntry>>(emptyList()) }
    var deletedEntries by remember { mutableStateOf<List<SavedScoreEntry>?>(emptyList()) }
    var libraryError by rememberSaveable { mutableStateOf<String?>(null) }

    var activeSetlist by remember { mutableStateOf<ConcertSetlist?>(null) }
    var activeSetlistIndex by remember { mutableIntStateOf(0) }

    var showTunerDialog by rememberSaveable { mutableStateOf(false) }
    var showHumDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayAlong by rememberSaveable { mutableStateOf(false) }
    var showKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showInstrumentDialog by rememberSaveable { mutableStateOf(false) }
    var showFormatsDialog by rememberSaveable { mutableStateOf(false) }
    var formatsInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var showRehearsalDialog by rememberSaveable { mutableStateOf(false) }
    var rehearsalInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var showNoteActionsDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showConfirmClearDialog by rememberSaveable { mutableStateOf(false) }
    var showOverflowMenu by rememberSaveable { mutableStateOf(false) }
    var lyricsInputMode by rememberSaveable { mutableStateOf(false) }
    var lyricsFieldFocused by remember { mutableStateOf(false) }
    var baseOctave by rememberSaveable { mutableIntStateOf(4) }
    var progressiveTempoRamp by rememberSaveable { mutableStateOf(false) }
    var loopCompletedCount by remember { mutableIntStateOf(0) }
    var pupitreAccompaniment by rememberSaveable { mutableStateOf(false) }
    var autoScrollSpeed by rememberSaveable { mutableIntStateOf(0) }
    var staffZoom by remember { mutableStateOf(1f) }
    var pedalBannerText by remember { mutableStateOf<String?>(null) }

    var pendingMicTool by rememberSaveable { mutableStateOf<String?>(null) }
    var showMicDeniedDialog by rememberSaveable { mutableStateOf(false) }
    val micPermission = rememberMicPermissionState { granted ->
        val tool = pendingMicTool
        if (tool != null) {
            pendingMicTool = null
            if (!granted) {
                showMicDeniedDialog = true
            } else when (tool) {
                MIC_TOOL_TUNER -> {
                    rehearsalInitialTab = 1
                    showRehearsalDialog = true
                }
                MIC_TOOL_PLAY_ALONG -> showPlayAlong = true
                else -> showHumDialog = true
            }
        }
    }

    val player = remember { TonePlayer() }
    var isPlaying by remember { mutableStateOf(false) }
    var playingPosition by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var playbackEventTick by remember { mutableIntStateOf(0) }
    var playbackGeneration by remember { mutableIntStateOf(0) }
    val pageTurnEvents = remember { MutableSharedFlow<PageTurnDirection>(extraBufferCapacity = 8) }

    fun notify(message: String) {
        ioScope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun updateMeta(next: ScoreLibraryMeta) {
        libraryMeta = next
        if (persistenceEnabled) prefs.libraryMetaSerialized = next.encode()
    }

    fun applySaveResult(result: AutosaveResult): Boolean {
        val hadFailed = lastWriteFailed
        currentScoreId = result.score.id
        lastWriteFailed = !result.saved
        if (lastWriteFailed) {
            showSavedBriefly = false
            showSaveError = true
        } else {
            showSaveError = false
            val snap = result.score.state.withoutTransientState()
            val changed = lastSavedSnapshot != snap
            lastSavedSnapshot = snap
            if (persistenceEnabled && onboarded && (hadFailed || (changed && result.score.id != null))) {
                showSavedBriefly = true
            }
        }
        return result.saved
    }

    fun persistAsync() {
        if (!persistenceEnabled || !onboarded || isRestoring) return
        ioScope.launch {
            sessionCoordinator.withLock {
                if (!persistenceEnabled || !onboarded || isRestoring) return@withLock
                val snapshot = CurrentScore(currentScoreId, state)
                val result = withContext(ioDispatcher) { autosaver.save(snapshot) }
                applySaveResult(result)
            }
        }
    }

    fun refreshLibraryAsync() {
        ioScope.launch {
            val (entries, deleted) = withContext(ioDispatcher) {
                libraryRepository.list() to libraryRepository.deleted()
            }
            libraryEntries = entries
            deletedEntries = deleted
        }
    }

    // Restauration asynchrone hors thread UI (Issue #34)
    LaunchedEffect(persistenceEnabled) {
        if (!persistenceEnabled) {
            isRestoring = false
            return@LaunchedEffect
        }
        sessionCoordinator.withLock {
            val restored = withContext(ioDispatcher) { autosaver.restore(keptSession) }
            if (restored != null) {
                currentScoreId = restored.id
                state = restored.state
                lastSavedSnapshot = restored.state.withoutTransientState()
            }
            isRestoring = false
        }
        if (showLibraryScreen) refreshLibraryAsync()
    }

    LaunchedEffect(showSavedBriefly) {
        if (showSavedBriefly) {
            delay(2500L)
            showSavedBriefly = false
        }
    }

    LaunchedEffect(pedalBannerText) {
        if (pedalBannerText != null) {
            delay(1800L)
            pedalBannerText = null
        }
    }

    // Exclut le curseur et la sélection transitoire : la lecture ne déclenche jamais d'autosave (#34)
    val persistable = remember(state) { state.withoutTransientState() }
    val saveStatus = remember(persistenceEnabled, currentScoreId, persistable, lastSavedSnapshot, lastWriteFailed) {
        resolveSaveStatus(
            persistenceEnabled = persistenceEnabled,
            hasScoreId = currentScoreId != null,
            hasUnsavedChanges = persistable != lastSavedSnapshot,
            lastWriteFailed = lastWriteFailed,
        )
    }

    // L'éditeur ne survit pas à une rotation : sans cette copie, une écriture refusée perdrait la version à l'écran.
    LaunchedEffect(persistable, currentScoreId, lastWriteFailed, isRestoring) {
        if (!isRestoring) keptSession = unsavedSession(CurrentScore(currentScoreId, state), lastWriteFailed)
    }

    LaunchedEffect(persistable, onboarded, isRestoring) {
        if (!persistenceEnabled || !onboarded || isRestoring) return@LaunchedEffect
        delay(AUTOSAVE_DELAY_MS)
        persistAsync()
    }
    OnAppBackground { persistAsync() }

    fun stopPlayback() {
        playbackGeneration++
        isPlaying = false
        playingPosition = null
        loopCompletedCount = 0
        player.stop()
    }

    // Lecture découplée d'EditorState : ne mute jamais `state` pendant la lecture (#34)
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
                ioScope.launch(Dispatchers.Main.immediate) {
                    if (!isPlaying || generation != playbackGeneration) return@launch
                    reachedFirstEvent = true
                    playingPosition = (m + loopOffset) to e
                    playbackEventTick++
                }
            },
            onFinished = {
                ioScope.launch(Dispatchers.Main.immediate) {
                    if (!isPlaying || generation != playbackGeneration) return@launch
                    if (state.loopEnabled && reachedFirstEvent) {
                        loopCompletedCount++
                        if (progressiveTempoRamp && loopCompletedCount % 2 == 0 && state.tempoBpm < 240) {
                            state = state.setTempo((state.tempoBpm + 5).coerceAtMost(240))
                        }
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
            reverbMix = current.reverbLevel,
            humanize = current.humanizePlayback,
            withAccompaniment = current.accompanimentEnabled,
        )
    }

    fun togglePlayback() {
        if (isPlaying) stopPlayback()
        else {
            isPlaying = true
            launchPlayback()
        }
    }

    DisposableEffect(Unit) { onDispose { player.stop() } }

    fun switchToAsync(next: CurrentScore, after: () -> Unit = {}) {
        ioScope.launch {
            sessionCoordinator.switchTo(
                persistenceEnabled = persistenceEnabled,
                readCurrent = { CurrentScore(currentScoreId, state) },
                next = next,
            ) { result ->
                if (applySaveResult(result)) {
                    stopPlayback()
                    state = result.score.state
                    after()
                }
            }
        }
    }

    var pendingHumAudioFile by remember { mutableStateOf<ImportedFile?>(null) }
    var humAutoStart by remember { mutableStateOf(false) }
    var lastMidiNoteLabel by remember { mutableStateOf<String?>(null) }

    // Déclenchement rapide en 1 appui depuis le widget Android « Fredonner »
    LaunchedEffect(initialQuickHumTrigger) {
        if (initialQuickHumTrigger <= 0) return@LaunchedEffect
        snapshotFlow { isRestoring }.first { !it }
        prefs.onboarded = true
        onboarded = true
        showLibraryScreen = false
        readingMode = false
        pendingHumAudioFile = null
        if (micPermission.granted) {
            humAutoStart = true
            showHumDialog = true
        } else {
            humAutoStart = true
            pendingMicTool = MIC_TOOL_HUM
            micPermission.request()
        }
        onQuickHumConsumed()
    }

    // Ouverture d'un fichier reçu depuis une autre application (ACTION_VIEW / ACTION_SEND)
    LaunchedEffect(initialIncomingImport) {
        val incoming = initialIncomingImport ?: return@LaunchedEffect
        snapshotFlow { isRestoring }.first { !it }
        if (isAudioFileName(incoming.fileName)) {
            prefs.onboarded = true
            onboarded = true
            showLibraryScreen = false
            readingMode = false
            humAutoStart = false
            pendingHumAudioFile = incoming
            showHumDialog = true
            onIncomingImportConsumed(incoming)
            return@LaunchedEffect
        }
        val parsed = withContext(Dispatchers.Default) {
            runCatching { parseImportedScore(state, incoming) }
        }
        parsed.onSuccess { (updated, msg) ->
            prefs.onboarded = true
            onboarded = true
            switchToAsync(
                CurrentScore(null, updated.copy(title = incoming.fileName.substringBeforeLast('.'), undoStack = emptyList(), redoStack = emptyList())),
            ) { notify(msg) }
        }.onFailure { e ->
            notify(e.message ?: tr("Impossible d'ouvrir ce fichier.", "Unable to open this file."))
        }
        onIncomingImportConsumed(incoming)
    }

    fun openContent(content: EditorState) {
        switchToAsync(CurrentScore(null, content.copy(title = content.title, undoStack = emptyList(), redoStack = emptyList())))
    }

    fun openLibrary() {
        stopPlayback()
        persistAsync()
        refreshLibraryAsync()
        showLibraryScreen = true
    }

    fun openSetlistItem(setlist: ConcertSetlist, index: Int, direction: Int = 1) {
        ioScope.launch {
            val byId = withContext(ioDispatcher) { libraryRepository.list() }.associateBy { it.id }
            // Résoudre uniquement les morceaux encore présents pour garder un index et des bornes exacts.
            val availableIds = setlist.scoreIds.filter { it in byId }
            if (availableIds.isEmpty()) {
                notify(tr("Aucun autre morceau disponible dans cette liste.", "No other piece available in this setlist."))
                return@launch
            }
            var i = index
            while (i in setlist.scoreIds.indices && setlist.scoreIds[i] !in byId) i += direction
            val targetId = setlist.scoreIds.getOrNull(i)
            val entry = targetId?.let { byId[it] }
            if (entry == null) {
                notify(tr("Aucun autre morceau disponible dans cette liste.", "No other piece available in this setlist."))
                return@launch
            }
            val effectiveIndex = availableIds.indexOf(targetId).coerceAtLeast(0)
            val resolvedSetlist = setlist.copy(scoreIds = availableIds)
            switchToAsync(CurrentScore(entry.id, entry.state)) {
                activeSetlist = resolvedSetlist
                activeSetlistIndex = effectiveIndex
                showLibraryScreen = false
                readingMode = true
            }
        }
    }

    fun handlePedalAction(action: PedalAction, keyLabel: String) {
        lastPedalDiagnostic = PedalDiagnostic(keyLabel, action, epochMillis())
        when (action) {
            PedalAction.NextPage -> {
                pageTurnEvents.tryEmit(PageTurnDirection.NEXT)
                if (readingMode) pedalBannerText = tr("Page suivante", "Next page")
            }
            PedalAction.PreviousPage -> {
                pageTurnEvents.tryEmit(PageTurnDirection.PREVIOUS)
                if (readingMode) pedalBannerText = tr("Page précédente", "Previous page")
            }
            PedalAction.TogglePlayPause -> {
                togglePlayback()
                if (readingMode) pedalBannerText = if (isPlaying) tr("Lecture", "Playing") else tr("Arrêt", "Stopped")
            }
        }
    }

    // Mémorisations pour éviter de recalculer Verifier.check et displayedMelody à chaque frame
    val displayedMelody = remember(state.melody, state.instrument, state.concertPitchView) {
        state.displayedMelody
    }
    val mainIssues = remember(state.melody, state.lowerVoice, state.instrument, state.scaleCheckEnabled, state.ignoredOutOfScalePitchClasses) {
        state.issues
    }
    val activeIssues = remember(state.melody, state.lowerVoice, state.activeVoice, state.instrument, state.scaleCheckEnabled, state.ignoredOutOfScalePitchClasses) {
        state.activeVoiceIssues
    }
    val lowerIssues = remember(state.lowerVoice, state.instrument, state.scaleCheckEnabled, state.ignoredOutOfScalePitchClasses) {
        state.lowerVoiceIssues
    }

    val hasModalOverlay = showTunerDialog || showHumDialog || showPlayAlong || showMicDeniedDialog ||
        showKeyDialog || showInstrumentDialog || showFormatsDialog || showRehearsalDialog ||
        showNoteActionsDialog || showAboutDialog || showConfirmClearDialog || showOverflowMenu

    val midiStatus = rememberMidiInputBridge(enabled = onboarded && !isRestoring) { event ->
        if (event is MidiInputEvent.NoteOn) {
            lastMidiNoteLabel = humLiveNoteLabel(event.midiNote)
            player.playSingleNote(
                midi = event.midiNote,
                timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                referenceA4Hz = state.tunerReferenceA4Hz,
            )
            if (!readingMode && !showLibraryScreen && !hasModalOverlay && !showSettingsDialog) {
                state = state.insertMidiNote(event.midiNote)
            }
        }
    }

    SystemBackHandler(enabled = readingMode) {
        readingMode = false
        activeSetlist = null
    }
    SystemBackHandler(enabled = showLibraryScreen) { showLibraryScreen = false }
    SystemBackHandler(enabled = lyricsInputMode && !readingMode && !showLibraryScreen) { lyricsInputMode = false }

    val activeScreen = when {
        !onboarded -> ActiveScreen.ONBOARDING
        showLibraryScreen -> ActiveScreen.LIBRARY
        readingMode -> ActiveScreen.PUPITRE
        else -> ActiveScreen.EDITOR
    }

    val rootModifier = Modifier
        .fillMaxSize()
        .onPreviewKeyEvent { event ->
            if (hasModalOverlay || (!readingMode && lyricsFieldFocused)) {
                false
            } else {
                val allowArrows = readingMode || (!lyricsInputMode && !showSettingsDialog)
                val allowEditorShortcuts = activeScreen == ActiveScreen.EDITOR && !readingMode && !showLibraryScreen && !lyricsInputMode && !showSettingsDialog
                when (
                    val res = resolveEditorOrPedalKey(
                        key = event.key,
                        type = event.type,
                        ctrl = event.isCtrlPressed,
                        shift = event.isShiftPressed,
                        alt = event.isAltPressed,
                        meta = event.isMetaPressed,
                        allowArrows = allowArrows,
                        allowEditorShortcuts = allowEditorShortcuts,
                        pedalConfig = pedalConfig,
                    )
                ) {
                    is KeyResolution.Pedal -> {
                        if (!showSettingsDialog) {
                            handlePedalAction(res.action, pedalKeyDisplayName(event.key))
                        } else {
                            lastPedalDiagnostic = PedalDiagnostic(pedalKeyDisplayName(event.key), res.action, epochMillis())
                        }
                        true
                    }
                    is KeyResolution.Shortcut -> {
                        when (val shortcut = res.shortcut) {
                            EditorShortcut.TogglePlayPause -> togglePlayback()
                            EditorShortcut.Undo -> if (!isPlaying) state = state.undo()
                            EditorShortcut.Redo -> if (!isPlaying) state = state.redo()
                            is EditorShortcut.InsertStep -> {
                                val pitch = fr.fredonne.core.music.Pitch(shortcut.step, baseOctave, displayedMelody.key.diatonicAlter(shortcut.step))
                                player.playSingleNote(
                                    midi = state.soundingPitchFor(pitch).midi,
                                    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                    referenceA4Hz = state.tunerReferenceA4Hz,
                                )
                                state = state.insertDisplayedNote(pitch)
                            }
                            EditorShortcut.InsertRest -> state = state.insertRest()
                            is EditorShortcut.SelectDuration -> state = state.setDuration(shortcut.duration)
                            EditorShortcut.ToggleDotted -> state = state.toggleDotted()
                            EditorShortcut.ToggleTuplet -> state = state.toggleTupletAtCursor()
                            EditorShortcut.CursorLeft -> state = state.moveCursorLeft()
                            EditorShortcut.CursorRight -> state = state.moveCursorRight()
                            is EditorShortcut.ShiftStep -> {
                                val idx = state.cursorEventIndex - 1
                                if (idx >= 0) {
                                    val next = state.movePitchByDegrees(state.cursorMeasure, idx, shortcut.delta)
                                    state = next
                                    next.noteBeforeCursor?.let { n ->
                                        player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(next.instrument), referenceA4Hz = next.tunerReferenceA4Hz)
                                    }
                                }
                            }
                            is EditorShortcut.ShiftSemitone -> {
                                val next = state.shiftPitchBySemitones(shortcut.delta)
                                state = next
                                next.noteBeforeCursor?.let { n ->
                                    player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(next.instrument), referenceA4Hz = next.tunerReferenceA4Hz)
                                }
                            }
                            is EditorShortcut.ShiftOctave -> {
                                val next = state.shiftPitchBySemitones(shortcut.delta * 12)
                                state = next
                                next.noteBeforeCursor?.let { n ->
                                    player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(next.instrument), referenceA4Hz = next.tunerReferenceA4Hz)
                                }
                            }
                            EditorShortcut.Delete -> state = state.deleteAtCursor()
                            EditorShortcut.AddMeasure -> state = state.addMeasure()
                            EditorShortcut.ToggleVoice -> {
                                val next = if (state.lowerVoice == null) state.enableLowerVoice().selectVoice(1)
                                else state.selectVoice(if (state.activeVoice == 0) 1 else 0)
                                state = next
                                baseOctave = if (next.activeVoice == 1) 3 else 4
                            }
                            EditorShortcut.CopyMeasures -> state = state.copySelectedMeasures()
                            EditorShortcut.PasteMeasures -> state = state.pasteMeasuresAtCursor()
                            EditorShortcut.OpenExport -> {
                                formatsInitialTab = 0
                                showFormatsDialog = true
                            }
                        }
                        true
                    }
                    null -> false
                }
            }
        }

    Box(modifier = rootModifier) {
        Crossfade(
            targetState = activeScreen,
            animationSpec = tween(150),
            label = "fredonne-screen",
        ) { screen ->
            when (screen) {
                ActiveScreen.ONBOARDING -> {
                    OnboardingScreen { action ->
                        state = startEditorState(action, state.instrument).copy(scaleCheckEnabled = prefs.scaleCheckEnabled)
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
                                formatsInitialTab = 3
                                showFormatsDialog = true
                            }
                            StartAction.LIBRARY -> openLibrary()
                            StartAction.PLAY, StartAction.SAMPLE -> Unit
                        }
                    }
                }

                ActiveScreen.LIBRARY -> {
                    ScoreLibraryScreen(
                        currentState = state,
                        currentScoreId = currentScoreId,
                        entries = libraryEntries,
                        deletedEntries = deletedEntries,
                        meta = libraryMeta,
                        onUpdateMeta = ::updateMeta,
                        onSaveCurrent = { titleInput, asNew ->
                            val expectedId = currentScoreId
                            val expectedContent = state
                            val trimmedTitle = titleInput.trim()
                            ioScope.launch {
                                sessionCoordinator.saveCurrent(
                                    expectedId = expectedId,
                                    expectedContent = expectedContent,
                                    trimmedTitle = trimmedTitle,
                                    asNew = asNew,
                                    persistenceEnabled = persistenceEnabled,
                                    canPersist = { onboarded && !isRestoring },
                                    readCurrent = { CurrentScore(currentScoreId, state) },
                                    onStateUpdated = { target ->
                                        currentScoreId = target.id
                                        state = target.state
                                    },
                                    onSaved = { result ->
                                        if (applySaveResult(result) && asNew) {
                                            stopPlayback()
                                            state = result.score.state
                                        }
                                    },
                                )
                                refreshLibraryAsync()
                            }
                        },
                        onOpenEntry = { entry ->
                            if (entry.id == currentScoreId) {
                                showLibraryScreen = false
                            } else {
                                switchToAsync(CurrentScore(entry.id, entry.state)) {
                                    activeSetlist = null
                                    showLibraryScreen = false
                                }
                            }
                        },
                        onOpenEntryInPupitre = { entry ->
                            if (entry.id == currentScoreId) {
                                activeSetlist = null
                                showLibraryScreen = false
                                readingMode = true
                            } else {
                                switchToAsync(CurrentScore(entry.id, entry.state)) {
                                    activeSetlist = null
                                    showLibraryScreen = false
                                    readingMode = true
                                }
                            }
                        },
                        onOpenSetlistInPupitre = { setlist -> openSetlistItem(setlist, 0) },
                        onNewScore = {
                            switchToAsync(
                                CurrentScore(
                                    null,
                                    EditorState(
                                        instrument = prefs.preferredInstrumentId?.let(Instruments::byId),
                                        scaleCheckEnabled = prefs.scaleCheckEnabled,
                                    ),
                                ),
                            ) {
                                activeSetlist = null
                                showLibraryScreen = false
                            }
                        },
                        onDuplicateEntry = { entry ->
                            val copyState = entry.state.copy(
                                title = (entry.state.title.ifBlank { tr("Sans titre", "Untitled") }) + tr(" (copie)", " (copy)"),
                                undoStack = emptyList(),
                                redoStack = emptyList(),
                            )
                            switchToAsync(CurrentScore(libraryRepository.newId(), copyState)) { refreshLibraryAsync() }
                        },
                        onDeleteEntry = { entry ->
                            val blank = EditorState(instrument = prefs.preferredInstrumentId?.let(Instruments::byId))
                            ioScope.launch {
                                sessionCoordinator.deleteEntry(
                                    entryId = entry.id,
                                    blank = blank,
                                    readCurrent = { CurrentScore(currentScoreId, state) },
                                ) { wasOpen, result ->
                                    if (!result.saved) {
                                        libraryError = tr("La partition n’a pas été mise à la corbeille.", "Could not move score to trash.")
                                    } else if (wasOpen && applySaveResult(result)) {
                                        stopPlayback()
                                        state = result.score.state
                                    }
                                }
                                refreshLibraryAsync()
                            }
                        },
                        onRestoreDeleted = { entry ->
                            ioScope.launch {
                                val ok = sessionCoordinator.withLock {
                                    withContext(ioDispatcher) { libraryRepository.restoreDeleted(entry.id) }
                                }
                                if (!ok) libraryError = tr("Restauration impossible.", "Could not restore.")
                                refreshLibraryAsync()
                            }
                        },
                        onDeleteForever = { entry ->
                            ioScope.launch {
                                val ok = sessionCoordinator.withLock {
                                    withContext(ioDispatcher) { libraryRepository.deleteForever(entry.id) }
                                }
                                if (!ok) libraryError = tr("Suppression définitive impossible.", "Could not delete forever.")
                                refreshLibraryAsync()
                            }
                        },
                        loadVersions = { id -> libraryRepository.versions(id) },
                        onRestoreVersion = { version ->
                            ioScope.launch {
                                sessionCoordinator.withLock {
                                    val result = withContext(ioDispatcher) {
                                        autosaver.openVersion(CurrentScore(currentScoreId, state), version)
                                    }
                                    if (applySaveResult(result)) {
                                        stopPlayback()
                                        state = result.score.state
                                        showLibraryScreen = false
                                    }
                                }
                                refreshLibraryAsync()
                            }
                        },
                        onDismiss = { showLibraryScreen = false },
                    )
                }

                ActiveScreen.PUPITRE -> {
                    val setlist = activeSetlist
                    val setlistNav = setlist?.let {
                        PupitreSetlistNav(
                            setlistName = it.name,
                            positionIndex = activeSetlistIndex,
                            totalCount = it.scoreIds.size,
                            onPrevious = { openSetlistItem(it, activeSetlistIndex - 1, -1) },
                            onNext = { openSetlistItem(it, activeSetlistIndex + 1) },
                        )
                    }
                    PupitreScreen(
                        state = state,
                        isPlaying = isPlaying,
                        playingPosition = playingPosition,
                        playbackEventTick = playbackEventTick,
                        subtitle = "${formatKeyDisplay(displayedMelody.key)} · ${state.effectivePlaybackBpm} BPM" +
                            (state.instrument?.let { " · ${instrumentDisplayLabel(it)}" } ?: ""),
                        nightMode = pupitreNightMode,
                        onToggleNightMode = {
                            pupitreNightMode = !pupitreNightMode
                            prefs.pupitreNightMode = pupitreNightMode
                        },
                        withAccompaniment = state.accompanimentEnabled,
                        onToggleAccompaniment = { state = state.toggleAccompaniment() },
                        autoScrollSpeed = autoScrollSpeed,
                        onCycleAutoScroll = { autoScrollSpeed = when (autoScrollSpeed) { 0 -> 2; 2 -> 4; 4 -> 6; else -> 0 } },
                        saveStatus = saveStatus,
                        onRetrySave = ::persistAsync,
                        onTogglePlay = ::togglePlayback,
                        onUpdateState = { updated ->
                            val previous = state
                            val wasPlaying = isPlaying
                            if (wasPlaying) stopPlayback()
                            state = updated
                            if (shouldRestartPlaybackOnPupitreUpdate(wasPlaying, previous, updated)) {
                                isPlaying = true
                                launchPlayback(firstPass = false)
                            }
                        },
                        onStopPracticePlan = {
                            if (isPlaying) stopPlayback()
                            state = state.clearPracticePlan()
                        },
                        onPageTurn = { dir -> pageTurnEvents.tryEmit(dir) },
                        onOpenTuner = {
                            if (micPermission.granted) {
                                rehearsalInitialTab = 1
                                showRehearsalDialog = true
                            } else {
                                pendingMicTool = MIC_TOOL_TUNER
                                micPermission.request()
                            }
                        },
                        onOpenPlayAlong = {
                            if (micPermission.granted) showPlayAlong = true
                            else {
                                pendingMicTool = MIC_TOOL_PLAY_ALONG
                                micPermission.request()
                            }
                        },
                        setlistNav = setlistNav,
                        pedalStatusText = pedalBannerText,
                        onDismiss = {
                            readingMode = false
                            activeSetlist = null
                        },
                    ) { modifier, zoom ->
                        StaffCanvas(
                            state = state,
                            issues = mainIssues,
                            lowerIssues = lowerIssues,
                            playingPosition = playingPosition,
                            onSelectCursor = { _, _, _ -> },
                            modifier = modifier,
                            zoom = zoom,
                            editable = false,
                            showNoteNames = showNoteNamesOnStaff,
                            pageTurnEvents = pageTurnEvents,
                            pedalMode = pedalConfig.mode,
                            autoScrollSpeed = autoScrollSpeed,
                            isPlaying = isPlaying,
                            readingMode = true,
                        )
                    }
                }

                ActiveScreen.EDITOR -> {
                    var windowSize by remember { mutableStateOf(IntSize.Zero) }
                    val windowWidth = with(LocalDensity.current) { windowSize.width.toDp() }
                    val windowHeight = with(LocalDensity.current) { windowSize.height.toDp() }
                    val widthClass = windowWidthClassFor(windowWidth)
                    val isCompact = widthClass == WindowWidthClass.COMPACT
                    val compactLyrics = lyricsInputMode && lyricsFieldFocused &&
                        windowSize.height > 0 && windowHeight < COMPACT_LYRICS_MAX_HEIGHT
                    val hideTitle = compactLyrics && windowHeight < COMPACT_LYRICS_HIDE_TITLE_HEIGHT

                    Scaffold(
                        modifier = Modifier.onSizeChanged { windowSize = it },
                        containerColor = palette.paper,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            if (!hideTitle) Surface(color = palette.paper) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                        .heightIn(min = 64.dp)
                                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 4.dp)
                                            .then(
                                                if (lastWriteFailed) {
                                                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { persistAsync() }
                                                } else Modifier,
                                            ),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = state.title.ifBlank { "Fredonne" },
                                            color = palette.ink,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 18.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.semantics { heading() },
                                        )
                                        val playingNoteText = playingPosition?.let { (m, e) ->
                                            displayedMelody.measures.getOrNull(m)?.events?.getOrNull(e) as? Note
                                        }?.let { pitchDisplayName(it.pitch) }
                                        val subText = when {
                                            lastWriteFailed -> tr("Échec de l’enregistrement · Réessayer", "Save failed · Retry")
                                            isPlaying && playingNoteText != null -> trf("Lecture · {0}", "Playing · {0}", playingNoteText)
                                            else -> buildString {
                                                if (showSavedBriefly) append(tr("Enregistré", "Saved")).append(" · ")
                                                if (state.isTransposingInstrument) {
                                                    append(trf("Écrit : {0} · Réel : {1}", "Written: {0} · Concert: {1}", formatKeyDisplay(state.writtenKey), formatKeyDisplay(state.soundingKey)))
                                                } else {
                                                    append(formatKeyDisplay(displayedMelody.key))
                                                }
                                                append(" · ${state.melody.time.beats}/${state.melody.time.unit}")
                                                if (state.capoFret > 0) append(" · CAPO ${state.capoFret}")
                                                if (midiStatus.connectedDevices.isNotEmpty()) append(" · MIDI")
                                            }
                                        }
                                        Text(
                                            text = subText,
                                            fontSize = 12.sp,
                                            color = when {
                                                lastWriteFailed -> palette.warnRed
                                                isPlaying && playingNoteText != null -> palette.cursorTeal
                                                showSavedBriefly -> palette.sage
                                                else -> palette.muted
                                            },
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.semantics {
                                                if (lastWriteFailed) liveRegion = LiveRegionMode.Polite
                                            },
                                        )
                                    }
                                    // Sur smartphone portrait (COMPACT), limiter à 3 actions max pour préserver la lisibilité du titre
                                    if (!isCompact) {
                                        IconButton(onClick = ::openLibrary, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.LibraryMusic, contentDescription = tr("Mes partitions", "My scores"), tint = palette.ink)
                                        }
                                    }
                                    IconButton(onClick = ::togglePlayback, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) tr("Arrêter", "Stop") else tr("Écouter", "Play"),
                                            tint = palette.sage,
                                        )
                                    }
                                    IconButton(
                                        onClick = { state = state.undo() },
                                        enabled = state.canUndo && !isPlaying,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = tr("Annuler l’action", "Undo"))
                                    }
                                    if (!isCompact) {
                                        IconButton(
                                            onClick = { state = state.redo() },
                                            enabled = state.canRedo && !isPlaying,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = tr("Rétablir", "Redo"))
                                        }
                                    }
                                    Box {
                                        IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.MoreVert, contentDescription = tr("Plus d’options", "More options"), tint = palette.ink)
                                        }
                                        DropdownMenu(
                                            expanded = showOverflowMenu,
                                            onDismissRequest = { showOverflowMenu = false },
                                        ) {
                                            if (isCompact && state.canRedo && !isPlaying) {
                                                DropdownMenuItem(
                                                    text = { Text(tr("Rétablir", "Redo")) },
                                                    onClick = { showOverflowMenu = false; state = state.redo() },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(tr("Mes partitions", "My scores")) },
                                                onClick = { showOverflowMenu = false; openLibrary() },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Exporter · Importer · Ensemble", "Export · Import · Ensemble")) },
                                                onClick = { showOverflowMenu = false; formatsInitialTab = 0; showFormatsDialog = true },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Mode pupitre", "Music stand mode")) },
                                                onClick = { showOverflowMenu = false; readingMode = true },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Options note / mesure", "Note / measure options")) },
                                                onClick = { showOverflowMenu = false; showNoteActionsDialog = true },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Joue avec moi", "Play along")) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    if (micPermission.granted) showPlayAlong = true
                                                    else {
                                                        pendingMicTool = MIC_TOOL_PLAY_ALONG
                                                        micPermission.request()
                                                    }
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(if (state.lowerVoice == null) tr("Ajouter une voix 2", "Add voice 2") else tr("Retirer la voix 2", "Remove voice 2")) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    state = if (state.lowerVoice == null) state.enableLowerVoice() else state.disableLowerVoice()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Réglages & Pédale", "Settings & Pedal")) },
                                                onClick = { showOverflowMenu = false; showSettingsDialog = true },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Charger l’exemple (Frère Jacques)", "Load example (Frère Jacques)")) },
                                                onClick = { showOverflowMenu = false; openContent(state.loadSampleMelody()) },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Effacer la portée", "Clear staff")) },
                                                onClick = { showOverflowMenu = false; showConfirmClearDialog = true },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("À propos", "About")) },
                                                onClick = { showOverflowMenu = false; showAboutDialog = true },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    ) { padding ->
                        if (isRestoring) {
                            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = palette.sage)
                            }
                            return@Scaffold
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.paper)
                                .padding(padding)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(if (compactLyrics) 4.dp else 6.dp),
                        ) {
                            if (!compactLyrics) {
                                val chipScroll = rememberScrollState()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalFadeEdge(chipScroll, palette.paper)
                                        .horizontalScroll(chipScroll),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AssistChip(
                                        onClick = { stopPlayback(); showKeyDialog = true },
                                        label = { Text(trf("{0} · {1}/{2}", "{0} · {1}/{2}", formatKeyDisplay(state.soundingKey), state.melody.time.beats, state.melody.time.unit)) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = { showInstrumentDialog = true },
                                        label = { Text(state.instrument?.let { instrumentDisplayLabel(it) } ?: tr("Ut (standard)", "C (standard)")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    if (state.isTransposingInstrument) {
                                        FilterChip(
                                            selected = state.concertPitchView,
                                            onClick = { state = state.toggleConcertPitchView() },
                                            label = { Text(if (state.concertPitchView) tr("Sons réels", "Concert") else tr("Écrit", "Written")) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                    AssistChip(
                                        onClick = { formatsInitialTab = 0; showFormatsDialog = true },
                                        label = { Text(tr("Exporter", "Export")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = { readingMode = true },
                                        label = { Text(tr("Pupitre", "Stand")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = { rehearsalInitialTab = 0; showRehearsalDialog = true },
                                        label = {
                                            val suffix = buildString {
                                                if (state.loopEnabled) append(" · M${state.loopStartMeasure + 1}-${state.loopEndMeasure + 1}")
                                                if (state.playbackSpeed != 1.0) append(" · ${state.playbackSpeed}×")
                                            }
                                            Text(tr("Répéter", "Practice") + suffix)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = {
                                            if (micPermission.granted) showHumDialog = true
                                            else {
                                                pendingMicTool = MIC_TOOL_HUM
                                                micPermission.request()
                                            }
                                        },
                                        label = { Text(tr("Fredonner", "Hum")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    FilterChip(
                                        selected = lyricsInputMode,
                                        onClick = {
                                            if (!lyricsInputMode) {
                                                state = state.ensureNoteSelectedForLyrics()
                                                lyricsInputMode = true
                                            } else {
                                                lyricsInputMode = false
                                            }
                                        },
                                        label = { Text(tr("Paroles", "Lyrics")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = { showNoteActionsDialog = true },
                                        label = { Text(tr("Options note", "Note options")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    FilterChip(
                                        selected = state.lowerVoice != null,
                                        onClick = {
                                            state = if (state.lowerVoice == null) state.enableLowerVoice() else state.disableLowerVoice()
                                        },
                                        label = { Text(tr("Voix 2", "Voice 2")) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    if (state.lowerVoice != null) {
                                        FilterChip(
                                            selected = state.activeVoice == 0,
                                            onClick = {
                                                state = state.selectVoice(0)
                                                baseOctave = 4
                                            },
                                            label = { Text("V1") },
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                        FilterChip(
                                            selected = state.activeVoice == 1,
                                            onClick = {
                                                state = state.selectVoice(1)
                                                baseOctave = 3
                                            },
                                            label = { Text("V2") },
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                    FilterChip(
                                        selected = state.accompanimentEnabled,
                                        onClick = { state = state.toggleAccompaniment() },
                                        label = { Text(tr("Accomp.", "Accomp.")) },
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                    AssistChip(
                                        onClick = {
                                            state = state.applyAutoHarmonization()
                                            notify(tr("Accords proposés sur les mesures vides.", "Chords added to empty bars."))
                                        },
                                        label = { Text(tr("Harmoniser", "Harmonize")) },
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }

                            val scorePanel: @Composable (Modifier) -> Unit = { panelModifier ->
                                Surface(
                                    modifier = panelModifier,
                                    shape = RoundedCornerShape(4.dp),
                                    color = palette.card,
                                    shadowElevation = 0.dp,
                                    tonalElevation = 0.dp,
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        StaffCanvas(
                                            state = state,
                                            issues = mainIssues,
                                            lowerIssues = lowerIssues,
                                            playingPosition = playingPosition,
                                            onSelectCursor = { voice, m, e ->
                                                val next = state.selectVoice(voice).setCursor(m, e)
                                                state = next
                                                if (playNoteOnTap && !isPlaying) {
                                                    val list = if (voice == 1) next.lowerVoice?.measures else next.melody.measures
                                                    (list?.getOrNull(m)?.events?.getOrNull((e - 1).coerceAtLeast(0)) as? Note)?.let { n ->
                                                        player.playSingleNote(
                                                            midi = n.pitch.midi,
                                                            timbre = ToneSynthesizer.timbreForInstrument(next.instrument),
                                                            referenceA4Hz = next.tunerReferenceA4Hz,
                                                        )
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().weight(1f),
                                            zoom = staffZoom,
                                            showNoteNames = showNoteNamesOnStaff,
                                            onMoveNote = { state = it },
                                            onPreviewPitch = { pitch ->
                                                player.playSingleNote(
                                                    midi = pitch.midi,
                                                    timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                                    referenceA4Hz = state.tunerReferenceA4Hz,
                                                )
                                            },
                                            onLongPressNote = { _, _, _ -> showNoteActionsDialog = true },
                                            onPinchZoom = { factor ->
                                                staffZoom = (staffZoom * factor).coerceIn(0.8f, 2.0f)
                                            },
                                            pageTurnEvents = pageTurnEvents,
                                            pedalMode = pedalConfig.mode,
                                            isPlaying = isPlaying,
                                        )
                                        if (!compactLyrics) {
                                            HorizontalDivider(color = palette.divider)
                                            VerifierBar(
                                                issues = activeIssues,
                                                state = state,
                                                onJumpToIssue = { m, e ->
                                                    state = state.setCursor(m, e?.plus(1) ?: 0)
                                                },
                                                onCompleteMeasure = { issue, extend ->
                                                    state = state.completeMeasure(issue, extend)
                                                },
                                                onAdaptRange = { shift -> state = state.adaptActiveVoiceRangeOctave(shift) },
                                                onPreviewAdaptation = { shift ->
                                                    stopPlayback()
                                                    val adapted = state.activeMelody.suggestRangeAdaptation(state.instrument ?: return@VerifierBar)?.adaptedMelody ?: return@VerifierBar
                                                    player.playMelody(
                                                        melody = adapted,
                                                        bpm = state.effectivePlaybackBpm,
                                                        onEventPlaying = { _, _ -> },
                                                        onFinished = {},
                                                        timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                                        referenceA4Hz = state.tunerReferenceA4Hz,
                                                    )
                                                },
                                                onPreviewPitch = { pitch ->
                                                    player.playSingleNote(
                                                        midi = pitch.midi,
                                                        timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                                        referenceA4Hz = state.tunerReferenceA4Hz,
                                                    )
                                                },
                                                onApplyScaleSuggestion = { m, e, pitch ->
                                                    state = state.applyScaleSuggestion(m, e, pitch)
                                                    player.playSingleNote(
                                                        midi = pitch.midi,
                                                        timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                                        referenceA4Hz = state.tunerReferenceA4Hz,
                                                    )
                                                },
                                                onIgnoreScaleNote = { m, e ->
                                                    state = state.ignoreOutOfScaleNote(m, e)
                                                },
                                                onIgnoreScalePitchClass = { pc ->
                                                    state = state.ignoreOutOfScalePitchClass(pc)
                                                },
                                                onChangeKey = { k -> state = state.setKey(k) },
                                                onResolveVoiceCrossing = { m -> state = state.resolveVoiceCrossing(m) },
                                                onStopPreview = { player.stop() },
                                                onShowMessage = ::notify,
                                            )
                                        }
                                    }
                                }
                            }

                            val tempoAndCursorBar: @Composable () -> Unit = {
                                val bsInteraction = remember { MutableInteractionSource() }
                                val bsPressed by bsInteraction.collectIsPressedAsState()
                                val latestDelete by rememberUpdatedState { state = state.deleteAtCursor() }
                                LaunchedEffect(bsPressed) {
                                    if (bsPressed) {
                                        delay(360L)
                                        while (bsPressed) {
                                            latestDelete()
                                            delay(90L)
                                        }
                                    }
                                }
                                val cursorButtons: @Composable () -> Unit = {
                                    IconButton(
                                        onClick = {
                                            val next = state.shiftPitchBySemitones(-1)
                                            state = next
                                            next.noteBeforeCursor?.let { n ->
                                                player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(next.instrument), referenceA4Hz = next.tunerReferenceA4Hz)
                                            }
                                        },
                                        enabled = state.noteBeforeCursor != null,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = tr("Descendre d’un demi-ton", "Down one semitone"))
                                    }
                                    IconButton(
                                        onClick = {
                                            val next = state.shiftPitchBySemitones(1)
                                            state = next
                                            next.noteBeforeCursor?.let { n ->
                                                player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(next.instrument), referenceA4Hz = next.tunerReferenceA4Hz)
                                            }
                                        },
                                        enabled = state.noteBeforeCursor != null,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = tr("Monter d’un demi-ton", "Up one semitone"))
                                    }
                                    IconButton(onClick = { state = state.moveCursorLeft() }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Curseur gauche", "Cursor left"))
                                    }
                                    IconButton(onClick = { state = state.moveCursorRight() }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Curseur droit", "Cursor right"))
                                    }
                                    IconButton(onClick = { state = state.addMeasure() }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Default.Add, contentDescription = tr("Ajouter une mesure", "Add measure"))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                interactionSource = bsInteraction,
                                                indication = LocalIndication.current,
                                                role = Role.Button,
                                                onClickLabel = tr("Supprimer la note avant le curseur", "Delete note before cursor"),
                                                onLongClick = { if (!bsPressed) latestDelete() },
                                                onClick = { latestDelete() },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = tr("Supprimer la note", "Delete note"),
                                        )
                                    }
                                }
                                if (isCompact) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "${state.tempoBpm} BPM",
                                                fontSize = 12.sp,
                                                color = palette.muted,
                                                modifier = Modifier.widthIn(min = 60.dp),
                                            )
                                            Slider(
                                                value = state.tempoBpm.toFloat(),
                                                onValueChange = { state = state.setTempo(it.roundToInt()) },
                                                valueRange = 40f..200f,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                        ) {
                                            cursorButtons()
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "${state.tempoBpm} BPM",
                                            fontSize = 12.sp,
                                            color = palette.muted,
                                            modifier = Modifier.widthIn(min = 60.dp),
                                        )
                                        Slider(
                                            value = state.tempoBpm.toFloat(),
                                            onValueChange = { state = state.setTempo(it.roundToInt()) },
                                            valueRange = 40f..200f,
                                            modifier = Modifier.weight(1f),
                                        )
                                        cursorButtons()
                                    }
                                }
                            }

                            // Disposition tablette large : clavier pleine largeur en bas (2 octaves >= 48 dp !)
                            val keyboardHeight = if (windowHeight in 1.dp..480.dp) 96.dp else 132.dp
                            scorePanel(Modifier.fillMaxWidth().weight(1f))
                            if (!compactLyrics) {
                                tempoAndCursorBar()
                            }
                            if (!lyricsInputMode) {
                                DurationToolbar(
                                    selectedDuration = state.selectedDuration,
                                    dotted = state.dotted,
                                    onSelectDuration = { state = state.setDuration(it) },
                                    onToggleDotted = { state = state.toggleDotted() },
                                    onInsertRest = { state = state.insertRest() },
                                    onToggleTuplet = { state = state.toggleTupletAtCursor() },
                                    tupletActive = state.noteBeforeCursor?.tuplet != null,
                                )
                                PianoKeyboard(
                                    baseOctave = baseOctave,
                                    octavesPreference = keyboardOctaves,
                                    scaleOnly = keyboardScaleOnly,
                                    displayedKey = displayedMelody.key,
                                    onOctavesChange = {
                                        keyboardOctaves = it
                                        prefs.keyboardOctaves = it
                                        if (it == 2) baseOctave = baseOctave.coerceAtMost(5)
                                    },
                                    onToggleScaleOnly = {
                                        keyboardScaleOnly = !keyboardScaleOnly
                                        prefs.keyboardScaleOnly = keyboardScaleOnly
                                    },
                                    onOctaveShift = { delta -> baseOctave = (baseOctave + delta).coerceIn(2, 6) },
                                    onPressNote = { pitch ->
                                        player.playSingleNote(
                                            midi = state.soundingPitchFor(pitch).midi,
                                            timbre = ToneSynthesizer.timbreForInstrument(state.instrument),
                                            referenceA4Hz = state.tunerReferenceA4Hz,
                                        )
                                        state = state.insertDisplayedNote(pitch)
                                    },
                                    keyHeight = keyboardHeight,
                                )
                            } else {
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
                }
            }
        }
    }

    if (showSaveError) {
        AlertDialog(
            onDismissRequest = { showSaveError = false },
            title = { Text(tr("Enregistrement impossible", "Could not save")) },
            text = { Text(tr("La partition reste ouverte. Vérifiez l’espace disponible avant de réessayer.", "The score stays open. Check storage space and retry.")) },
            confirmButton = {
                TextButton(onClick = { showSaveError = false; persistAsync() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Réessayer", "Retry"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveError = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Fermer", "Close"))
                }
            },
        )
    }

    if (showKeyDialog) {
        KeyAndTransposeDialog(
            original = state,
            onDismiss = { showKeyDialog = false },
            onApply = { state = it; showKeyDialog = false },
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
                        "bass_electric", "contrabass" -> 2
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
            initialTab = formatsInitialTab,
            onUpdateState = { updated ->
                openContent(updated)
                showFormatsDialog = false
            },
            onImportAudioFile = { audioFile ->
                showFormatsDialog = false
                humAutoStart = false
                pendingHumAudioFile = audioFile
                showHumDialog = true
            },
            onNotify = ::notify,
            onDismiss = { showFormatsDialog = false },
        )
    }

    if (showRehearsalDialog) {
        RehearsalHubDialog(
            state = state,
            initialTab = rehearsalInitialTab,
            progressiveTempoRamp = progressiveTempoRamp,
            onToggleProgressiveTempoRamp = { progressiveTempoRamp = !progressiveTempoRamp },
            onUpdateState = { state = it },
            onStartPlayAlong = {
                showRehearsalDialog = false
                if (micPermission.granted) showPlayAlong = true
                else {
                    pendingMicTool = MIC_TOOL_PLAY_ALONG
                    micPermission.request()
                }
            },
            onLoadExercise = { exercise ->
                stopPlayback()
                val inst = exercise.recommendedInstrumentId?.let(Instruments::byId) ?: state.instrument
                state = state.importMelody(exercise.melody).copy(
                    title = tr(exercise.titleFr, exercise.titleEn),
                    tempoBpm = exercise.recommendedBpm,
                    instrument = inst,
                )
                showRehearsalDialog = false
                notify(trf("Exercice chargé : {0}", "Exercise loaded: {0}", tr(exercise.titleFr, exercise.titleEn)))
            },
            onDismiss = { showRehearsalDialog = false },
        )
    }

    if (showNoteActionsDialog) {
        NoteActionsDialog(
            state = state,
            onUpdateState = { state = it },
            onPreviewNote = { n ->
                player.playSingleNote(n.pitch.midi, timbre = ToneSynthesizer.timbreForInstrument(state.instrument), referenceA4Hz = state.tunerReferenceA4Hz)
            },
            onPreviewChord = { midis ->
                val pcm = ToneSynthesizer.synthesizeChord(
                    midis = midis.take(5),
                    referenceA4Hz = state.tunerReferenceA4Hz,
                )
                if (pcm.isNotEmpty()) player.playPcm16(pcm)
            },
            onDismiss = { showNoteActionsDialog = false },
        )
    }

    if (showMicDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showMicDeniedDialog = false },
            title = { Text(tr("Micro refusé", "Microphone denied")) },
            text = { Text(tr("L'accordeur et « Fredonner » ont besoin du micro. Vous pouvez l'autoriser dans les réglages système.", "The tuner and “Hum” need microphone access. You can allow it in system settings.")) },
            confirmButton = {
                TextButton(onClick = { showMicDeniedDialog = false; micPermission.openSettings() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Réglages système", "System settings"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicDeniedDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Fermer", "Close"))
                }
            },
        )
    }

    if (showHumDialog && (micPermission.granted || pendingHumAudioFile != null)) {
        HumDialog(
            state = state,
            player = player,
            autoStartRecording = humAutoStart && micPermission.granted,
            initialAudioFile = pendingHumAudioFile,
            onReplaceMelody = { melody, bpm, detectedKey ->
                var next = state.applyTranscribedMelody(melody, bpm)
                if (detectedKey != null && detectedKey != next.melody.key) {
                    next = next.copy(melody = next.melody.copy(key = detectedKey))
                }
                state = next
                pendingHumAudioFile = null
                humAutoStart = false
                showHumDialog = false
            },
            onAppendMelody = { melody, bpm ->
                state = state.appendTranscribedMelody(melody, bpm)
                pendingHumAudioFile = null
                humAutoStart = false
                showHumDialog = false
            },
            onCreateNewFromMelody = { melody, bpm, detectedKey ->
                val target = detectedKey?.let { melody.copy(key = it) } ?: melody
                openContent(EditorState(melody = target, instrument = state.instrument, tempoBpm = bpm))
                pendingHumAudioFile = null
                humAutoStart = false
                showHumDialog = false
            },
            onDismiss = {
                pendingHumAudioFile = null
                humAutoStart = false
                showHumDialog = false
            },
        )
    }

    if (showPlayAlong && micPermission.granted) {
        PlayAlongDialog(
            state = state,
            player = player,
            onStopMainPlayback = ::stopPlayback,
            onWorkLoop = { loop ->
                val looped = state.clearPracticePlan().setLoopRange(loop.startMeasure, loop.endMeasure).setPlaybackSpeed(loop.speedFactor)
                state = if (looped.loopEnabled) looped else looped.toggleLoop()
                showPlayAlong = false
            },
            onStartPracticePlan = { plan ->
                state = state.startPracticePlan(plan)
                showPlayAlong = false
                readingMode = true
            },
            onDismiss = { showPlayAlong = false },
        )
    }

    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDialog = false },
            title = { Text(tr("Effacer la portée ?", "Clear the staff?")) },
            text = { Text(tr("Toutes les notes saisies seront supprimées (Annuler reste possible).", "All notes will be deleted (you can still Undo).")) },
            confirmButton = {
                TextButton(
                    onClick = { stopPlayback(); state = state.clearAll(); showConfirmClearDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(tr("Effacer", "Clear"), color = palette.warnRed) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Annuler", "Cancel"))
                }
            },
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            state = state,
            languagePreference = languagePref,
            onSelectLanguage = { code ->
                languagePref = code
                prefs.language = code
                Strings.language = AppLanguage.fromPreference(code)
            },
            showNoteNamesOnStaff = showNoteNamesOnStaff,
            onToggleShowNoteNames = {
                showNoteNamesOnStaff = !showNoteNamesOnStaff
                prefs.showNoteNamesOnStaff = showNoteNamesOnStaff
            },
            playNoteOnTap = playNoteOnTap,
            onTogglePlayNoteOnTap = {
                playNoteOnTap = !playNoteOnTap
                prefs.playNoteOnTap = playNoteOnTap
            },
            pedalConfig = pedalConfig,
            onUpdatePedalConfig = { next ->
                pedalConfig = next
                prefs.pedalMode = next.mode.prefCode
                prefs.pedalSwapDirection = next.swapDirection
                prefs.pedalAllowVolumeKeys = next.allowVolumeKeys
            },
            lastPedalDiagnostic = lastPedalDiagnostic,
            onPreviewPedalKey = { event ->
                val action = pedalActionForEvent(event, allowArrows = true, config = pedalConfig)
                if (action != null) {
                    lastPedalDiagnostic = PedalDiagnostic(pedalKeyDisplayName(event.key), action, epochMillis())
                    true
                } else {
                    false
                }
            },
            midiStatus = midiStatus,
            lastMidiNoteLabel = lastMidiNoteLabel,
            onUpdateState = { next ->
                state = next
                prefs.scaleCheckEnabled = next.scaleCheckEnabled
            },
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    libraryError?.let { msg ->
        AlertDialog(
            onDismissRequest = { libraryError = null },
            title = { Text(tr("Action impossible", "Action not possible")) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { libraryError = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Fermer", "Close"))
                }
            },
        )
    }
}

internal fun shouldRestartPlaybackOnPupitreUpdate(
    wasPlaying: Boolean,
    previousState: EditorState,
    updatedState: EditorState,
): Boolean = wasPlaying && !(previousState.activePracticePlan != null && updatedState.activePracticePlan == null)
