package com.krono.browser.feature.downloads

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.downloader.DownloadTaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class KronoViewerKind {
    IMAGE,
    VIDEO_AUDIO,
    PDF,
    UNSUPPORTED,
}

fun resolveKronoViewerKind(fileName: String): KronoViewerKind {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> KronoViewerKind.IMAGE
        "mp4", "m4v", "webm", "mkv", "3gp", "mp3", "m4a", "wav", "ogg" -> KronoViewerKind.VIDEO_AUDIO
        "pdf" -> KronoViewerKind.PDF
        else -> KronoViewerKind.UNSUPPORTED
    }
}

/**
 * Full-screen built-in Krono Viewer for downloaded Images (pinch-zoom), Videos/Audio (native player),
 * and PDFs (native PdfRenderer page list) without leaving Krono Browser.
 */
@Composable
fun KronoIntegratedMediaViewerDialog(
    item: DownloadTaskItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val kind = remember(item.fileName) { resolveKronoViewerKind(item.fileName) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060913)),
        ) {
            // Top Glass Viewer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1224).copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fermer",
                        tint = Color.White,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when (kind) {
                            KronoViewerKind.IMAGE -> "Lecteur d'images Krono • Pincer pour zoomer"
                            KronoViewerKind.VIDEO_AUDIO -> "Lecteur multimédia Krono"
                            KronoViewerKind.PDF -> "Lecteur PDF intégré Krono"
                            else -> "Aperçu Krono"
                        },
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8),
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Partager",
                        tint = Color(0xFF38BDF8),
                    )
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Ouvrir avec une autre app",
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
            }

            // Main Viewer Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                when (kind) {
                    KronoViewerKind.IMAGE -> IntegratedImageViewer(item.outputPath)
                    KronoViewerKind.VIDEO_AUDIO -> IntegratedVideoPlayer(item.outputPath)
                    KronoViewerKind.PDF -> IntegratedPdfViewer(item.outputPath)
                    KronoViewerKind.UNSUPPORTED -> {
                        Text(
                            text = "Format non pris en charge par le lecteur intégré.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntegratedImageViewer(filePath: String) {
    var bitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(filePath) { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(filePath) {
        isLoading = true
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }.getOrNull()
        }
        isLoading = false
    }

    when {
        isLoading -> CircularProgressIndicator(color = KronoColors.ChronoAmber)
        bitmap == null -> Text("Impossible de charger l'image.", color = Color(0xFFCBD5E1))
        else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY,
                        ),
                )
            }
        }
    }
}

@Composable
private fun IntegratedVideoPlayer(filePath: String) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(filePath) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setVideoURI(Uri.fromFile(File(filePath)))
                setOnPreparedListener { mp ->
                    mp.isLooping = false
                    start()
                }
                videoViewRef = this
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun IntegratedPdfViewer(filePath: String) {
    var pages by remember(filePath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var totalCount by remember(filePath) { mutableStateOf(0) }
    var isLoading by remember(filePath) { mutableStateOf(true) }

    LaunchedEffect(filePath) {
        isLoading = true
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists()) return@runCatching Pair(0, emptyList<Bitmap>())
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val count = renderer.pageCount
                val maxRender = count.coerceAtMost(24)
                val bitmaps = ArrayList<Bitmap>(maxRender)
                for (i in 0 until maxRender) {
                    val page = renderer.openPage(i)
                    val targetWidth = 1080
                    val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()) * targetWidth)
                        .toInt()
                        .coerceIn(400, 2200)
                    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmaps.add(bmp)
                }
                renderer.close()
                pfd.close()
                Pair(count, bitmaps)
            }.getOrDefault(Pair(0, emptyList()))
        }
        totalCount = rendered.first
        pages = rendered.second
        isLoading = false
    }

    when {
        isLoading -> CircularProgressIndicator(color = KronoColors.ChronoAmber)
        pages.isEmpty() -> Text("Impossible d'afficher ce PDF.", color = Color(0xFFCBD5E1))
        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(pages) { index, bmp ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${index + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Page ${index + 1} / $totalCount",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                        )
                    }
                }
            }
        }
    }
}
