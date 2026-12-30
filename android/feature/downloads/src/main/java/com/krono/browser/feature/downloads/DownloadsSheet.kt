package com.krono.browser.feature.downloads

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class DownloadSortMode(val label: String) {
    RECENT("Récent"),
    ACTIVE_FIRST("En cours"),
    NAME_ASC("Nom A→Z"),
    SIZE_DESC("Taille ↓"),
}

private data class DownloadCategorySpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color,
)

/**
 * Flagship IDM Downloads Screen:
 * - Real video frame thumbnail, image preview, or real APK app icon on the left
 * - Built-in Viewer for Images (zoom), Videos/Audio (player), and PDFs (PdfRenderer)
 * - Category filter chips with real icons + Sort dropdown menu (Récent / En cours / Nom / Taille)
 */
@Composable
fun DownloadsSheetContent(
    downloads: List<DownloadTaskItem>,
    onStartDownload: (url: String, segments: Int) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRemove: (id: String, deleteFile: Boolean) -> Unit,
    onOpenFile: (DownloadTaskItem) -> Unit = {},
    onShareFile: (DownloadTaskItem) -> Unit = {},
    defaultSegments: Int = 8,
    modifier: Modifier = Modifier,
) {
    var urlInput by remember { mutableStateOf("") }
    var segments by remember(defaultSegments) { mutableStateOf(defaultSegments.coerceIn(1, 8)) }
    var pendingDelete by remember { mutableStateOf<DownloadTaskItem?>(null) }
    var deleteFromDevice by remember { mutableStateOf(true) }
    var previewingItem by remember { mutableStateOf<DownloadTaskItem?>(null) }
    var sortMode by remember { mutableStateOf(DownloadSortMode.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }

    val amberAccent = KronoColors.ChronoAmber
    val categories = remember(amberAccent) {
        listOf(
            DownloadCategorySpec("Tous", "Tous", Icons.Rounded.Apps, amberAccent),
            DownloadCategorySpec("Vidéos", "Vidéos", Icons.Rounded.Movie, Color(0xFF6366F1)),
            DownloadCategorySpec("Audio", "Audio", Icons.Rounded.MusicNote, Color(0xFF06B6D4)),
            DownloadCategorySpec("Images", "Images", Icons.Rounded.Image, Color(0xFF10B981)),
            DownloadCategorySpec("Docs", "Docs & PDF", Icons.Rounded.Description, Color(0xFFEF4444)),
            DownloadCategorySpec("Apps", "Apps APK", Icons.Rounded.Android, Color(0xFF22C55E)),
            DownloadCategorySpec("Archives", "Archives", Icons.Rounded.FolderZip, Color(0xFFF59E0B)),
        )
    }
    var selectedCategory by remember { mutableStateOf("Tous") }

    val filteredDownloads = remember(downloads, selectedCategory, sortMode) {
        val catFiltered = if (selectedCategory == "Tous") {
            downloads
        } else {
            downloads.filter { item ->
                val ext = item.fileName.substringAfterLast('.', "").lowercase()
                when (selectedCategory) {
                    "Vidéos" -> ext in setOf("mp4", "mkv", "webm", "mov", "avi", "m4v")
                    "Audio" -> ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")
                    "Images" -> ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg")
                    "Docs" -> ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv")
                    "Apps" -> ext in setOf("apk", "xapk", "apkm")
                    "Archives" -> ext in setOf("zip", "rar", "7z", "tar", "gz")
                    else -> true
                }
            }
        }
        when (sortMode) {
            DownloadSortMode.RECENT -> catFiltered
            DownloadSortMode.ACTIVE_FIRST -> catFiltered.sortedBy {
                when (it.status) {
                    DownloadStatus.RUNNING, DownloadStatus.PROBING -> 0
                    DownloadStatus.QUEUED -> 1
                    DownloadStatus.PAUSED -> 2
                    DownloadStatus.FAILED -> 3
                    DownloadStatus.COMPLETED -> 4
                }
            }
            DownloadSortMode.NAME_ASC -> catFiltered.sortedBy { it.fileName.lowercase() }
            DownloadSortMode.SIZE_DESC -> catFiltered.sortedByDescending {
                it.totalBytes.coerceAtLeast(it.downloadedBytes)
            }
        }
    }

    val openSmart: (DownloadTaskItem) -> Unit = { item ->
        if (resolveKronoViewerKind(item.fileName) != KronoViewerKind.UNSUPPORTED) {
            previewingItem = item
        } else {
            onOpenFile(item)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Direct URL quick download bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(KronoRadii.Pill))
                    .background(KronoColors.Surface)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (urlInput.isNotBlank()) {
                                onStartDownload(urlInput, segments)
                                urlInput = ""
                            }
                        },
                    ),
                    decorationBox = { inner ->
                        if (urlInput.isEmpty()) {
                            Text(
                                text = "Coller un lien direct à télécharger…",
                                fontSize = 13.sp,
                                color = KronoColors.InkMuted,
                            )
                        }
                        inner()
                    },
                )
                val dlContext = LocalContext.current
                IconButton(
                    onClick = {
                        val cm = dlContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(dlContext)?.toString()?.trim()
                        if (!clip.isNullOrBlank()) {
                            urlInput = clip
                            Toast.makeText(dlContext, "Lien collé ✓", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Coller",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            KronoActionChip(
                label = "IDM ×$segments",
                icon = Icons.Filled.Download,
                active = true,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = {
                    if (urlInput.isNotBlank()) {
                        onStartDownload(urlInput, segments)
                        urlInput = ""
                    } else {
                        segments = if (segments == 8) 4 else 8
                    }
                },
            )
        }

        val probingCount = downloads.count { it.status == DownloadStatus.PROBING }
        androidx.compose.animation.AnimatedVisibility(visible = probingCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SignalEmeraldDim)
                    .border(1.dp, KronoColors.SignalEmerald.copy(alpha = 0.4f), RoundedCornerShape(KronoRadii.Control))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = KronoColors.SignalEmerald,
                )
                Text(
                    text = if (probingCount == 1) {
                        "Analyse du lien & préparation des segments IDM…"
                    } else {
                        "Analyse de $probingCount liens & préparation des segments…"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.SignalEmerald,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Smart File-Type Filter Chips with Real Icons
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            items(categories, key = { it.id }) { cat ->
                val isSelected = selectedCategory == cat.id
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(if (isSelected) cat.accent.copy(alpha = 0.16f) else KronoColors.Surface)
                        .border(
                            1.dp,
                            if (isSelected) cat.accent.copy(alpha = 0.7f) else KronoColors.Hairline,
                            RoundedCornerShape(KronoRadii.Pill),
                        )
                        .clickable { selectedCategory = cat.id }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = cat.icon,
                        contentDescription = null,
                        tint = if (isSelected) cat.accent else KronoColors.InkSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = cat.label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) KronoColors.InkPrimary else KronoColors.InkSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Header + Sort Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val totalSize = remember(filteredDownloads) {
                filteredDownloads.sumOf { it.totalBytes.coerceAtLeast(it.downloadedBytes) }
            }
            Text(
                text = "${filteredDownloads.size} fichier(s) · ${formatBytes(totalSize)}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkSecondary,
            )

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Pill))
                        .clickable { showSortMenu = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "Trier",
                        tint = KronoColors.ChronoAmber,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = sortMode.label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.InkPrimary,
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = KronoColors.SurfaceElevated,
                ) {
                    DownloadSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (mode == sortMode) FontWeight.Bold else FontWeight.Normal,
                                    color = if (mode == sortMode) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                )
                            },
                            onClick = {
                                sortMode = mode
                                showSortMenu = false
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filteredDownloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = KronoColors.InkMuted,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (selectedCategory == "Tous") "Aucun téléchargement" else "Aucun fichier ($selectedCategory)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.InkPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Vos vidéos, images, PDF et fichiers IDM apparaîtront ici avec lecteur intégré.",
                        fontSize = 12.5.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredDownloads, key = { it.id }) { item ->
                    DownloadItemRow(
                        item = item,
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onRemove = {
                            deleteFromDevice = true
                            pendingDelete = item
                        },
                        onOpenFile = { openSmart(item) },
                        onShareFile = { onShareFile(item) },
                    )
                }
            }
        }
    }

    val activePreview = previewingItem
    if (activePreview != null) {
        KronoIntegratedMediaViewerDialog(
            item = activePreview,
            onDismiss = { previewingItem = null },
            onShare = { onShareFile(activePreview) },
            onOpenExternal = {
                previewingItem = null
                onOpenFile(activePreview)
            },
        )
    }

    val targetToDelete = pendingDelete
    if (targetToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = KronoColors.Surface,
            titleContentColor = KronoColors.InkPrimary,
            textContentColor = KronoColors.InkSecondary,
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = KronoColors.AlertTerracotta,
                    modifier = Modifier.size(26.dp),
                )
            },
            title = {
                Text(
                    text = "Supprimer ce téléchargement ?",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = targetToDelete.fileName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteFromDevice = !deleteFromDevice },
                    ) {
                        Checkbox(
                            checked = deleteFromDevice,
                            onCheckedChange = { deleteFromDevice = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = KronoColors.AlertTerracotta,
                                uncheckedColor = KronoColors.InkMuted,
                            ),
                        )
                        Text(
                            text = "Supprimer aussi le fichier de l'appareil",
                            fontSize = 13.sp,
                            color = KronoColors.InkSecondary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemove(targetToDelete.id, deleteFromDevice)
                        pendingDelete = null
                    },
                ) {
                    Text("Supprimer", color = KronoColors.AlertTerracotta, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Annuler", color = KronoColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun DownloadItemRow(
    item: DownloadTaskItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    onOpenFile: () -> Unit,
    onShareFile: () -> Unit,
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    val pct = (item.progressFraction * 100f).toInt()
    val speedStr = formatBytes(item.speedBytesPerSec) + "/s"
    val isCompleted = item.status == DownloadStatus.COMPLETED
    val ext = item.fileName.substringAfterLast('.', "").lowercase()
    val fileCategory = when (ext) {
        "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v" -> "VIDEO"
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> "AUDIO"
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "IMAGE"
        else -> ext.uppercase().ifBlank { "FICHIER" }
    }
    val fileIcon = when (fileCategory) {
        "VIDEO" -> Icons.Filled.VideoFile
        "AUDIO" -> Icons.Filled.AudioFile
        "IMAGE" -> Icons.Filled.Image
        else -> Icons.Filled.Description
    }
    val statusColor = when (item.status) {
        DownloadStatus.RUNNING -> KronoColors.SignalEmerald
        DownloadStatus.QUEUED -> Color(0xFF38BDF8)
        DownloadStatus.COMPLETED -> KronoColors.InkSecondary
        DownloadStatus.PAUSED, DownloadStatus.PROBING -> KronoColors.ChronoAmber
        DownloadStatus.FAILED -> KronoColors.AlertTerracotta
    }

    // Real visual thumbnail on the LEFT: video frame, image preview, OR real APK application icon!
    var previewBitmap by remember(item.outputPath, isCompleted) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.outputPath, isCompleted) {
        if (isCompleted && (fileCategory == "IMAGE" || fileCategory == "VIDEO" || ext == "apk")) {
            previewBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(item.outputPath)
                    if (!file.exists()) return@runCatching null
                    when {
                        ext == "apk" -> {
                            val pm = context.packageManager
                            val pkgInfo = pm.getPackageArchiveInfo(file.absolutePath, 0)
                            val appInfo = pkgInfo?.applicationInfo
                            if (appInfo != null) {
                                appInfo.sourceDir = file.absolutePath
                                appInfo.publicSourceDir = file.absolutePath
                                appInfo.loadIcon(pm)?.toBitmap(128, 128)
                            } else {
                                null
                            }
                        }
                        fileCategory == "VIDEO" -> {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(file.absolutePath)
                                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    ?: retriever.getFrameAtTime(0L)
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }
                        else -> {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                            BitmapFactory.decodeFile(file.absolutePath, opts)
                        }
                    }
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.Surface)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Card))
            .clickable(enabled = isCompleted, onClick = onOpenFile)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // LEFT: Visual Thumbnail (56x56dp) with real video frame / image preview
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KronoColors.SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (fileCategory == "VIDEO") {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xAA000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Lire la vidéo",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = fileIcon,
                        contentDescription = null,
                        tint = when {
                            fileCategory == "VIDEO" -> KronoColors.ChronoAmber
                            fileCategory == "AUDIO" -> KronoColors.SignalEmerald
                            isCompleted -> KronoColors.InkPrimary
                            else -> KronoColors.ChronoAmber
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            // CENTER: File Name + Clean Metadata below
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (isCompleted) {
                        val sizeStr = formatBytes(item.totalBytes.coerceAtLeast(item.downloadedBytes))
                        val typeLabel = ext.uppercase().ifBlank { "FICHIER" }
                        "$sizeStr · $typeLabel"
                    } else if (item.status == DownloadStatus.QUEUED) {
                        val sizeInfo = if (item.totalBytes > 0L) {
                            " · ${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                        } else if (item.downloadedBytes > 0L) {
                            " · ${formatBytes(item.downloadedBytes)}"
                        } else {
                            ""
                        }
                        "En file d'attente$sizeInfo"
                    } else {
                        val etaText = if (item.status == DownloadStatus.RUNNING && item.etaSeconds >= 0L) {
                            " · ${formatEtaShort(item.etaSeconds)}"
                        } else {
                            ""
                        }
                        val statePart = when (item.status) {
                            DownloadStatus.RUNNING -> speedStr
                            DownloadStatus.QUEUED -> "En file d'attente"
                            DownloadStatus.PAUSED -> "En pause"
                            DownloadStatus.PROBING -> "Connexion…"
                            DownloadStatus.FAILED -> "Interrompu"
                            DownloadStatus.COMPLETED -> "Terminé"
                        }
                        val sizePart = if (item.totalBytes > 0L) {
                            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                        } else {
                            formatBytes(item.downloadedBytes)
                        }
                        if (item.totalBytes > 0L) {
                            "$pct% · $sizePart · $statePart$etaText"
                        } else {
                            "$sizePart · $statePart$etaText"
                        }
                    },
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // RIGHT: Pause/Resume if active + Chrome-style 3-dot menu (⋮)
            if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
                IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "Pause",
                        tint = KronoColors.ChronoAmber,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
                IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reprendre",
                        tint = KronoColors.SignalEmerald,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Options",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = KronoColors.SurfaceElevated,
                ) {
                    if (isCompleted) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = when (fileCategory) {
                                        "VIDEO", "AUDIO" -> "Lire"
                                        "IMAGE" -> "Prévisualiser"
                                        else -> "Ouvrir"
                                    },
                                    color = KronoColors.InkPrimary,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (fileCategory == "VIDEO" || fileCategory == "AUDIO") Icons.Filled.PlayArrow else Icons.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = KronoColors.SignalEmerald,
                                    modifier = Modifier.size(19.dp),
                                )
                            },
                            onClick = {
                                showMenu = false
                                onOpenFile()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Partager", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    tint = KronoColors.InkPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            },
                            onClick = {
                                showMenu = false
                                onShareFile()
                            },
                        )
                    } else if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
                        DropdownMenuItem(
                            text = { Text("Mettre en pause", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(Icons.Filled.Pause, null, tint = KronoColors.ChronoAmber, modifier = Modifier.size(19.dp))
                            },
                            onClick = {
                                showMenu = false
                                onPause()
                            },
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Reprendre", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(Icons.Filled.PlayArrow, null, tint = KronoColors.SignalEmerald, modifier = Modifier.size(19.dp))
                            },
                            onClick = {
                                showMenu = false
                                onResume()
                            },
                        )
                    }

                    DropdownMenuItem(
                        text = { Text("Copier le lien", color = KronoColors.InkPrimary, fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(Icons.Filled.ContentCopy, null, tint = KronoColors.InkSecondary, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showMenu = false
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Krono Download URL", item.url))
                            Toast.makeText(context, "Lien copié", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(color = KronoColors.Hairline)
                    DropdownMenuItem(
                        text = { Text("Supprimer", color = KronoColors.AlertTerracotta, fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(Icons.Filled.DeleteOutline, null, tint = KronoColors.AlertTerracotta, modifier = Modifier.size(19.dp))
                        },
                        onClick = {
                            showMenu = false
                            onRemove()
                        },
                    )
                }
            }
        }

        if (item.errorMessage != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.errorMessage ?: "",
                style = KronoType.MonoData.copy(fontSize = 10.5.sp),
                color = KronoColors.AlertTerracotta,
            )
        }

        // Visual Multi-Segment Progress Rail (shown only while downloading/paused)
        if (!isCompleted && item.segments.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                item.segments.forEach { seg ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(KronoColors.Canvas),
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

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> "%.2f Go".format(bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> "%.1f Mo".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "%d Ko".format(bytes / 1024L)
        else -> "$bytes o"
    }
}

private fun formatEtaShort(seconds: Long): String {
    if (seconds < 60L) return "~${seconds}s"
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins < 60L) "~${mins}m ${secs}s" else "~${mins / 60L}h ${mins % 60L}m"
}
