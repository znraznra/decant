package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.COIN_REWARD_DAILY_CHECKIN
import com.example.domain.COIN_REWARD_MINI_PUZZLE
import com.example.domain.COIN_REWARD_PAINTING_COMPLETE
import com.example.domain.CollectiblePaintings
import com.example.domain.DEFAULT_COIN_BALANCE
import com.example.domain.DEFAULT_HINT_BALANCE
import com.example.domain.DEFAULT_PUZZLE_PIECE_BALANCE
import com.example.domain.HINT_REWARD_DAILY_CHECKIN
import com.example.domain.HINT_REWARD_MINI_PUZZLE
import com.example.domain.PlacePieceOutcome
import com.example.domain.StudioThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chromaflow_prefs")

data class UserPreferences(
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val colorblindEnabled: Boolean = false,
    val randomizeThemePerLevel: Boolean = true,
    val timerEnabled: Boolean = true,
    val pinnedTheme: StudioThemeId = StudioThemeId.CLEAN_GLASS,
    val highestUnlockedLevel: Int = 1,
    val hintBalance: Int = DEFAULT_HINT_BALANCE,
    val lastDailyHintDate: String = "",
    val bonusPuzzlesSolved: Int = 0,
    val coinBalance: Int = DEFAULT_COIN_BALANCE,
    val puzzlePieceBalance: Int = DEFAULT_PUZZLE_PIECE_BALANCE,
    val paintingPlacedPieces: Map<String, List<Int>> = emptyMap()
)

class UserPreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val COLORBLIND_ENABLED = booleanPreferencesKey("colorblind_enabled")
        val RANDOMIZE_THEME = booleanPreferencesKey("randomize_theme_per_level")
        val TIMER_ENABLED = booleanPreferencesKey("timer_enabled")
        val PINNED_THEME_ORDINAL = intPreferencesKey("pinned_theme_ordinal")
        val HIGHEST_UNLOCKED_LEVEL = intPreferencesKey("highest_unlocked_level")
        val HINT_BALANCE = intPreferencesKey("hint_balance")
        val LAST_DAILY_HINT_DATE = stringPreferencesKey("last_daily_hint_date")
        val BONUS_PUZZLES_SOLVED = intPreferencesKey("bonus_puzzles_solved")
        val COIN_BALANCE = intPreferencesKey("coin_balance")
        val PUZZLE_PIECE_BALANCE = intPreferencesKey("puzzle_piece_balance")
        val PAINTING_PLACED_JSON = stringPreferencesKey("painting_placed_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeOrdinal = (prefs[Keys.PINNED_THEME_ORDINAL] ?: 0)
            .coerceIn(0, StudioThemeId.entries.lastIndex)
        val rawPaintings = prefs[Keys.PAINTING_PLACED_JSON].orEmpty()
        val parsedPaintings = if (rawPaintings.isBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, List<Int>>>(rawPaintings) }
                .getOrDefault(emptyMap())
        }
        UserPreferences(
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            colorblindEnabled = prefs[Keys.COLORBLIND_ENABLED] ?: false,
            randomizeThemePerLevel = prefs[Keys.RANDOMIZE_THEME] ?: true,
            timerEnabled = prefs[Keys.TIMER_ENABLED] ?: true,
            pinnedTheme = StudioThemeId.entries[themeOrdinal],
            highestUnlockedLevel = (prefs[Keys.HIGHEST_UNLOCKED_LEVEL] ?: 1).coerceAtLeast(1),
            hintBalance = (prefs[Keys.HINT_BALANCE] ?: DEFAULT_HINT_BALANCE).coerceAtLeast(0),
            lastDailyHintDate = prefs[Keys.LAST_DAILY_HINT_DATE] ?: "",
            bonusPuzzlesSolved = (prefs[Keys.BONUS_PUZZLES_SOLVED] ?: 0).coerceAtLeast(0),
            coinBalance = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0),
            puzzlePieceBalance = (prefs[Keys.PUZZLE_PIECE_BALANCE] ?: DEFAULT_PUZZLE_PIECE_BALANCE).coerceAtLeast(0),
            paintingPlacedPieces = parsedPaintings
        )
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setColorblindEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COLORBLIND_ENABLED] = enabled }
    }

    suspend fun setRandomizeThemePerLevel(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RANDOMIZE_THEME] = enabled }
    }

    suspend fun setTimerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TIMER_ENABLED] = enabled }
    }

    suspend fun setPinnedTheme(theme: StudioThemeId) {
        context.dataStore.edit { it[Keys.PINNED_THEME_ORDINAL] = theme.ordinal }
    }

    suspend fun setHighestUnlockedLevel(level: Int) {
        context.dataStore.edit {
            val current = it[Keys.HIGHEST_UNLOCKED_LEVEL] ?: 1
            if (level > current) {
                it[Keys.HIGHEST_UNLOCKED_LEVEL] = level
            }
        }
    }

    suspend fun replaceHighestUnlockedLevel(level: Int) {
        context.dataStore.edit {
            it[Keys.HIGHEST_UNLOCKED_LEVEL] = level.coerceAtLeast(1)
        }
    }

    suspend fun consumeHint(): Boolean {
        var consumed = false
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.HINT_BALANCE] ?: DEFAULT_HINT_BALANCE).coerceAtLeast(0)
            if (current > 0) {
                prefs[Keys.HINT_BALANCE] = current - 1
                consumed = true
            }
        }
        return consumed
    }

    suspend fun addHints(amount: Int) {
        if (amount <= 0) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.HINT_BALANCE] ?: DEFAULT_HINT_BALANCE).coerceAtLeast(0)
            prefs[Keys.HINT_BALANCE] = current + amount
        }
    }

    suspend fun claimDailyFreeHint(dateKey: String, amount: Int = HINT_REWARD_DAILY_CHECKIN): Boolean {
        var claimed = false
        context.dataStore.edit { prefs ->
            val lastDate = prefs[Keys.LAST_DAILY_HINT_DATE] ?: ""
            if (lastDate != dateKey && dateKey.isNotBlank()) {
                val current = (prefs[Keys.HINT_BALANCE] ?: DEFAULT_HINT_BALANCE).coerceAtLeast(0)
                val currentCoins = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0)
                prefs[Keys.HINT_BALANCE] = current + amount.coerceAtLeast(1)
                prefs[Keys.COIN_BALANCE] = currentCoins + COIN_REWARD_DAILY_CHECKIN
                prefs[Keys.LAST_DAILY_HINT_DATE] = dateKey
                claimed = true
            }
        }
        return claimed
    }

    suspend fun rewardMiniBonusPuzzle(amount: Int = HINT_REWARD_MINI_PUZZLE): Int {
        var newBalance = DEFAULT_HINT_BALANCE
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.HINT_BALANCE] ?: DEFAULT_HINT_BALANCE).coerceAtLeast(0)
            val currentCoins = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0)
            val solved = (prefs[Keys.BONUS_PUZZLES_SOLVED] ?: 0).coerceAtLeast(0)
            newBalance = current + amount.coerceAtLeast(1)
            prefs[Keys.HINT_BALANCE] = newBalance
            prefs[Keys.COIN_BALANCE] = currentCoins + COIN_REWARD_MINI_PUZZLE
            prefs[Keys.BONUS_PUZZLES_SOLVED] = solved + 1
        }
        return newBalance
    }

    suspend fun spendCoins(amount: Int): Boolean {
        if (amount <= 0) return true
        var spent = false
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0)
            if (current >= amount) {
                prefs[Keys.COIN_BALANCE] = current - amount
                spent = true
            }
        }
        return spent
    }

    suspend fun addCoins(amount: Int) {
        if (amount <= 0) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0)
            prefs[Keys.COIN_BALANCE] = current + amount
        }
    }

    suspend fun addPuzzlePieces(amount: Int) {
        if (amount <= 0) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.PUZZLE_PIECE_BALANCE] ?: DEFAULT_PUZZLE_PIECE_BALANCE).coerceAtLeast(0)
            prefs[Keys.PUZZLE_PIECE_BALANCE] = current + amount
        }
    }

    suspend fun placePaintingPiece(
        paintingId: String,
        pieceIndex: Int
    ): PlacePieceOutcome {
        val spec = CollectiblePaintings.findById(paintingId) ?: return PlacePieceOutcome(placed = false)
        if (pieceIndex !in 0 until spec.pieceCount) return PlacePieceOutcome(placed = false)

        var outcome = PlacePieceOutcome(placed = false)
        context.dataStore.edit { prefs ->
            val pieceBal = (prefs[Keys.PUZZLE_PIECE_BALANCE] ?: DEFAULT_PUZZLE_PIECE_BALANCE).coerceAtLeast(0)
            if (pieceBal <= 0) return@edit

            val raw = prefs[Keys.PAINTING_PLACED_JSON].orEmpty()
            val currentMap = if (raw.isBlank()) {
                emptyMap()
            } else {
                runCatching { json.decodeFromString<Map<String, List<Int>>>(raw) }.getOrDefault(emptyMap())
            }
            if (!CollectiblePaintings.isPaintingUnlocked(paintingId, currentMap)) return@edit

            val existingSet = currentMap[paintingId].orEmpty().toMutableSet()
            if (pieceIndex in existingSet) return@edit
            val wasCompleted = existingSet.size >= spec.pieceCount
            existingSet.add(pieceIndex)

            val updatedMap = currentMap.toMutableMap().apply {
                this[paintingId] = existingSet.sorted()
            }
            prefs[Keys.PUZZLE_PIECE_BALANCE] = pieceBal - 1
            prefs[Keys.PAINTING_PLACED_JSON] = json.encodeToString(updatedMap)

            val completedNow = !wasCompleted && existingSet.size >= spec.pieceCount
            var coinReward = 0
            if (completedNow) {
                coinReward = COIN_REWARD_PAINTING_COMPLETE
                val currentCoins = (prefs[Keys.COIN_BALANCE] ?: DEFAULT_COIN_BALANCE).coerceAtLeast(0)
                prefs[Keys.COIN_BALANCE] = currentCoins + coinReward
            }
            outcome = PlacePieceOutcome(
                placed = true,
                completedPainting = completedNow,
                coinsRewarded = coinReward
            )
        }
        return outcome
    }

    suspend fun replaceHintState(
        hintBalance: Int,
        lastDailyHintDate: String,
        bonusPuzzlesSolved: Int
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HINT_BALANCE] = hintBalance.coerceAtLeast(0)
            prefs[Keys.LAST_DAILY_HINT_DATE] = lastDailyHintDate
            prefs[Keys.BONUS_PUZZLES_SOLVED] = bonusPuzzlesSolved.coerceAtLeast(0)
        }
    }

    suspend fun replaceCollectibleState(
        coinBalance: Int,
        puzzlePieceBalance: Int,
        paintingPlacedPieces: Map<String, List<Int>>
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COIN_BALANCE] = coinBalance.coerceAtLeast(0)
            prefs[Keys.PUZZLE_PIECE_BALANCE] = puzzlePieceBalance.coerceAtLeast(0)
            prefs[Keys.PAINTING_PLACED_JSON] = json.encodeToString(paintingPlacedPieces)
        }
    }
}
