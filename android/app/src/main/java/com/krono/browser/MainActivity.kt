package com.krono.browser

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.engine.BrowserSessionState
import com.krono.browser.core.runtime.BatteryOptimizationHelper
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.runtime.RuntimeTelemetry
import org.mozilla.geckoview.GeckoView

private val PocDarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    secondary = Color(0xFF34D399),
    background = Color(0xFF0B1120),
    surface = Color(0xFF111827),
    surfaceVariant = Color(0xFF1E293B),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
)

class MainActivity : ComponentActivity() {

    private lateinit var engineManager: KronoEngineManager
    private var isBatteryExempt by mutableStateOf(false)
    private var wakeLockDesired by mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Even if denied, ForegroundService can still start; notification visibility depends on OS.
        startLongTaskModeInternal()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engineManager = (application as KronoApplication).engineManager
        refreshLocalRuntimeState()

        if (savedInstanceState == null) {
            engineManager.loadUrl(BrowserSessionState.DEFAULT_TEST_URL)
        }

        setContent {
            MaterialTheme(colorScheme = PocDarkColors) {
                val sessionState by engineManager.state.collectAsStateWithLifecycle()
                val runtimeMetrics by RuntimeTelemetry.metrics.collectAsStateWithLifecycle()

                // Keep engine pin state synchronized if user stops service from notification
                LaunchedEffect(runtimeMetrics.isServiceRunning) {
                    if (!runtimeMetrics.isServiceRunning && sessionState.isLongTaskPinned) {
                        engineManager.setLongTaskPinned(false)
                    }
                }

                KronoBrowserScreen(
                    engineManager = engineManager,
                    sessionState = sessionState,
                    runtimeMetrics = runtimeMetrics,
                    isBatteryExempt = isBatteryExempt,
                    wakeLockDesired = wakeLockDesired,
                    onToggleLongTaskMode = { enabled ->
                        if (enabled) {
                            requestLongTaskModeStart()
                        } else {
                            engineManager.setLongTaskPinned(false)
                            KronoForegroundService.stop(this)
                        }
                    },
                    onToggleWakeLock = { enabled ->
                        wakeLockDesired = enabled
                        if (runtimeMetrics.isServiceRunning) {
                            KronoForegroundService.setWakeLock(this, enabled)
                        }
                    },
                    onRequestBatteryExemption = {
                        openBatteryOptimizationSettings()
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        engineManager.onHostForegroundChanged(true)
        refreshLocalRuntimeState()
    }

    override fun onStop() {
        super.onStop()
        // If Long-Task Mode is ON, KronoEngineManager keeps session.setActive(true)
        engineManager.onHostForegroundChanged(false)
    }

    private fun refreshLocalRuntimeState() {
        isBatteryExempt = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(this)
        val current = RuntimeTelemetry.metrics.value
        if (!current.isServiceRunning) {
            RuntimeTelemetry.sampleSystemMetrics(
                context = this,
                isServiceRunning = false,
                isWakeLockHeld = false,
                uptimeSeconds = 0L,
                initialBatteryPercent = null,
            )
        }
    }

    private fun requestLongTaskModeStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        startLongTaskModeInternal()
    }

    private fun startLongTaskModeInternal() {
        engineManager.setLongTaskPinned(true)
        KronoForegroundService.start(this, enableWakeLock = wakeLockDesired)
    }

    private fun openBatteryOptimizationSettings() {
        try {
            startActivity(BatteryOptimizationHelper.createRequestExemptionIntent(this))
        } catch (_: Throwable) {
            startActivity(BatteryOptimizationHelper.createBatterySettingsFallbackIntent())
        }
    }
}

@Composable
private fun KronoBrowserScreen(
    engineManager: KronoEngineManager,
    sessionState: BrowserSessionState,
    runtimeMetrics: RuntimeMetrics,
    isBatteryExempt: Boolean,
    wakeLockDesired: Boolean,
    onToggleLongTaskMode: (Boolean) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var urlInput by remember(sessionState.currentUrl) { mutableStateOf(sessionState.currentUrl) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top URL & Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { engineManager.goBack() },
                    enabled = sessionState.canGoBack,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour",
                    )
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    singleLine = true,
                    placeholder = { Text("http://192.168.x.x:8765", fontSize = 13.sp) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focusManager.clearFocus()
                            engineManager.loadUrl(urlInput)
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color(0xFF334155),
                    ),
                    shape = RoundedCornerShape(10.dp),
                )

                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        engineManager.loadUrl(urlInput)
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Charger",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                IconButton(
                    onClick = { engineManager.reload() },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Recharger",
                    )
                }
            }

            if (sessionState.isLoading) {
                LinearProgressIndicator(
                    progress = { sessionState.progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            }

            // 2. Long-Task Mode Control Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val longTaskActive = runtimeMetrics.isServiceRunning && sessionState.isLongTaskPinned
                FilterChip(
                    selected = longTaskActive,
                    onClick = { onToggleLongTaskMode(!longTaskActive) },
                    label = {
                        Text(
                            text = if (longTaskActive) "Tâche Longue: ON" else "Tâche Longue: OFF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF065F46),
                        selectedLabelColor = Color(0xFFA7F3D0),
                        selectedLeadingIconColor = Color(0xFF34D399),
                    ),
                )

                FilterChip(
                    selected = wakeLockDesired,
                    onClick = { onToggleWakeLock(!wakeLockDesired) },
                    label = {
                        Text(
                            text = if (wakeLockDesired) "WakeLock ON" else "WakeLock OFF",
                            fontSize = 12.sp,
                        )
                    },
                )

                FilterChip(
                    selected = isBatteryExempt,
                    onClick = onRequestBatteryExemption,
                    label = {
                        Text(
                            text = if (isBatteryExempt) "Doze: OK" else "Exclure Doze",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                )
            }

            // 3. Live Telemetry HUD (RAM, Battery, Uptime, GeckoSession state)
            TelemetryHud(
                sessionState = sessionState,
                metrics = runtimeMetrics,
            )

            // 4. GeckoView Web Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
            ) {
                GeckoViewHost(engineManager = engineManager)
            }
        }
    }
}

