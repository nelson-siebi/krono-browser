package com.krono.browser.feature.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoTab
import com.krono.browser.core.engine.TabLifecycleState

@Composable
fun TabManagerSheetContent(
    browserState: KronoBrowserState,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onFreezeTab: (String) -> Unit,
    onFreezeAllBackground: () -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pinned = browserState.pinnedTabs
    val active = browserState.activeStandardTabs
    val frozen = browserState.frozenTabs

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Sheet Header & Global Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Onglets & Mémoire",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "${pinned.size} épinglé(s) • ${browserState.inMemorySessionCount} en RAM • ${frozen.size} gelé(s)",
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = KronoColors.InkSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val canFreezeAny = active.any {
                    it.id != browserState.selectedTabId && !it.isStartPage
                }
                if (canFreezeAny) {
                    KronoActionChip(
                        label = "Geler autres",
                        icon = Icons.Filled.AcUnit,
                        active = false,
                        onClick = onFreezeAllBackground,
                    )
                }
                KronoActionChip(
                    label = "Nouveau",
                    icon = Icons.Filled.Add,
                    active = true,
                    activeAccent = KronoColors.ChronoAmber,
                    activeBg = KronoColors.ChronoAmberDim,
                    onClick = onNewTab,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pinned.isNotEmpty()) {
                item {
                    KronoSectionHeader(
                        title = "Tâches longues (Protégées en RAM)",
                        trailing = "${pinned.size} ACTIF",
                    )
                }
                items(pinned, key = { it.id }) { tab ->
                    TabLedgerRow(
                        tab = tab,
                        isSelected = tab.id == browserState.selectedTabId,
                        onSelect = { onSelectTab(tab.id) },
                        onTogglePin = { onTogglePinTab(tab.id) },
                        onFreeze = null,
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }

            if (active.isNotEmpty()) {
                item {
                    KronoSectionHeader(
                        title = "Onglets standards",
                        trailing = "${active.size}",
                    )
                }
                items(active, key = { it.id }) { tab ->
                    TabLedgerRow(
                        tab = tab,
                        isSelected = tab.id == browserState.selectedTabId,
                        onSelect = { onSelectTab(tab.id) },
                        onTogglePin = if (tab.isStartPage) null else {
                            { onTogglePinTab(tab.id) }
                        },
                        onFreeze = if (tab.isStartPage || tab.id == browserState.selectedTabId) null else {
                            { onFreezeTab(tab.id) }
                        },
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }

            if (frozen.isNotEmpty()) {
                item {
                    KronoSectionHeader(
                        title = "Onglets gelés (0 Mo RAM)",
                        trailing = "${frozen.size} VEILLE",
                    )
                }
                items(frozen, key = { it.id }) { tab ->
                    TabLedgerRow(
                        tab = tab,
                        isSelected = tab.id == browserState.selectedTabId,
                        onSelect = { onSelectTab(tab.id) },
                        onTogglePin = { onTogglePinTab(tab.id) },
                        onFreeze = null,
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TabLedgerRow(
    tab: KronoTab,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onFreeze: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val accentColor = when (tab.lifecycleState) {
        TabLifecycleState.PINNED_LONG_TASK -> KronoColors.ChronoAmber
        TabLifecycleState.ACTIVE -> if (isSelected) KronoColors.SignalEmerald else KronoColors.HairlineStrong
        TabLifecycleState.FROZEN -> KronoColors.FrozenAsh
    }
    val rowBg = if (isSelected) KronoColors.SurfacePressed else KronoColors.SurfaceElevated
    val borderColor = if (isSelected) accentColor.copy(alpha = 0.7f) else KronoColors.Hairline

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(rowBg)
            .border(1.dp, borderColor, RoundedCornerShape(KronoRadii.Control))
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left vertical state rail (2dp precision indicator)
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
        )

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tab.title.ifBlank { tab.displayHost },
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (tab.isFrozen) KronoColors.InkSecondary else KronoColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tab.isDesktopMode) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.DesktopWindows,
                        contentDescription = "Mode PC",
                        tint = KronoColors.InkMuted,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text(
                text = if (tab.isFrozen) "${tab.displayHost} • GELÉ (0 Mo)" else tab.displayHost,
                style = KronoType.MonoData.copy(fontSize = 11.sp),
                color = if (tab.isPinned) KronoColors.ChronoAmber else KronoColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (onFreeze != null) {
            IconButton(onClick = onFreeze, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.AcUnit,
                    contentDescription = "Geler l'onglet",
                    tint = KronoColors.InkSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        if (onTogglePin != null) {
            IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = if (tab.isPinned) "Retirer de Tâche Longue" else "Épingler en Tâche Longue",
                    tint = if (tab.isPinned) KronoColors.ChronoAmber else KronoColors.InkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Fermer l'onglet",
                tint = KronoColors.InkMuted,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
