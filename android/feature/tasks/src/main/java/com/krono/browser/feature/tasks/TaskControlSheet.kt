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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ViewAgenda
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
 * Flagship v2 Floating Quick-Tile Hub with Split-Screen toggle, Theme switcher,
 * Extensions, IDM Downloader, Desktop Mode, and Long-Task controls.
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
    onToggleSplitScreen: () -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onToggleDesktopModeCurrentTab: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenIzyDownloader: () -> Unit = {},
    onOpenAi: () -> Unit,
    onReleaseAllTasks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusedTab = browserState.focusedTab
    val isCurrentPinned = focusedTab?.isPinned == true
    val isDesktop = focusedTab?.isDesktopMode == true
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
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

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KronoActionChip(
                    label = "IzyDL",
                    icon = Icons.Filled.Movie,
                    active = true,
                    activeAccent = KronoColors.SignalEmerald,
                    activeBg = KronoColors.SignalEmeraldDim,
                    onClick = onOpenIzyDownloader,
                )
                KronoActionChip(
                    label = "IA",
                    icon = Icons.Filled.Bolt,
                    active = true,
                    onClick = onOpenAi,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Row 1: Long-Task, Split-Screen, Desktop Mode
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
                label = if (browserState.isSplitScreen) "Quitter Split" else "Écran partagé",
                icon = Icons.Filled.ViewAgenda,
                active = browserState.isSplitScreen,
                activeColor = KronoColors.FrozenIce,
                activeBg = KronoColors.FrozenIceDim,
                onClick = onToggleSplitScreen,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Mode PC",
                icon = Icons.Filled.DesktopWindows,
                active = isDesktop,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Row 2: IDM, Extensions, Doze / Theme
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

        // Bottom Pill Actions (Doze, CPU Lock, Release All)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoActionChip(
                label = if (isBatteryExempt) "Doze OK" else "Doze",
                icon = Icons.Filled.Shield,
                active = isBatteryExempt,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.weight(1f),
            )
            KronoActionChip(
                label = if (wakeLockEnabled) "CPU Lock ON" else "CPU Lock",
                icon = Icons.Filled.Memory,
                active = wakeLockEnabled,
                onClick = { onToggleWakeLock(!wakeLockEnabled) },
                modifier = Modifier.weight(1f),
            )
            if (browserState.pinnedCount > 0) {
                KronoActionChip(
                    label = "Libérer",
                    icon = Icons.Filled.PowerSettingsNew,
                    active = true,
                    activeAccent = KronoColors.AlertTerracotta,
                    activeBg = KronoColors.AlertTerracottaDim,
                    onClick = onReleaseAllTasks,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
