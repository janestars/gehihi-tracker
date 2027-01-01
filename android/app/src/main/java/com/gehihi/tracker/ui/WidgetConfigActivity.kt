package com.gehihi.tracker.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gehihi.tracker.data.TrackerPrefs
import com.gehihi.tracker.data.WidgetAppearance
import com.gehihi.tracker.data.WidgetBgMode
import com.gehihi.tracker.sync.QuotaSyncWorker
import com.gehihi.tracker.sync.RefreshAlarmScheduler
import com.gehihi.tracker.ui.theme.GehihiOneUiTheme
import com.gehihi.tracker.ui.theme.OneUiBlue
import com.gehihi.tracker.widget.GehihiWidgetProvider
import kotlin.math.roundToInt

/**
 * Native Samsung One UI-style Widget Settings screen launched from long-press -> Settings.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val prefs = TrackerPrefs(this)
        val initial = prefs.loadConfig()
        val snapshot = prefs.loadSnapshot()

        setContent {
            GehihiOneUiTheme {
                var bgMode by remember { mutableStateOf(initial.appearance.bgMode) }
                var transparency by remember { mutableFloatStateOf(initial.appearance.transparencyPct.toFloat()) }
                var openRouterEnabled by remember { mutableStateOf(initial.openRouterEnabled) }

                val appearance = WidgetAppearance(
                    bgMode = bgMode,
                    transparencyPct = transparency.roundToInt(),
                    openRouterEnabled = openRouterEnabled,
                )

                Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Widget settings",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )

                        OneUiWidgetLivePreview(
                            appearance = appearance,
                            snapshot = snapshot,
                        )

                        OneUiCard(title = "Background & Blur") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WidgetBgMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = bgMode == mode,
                                        onClick = { bgMode = mode },
                                        label = { Text(mode.label, fontSize = 12.sp) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Transparency", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("${transparency.roundToInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = transparency,
                                onValueChange = { transparency = it },
                                valueRange = 0f..100f,
                            )
                            Text(
                                text = "1%–99% activates Samsung One UI Home's native frosted wallpaper blur. 100% hides the background.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        OneUiCard(title = "Providers") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("OpenRouter Credits", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(
                                        "Show remaining OpenRouter balance bar",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = openRouterEnabled,
                                    onCheckedChange = { openRouterEnabled = it },
                                )
                            }
                        }

                        Button(
                            onClick = {
                                prefs.saveAppearance(appearance)
                                QuotaSyncWorker.ensurePeriodicSafetyNet(this@WidgetConfigActivity)
                                RefreshAlarmScheduler.scheduleNext(this@WidgetConfigActivity)
                                GehihiWidgetProvider.updateAllWidgets(this@WidgetConfigActivity)
                                QuotaSyncWorker.enqueueImmediate(this@WidgetConfigActivity)

                                val resultValue = Intent().putExtra(
                                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                                    appWidgetId
                                )
                                setResult(Activity.RESULT_OK, resultValue)
                                finish()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}
