package com.example

import com.example.audio.SoundFeedback
import com.example.audio.SoundManager
import com.example.data.GameProgressStore
import com.example.data.ProgressRepository
import com.example.data.local.DailyChallengeEntity
import com.example.data.local.DifficultyRecordEntity
import com.example.data.local.LevelProgressEntity
import com.example.data.prefs.UserPreferences
import com.example.data.transfer.ProgressTransferCodec
import com.example.domain.BackupActiveSession
import com.example.domain.COIN_REWARD_DAILY_CHALLENGE
import com.example.domain.COIN_REWARD_DAILY_CHECKIN
import com.example.domain.COIN_REWARD_MINI_PUZZLE
import com.example.domain.COIN_REWARD_MYSTERY_CLEAR
import com.example.domain.COIN_REWARD_PAINTING_COMPLETE
import com.example.domain.COIN_REWARD_REPLAY
import com.example.domain.COIN_REWARD_STANDARD_CLEAR
import com.example.domain.CollectiblePaintings
import com.example.domain.DailyChallengeSpec
import com.example.domain.DEFAULT_COIN_BALANCE
import com.example.domain.DEFAULT_HINT_BALANCE
import com.example.domain.DEFAULT_PUZZLE_PIECE_BALANCE
import com.example.domain.DifficultyTier
import com.example.domain.EXTRA_TUBE_COIN_COST
import com.example.domain.HINT_REWARD_DAILY_CHALLENGE
import com.example.domain.HINT_REWARD_DAILY_CHECKIN
import com.example.domain.HINT_REWARD_LEVEL_INTERVAL
import com.example.domain.HINT_REWARD_MINI_PUZZLE
import com.example.domain.HintSearchResult
import com.example.domain.ImportSummary
import com.example.domain.LevelCompletionResult
import com.example.domain.MAX_UNDO_PER_STAGE
import com.example.domain.PAINTING_PIECE_COUNT
import com.example.domain.PlacePieceOutcome
import com.example.domain.PourMove
import com.example.domain.ProgressTransferPayload
import com.example.domain.PuzzleEngine
import com.example.domain.StudioThemeId
import com.example.domain.TUBE_CAPACITY
import com.example.domain.TubeModel
import com.example.domain.formatElapsedDuration
import com.example.ui.viewmodel.GameBoardViewModel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameBoardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var store: FakeGameProgressStore
    private lateinit var soundRecorder: RecordingSoundFeedback
    private lateinit var viewModel: GameBoardViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        store = FakeGameProgressStore()
        soundRecorder = RecordingSoundFeedback()
        viewModel = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun generateSolvableLevel_and_tubeInteractions_workEndToEnd() = runTest {
        advanceUntilIdle()

        val level5 = viewModel.generateSolvableLevel(5)
        assertEquals(5, level5.levelNumber)
        assertTrue(PuzzleEngine.isSolvable(level5.tubes))

        viewModel.loadLevel(5)
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals(5, initial.levelNumber)
        assertEquals(0, initial.moveCount)
        assertTrue(initial.tubes.isNotEmpty())

        // Pick a non-empty tube and verify selection + validTargetIndices
        val sourceIdx = initial.tubes.indexOfFirst { !it.isEmpty }
        assertTrue(sourceIdx >= 0)

        viewModel.onTubeClick(sourceIdx)
        val afterSelect = viewModel.uiState.value
        assertEquals(sourceIdx, afterSelect.selectedTubeIndex)
        assertTrue(afterSelect.validTargetIndices.isNotEmpty())

        // Pour into a valid target tube
        val targetIdx = afterSelect.validTargetIndices.first()
        viewModel.onTubeClick(targetIdx)
        advanceUntilIdle()

        val afterPour = viewModel.uiState.value
        assertNull(afterPour.selectedTubeIndex)
        assertEquals(1, afterPour.moveCount)
        assertEquals(1, afterPour.undoStack.size)

        // Undo restores original tube layout and move count
        viewModel.onUndoClick()
        advanceUntilIdle()

        val afterUndo = viewModel.uiState.value
        assertEquals(0, afterUndo.moveCount)
        assertEquals(0, afterUndo.undoStack.size)
        assertEquals(initial.tubes, afterUndo.tubes)

        // Add +1 extra tube helper works once
        val tubeCountBeforeExtra = afterUndo.tubes.size
        viewModel.onAddExtraTubeClick()
        advanceUntilIdle()

        val afterExtra = viewModel.uiState.value
        assertTrue(afterExtra.extraTubeUsed)
        assertEquals(tubeCountBeforeExtra + 1, afterExtra.tubes.size)

        // Restart resets extra tube and move state
        viewModel.restartLevel()
        advanceUntilIdle()
        val afterRestart = viewModel.uiState.value
        assertFalse(afterRestart.extraTubeUsed)
        assertEquals(tubeCountBeforeExtra, afterRestart.tubes.size)
        assertEquals(0, afterRestart.moveCount)
    }

    @Test
    fun invalidTubeTap_triggersShakeAndClearsSelection() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(4)
        advanceUntilIdle()

        val tubes = viewModel.uiState.value.tubes
        val sourceIdx = tubes.indexOfFirst { !it.isEmpty }
        val invalidTargetIdx = tubes.indices.firstOrNull { idx ->
            idx != sourceIdx && !PuzzleEngine.canPour(tubes[sourceIdx], tubes[idx])
        }
        if (invalidTargetIdx != null) {
            viewModel.onTubeClick(sourceIdx)
            val prevTick = viewModel.uiState.value.invalidShakeTick
            viewModel.onTubeClick(invalidTargetIdx)
            val afterInvalid = viewModel.uiState.value
            assertNull(afterInvalid.selectedTubeIndex)
            assertEquals(invalidTargetIdx, afterInvalid.invalidShakeIndex)
            assertEquals(prevTick + 1, afterInvalid.invalidShakeTick)
        }
    }

    @Test
    fun restartLevel_resetsTubesAndStateToInitialConfiguration() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(6)
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        val initialTubes = initial.tubes

        // Make a valid move
        val sourceIdx = initialTubes.indexOfFirst { !it.isEmpty }
        val targetIdx = initialTubes.indices.first { idx ->
            idx != sourceIdx && PuzzleEngine.canPour(initialTubes[sourceIdx], initialTubes[idx])
        }
        viewModel.onTubeClick(sourceIdx)
        viewModel.onTubeClick(targetIdx)
        advanceUntilIdle()

        // Add extra tube and select a tube before restarting
        viewModel.onAddExtraTubeClick()
        val nonEmptyIdx = viewModel.uiState.value.tubes.indexOfFirst { !it.isEmpty }
        viewModel.onTubeClick(nonEmptyIdx)

        assertTrue(viewModel.uiState.value.moveCount > 0)
        assertTrue(viewModel.uiState.value.extraTubeUsed)
        assertEquals(initialTubes.size + 1, viewModel.uiState.value.tubes.size)

        // Call restartLevel and verify full reset to exact initial configuration
        viewModel.restartLevel()
        advanceUntilIdle()

        val afterRestart = viewModel.uiState.value
        assertEquals(initial.levelNumber, afterRestart.levelNumber)
        assertEquals(initialTubes, afterRestart.tubes)
        assertEquals(0, afterRestart.moveCount)
        assertTrue(afterRestart.undoStack.isEmpty())
        assertNull(afterRestart.selectedTubeIndex)
        assertTrue(afterRestart.validTargetIndices.isEmpty())
        assertNull(afterRestart.invalidShakeIndex)
        assertFalse(afterRestart.extraTubeUsed)
        assertFalse(afterRestart.isLevelComplete)
        assertTrue(afterRestart.hasValidMovesLeft)
    }

    @Test
    fun soundAndHaptics_triggerForSelectPourAndLevelComplete_andRespectPreferences() = runTest {
        advanceUntilIdle()
        // Pre-seed a 1-move-away-from-solved board in saved session
        val nearlySolvedTubes = listOf(
            TubeModel(id = 0, segments = listOf(0, 0, 0)),
            TubeModel(id = 1, segments = listOf(0)),
            TubeModel(id = 2, segments = emptyList())
        )
        store.saveActiveSession(
            currentLevel = 1,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = nearlySolvedTubes,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 2
        )

        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher
        )
        advanceUntilIdle()

        soundRecorder.clear()

        // Selecting source tube triggers select sound + haptics
        vm.onTubeClick(1)
        assertEquals(listOf(true to true), soundRecorder.selectCalls)

        // Pouring into target tube triggers pour sound + haptics, then victory sound + haptics
        vm.onTubeClick(0)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isLevelComplete)
        assertEquals(1, soundRecorder.pourCalls.size)
        assertEquals(1f, soundRecorder.pourCalls.first().first, 0.01f)
        assertEquals(true to true, soundRecorder.pourCalls.first().second to soundRecorder.pourCalls.first().third)
        assertEquals(1, soundRecorder.colorMixCalls.size)
        assertEquals(0 to 1, soundRecorder.colorMixCalls.first().first to soundRecorder.colorMixCalls.first().second)
        assertEquals(listOf(true to true), soundRecorder.victoryCalls)

        // Verify preference toggles immediately update feedback flags
        vm.setSoundEnabled(false)
        vm.setHapticsEnabled(false)
        vm.loadLevel(2)
        advanceUntilIdle()
        soundRecorder.clear()

        val sourceIdx = vm.uiState.value.tubes.indexOfFirst { !it.isEmpty }
        vm.onTubeClick(sourceIdx)
        assertEquals(listOf(false to false), soundRecorder.selectCalls)
    }

    @Test
    fun soundManager_triggersColorMixOnlyWhenPouringOntoExistingLiquid() = runTest {
        val board = listOf(
            TubeModel(id = 0, segments = listOf(2, 2)),
            TubeModel(id = 1, segments = listOf(2)),
            TubeModel(id = 2, segments = emptyList())
        )
        store.saveActiveSession(
            currentLevel = 1,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = board,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 0
        )

        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher
        )
        advanceUntilIdle()
        soundRecorder.clear()

        // Pouring into empty tube 2 triggers pour clip without color mix
        vm.onTubeClick(1)
        vm.onTubeClick(2)
        advanceUntilIdle()
        assertEquals(1, soundRecorder.pourCalls.size)
        assertTrue(soundRecorder.colorMixCalls.isEmpty())

        // Pouring from tube 2 onto existing liquid in tube 0 triggers pour + color mix
        soundRecorder.clear()
        vm.onTubeClick(2)
        vm.onTubeClick(0)
        advanceUntilIdle()
        assertEquals(1, soundRecorder.pourCalls.size)
        assertEquals(1, soundRecorder.colorMixCalls.size)
        assertEquals(2, soundRecorder.colorMixCalls.first().first)
    }

    @Test
    fun soundFeedbackSynthesis_producesBoundedAudibleBuffers() {
        val select = SoundManager.synthesizeChime(540.0, 700.0, 55, 0.25)
        val pour = SoundManager.synthesizePourClip(450.0, 195)
        val colorMix = SoundManager.synthesizeColorMixClip(colorVariant = 1, durationMs = 145)
        val levelComplete = SoundManager.synthesizeLevelCompleteClip()

        assertTrue(select.isNotEmpty())
        assertTrue(pour.isNotEmpty())
        assertTrue(colorMix.isNotEmpty())
        assertTrue(levelComplete.isNotEmpty())
        assertTrue(select.any { it.toInt() != 0 })
        assertTrue(pour.any { it.toInt() != 0 })
        assertTrue(colorMix.any { it.toInt() != 0 })
        assertTrue(levelComplete.any { it.toInt() != 0 })
    }

    @Test
    fun levelTimer_tracksElapsedTimeOnlyWhenActiveAndEnabled_andRecordsBestTierTime() = runTest {
        val board = listOf(
            TubeModel(id = 0, segments = listOf(0, 0, 0)),
            TubeModel(id = 1, segments = listOf(0)),
            TubeModel(id = 2, segments = emptyList())
        )
        store.saveActiveSession(
            currentLevel = 1,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = board,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 0
        )

        var fakeNowMs = 10_000L
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            clockMsProvider = { fakeNowMs }
        )
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.elapsedTimeMs)

        // Activate board and advance virtual time by 3 seconds
        vm.setBoardActive(true)
        runCurrent()
        repeat(3) {
            fakeNowMs += 1_000L
            advanceTimeBy(1_000L)
            runCurrent()
        }
        assertEquals(3_000L, vm.uiState.value.elapsedTimeMs)
        assertEquals("0:03", formatElapsedDuration(vm.uiState.value.elapsedTimeMs))

        // Leaving board pauses timer cleanly
        vm.setBoardActive(false)
        runCurrent()
        fakeNowMs += 5_000L
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(3_000L, vm.uiState.value.elapsedTimeMs)

        // Disabling timer preference prevents further accumulation even when board active
        vm.setTimerEnabled(false)
        runCurrent()
        vm.setBoardActive(true)
        runCurrent()
        fakeNowMs += 3_000L
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(3_000L, vm.uiState.value.elapsedTimeMs)

        // Re-enabling timer resumes tracking
        vm.setTimerEnabled(true)
        runCurrent()
        repeat(2) {
            fakeNowMs += 1_000L
            advanceTimeBy(1_000L)
            runCurrent()
        }
        assertEquals(5_000L, vm.uiState.value.elapsedTimeMs)

        // Completing the level stops timer and persists Warmup tier best time
        vm.onTubeClick(1)
        vm.onTubeClick(0)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLevelComplete)
        assertTrue(vm.uiState.value.isNewBestTime)
        assertEquals(5_000L, vm.uiState.value.bestTierTimeMs)
        assertEquals(5_000L, vm.tierBestTimes.value[DifficultyTier.WARMUP])

        // Restarting level resets elapsed timer to 0
        vm.setBoardActive(false)
        vm.restartLevel()
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.elapsedTimeMs)
    }

    @Test
    fun undo_isCappedAtFivePerStage_andResetsOnRestartOrNextStage() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(5)
        advanceUntilIdle()

        assertEquals(MAX_UNDO_PER_STAGE, viewModel.uiState.value.remainingUndos)
        assertFalse(viewModel.uiState.value.canUndo)

        // Perform 5 move + undo cycles -> consumes all 5 undos for this stage
        repeat(MAX_UNDO_PER_STAGE) { step ->
            val currentTubes = viewModel.uiState.value.tubes
            val src = currentTubes.indexOfFirst { !it.isEmpty }
            val dst = currentTubes.indices.first { idx ->
                idx != src && PuzzleEngine.canPour(currentTubes[src], currentTubes[idx])
            }
            viewModel.onTubeClick(src)
            viewModel.onTubeClick(dst)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.canUndo)

            viewModel.onUndoClick()
            advanceUntilIdle()
            assertEquals(MAX_UNDO_PER_STAGE - step - 1, viewModel.uiState.value.remainingUndos)
        }

        assertEquals(0, viewModel.uiState.value.remainingUndos)
        assertFalse(viewModel.uiState.value.canUndo)

        // Perform a 6th move and attempt a 6th undo -> must be ignored
        val tubesBeforeMove = viewModel.uiState.value.tubes
        val src6 = tubesBeforeMove.indexOfFirst { !it.isEmpty }
        val dst6 = tubesBeforeMove.indices.first { idx ->
            idx != src6 && PuzzleEngine.canPour(tubesBeforeMove[src6], tubesBeforeMove[idx])
        }
        viewModel.onTubeClick(src6)
        viewModel.onTubeClick(dst6)
        advanceUntilIdle()

        val stateAfterMove6 = viewModel.uiState.value
        assertEquals(1, stateAfterMove6.moveCount)
        assertEquals(0, stateAfterMove6.remainingUndos)
        assertFalse(stateAfterMove6.canUndo)

        val undoCallsBefore6th = soundRecorder.undoCalls.size
        viewModel.onUndoClick()
        advanceUntilIdle()

        assertEquals(undoCallsBefore6th, soundRecorder.undoCalls.size)
        assertEquals(stateAfterMove6.tubes, viewModel.uiState.value.tubes)
        assertEquals(1, viewModel.uiState.value.moveCount)
        assertEquals(0, viewModel.uiState.value.remainingUndos)

        // Restarting level restores undo count to 5
        viewModel.restartLevel()
        advanceUntilIdle()
        assertEquals(MAX_UNDO_PER_STAGE, viewModel.uiState.value.remainingUndos)

        // Advancing to another stage also grants 5 fresh undos
        val tubesBeforeMove2 = viewModel.uiState.value.tubes
        val s = tubesBeforeMove2.indexOfFirst { !it.isEmpty }
        val d = tubesBeforeMove2.indices.first { idx ->
            idx != s && PuzzleEngine.canPour(tubesBeforeMove2[s], tubesBeforeMove2[idx])
        }
        viewModel.onTubeClick(s)
        viewModel.onTubeClick(d)
        advanceUntilIdle()
        viewModel.onUndoClick()
        advanceUntilIdle()
        assertEquals(4, viewModel.uiState.value.remainingUndos)

        viewModel.loadLevel(6)
        advanceUntilIdle()
        assertEquals(MAX_UNDO_PER_STAGE, viewModel.uiState.value.remainingUndos)
    }

    @Test
    fun dailyChallenge_persistsInStore_resumesSameDayBoard_andTracksStreak() = runTest {
        val fixedDate = "2026-11-26"
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            dateProvider = { fixedDate }
        )
        advanceUntilIdle()

        // Start Daily Challenge for fixedDate
        vm.startDailyChallenge()
        advanceUntilIdle()

        val initialDaily = vm.uiState.value
        assertTrue(initialDaily.isDailyChallenge)
        assertEquals(fixedDate, initialDaily.dailyDateKey)
        assertEquals("Nov 26", initialDaily.dailyDisplayDate)
        assertEquals(0, initialDaily.moveCount)
        assertTrue(store.dailySnapshots.containsKey(fixedDate))

        // Make a move and verify progress is saved to Daily Challenge store
        val src = initialDaily.tubes.indexOfFirst { !it.isEmpty }
        val dst = initialDaily.tubes.indices.first { idx ->
            idx != src && PuzzleEngine.canPour(initialDaily.tubes[src], initialDaily.tubes[idx])
        }
        vm.onTubeClick(src)
        vm.onTubeClick(dst)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.moveCount)
        assertEquals(1, store.dailySnapshots[fixedDate]?.moveCount)
        assertTrue(vm.dailyChallengeSummary.value.inProgress)

        // Restarting Daily Challenge restores exact initial day board and keeps it in Daily mode
        vm.restartLevel()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isDailyChallenge)
        assertEquals(0, vm.uiState.value.moveCount)
        assertEquals(initialDaily.tubes, vm.uiState.value.tubes)

        // Returning to standard mode restores standard level without overwriting standard progress
        vm.resumeStandardMode()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isDailyChallenge)
        assertTrue(vm.uiState.value.levelNumber >= 1)
    }

    @Test
    fun importBackup_mergesHigherProgressAndUnlocksUnstartedLevel() = runTest {
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.levelNumber)

        val incoming = ProgressTransferPayload(
            highestUnlockedLevel = 6,
            completedLevels = mapOf(1 to 7, 2 to 9, 5 to 14),
            completedDailyMoves = mapOf("2026-11-26" to 20),
            exportedAtMs = 5_000L
        )
        val summary = viewModel.importPayloadDirectly(incoming)
        advanceUntilIdle()

        assertEquals(3, summary.newLevelsAdded)
        assertEquals(1, summary.newDailyAdded)
        assertEquals(6, summary.highestUnlockedLevel)
        assertEquals(6, viewModel.preferences.value.highestUnlockedLevel)
        assertEquals(6, viewModel.uiState.value.levelNumber)
    }

    @Test
    fun replaceWithBackup_replacesLocalProgressAndLoadsImportedSession() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(8)
        advanceUntilIdle()
        store.markLevelCompleted(7, 12)

        val importedTubes = listOf(
            TubeModel(id = 0, segments = listOf(0, 1, 0, 1)),
            TubeModel(id = 1, segments = listOf(1, 0, 1, 0)),
            TubeModel(id = 2, segments = emptyList()),
            TubeModel(id = 3, segments = emptyList())
        )
        val json = Json { encodeDefaults = true }
        val backup = ProgressTransferPayload(
            highestUnlockedLevel = 3,
            completedLevels = mapOf(1 to 5, 2 to 9),
            completedDailyMoves = mapOf("2026-11-27" to 16),
            activeSession = BackupActiveSession(
                currentLevel = 3,
                themeOrdinal = StudioThemeId.BOTANICAL_ZEN.ordinal,
                tubesJson = json.encodeToString(importedTubes),
                initialTubesJson = json.encodeToString(importedTubes),
                undoStackJson = "[]",
                remainingUndos = MAX_UNDO_PER_STAGE,
                extraTubeUsed = false,
                moveCount = 4
            ),
            exportedAtMs = 9_000L
        )

        val summary = viewModel.replaceWithBackupPayloadDirectly(backup)
        advanceUntilIdle()

        assertTrue(summary.restoredActiveSession)
        assertEquals(2, summary.newLevelsAdded)
        assertEquals(3, summary.highestUnlockedLevel)
        assertEquals(3, viewModel.preferences.value.highestUnlockedLevel)
        assertEquals(3, viewModel.uiState.value.levelNumber)
        assertEquals(4, viewModel.uiState.value.moveCount)
        assertEquals(importedTubes, viewModel.uiState.value.tubes)
    }

    @Test
    fun dynamicDifficulty_increasesColorCountAndTotalTubesAcrossLevels() = runTest {
        advanceUntilIdle()

        val levelsToCheck = listOf(1, 2, 5, 10, 25, 50)
        var prevColors = 0
        var prevTubes = 0
        for (lvl in levelsToCheck) {
            viewModel.loadLevel(lvl)
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertEquals(lvl, state.levelNumber)
            assertTrue("Colors should increase at level $lvl", state.colorCount > prevColors)
            assertTrue("Total tubes should increase at level $lvl", state.totalTubeCount > prevTubes)
            assertEquals(state.colorCount + 2, state.totalTubeCount)
            assertEquals(state.tubes.size, state.totalTubeCount)
            prevColors = state.colorCount
            prevTubes = state.totalTubeCount
        }
    }

    @Test
    fun restartLevel_afterSessionRestore_resetsWithoutRegeneratingNewLevel() = runTest {
        val originalInitialTubes = listOf(
            TubeModel(id = 0, segments = listOf(0, 1, 0, 1)),
            TubeModel(id = 1, segments = listOf(1, 0, 1, 0)),
            TubeModel(id = 2, segments = emptyList()),
            TubeModel(id = 3, segments = emptyList())
        )
        val afterMoveOutcome = PuzzleEngine.computePour(originalInitialTubes, 0, 2)!!
        store.saveActiveSession(
            currentLevel = 7,
            theme = StudioThemeId.DARK_NEON,
            tubes = afterMoveOutcome.updatedTubes,
            undoStack = listOf(afterMoveOutcome.move),
            remainingUndos = MAX_UNDO_PER_STAGE,
            extraTubeUsed = false,
            moveCount = 1,
            initialTubes = originalInitialTubes
        )

        val restoredVm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher
        )
        advanceUntilIdle()

        assertEquals(7, restoredVm.uiState.value.levelNumber)
        assertEquals(afterMoveOutcome.updatedTubes, restoredVm.uiState.value.tubes)

        // Restart must restore the exact original board of level 7 without calling level generation
        restoredVm.restartLevel()
        advanceUntilIdle()

        val restarted = restoredVm.uiState.value
        assertEquals(7, restarted.levelNumber)
        assertEquals(originalInitialTubes, restarted.tubes)
        assertEquals(0, restarted.moveCount)
        assertTrue(restarted.undoStack.isEmpty())
    }

    @Test
    fun hint_spendsOneHint_highlightsValidMove_andClearsAfterPour() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(3)
        advanceUntilIdle()

        assertEquals(DEFAULT_HINT_BALANCE, viewModel.preferences.value.hintBalance)
        assertNull(viewModel.uiState.value.activeHint)

        // Request hint -> spends 1 hint, highlights activeHint, selects source tube
        viewModel.onHintClick()
        advanceUntilIdle()

        val afterHint = viewModel.uiState.value
        assertEquals(DEFAULT_HINT_BALANCE - 1, viewModel.preferences.value.hintBalance)
        val hint = afterHint.activeHint
        assertTrue(hint != null)
        assertEquals(hint!!.fromIndex, afterHint.selectedTubeIndex)
        assertTrue(hint.toIndex in afterHint.validTargetIndices)

        // Calling onHintClick again while activeHint is displayed does not double-spend
        viewModel.onHintClick()
        advanceUntilIdle()
        assertEquals(DEFAULT_HINT_BALANCE - 1, viewModel.preferences.value.hintBalance)

        // Executing the hinted pour clears activeHint
        viewModel.onTubeClick(hint.toIndex)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.activeHint)
        assertEquals(1, viewModel.uiState.value.moveCount)
    }

    @Test
    fun hint_onDeadEndBoard_warnsWithoutConsumingHint_andZeroBalanceOpensEarnDialog() = runTest {
        val deadEndTubes = listOf(
            TubeModel(id = 0, segments = listOf(0, 1, 0, 1)),
            TubeModel(id = 1, segments = listOf(1, 0, 1))
        )
        store.saveActiveSession(
            currentLevel = 4,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = deadEndTubes,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 2
        )
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val initialBalance = vm.preferences.value.hintBalance
        vm.onHintClick()
        advanceUntilIdle()

        assertEquals(initialBalance, vm.preferences.value.hintBalance)
        assertNull(vm.uiState.value.activeHint)
        assertTrue(vm.uiState.value.hintFeedback?.contains("no hint used", ignoreCase = true) == true)

        // Drain remaining hints to 0 and verify onHintClick opens EarnHintsDialog
        store.setHintBalanceForTest(0)
        vm.loadLevel(1)
        advanceUntilIdle()
        assertEquals(0, vm.preferences.value.hintBalance)

        vm.onHintClick()
        advanceUntilIdle()
        assertTrue(vm.earnHintsState.value.isVisible)
        assertEquals(0, vm.preferences.value.hintBalance)
    }

    @Test
    fun earnHints_rewardsFromDailyCheckIn_miniBonusPuzzle_levelMilestones_andDailyChallenge() = runTest {
        val fixedDate = "2026-12-03"
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            dateProvider = { fixedDate }
        )
        advanceUntilIdle()

        val startBalance = vm.preferences.value.hintBalance
        vm.openEarnHintsDialog()
        advanceUntilIdle()
        assertTrue(vm.earnHintsState.value.isVisible)

        // 1. Daily Free Flask grants +1 once per calendar day
        vm.claimDailyFreeHint()
        advanceUntilIdle()
        assertEquals(startBalance + HINT_REWARD_DAILY_CHECKIN, vm.preferences.value.hintBalance)

        vm.claimDailyFreeHint()
        advanceUntilIdle()
        assertEquals(startBalance + HINT_REWARD_DAILY_CHECKIN, vm.preferences.value.hintBalance)

        // 2. Completing a Daily Challenge grants +2 Hints on first clear
        val nearlySolvedDaily = listOf(
            TubeModel(id = 0, segments = listOf(0, 0, 0)),
            TubeModel(id = 1, segments = listOf(0)),
            TubeModel(id = 2, segments = emptyList())
        )
        store.seedDailyForTest(fixedDate, nearlySolvedDaily)
        vm.startDailyChallenge()
        advanceUntilIdle()
        vm.onTubeClick(1)
        vm.onTubeClick(0)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLevelComplete)
        assertEquals(HINT_REWARD_DAILY_CHALLENGE, vm.uiState.value.hintsEarnedOnWin)
        assertEquals(
            startBalance + HINT_REWARD_DAILY_CHECKIN + HINT_REWARD_DAILY_CHALLENGE,
            vm.preferences.value.hintBalance
        )

        // 3. Clearing every 3 unique standard levels grants +1 Hint
        val beforeMilestones = vm.preferences.value.hintBalance
        val result1 = store.markLevelCompleted(1, 5)
        val result2 = store.markLevelCompleted(2, 6)
        val result3 = store.markLevelCompleted(3, 7)
        advanceUntilIdle()
        assertEquals(0, result1.hintsEarned)
        assertEquals(0, result2.hintsEarned)
        assertEquals(1, result3.hintsEarned)
        assertEquals(beforeMilestones + 1, vm.preferences.value.hintBalance)

        // 4. Solving the interactive mini bonus puzzle rewards +1 Hint & increments bonusPuzzlesSolved
        val beforeBonus = vm.preferences.value.hintBalance
        val bonusCountBefore = vm.preferences.value.bonusPuzzlesSolved
        var guardSteps = 0
        while (!vm.earnHintsState.value.miniSolvedAwarded && guardSteps < 40) {
            val suggestion = PuzzleEngine.findHintMove(vm.earnHintsState.value.miniTubes)
            assertTrue("Mini puzzle must remain solvable", suggestion is HintSearchResult.SuggestedMove)
            val move = suggestion as HintSearchResult.SuggestedMove
            vm.onMiniPuzzleTubeClick(move.fromIndex)
            vm.onMiniPuzzleTubeClick(move.toIndex)
            guardSteps++
        }
        advanceUntilIdle()
        assertTrue(vm.earnHintsState.value.miniSolvedAwarded)
        assertEquals(beforeBonus + HINT_REWARD_MINI_PUZZLE, vm.preferences.value.hintBalance)
        assertEquals(bonusCountBefore + 1, vm.preferences.value.bonusPuzzlesSolved)
    }

    @Test
    fun mysteryStage_everyTenLevels_coversLowerSegments_andFollowsPureRngPieceSpawn() = runTest {
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            pieceDropRollProvider = { 0.99f } // Never drops when RNG roll fails — Mystery Stage is NOT predetermined
        )
        advanceUntilIdle()

        vm.loadLevel(10)
        advanceUntilIdle()

        val initial = viewModelStateOr(vm)
        assertTrue(initial.isMysteryStage)
        assertNull(initial.activeGlowingPieceColorId)
        val nonEmpty = initial.tubes.filter { !it.isEmpty }
        assertTrue(nonEmpty.isNotEmpty())
        assertTrue(nonEmpty.all { it.effectiveHiddenCount == TUBE_CAPACITY - 1 })

        // Pick a pour that empties a tube or removes a layer cleanly
        val srcIdx = initial.tubes.indexOfFirst { !it.isEmpty }
        val dstIdx = initial.tubes.indexOfLast { it.isEmpty }
        val hiddenBefore = initial.tubes[srcIdx].effectiveHiddenCount
        vm.onTubeClick(srcIdx)
        vm.onTubeClick(dstIdx)
        advanceUntilIdle()

        val afterPour = vm.uiState.value
        assertTrue(afterPour.tubes[srcIdx].effectiveHiddenCount <= hiddenBefore)

        // Undo restores exact hidden state
        vm.onUndoClick()
        advanceUntilIdle()
        assertEquals(initial.tubes, vm.uiState.value.tubes)

        // When pure RNG fails (0.99f), even completing a Mystery Stage earns 0 puzzle pieces
        val piecesBefore = vm.preferences.value.puzzlePieceBalance
        val coinsBefore = vm.preferences.value.coinBalance
        val mysteryBoardOneMoveFromWin = listOf(
            TubeModel(id = 0, segments = listOf(0, 0, 0), hiddenCount = 2),
            TubeModel(id = 1, segments = listOf(0), hiddenCount = 0),
            TubeModel(id = 2, segments = emptyList())
        )
        store.saveActiveSession(
            currentLevel = 10,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = mysteryBoardOneMoveFromWin,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 4,
            puzzlePieceColorId = null,
            puzzlePieceCollected = false,
            puzzlePieceRolled = true
        )
        val vm2 = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            pieceDropRollProvider = { 0.99f }
        )
        advanceUntilIdle()
        vm2.onTubeClick(1)
        vm2.onTubeClick(0)
        advanceUntilIdle()

        assertTrue(vm2.uiState.value.isLevelComplete)
        assertEquals(0, vm2.uiState.value.puzzlePiecesEarnedInStage)
        assertEquals(piecesBefore, vm2.preferences.value.puzzlePieceBalance)
        assertEquals(COIN_REWARD_MYSTERY_CLEAR, vm2.uiState.value.coinsEarnedOnWin)
        assertEquals(coinsBefore + COIN_REWARD_MYSTERY_CLEAR, vm2.preferences.value.coinBalance)
    }

    @Test
    fun stageInstance_puzzlePieceDrop_spawnsRareGlowingFluid_awardsOneMax_andBlocksRestartFarm() = runTest {
        assertEquals(0, DEFAULT_PUZZLE_PIECE_BALANCE)
        var nextRoll = 0.05f
        val board = listOf(
            TubeModel(id = 0, segments = listOf(0, 0, 0)),
            TubeModel(id = 1, segments = listOf(0)),
            TubeModel(id = 2, segments = listOf(1, 1, 1, 1)),
            TubeModel(id = 3, segments = listOf(2, 2)),
            TubeModel(id = 4, segments = listOf(2, 2))
        )
        store.saveActiveSession(
            currentLevel = 2,
            theme = StudioThemeId.CLEAN_GLASS,
            tubes = board,
            undoStack = emptyList(),
            extraTubeUsed = false,
            moveCount = 0
        )
        val vm = GameBoardViewModel(
            repository = store,
            soundEngine = soundRecorder,
            pourAnimationDurationMs = 0L,
            computationDispatcher = testDispatcher,
            pieceDropRollProvider = { nextRoll },
            pieceColorRollProvider = { _ -> 0 } // Selects first uncompleted visible color (0)
        )
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.activeGlowingPieceColorId)
        val initialPieces = vm.preferences.value.puzzlePieceBalance

        // Completing a NON-glowing color (2) must NOT award a puzzle piece
        vm.onTubeClick(4)
        vm.onTubeClick(3)
        advanceUntilIdle()
        assertEquals(initialPieces, vm.preferences.value.puzzlePieceBalance)
        assertEquals(0, vm.uiState.value.puzzlePiecesEarnedInStage)
        assertEquals(0, vm.uiState.value.activeGlowingPieceColorId)

        // Completing the GLOWING color (0) awards strictly +1 piece and clears active glow
        vm.onTubeClick(1)
        vm.onTubeClick(0)
        advanceUntilIdle()
        assertEquals(initialPieces + 1, vm.preferences.value.puzzlePieceBalance)
        assertEquals(1, vm.uiState.value.puzzlePiecesEarnedInStage)
        assertNull(vm.uiState.value.activeGlowingPieceColorId)
        assertTrue(vm.uiState.value.puzzlePieceCollectedInStage)
        assertTrue(vm.uiState.value.puzzlePieceBannerText?.contains("+1 Jigsaw Piece") == true)

        // Undo + re-complete does NOT double-drop
        vm.onUndoClick()
        advanceUntilIdle()
        vm.onTubeClick(1)
        vm.onTubeClick(0)
        advanceUntilIdle()
        assertEquals(initialPieces + 1, vm.preferences.value.puzzlePieceBalance)
        assertEquals(1, vm.uiState.value.puzzlePiecesEarnedInStage)

        // Next stage with high roll (0.85f) spawns NO glowing piece, and mid-stage restart cannot re-roll RNG
        nextRoll = 0.85f
        vm.loadLevel(3)
        advanceUntilIdle()
        assertNull(vm.uiState.value.activeGlowingPieceColorId)

        nextRoll = 0.01f
        vm.restartLevel()
        advanceUntilIdle()
        assertNull(vm.uiState.value.activeGlowingPieceColorId)
    }

    @Test
    fun extraTube_spendsCoins_andBlocksWhenInsufficientCoins() = runTest {
        advanceUntilIdle()
        viewModel.loadLevel(3)
        advanceUntilIdle()

        assertEquals(DEFAULT_COIN_BALANCE, viewModel.preferences.value.coinBalance)
        viewModel.onAddExtraTubeClick()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.extraTubeUsed)
        assertEquals(DEFAULT_COIN_BALANCE - EXTRA_TUBE_COIN_COST, viewModel.preferences.value.coinBalance)

        // Drain coins below EXTRA_TUBE_COIN_COST on next stage -> blocked cleanly
        store.setCoinBalanceForTest(25)
        viewModel.loadLevel(4)
        advanceUntilIdle()
        val tubesBefore = viewModel.uiState.value.tubes.size

        viewModel.onAddExtraTubeClick()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.extraTubeUsed)
        assertEquals(tubesBefore, viewModel.uiState.value.tubes.size)
        assertTrue(viewModel.uiState.value.hintFeedback?.contains("Need $EXTRA_TUBE_COIN_COST coins") == true)
    }

    @Test
    fun collectibles_placingAllPiecesCompletesPainting_unlocksNext_andRewardsCoins() = runTest {
        advanceUntilIdle()
        store.setPuzzlePieceBalanceForTest(PAINTING_PIECE_COUNT)
        val coinsBefore = viewModel.preferences.value.coinBalance

        assertTrue(CollectiblePaintings.isPaintingUnlocked("mona_lisa", viewModel.preferences.value.paintingPlacedPieces))
        assertFalse(CollectiblePaintings.isPaintingUnlocked("pearl_earring", viewModel.preferences.value.paintingPlacedPieces))

        repeat(PAINTING_PIECE_COUNT) { idx ->
            viewModel.onPlacePaintingPiece("mona_lisa", idx)
            advanceUntilIdle()
        }

        val prefs = viewModel.preferences.value
        assertEquals(0, prefs.puzzlePieceBalance)
        assertTrue(CollectiblePaintings.isPaintingCompleted(CollectiblePaintings.findById("mona_lisa")!!, prefs.paintingPlacedPieces))
        assertTrue(CollectiblePaintings.isPaintingUnlocked("pearl_earring", prefs.paintingPlacedPieces))
        assertEquals(coinsBefore + COIN_REWARD_PAINTING_COMPLETE, prefs.coinBalance)
        assertTrue(viewModel.collectiblesFeedback.value?.contains("restored") == true)
    }

    private fun viewModelStateOr(vm: GameBoardViewModel) = vm.uiState.value

    private class RecordingSoundFeedback : SoundFeedback {
        val selectCalls = mutableListOf<Pair<Boolean, Boolean>>()
        val pourCalls = mutableListOf<Triple<Float, Boolean, Boolean>>()
        val colorMixCalls = mutableListOf<Pair<Int, Int>>()
        val undoCalls = mutableListOf<Pair<Boolean, Boolean>>()
        val errorCalls = mutableListOf<Pair<Boolean, Boolean>>()
        val victoryCalls = mutableListOf<Pair<Boolean, Boolean>>()

        override fun playSelect(soundEnabled: Boolean, hapticsEnabled: Boolean) {
            selectCalls.add(soundEnabled to hapticsEnabled)
        }

        override fun playPour(fillRatio: Float, soundEnabled: Boolean, hapticsEnabled: Boolean) {
            pourCalls.add(Triple(fillRatio, soundEnabled, hapticsEnabled))
        }

        override fun playColorMix(colorId: Int, units: Int, soundEnabled: Boolean, hapticsEnabled: Boolean) {
            colorMixCalls.add(colorId to units)
        }

        override fun playUndo(soundEnabled: Boolean, hapticsEnabled: Boolean) {
            undoCalls.add(soundEnabled to hapticsEnabled)
        }

        override fun playError(soundEnabled: Boolean, hapticsEnabled: Boolean) {
            errorCalls.add(soundEnabled to hapticsEnabled)
        }

        override fun playLevelComplete(soundEnabled: Boolean, hapticsEnabled: Boolean) {
            victoryCalls.add(soundEnabled to hapticsEnabled)
        }

        fun clear() {
            selectCalls.clear()
            pourCalls.clear()
            colorMixCalls.clear()
            undoCalls.clear()
            errorCalls.clear()
            victoryCalls.clear()
        }
    }

    private class FakeGameProgressStore : GameProgressStore {
        private val progressState = MutableStateFlow<List<LevelProgressEntity>>(emptyList())
        override val allProgressFlow: Flow<List<LevelProgressEntity>> = progressState
        private val dailyEntitiesState = MutableStateFlow<List<DailyChallengeEntity>>(emptyList())
        override val allDailyChallengesFlow: Flow<List<DailyChallengeEntity>> = dailyEntitiesState
        private val tierRecordsState = MutableStateFlow<List<DifficultyRecordEntity>>(emptyList())
        override val allTierRecordsFlow: Flow<List<DifficultyRecordEntity>> = tierRecordsState
        private val prefsState = MutableStateFlow(UserPreferences())
        override val preferencesFlow: Flow<UserPreferences> = prefsState
        private var session: ProgressRepository.ActiveSessionSnapshot? = null
        val dailySnapshots = mutableMapOf<String, ProgressRepository.DailyChallengeSnapshot>()

        override suspend fun loadActiveSession() = session

        override suspend fun saveActiveSession(
            currentLevel: Int,
            theme: StudioThemeId,
            tubes: List<TubeModel>,
            undoStack: List<PourMove>,
            remainingUndos: Int,
            extraTubeUsed: Boolean,
            moveCount: Int,
            initialTubes: List<TubeModel>,
            elapsedTimeMs: Long,
            puzzlePieceColorId: Int?,
            puzzlePieceCollected: Boolean,
            puzzlePieceRolled: Boolean
        ) {
            val resolvedInitial = initialTubes.ifEmpty { session?.initialTubes ?: tubes }
            session = ProgressRepository.ActiveSessionSnapshot(
                currentLevel = currentLevel,
                theme = theme,
                tubes = tubes,
                undoStack = undoStack,
                remainingUndos = remainingUndos,
                extraTubeUsed = extraTubeUsed,
                moveCount = moveCount,
                initialTubes = resolvedInitial,
                elapsedTimeMs = elapsedTimeMs,
                puzzlePieceColorId = puzzlePieceColorId,
                puzzlePieceCollected = puzzlePieceCollected,
                puzzlePieceRolled = puzzlePieceRolled
            )
        }

        override suspend fun markLevelCompleted(
            levelNumber: Int,
            moves: Int,
            elapsedTimeMs: Long
        ): LevelCompletionResult {
            val existing = progressState.value.firstOrNull { it.levelNumber == levelNumber }
            val isFirstClear = existing?.isCompleted != true
            val isNewBestMoves = existing?.bestMoves == null || moves < existing.bestMoves
            val bestMoves = if (existing?.bestMoves == null) moves else minOf(existing.bestMoves, moves)
            val validTime = elapsedTimeMs.takeIf { it > 0L }
            val bestLevelTime = when {
                validTime == null -> existing?.bestTimeMs
                existing?.bestTimeMs == null -> validTime
                else -> minOf(existing.bestTimeMs, validTime)
            }
            val updated = progressState.value.filterNot { it.levelNumber == levelNumber } +
                LevelProgressEntity(levelNumber, true, bestMoves, 1000L, bestLevelTime)
            progressState.value = updated

            var hintsEarned = 0
            if (isFirstClear) {
                val clearedCount = updated.count { it.isCompleted }
                if (clearedCount > 0 && clearedCount % HINT_REWARD_LEVEL_INTERVAL == 0) {
                    prefsState.value = prefsState.value.copy(hintBalance = prefsState.value.hintBalance + 1)
                    hintsEarned = 1
                }
            }
            val coinsEarned = when {
                isFirstClear && PuzzleEngine.isMysteryLevel(levelNumber) -> COIN_REWARD_MYSTERY_CLEAR
                isFirstClear -> COIN_REWARD_STANDARD_CLEAR
                else -> COIN_REWARD_REPLAY
            }
            prefsState.value = prefsState.value.copy(coinBalance = prefsState.value.coinBalance + coinsEarned)

            val (tier, _) = PuzzleEngine.difficultyForLevel(levelNumber)
            val tierResult = recordTierBest(tier, validTime, levelNumber)
            return LevelCompletionResult(
                isNewBestMoves = isNewBestMoves,
                isNewBestTime = tierResult.first,
                bestTierTimeMs = tierResult.second,
                hintsEarned = hintsEarned,
                coinsEarned = coinsEarned
            )
        }

        private fun recordTierBest(
            tier: DifficultyTier,
            validTime: Long?,
            levelNumber: Int
        ): Pair<Boolean, Long?> {
            val existing = tierRecordsState.value.firstOrNull { it.tierOrdinal == tier.ordinal }
            if (validTime == null) return false to existing?.bestTimeMs
            val isNewBest = existing == null || validTime < existing.bestTimeMs
            val best = if (existing == null) validTime else minOf(existing.bestTimeMs, validTime)
            if (isNewBest) {
                tierRecordsState.value = tierRecordsState.value.filterNot { it.tierOrdinal == tier.ordinal } +
                    DifficultyRecordEntity(tier.ordinal, best, levelNumber, 1000L)
            }
            return isNewBest to best
        }

        override suspend fun loadOrCreateDailyChallenge(
            dateKey: String,
            generator: suspend (String) -> DailyChallengeSpec
        ): ProgressRepository.DailyChallengeSnapshot {
            dailySnapshots[dateKey]?.let { return it }
            val spec = generator(dateKey)
            val created = ProgressRepository.DailyChallengeSnapshot(
                dateKey = spec.dateKey,
                tier = spec.tier,
                colorCount = spec.colorCount,
                theme = spec.defaultTheme,
                initialTubes = spec.tubes,
                currentTubes = spec.tubes,
                undoStack = emptyList(),
                remainingUndos = MAX_UNDO_PER_STAGE,
                extraTubeUsed = false,
                moveCount = 0,
                isCompleted = false,
                bestMoves = null,
                elapsedTimeMs = 0L
            )
            dailySnapshots[dateKey] = created
            syncDailyEntitiesFlow()
            return created
        }

        override suspend fun saveDailyChallengeProgress(
            dateKey: String,
            theme: StudioThemeId,
            currentTubes: List<TubeModel>,
            undoStack: List<PourMove>,
            remainingUndos: Int,
            extraTubeUsed: Boolean,
            moveCount: Int,
            elapsedTimeMs: Long,
            puzzlePieceColorId: Int?,
            puzzlePieceCollected: Boolean,
            puzzlePieceRolled: Boolean
        ) {
            val existing = dailySnapshots[dateKey] ?: return
            dailySnapshots[dateKey] = existing.copy(
                theme = theme,
                currentTubes = currentTubes,
                undoStack = undoStack,
                remainingUndos = remainingUndos,
                extraTubeUsed = extraTubeUsed,
                moveCount = moveCount,
                elapsedTimeMs = elapsedTimeMs,
                puzzlePieceColorId = puzzlePieceColorId,
                puzzlePieceCollected = puzzlePieceCollected,
                puzzlePieceRolled = puzzlePieceRolled
            )
            syncDailyEntitiesFlow()
        }

        override suspend fun markDailyChallengeCompleted(
            dateKey: String,
            moves: Int,
            elapsedTimeMs: Long
        ): LevelCompletionResult {
            val existing = dailySnapshots[dateKey] ?: return LevelCompletionResult(false)
            val isFirstClear = !existing.isCompleted
            val isNewBest = existing.bestMoves == null || moves < existing.bestMoves
            val best = if (existing.bestMoves == null) moves else minOf(existing.bestMoves, moves)
            dailySnapshots[dateKey] = existing.copy(
                isCompleted = true,
                bestMoves = best,
                elapsedTimeMs = elapsedTimeMs
            )
            var hintsEarned = 0
            if (isFirstClear) {
                prefsState.value = prefsState.value.copy(
                    hintBalance = prefsState.value.hintBalance + HINT_REWARD_DAILY_CHALLENGE
                )
                hintsEarned = HINT_REWARD_DAILY_CHALLENGE
            }
            val coinsEarned = if (isFirstClear) COIN_REWARD_DAILY_CHALLENGE else COIN_REWARD_REPLAY
            prefsState.value = prefsState.value.copy(
                coinBalance = prefsState.value.coinBalance + coinsEarned
            )
            syncDailyEntitiesFlow()
            val tierResult = recordTierBest(existing.tier, elapsedTimeMs.takeIf { it > 0L }, 0)
            return LevelCompletionResult(
                isNewBestMoves = isNewBest,
                isNewBestTime = tierResult.first,
                bestTierTimeMs = tierResult.second,
                hintsEarned = hintsEarned,
                coinsEarned = coinsEarned
            )
        }

        private fun syncDailyEntitiesFlow() {
            dailyEntitiesState.update {
                dailySnapshots.values.map { s ->
                    DailyChallengeEntity(
                        dateKey = s.dateKey,
                        tierOrdinal = s.tier.ordinal,
                        colorCount = s.colorCount,
                        themeOrdinal = s.theme.ordinal,
                        initialTubesJson = "",
                        currentTubesJson = "",
                        undoStackJson = "",
                        remainingUndos = s.remainingUndos,
                        extraTubeUsed = s.extraTubeUsed,
                        moveCount = s.moveCount,
                        isCompleted = s.isCompleted,
                        bestMoves = s.bestMoves,
                        completedAtMs = if (s.isCompleted) 1000L else null,
                        updatedAtMs = 1000L,
                        elapsedTimeMs = s.elapsedTimeMs
                    )
                }
            }
        }

        override suspend fun exportBackupPayload(): ProgressTransferPayload {
            val prefs = prefsState.value
            return ProgressTransferPayload(
                highestUnlockedLevel = prefs.highestUnlockedLevel,
                completedLevels = progressState.value.associate { it.levelNumber to (it.bestMoves ?: 0) },
                completedDailyMoves = dailySnapshots.filterValues { it.isCompleted }
                    .mapValues { (_, v) -> v.bestMoves ?: v.moveCount },
                bestLevelTimes = progressState.value.mapNotNull { row ->
                    row.bestTimeMs?.let { row.levelNumber to it }
                }.toMap(),
                bestTierTimes = tierRecordsState.value.associate { it.tierOrdinal to it.bestTimeMs },
                soundEnabled = prefs.soundEnabled,
                hapticsEnabled = prefs.hapticsEnabled,
                colorblindEnabled = prefs.colorblindEnabled,
                randomizeThemePerLevel = prefs.randomizeThemePerLevel,
                timerEnabled = prefs.timerEnabled,
                pinnedThemeOrdinal = prefs.pinnedTheme.ordinal,
                hintBalance = prefs.hintBalance,
                lastDailyHintDate = prefs.lastDailyHintDate,
                bonusPuzzlesSolved = prefs.bonusPuzzlesSolved,
                coinBalance = prefs.coinBalance,
                puzzlePieceBalance = prefs.puzzlePieceBalance,
                paintingPlacedPieces = prefs.paintingPlacedPieces,
                exportedAtMs = 1_000L
            )
        }

        override suspend fun importBackupPayload(
            incoming: ProgressTransferPayload,
            importSettings: Boolean
        ): ImportSummary {
            val local = exportBackupPayload()
            val merged = ProgressTransferCodec.mergePayloads(local, incoming)
            val newLevels = (merged.completedLevels.keys - local.completedLevels.keys).size
            val newDaily = (merged.completedDailyMoves.keys - local.completedDailyMoves.keys).size
            progressState.value = merged.completedLevels.map { (lvl, moves) ->
                LevelProgressEntity(lvl, true, moves.takeIf { it > 0 }, merged.exportedAtMs, merged.bestLevelTimes[lvl])
            }
            tierRecordsState.value = merged.bestTierTimes.map { (ord, ms) ->
                DifficultyRecordEntity(ord, ms, 0, merged.exportedAtMs)
            }
            for ((date, moves) in merged.completedDailyMoves) {
                val existing = dailySnapshots[date]
                if (existing == null) {
                    val spec = PuzzleEngine.generateDailyChallenge(date)
                    dailySnapshots[date] = ProgressRepository.DailyChallengeSnapshot(
                        dateKey = date,
                        tier = spec.tier,
                        colorCount = spec.colorCount,
                        theme = spec.defaultTheme,
                        initialTubes = spec.tubes,
                        currentTubes = spec.tubes,
                        undoStack = emptyList(),
                        remainingUndos = MAX_UNDO_PER_STAGE,
                        extraTubeUsed = false,
                        moveCount = moves,
                        isCompleted = true,
                        bestMoves = moves
                    )
                }
            }
            syncDailyEntitiesFlow()
            prefsState.value = prefsState.value.copy(
                highestUnlockedLevel = merged.highestUnlockedLevel,
                coinBalance = merged.coinBalance,
                puzzlePieceBalance = merged.puzzlePieceBalance,
                paintingPlacedPieces = merged.paintingPlacedPieces
            )
            return ImportSummary(newLevels, newDaily, merged.highestUnlockedLevel)
        }

        override suspend fun replaceWithBackupPayload(incoming: ProgressTransferPayload): ImportSummary {
            val json = Json { ignoreUnknownKeys = true }
            progressState.value = incoming.completedLevels.map { (lvl, moves) ->
                LevelProgressEntity(lvl, true, moves.takeIf { it > 0 }, incoming.exportedAtMs, incoming.bestLevelTimes[lvl])
            }
            tierRecordsState.value = incoming.bestTierTimes.map { (ord, ms) ->
                DifficultyRecordEntity(ord, ms, 0, incoming.exportedAtMs)
            }
            dailySnapshots.clear()
            for ((date, moves) in incoming.completedDailyMoves) {
                val spec = PuzzleEngine.generateDailyChallenge(date)
                dailySnapshots[date] = ProgressRepository.DailyChallengeSnapshot(
                    dateKey = date,
                    tier = spec.tier,
                    colorCount = spec.colorCount,
                    theme = spec.defaultTheme,
                    initialTubes = spec.tubes,
                    currentTubes = spec.tubes,
                    undoStack = emptyList(),
                    remainingUndos = MAX_UNDO_PER_STAGE,
                    extraTubeUsed = false,
                    moveCount = moves,
                    isCompleted = true,
                    bestMoves = moves
                )
            }
            syncDailyEntitiesFlow()
            val incomingSession = incoming.activeSession
            session = if (incomingSession != null) {
                val tubes = json.decodeFromString<List<TubeModel>>(incomingSession.tubesJson)
                val initial = if (incomingSession.initialTubesJson.isNotBlank()) {
                    json.decodeFromString<List<TubeModel>>(incomingSession.initialTubesJson)
                } else {
                    tubes
                }
                val undo = json.decodeFromString<List<PourMove>>(incomingSession.undoStackJson)
                val theme = StudioThemeId.entries[incomingSession.themeOrdinal.coerceIn(0, StudioThemeId.entries.lastIndex)]
                ProgressRepository.ActiveSessionSnapshot(
                    currentLevel = incomingSession.currentLevel,
                    theme = theme,
                    tubes = tubes,
                    undoStack = undo,
                    remainingUndos = incomingSession.remainingUndos,
                    extraTubeUsed = incomingSession.extraTubeUsed,
                    moveCount = incomingSession.moveCount,
                    initialTubes = initial,
                    elapsedTimeMs = incomingSession.elapsedTimeMs
                )
            } else {
                null
            }
            prefsState.value = prefsState.value.copy(
                highestUnlockedLevel = incoming.highestUnlockedLevel,
                timerEnabled = incoming.timerEnabled,
                coinBalance = incoming.coinBalance,
                puzzlePieceBalance = incoming.puzzlePieceBalance,
                paintingPlacedPieces = incoming.paintingPlacedPieces
            )
            return ImportSummary(
                newLevelsAdded = incoming.completedLevels.size,
                newDailyAdded = dailySnapshots.size,
                highestUnlockedLevel = incoming.highestUnlockedLevel,
                restoredActiveSession = incomingSession != null
            )
        }

        override suspend fun setSoundEnabled(enabled: Boolean) { prefsState.value = prefsState.value.copy(soundEnabled = enabled) }
        override suspend fun setHapticsEnabled(enabled: Boolean) { prefsState.value = prefsState.value.copy(hapticsEnabled = enabled) }
        override suspend fun setColorblindEnabled(enabled: Boolean) { prefsState.value = prefsState.value.copy(colorblindEnabled = enabled) }
        override suspend fun setRandomizeThemePerLevel(enabled: Boolean) { prefsState.value = prefsState.value.copy(randomizeThemePerLevel = enabled) }
        override suspend fun setTimerEnabled(enabled: Boolean) { prefsState.value = prefsState.value.copy(timerEnabled = enabled) }
        override suspend fun setPinnedTheme(theme: StudioThemeId) { prefsState.value = prefsState.value.copy(pinnedTheme = theme) }

        override suspend fun consumeHint(): Boolean {
            val curr = prefsState.value.hintBalance
            if (curr <= 0) return false
            prefsState.value = prefsState.value.copy(hintBalance = curr - 1)
            return true
        }

        override suspend fun claimDailyFreeHint(dateKey: String, amount: Int): Boolean {
            if (prefsState.value.lastDailyHintDate == dateKey) return false
            prefsState.value = prefsState.value.copy(
                hintBalance = prefsState.value.hintBalance + amount,
                coinBalance = prefsState.value.coinBalance + COIN_REWARD_DAILY_CHECKIN,
                lastDailyHintDate = dateKey
            )
            return true
        }

        override suspend fun rewardMiniBonusPuzzle(amount: Int): Int {
            val updated = prefsState.value.hintBalance + amount
            prefsState.value = prefsState.value.copy(
                hintBalance = updated,
                coinBalance = prefsState.value.coinBalance + COIN_REWARD_MINI_PUZZLE,
                bonusPuzzlesSolved = prefsState.value.bonusPuzzlesSolved + 1
            )
            return updated
        }

        override suspend fun spendCoins(amount: Int): Boolean {
            if (amount <= 0) return true
            val curr = prefsState.value.coinBalance
            if (curr < amount) return false
            prefsState.value = prefsState.value.copy(coinBalance = curr - amount)
            return true
        }

        override suspend fun addCoins(amount: Int) {
            if (amount <= 0) return
            prefsState.value = prefsState.value.copy(coinBalance = prefsState.value.coinBalance + amount)
        }

        override suspend fun addPuzzlePieces(amount: Int) {
            if (amount <= 0) return
            prefsState.value = prefsState.value.copy(
                puzzlePieceBalance = prefsState.value.puzzlePieceBalance + amount
            )
        }

        override suspend fun placePaintingPiece(paintingId: String, pieceIndex: Int): PlacePieceOutcome {
            val spec = CollectiblePaintings.findById(paintingId) ?: return PlacePieceOutcome(false)
            val curr = prefsState.value
            if (!CollectiblePaintings.isPaintingUnlocked(paintingId, curr.paintingPlacedPieces)) {
                return PlacePieceOutcome(false)
            }
            if (curr.puzzlePieceBalance <= 0 || pieceIndex !in 0 until spec.pieceCount) {
                return PlacePieceOutcome(false)
            }
            val currentList = curr.paintingPlacedPieces[paintingId].orEmpty()
            if (pieceIndex in currentList) return PlacePieceOutcome(false)
            val wasDone = currentList.distinct().size >= spec.pieceCount
            val updatedList = (currentList + pieceIndex).distinct().sorted()
            val nowDone = !wasDone && updatedList.size >= spec.pieceCount
            val coinsRewarded = if (nowDone) COIN_REWARD_PAINTING_COMPLETE else 0
            prefsState.value = curr.copy(
                puzzlePieceBalance = curr.puzzlePieceBalance - 1,
                coinBalance = curr.coinBalance + coinsRewarded,
                paintingPlacedPieces = curr.paintingPlacedPieces + (paintingId to updatedList)
            )
            return PlacePieceOutcome(
                placed = true,
                completedPainting = nowDone,
                coinsRewarded = coinsRewarded
            )
        }

        fun setHintBalanceForTest(balance: Int) {
            prefsState.value = prefsState.value.copy(hintBalance = balance)
        }

        fun setCoinBalanceForTest(balance: Int) {
            prefsState.value = prefsState.value.copy(coinBalance = balance)
        }

        fun setPuzzlePieceBalanceForTest(balance: Int) {
            prefsState.value = prefsState.value.copy(puzzlePieceBalance = balance)
        }

        fun seedDailyForTest(dateKey: String, tubes: List<TubeModel>) {
            dailySnapshots[dateKey] = ProgressRepository.DailyChallengeSnapshot(
                dateKey = dateKey,
                tier = DifficultyTier.TRICKSTER,
                colorCount = 7,
                theme = StudioThemeId.CLEAN_GLASS,
                initialTubes = tubes,
                currentTubes = tubes,
                undoStack = emptyList(),
                remainingUndos = MAX_UNDO_PER_STAGE,
                extraTubeUsed = false,
                moveCount = 0,
                isCompleted = false,
                bestMoves = null,
                elapsedTimeMs = 0L
            )
            syncDailyEntitiesFlow()
        }
    }
}
