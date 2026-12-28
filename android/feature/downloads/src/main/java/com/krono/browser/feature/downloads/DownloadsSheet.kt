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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Chrome / Files-grade Downloads Screen:
 * - Left: Real video frame thumbnail (via MediaMetadataRetriever) or image thumbnail
 * - Center: Clean file name + size/type/speed/ETA metadata + multi-segment IDM bar while active
 * - Right: Clean 3-dot contextual menu (Open/Play, Share, Copy Link, Pause/Resume, Delete)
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
    modifier: Modifier = Modifier,
) {
    var urlInput by remember { mutableStateOf("") }
    var segments by remember { mutableStateOf(8) }
    var pendingDelete by remember { mutableStateOf<DownloadTaskItem?>(null) }
    var deleteFromDevice by remember { mutableStateOf(true) }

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
                    modifier = Modifier.fillMaxWidth(),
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

        Spacer(Modifier.height(12.dp))

        // Smart File-Type Filter Chips
        val categories = listOf("Tous", "Vidéos", "Audio", "Images", "Docs", "Apps", "Archives")
        var selectedCategory by remember { mutableStateOf("Tous") }
        val filteredDownloads = remember(downloads, selectedCategory) {
            if (selectedCategory == "Tous") {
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
        }

        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            items(categories) { cat ->
                val isSelected = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(if (isSelected) KronoColors.ChronoAmberDim else KronoColors.Surface)
                        .border(
                            1.dp,
                            if (isSelected) KronoColors.ChronoAmber else KronoColors.Hairline,
                            RoundedCornerShape(KronoRadii.Pill),
                        )
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = cat,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        KronoSectionHeader(
            title = if (selectedCategory == "Tous") "Fichiers téléchargés" else "Fichiers • $selectedCategory",
            trailing = "${filteredDownloads.size}",
        )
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
                        text = "Tes vidéos IzyDownloader, images et fichiers IDM apparaîtront ici avec aperçu.",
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
                        onOpenFile = { onOpenFile(item) },
                        onShareFile = { onShareFile(item) },
                    )
                }
            }
        }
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
        DownloadStatus.COMPLETED -> KronoColors.InkSecondary
        DownloadStatus.PAUSED, DownloadStatus.PROBING -> KronoColors.ChronoAmber
        DownloadStatus.FAILED -> KronoColors.AlertTerracotta
    }

    // Real visual thumbnail on the LEFT: real video frame (MediaMetadataRetriever) or image bitmap
    var previewBitmap by remember(item.outputPath, isCompleted) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.outputPath, isCompleted) {
        if (isCompleted && (fileCategory == "IMAGE" || fileCategory == "VIDEO")) {
            previewBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(item.outputPath)
                    if (!file.exists()) return@runCatching null
                    if (fileCategory == "VIDEO") {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        } finally {
                            runCatching { retriever.release() }
                        }
                    } else {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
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
                        "$sizeStr • $typeLabel"
                    } else {
                        val etaText = if (item.status == DownloadStatus.RUNNING && item.etaSeconds >= 0L) {
                            " • ${formatEtaShort(item.etaSeconds)}"
                        } else {
                            ""
                        }
                        "$pct% • ${formatBytes(item.downloadedBytes)} / ${if (item.totalBytes > 0) formatBytes(item.totalBytes) else "?"} • ${if (item.status == DownloadStatus.RUNNING) speedStr else item.status.name}$etaText"
                    },
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // RIGHT: Pause/Resume if active + Chrome-style 3-dot menu (⋮)
            if (item.status == DownloadStatus.RUNNING) {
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
                    } else if (item.status == DownloadStatus.RUNNING) {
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
