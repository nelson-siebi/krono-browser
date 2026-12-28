package com.krono.browser.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoMetricCell
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoStatusTag
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics

@Composable
fun TaskControlSheetContent(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    wakeLockEnabled: Boolean,
    isBatteryExempt: Boolean,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onToggleDesktopModeCurrentTab: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSelectPinnedTab: (String) -> Unit,
    onReleaseAllTasks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedTab = browserState.selectedTab
    val pinnedTabs = browserState.pinnedTabs
    val mins = metrics.uptimeSeconds / 60
    val secs = metrics.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(mins, secs)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Centre de Contrôle Krono",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
            )

            KronoStatusTag(
                label = if (metrics.isServiceRunning) "SERVICE ACTIF" else "VEILLE",
                dotColor = if (metrics.isServiceRunning) KronoColors.ChronoAmber else KronoColors.InkMuted,
                containerColor = if (metrics.isServiceRunning) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated,
                contentColor = if (metrics.isServiceRunning) KronoColors.ChronoAmber else KronoColors.InkSecondary,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Instrument Telemetry Row (strict tabular-nums)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoMetricCell(
                label = "RAM PSS",
                value = "${metrics.totalPssMb} Mo",
                valueColor = KronoColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            KronoMetricCell(
                label = "Batterie",
                value = if (metrics.batteryPercent >= 0) {
                    "${metrics.batteryPercent}% (-${metrics.batteryDrainPercent}%)"
                } else {
                    "--%"
                },
                valueColor = KronoColors.SignalEmerald,
                modifier = Modifier.weight(1f),
            )
            KronoMetricCell(
                label = "Chrono",
                value = if (metrics.isServiceRunning) uptimeStr else "00:00",
                valueColor = if (metrics.isServiceRunning) KronoColors.ChronoAmber else KronoColors.InkMuted,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        KronoSectionHeader(title = "Modules Krono")
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoActionChip(
                label = "Extensions (.xpi)",
                icon = Icons.Filled.Bolt,
                active = false,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
            KronoActionChip(
                label = "Téléchargeur IDM",
                icon = Icons.Filled.Memory,
                active = false,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        KronoSectionHeader(title = "Système & Persistance")
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KronoActionChip(
                label = if (wakeLockEnabled) "CPU Lock ON" else "CPU Lock OFF",
                icon = Icons.Filled.Memory,
                active = wakeLockEnabled,
                onClick = { onToggleWakeLock(!wakeLockEnabled) },
                modifier = Modifier.weight(1f),
            )

            KronoActionChip(
                label = if (isBatteryExempt) "Doze: Exempté" else "Exclure Doze",
                icon = Icons.Filled.Shield,
                active = isBatteryExempt,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = onRequestBatteryExemption,
                modifier = Modifier.weight(1f),
            )
        }

        if (selectedTab != null && !selectedTab.isStartPage) {
            Spacer(Modifier.height(8.dp))
            KronoActionChip(
                label = if (selectedTab.isDesktopMode) {
                    "Mode PC (Desktop) : ACTIVÉ sur cet onglet"
                } else {
                    "Passer cet onglet en Mode PC (Colab, GitHub…)"
                },
                icon = Icons.Filled.DesktopWindows,
                active = selectedTab.isDesktopMode,
                onClick = onToggleDesktopModeCurrentTab,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(14.dp))
        KronoSectionHeader(
            title = "Sessions épinglées",
            trailing = "${pinnedTabs.size} EN COURS",
        )
        Spacer(Modifier.height(8.dp))

        if (pinnedTabs.isEmpty()) {
            Text(
                text = "Aucune tâche longue épinglée. Appuie sur l'éclair dans la barre du bas pour protéger un onglet (Colab, serveur, tableau de bord) en arrière-plan.",
                fontSize = 13.sp,
                color = KronoColors.InkSecondary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pinnedTabs.forEach { tab ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.SurfaceElevated)
                            .border(
                                1.dp,
                                KronoColors.ChronoAmber.copy(alpha = 0.4f),
                                RoundedCornerShape(KronoRadii.Control),
                            )
                            .clickable { onSelectPinnedTab(tab.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { tab.displayHost },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = KronoColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tab.displayHost,
                                style = KronoType.MonoData.copy(fontSize = 11.sp),
                                color = KronoColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "OUVRIR",
                            style = KronoType.MonoData.copy(fontSize = 11.sp),
                            color = KronoColors.ChronoAmber,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                KronoActionChip(
                    label = "Libérer toutes les tâches & arrêter le service",
                    icon = Icons.Filled.PowerSettingsNew,
                    active = true,
                    activeAccent = KronoColors.AlertTerracotta,
                    activeBg = KronoColors.AlertTerracottaDim,
                    onClick = onReleaseAllTasks,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
