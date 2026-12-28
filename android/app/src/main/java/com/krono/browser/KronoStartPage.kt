package com.krono.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoFavicon
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.SearchEngine
import com.krono.browser.core.storage.SpeedDialBookmark

/**
 * Upgraded Krono Start Page:
 * - Official Krono app logo + Top Menu Bar linking to dedicated full-screen pages
 * - Prominent TOP Search Bar (Google by default) with explicit Go button, leaving lower space for future feed/announcements
 * - Real high-res website favicons in the 4-column Speed Dial
 * - Live Now Bar widget & IDM Download widget
 */
@Composable
fun KronoStartPage(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    searchEngine: SearchEngine,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onSearchOrNavigate: (String) -> Unit,
    onAddBookmark: (label: String, url: String) -> Unit,
    onOpenWorkspace: (url: String, desktopMode: Boolean) -> Unit,
    onSelectPinnedTab: (String) -> Unit,
    onOpenHistoryPage: () -> Unit,
    onOpenDownloadsPage: () -> Unit,
    onOpenIzyDownloaderPage: () -> Unit = {},
    onOpenExtensionsPage: () -> Unit,
    onOpenSettingsPage: () -> Unit,
    updateState: KronoUpdateState? = null,
    onStartUpdate: () -> Unit = {},
    onInstallUpdate: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pinnedTab = browserState.pinnedTabs.firstOrNull()
    val ambientAccent = KronoColors.ChronoAmber.copy(alpha = 0.16f)
    val canvasColor = KronoColors.Canvas
    val focusManager = LocalFocusManager.current
    var searchQuery by remember { mutableStateOf("") }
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
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        ) {
            // 1. Top Header with Official Krono Logo + Real Full-Screen Menu Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.mipmap.ic_launcher),
                        contentDescription = "Logo Krono",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "Krono",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = KronoColors.InkPrimary,
                    )
                }

                // Top Menu Icons linking directly to dedicated full-screen pages
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onOpenIzyDownloaderPage, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = "IzyDownloader Vidéos Sociales",
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpenHistoryPage, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Historique",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpenDownloadsPage, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Téléchargements IDM",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpenExtensionsPage, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Extension,
                            contentDescription = "Extensions",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpenSettingsPage, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Paramètres avancés",
                            tint = KronoColors.InkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 2. Prominent TOP Search Bar (Google by default + explicit Go button)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(KronoRadii.Pill))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = KronoColors.InkPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (searchQuery.isNotBlank()) {
                                focusManager.clearFocus()
                                val q = searchQuery
                                searchQuery = ""
                                onSearchOrNavigate(q)
                            }
                        },
                        onGo = {
                            if (searchQuery.isNotBlank()) {
                                focusManager.clearFocus()
                                val q = searchQuery
                                searchQuery = ""
                                onSearchOrNavigate(q)
                            }
                        },
                    ),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Rechercher sur ${searchEngine.displayName} ou URL…",
                                fontSize = 14.sp,
                                color = KronoColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (searchQuery.isNotBlank()) KronoColors.ChronoAmber else KronoColors.SurfaceElevated,
                        )
                        .clickable {
                            if (searchQuery.isNotBlank()) {
                                focusManager.clearFocus()
                                val q = searchQuery
                                searchQuery = ""
                                onSearchOrNavigate(q)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Lancer la recherche",
                        tint = if (searchQuery.isNotBlank()) Color(0xFF111111) else KronoColors.InkMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // 2.5 In-App Update Available Banner
            val availableUpdate = updateState?.availableUpdate
            val readyApk = updateState?.readyToInstallApkPath
            if (availableUpdate != null && updateState.bannerDismissed.not()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Card))
                        .background(KronoColors.SignalEmeraldDim)
                        .border(1.dp, KronoColors.SignalEmerald.copy(alpha = 0.45f), RoundedCornerShape(KronoRadii.Card))
                        .clickable {
                            if (readyApk != null) onInstallUpdate(readyApk)
                            else if (updateState.activeDownloadTaskId == null) onStartUpdate()
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = KronoColors.SignalEmerald,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (readyApk != null) {
                                "Krono ${availableUpdate.tagName} prêt à installer"
                            } else if (updateState.activeDownloadTaskId != null) {
                                "Téléchargement de Krono ${availableUpdate.tagName}…"
                            } else {
                                "Mise à jour Krono ${availableUpdate.tagName} disponible"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.SignalEmerald,
                        )
                        Text(
                            text = if (readyApk != null) {
                                "Appuie ici pour installer maintenant"
                            } else {
                                "Mise à jour directe dans l'app (ABI ${KronoUpdateManager.preferredAbiTag()})"
                            },
                            fontSize = 11.5.sp,
                            color = KronoColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (readyApk != null) "Installer" else "Mettre à jour",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = KronoColors.SignalEmerald,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 3. Live Now Bar Widget (active long-running task)
            if (pinnedTab != null) {
                val mins = metrics.uptimeSeconds / 60
                val secs = metrics.uptimeSeconds % 60
                val timerStr = "%02d:%02d".format(mins, secs)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Card))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.45f), RoundedCornerShape(KronoRadii.Card))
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
                Spacer(Modifier.height(18.dp))
            }

            // 4. Customizable 4-Column Speed Dial with Real Website Favicons
            val dialItems: List<SpeedDialBookmark?> = bookmarks + null
            val rows = dialItems.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                if (entry != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(KronoRadii.Squircle))
                                            .background(KronoColors.Surface)
                                            .border(
                                                BorderStroke(1.dp, KronoColors.Hairline),
                                                RoundedCornerShape(KronoRadii.Squircle),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        KronoFavicon(
                                            urlOrHost = entry.url,
                                            fallbackBadge = entry.badge,
                                            fallbackColor = Color(entry.colorHex),
                                            size = 34.dp,
                                            cornerRadius = 10.dp,
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(KronoRadii.Squircle))
                                            .background(KronoColors.SurfaceElevated)
                                            .border(
                                                BorderStroke(1.dp, KronoColors.Hairline),
                                                RoundedCornerShape(KronoRadii.Squircle),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "+",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = KronoColors.InkSecondary,
                                        )
                                    }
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

            // 5. Live IDM Download Widget
            if (activeDownload != null) {
                Spacer(Modifier.height(20.dp))
                val pct = (activeDownload.progressFraction * 100f).toInt()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KronoRadii.Surface))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Surface))
                        .clickable(onClick = onOpenDownloadsPage)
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

            // 6. Recent History Preview (with link to full History page)
            if (recentHistory.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KronoSectionHeader(title = "Récents", modifier = Modifier.weight(1f))
                    Text(
                        text = "Tout voir →",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.ChronoAmber,
                        modifier = Modifier.clickable(onClick = onOpenHistoryPage),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentHistory.take(4).forEach { entry ->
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
                            KronoFavicon(
                                urlOrHost = entry.url,
                                fallbackBadge = entry.title.take(1).ifBlank { "W" },
                                fallbackColor = KronoColors.SurfacePressed,
                                size = 24.dp,
                                cornerRadius = 7.dp,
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
