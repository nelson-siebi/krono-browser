package com.krono.browser.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoQuickTile
import com.krono.browser.core.designsystem.KronoSheetHandle
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics

/**
 * Flagship v2 Floating Quick-Tile Hub (Samsung Internet / Quetta / Opera One spirit).
 */
@Composable
fun TaskControlSheetContent(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    activeDownloadCount: Int,
    wakeLockEnabled: Boolean,
    isBatteryExempt: Boolean,
    isDarkTheme: Boolean,
    onTogglePinCurrentTab: () -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onToggleDesktopModeCurrentTab: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onReleaseAllTasks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedTab = browserState.selectedTab
    val isCurrentPinned = selectedTab?.isPinned == true
    val isDesktop = selectedTab?.isDesktopMode == true
    val mins = metrics.uptimeSeconds / 60
    val secs = metrics.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(mins, secs)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        KronoSheetHandle()

        // Compact Telemetry Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Outils Krono",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                val batPart = if (metrics.batteryPercent >= 0) {
                    "Bat ${metrics.batteryPercent}% (-${metrics.batteryDrainPercent}%)"
                } else {
                    "Bat --%"
                }
                val timePart = if (metrics.isServiceRunning) " • $uptimeStr" else ""
                Text(
                    text = "RAM ${metrics.totalPssMb} Mo • $batPart$timePart",
                    fontSize = 12.sp,
                    color = KronoColors.InkSecondary,
                )
            }

            KronoPillBadge(
                text = if (browserState.pinnedCount > 0) "⚡ ${browserState.pinnedCount} actif(s)" else "Veille",
                containerColor = if (browserState.pinnedCount > 0) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated,
                contentColor = if (browserState.pinnedCount > 0) KronoColors.ChronoAmber else KronoColors.InkSecondary,
            )
        }

        Spacer(Modifier.height(16.dp))

        // Row 1 of Quick Tiles (3 columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoQuickTile(
                label = "Tâche Longue",
                icon = Icons.Filled.Bolt,
                active = isCurrentPinned,
                onClick = onTogglePinCurrentTab,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Mode PC",
                icon = Icons.Filled.DesktopWindows,
                active = isDesktop,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = if (isBatteryExempt) "Doze OK" else "Exclure Doze",
                icon = Icons.Filled.Shield,
                active = isBatteryExempt,
                activeColor = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Row 2 of Quick Tiles (3 columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoQuickTile(
                label = if (activeDownloadCount > 0) "IDM ($activeDownloadCount)" else "IDM",
                icon = Icons.Filled.Download,
                active = activeDownloadCount > 0,
                activeColor = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Extensions",
                icon = Icons.Filled.Extension,
                active = false,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = if (isDarkTheme) "Mode Clair" else "Mode Sombre",
                icon = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                active = false,
                onClick = onToggleTheme,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))

        // Bottom Pill Actions (CPU Lock + Release All Tasks)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoActionChip(
                label = if (wakeLockEnabled) "CPU Lock : ON" else "CPU Lock : OFF",
                icon = Icons.Filled.Memory,
                active = wakeLockEnabled,
                onClick = { onToggleWakeLock(!wakeLockEnabled) },
                modifier = Modifier.weight(1f),
            )

            if (browserState.pinnedCount > 0) {
                KronoActionChip(
                    label = "Libérer tâches",
                    icon = Icons.Filled.PowerSettingsNew,
                    active = true,
                    activeAccent = KronoColors.AlertTerracotta,
                    activeBg = KronoColors.AlertTerracottaDim,
                    onClick = onReleaseAllTasks,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
