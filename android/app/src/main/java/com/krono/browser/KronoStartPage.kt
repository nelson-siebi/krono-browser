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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.shadow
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
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.SearchEngine
import com.krono.browser.core.storage.SpeedDialBookmark
import com.krono.browser.core.storage.StartBackgroundStyle

/**
 * Chrome/Brave-class Minimalist Start Page:
 * - Clean top bar with official Krono logo + a single Chrome-style 3-dot menu for dedicated pages
 * - Prominent elevated Search Bar near the top (Google default)
 * - Configurable studio background gradient (from Settings & First-Launch Onboarding)
 * - Clean 4-column Speed Dial with real website favicons, leaving open space below for future feed
 */
@Composable
fun KronoStartPage(
    browserState: KronoBrowserState,
    metrics: RuntimeMetrics,
    searchEngine: SearchEngine,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    startBackground: StartBackgroundStyle = StartBackgroundStyle.COBALT_AURORA,
    onSearchOrNavigate: (String) -> Unit,
    onAddBookmark: (label: String, url: String) -> Unit,
    onOpenWorkspace: (url: String, desktopMode: Boolean) -> Unit,
    onSelectPinnedTab: (String) -> Unit,
    onOpenHistoryPage: () -> Unit,
    onOpenDownloadsPage: () -> Unit,
    onOpenIzyDownloaderPage: () -> Unit = {},
    onOpenExtensionsPage: () -> Unit,
    onOpenAiPage: () -> Unit = {},
    onOpenSettingsPage: () -> Unit,
    updateState: KronoUpdateState? = null,
    onStartUpdate: () -> Unit = {},
    onInstallUpdate: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pinnedTab = browserState.pinnedTabs.firstOrNull()
    val primaryColor = Color(startBackground.primaryHex)
    val secondaryColor = Color(startBackground.secondaryHex)
    val ambientPrimary = primaryColor.copy(alpha = 0.24f)
    val ambientSecondary = secondaryColor.copy(alpha = 0.14f)
    val canvasColor = KronoColors.Canvas
    val focusManager = LocalFocusManager.current
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .background(
                Brush.radialGradient(
                    colors = listOf(ambientPrimary, ambientSecondary, Color.Transparent),
                    center = Offset(500f, -120f),
                    radius = 960f,
                ),
            ),
    ) {
        // Rich architectural / geometric Canvas background (not just flat colors)
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            when (startBackground.pattern) {
                com.krono.browser.core.storage.StartBackgroundPattern.ARCH_GRID -> {
                    val step = 52.dp.toPx()
                    val lineColor = primaryColor.copy(alpha = 0.10f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                }
                com.krono.browser.core.storage.StartBackgroundPattern.TOPO_WAVES -> {
                    val waveColor = primaryColor.copy(alpha = 0.14f)
                    for (i in 0..5) {
                        val r = size.width * (0.32f + i * 0.18f)
                        drawCircle(
                            color = waveColor,
                            radius = r,
                            center = Offset(size.width * 0.85f, size.height * 0.14f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f),
                        )
                    }
                }
                com.krono.browser.core.storage.StartBackgroundPattern.PRISM_GLASS -> {
                    val facet1 = primaryColor.copy(alpha = 0.09f)
                    val facet2 = secondaryColor.copy(alpha = 0.08f)
                    val path1 = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width * 0.72f, 0f)
                        lineTo(size.width * 0.28f, size.height * 0.45f)
                        close()
                    }
                    val path2 = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width, size.height * 0.12f)
                        lineTo(size.width * 0.4f, size.height * 0.52f)
                        lineTo(size.width, size.height * 0.78f)
                        close()
                    }
                    drawPath(path1, facet1)
                    drawPath(path2, facet2)
                }
                com.krono.browser.core.storage.StartBackgroundPattern.CONSTELLATION -> {
                    val dotColor = secondaryColor.copy(alpha = 0.35f)
                    val linkColor = primaryColor.copy(alpha = 0.12f)
                    val pts = listOf(
                        Offset(size.width * 0.14f, size.height * 0.12f),
                        Offset(size.width * 0.38f, size.height * 0.08f),
                        Offset(size.width * 0.78f, size.height * 0.16f),
                        Offset(size.width * 0.62f, size.height * 0.28f),
                        Offset(size.width * 0.22f, size.height * 0.34f),
                        Offset(size.width * 0.84f, size.height * 0.46f),
                        Offset(size.width * 0.18f, size.height * 0.68f),
                        Offset(size.width * 0.72f, size.height * 0.75f),
                    )
                    for (i in 0 until pts.size - 1) {
                        drawLine(linkColor, pts[i], pts[i + 1], strokeWidth = 1.2f)
                    }
                    pts.forEach { p -> drawCircle(dotColor, radius = 3.5f, center = p) }
                }
                com.krono.browser.core.storage.StartBackgroundPattern.AURORA_MESH -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(secondaryColor.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.82f),
                            radius = size.width * 0.7f,
                        ),
                        radius = size.width * 0.7f,
                        center = Offset(size.width * 0.12f, size.height * 0.82f),
                    )
                }
                com.krono.browser.core.storage.StartBackgroundPattern.PURE_MINIMAL -> Unit
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 104.dp),
        ) {
            // 1. Minimal Chrome-grade Top Bar: Brand left + IzyDL quick icon & 3-dot Menu right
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
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Krono",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = KronoColors.InkPrimary,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(KronoColors.ChronoAmber.copy(alpha = 0.14f))
                            .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.32f), CircleShape)
                            .clickable(onClick = onOpenIzyDownloaderPage),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = "IzyDownloader",
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(KronoColors.Glass)
                                .border(1.dp, KronoColors.HairlineStrong, CircleShape)
                                .clickable { showTopMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Menu",
                                tint = KronoColors.InkPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false },
                            containerColor = KronoColors.Surface,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Téléchargements", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Download, null, tint = KronoColors.SignalEmerald, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenDownloadsPage()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("IzyDownloader (Vidéos HD)", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Movie, null, tint = KronoColors.ChronoAmber, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenIzyDownloaderPage()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Historique", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.History, null, tint = KronoColors.InkSecondary, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenHistoryPage()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Extensions (.xpi)", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Extension, null, tint = KronoColors.InkSecondary, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenExtensionsPage()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Assistant IA", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = KronoColors.InkSecondary, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenAiPage()
                                },
                            )
                            HorizontalDivider(color = KronoColors.Hairline)
                            DropdownMenuItem(
                                text = { Text("Paramètres", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Settings, null, tint = KronoColors.InkPrimary, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    showTopMenu = false
                                    onOpenSettingsPage()
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 2. Elevated Chrome-class Search Bar near the top
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .shadow(6.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                    .clip(RoundedCornerShape(KronoRadii.Pill))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                    .padding(start = 18.dp, end = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = KronoColors.InkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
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
                                fontSize = 14.5.sp,
                                color = KronoColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Effacer",
                            tint = KronoColors.InkMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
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
                        contentDescription = "Rechercher",
                        tint = if (searchQuery.isNotBlank()) Color(0xFF111111) else KronoColors.InkMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // 3. In-App Update Banner (only shown when a new release exists)
            val availableUpdate = updateState?.availableUpdate
            val readyApk = updateState?.readyToInstallApkPath
            if (availableUpdate != null && updateState.bannerDismissed.not()) {
                Spacer(Modifier.height(14.dp))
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
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = KronoColors.SignalEmerald,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (readyApk != null) {
                                "Krono ${availableUpdate.tagName} prêt à installer"
                            } else if (updateState.activeDownloadTaskId != null) {
                                "Téléchargement de ${availableUpdate.tagName}…"
                            } else {
                                "Mise à jour Krono ${availableUpdate.tagName}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.SignalEmerald,
                        )
                        Text(
                            text = if (readyApk != null) "Appuie pour installer maintenant" else "Mise à jour directe sans perte de données",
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

            // 4. Compact Live Status Pill (only if a Long-Task tab or Download is actively running)
            if (pinnedTab != null || activeDownload != null) {
                Spacer(Modifier.height(14.dp))
                if (activeDownload != null) {
                    val pct = (activeDownload.progressFraction * 100f).toInt()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.SignalEmerald.copy(alpha = 0.35f), RoundedCornerShape(KronoRadii.Control))
                            .clickable(onClick = onOpenDownloadsPage)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = KronoColors.SignalEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = activeDownload.fileName,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        KronoPillBadge(
                            text = if (activeDownload.status == DownloadStatus.RUNNING) "$pct%" else activeDownload.status.name,
                            containerColor = KronoColors.SignalEmeraldDim,
                            contentColor = KronoColors.SignalEmerald,
                        )
                    }
                } else if (pinnedTab != null) {
                    val mins = metrics.uptimeSeconds / 60
                    val secs = metrics.uptimeSeconds % 60
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.4f), RoundedCornerShape(KronoRadii.Control))
                            .clickable { onSelectPinnedTab(pinnedTab.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = pinnedTab.title.ifBlank { pinnedTab.displayHost },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        KronoPillBadge(
                            text = "%02d:%02d".format(mins, secs),
                            containerColor = KronoColors.ChronoAmberDim,
                            contentColor = KronoColors.ChronoAmber,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // 5. Clean 4-Column Speed Dial with Real Favicons (calm, Chrome-like spacing)
            val dialItems: List<SpeedDialBookmark?> = bookmarks + null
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
                                if (entry != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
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
                                            size = 32.dp,
                                            cornerRadius = 9.dp,
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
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
        }
    }

    if (showAddDialog) {
        var titleDraft by remember { mutableStateOf("") }
        var urlDraft by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = KronoColors.Surface,
            titleContentColor = KronoColors.InkPrimary,
            title = { Text("Ajouter un raccourci", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(KronoColors.ChronoAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.SurfaceElevated)
                            .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        decorationBox = { inner ->
                            if (titleDraft.isEmpty()) Text("Nom du site (ex: Wikipedia)", color = KronoColors.InkMuted, fontSize = 13.sp)
                            inner()
                        },
                    )
                    BasicTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(KronoColors.ChronoAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.SurfaceElevated)
                            .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        decorationBox = { inner ->
                            if (urlDraft.isEmpty()) Text("Adresse (ex: wikipedia.org)", color = KronoColors.InkMuted, fontSize = 13.sp)
                            inner()
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (urlDraft.isNotBlank()) {
                            onAddBookmark(
                                titleDraft.ifBlank { urlDraft.substringBefore(".") },
                                urlDraft,
                            )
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
