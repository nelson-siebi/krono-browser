package com.krono.browser.feature.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.engine.DeviceUserAgentProfile
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics

/**
 * Minimal Carbon Graphite + Chrono Amber control sheet:
 * - Tier 1: Compact telemetry header (RAM, Battery, Uptime) + theme switch
 * - Tier 2: 4 essential controls (Long Task, Split Screen, Desktop Mode, Downloads)
 * - Tier 3: Quick navigation row (History, Extensions, AI, Settings)
 * - Tier 4: Collapsible "Plus d'outils" section for power tools, page actions, User-Agent & Doze/CPU guards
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
    val hasActivePage = focusedTab != null && !focusedTab.isStartPage
    val mins = metrics.uptimeSeconds / 60
    val secs = metrics.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(mins, secs)

    var showMoreTools by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        KronoSheetHandle()

        // 1. Calm Telemetry Header (Carbon Graphite surface + subtle hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Krono",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                )
                Spacer(Modifier.height(2.dp))
                val batPart = if (metrics.batteryPercent >= 0) "${metrics.batteryPercent}%" else "--%"
                val timePart = if (metrics.isServiceRunning) " · $uptimeStr" else ""
                val frozenPart = if (browserState.frozenTabs.isNotEmpty()) {
                    " · ${browserState.frozenTabs.size} gelé(s)"
                } else {
                    ""
                }
                Text(
                    text = "RAM ${metrics.totalPssMb} Mo · Bat $batPart$timePart$frozenPart",
                    style = KronoType.MonoData.copy(fontSize = 11.5.sp),
                    color = KronoColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.HairlineStrong, CircleShape)
                    .clickable(onClick = onToggleTheme),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Changer de thème",
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2. Essential 2x2 Grid (only the 4 daily actions, unified amber accent for active states)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EssentialActionCard(
                label = "Tâche longue",
                icon = Icons.Rounded.Bolt,
                active = isCurrentPinned,
                onClick = onTogglePinCurrentTab,
                modifier = Modifier.weight(1f),
            )
            EssentialActionCard(
                label = if (browserState.isSplitScreen) "Quitter split" else "Écran partagé",
                icon = Icons.Rounded.ViewAgenda,
                active = browserState.isSplitScreen,
                onClick = onToggleSplitScreen,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EssentialActionCard(
                label = "Mode PC",
                icon = Icons.Rounded.DesktopWindows,
                active = isDesktop,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.weight(1f),
            )
            EssentialActionCard(
                label = if (activeDownloadCount > 0) "Télécharg. ($activeDownloadCount)" else "Télécharg.",
                icon = Icons.Rounded.Download,
                active = activeDownloadCount > 0,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        // 3. Compact Quick Navigation Row (4 monochrome icons, zero clutter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(KronoColors.Surface)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(14.dp))
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            CompactNavTile(
                label = "Historique",
                icon = Icons.Rounded.History,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f),
            )
            CompactNavTile(
                label = "Extensions",
                icon = Icons.Rounded.Extension,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
            CompactNavTile(
                label = "IA",
                icon = Icons.Rounded.AutoAwesome,
                onClick = onOpenAi,
                modifier = Modifier.weight(1f),
            )
            CompactNavTile(
                label = "Paramètres",
                icon = Icons.Rounded.Settings,
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        // 4. Collapsible "Plus d'outils" Drawer (keeps the sheet calm by default!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (showMoreTools) KronoColors.SurfaceElevated else Color.Transparent)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                .clickable { showMoreTools = !showMoreTools }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Plus d’outils",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
            )
            Icon(
                imageVector = if (showMoreTools) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = KronoColors.InkSecondary,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(
            visible = showMoreTools,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionMicroLabel("SESSIONS & MÉDIAS")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactNavTile(
                        label = "Privée",
                        icon = Icons.Rounded.PrivacyTip,
                        active = focusedTab?.isPrivate == true,
                        onClick = onNewPrivateTab,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(vertical = 8.dp),
                    )
                    CompactNavTile(
                        label = "Session 2",
                        icon = Icons.Rounded.SwitchAccount,
                        active = focusedTab?.sessionProfile?.contextId != null,
                        onClick = onNewIsolatedSessionTab,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(vertical = 8.dp),
                    )
                    CompactNavTile(
                        label = "2e fenêtre",
                        icon = Icons.Rounded.OpenInNew,
                        onClick = onOpenSecondWindow,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(vertical = 8.dp),
                    )
                    CompactNavTile(
                        label = "IzyDL",
                        icon = Icons.Rounded.Movie,
                        onClick = onOpenIzyDownloader,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(vertical = 8.dp),
                    )
                }

                if (hasActivePage) {
                    SectionMicroLabel("PAGE ACTIVE")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactNavTile(
                            label = "PDF",
                            icon = Icons.Rounded.PictureAsPdf,
                            onClick = onSavePageAsPdf,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                                .padding(vertical = 8.dp),
                        )
                        CompactNavTile(
                            label = "PWA",
                            icon = Icons.Rounded.InstallMobile,
                            onClick = onInstallPwa,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                                .padding(vertical = 8.dp),
                        )
                        CompactNavTile(
                            label = "Partager",
                            icon = Icons.Rounded.Share,
                            onClick = onSharePage,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                                .padding(vertical = 8.dp),
                        )
                        CompactNavTile(
                            label = "Traduire",
                            icon = Icons.Rounded.Translate,
                            onClick = onTranslatePage,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                                .padding(vertical = 8.dp),
                        )
                    }

                    SectionMicroLabel("IDENTITÉ APPAREIL")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DeviceUserAgentProfile.entries.forEach { profile ->
                            val selected = focusedTab?.userAgentProfile == profile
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
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                                    modifier = Modifier.size(15.dp),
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

                SectionMicroLabel("PROTECTION ARRIÈRE-PLAN")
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
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SectionMicroLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = KronoColors.InkMuted,
        modifier = Modifier.padding(start = 2.dp),
    )
}

@Composable
private fun EssentialActionCard(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) KronoColors.ChronoAmberDim else KronoColors.Surface)
            .border(
                1.dp,
                if (active) KronoColors.ChronoAmber.copy(alpha = 0.6f) else KronoColors.Hairline,
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) KronoColors.ChronoAmber else KronoColors.SurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF111318) else KronoColors.InkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) KronoColors.ChronoAmber else KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactNavTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) KronoColors.ChronoAmber else KronoColors.InkSecondary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) KronoColors.ChronoAmber else KronoColors.InkPrimary,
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
            .background(if (active) accent.copy(alpha = 0.14f) else KronoColors.Surface)
            .border(
                1.dp,
                if (active) accent.copy(alpha = 0.5f) else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Pill),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accent else KronoColors.InkSecondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) accent else KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
