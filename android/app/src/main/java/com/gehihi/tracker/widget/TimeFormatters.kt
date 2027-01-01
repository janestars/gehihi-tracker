package com.gehihi.tracker.widget

import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

object TimeFormatters {

    fun formatResetCountdown(resetAtIso: String?, nowEpochMs: Long = System.currentTimeMillis(), compact: Boolean = false): String {
        if (resetAtIso.isNullOrBlank()) {
            return if (compact) "· --" else "Resets in --"
        }
        val target = runCatching { Instant.parse(resetAtIso) }.getOrNull()
            ?: return if (compact) "· --" else "Resets in --"

        val diffMs = target.toEpochMilli() - nowEpochMs
        if (diffMs <= 0L) {
            return if (compact) "· resetting" else "Resetting soon"
        }

        val duration = Duration.ofMillis(diffMs)
        val totalMinutes = duration.toMinutes()
        val days = totalMinutes / (60 * 24)
        val hours = (totalMinutes % (60 * 24)) / 60
        val mins = totalMinutes % 60

        val span = when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${maxOf(1, mins)}m"
        }

        return if (compact) "· $span" else "Resets in $span"
    }

    fun formatUpdatedAgo(pushedAtIso: String?, fallbackFetchEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis(), compact: Boolean = false): String {
        val referenceMs = pushedAtIso
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: fallbackFetchEpochMs

        if (referenceMs <= 0L) {
            return if (compact) "--" else "Not synced yet"
        }

        val diffSec = maxOf(0L, (nowEpochMs - referenceMs) / 1000L)
        val diffMin = diffSec / 60L
        val diffHr = diffMin / 60L

        if (compact) {
            return when {
                diffMin < 1 -> "now"
                diffMin < 60 -> "${diffMin}m"
                else -> "${diffHr}h"
            }
        }

        return when {
            diffSec < 45 -> "Updated just now"
            diffMin < 60 -> "Updated ${diffMin}m ago"
            diffHr < 24 -> "Updated ${diffHr}h ago"
            else -> "Updated ${diffHr / 24}d ago"
        }
    }

    fun formatPercent(pct: Double?): String {
        if (pct == null || !pct.isFinite()) return "--%"
        return "${pct.coerceIn(0.0, 100.0).roundToInt()}%"
    }

    fun formatUsd(amount: Double?): String {
        if (amount == null || !amount.isFinite()) return "$--"
        return String.format(Locale.US, "$%.2f", amount)
    }

    enum class QuotaSeverity { NORMAL, WARN, DANGER }

    fun severityFor(remainingPct: Double?): QuotaSeverity {
        val p = remainingPct ?: return QuotaSeverity.NORMAL
        return when {
            p < 15.0 -> QuotaSeverity.DANGER
            p < 30.0 -> QuotaSeverity.WARN
            else -> QuotaSeverity.NORMAL
        }
    }

    /**
     * Converts user Transparency percentage (0..100) into Android ARGB alpha byte.
     * For Samsung One UI 7+/9 native frosted blur, alpha MUST be in 1..254.
     * 100% transparency maps to 0 (pure backgroundless mode, matching One UI's Background OFF).
     */
    fun transparencyToOneUiAlpha(transparencyPct: Int): Int {
        val clamped = transparencyPct.coerceIn(0, 100)
        if (clamped == 100) return 0
        if (clamped == 0) return 254
        return ((100 - clamped) * 254 / 100).coerceIn(1, 254)
    }
}
