package com.krono.browser.feature.izydownloader

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentPaste
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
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

@Composable
fun IzyDownloaderPageContent(
    uiState: IzyDownloaderUiState,
    currentTabUrl: String?,
    onInputChange: (String) -> Unit,
    onAnalyze: (String) -> Unit,
    onDownloadFormat: (media: IzyMediaMetadata, format: IzyFormatItem) -> Unit,
    onUpdateNetworkConfig: (apiBase: String, useSession: Boolean, proxy: String, cookies: String) -> Unit = { _, _, _, _ -> },
    onOpenLogs: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showAudioTab by remember { mutableStateOf(false) }
    var showProxyConfig by remember { mutableStateOf(false) }
    var cfgApiBase by remember(uiState.apiBaseUrl) { mutableStateOf(uiState.apiBaseUrl) }
    var cfgUseSession by remember(uiState.useBrowserSessionHeaders) { mutableStateOf(uiState.useBrowserSessionHeaders) }
    var cfgProxy by remember(uiState.customProxyUrl) { mutableStateOf(uiState.customProxyUrl) }
    var cfgCookies by remember(uiState.customCookieHeader) { mutableStateOf(uiState.customCookieHeader) }
    val detectedFromTab = IzyDownloaderManager.detectPlatformLabel(currentTabUrl)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Hero Banner with Proxy / Session Config Toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Card))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.28f), RoundedCornerShape(KronoRadii.Card))
                .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2563EB).copy(alpha = 0.16f))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IzyDownloader HD",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KronoColors.InkPrimary,
                    )
                    Text(
                        text = when {
                            uiState.isVpnActive -> "VPN actif • YouTube peut limiter les flux"
                            uiState.customProxyUrl.isNotBlank() -> "Proxy personnalisé configuré"
                            else -> "Extraction auto multi-formats (sans proxy requis)"
                        },
                        fontSize = 11.5.sp,
                        color = if (uiState.isVpnActive) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(if (showProxyConfig) KronoColors.ChronoAmberDim else KronoColors.Surface)
                        .border(
                            1.dp,
                            if (showProxyConfig) KronoColors.ChronoAmber else KronoColors.Hairline,
                            RoundedCornerShape(KronoRadii.Pill),
                        )
                        .clickable { showProxyConfig = !showProxyConfig }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = if (showProxyConfig) KronoColors.ChronoAmber else Color(0xFF38BDF8),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (showProxyConfig) "Fermer" else "Réseau",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showProxyConfig) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                    )
                }
            }

            if (showProxyConfig) {
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KronoColors.Surface)
                        .border(1.dp, KronoColors.Hairline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Utiliser User-Agent & session navigateur",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                        )
                        androidx.compose.material3.Switch(
                            checked = cfgUseSession,
                            onCheckedChange = { cfgUseSession = it },
                        )
                    }
                    IzyConfigInput("Serveur API (défaut ou Colab/perso)", cfgApiBase, IzyDownloaderManager.API_BASE) { cfgApiBase = it }
                    IzyConfigInput("Proxy HTTP/SOCKS optionnel", cfgProxy, "ex: http://user:pass@ip:port") { cfgProxy = it }
                    IzyConfigInput("Cookies de session YouTube (optionnel)", cfgCookies, "Coller l'en-tête Cookie…") { cfgCookies = it }
                    KronoActionChip(
                        label = "Enregistrer la configuration réseau",
                        icon = Icons.Filled.Bolt,
                        active = true,
                        onClick = {
                            onUpdateNetworkConfig(cfgApiBase, cfgUseSession, cfgProxy, cfgCookies)
                            showProxyConfig = false
                            Toast.makeText(context, "Configuration IzyDownloader enregistrée ✓", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("YouTube", "TikTok HD", "Instagram Reels", "Facebook", "X / Twitter", "SoundCloud").forEach { plat ->
                    KronoPillBadge(
                        text = plat,
                        containerColor = KronoColors.Surface,
                        contentColor = KronoColors.InkSecondary,
                    )
                }
            }
        }

        // Quick 1-Tap Capture from Active Browser Tab
        if (detectedFromTab != null && !currentTabUrl.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SignalEmeraldDim)
                    .border(1.dp, KronoColors.SignalEmerald.copy(alpha = 0.4f), RoundedCornerShape(KronoRadii.Control))
                    .clickable {
                        onInputChange(currentTabUrl)
                        onAnalyze(currentTabUrl)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = KronoColors.SignalEmerald,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vidéo $detectedFromTab détectée dans ton onglet actif",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.SignalEmerald,
                    )
                    Text(
                        text = currentTabUrl,
                        style = KronoType.MonoData.copy(fontSize = 10.5.sp),
                        color = KronoColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "Analyser",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.SignalEmerald,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // URL Input Bar + Paste + Analyze
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(KronoRadii.Control))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Control))
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = uiState.inputUrl,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 13.5.sp),
                cursorBrush = SolidColor(KronoColors.ChronoAmber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        onAnalyze(uiState.inputUrl)
                    },
                ),
                decorationBox = { inner ->
                    if (uiState.inputUrl.isEmpty()) {
                        Text(
                            text = "Coller un lien YouTube, TikTok, Reel, Facebook…",
                            fontSize = 12.5.sp,
                            color = KronoColors.InkMuted,
                        )
                    }
                    inner()
                },
            )

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                        if (!clip.isNullOrBlank()) {
                            onInputChange(clip)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = "Coller",
                    tint = KronoColors.InkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KronoColors.ChronoAmber)
                    .clickable(enabled = !uiState.isAnalyzing) {
                        focusManager.clearFocus()
                        onAnalyze(uiState.inputUrl)
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (uiState.isAnalyzing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF111111),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = Color(0xFF111111),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Analyser",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111111),
                        )
                    }
                }
            }
        }

        // Loading State
        if (uiState.isAnalyzing) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = KronoColors.ChronoAmber,
                )
                Column {
                    Text(
                        text = "Extraction des flux HD en cours…",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KronoColors.InkPrimary,
                    )
                    Text(
                        text = "Serveur IzyDownloader • Détection MP4 / MP3 / Sans filigrane",
                        fontSize = 11.5.sp,
                        color = KronoColors.InkSecondary,
                    )
                }
            }
        }

        // Error Banner with quick Diagnostic Log shortcut
        if (!uiState.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.AlertTerracottaDim)
                    .border(1.dp, KronoColors.AlertTerracotta.copy(alpha = 0.45f), RoundedCornerShape(KronoRadii.Control))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = uiState.errorMessage,
                    fontSize = 12.5.sp,
                    color = KronoColors.AlertTerracotta,
                )
                Text(
                    text = "Ouvrir les logs de diagnostic →",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = KronoColors.InkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.Surface.copy(alpha = 0.65f))
                        .clickable(onClick = onOpenLogs)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // Extracted Media Card + Formats Picker
        val media = uiState.media
        if (media != null) {
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KronoRadii.Card))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Card)),
            ) {
                // Thumbnail & Video Preview Card (tap Play to preview video before downloading)
                val previewStreamUrl = media.videoFormats.firstOrNull { !it.directUrl.isNullOrBlank() }?.directUrl
                    ?: media.url
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(195.dp)
                        .background(KronoColors.Surface)
                        .clickable {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    if (previewStreamUrl != media.url) {
                                        setDataAndType(Uri.parse(previewStreamUrl), "video/*")
                                    } else {
                                        data = Uri.parse(previewStreamUrl)
                                    }
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(intent, "Prévisualiser la vidéo"))
                            }.onFailure {
                                Toast.makeText(context, "Aucun lecteur vidéo disponible pour l'aperçu", Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = uiState.thumbnail
                    when {
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        uiState.isThumbnailLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = KronoColors.ChronoAmber,
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = KronoColors.InkMuted,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }

                    // Play Preview Badge in Center
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color(0xB3000000))
                            .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Prévisualiser la vidéo",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        KronoPillBadge(
                            text = media.platform.uppercase(),
                            containerColor = Color(0xCC000000),
                            contentColor = Color.White,
                        )
                        KronoPillBadge(
                            text = media.durationHuman,
                            containerColor = Color(0xCC000000),
                            contentColor = KronoColors.ChronoAmber,
                        )
                        KronoPillBadge(
                            text = "APERÇU",
                            containerColor = Color(0xCC000000),
                            contentColor = KronoColors.SignalEmerald,
                        )
                    }
                }

                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = media.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = KronoColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = media.uploader,
                        fontSize = 12.sp,
                        color = KronoColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Video / Audio Switcher Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KronoActionChip(
                    label = "Vidéo MP4 (${media.videoFormats.size})",
                    icon = Icons.Filled.Movie,
                    active = !showAudioTab,
                    onClick = { showAudioTab = false },
                )
                KronoActionChip(
                    label = "Audio MP3/M4A (${media.audioFormats.size})",
                    icon = Icons.Filled.AudioFile,
                    active = showAudioTab,
                    activeAccent = KronoColors.SignalEmerald,
                    activeBg = KronoColors.SignalEmeraldDim,
                    onClick = { showAudioTab = true },
                )
            }

            Spacer(Modifier.height(12.dp))

            val activeFormats = if (showAudioTab) media.audioFormats else media.videoFormats
            if (activeFormats.isEmpty()) {
                Text(
                    text = "Aucun format disponible dans cette catégorie.",
                    fontSize = 13.sp,
                    color = KronoColors.InkSecondary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeFormats.forEach { fmt ->
                        FormatRowCard(
                            format = fmt,
                            onDownload = { onDownloadFormat(media, fmt) },
                        )
                    }
                }
            }
        }

        // Recent Analyzed Links
        if (uiState.recentUrls.isNotEmpty() && media == null && !uiState.isAnalyzing) {
            Spacer(Modifier.height(18.dp))
            KronoSectionHeader(title = "Liens récents", trailing = "${uiState.recentUrls.size}")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.recentUrls.forEach { recent ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KronoRadii.Control))
                            .background(KronoColors.SurfaceElevated)
                            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                            .clickable {
                                onInputChange(recent)
                                onAnalyze(recent)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = recent,
                            style = KronoType.MonoData.copy(fontSize = 11.5.sp),
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FormatRowCard(
    format: IzyFormatItem,
    onDownload: () -> Unit,
) {
    val isAudio = format.type.equals("audio", ignoreCase = true)
    val accent = if (isAudio) KronoColors.SignalEmerald else KronoColors.ChronoAmber
    val accentDim = if (isAudio) KronoColors.SignalEmeraldDim else KronoColors.ChronoAmberDim

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KronoRadii.Control))
            .background(KronoColors.SurfaceElevated)
            .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
            .clickable(onClick = onDownload)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accentDim)
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Text(
                text = format.quality,
                style = KronoType.MonoData.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                color = accent,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = format.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = KronoColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${format.ext.uppercase()} • ${format.filesizeHuman}${if (format.needsMerge) " • Fusion HD" else " • Direct"}",
                style = KronoType.MonoData.copy(fontSize = 10.5.sp),
                color = KronoColors.InkSecondary,
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent)
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Télécharger",
                    tint = Color(0xFF111111),
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "IDM",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111111),
                )
            }
        }
    }
}

@Composable
private fun IzyConfigInput(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = label, fontSize = 11.sp, color = KronoColors.InkSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = KronoColors.InkPrimary, fontSize = 12.5.sp),
            cursorBrush = SolidColor(KronoColors.ChronoAmber),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(KronoRadii.Control))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, fontSize = 11.5.sp, color = KronoColors.InkMuted)
                inner()
            },
        )
    }
}
