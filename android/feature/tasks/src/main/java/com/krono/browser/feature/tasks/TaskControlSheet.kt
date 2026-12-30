package com.krono.browser.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSheetHandle
import com.krono.browser.core.engine.DeviceUserAgentProfile
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics

/**
 * Flagship Arc / iOS Control Center inspired Krono Menu:
 * - Telemetry Glass Header with live RAM, Battery, Uptime & quick Theme switch
 * - Medallion Squircle Action Grid with color-coded icon accents
 * - Visual Multi-Device User-Agent Selector (Android / Windows / macOS / iPhone / iPad)
 * - System Protection Controls (Doze, CPU Lock, Release All)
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
    onNewPrivateTab: () -> Unit = {},
    onNewIsolatedSessionTab: () -> Unit = {},
    onOpenSecondWindow: () -> Unit = {},
    onSavePageAsPdf: () -> Unit = {},
    onInstallPwa: () -> Unit = {},
    onSharePage: () -> Unit = {},
    onTranslatePage: () -> Unit = {},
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
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        KronoSheetHandle()

        // 1. Telemetry Glass Header Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF2563EB).copy(alpha = 0.14f),
                            Color(0xFF06B6D4).copy(alpha = 0.10f),
                        ),
                    ),
                )
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Centre de contrôle Krono",
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                Spacer(Modifier.height(3.dp))
                val batPart = if (metrics.batteryPercent >= 0) "${metrics.batteryPercent}%" else "--%"
                val timePart = if (metrics.isServiceRunning) " • $uptimeStr" else ""
                Text(
                    text = "RAM ${metrics.totalPssMb} Mo • Batterie $batPart$timePart",
                    fontSize = 12.sp,
                    color = KronoColors.InkSecondary,
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, CircleShape)
                    .clickable(onClick = onToggleTheme),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Changer de thème",
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2. Flagship Medallion Action Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MenuMedallionTile(
                label = "Tâche Longue",
                icon = Icons.Rounded.Bolt,
                accent = Color(0xFFF59E0B),
                active = isCurrentPinned,
                onClick = onTogglePinCurrentTab,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = if (browserState.isSplitScreen) "Quitter Split" else "Écran partagé",
                icon = Icons.Rounded.ViewAgenda,
                accent = Color(0xFF06B6D4),
                active = browserState.isSplitScreen,
                onClick = onToggleSplitScreen,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "Mode PC",
                icon = Icons.Rounded.DesktopWindows,
                accent = Color(0xFF3B82F6),
                active = isDesktop,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MenuMedallionTile(
                label = "Nav. Privée",
                icon = Icons.Rounded.PrivacyTip,
                accent = Color(0xFFA855F7),
                active = focusedTab?.isPrivate == true,
                onClick = onNewPrivateTab,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "Session 2",
                icon = Icons.Rounded.SwitchAccount,
                accent = Color(0xFF06B6D4),
                active = focusedTab?.sessionProfile?.contextId != null,
                onClick = onNewIsolatedSessionTab,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "2e Fenêtre",
                icon = Icons.Rounded.OpenInNew,
                accent = Color(0xFF10B981),
                active = false,
                onClick = onOpenSecondWindow,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MenuMedallionTile(
                label = "IzyDownloader",
                icon = Icons.Rounded.Movie,
                accent = Color(0xFF4F46E5),
                active = false,
                onClick = onOpenIzyDownloader,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = if (activeDownloadCount > 0) "IDM ($activeDownloadCount)" else "Télécharg.",
                icon = Icons.Rounded.Download,
                accent = Color(0xFF10B981),
                active = activeDownloadCount > 0,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "Assistant IA",
                icon = Icons.Rounded.AutoAwesome,
                accent = Color(0xFF8B5CF6),
                active = false,
                onClick = onOpenAi,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MenuMedallionTile(
                label = "Extensions",
                icon = Icons.Rounded.Extension,
                accent = Color(0xFF0EA5E9),
                active = false,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "Historique",
                icon = Icons.Rounded.History,
                accent = Color(0xFF64748B),
                active = false,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f),
            )
            MenuMedallionTile(
                label = "Paramètres",
                icon = Icons.Rounded.Settings,
                accent = Color(0xFF6366F1),
                active = false,
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }

        // 3. Page Actions (Save as PDF / Print, Install PWA, Share Page) & Multi-Device User-Agent Strip
        if (focusedTab != null && !focusedTab.isStartPage) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuMedallionTile(
                    label = "Page PDF",
                    icon = Icons.Rounded.PictureAsPdf,
                    accent = Color(0xFFEF4444),
                    active = false,
                    onClick = onSavePageAsPdf,
                    modifier = Modifier.weight(1f),
                )
                MenuMedallionTile(
                    label = "Installer PWA",
                    icon = Icons.Rounded.InstallMobile,
                    accent = Color(0xFF10B981),
                    active = false,
                    onClick = onInstallPwa,
                    modifier = Modifier.weight(1f),
                )
                MenuMedallionTile(
                    label = "Partager",
                    icon = Icons.Rounded.Share,
                    accent = Color(0xFF38BDF8),
                    active = false,
                    onClick = onSharePage,
                    modifier = Modifier.weight(1f),
                )
                MenuMedallionTile(
                    label = "Traduire FR",
                    icon = androidx.compose.material.icons.Icons.Rounded.Translate,
                    accent = Color(0xFF8B5CF6),
                    active = false,
                    onClick = onTranslatePage,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "IDENTITÉ APPAREIL (USER-AGENT)",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = KronoColors.InkMuted,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeviceUserAgentProfile.entries.forEach { profile ->
                    val selected = focusedTab.userAgentProfile == profile
                    val icon = when (profile) {
                        DeviceUserAgentProfile.ANDROID_MOBILE -> Icons.Rounded.PhoneAndroid
                        DeviceUserAgentProfile.WINDOWS_DESKTOP -> Icons.Rounded.DesktopWindows
                        DeviceUserAgentProfile.MACOS_DESKTOP -> Icons.Rounded.LaptopMac
                        DeviceUserAgentProfile.IPHONE_IOS -> Icons.Rounded.PhoneIphone
                        DeviceUserAgentProfile.IPAD_TABLET -> Icons.Rounded.TabletMac
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(if (selected) KronoColors.ChronoAmberDim else KronoColors.Surface)
                            .border(
                                1.dp,
                                if (selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                RoundedCornerShape(KronoRadii.Pill),
                            )
                            .clickable { onSelectUserAgentProfile(profile) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = profile.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 4. System Protection Bar (Doze, CPU Lock, Release All)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SystemGuardPill(
                label = if (isBatteryExempt) "Doze OK" else "Doze",
                icon = Icons.Rounded.Shield,
                active = isBatteryExempt,
                accent = KronoColors.SignalEmerald,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.weight(1f),
            )
            SystemGuardPill(
                label = if (wakeLockEnabled) "CPU Lock ON" else "CPU Lock",
                icon = Icons.Rounded.Memory,
                active = wakeLockEnabled,
                accent = KronoColors.ChronoAmber,
                onClick = { onToggleWakeLock(!wakeLockEnabled) },
                modifier = Modifier.weight(1f),
            )
            if (browserState.pinnedCount > 0) {
                SystemGuardPill(
                    label = "Libérer",
                    icon = Icons.Rounded.PowerSettingsNew,
                    active = true,
                    accent = KronoColors.AlertTerracotta,
                    onClick = onReleaseAllTasks,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MenuMedallionTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else KronoColors.Surface)
            .border(
                1.dp,
                if (active) accent.copy(alpha = 0.65f) else KronoColors.Hairline,
                RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(if (active) accent else accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else accent,
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) accent else KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SystemGuardPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Pill))
            .background(if (active) accent.copy(alpha = 0.15f) else KronoColors.Surface)
            .border(
                1.dp,
                if (active) accent.copy(alpha = 0.55f) else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Pill),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accent else KronoColors.InkSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) accent else KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