@Composable
private fun TelemetryHud(
    sessionState: BrowserSessionState,
    metrics: RuntimeMetrics,
) {
    val mins = metrics.uptimeSeconds / 60
    val secs = metrics.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(mins, secs)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E293B))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Memory,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "RAM ${metrics.totalPssMb} Mo",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFE2E8F0),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.BatteryChargingFull,
                contentDescription = null,
                tint = Color(0xFF34D399),
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(2.dp))
            val batStr = if (metrics.batteryPercent >= 0) {
                "${metrics.batteryPercent}% (-${metrics.batteryDrainPercent}%)"
            } else {
                "--%"
            }
            Text(
                text = batStr,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFE2E8F0),
            )
        }

        val badgeColor = when {
            sessionState.isLongTaskPinned -> Color(0xFF34D399)
            sessionState.isSessionActive -> Color(0xFF38BDF8)
            else -> Color(0xFFF59E0B)
        }
        val statusLabel = when {
            sessionState.isLongTaskPinned -> "PINNED • $uptimeStr"
            sessionState.isSessionActive -> "NORMAL"
            else -> "SUSPENDED"
        }
        Text(
            text = statusLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = badgeColor,
        )
    }
}

@Composable
private fun GeckoViewHost(engineManager: KronoEngineManager) {
    var viewRef by remember { mutableStateOf<GeckoView?>(null) }

    DisposableEffect(engineManager) {
        onDispose {
            // Release only the visual surface; NEVER close the GeckoSession here
            viewRef?.let { engineManager.detachFromView(it) }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            GeckoView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                engineManager.attachToView(this)
                viewRef = this
            }
        },
        update = { view ->
            engineManager.attachToView(view)
        },
    )
}
