package com.gehihi.tracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.gehihi.tracker.R
import com.gehihi.tracker.data.TrackerPrefs
import com.gehihi.tracker.data.WidgetBgMode
import com.gehihi.tracker.sync.QuotaSyncWorker
import com.gehihi.tracker.sync.RefreshAlarmScheduler
import com.gehihi.tracker.ui.MainActivity
import kotlin.math.roundToInt

class GehihiWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        QuotaSyncWorker.ensurePeriodicSafetyNet(context)
        RefreshAlarmScheduler.scheduleNext(context)
        QuotaSyncWorker.enqueueImmediate(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        RefreshAlarmScheduler.cancel(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        RefreshAlarmScheduler.scheduleNext(context)
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        QuotaSyncWorker.enqueueImmediate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateSingleWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            QuotaSyncWorker.enqueueImmediate(context, forceOpenRouter = true)
            RefreshAlarmScheduler.scheduleNext(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.gehihi.tracker.ACTION_REFRESH"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, GehihiWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateSingleWidget(appContext, manager, id)
            }
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val prefs = TrackerPrefs(context)
            val config = prefs.loadConfig()
            val snapshot = prefs.loadSnapshot()
            val lastError = prefs.lastError()

            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
            val isCompact = minHeight in 1..115

            val isDark = resolveDarkTheme(context, config.appearance.bgMode)
            val alpha = TimeFormatters.transparencyToOneUiAlpha(config.appearance.transparencyPct)
            val baseColor = ContextCompat.getColor(
                context,
                if (isDark) R.color.oneui_bg_dark else R.color.oneui_bg_light
            )
            val bgColor = Color.argb(
                alpha,
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor)
            )
            val primaryText = ContextCompat.getColor(
                context,
                if (isDark) R.color.oneui_text_primary_dark else R.color.oneui_text_primary_light
            )
            val secondaryText = ContextCompat.getColor(
                context,
                if (isDark) R.color.oneui_text_secondary_dark else R.color.oneui_text_secondary_light
            )

            val layoutRes = if (isCompact) {
                R.layout.widget_gehihi_compact
            } else {
                R.layout.widget_gehihi_expanded
            }

            val views = RemoteViews(context.packageName, layoutRes)

            // Root @android:id/background with alpha 1..254 activates One UI 9 native wallpaper blur
            views.setInt(android.R.id.background, "setBackgroundColor", bgColor)

            // Header tap opens app; Refresh button triggers immediate Worker + OpenRouter sync
            val openAppIntent = PendingIntent.getActivity(
                context,
                1001,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_header, openAppIntent)

            val refreshIntent = PendingIntent.getBroadcast(
                context,
                1002,
                Intent(context, GehihiWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh, refreshIntent)

            val fiveHour = snapshot?.gemini?.fiveHour
            val weekly = snapshot?.gemini?.weekly
            val fivePct = fiveHour?.remainingPct
            val weekPct = weekly?.remainingPct
            val updatedText = if (snapshot == null && !lastError.isNullOrBlank()) {
                lastError.take(36)
            } else {
                TimeFormatters.formatUpdatedAgo(
                    pushedAtIso = snapshot?.pushedAt,
                    fallbackFetchEpochMs = prefs.lastFetchEpochMs(),
                    compact = isCompact,
                )
            }

            views.setTextViewText(R.id.tv_updated, updatedText)
            views.setTextColor(R.id.tv_updated, secondaryText)

            if (isCompact) {
                views.setTextViewText(R.id.tv_5h_label, "5h: ${TimeFormatters.formatPercent(fivePct)}")
                views.setTextColor(R.id.tv_5h_label, primaryText)
                views.setTextViewText(
                    R.id.tv_5h_reset,
                    TimeFormatters.formatResetCountdown(fiveHour?.resetAt, compact = true)
                )
                views.setTextColor(R.id.tv_5h_reset, secondaryText)

                views.setTextViewText(R.id.tv_weekly_label, "Wk: ${TimeFormatters.formatPercent(weekPct)}")
                views.setTextColor(R.id.tv_weekly_label, primaryText)
                views.setTextViewText(
                    R.id.tv_weekly_reset,
                    TimeFormatters.formatResetCountdown(weekly?.resetAt, compact = true)
                )
                views.setTextColor(R.id.tv_weekly_reset, secondaryText)

                bindTriProgressBar(
                    views,
                    R.id.pb_5h_normal,
                    R.id.pb_5h_warn,
                    R.id.pb_5h_danger,
                    fivePct
                )
                bindTriProgressBar(
                    views,
                    R.id.pb_weekly_normal,
                    R.id.pb_weekly_warn,
                    R.id.pb_weekly_danger,
                    weekPct
                )

                val orCredits = snapshot?.openRouter
                if (config.openRouterEnabled) {
                    views.setViewVisibility(R.id.tv_or_compact, View.VISIBLE)
                    val label = when {
                        orCredits?.remainingUsd != null -> TimeFormatters.formatUsd(orCredits.remainingUsd)
                        orCredits?.totalUsageUsd != null -> "Used ${TimeFormatters.formatUsd(orCredits.totalUsageUsd)}"
                        else -> "OR --"
                    }
                    views.setTextViewText(R.id.tv_or_compact, label)
                } else {
                    views.setViewVisibility(R.id.tv_or_compact, View.GONE)
                }
            } else {
                views.setTextColor(R.id.tv_title, primaryText)
                views.setTextColor(R.id.tv_5h_label, primaryText)
                views.setTextColor(R.id.tv_5h_pct, primaryText)
                views.setTextColor(R.id.tv_5h_reset, secondaryText)
                views.setTextColor(R.id.tv_weekly_label, primaryText)
                views.setTextColor(R.id.tv_weekly_pct, primaryText)
                views.setTextColor(R.id.tv_weekly_reset, secondaryText)

                views.setTextViewText(R.id.tv_5h_pct, TimeFormatters.formatPercent(fivePct))
                views.setTextViewText(
                    R.id.tv_5h_reset,
                    TimeFormatters.formatResetCountdown(fiveHour?.resetAt, compact = false)
                )
                views.setTextViewText(R.id.tv_weekly_pct, TimeFormatters.formatPercent(weekPct))
                views.setTextViewText(
                    R.id.tv_weekly_reset,
                    TimeFormatters.formatResetCountdown(weekly?.resetAt, compact = false)
                )

                bindTriProgressBar(
                    views,
                    R.id.pb_5h_normal,
                    R.id.pb_5h_warn,
                    R.id.pb_5h_danger,
                    fivePct
                )
                bindTriProgressBar(
                    views,
                    R.id.pb_weekly_normal,
                    R.id.pb_weekly_warn,
                    R.id.pb_weekly_danger,
                    weekPct
                )

                if (config.openRouterEnabled) {
                    views.setViewVisibility(R.id.section_openrouter, View.VISIBLE)
                    views.setTextColor(R.id.tv_or_label, primaryText)
                    views.setTextColor(R.id.tv_or_value, primaryText)
                    views.setTextColor(R.id.tv_or_sub, secondaryText)
                    views.setInt(
                        R.id.divider_openrouter,
                        "setBackgroundColor",
                        ContextCompat.getColor(
                            context,
                            if (isDark) R.color.oneui_divider_dark else R.color.oneui_divider_light
                        )
                    )

                    val orCredits = snapshot?.openRouter
                    if (orCredits != null && orCredits.available) {
                        val valueText = when {
                            orCredits.remainingUsd != null -> TimeFormatters.formatUsd(orCredits.remainingUsd)
                            orCredits.totalUsageUsd != null -> TimeFormatters.formatUsd(orCredits.totalUsageUsd)
                            else -> "$--"
                        }
                        val subText = when {
                            orCredits.totalCreditsUsd != null && orCredits.totalUsageUsd != null ->
                                "${TimeFormatters.formatUsd(orCredits.totalUsageUsd)} used of ${TimeFormatters.formatUsd(orCredits.totalCreditsUsd)}"
                            orCredits.totalUsageUsd != null ->
                                "${TimeFormatters.formatUsd(orCredits.totalUsageUsd)} spent (no cap)"
                            else -> "Connected"
                        }
                        views.setTextViewText(R.id.tv_or_value, valueText)
                        views.setTextViewText(R.id.tv_or_sub, subText)
                        views.setTextViewText(R.id.tv_or_badge, "Active")
                        bindTriProgressBar(
                            views,
                            R.id.pb_or_normal,
                            R.id.pb_or_warn,
                            R.id.pb_or_danger,
                            orCredits.remainingPct ?: 100.0
                        )
                    } else {
                        views.setTextViewText(R.id.tv_or_value, "$--")
                        views.setTextViewText(
                            R.id.tv_or_sub,
                            orCredits?.error?.take(42) ?: "Set OpenRouter key in settings"
                        )
                        views.setTextViewText(R.id.tv_or_badge, "Setup")
                        bindTriProgressBar(
                            views,
                            R.id.pb_or_normal,
                            R.id.pb_or_warn,
                            R.id.pb_or_danger,
                            0.0
                        )
                    }
                } else {
                    views.setViewVisibility(R.id.section_openrouter, View.GONE)
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun bindTriProgressBar(
            views: RemoteViews,
            normalId: Int,
            warnId: Int,
            dangerId: Int,
            remainingPct: Double?,
        ) {
            val progress = (remainingPct ?: 0.0).coerceIn(0.0, 100.0).roundToInt()
            val severity = TimeFormatters.severityFor(remainingPct)

            views.setViewVisibility(
                normalId,
                if (severity == TimeFormatters.QuotaSeverity.NORMAL) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                warnId,
                if (severity == TimeFormatters.QuotaSeverity.WARN) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                dangerId,
                if (severity == TimeFormatters.QuotaSeverity.DANGER) View.VISIBLE else View.GONE
            )

            val activeId = when (severity) {
                TimeFormatters.QuotaSeverity.NORMAL -> normalId
                TimeFormatters.QuotaSeverity.WARN -> warnId
                TimeFormatters.QuotaSeverity.DANGER -> dangerId
            }
            views.setProgressBar(activeId, 100, progress, false)
        }

        private fun resolveDarkTheme(context: Context, mode: WidgetBgMode): Boolean = when (mode) {
            WidgetBgMode.DARK -> true
            WidgetBgMode.LIGHT -> false
            WidgetBgMode.MATCH_DARK_MODE -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }
}
