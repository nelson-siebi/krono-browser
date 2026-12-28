package com.krono.browser.feature.downloads

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoActionChip
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoPillBadge
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoSectionHeader
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DownloadsSheetContent(
    downloads: List<DownloadTaskItem>,
    onStartDownload: (url: String, segments: Int) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpenFile: (DownloadTaskItem) -> Unit = {},
    onShareFile: (DownloadTaskItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var urlInput by remember { mutableStateOf("") }
    var segments by remember { mutableStateOf(8) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KronoColors.Canvas)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Téléchargeur Segmenté (IDM)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "HTTP Range multi-segments • Lecture & Partage intégrés",
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = KronoColors.InkSecondary,
                )
            }
            KronoActionChip(
                label = "$segments seg.",
                icon = Icons.Filled.Download,
                active = true,
                onClick = { segments = if (segments == 8) 4 else 8 },
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.sp),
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
                                text = "Coller l'URL directe d'un fichier…",
                                fontSize = 12.5.sp,
                                color = KronoColors.InkMuted,
                            )
                        }
                        inner()
                    },
                )
            }

            KronoActionChip(
                label = "Lancer",
                icon = Icons.Filled.Download,
                active = true,
                activeAccent = KronoColors.SignalEmerald,
                activeBg = KronoColors.SignalEmeraldDim,
                onClick = {
                    if (urlInput.isNotBlank()) {
                        onStartDownload(urlInput, segments)
                        urlInput = ""
                    }
                },
            )
        }

        Spacer(Modifier.height(14.dp))
        KronoSectionHeader(
            title = "Fichiers & File de téléchargement",
            trailing = "${downloads.size}",
        )
        Spacer(Modifier.height(8.dp))

        if (downloads.isEmpty()) {
            Text(
                text = "Aucun téléchargement pour l'instant. Colle une URL directe, maintiens le doigt sur un média d'une page web, ou utilise IzyDownloader pour les vidéos sociales.",
                fontSize = 13.sp,
                color = KronoColors.InkSecondary,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(downloads, key = { it.id }) { item ->
                    DownloadItemRow(
                        item = item,
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onRemove = { onRemove(item.id) },
                        onOpenFile = { onOpenFile(item) },
                        onShareFile = { onShareFile(item) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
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
    val pct = (item.progressFraction * 100f).toInt()
    val speedStr = formatBytes(item.speedBytesPerSec) + "/s"
    val isCompleted = item.status == DownloadStatus.COMPLETED
    val ext = item.fileName.substringAfterLast('.', "").lowercase()
    val fileCategory = when (ext) {
        "mp4", "mkv", "webm", "mov", "avi", "3gp" -> "VIDÉO"
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> "AUDIO"
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "IMAGE"
        "pdf", "doc", "docx", "txt", "zip", "rar", "apk" -> ext.uppercase()
        else -> "FICHIER"
    }
    val fileIcon = when (fileCategory) {
        "VIDÉO" -> Icons.Filled.VideoFile
        "AUDIO" -> Icons.Filled.AudioFile
        "IMAGE" -> Icons.Filled.Image
        else -> Icons.Filled.Description
    }
    val statusColor = when (item.status) {
        DownloadStatus.RUNNING, DownloadStatus.COMPLETED -> KronoColors.SignalEmerald
        DownloadStatus.PAUSED, DownloadStatus.PROBING -> KronoColors.ChronoAmber
        DownloadStatus.FAILED -> KronoColors.AlertTerracotta
    }

    // Inline preview bitmap for completed image files
    var imagePreview by remember(item.outputPath, isCompleted) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.outputPath, isCompleted) {
        if (isCompleted && fileCategory == "IMAGE") {
            imagePreview = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(item.outputPath)
                    if (!file.exists()) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Card))
            .background(KronoColors.SurfaceElevated)
            .border(
                1.dp,
                if (isCompleted) KronoColors.SignalEmerald.copy(alpha = 0.35f) else KronoColors.Hairline,
                RoundedCornerShape(KronoRadii.Card),
            )
            .clickable(enabled = isCompleted, onClick = onOpenFile)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KronoColors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = imagePreview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    Icon(
                        imageVector = fileIcon,
                        contentDescription = null,
                        tint = if (isCompleted) KronoColors.SignalEmerald else KronoColors.ChronoAmber,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.fileName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    KronoPillBadge(
                        text = fileCategory,
                        containerColor = if (isCompleted) KronoColors.SignalEmeraldDim else KronoColors.Surface,
                        contentColor = if (isCompleted) KronoColors.SignalEmerald else KronoColors.InkSecondary,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isCompleted) {
                        "${formatBytes(item.totalBytes.coerceAtLeast(item.downloadedBytes))} • Terminé • Toucher pour ouvrir"
                    } else {
                        val etaText = if (item.status == DownloadStatus.RUNNING && item.etaSeconds >= 0L) {
                            " • ${formatEtaShort(item.etaSeconds)}"
                        } else {
                            ""
                        }
                        "${formatBytes(item.downloadedBytes)} / ${if (item.totalBytes > 0) formatBytes(item.totalBytes) else "?"} • ${if (item.status == DownloadStatus.RUNNING) speedStr else item.status.name}$etaText"
                    },
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!isCompleted) {
                Text(
                    text = "$pct%",
                    style = KronoType.MonoData.copy(fontWeight = FontWeight.Bold),
                    color = KronoColors.InkPrimary,
                )
                Spacer(Modifier.width(4.dp))
            }

            if (item.status == DownloadStatus.RUNNING) {
                IconButton(onClick = onPause, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "Pause",
                        tint = KronoColors.ChronoAmber,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
                IconButton(onClick = onResume, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reprendre",
                        tint = KronoColors.SignalEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Supprimer",
                    tint = KronoColors.InkMuted,
                    modifier = Modifier.size(16.dp),
                )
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

        // Open / Play / Preview & Share action row for completed files
        if (isCompleted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KronoActionChip(
                    label = when (fileCategory) {
                        "VIDÉO", "AUDIO" -> "Lire"
                        "IMAGE" -> "Prévisualiser"
                        else -> "Ouvrir"
                    },
                    icon = if (fileCategory == "VIDÉO" || fileCategory == "AUDIO") {
                        Icons.Filled.PlayArrow
                    } else {
                        Icons.Filled.OpenInNew
                    },
                    active = true,
                    activeAccent = KronoColors.SignalEmerald,
                    activeBg = KronoColors.SignalEmeraldDim,
                    onClick = onOpenFile,
                )
                KronoActionChip(
                    label = "Partager",
                    icon = Icons.Filled.Share,
                    active = false,
                    onClick = onShareFile,
                )
            }
        } else if (item.segments.isNotEmpty()) {
            // Visual Multi-Segment Progress Rail (IDM signature)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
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
