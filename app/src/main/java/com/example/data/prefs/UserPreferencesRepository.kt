package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.DEFAULT_HINT_BALANCE
import com.example.domain.HINT_REWARD_DAILY_CHECKIN
import com.example.domain.HINT_REWARD_MINI_PUZZLE
import com.example.domain.StudioThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    val bonusPuzzlesSolved: Int = 0
)

class UserPreferencesRepository(private val context: Context) {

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
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeOrdinal = (prefs[Keys.PINNED_THEME_ORDINAL] ?: 0)
            .coerceIn(0, StudioThemeId.entries.lastIndex)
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
            bonusPuzzlesSolved = (prefs[Keys.BONUS_PUZZLES_SOLVED] ?: 0).coerceAtLeast(0)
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
                prefs[Keys.HINT_BALANCE] = current + amount.coerceAtLeast(1)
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
            val solved = (prefs[Keys.BONUS_PUZZLES_SOLVED] ?: 0).coerceAtLeast(0)
            newBalance = current + amount.coerceAtLeast(1)
            prefs[Keys.HINT_BALANCE] = newBalance
            prefs[Keys.BONUS_PUZZLES_SOLVED] = solved + 1
        }
        return newBalance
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
}
