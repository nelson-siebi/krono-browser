package com.krono.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.SpeedDialBookmark

/**
 * Flagship v2 Zero-RAM Start Page with persisted custom Speed Dial bookmarks,
 * Live Now Bar widget, live IDM download widget, and recent browsing history.
 */
@Composable
fun KronoStartPage(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onAddBookmark: (label: String, url: String) -> Unit,
    onOpenWorkspace: (url: String, desktopMode: Boolean) -> Unit,
    onSelectPinnedTab: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onFocusOmnibar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pinnedTab = browserState.pinnedTabs.firstOrNull()
    val ambientAccent = KronoColors.ChronoAmber.copy(alpha = 0.18f)
    val canvasColor = KronoColors.Canvas
    var showAddDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .background(
                Brush.radialGradient(
                    colors = listOf(ambientAccent, Color.Transparent),
                    center = Offset(500f, -120f),
                    radius = 900f,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 104.dp),
        ) {
            // 1. Brand Greeting + Live RAM Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFF9F2E), Color(0xFFFF6B2B)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "K",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF111111),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Krono",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = KronoColors.InkPrimary,
                    )
                }

                KronoPillBadge(
                    text = "${metrics.totalPssMb} Mo • ${browserState.frozenTabs.size} gelé(s)",
                    containerColor = KronoColors.SignalEmeraldDim,
                    contentColor = KronoColors.SignalEmerald,
                )
            }

            Spacer(Modifier.height(20.dp))

            // 2. Live Now Bar Widget
            if (pinnedTab != null) {
                val mins = metrics.uptimeSeconds / 60
                val secs = metrics.uptimeSeconds % 60
                val timerStr = "%02d:%02d".format(mins, secs)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Card))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.4f), RoundedCornerShape(KronoRadii.Card))
                        .clickable { onSelectPinnedTab(pinnedTab.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KronoColors.ChronoAmberDim),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pinnedTab.title.ifBlank { pinnedTab.displayHost },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val extra = if (pinnedTab.isDesktopMode) " • Mode PC" else ""
                        Text(
                            text = "Tâche longue active$extra",
                            fontSize = 11.5.sp,
                            color = KronoColors.InkSecondary,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    KronoPillBadge(
                        text = timerStr,
                        containerColor = KronoColors.ChronoAmberDim,
                        contentColor = KronoColors.ChronoAmber,
                    )
                }
                Spacer(Modifier.height(20.dp))
            }

            // 3. Customizable 4-Column Speed Dial Squircle Grid
            val dialItems: List<SpeedDialBookmark?> = bookmarks + null // null = "+ Ajouter"
            val rows = dialItems.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (entry != null) {
                                            onOpenWorkspace(entry.url, entry.desktopMode)
                                        } else {
                                            showAddDialog = true
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val tileColor = if (entry != null) Color(entry.colorHex) else KronoColors.SurfaceElevated
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(KronoRadii.Squircle))
                                        .background(tileColor)
                                        .border(
                                            BorderStroke(1.dp, KronoColors.Hairline),
                                            RoundedCornerShape(KronoRadii.Squircle),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry?.badge ?: "+",
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry != null) Color.White else KronoColors.InkSecondary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = entry?.label ?: "Ajouter",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = KronoColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 4. Live IDM Download Widget
            if (activeDownload != null) {
                Spacer(Modifier.height(22.dp))
                val pct = (activeDownload.progressFraction * 100f).toInt()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Surface))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Surface))
                        .clickable(onClick = onOpenDownloads)
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Téléchargement • ${activeDownload.segments.size.coerceAtLeast(1)} seg.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.InkPrimary,
                        )
                        Text(
                            text = if (activeDownload.status == DownloadStatus.RUNNING) "$pct% • Actif" else "$pct% • ${activeDownload.status.name}",
                            style = KronoType.MonoData,
                            color = KronoColors.SignalEmerald,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = activeDownload.fileName,
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeDownload.segments.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            activeDownload.segments.forEach { seg ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(KronoColors.SurfacePressed),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(seg.progressFraction)
                                            .fillMaxHeight()
                                            .background(
                                                if (seg.isComplete) KronoColors.SignalEmerald else KronoColors.ChronoAmber,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Recent Browsing History (Persisted on disk)
            if (recentHistory.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                KronoSectionHeader(
                    title = "Récents",
                    trailing = "${recentHistory.size}",
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentHistory.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KronoRadii.Control))
                                .background(KronoColors.Surface)
                                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                                .clickable { onOpenWorkspace(entry.url, false) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = KronoColors.InkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = KronoColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.url.removePrefix("https://").removePrefix("http://"),
                                    fontSize = 11.sp,
                                    color = KronoColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var titleDraft by remember { mutableStateOf("") }
        var urlDraft by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = KronoColors.Surface,
            titleContentColor = KronoColors.InkPrimary,
            title = { Text("Ajouter un raccourci", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogInput(value = titleDraft, onValueChange = { titleDraft = it }, placeholder = "Nom (ex: Mon Serveur)")
                    DialogInput(value = urlDraft, onValueChange = { urlDraft = it }, placeholder = "URL (ex: https://…)")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (titleDraft.isNotBlank() && urlDraft.isNotBlank()) {
                            onAddBookmark(titleDraft.trim(), urlDraft.trim())
                            showAddDialog = false
                        }
                    },
                ) {
                    Text("Ajouter", color = KronoColors.ChronoAmber, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Annuler", color = KronoColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun DialogInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(KronoColors.SurfaceElevated)
            .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.5.sp),
            cursorBrush = SolidColor(KronoColors.ChronoAmber),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(text = placeholder, fontSize = 13.sp, color = KronoColors.InkMuted)
                }
                inner()
            },
        )
    }
}
