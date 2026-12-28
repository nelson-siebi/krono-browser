package com.krono.browser.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.engine.DeviceUserAgentProfile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoQuickTile
import com.krono.browser.core.designsystem.KronoSheetHandle
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics

/**
 * Polished Chrome/Brave-class Quick Tools Bottom Sheet:
 * Clean 3x3 icon tile grid + concise RAM/Battery status + Doze/CPU Lock controls.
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
    onSelectUserAgentProfile: (DeviceUserAgentProfile) -> Unit = {},
    onToggleTheme: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenIzyDownloader: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
                    text = "Menu Krono",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                val batPart = if (metrics.batteryPercent >= 0) {
                    "Bat ${metrics.batteryPercent}%"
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

            KronoActionChip(
                label = if (isDarkTheme) "Clair" else "Sombre",
                icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                active = false,
                onClick = onToggleTheme,
            )
        }

        Spacer(Modifier.height(16.dp))

        // Row 1: Browser Core Power Features
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoQuickTile(
                label = "Tâche Longue",
                icon = Icons.Rounded.Bolt,
                active = isCurrentPinned,
                onClick = onTogglePinCurrentTab,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = if (browserState.isSplitScreen) "Quitter Split" else "Écran partagé",
                icon = Icons.Rounded.ViewAgenda,
                active = browserState.isSplitScreen,
                activeColor = KronoColors.FrozenIce,
                activeBg = KronoColors.FrozenIceDim,
                onClick = onToggleSplitScreen,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Mode PC",
                icon = Icons.Rounded.DesktopWindows,
                active = isDesktop,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Row 2: Media & Extensions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoQuickTile(
                label = "IzyDownloader",
                icon = Icons.Rounded.Movie,
                active = true,
                activeColor = KronoColors.ChronoAmber,
                activeBg = KronoColors.ChronoAmberDim,
                onClick = onOpenIzyDownloader,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = if (activeDownloadCount > 0) "IDM ($activeDownloadCount)" else "Télécharg.",
                icon = Icons.Rounded.Download,
                active = activeDownloadCount > 0,
                activeColor = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Extensions",
                icon = Icons.Rounded.Extension,
                active = false,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Row 3: Dedicated Pages (History, AI, Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KronoQuickTile(
                label = "Historique",
                icon = Icons.Rounded.History,
                active = false,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Assistant IA",
                icon = Icons.Rounded.AutoAwesome,
                active = false,
                onClick = onOpenAi,
                modifier = Modifier.weight(1f),
            )
            KronoQuickTile(
                label = "Paramètres",
                icon = Icons.Rounded.Settings,
                active = false,
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))

        // Per-Page User-Agent Device Identity Selector (Android / Windows / macOS / iPhone / iPad)
        if (focusedTab != null && !focusedTab.isStartPage) {
            Text(
                text = "Identité appareil (User-Agent) pour cette page",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkSecondary,
            )
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                DeviceUserAgentProfile.entries.forEach { profile ->
                    val selected = focusedTab.userAgentProfile == profile
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated)
                            .border(
                                1.dp,
                                if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Pill),
                            )
                            .clickable { onSelectUserAgentProfile(profile) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = profile.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Bottom System Protection Row (Doze, CPU Lock, Release All)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoActionChip(
                label = if (isBatteryExempt) "Doze OK" else "Doze",
                icon = Icons.Rounded.Shield,
                active = isBatteryExempt,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.weight(1f),
            )
            KronoActionChip(
                label = if (wakeLockEnabled) "CPU Lock ON" else "CPU Lock",
                icon = Icons.Rounded.Memory,
                active = wakeLockEnabled,
                onClick = { onToggleWakeLock(!wakeLockEnabled) },
                modifier = Modifier.weight(1f),
            )
            if (browserState.pinnedCount > 0) {
                KronoActionChip(
                    label = "Libérer",
                    icon = Icons.Rounded.PowerSettingsNew,
                    active = true,
                    activeAccent = KronoColors.AlertTerracotta,
                    activeBg = KronoColors.AlertTerracottaDim,
                    onClick = onReleaseAllTasks,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
