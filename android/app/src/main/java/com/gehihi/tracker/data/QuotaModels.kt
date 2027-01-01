package com.gehihi.tracker.data

import kotlinx.serialization.Serializable

@Serializable
data class QuotaWindow(
    val remainingPct: Double = 0.0,
    val resetAt: String? = null,
    val label: String? = null,
)

@Serializable
data class GeminiQuota(
    val fiveHour: QuotaWindow = QuotaWindow(),
    val weekly: QuotaWindow = QuotaWindow(),
    val plan: String? = null,
    val accountLabel: String? = null,
)

@Serializable
data class OpenRouterCredits(
    val enabled: Boolean = false,
    val available: Boolean = false,
    val totalCreditsUsd: Double? = null,
    val totalUsageUsd: Double? = null,
    val remainingUsd: Double? = null,
    val remainingPct: Double? = null,
    val limitUsd: Double? = null,
    val fetchedAt: String? = null,
    val error: String? = null,
)

@Serializable
data class StatusResponse(
    val schemaVersion: Int = 1,
    val gemini: GeminiQuota? = null,
    val pushedAt: String? = null,
    val serverTime: String? = null,
    val stale: Boolean = false,
    val openRouter: OpenRouterCredits? = null,
)

enum class WidgetBgMode(val key: String, val label: String) {
    MATCH_DARK_MODE("match_dark", "Match Dark Mode"),
    LIGHT("light", "White"),
    DARK("dark", "Black");

    companion object {
        fun fromKey(key: String?): WidgetBgMode =
            entries.firstOrNull { it.key == key } ?: MATCH_DARK_MODE
    }
}

data class WidgetAppearance(
    val bgMode: WidgetBgMode = WidgetBgMode.MATCH_DARK_MODE,
    /** 0 = solid opaque, 70 = classic One UI 9 frosted glass, 100 = completely transparent */
    val transparencyPct: Int = 55,
    val openRouterEnabled: Boolean = false,
)

data class TrackerConfig(
    val workerUrl: String = "",
    val readToken: String = "",
    val openRouterEnabled: Boolean = false,
    val openRouterDirectKey: String = "",
    val syncIntervalMinutes: Int = 5,
    val appearance: WidgetAppearance = WidgetAppearance(),
)
