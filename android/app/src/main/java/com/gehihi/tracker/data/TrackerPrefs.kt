package com.gehihi.tracker.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TrackerPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun loadConfig(): TrackerConfig {
        val openRouterOn = prefs.getBoolean(KEY_OPENROUTER_ENABLED, false)
        return TrackerConfig(
            workerUrl = prefs.getString(KEY_WORKER_URL, "") ?: "",
            readToken = prefs.getString(KEY_READ_TOKEN, "") ?: "",
            openRouterEnabled = openRouterOn,
            openRouterDirectKey = prefs.getString(KEY_OPENROUTER_DIRECT_KEY, "") ?: "",
            syncIntervalMinutes = prefs.getInt(KEY_SYNC_INTERVAL_MIN, 5).coerceIn(5, 60),
            appearance = WidgetAppearance(
                bgMode = WidgetBgMode.fromKey(prefs.getString(KEY_BG_MODE, WidgetBgMode.MATCH_DARK_MODE.key)),
                transparencyPct = prefs.getInt(KEY_TRANSPARENCY_PCT, 55).coerceIn(0, 100),
                openRouterEnabled = openRouterOn,
            ),
        )
    }

    fun saveConfig(config: TrackerConfig) {
        prefs.edit()
            .putString(KEY_WORKER_URL, config.workerUrl.trim().trimEnd('/'))
            .putString(KEY_READ_TOKEN, config.readToken.trim())
            .putBoolean(KEY_OPENROUTER_ENABLED, config.openRouterEnabled)
            .putString(KEY_OPENROUTER_DIRECT_KEY, config.openRouterDirectKey.trim())
            .putInt(KEY_SYNC_INTERVAL_MIN, config.syncIntervalMinutes.coerceIn(5, 60))
            .putString(KEY_BG_MODE, config.appearance.bgMode.key)
            .putInt(KEY_TRANSPARENCY_PCT, config.appearance.transparencyPct.coerceIn(0, 100))
            .apply()
    }

    fun saveAppearance(appearance: WidgetAppearance) {
        prefs.edit()
            .putString(KEY_BG_MODE, appearance.bgMode.key)
            .putInt(KEY_TRANSPARENCY_PCT, appearance.transparencyPct.coerceIn(0, 100))
            .putBoolean(KEY_OPENROUTER_ENABLED, appearance.openRouterEnabled)
            .apply()
    }

    fun saveSnapshot(snapshot: StatusResponse, fetchedAtEpochMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_LAST_SNAPSHOT, json.encodeToString(snapshot))
            .putLong(KEY_LAST_FETCH_MS, fetchedAtEpochMs)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun loadSnapshot(): StatusResponse? {
        val raw = prefs.getString(KEY_LAST_SNAPSHOT, null) ?: return null
        return runCatching { json.decodeFromString<StatusResponse>(raw) }.getOrNull()
    }

    fun lastFetchEpochMs(): Long = prefs.getLong(KEY_LAST_FETCH_MS, 0L)

    fun saveError(message: String) {
        prefs.edit().putString(KEY_LAST_ERROR, message).apply()
    }

    fun lastError(): String? = prefs.getString(KEY_LAST_ERROR, null)

    companion object {
        private const val PREFS_NAME = "gehihi_tracker_prefs"
        private const val KEY_WORKER_URL = "worker_url"
        private const val KEY_READ_TOKEN = "read_token"
        private const val KEY_OPENROUTER_ENABLED = "openrouter_enabled"
        private const val KEY_OPENROUTER_DIRECT_KEY = "openrouter_direct_key"
        private const val KEY_SYNC_INTERVAL_MIN = "sync_interval_min"
        private const val KEY_BG_MODE = "bg_mode"
        private const val KEY_TRANSPARENCY_PCT = "transparency_pct"
        private const val KEY_LAST_SNAPSHOT = "last_snapshot_json"
        private const val KEY_LAST_FETCH_MS = "last_fetch_epoch_ms"
        private const val KEY_LAST_ERROR = "last_error"
    }
}
