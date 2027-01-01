package com.gehihi.tracker

import com.gehihi.tracker.data.StatusResponse
import com.gehihi.tracker.widget.TimeFormatters
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TimeFormattersAndModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun resetCountdownFormatsHoursAndDays() {
        val now = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()
        assertEquals(
            "Resets in 2h 14m",
            TimeFormatters.formatResetCountdown("2027-01-01T02:14:00Z", now, compact = false)
        )
        assertEquals(
            "· 3d 18h",
            TimeFormatters.formatResetCountdown("2027-01-04T18:00:00Z", now, compact = true)
        )
        assertEquals(
            "Resetting soon",
            TimeFormatters.formatResetCountdown("2026-12-31T23:59:00Z", now, compact = false)
        )
    }

    @Test
    fun oneUiBlurAlphaStaysWithinNativeBlurBounds() {
        assertEquals(254, TimeFormatters.transparencyToOneUiAlpha(0))
        assertEquals(0, TimeFormatters.transparencyToOneUiAlpha(100))
        val frosted = TimeFormatters.transparencyToOneUiAlpha(70)
        assertTrue("Expected alpha in 1..254 for native One UI blur, got $frosted", frosted in 1..254)
    }

    @Test
    fun severityThresholdsMatchDesignSpec() {
        assertEquals(TimeFormatters.QuotaSeverity.NORMAL, TimeFormatters.severityFor(78.0))
        assertEquals(TimeFormatters.QuotaSeverity.WARN, TimeFormatters.severityFor(25.0))
        assertEquals(TimeFormatters.QuotaSeverity.DANGER, TimeFormatters.severityFor(10.0))
    }

    @Test
    fun parsesWorkerStatusPayloadWithOpenRouter() {
        val sample = """
            {
              "schemaVersion": 1,
              "pushedAt": "2027-01-01T04:00:00Z",
              "stale": false,
              "gemini": {
                "plan": "Google AI Pro",
                "fiveHour": { "remainingPct": 78.5, "resetAt": "2027-01-01T06:14:00Z" },
                "weekly": { "remainingPct": 64.0, "resetAt": "2027-01-04T22:00:00Z" }
              },
              "openRouter": {
                "enabled": true,
                "available": true,
                "totalCreditsUsd": 25.0,
                "totalUsageUsd": 6.58,
                "remainingUsd": 18.42,
                "remainingPct": 73.7
              }
            }
        """.trimIndent()

        val parsed = json.decodeFromString<StatusResponse>(sample)
        assertEquals(78.5, parsed.gemini?.fiveHour?.remainingPct ?: 0.0, 0.01)
        assertEquals(64.0, parsed.gemini?.weekly?.remainingPct ?: 0.0, 0.01)
        assertEquals(18.42, parsed.openRouter?.remainingUsd ?: 0.0, 0.01)
        assertEquals("$18.42", TimeFormatters.formatUsd(parsed.openRouter?.remainingUsd))
    }
}
