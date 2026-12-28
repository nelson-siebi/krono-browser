package com.krono.browser.feature.tabs

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoFavicon
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSheetHandle
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoTab
import com.krono.browser.core.engine.TabLifecycleState
import kotlin.math.abs

private enum class TabFilter {
    ALL,
    PINNED,
    FROZEN,
    RECENT,
}

@Composable
fun TabManagerSheetContent(
    browserState: KronoBrowserState,
    thumbnails: Map<String, Bitmap>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onFreezeTab: (String) -> Unit,
    onFreezeAllBackground: () -> Unit,
    onCloseTabsBulk: (Set<String>) -> Unit = {},
    onFreezeTabsBulk: (Set<String>) -> Unit = {},
    onReopenClosedTab: (String) -> Unit = {},
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf(TabFilter.ALL) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val displayedTabs = when (filter) {
        TabFilter.ALL -> browserState.tabs
        TabFilter.PINNED -> browserState.pinnedTabs
        TabFilter.FROZEN -> browserState.frozenTabs
        TabFilter.RECENT -> emptyList()
    }

    val canFreezeAny = browserState.activeStandardTabs.any {
        it.id != browserState.selectedTabId && !it.isStartPage
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        KronoSheetHandle()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectionMode) "${selectedIds.size} sélectionné(s)" else "Onglets",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "${browserState.pinnedCount} tâche(s) • ${browserState.inMemorySessionCount} en RAM • ${browserState.frozenTabs.size} gelé(s)",
                    fontSize = 11.5.sp,
                    color = KronoColors.InkSecondary,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (filter != TabFilter.RECENT) {
                    KronoActionChip(
                        label = if (selectionMode) "Terminer" else "Sélect.",
                        icon = Icons.Rounded.Checklist,
                        active = selectionMode,
                        onClick = {
                            selectionMode = !selectionMode
                            selectedIds = emptySet()
                        },
                    )
                }
                if (!selectionMode && canFreezeAny && filter != TabFilter.RECENT) {
                    KronoActionChip(
                        label = "Geler",
                        icon = Icons.Rounded.AcUnit,
                        active = true,
                        activeAccent = KronoColors.FrozenIce,
                        activeBg = KronoColors.FrozenIceDim,
                        onClick = onFreezeAllBackground,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (filter == TabFilter.RECENT) {
            if (browserState.recentlyClosedTabs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Aucun onglet fermé récemment.",
                        fontSize = 13.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    lazyItems(browserState.recentlyClosedTabs, key = { it.id }) { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KronoRadii.Card))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
                                .clickable { onReopenClosedTab(rec.id) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KronoFavicon(
                                urlOrHost = rec.url,
                                fallbackBadge = rec.title.firstOrNull()?.uppercaseChar()?.toString() ?: "K",
                                fallbackColor = monogramColor(rec.url),
                                size = 32.dp,
                                cornerRadius = 9.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KronoColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = rec.url,
                                    fontSize = 11.5.sp,
                                    color = KronoColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = "Rouvrir",
                                tint = KronoColors.ChronoAmber,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        } else if (displayedTabs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when (filter) {
                        TabFilter.PINNED -> "Aucun onglet épinglé en Tâche Longue."
                        TabFilter.FROZEN -> "Aucun onglet gelé pour le moment."
                        else -> "Aucun onglet ouvert."
                    },
                    fontSize = 13.sp,
                    color = KronoColors.InkSecondary,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(displayedTabs, key = { it.id }) { tab ->
                    val isMultiChecked = tab.id in selectedIds
                    VisualTabCard(
                        tab = tab,
                        thumbnail = thumbnails[tab.id],
                        isSelected = tab.id == browserState.selectedTabId,
                        selectionMode = selectionMode,
                        isChecked = isMultiChecked,
                        onSelect = {
                            if (selectionMode) {
                                selectedIds = if (isMultiChecked) selectedIds - tab.id else selectedIds + tab.id
                            } else {
                                onSelectTab(tab.id)
                            }
                        },
                        onTogglePin = if (tab.isStartPage || selectionMode) null else {
                            { onTogglePinTab(tab.id) }
                        },
                        onFreeze = if (selectionMode || tab.isStartPage || tab.isPinned || tab.isFrozen || tab.id == browserState.selectedTabId) null else {
                            { onFreezeTab(tab.id) }
                        },
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KronoActionChip(
                    label = "Geler (${selectedIds.size})",
                    icon = Icons.Rounded.AcUnit,
                    active = selectedIds.isNotEmpty(),
                    activeAccent = KronoColors.FrozenIce,
                    activeBg = KronoColors.FrozenIceDim,
                    onClick = {
                        if (selectedIds.isNotEmpty()) {
                            onFreezeTabsBulk(selectedIds)
                            selectedIds = emptySet()
                            selectionMode = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                KronoActionChip(
                    label = "Fermer (${selectedIds.size})",
                    icon = Icons.Rounded.DeleteOutline,
                    active = selectedIds.isNotEmpty(),
                    activeAccent = KronoColors.AlertTerracotta,
                    activeBg = KronoColors.AlertTerracottaDim,
                    onClick = {
                        if (selectedIds.isNotEmpty()) {
                            onCloseTabsBulk(selectedIds)
                            selectedIds = emptySet()
                            selectionMode = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterSegmentPill(
                        label = "Tous (${browserState.tabs.size})",
                        selected = filter == TabFilter.ALL,
                        onClick = { filter = TabFilter.ALL },
                        modifier = Modifier.weight(1f),
                    )
                    FilterSegmentPill(
                        label = "⚡ ${browserState.pinnedCount}",
                        selected = filter == TabFilter.PINNED,
                        onClick = { filter = TabFilter.PINNED },
                        modifier = Modifier.weight(0.75f),
                    )
                    FilterSegmentPill(
                        label = "❄ ${browserState.frozenTabs.size}",
                        selected = filter == TabFilter.FROZEN,
                        onClick = { filter = TabFilter.FROZEN },
                        modifier = Modifier.weight(0.75f),
                    )
                    FilterSegmentPill(
                        label = "↺ ${browserState.recentlyClosedTabs.size}",
                        selected = filter == TabFilter.RECENT,
                        onClick = { filter = TabFilter.RECENT },
                        modifier = Modifier.weight(0.75f),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(KronoColors.ChronoAmber)
                        .clickable(onClick = onNewTab),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Nouvel onglet",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun FilterSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Pill))
            .background(if (selected) KronoColors.InkPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) KronoColors.Canvas else KronoColors.InkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun VisualTabCard(
    tab: KronoTab,
    thumbnail: Bitmap?,
    isSelected: Boolean,
    selectionMode: Boolean = false,
    isChecked: Boolean = false,
    onSelect: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onFreeze: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val borderColor = when {
        selectionMode && isChecked -> KronoColors.ChronoAmber
        tab.isPinned -> KronoColors.ChronoAmber.copy(alpha = 0.75f)
        isSelected -> KronoColors.SignalEmerald.copy(alpha = 0.75f)
        else -> KronoColors.Hairline
    }
    val favColor = remember(tab.displayHost) { monogramColor(tab.displayHost) }
    val favLetter = tab.displayHost.firstOrNull()?.uppercaseChar()?.toString() ?: "K"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (tab.isFrozen) 0.76f else 1f)
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.Surface)
            .border(1.dp, borderColor, RoundedCornerShape(KronoRadii.Card))
            .clickable(onClick = onSelect),
    ) {
        // Header with real website Favicon + Title + Close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KronoFavicon(
                urlOrHost = tab.url.ifBlank { tab.displayHost },
                fallbackBadge = favLetter,
                fallbackColor = favColor,
                size = 20.dp,
                cornerRadius = 6.dp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = tab.title.ifBlank { tab.displayHost },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selectionMode) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Sélectionner",
                    tint = if (isChecked) KronoColors.ChronoAmber else KronoColors.HairlineStrong,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(20.dp),
                )
            } else {
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fermer",
                        tint = KronoColors.InkMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Real Captured Webpage Preview OR Clean Host Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .background(KronoColors.SurfaceElevated),
        ) {
            if (thumbnail != null && !thumbnail.isRecycled) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = tab.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            ),
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Text(
                        text = tab.displayHost,
                        fontSize = 11.sp,
                        color = KronoColors.InkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Bottom Overlay: Status Badge + Quick Pin/Freeze Buttons
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (tab.lifecycleState) {
                    TabLifecycleState.PINNED_LONG_TASK -> KronoPillBadge(
                        text = if (tab.isDesktopMode) "⚡ PC" else "⚡ Actif",
                        containerColor = KronoColors.ChronoAmberDim,
                        contentColor = KronoColors.ChronoAmber,
                    )
                    TabLifecycleState.FROZEN -> KronoPillBadge(
                        text = "❄ 0 Mo",
                        containerColor = KronoColors.FrozenIceDim,
                        contentColor = KronoColors.FrozenIce,
                    )
                    TabLifecycleState.ACTIVE -> KronoPillBadge(
                        text = if (tab.isStartPage) "Accueil" else "En RAM",
                        containerColor = KronoColors.SignalEmeraldDim,
                        contentColor = KronoColors.SignalEmerald,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (onFreeze != null) {
                        IconButton(onClick = onFreeze, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.AcUnit,
                                contentDescription = "Geler",
                                tint = KronoColors.FrozenIce,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    if (onTogglePin != null) {
                        IconButton(onClick = onTogglePin, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Tâche Longue",
                                tint = if (tab.isPinned) KronoColors.ChronoAmber else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun monogramColor(host: String): Color {
    val palette = listOf(
        Color(0xFFE37400),
        Color(0xFF10A37F),
        Color(0xFF3B82F6),
        Color(0xFF6366F1),
        Color(0xFFD946EF),
        Color(0xFF0EA5E9),
        Color(0xFFEF4444),
    )
    return palette[abs(host.hashCode()) % palette.size]
}
