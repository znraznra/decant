package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundFeedback
import com.example.data.GameProgressStore
import com.example.data.ProgressRepository
import com.example.data.local.DailyChallengeEntity
import com.example.data.local.LevelProgressEntity
import com.example.data.prefs.UserPreferences
import com.example.data.transfer.PeerTransferEngine
import com.example.domain.CollectiblePaintings
import com.example.domain.DailyChallengeCardSummary
import com.example.domain.DifficultyTier
import com.example.domain.DiscoveredPeer
import com.example.domain.EXTRA_TUBE_COIN_COST
import com.example.domain.HINT_REWARD_DAILY_CHECKIN
import com.example.domain.HINT_REWARD_MINI_PUZZLE
import com.example.domain.HintMove
import com.example.domain.HintSearchResult
import com.example.domain.ImportSummary
import com.example.domain.LevelDifficultySpec
import com.example.domain.LevelSpec
import com.example.domain.MAX_UNDO_PER_STAGE
import com.example.domain.PUZZLE_PIECE_DROP_CHANCE
import com.example.domain.PourAnimationState
import com.example.domain.PourMove
import com.example.domain.ProgressTransferPayload
import com.example.domain.PuzzleEngine
import com.example.domain.StudioThemeId
import com.example.domain.TUBE_CAPACITY
import com.example.domain.TransferTransport
import com.example.domain.TransferUiState
import com.example.domain.TubeModel
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GameUiState(
    val isLoading: Boolean = true,
    val levelNumber: Int = 1,
    val tier: DifficultyTier = DifficultyTier.WARMUP,
    val colorCount: Int = 3,
    val isMysteryStage: Boolean = false,
    val activeTheme: StudioThemeId = StudioThemeId.CLEAN_GLASS,
    val tubes: List<TubeModel> = emptyList(),
    val undoStack: List<PourMove> = emptyList(),
    val remainingUndos: Int = MAX_UNDO_PER_STAGE,
    val selectedTubeIndex: Int? = null,
    val validTargetIndices: Set<Int> = emptySet(),
    val invalidShakeIndex: Int? = null,
    val invalidShakeTick: Int = 0,
    val moveCount: Int = 0,
    val extraTubeUsed: Boolean = false,
    val isLevelComplete: Boolean = false,
    val isNewBestMoves: Boolean = false,
    val isNewBestTime: Boolean = false,
    val elapsedTimeMs: Long = 0L,
    val bestTierTimeMs: Long? = null,
    val hasValidMovesLeft: Boolean = true,
    val pourAnimation: PourAnimationState? = null,
    val isDailyChallenge: Boolean = false,
    val dailyDateKey: String? = null,
    val dailyDisplayDate: String = "",
    val activeHint: HintMove? = null,
    val isComputingHint: Boolean = false,
    val hintFeedback: String? = null,
    val hintsEarnedOnWin: Int = 0,
    val coinsEarnedOnWin: Int = 0,
    val puzzlePieceBannerText: String? = null,
    val puzzlePiecesEarnedInStage: Int = 0,
    val puzzlePieceColorId: Int? = null,
    val puzzlePieceCollectedInStage: Boolean = false,
    val puzzlePieceRolled: Boolean = false
) {
    val totalTubeCount: Int get() = tubes.size
    val canUndo: Boolean get() = undoStack.isNotEmpty() && remainingUndos > 0
    val activeGlowingPieceColorId: Int?
        get() = puzzlePieceColorId?.takeIf { !puzzlePieceCollectedInStage }
}

data class EarnHintsUiState(
    val isVisible: Boolean = false,
    val miniTubes: List<TubeModel> = emptyList(),
    val miniInitialTubes: List<TubeModel> = emptyList(),
    val miniSelectedIndex: Int? = null,
    val miniMoveCount: Int = 0,
    val miniSolvedAwarded: Boolean = false,
    val feedbackMessage: String? = null
)

