package com.krono.browser.feature.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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

@Composable
fun DownloadsSheetContent(
    downloads: List<DownloadTaskItem>,
    onStartDownload: (url: String, segments: Int) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var urlInput by remember { mutableStateOf("") }
    var segments by remember { mutableStateOf(8) }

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
            Column {
                Text(
                    text = "Téléchargeur Segmenté (IDM)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.InkPrimary,
                )
                Text(
                    text = "HTTP Range multi-segments • Pause & Reprise exacte",
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = KronoColors.InkSecondary,
                )
            }
            KronoActionChip(
                label = "${segments} seg.",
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
                    .height(38.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
                    .padding(horizontal = 10.dp),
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
                                text = "Coller l'URL directe d'un fichier à télécharger…",
                                fontSize = 12.sp,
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
            title = "File de téléchargements",
            trailing = "${downloads.size}",
        )
        Spacer(Modifier.height(8.dp))

        if (downloads.isEmpty()) {
            Text(
                text = "Aucun téléchargement en cours. Colle une URL directe pour lancer un téléchargement accéléré sur $segments segments parallèles avec reprise après coupure.",
                fontSize = 13.sp,
                color = KronoColors.InkSecondary,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(downloads, key = { it.id }) { item ->
                    DownloadItemRow(
                        item = item,
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onRemove = { onRemove(item.id) },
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
) {
    val pct = (item.progressFraction * 100f).toInt()
    val speedStr = formatBytes(item.speedBytesPerSec) + "/s"
    val statusColor = when (item.status) {
        DownloadStatus.RUNNING, DownloadStatus.COMPLETED -> KronoColors.SignalEmerald
        DownloadStatus.PAUSED, DownloadStatus.PROBING -> KronoColors.ChronoAmber
        DownloadStatus.FAILED -> KronoColors.AlertTerracotta
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(KronoColors.SurfaceElevated)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = KronoColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(item.downloadedBytes)} / ${if (item.totalBytes > 0) formatBytes(item.totalBytes) else "?"} • ${item.segments.size.coerceAtLeast(1)} seg • ${if (item.status == DownloadStatus.RUNNING) speedStr else item.status.name}",
                    style = KronoType.MonoData.copy(fontSize = 11.sp),
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = "$pct%",
                style = KronoType.MonoData.copy(fontWeight = FontWeight.Bold),
                color = KronoColors.InkPrimary,
            )
            Spacer(Modifier.width(4.dp))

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
            Text(
                text = item.errorMessage ?: "",
                style = KronoType.MonoData.copy(fontSize = 10.5.sp),
                color = KronoColors.AlertTerracotta,
            )
        }

        // Visual Multi-Segment Progress Rail (IDM signature)
        if (item.segments.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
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
