package com.gehihi.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gehihi.tracker.data.StatusResponse
import com.gehihi.tracker.data.WidgetAppearance
import com.gehihi.tracker.data.WidgetBgMode
import com.gehihi.tracker.ui.theme.OneUiAmber
import com.gehihi.tracker.ui.theme.OneUiCoral
import com.gehihi.tracker.ui.theme.OneUiEmerald
import com.gehihi.tracker.ui.theme.OneUiIndigo
import com.gehihi.tracker.ui.theme.OneUiSky
import com.gehihi.tracker.widget.TimeFormatters

@Composable
fun OneUiWidgetLivePreview(
    appearance: WidgetAppearance,
    snapshot: StatusResponse?,
    modifier: Modifier = Modifier,
) {
    val isDarkCard = when (appearance.bgMode) {
        WidgetBgMode.DARK -> true
        WidgetBgMode.LIGHT -> false
        WidgetBgMode.MATCH_DARK_MODE -> isSystemInDarkTheme()
    }
    val alphaFraction = TimeFormatters.transparencyToOneUiAlpha(appearance.transparencyPct) / 255f
    val cardBase = if (isDarkCard) Color(0xFF171A21) else Color(0xFFF4F6FA)
    val textPrimary = if (isDarkCard) Color(0xFFF5F7FA) else Color(0xFF111827)
    val textSecondary = if (isDarkCard) Color(0xFFA9B4C7) else Color(0xFF4B5563)
    val borderTint = if (isDarkCard) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

    val fivePct = snapshot?.gemini?.fiveHour?.remainingPct ?: 78.0
    val weekPct = snapshot?.gemini?.weekly?.remainingPct ?: 64.0
    val fiveReset = snapshot?.gemini?.fiveHour?.resetAt?.let { TimeFormatters.formatResetCountdown(it) } ?: "Resets in 2h 14m"
    val weekReset = snapshot?.gemini?.weekly?.resetAt?.let { TimeFormatters.formatResetCountdown(it) } ?: "Resets in 3d 18h"
    val updatedLabel = snapshot?.pushedAt?.let { TimeFormatters.formatUpdatedAgo(it, 0L) } ?: "Live preview · 5m sync"

    // Simulated Galaxy Z Fold wallpaper backdrop
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1B2B4B),
                        Color(0xFF394978),
                        Color(0xFF6B7BA6),
                        Color(0xFF22304C),
                    )
                )
            )
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(cardBase.copy(alpha = alphaFraction))
                .border(1.dp, borderTint, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = OneUiSky,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gemini Quota",
                        color = textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = updatedLabel,
                        color = textSecondary,
                        fontSize = 11.sp,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            PreviewQuotaRow(
                label = "5-Hour Limit",
                valueText = TimeFormatters.formatPercent(fivePct),
                progressFraction = (fivePct / 100.0).toFloat(),
                resetText = fiveReset,
                barColors = barGradientFor(fivePct, listOf(Color(0xFF0EA5E9), OneUiSky)),
                textPrimary = textPrimary,
                textSecondary = textSecondary,
            )

            Spacer(Modifier.height(10.dp))

            PreviewQuotaRow(
                label = "Weekly Limit",
                valueText = TimeFormatters.formatPercent(weekPct),
                progressFraction = (weekPct / 100.0).toFloat(),
                resetText = weekReset,
                barColors = barGradientFor(weekPct, listOf(Color(0xFF6366F1), OneUiIndigo)),
                textPrimary = textPrimary,
                textSecondary = textSecondary,
            )

            if (appearance.openRouterEnabled) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = borderTint, thickness = 1.dp)
                Spacer(Modifier.height(10.dp))

                val orCredits = snapshot?.openRouter
                val orRemaining = orCredits?.remainingUsd ?: 18.42
                val orTotal = orCredits?.totalCreditsUsd ?: 25.00
                val orUsed = orCredits?.totalUsageUsd ?: 6.58
                val orPct = orCredits?.remainingPct ?: 74.0

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("OpenRouter Credits", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(TimeFormatters.formatUsd(orRemaining), color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(5.dp))
                GradientPillBar(
                    fraction = (orPct / 100.0).toFloat(),
                    colors = barGradientFor(orPct, listOf(OneUiEmerald, Color(0xFF34D399))),
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${TimeFormatters.formatUsd(orUsed)} used of ${TimeFormatters.formatUsd(orTotal)}",
                        color = textSecondary,
                        fontSize = 11.sp,
                    )
                    Text(
                        text = "Active",
                        color = Color(0xFF34D399),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(OneUiEmerald.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewQuotaRow(
    label: String,
    valueText: String,
    progressFraction: Float,
    resetText: String,
    barColors: List<Color>,
    textPrimary: Color,
    textSecondary: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(valueText, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(5.dp))
    GradientPillBar(fraction = progressFraction, colors = barColors)
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = textSecondary,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(resetText, color = textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun GradientPillBar(fraction: Float, colors: List<Color>) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(Color(0xFF8A9BB5).copy(alpha = 0.22f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(7.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Brush.horizontalGradient(colors))
        )
    }
}

private fun barGradientFor(pct: Double, normalColors: List<Color>): List<Color> = when {
    pct < 15.0 -> listOf(OneUiCoral, Color(0xFFFB7185))
    pct < 30.0 -> listOf(OneUiAmber, Color(0xFFFBBF24))
    else -> normalColors
}
