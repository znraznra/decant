package com.example

import com.example.data.transfer.ProgressTransferCodec
import com.example.domain.BackupActiveSession
import com.example.domain.BackupDailyChallenge
import com.example.domain.CollectiblePaintings
import com.example.domain.DifficultyTier
import com.example.domain.HintSearchResult
import com.example.domain.PAINTING_PIECE_COUNT
import com.example.domain.ProgressTransferPayload
import com.example.domain.PuzzleEngine
import com.example.domain.TUBE_CAPACITY
import com.example.domain.TubeModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleEngineTest {

    @Test
    fun levelGeneration_isDeterministicAndSolvableAcrossTiers() {
        val sampleLevels = listOf(1, 2, 5, 10, 20, 40, 75, 120, 160)
        for (level in sampleLevels) {
            val spec1 = PuzzleEngine.generateLevel(level)
            val spec2 = PuzzleEngine.generateLevel(level)

            assertEquals("Level $level must be deterministic", spec1.tubes, spec2.tubes)
            assertTrue("Level $level must have valid moves", PuzzleEngine.hasAnyValidMoves(spec1.tubes))
            assertFalse("Level $level must not start already solved", PuzzleEngine.isLevelSolved(spec1.tubes))

            // Verify color conservation: every color appears exactly TUBE_CAPACITY times
            val counts = spec1.tubes.flatMap { it.segments }.groupingBy { it }.eachCount()
            assertEquals(spec1.colorCount, counts.size)
            counts.values.forEach { count ->
                assertEquals("Each color must have 4 units on level $level", TUBE_CAPACITY, count)
            }
        }
    }

    @Test
    fun difficultyScaling_increasesAcrossBands() {
        val (tier1, colors1) = PuzzleEngine.difficultyForLevel(1)
        val (tier10, colors10) = PuzzleEngine.difficultyForLevel(10)
        val (tier50, colors50) = PuzzleEngine.difficultyForLevel(50)
        val (tier140, colors140) = PuzzleEngine.difficultyForLevel(140)

        assertEquals(DifficultyTier.WARMUP, tier1)
        assertEquals(DifficultyTier.CLASSIC, tier10)
        assertEquals(DifficultyTier.MASTER, tier50)
        assertEquals(DifficultyTier.ABYSSAL, tier140)

        assertTrue(colors1 < colors10)
        assertTrue(colors10 < colors50)
        assertTrue(colors50 < colors140)
    }

    @Test
    fun pourAndUndo_roundTripsExactBoardState() {
        val spec = PuzzleEngine.generateLevel(3)
        val tubes = spec.tubes

        // Find any valid pour
        var movePair: Pair<Int, Int>? = null
        outer@ for (i in tubes.indices) {
            for (j in tubes.indices) {
                if (i != j && PuzzleEngine.canPour(tubes[i], tubes[j])) {
                    movePair = i to j
                    break@outer
                }
            }
        }
        assertNotNull(movePair)
        val (fromIdx, toIdx) = movePair!!

        val outcome = PuzzleEngine.computePour(tubes, fromIdx, toIdx)
        assertNotNull(outcome)
        val restored = PuzzleEngine.applyReverseMove(outcome!!.updatedTubes, outcome.move)
        assertEquals(tubes, restored)
    }

    @Test
    fun dailyChallenge_isDeterministicForSameDate_andSolvableAcrossDates() {
        val dates = listOf("2026-11-26", "2026-11-27", "2026-12-01", "2027-01-01")
        val firstRunTubes = mutableListOf<List<com.example.domain.TubeModel>>()

        for (date in dates) {
            val dailyA = PuzzleEngine.generateDailyChallenge(date)
            val dailyB = PuzzleEngine.generateDailyChallenge(date)

            assertEquals("Daily puzzle must match for all users on $date", dailyA.tubes, dailyB.tubes)
            assertEquals(dailyA.colorCount, dailyB.colorCount)
            assertEquals(dailyA.tier, dailyB.tier)
            assertEquals(dailyA.defaultTheme, dailyB.defaultTheme)
            assertTrue("Daily $date must be solvable", PuzzleEngine.isSolvable(dailyA.tubes))
            assertFalse("Daily $date must not start solved", PuzzleEngine.isLevelSolved(dailyA.tubes))

            val counts = dailyA.tubes.flatMap { it.segments }.groupingBy { it }.eachCount()
            assertEquals(dailyA.colorCount, counts.size)
            counts.values.forEach { count ->
                assertEquals(TUBE_CAPACITY, count)
            }
            firstRunTubes.add(dailyA.tubes)
        }

        // Consecutive days must generate distinct puzzles
        assertFalse(firstRunTubes[0] == firstRunTubes[1])
    }

    @Test
    fun dailyStreak_countsConsecutiveDaysCorrectly() {
        val completed = setOf("2026-11-24", "2026-11-25", "2026-11-26")
        assertEquals(3, PuzzleEngine.computeDailyStreak(completed, "2026-11-26"))
        assertEquals(3, PuzzleEngine.computeDailyStreak(completed, "2026-11-27"))
        assertEquals(0, PuzzleEngine.computeDailyStreak(completed, "2026-11-28"))

        val yearBoundary = setOf("2026-12-30", "2026-12-31", "2027-01-01")
        assertEquals(3, PuzzleEngine.computeDailyStreak(yearBoundary, "2027-01-01"))
    }

    @Test
    fun progressTransferCodec_roundTripsAndMergesSafely() {
        val local = ProgressTransferPayload(
            highestUnlockedLevel = 4,
            completedLevels = mapOf(1 to 8, 2 to 14),
            completedDailyMoves = mapOf("2026-11-25" to 22),
            hintBalance = 5,
            lastDailyHintDate = "2026-11-25",
            bonusPuzzlesSolved = 2,
            exportedAtMs = 1_000L
        )
        val incoming = ProgressTransferPayload(
            highestUnlockedLevel = 9,
            completedLevels = mapOf(2 to 11, 8 to 19),
            completedDailyMoves = mapOf("2026-11-25" to 18, "2026-11-26" to 24),
            hintBalance = 7,
            lastDailyHintDate = "2026-11-26",
            bonusPuzzlesSolved = 4,
            activeSession = BackupActiveSession(
                currentLevel = 9,
                themeOrdinal = 1,
                tubesJson = """[{"id":0,"segments":[0,1],"isExtraTube":false}]""",
                initialTubesJson = """[{"id":0,"segments":[0,1],"isExtraTube":false}]""",
                undoStackJson = "[]",
                remainingUndos = 4,
                extraTubeUsed = false,
                moveCount = 3
            ),
            dailyChallenges = listOf(
                BackupDailyChallenge(
                    dateKey = "2026-11-26",
                    tierOrdinal = 2,
                    colorCount = 7,
                    themeOrdinal = 0,
                    initialTubesJson = """[{"id":0,"segments":[0],"isExtraTube":false}]""",
                    currentTubesJson = """[{"id":0,"segments":[0],"isExtraTube":false}]""",
                    undoStackJson = "[]",
                    isCompleted = true,
                    bestMoves = 24
                )
            ),
            exportedAtMs = 2_000L
        )

        val encoded = ProgressTransferCodec.encodeToJsonString(incoming)
        val decoded = ProgressTransferCodec.decodeFromJsonString(encoded).getOrThrow()
        assertEquals(incoming.highestUnlockedLevel, decoded.highestUnlockedLevel)
        assertEquals(incoming.completedLevels, decoded.completedLevels)
        assertEquals(incoming.completedDailyMoves, decoded.completedDailyMoves)
        assertEquals(7, decoded.hintBalance)
        assertEquals("2026-11-26", decoded.lastDailyHintDate)
        assertEquals(4, decoded.bonusPuzzlesSolved)
        assertEquals(9, decoded.activeSession?.currentLevel)
        assertEquals(4, decoded.activeSession?.remainingUndos)
        assertEquals(1, decoded.dailyChallenges.size)
        assertEquals("2026-11-26", decoded.dailyChallenges.first().dateKey)

        val merged = ProgressTransferCodec.mergePayloads(local, decoded)
        assertEquals(9, merged.highestUnlockedLevel)
        assertEquals(mapOf(1 to 8, 2 to 11, 8 to 19), merged.completedLevels)
        assertEquals(mapOf("2026-11-25" to 18, "2026-11-26" to 24), merged.completedDailyMoves)
        assertEquals(7, merged.hintBalance)
        assertEquals("2026-11-26", merged.lastDailyHintDate)
        assertEquals(4, merged.bonusPuzzlesSolved)
        assertEquals(2_000L, merged.exportedAtMs)

        val rejected = ProgressTransferCodec.decodeFromJsonString("""{"appId":"other","schemaVersion":1}""")
        assertTrue(rejected.isFailure)
    }

    @Test
    fun tutorialMove_suggestsValidFirstPourOnLevel1() {
        val level1 = PuzzleEngine.generateLevel(1)
        val firstStep = PuzzleEngine.findTutorialMove(level1.tubes, selectedIndex = null)
        assertNotNull(firstStep)
        val (src, dst) = firstStep!!
        assertTrue(PuzzleEngine.canPour(level1.tubes[src], level1.tubes[dst]))

        val targetStep = PuzzleEngine.findTutorialMove(level1.tubes, selectedIndex = src)
        assertNotNull(targetStep)
        assertEquals(src, targetStep!!.first)
        assertTrue(PuzzleEngine.canPour(level1.tubes[targetStep.first], level1.tubes[targetStep.second]))
    }

    @Test
    fun findHintMove_findsValidWinningMoveAcrossTiers_andDetectsDeadEnd() {
        for (level in listOf(1, 10, 40)) {
            val spec = PuzzleEngine.generateLevel(level)
            val result = PuzzleEngine.findHintMove(spec.tubes)
            assertTrue("Expected SuggestedMove on level $level, got $result", result is HintSearchResult.SuggestedMove)
            val move = result as HintSearchResult.SuggestedMove
            assertTrue(PuzzleEngine.canPour(spec.tubes[move.fromIndex], spec.tubes[move.toIndex]))
        }

        // Unsolvable dead-end board that still has 1 legal pour (0 -> 1) before locking up
        val deadEndTubes = listOf(
            TubeModel(id = 0, segments = listOf(0, 1, 0, 1)),
            TubeModel(id = 1, segments = listOf(1, 0, 1))
        )
        assertTrue(PuzzleEngine.hasAnyValidMoves(deadEndTubes))
        assertEquals(HintSearchResult.DeadEnd, PuzzleEngine.findHintMove(deadEndTubes))
    }

    @Test
    fun generateMiniBonusPuzzle_createsSolvableThreeColorBoard() {
        val mini = PuzzleEngine.generateMiniBonusPuzzle(puzzleIndex = 2)
        assertEquals(5, mini.size)
        assertFalse(PuzzleEngine.isLevelSolved(mini))
        assertTrue(PuzzleEngine.hasAnyValidMoves(mini))
        assertTrue(PuzzleEngine.isSolvable(mini))
    }

    @Test
    fun mysteryLevel_everyTenthLevel_setsHiddenCountAndReversesOnUndo() {
        assertFalse(PuzzleEngine.isMysteryLevel(9))
        assertTrue(PuzzleEngine.isMysteryLevel(10))
        assertTrue(PuzzleEngine.isMysteryLevel(20))

        val spec10 = PuzzleEngine.generateLevel(10)
        assertTrue(spec10.isMysteryStage)
        assertTrue(spec10.tubes.filter { !it.isEmpty }.all { it.effectiveHiddenCount == TUBE_CAPACITY - 1 })
        assertTrue(spec10.tubes.filter { it.isEmpty }.all { it.hiddenCount == 0 })

        // Verify pouring uncovers hidden segments cleanly and undo restores them
        val src = spec10.tubes.indexOfFirst { !it.isEmpty }
        val dst = spec10.tubes.indexOfLast { it.isEmpty }
        val outcome = PuzzleEngine.computePour(spec10.tubes, src, dst)
        assertNotNull(outcome)
        assertTrue(outcome!!.updatedTubes[src].effectiveHiddenCount < spec10.tubes[src].effectiveHiddenCount)

        val restored = PuzzleEngine.applyReverseMove(outcome.updatedTubes, outcome.move)
        assertEquals(spec10.tubes, restored)
    }

    @Test
    fun collectiblePaintings_unlockSequenceAndCompletionWorkCorrectly() {
        assertEquals(50, CollectiblePaintings.allPaintings.size)
        assertEquals(50, CollectiblePaintings.allPaintings.map { it.id }.distinct().size)
        CollectiblePaintings.allPaintings.forEach { spec ->
            assertEquals("Piece count for ${spec.id}", PAINTING_PIECE_COUNT, spec.pieceCount)
            assertTrue("Positive aspectRatio for ${spec.id}", spec.aspectRatio > 0f)
        }
        assertTrue(CollectiblePaintings.isPaintingUnlocked("mona_lisa", emptyMap()))
        assertTrue(CollectiblePaintings.isPaintingUnlocked("water_lilies", emptyMap()))
        assertTrue(CollectiblePaintings.isPaintingUnlocked("great_wave", emptyMap()))
        assertFalse(CollectiblePaintings.isPaintingUnlocked("pearl_earring", emptyMap()))

        val completedMona = mapOf("mona_lisa" to (0 until PAINTING_PIECE_COUNT).toList())
        assertTrue(
            CollectiblePaintings.isPaintingCompleted(
                CollectiblePaintings.findById("mona_lisa")!!,
                completedMona
            )
        )
        assertTrue(CollectiblePaintings.isPaintingUnlocked("pearl_earring", completedMona))
        assertEquals(1, CollectiblePaintings.completedPaintingCount(completedMona))
    }

    @Test
    fun progressTransferCodec_v4_roundTripsAndMergesCoinsAndPaintings() {
        val local = ProgressTransferPayload(
            highestUnlockedLevel = 4,
            coinBalance = 120,
            puzzlePieceBalance = 3,
            paintingPlacedPieces = mapOf("mona_lisa" to listOf(0, 1, 2)),
            exportedAtMs = 1_000L
        )
        val incoming = ProgressTransferPayload(
            highestUnlockedLevel = 10,
            coinBalance = 240,
            puzzlePieceBalance = 5,
            paintingPlacedPieces = mapOf("mona_lisa" to listOf(2, 3, 4), "great_wave" to listOf(0)),
            exportedAtMs = 2_000L
        )

        val encoded = ProgressTransferCodec.encodeToJsonString(incoming)
        val decoded = ProgressTransferCodec.decodeFromJsonString(encoded).getOrThrow()
        assertEquals(240, decoded.coinBalance)
        assertEquals(5, decoded.puzzlePieceBalance)
        assertEquals(listOf(2, 3, 4), decoded.paintingPlacedPieces["mona_lisa"])

        val merged = ProgressTransferCodec.mergePayloads(local, decoded)
        assertEquals(240, merged.coinBalance)
        assertEquals(5, merged.puzzlePieceBalance)
        assertEquals(listOf(0, 1, 2, 3, 4), merged.paintingPlacedPieces["mona_lisa"])
        assertEquals(listOf(0), merged.paintingPlacedPieces["great_wave"])
    }
}
