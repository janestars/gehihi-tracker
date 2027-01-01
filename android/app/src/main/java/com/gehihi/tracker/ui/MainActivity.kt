package com.gehihi.tracker.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gehihi.tracker.data.QuotaRepository
import com.gehihi.tracker.data.TrackerConfig
import com.gehihi.tracker.data.TrackerPrefs
import com.gehihi.tracker.data.WidgetAppearance
import com.gehihi.tracker.data.WidgetBgMode
import com.gehihi.tracker.sync.QuotaSyncWorker
import com.gehihi.tracker.sync.RefreshAlarmScheduler
import com.gehihi.tracker.ui.theme.GehihiOneUiTheme
import com.gehihi.tracker.ui.theme.OneUiBlue
import com.gehihi.tracker.ui.theme.OneUiEmerald
import com.gehihi.tracker.widget.GehihiWidgetProvider
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = TrackerPrefs(this)
        val repo = QuotaRepository(prefs)

        setContent {
            GehihiOneUiTheme {
                MainDashboardScreen(
                    prefs = prefs,
                    repo = repo,
                    onPinWidget = { requestPinWidget() },
                    onOpenBatterySettings = { openBatterySettings() },
                )
            }
        }
    }

    private fun requestPinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, GehihiWidgetProvider::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Long-press One UI Home → Widgets → Gehihi Tracker",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openBatterySettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }
}

@Composable
private fun MainDashboardScreen(
    prefs: TrackerPrefs,
    repo: QuotaRepository,
    onPinWidget: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    val initial = remember { prefs.loadConfig() }
    var workerUrl by remember { mutableStateOf(initial.workerUrl) }
    var readToken by remember { mutableStateOf(initial.readToken) }
    var openRouterEnabled by remember { mutableStateOf(initial.openRouterEnabled) }
    var openRouterKey by remember { mutableStateOf(initial.openRouterDirectKey) }
    var bgMode by remember { mutableStateOf(initial.appearance.bgMode) }
    var transparency by remember { mutableFloatStateOf(initial.appearance.transparencyPct.toFloat()) }
    var syncInterval by remember { mutableIntStateOf(initial.syncIntervalMinutes) }

    var snapshot by remember { mutableStateOf(prefs.loadSnapshot()) }
    var statusMessage by remember { mutableStateOf(prefs.lastError() ?: "Ready to sync") }
    var syncing by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val currentAppearance = WidgetAppearance(
        bgMode = bgMode,
        transparencyPct = transparency.roundToInt(),
        openRouterEnabled = openRouterEnabled,
    )

    fun persistAndRefreshWidgets() {
        prefs.saveConfig(
            TrackerConfig(
                workerUrl = workerUrl,
                readToken = readToken,
                openRouterEnabled = openRouterEnabled,
                openRouterDirectKey = openRouterKey,
                syncIntervalMinutes = syncInterval,
                appearance = currentAppearance,
            )
        )
        QuotaSyncWorker.ensurePeriodicSafetyNet(context)
        RefreshAlarmScheduler.scheduleNext(context)
        GehihiWidgetProvider.updateAllWidgets(context)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    text = "Gehihi Tracker",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "One UI 9 Frosted Quota Widget · Galaxy Z Fold 5",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OneUiWidgetLivePreview(
                appearance = currentAppearance,
                snapshot = snapshot,
            )

            // Cloudflare Worker Connection Card
            OneUiCard(title = "Cloudflare Worker Bridge") {
                OutlinedTextField(
                    value = workerUrl,
                    onValueChange = { workerUrl = it },
                    label = { Text("Worker URL") },
                    placeholder = { Text("https://gehihi-tracker-worker.your-name.workers.dev") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = readToken,
                    onValueChange = { readToken = it },
                    label = { Text("Read Token (Bearer)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        enabled = !syncing,
                        onClick = {
                            persistAndRefreshWidgets()
                            syncing = true
                            statusMessage = "Syncing with Cloudflare Worker..."
                            scope.launch {
                                val res = repo.syncNow(forceOpenRouterRefresh = true)
                                syncing = false
                                res.onSuccess {
                                    snapshot = it
                                    statusMessage = "Connected · Synced successfully"
                                    GehihiWidgetProvider.updateAllWidgets(context)
                                }.onFailure { err ->
                                    statusMessage = "Sync error: ${err.message}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (syncing) "Syncing..." else "Save & Sync Now")
                    }

                    OutlinedButton(
                        onClick = {
                            persistAndRefreshWidgets()
                            onPinWidget()
                        },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Add Widget")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = statusMessage,
                    fontSize = 12.sp,
                    color = if (statusMessage.startsWith("Connected")) OneUiEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Providers Card (Gemini + OpenRouter Toggle)
            OneUiCard(title = "Providers") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Antigravity · Gemini", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "5-Hour & Weekly quota + reset countdown",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = true, onCheckedChange = null, enabled = false)
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OpenRouter Credits", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "Track balance via OpenRouter API (/v1/credits)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = openRouterEnabled,
                        onCheckedChange = {
                            openRouterEnabled = it
                            persistAndRefreshWidgets()
                        },
                    )
                }

                if (openRouterEnabled) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = openRouterKey,
                        onValueChange = { openRouterKey = it },
                        label = { Text("OpenRouter API Key (optional)") },
                        placeholder = { Text("Leave blank to use Worker secret") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Khuyên dùng: lưu OPENROUTER_API_KEY trên Cloudflare Worker và để trống ô này. Hoặc nhập trực tiếp key sk-or-... để app gọi thẳng.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // One UI 9 Widget Appearance Card
            OneUiCard(title = "One UI 9 Frosted Style") {
                Text("Background color", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetBgMode.entries.forEach { mode ->
                        FilterChip(
                            selected = bgMode == mode,
                            onClick = {
                                bgMode = mode
                                persistAndRefreshWidgets()
                            },
                            label = { Text(mode.label, fontSize = 12.sp) },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Transparency (Blur tint)", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    Text("${transparency.roundToInt()}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = transparency,
                    onValueChange = { transparency = it },
                    onValueChangeFinished = { persistAndRefreshWidgets() },
                    valueRange = 0f..100f,
                )
            }

            // Auto Sync & Fold 5 Battery Card
            OneUiCard(title = "Auto Sync & Fold 5 Battery") {
                Text("Auto-refresh interval (while screen is on)", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15).forEach { mins ->
                        FilterChip(
                            selected = syncInterval == mins,
                            onClick = {
                                syncInterval = mins
                                persistAndRefreshWidgets()
                            },
                            label = { Text("Every ${mins}m") },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open App Battery Settings (Set Unrestricted)")
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun OneUiCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = OneUiBlue,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
