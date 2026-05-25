package com.waterok.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("waterok")

data class DrinkEntry(val timestamp: Long, val skipped: Boolean)

object Prefs {
    private val INTERVAL_MS = longPreferencesKey("interval_ms")
    private val LAST_DRINK_AT = longPreferencesKey("last_drink_at")
    private val ENABLED = booleanPreferencesKey("enabled")
    private val HISTORY = stringPreferencesKey("history")
    private val SLEEP_ENABLED = booleanPreferencesKey("sleep_enabled")
    private val SLEEP_START_MIN = intPreferencesKey("sleep_start_min")
    private val SLEEP_END_MIN = intPreferencesKey("sleep_end_min")

    // Preset intervals offered in the UI (minutes).
    val INTERVAL_PRESETS_MIN = listOf(15, 30, 60, 90, 120, 150, 180)
    const val DEFAULT_INTERVAL_MS: Long = 60 * 60 * 1000L  // 1 h
    private const val MAX_HISTORY = 200

    // Defaults: 23:00 → 06:30
    const val DEFAULT_SLEEP_START_MIN = 23 * 60
    const val DEFAULT_SLEEP_END_MIN = 6 * 60 + 30

    fun intervalMs(ctx: Context): Flow<Long> =
        ctx.dataStore.data.map { it[INTERVAL_MS] ?: DEFAULT_INTERVAL_MS }

    fun lastDrinkAt(ctx: Context): Flow<Long> =
        ctx.dataStore.data.map { it[LAST_DRINK_AT] ?: 0L }

    fun enabled(ctx: Context): Flow<Boolean> =
        ctx.dataStore.data.map { it[ENABLED] ?: false }

    fun history(ctx: Context): Flow<List<DrinkEntry>> =
        ctx.dataStore.data.map { decode(it[HISTORY]) }

    fun sleepEnabled(ctx: Context): Flow<Boolean> =
        ctx.dataStore.data.map { it[SLEEP_ENABLED] ?: false }

    fun sleepStartMin(ctx: Context): Flow<Int> =
        ctx.dataStore.data.map { it[SLEEP_START_MIN] ?: DEFAULT_SLEEP_START_MIN }

    fun sleepEndMin(ctx: Context): Flow<Int> =
        ctx.dataStore.data.map { it[SLEEP_END_MIN] ?: DEFAULT_SLEEP_END_MIN }

    suspend fun setInterval(ctx: Context, ms: Long) {
        ctx.dataStore.edit { it[INTERVAL_MS] = ms }
    }

    suspend fun setSleepEnabled(ctx: Context, value: Boolean) {
        ctx.dataStore.edit { it[SLEEP_ENABLED] = value }
    }

    suspend fun setSleepStart(ctx: Context, minutesOfDay: Int) {
        ctx.dataStore.edit { it[SLEEP_START_MIN] = minutesOfDay.coerceIn(0, 24 * 60 - 1) }
    }

    suspend fun setSleepEnd(ctx: Context, minutesOfDay: Int) {
        ctx.dataStore.edit { it[SLEEP_END_MIN] = minutesOfDay.coerceIn(0, 24 * 60 - 1) }
    }

    suspend fun setEnabled(ctx: Context, value: Boolean) {
        ctx.dataStore.edit { it[ENABLED] = value }
    }

    suspend fun resetTimer(ctx: Context, at: Long = System.currentTimeMillis()) {
        ctx.dataStore.edit { it[LAST_DRINK_AT] = at }
    }

    suspend fun recordDrink(ctx: Context, skipped: Boolean, at: Long = System.currentTimeMillis()) {
        ctx.dataStore.edit { prefs ->
            prefs[LAST_DRINK_AT] = at
            val current = decode(prefs[HISTORY]).toMutableList()
            current.add(0, DrinkEntry(at, skipped))
            if (current.size > MAX_HISTORY) current.subList(MAX_HISTORY, current.size).clear()
            prefs[HISTORY] = encode(current)
        }
    }

    suspend fun clearHistory(ctx: Context) {
        ctx.dataStore.edit { it.remove(HISTORY) }
    }

    private fun encode(list: List<DrinkEntry>): String =
        list.joinToString(";") { "${it.timestamp}:${if (it.skipped) 1 else 0}" }

    private fun decode(raw: String?): List<DrinkEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            val ts = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val skipped = parts.getOrNull(1) == "1"
            DrinkEntry(ts, skipped)
        }
    }
}