class GameBoardViewModel(
    private val repository: GameProgressStore,
    private val soundEngine: SoundFeedback,
    private val peerTransferEngine: PeerTransferEngine? = null,
    private val pourAnimationDurationMs: Long = 260L,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val dateProvider: () -> String = { PuzzleEngine.currentLocalDateKey() },
    private val clockMsProvider: () -> Long = { System.currentTimeMillis() },
    private val pieceDropRollProvider: () -> Float = { Random.nextFloat() },
    private val pieceColorRollProvider: (Int) -> Int = { bound -> Random.nextInt(bound) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences()
    )

    val completedProgress: StateFlow<List<LevelProgressEntity>> = repository.allProgressFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val tierBestTimes: StateFlow<Map<DifficultyTier, Long>> = repository.allTierRecordsFlow
        .map { records ->
            buildMap {
                for (record in records) {
                    val tier = DifficultyTier.entries.getOrNull(record.tierOrdinal)
                    if (tier != null && record.bestTimeMs > 0L) {
                        put(tier, record.bestTimeMs)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyMap()
        )

    val dailyChallengeSummary: StateFlow<DailyChallengeCardSummary> =
        repository.allDailyChallengesFlow
            .map { entries -> buildDailySummary(entries) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = buildDailySummary(emptyList())
            )

    private val fallbackTransferState = MutableStateFlow<TransferUiState>(TransferUiState.Idle)
    val transferUiState: StateFlow<TransferUiState> =
        peerTransferEngine?.transferState ?: fallbackTransferState.asStateFlow()

    private val fallbackPeers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredPeer>> =
        peerTransferEngine?.discoveredPeers ?: fallbackPeers.asStateFlow()

    private val _fileBackupFeedback = MutableStateFlow<String?>(null)
    val fileBackupFeedback: StateFlow<String?> = _fileBackupFeedback.asStateFlow()

    private val _pendingBackupPreview = MutableStateFlow<ProgressTransferPayload?>(null)
    val pendingBackupPreview: StateFlow<ProgressTransferPayload?> = _pendingBackupPreview.asStateFlow()

    private val _earnHintsState = MutableStateFlow(EarnHintsUiState())
    val earnHintsState: StateFlow<EarnHintsUiState> = _earnHintsState.asStateFlow()

    private val _collectiblesFeedback = MutableStateFlow<String?>(null)
    val collectiblesFeedback: StateFlow<String?> = _collectiblesFeedback.asStateFlow()

    private var hasInitialized = false
    private var initialLevelNumber: Int = 0
    private var initialLevelTubes: List<TubeModel> = emptyList()
    private var initialDailyDateKey: String? = null
    private var initialDailyTubes: List<TubeModel> = emptyList()

    private var timerJob: Job? = null
    private var isBoardForegrounded: Boolean = false

    init {
        initializeSession()
        observeTimerPreference()
    }

    private fun observeTimerPreference() {
        viewModelScope.launch {
            preferences
                .map { it.timerEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) {
                        syncTimerLoop()
                    } else {
                        timerJob?.cancel()
                        timerJob = null
                    }
                }
        }
    }

    private fun buildDailySummary(entries: List<DailyChallengeEntity>): DailyChallengeCardSummary {
        val todayKey = dateProvider()
        val todayEntry = entries.firstOrNull { it.dateKey == todayKey }
        val (defaultTier, defaultColorCount) = PuzzleEngine.dailyDifficultyForDate(todayKey)
        val completedKeys = entries.filter { it.isCompleted }.mapTo(HashSet()) { it.dateKey }
        val streak = PuzzleEngine.computeDailyStreak(completedKeys, todayKey)
        val tier = todayEntry?.let {
            DifficultyTier.entries[it.tierOrdinal.coerceIn(0, DifficultyTier.entries.lastIndex)]
        } ?: defaultTier
        return DailyChallengeCardSummary(
            dateKey = todayKey,
            displayDate = PuzzleEngine.formatDisplayDate(todayKey),
            tier = tier,
            colorCount = todayEntry?.colorCount ?: defaultColorCount,
            isCompleted = todayEntry?.isCompleted == true,
            inProgress = todayEntry != null && !todayEntry.isCompleted && todayEntry.moveCount > 0,
            moveCount = todayEntry?.moveCount ?: 0,
            bestMoves = todayEntry?.bestMoves,
            currentStreak = streak
        )
    }

    private fun initializeSession() {
        if (hasInitialized) return
        hasInitialized = true
        viewModelScope.launch {
            loadStandardSessionInternal()
        }
    }

    private suspend fun lookupBestTierTime(tier: DifficultyTier): Long? {
        tierBestTimes.value[tier]?.let { return it }
        return repository.allTierRecordsFlow.first()
            .firstOrNull { it.tierOrdinal == tier.ordinal && it.bestTimeMs > 0L }
            ?.bestTimeMs
    }

    private suspend fun loadStandardSessionInternal() {
        val prefs = repository.preferencesFlow.first()
        val savedSession = repository.loadActiveSession()
        if (savedSession != null && savedSession.tubes.isNotEmpty()) {
            val (tier, colorCount) = PuzzleEngine.difficultyForLevel(savedSession.currentLevel)
            val theme = if (prefs.randomizeThemePerLevel) {
                savedSession.theme
            } else {
                prefs.pinnedTheme
            }
            initialLevelNumber = savedSession.currentLevel
            initialLevelTubes = savedSession.initialTubes.ifEmpty {
                reconstructInitialTubes(savedSession.tubes, savedSession.undoStack, savedSession.extraTubeUsed)
            }
            val solved = PuzzleEngine.isLevelSolved(savedSession.tubes)
            val bestTierTime = lookupBestTierTime(tier)
            val isMystery = PuzzleEngine.isMysteryLevel(savedSession.currentLevel)
            val needsFreshRoll = !savedSession.puzzlePieceRolled &&
                !solved &&
                savedSession.moveCount == 0 &&
                savedSession.undoStack.isEmpty()
            val resolvedPieceColor = if (needsFreshRoll) {
                rollStagePuzzlePieceColor(savedSession.tubes)
            } else {
                savedSession.puzzlePieceColorId
            }
            val resolvedCollected = if (needsFreshRoll) false else savedSession.puzzlePieceCollected
            val resolvedRolled = savedSession.puzzlePieceRolled || needsFreshRoll
            _uiState.value = GameUiState(
                isLoading = false,
                levelNumber = savedSession.currentLevel,
                tier = tier,
                colorCount = colorCount,
                isMysteryStage = isMystery,
                activeTheme = theme,
                tubes = savedSession.tubes,
                undoStack = savedSession.undoStack,
                remainingUndos = savedSession.remainingUndos.coerceIn(0, MAX_UNDO_PER_STAGE),
                moveCount = savedSession.moveCount,
                extraTubeUsed = savedSession.extraTubeUsed,
                isLevelComplete = solved,
                elapsedTimeMs = savedSession.elapsedTimeMs.coerceAtLeast(0L),
                bestTierTimeMs = bestTierTime,
                hasValidMovesLeft = solved || PuzzleEngine.hasAnyValidMoves(savedSession.tubes),
                isDailyChallenge = false,
                dailyDateKey = null,
                dailyDisplayDate = "",
                puzzlePieceColorId = resolvedPieceColor,
                puzzlePieceCollectedInStage = resolvedCollected,
                puzzlePieceRolled = resolvedRolled
            )
            if (needsFreshRoll) {
                persistActiveBoard()
            }
            syncTimerLoop()
        } else {
            loadLevelInternal(prefs.highestUnlockedLevel.coerceAtLeast(1), prefs)
        }
    }

    /**
     * Rolls pure runtime RNG once per stage instance. Never deterministic by level number or
     * stage milestone; at most one uncompleted fluid color can hide a rare puzzle piece.
     */
    private fun rollStagePuzzlePieceColor(tubes: List<TubeModel>): Int? {
        if (PuzzleEngine.isLevelSolved(tubes)) return null
        if (pieceDropRollProvider() >= PUZZLE_PIECE_DROP_CHANCE) return null
        val completedColors = tubes.mapNotNull { if (it.isCompleted) it.topColor else null }.toSet()
        val visibleCandidates = tubes.flatMap { tube ->
            val hidden = tube.effectiveHiddenCount
            tube.segments.drop(hidden)
        }.distinct().filter { it !in completedColors }
        val candidates = visibleCandidates.ifEmpty {
            tubes.flatMap { it.segments }.distinct().filter { it !in completedColors }
        }
        if (candidates.isEmpty()) return null
        val idx = pieceColorRollProvider(candidates.size).coerceIn(0, candidates.lastIndex)
        return candidates[idx]
    }

    fun setBoardActive(active: Boolean) {
        if (isBoardForegrounded == active) return
        isBoardForegrounded = active
        if (active) {
            syncTimerLoop()
        } else {
            timerJob?.cancel()
            timerJob = null
            viewModelScope.launch { persistActiveBoard() }
        }
    }

    private fun syncTimerLoop() {
        timerJob?.cancel()
        timerJob = null
        val state = _uiState.value
        if (!isBoardForegrounded || !preferences.value.timerEnabled || state.isLoading || state.isLevelComplete) {
            return
        }
        timerJob = viewModelScope.launch {
            var lastTickMs = clockMsProvider()
            while (true) {
                delay(1000L)
                val nowMs = clockMsProvider()
                val delta = (nowMs - lastTickMs).coerceIn(0L, 2500L)
                lastTickMs = nowMs
                val snap = _uiState.value
                if (!isBoardForegrounded || !preferences.value.timerEnabled || snap.isLoading || snap.isLevelComplete) {
                    break
                }
                _uiState.update { it.copy(elapsedTimeMs = it.elapsedTimeMs + delta) }
            }
        }
    }

    /**
     * Computes progressive difficulty for [levelNumber], visibly stepping up both
     * the number of liquid colors and total tubes along a balanced learning curve.
     */
    fun levelProgressionFor(levelNumber: Int): LevelDifficultySpec =
        PuzzleEngine.levelDifficultySpec(levelNumber.coerceAtLeast(1))

    /**
     * Generates a deterministic, solver-verified water sort level whose color count
     * and total tube count scale dynamically as levelNumber progresses.
     */
    suspend fun generateSolvableLevel(levelNumber: Int): LevelSpec = withContext(computationDispatcher) {
        val safeLevel = levelNumber.coerceAtLeast(1)
        val progression = levelProgressionFor(safeLevel)
        PuzzleEngine.generateLevel(
            levelNumber = safeLevel,
            overrideColorCount = progression.colorCount,
            overrideEmptyCount = progression.emptyTubeCount
        )
    }

    fun resumeStandardMode() {
        if (!_uiState.value.isDailyChallenge) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            loadStandardSessionInternal()
        }
    }

    fun startDailyChallenge() {
        viewModelScope.launch {
            val todayKey = dateProvider()
            _uiState.update { it.copy(isLoading = true) }
            val prefs = repository.preferencesFlow.first()
            val snapshot = repository.loadOrCreateDailyChallenge(todayKey) { key ->
                withContext(computationDispatcher) {
                    PuzzleEngine.generateDailyChallenge(key)
                }
            }
            initialDailyDateKey = snapshot.dateKey
            initialDailyTubes = snapshot.initialTubes
            val theme = if (prefs.randomizeThemePerLevel) snapshot.theme else prefs.pinnedTheme
            val boardSolved = PuzzleEngine.isLevelSolved(snapshot.currentTubes)
            val bestTierTime = lookupBestTierTime(snapshot.tier)
            val needsFreshRoll = !snapshot.puzzlePieceRolled &&
                !boardSolved &&
                snapshot.moveCount == 0 &&
                snapshot.undoStack.isEmpty()
            val resolvedPieceColor = if (needsFreshRoll) {
                rollStagePuzzlePieceColor(snapshot.currentTubes)
            } else {
                snapshot.puzzlePieceColorId
            }
            val resolvedCollected = if (needsFreshRoll) false else snapshot.puzzlePieceCollected
            val resolvedRolled = snapshot.puzzlePieceRolled || needsFreshRoll
            _uiState.value = GameUiState(
                isLoading = false,
                levelNumber = 0,
                tier = snapshot.tier,
                colorCount = snapshot.colorCount,
                isMysteryStage = false,
                activeTheme = theme,
                tubes = snapshot.currentTubes,
                undoStack = snapshot.undoStack,
                remainingUndos = snapshot.remainingUndos.coerceIn(0, MAX_UNDO_PER_STAGE),
                selectedTubeIndex = null,
                validTargetIndices = emptySet(),
                invalidShakeIndex = null,
                moveCount = snapshot.moveCount,
                extraTubeUsed = snapshot.extraTubeUsed,
                isLevelComplete = boardSolved,
                isNewBestMoves = false,
                isNewBestTime = false,
                elapsedTimeMs = snapshot.elapsedTimeMs.coerceAtLeast(0L),
                bestTierTimeMs = bestTierTime,
                hasValidMovesLeft = boardSolved || PuzzleEngine.hasAnyValidMoves(snapshot.currentTubes),
                isDailyChallenge = true,
                dailyDateKey = snapshot.dateKey,
                dailyDisplayDate = PuzzleEngine.formatDisplayDate(snapshot.dateKey),
                puzzlePieceColorId = resolvedPieceColor,
                puzzlePieceCollectedInStage = resolvedCollected,
                puzzlePieceRolled = resolvedRolled
            )
            if (needsFreshRoll) {
                persistActiveBoard()
            }
            syncTimerLoop()
        }
    }

    fun loadLevel(levelNumber: Int) {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            loadLevelInternal(levelNumber.coerceAtLeast(1), prefs)
        }
    }

    private suspend fun loadLevelInternal(levelNumber: Int, prefs: UserPreferences) {
        _uiState.update { it.copy(isLoading = true) }
        val spec = generateSolvableLevel(levelNumber)
        initialLevelNumber = spec.levelNumber
        initialLevelTubes = spec.tubes
        val pieceColorId = rollStagePuzzlePieceColor(spec.tubes)
        val theme = if (prefs.randomizeThemePerLevel) spec.defaultTheme else prefs.pinnedTheme
        val bestTierTime = lookupBestTierTime(spec.tier)
        _uiState.value = GameUiState(
            isLoading = false,
            levelNumber = spec.levelNumber,
            tier = spec.tier,
            colorCount = spec.colorCount,
            isMysteryStage = spec.isMysteryStage,
            activeTheme = theme,
            tubes = spec.tubes,
            undoStack = emptyList(),
            remainingUndos = MAX_UNDO_PER_STAGE,
            selectedTubeIndex = null,
            validTargetIndices = emptySet(),
            invalidShakeIndex = null,
            moveCount = 0,
            extraTubeUsed = false,
            isLevelComplete = false,
            isNewBestMoves = false,
            isNewBestTime = false,
            elapsedTimeMs = 0L,
            bestTierTimeMs = bestTierTime,
            hasValidMovesLeft = true,
            isDailyChallenge = false,
            dailyDateKey = null,
            dailyDisplayDate = "",
            puzzlePieceColorId = pieceColorId,
            puzzlePieceCollectedInStage = false,
            puzzlePieceRolled = true
        )
        persistActiveBoard()
        syncTimerLoop()
    }

    fun onTubeClick(index: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isLevelComplete || state.pourAnimation != null) return
        if (index !in state.tubes.indices) return

        val prefs = preferences.value
        val selected = state.selectedTubeIndex

        if (selected == null) {
            if (!state.tubes[index].isEmpty) {
                soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
                val targets = computeValidTargets(state.tubes, index)
                _uiState.update {
                    it.copy(
                        selectedTubeIndex = index,
                        validTargetIndices = targets
                    )
                }
            }
            return
        }

        if (selected == index) {
            soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
            _uiState.update {
                it.copy(selectedTubeIndex = null, validTargetIndices = emptySet())
            }
            return
        }

        val outcome = PuzzleEngine.computePour(state.tubes, selected, index)
        if (outcome == null) {
            soundEngine.playError(prefs.soundEnabled, prefs.hapticsEnabled)
            _uiState.update {
                it.copy(
                    selectedTubeIndex = null,
                    validTargetIndices = emptySet(),
                    invalidShakeIndex = index,
                    invalidShakeTick = it.invalidShakeTick + 1
                )
            }
            return
        }

        val targetHadLiquid = !state.tubes[index].isEmpty
        executeAnimatedPour(
            fromIndex = selected,
            toIndex = index,
            colorId = outcome.move.colorId,
            units = outcome.move.unitsMoved,
            targetTubes = outcome.updatedTubes,
            updatedUndo = state.undoStack + outcome.move,
            newRemainingUndos = state.remainingUndos,
            newMoveCount = state.moveCount + 1,
            isReverse = false,
            targetHadLiquid = targetHadLiquid
        )
    }

    fun onUndoClick() {
        val state = _uiState.value
        if (state.isLoading || state.isLevelComplete || state.pourAnimation != null || state.remainingUndos <= 0) return
        val lastMove = state.undoStack.lastOrNull() ?: return

        val prefs = preferences.value
        soundEngine.playUndo(prefs.soundEnabled, prefs.hapticsEnabled)

        val reversedTubes = PuzzleEngine.applyReverseMove(state.tubes, lastMove)
        executeAnimatedPour(
            fromIndex = lastMove.toIndex,
            toIndex = lastMove.fromIndex,
            colorId = lastMove.colorId,
            units = lastMove.unitsMoved,
            targetTubes = reversedTubes,
            updatedUndo = state.undoStack.dropLast(1),
            newRemainingUndos = (state.remainingUndos - 1).coerceAtLeast(0),
            newMoveCount = (state.moveCount - 1).coerceAtLeast(0),
            isReverse = true,
            targetHadLiquid = false
        )
    }

    fun onHintClick() {
        val state = _uiState.value
        if (state.isLoading || state.isLevelComplete || state.pourAnimation != null || state.isComputingHint) return

        val prefs = preferences.value
        val existingHint = state.activeHint
        if (existingHint != null) {
            soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
            if (state.selectedTubeIndex != existingHint.fromIndex &&
                existingHint.fromIndex in state.tubes.indices
            ) {
                _uiState.update {
                    it.copy(
                        selectedTubeIndex = existingHint.fromIndex,
                        validTargetIndices = computeValidTargets(state.tubes, existingHint.fromIndex),
                        hintFeedback = null
                    )
                }
            }
            return
        }

        if (prefs.hintBalance <= 0) {
            openEarnHintsDialog()
            return
        }

        val boardSnapshot = state.tubes
        _uiState.update { it.copy(isComputingHint = true, hintFeedback = null) }

        viewModelScope.launch {
            val result = withContext(computationDispatcher) {
                PuzzleEngine.findHintMove(boardSnapshot)
            }
            val latest = _uiState.value
            if (latest.tubes != boardSnapshot || latest.isLevelComplete) {
                _uiState.update { it.copy(isComputingHint = false) }
                return@launch
            }
            when (result) {
                is HintSearchResult.SuggestedMove -> {
                    val spent = repository.consumeHint()
                    if (!spent) {
                        _uiState.update { it.copy(isComputingHint = false) }
                        openEarnHintsDialog()
                        return@launch
                    }
                    val latestPrefs = preferences.value
                    soundEngine.playSelect(latestPrefs.soundEnabled, latestPrefs.hapticsEnabled)
                    _uiState.update {
                        it.copy(
                            isComputingHint = false,
                            activeHint = HintMove(result.fromIndex, result.toIndex),
                            selectedTubeIndex = result.fromIndex,
                            validTargetIndices = computeValidTargets(latest.tubes, result.fromIndex),
                            hintFeedback = null
                        )
                    }
                }
                HintSearchResult.DeadEnd -> {
                    val latestPrefs = preferences.value
                    soundEngine.playError(latestPrefs.soundEnabled, latestPrefs.hapticsEnabled)
                    _uiState.update {
                        it.copy(
                            isComputingHint = false,
                            hintFeedback = "Dead end! Undo, Restart, or +1 Tube (no hint used)."
                        )
                    }
                }
                HintSearchResult.NoMovesLeft -> {
                    _uiState.update {
                        it.copy(
                            isComputingHint = false,
                            hintFeedback = "No valid pours left (no hint used)."
                        )
                    }
                }
            }
        }
    }

    fun dismissHintFeedback() {
        _uiState.update { it.copy(hintFeedback = null) }
    }

    fun openEarnHintsDialog() {
        val prefs = preferences.value
        soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
        viewModelScope.launch {
            val seedIdx = preferences.value.bonusPuzzlesSolved
            val mini = withContext(computationDispatcher) {
                PuzzleEngine.generateMiniBonusPuzzle(seedIdx)
            }
            _earnHintsState.value = EarnHintsUiState(
                isVisible = true,
                miniTubes = mini,
                miniInitialTubes = mini,
                miniSelectedIndex = null,
                miniMoveCount = 0,
                miniSolvedAwarded = false,
                feedbackMessage = null
            )
        }
    }

    fun dismissEarnHintsDialog() {
        _earnHintsState.update { it.copy(isVisible = false, feedbackMessage = null) }
    }

    fun claimDailyFreeHint() {
        val today = dateProvider()
        viewModelScope.launch {
            val claimed = repository.claimDailyFreeHint(today, HINT_REWARD_DAILY_CHECKIN)
            val prefs = preferences.value
            if (claimed) {
                soundEngine.playLevelComplete(prefs.soundEnabled, prefs.hapticsEnabled)
                _earnHintsState.update {
                    it.copy(feedbackMessage = "Daily Flask claimed! +$HINT_REWARD_DAILY_CHECKIN Hint added.")
                }
            } else {
                _earnHintsState.update {
                    it.copy(feedbackMessage = "Daily Flask already claimed today. Come back tomorrow!")
                }
            }
        }
    }

    fun onMiniPuzzleTubeClick(index: Int) {
        val mini = _earnHintsState.value
        if (!mini.isVisible || mini.miniSolvedAwarded || index !in mini.miniTubes.indices) return
        val prefs = preferences.value
        val selected = mini.miniSelectedIndex

        if (selected == null) {
            if (!mini.miniTubes[index].isEmpty) {
                soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
                _earnHintsState.update { it.copy(miniSelectedIndex = index, feedbackMessage = null) }
            }
            return
        }
        if (selected == index) {
            soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
            _earnHintsState.update { it.copy(miniSelectedIndex = null) }
            return
        }

        val outcome = PuzzleEngine.computePour(mini.miniTubes, selected, index)
        if (outcome == null) {
            soundEngine.playError(prefs.soundEnabled, prefs.hapticsEnabled)
            _earnHintsState.update { it.copy(miniSelectedIndex = null) }
            return
        }

        val solved = PuzzleEngine.isLevelSolved(outcome.updatedTubes)
        if (!solved) {
            val fillRatio = outcome.updatedTubes[index].segments.size.toFloat() / TUBE_CAPACITY.toFloat()
            soundEngine.playPour(fillRatio, prefs.soundEnabled, prefs.hapticsEnabled)
            _earnHintsState.update {
                it.copy(
                    miniTubes = outcome.updatedTubes,
                    miniSelectedIndex = null,
                    miniMoveCount = it.miniMoveCount + 1
                )
            }
        } else {
            soundEngine.playLevelComplete(prefs.soundEnabled, prefs.hapticsEnabled)
            _earnHintsState.update {
                it.copy(
                    miniTubes = outcome.updatedTubes,
                    miniSelectedIndex = null,
                    miniMoveCount = it.miniMoveCount + 1,
                    miniSolvedAwarded = true,
                    feedbackMessage = "Potion sorted! +$HINT_REWARD_MINI_PUZZLE Hint earned!"
                )
            }
            viewModelScope.launch {
                repository.rewardMiniBonusPuzzle(HINT_REWARD_MINI_PUZZLE)
            }
        }
    }

    fun resetMiniPuzzle(newBoard: Boolean = false) {
        val current = _earnHintsState.value
        val prefs = preferences.value
        soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
        if (!newBoard && current.miniInitialTubes.isNotEmpty() && !current.miniSolvedAwarded) {
            _earnHintsState.update {
                it.copy(
                    miniTubes = current.miniInitialTubes,
                    miniSelectedIndex = null,
                    miniMoveCount = 0,
                    feedbackMessage = null
                )
            }
            return
        }
        viewModelScope.launch {
            val seedIdx = preferences.value.bonusPuzzlesSolved
            val nextMini = withContext(computationDispatcher) {
                PuzzleEngine.generateMiniBonusPuzzle(seedIdx)
            }
            _earnHintsState.update {
                it.copy(
                    miniTubes = nextMini,
                    miniInitialTubes = nextMini,
                    miniSelectedIndex = null,
                    miniMoveCount = 0,
                    miniSolvedAwarded = false,
                    feedbackMessage = null
                )
            }
        }
    }

    private fun computeValidTargets(tubes: List<TubeModel>, sourceIndex: Int): Set<Int> {
        val source = tubes.getOrNull(sourceIndex) ?: return emptySet()
        return tubes.indices.filterTo(mutableSetOf()) { targetIdx ->
            targetIdx != sourceIndex && PuzzleEngine.canPour(source, tubes[targetIdx])
        }
    }

    private fun executeAnimatedPour(
        fromIndex: Int,
        toIndex: Int,
        colorId: Int,
        units: Int,
        targetTubes: List<TubeModel>,
        updatedUndo: List<PourMove>,
        newRemainingUndos: Int,
        newMoveCount: Int,
        isReverse: Boolean,
        targetHadLiquid: Boolean
    ) {
        val prefs = preferences.value
        if (!isReverse) {
            val fillRatio = targetTubes[toIndex].segments.size.toFloat() / TUBE_CAPACITY.toFloat()
            soundEngine.playPour(fillRatio, prefs.soundEnabled, prefs.hapticsEnabled)
        }

        val previousTubes = _uiState.value.tubes
        val currentSnapshot = _uiState.value

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedTubeIndex = null,
                    validTargetIndices = emptySet(),
                    activeHint = null,
                    hintFeedback = null,
                    pourAnimation = PourAnimationState(
                        fromIndex = fromIndex,
                        toIndex = toIndex,
                        colorId = colorId,
                        units = units,
                        progress = 0f,
                        isReverse = isReverse
                    )
                )
            }

            if (pourAnimationDurationMs > 0L) {
                val frameStepMs = 16L
                val totalSteps = (pourAnimationDurationMs / frameStepMs).toInt().coerceAtLeast(1)
                for (step in 1..totalSteps) {
                    delay(frameStepMs)
                    val linear = step.toFloat() / totalSteps.toFloat()
                    val eased = if (linear < 0.5f) {
                        4f * linear * linear * linear
                    } else {
                        1f - (-2f * linear + 2f).let { it * it * it } / 2f
                    }
                    _uiState.update { curr ->
                        curr.copy(pourAnimation = curr.pourAnimation?.copy(progress = eased))
                    }
                }
            }

            if (!isReverse && targetHadLiquid) {
                soundEngine.playColorMix(colorId, units, prefs.soundEnabled, prefs.hapticsEnabled)
            }

            val solved = PuzzleEngine.isLevelSolved(targetTubes)
            val movesLeft = solved || PuzzleEngine.hasAnyValidMoves(targetTubes)

            var droppedPieces = 0
            val hiddenPieceColor = currentSnapshot.puzzlePieceColorId
            var pieceCollectedNow = currentSnapshot.puzzlePieceCollectedInStage
            if (!isReverse && hiddenPieceColor != null && !pieceCollectedNow) {
                for (idx in targetTubes.indices) {
                    val wasDone = previousTubes.getOrNull(idx)?.isCompleted == true
                    val nowDone = targetTubes[idx].isCompleted
                    if (!wasDone && nowDone && targetTubes[idx].topColor == hiddenPieceColor) {
                        droppedPieces = 1
                        pieceCollectedNow = true
                        break
                    }
                }
                if (droppedPieces > 0) {
                    repository.addPuzzlePieces(1)
                }
            }

            var isNewBestMoves = false
            var isNewBestTime = false
            var hintsEarned = 0
            var coinsEarned = 0
            var updatedBestTierTime = currentSnapshot.bestTierTimeMs
            if (solved) {
                timerJob?.cancel()
                timerJob = null
                soundEngine.playLevelComplete(prefs.soundEnabled, prefs.hapticsEnabled)
                val trackedTimeMs = if (prefs.timerEnabled) {
                    currentSnapshot.elapsedTimeMs.coerceAtLeast(1000L)
                } else {
                    0L
                }
                val result = if (currentSnapshot.isDailyChallenge) {
                    val key = currentSnapshot.dailyDateKey
                    if (key != null) {
                        repository.markDailyChallengeCompleted(key, newMoveCount, trackedTimeMs)
                    } else {
                        null
                    }
                } else {
                    repository.markLevelCompleted(currentSnapshot.levelNumber, newMoveCount, trackedTimeMs)
                }
                if (result != null) {
                    isNewBestMoves = result.isNewBestMoves
                    isNewBestTime = result.isNewBestTime
                    updatedBestTierTime = result.bestTierTimeMs ?: updatedBestTierTime
                    hintsEarned = result.hintsEarned
                    coinsEarned = result.coinsEarned
                }
            }

            val dropMessage = if (droppedPieces == 1) {
                "Puzzle Piece found! (+1 Jigsaw Piece)"
            } else {
                currentSnapshot.puzzlePieceBannerText
            }

            _uiState.update {
                it.copy(
                    tubes = targetTubes,
                    undoStack = updatedUndo,
                    remainingUndos = newRemainingUndos.coerceIn(0, MAX_UNDO_PER_STAGE),
                    moveCount = newMoveCount,
                    pourAnimation = null,
                    isLevelComplete = solved,
                    isNewBestMoves = isNewBestMoves,
                    isNewBestTime = isNewBestTime,
                    bestTierTimeMs = updatedBestTierTime,
                    hintsEarnedOnWin = hintsEarned,
                    coinsEarnedOnWin = coinsEarned,
                    puzzlePieceBannerText = dropMessage,
                    puzzlePiecesEarnedInStage = (it.puzzlePiecesEarnedInStage + droppedPieces).coerceAtMost(1),
                    puzzlePieceCollectedInStage = pieceCollectedNow,
                    hasValidMovesLeft = movesLeft
                )
            }

            persistActiveBoard()
        }
    }

    /**
     * Resets the current puzzle board back to its initial configuration without
     * generating a new level, preserving the current level and difficulty progression.
     */
    fun restartLevel() {
        val state = _uiState.value
        if (state.isLoading || state.pourAnimation != null || state.tubes.isEmpty()) return
        val prefs = preferences.value
        soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)

        if (state.isDailyChallenge) {
            val dateKey = state.dailyDateKey ?: return
            val resetTubes = if (initialDailyDateKey == dateKey && initialDailyTubes.isNotEmpty()) {
                initialDailyTubes
            } else {
                reconstructInitialTubes(state.tubes, state.undoStack, state.extraTubeUsed).also {
                    initialDailyDateKey = dateKey
                    initialDailyTubes = it
                }
            }
            applyInitialReset(resetTubes)
            viewModelScope.launch { persistActiveBoard() }
            syncTimerLoop()
            return
        }

        val resetTubes = if (initialLevelNumber == state.levelNumber && initialLevelTubes.isNotEmpty()) {
            initialLevelTubes
        } else {
            reconstructInitialTubes(state.tubes, state.undoStack, state.extraTubeUsed).also {
                initialLevelNumber = state.levelNumber
                initialLevelTubes = it
            }
        }
        applyInitialReset(resetTubes)
        viewModelScope.launch { persistActiveBoard() }
        syncTimerLoop()
    }

    private fun reconstructInitialTubes(
        currentTubes: List<TubeModel>,
        undoStack: List<PourMove>,
        extraTubeUsed: Boolean
    ): List<TubeModel> {
        var rebuilt = currentTubes
        for (i in undoStack.lastIndex downTo 0) {
            rebuilt = PuzzleEngine.applyReverseMove(rebuilt, undoStack[i])
        }
        return if (extraTubeUsed) rebuilt.filterNot { it.isExtraTube } else rebuilt
    }

    private fun applyInitialReset(resetTubes: List<TubeModel>) {
        _uiState.update { state ->
            // Re-rolling is only allowed when starting a fresh replay after completing the stage;
            // mid-stage restarts preserve the current stage instance's RNG roll.
            val nextColorId: Int?
            val nextCollected: Boolean
            if (state.isLevelComplete && !state.isDailyChallenge) {
                nextColorId = rollStagePuzzlePieceColor(resetTubes)
                nextCollected = false
            } else {
                nextColorId = state.puzzlePieceColorId
                nextCollected = state.puzzlePieceCollectedInStage
            }
            state.copy(
                tubes = resetTubes,
                undoStack = emptyList(),
                remainingUndos = MAX_UNDO_PER_STAGE,
                selectedTubeIndex = null,
                validTargetIndices = emptySet(),
                invalidShakeIndex = null,
                moveCount = 0,
                extraTubeUsed = false,
                isLevelComplete = false,
                isNewBestMoves = false,
                isNewBestTime = false,
                elapsedTimeMs = 0L,
                activeHint = null,
                isComputingHint = false,
                hintFeedback = null,
                hintsEarnedOnWin = 0,
                coinsEarnedOnWin = 0,
                puzzlePieceBannerText = null,
                puzzlePiecesEarnedInStage = 0,
                puzzlePieceColorId = nextColorId,
                puzzlePieceCollectedInStage = nextCollected,
                puzzlePieceRolled = true,
                hasValidMovesLeft = PuzzleEngine.hasAnyValidMoves(resetTubes)
            )
        }
    }

    fun dismissPuzzlePieceBanner() {
        _uiState.update { it.copy(puzzlePieceBannerText = null) }
    }

    fun onAddExtraTubeClick() {
        val state = _uiState.value
        if (state.extraTubeUsed || state.isLevelComplete || state.pourAnimation != null) return
        val prefs = preferences.value
        if (prefs.coinBalance < EXTRA_TUBE_COIN_COST) {
            soundEngine.playError(prefs.soundEnabled, prefs.hapticsEnabled)
            _uiState.update {
                it.copy(
                    hintFeedback = "Need $EXTRA_TUBE_COIN_COST coins for +1 Tube (you have ${prefs.coinBalance}). Clear stages or earn daily rewards!"
                )
            }
            return
        }
        soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)

        val newId = (state.tubes.maxOfOrNull { it.id } ?: 0) + 1
        val updatedTubes = state.tubes + TubeModel(
            id = newId,
            segments = emptyList(),
            isExtraTube = true
        )
        _uiState.update {
            it.copy(
                tubes = updatedTubes,
                extraTubeUsed = true,
                selectedTubeIndex = null,
                validTargetIndices = emptySet(),
                activeHint = null,
                hintFeedback = null,
                hasValidMovesLeft = true
            )
        }
        viewModelScope.launch {
            val spent = repository.spendCoins(EXTRA_TUBE_COIN_COST)
            if (spent) {
                persistActiveBoard()
            }
        }
    }

    fun onPlacePaintingPiece(paintingId: String, pieceIndex: Int) {
        viewModelScope.launch {
            val latestPrefs = repository.preferencesFlow.first()
            if (latestPrefs.puzzlePieceBalance <= 0) {
                soundEngine.playError(latestPrefs.soundEnabled, latestPrefs.hapticsEnabled)
                _collectiblesFeedback.value = "Sort rare glowing fluid in stages to collect Puzzle Pieces!"
                return@launch
            }
            val outcome = repository.placePaintingPiece(paintingId, pieceIndex)
            if (outcome.placed) {
                val spec = CollectiblePaintings.findById(paintingId)
                if (outcome.completedPainting) {
                    soundEngine.playLevelComplete(latestPrefs.soundEnabled, latestPrefs.hapticsEnabled)
                    _collectiblesFeedback.value =
                        "${spec?.title ?: "Painting"} restored! +${outcome.coinsRewarded} Coins earned."
                } else {
                    soundEngine.playPour(0.75f, latestPrefs.soundEnabled, latestPrefs.hapticsEnabled)
                    _collectiblesFeedback.value = null
                }
            }
        }
    }

    fun onAutoPlaceNextPiece(paintingId: String) {
        val spec = CollectiblePaintings.findById(paintingId) ?: return
        val placedSet = preferences.value.paintingPlacedPieces[paintingId].orEmpty().toSet()
        val nextIndex = (0 until spec.pieceCount).firstOrNull { it !in placedSet } ?: return
        onPlacePaintingPiece(paintingId, nextIndex)
    }

    fun clearCollectiblesFeedback() {
        _collectiblesFeedback.value = null
    }

    fun onShuffleThemeClick() {
        val state = _uiState.value
        val prefs = preferences.value
        soundEngine.playSelect(prefs.soundEnabled, prefs.hapticsEnabled)
        val themes = StudioThemeId.entries
        val nextTheme = themes[(state.activeTheme.ordinal + 1) % themes.size]
        _uiState.update { it.copy(activeTheme = nextTheme) }
        viewModelScope.launch { persistActiveBoard() }
    }

    fun onNextLevelClick() {
        val state = _uiState.value
        if (state.isDailyChallenge) return
        val nextLevel = state.levelNumber + 1
        loadLevel(nextLevel)
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun setColorblindEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setColorblindEnabled(enabled) }
    }

    fun setRandomizeThemePerLevel(enabled: Boolean) {
        viewModelScope.launch {
            repository.setRandomizeThemePerLevel(enabled)
            if (!enabled) {
                val pinned = preferences.value.pinnedTheme
                _uiState.update { it.copy(activeTheme = pinned) }
                persistActiveBoard()
            }
        }
    }

    fun setTimerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setTimerEnabled(enabled)
        }
    }

    fun setPinnedTheme(theme: StudioThemeId) {
        viewModelScope.launch {
            repository.setPinnedTheme(theme)
            repository.setRandomizeThemePerLevel(false)
            _uiState.update { it.copy(activeTheme = theme) }
            persistActiveBoard()
        }
    }

    fun exportBackupForShare(context: Context, onReady: (Uri) -> Unit) {
        val repo = repository as? ProgressRepository ?: return
        viewModelScope.launch {
            runCatching { repo.writeBackupToShareFile(context) }
                .onSuccess { uri ->
                    _fileBackupFeedback.value = "JSON backup ready to save or share."
                    onReady(uri)
                }
                .onFailure { err ->
                    _fileBackupFeedback.value = err.localizedMessage ?: "Failed to create JSON backup."
                }
        }
    }

    fun previewBackupFromUri(context: Context, uri: Uri) {
        val repo = repository as? ProgressRepository ?: return
        viewModelScope.launch {
            repo.parseBackupFromUri(context, uri)
                .onSuccess { payload ->
                    _pendingBackupPreview.value = payload
                }
                .onFailure { err ->
                    _pendingBackupPreview.value = null
                    _fileBackupFeedback.value = err.localizedMessage ?: "Invalid Decant! JSON backup file."
                }
        }
    }

    fun confirmReplaceWithPendingBackup() {
        val payload = _pendingBackupPreview.value ?: return
        _pendingBackupPreview.value = null
        viewModelScope.launch {
            val summary = replaceWithBackupPayloadDirectly(payload)
            _fileBackupFeedback.value =
                "Database replaced! Restored ${summary.newLevelsAdded} levels, ${summary.newDailyAdded} dailies (Lv. ${summary.highestUnlockedLevel})."
        }
    }

    fun dismissPendingBackupPreview() {
        _pendingBackupPreview.value = null
    }

    suspend fun replaceWithBackupPayloadDirectly(payload: ProgressTransferPayload): ImportSummary {
        val summary = repository.replaceWithBackupPayload(payload)
        loadStandardSessionInternal()
        return summary
    }

    suspend fun importPayloadDirectly(payload: ProgressTransferPayload): ImportSummary {
        val summary = repository.importBackupPayload(payload)
        refreshUnstartedBoardAfterImport()
        return summary
    }

    fun clearFileBackupFeedback() {
        _fileBackupFeedback.value = null
    }

    fun startPeerReceive(transport: TransferTransport) {
        peerTransferEngine?.startReceiving(transport) { payload ->
            val summary = repository.importBackupPayload(payload)
            refreshUnstartedBoardAfterImport()
            summary
        }
    }

    fun startPeerDiscovery(transport: TransferTransport) {
        peerTransferEngine?.startDiscovering(transport)
    }

    fun sendProgressToPeer(peer: DiscoveredPeer) {
        peerTransferEngine?.sendToPeer(peer) {
            repository.exportBackupPayload()
        }
    }

    fun stopPeerTransfer() {
        peerTransferEngine?.stopAll()
    }

    fun resetTransferState() {
        peerTransferEngine?.resetState()
    }

    private suspend fun refreshUnstartedBoardAfterImport() {
        val state = _uiState.value
        if (!state.isDailyChallenge && state.moveCount == 0 && !state.isLevelComplete) {
            val latestPrefs = repository.preferencesFlow.first()
            if (latestPrefs.highestUnlockedLevel > state.levelNumber) {
                loadLevelInternal(latestPrefs.highestUnlockedLevel, latestPrefs)
            }
        }
    }

    private suspend fun persistActiveBoard() {
        val state = _uiState.value
        if (state.tubes.isEmpty()) return
        if (state.isDailyChallenge) {
            val dateKey = state.dailyDateKey ?: return
            repository.saveDailyChallengeProgress(
                dateKey = dateKey,
                theme = state.activeTheme,
                currentTubes = state.tubes,
                undoStack = state.undoStack,
                remainingUndos = state.remainingUndos,
                extraTubeUsed = state.extraTubeUsed,
                moveCount = state.moveCount,
                elapsedTimeMs = state.elapsedTimeMs,
                puzzlePieceColorId = state.puzzlePieceColorId,
                puzzlePieceCollected = state.puzzlePieceCollectedInStage,
                puzzlePieceRolled = state.puzzlePieceRolled
            )
        } else {
            repository.saveActiveSession(
                currentLevel = state.levelNumber,
                theme = state.activeTheme,
                tubes = state.tubes,
                undoStack = state.undoStack,
                remainingUndos = state.remainingUndos,
                extraTubeUsed = state.extraTubeUsed,
                moveCount = state.moveCount,
                initialTubes = if (initialLevelNumber == state.levelNumber) initialLevelTubes else emptyList(),
                elapsedTimeMs = state.elapsedTimeMs,
                puzzlePieceColorId = state.puzzlePieceColorId,
                puzzlePieceCollected = state.puzzlePieceCollectedInStage,
                puzzlePieceRolled = state.puzzlePieceRolled
            )
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        peerTransferEngine?.stopAll()
        super.onCleared()
    }

    class Factory(
        private val repository: GameProgressStore,
        private val soundEngine: SoundFeedback,
        private val peerTransferEngine: PeerTransferEngine? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GameBoardViewModel(
                repository = repository,
                soundEngine = soundEngine,
                peerTransferEngine = peerTransferEngine
            ) as T
        }
    }
}
