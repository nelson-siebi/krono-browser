package com.krono.browser.feature.izydownloader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class IzyFormatItem(
    val formatId: String,
    val label: String,
    val quality: String,
    val ext: String,
    val type: String, // "video" or "audio"
    val filesizeHuman: String,
    val filesizeBytes: Long?,
    val directUrl: String?,
    val needsMerge: Boolean,
    val userAgent: String? = null,
    val fallbackDownloadUrl: String? = null,
)

data class IzyMediaMetadata(
    val id: String?,
    val url: String,
    val title: String,
    val durationHuman: String,
    val thumbnailUrl: String?,
    val uploader: String,
    val platform: String,
    val isPlaylist: Boolean,
    val videoFormats: List<IzyFormatItem>,
    val audioFormats: List<IzyFormatItem>,
)

data class IzyDownloaderUiState(
    val inputUrl: String = "",
    val apiBaseUrl: String = IzyDownloaderManager.API_BASE,
    val useBrowserSessionHeaders: Boolean = true,
    val customProxyUrl: String = "",
    val customCookieHeader: String = "",
    val isAnalyzing: Boolean = false,
    val isThumbnailLoading: Boolean = false,
    val media: IzyMediaMetadata? = null,
    val thumbnail: Bitmap? = null,
    val errorMessage: String? = null,
    val recentUrls: List<String> = emptyList(),
    val isVpnActive: Boolean = false,
    val networkSummary: String = "",
)

/**
 * Dedicated client for the live IzyDownloader Universal Media API v2.0.0
 * (`https://izydownloader.yellowbooster.site/api/v1/`).
 *
 * Supports configurable backend/proxy URL and optional browser session cookies/User-Agent
 * to handle YouTube datacenter IP blocks cleanly.
 */
class IzyDownloaderManager(
    private val onLog: (level: String, message: String) -> Unit = { _, _ -> },
    private val isVpnActiveProvider: () -> Boolean = { false },
    private val networkSummaryProvider: () -> String = { "" },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(IzyDownloaderUiState())
    val state: StateFlow<IzyDownloaderUiState> = _state.asStateFlow()

    fun setInputUrl(url: String) {
        _state.update { it.copy(inputUrl = url, errorMessage = null) }
    }

    fun updateNetworkConfig(
        apiBaseUrl: String,
        useBrowserSessionHeaders: Boolean,
        customProxyUrl: String,
        customCookieHeader: String,
    ) {
        val cleanBase = apiBaseUrl.trim().trimEnd('/').ifBlank { API_BASE }
        _state.update {
            it.copy(
                apiBaseUrl = cleanBase,
                useBrowserSessionHeaders = useBrowserSessionHeaders,
                customProxyUrl = customProxyUrl.trim(),
                customCookieHeader = customCookieHeader.trim(),
            )
        }
    }

    fun analyzeUrl(rawUrl: String, autoBypassEnabled: Boolean = true) {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) {
            _state.update { it.copy(errorMessage = "Colle un lien vidéo valide (YouTube, TikTok, Instagram, Facebook, X…).") }
            return
        }
        if (!cleaned.startsWith("http://", ignoreCase = true) && !cleaned.startsWith("https://", ignoreCase = true)) {
            _state.update { it.copy(errorMessage = "Le lien doit commencer par https://") }
            return
        }

        val vpnNow = isVpnActiveProvider()
        val netNow = networkSummaryProvider()
        _state.update {
            it.copy(
                inputUrl = cleaned,
                isAnalyzing = true,
                errorMessage = null,
                media = null,
                thumbnail = null,
                isVpnActive = vpnNow,
                networkSummary = netNow,
            )
        }
        onLog("INFO", "Analyse Izy : $cleaned (réseau=${netNow.ifBlank { "?" }}, autoBypass=$autoBypassEnabled)")

        scope.launch {
            try {
                val cfg = _state.value
                val ytId = if (autoBypassEnabled) extractYouTubeVideoId(cleaned) else null
                // Normalize m.youtube.com -> www.youtube.com for better server extraction consistency
                val normalizedUrl = if (ytId != null) "https://www.youtube.com/watch?v=$ytId" else cleaned
                val primaryMeta = runCatching { fetchMetadata(normalizedUrl, cfg) }
                if (primaryMeta.isFailure) {
                    onLog("WARN", "Serveur Izy indisponible/refusé : ${primaryMeta.exceptionOrNull()?.message ?: "erreur"}")
                }
                val metadata = when {
                    primaryMeta.isSuccess -> {
                        val m = primaryMeta.getOrThrow()
                        val hasOnlyPipedFallback = m.videoFormats.isNotEmpty() &&
                            m.videoFormats.all { it.formatId.startsWith("piped_", ignoreCase = true) }

                        if (ytId != null && (m.videoFormats.size <= 1 || hasOnlyPipedFallback)) {
                            val direct = fetchYouTubeDirectMetadata(ytId, normalizedUrl)
                            // Never keep an IP-locked piped_v_hd URL if it returns HTTP 403 from the phone!
                            val verifiedPipedVideos = m.videoFormats.filter { fmt ->
                                if (fmt.formatId.startsWith("piped_", ignoreCase = true)) {
                                    val u = fmt.directUrl
                                    !u.isNullOrBlank() && isStreamReachable(u, CHROME_UA)
                                } else {
                                    true
                                }
                            }
                            val nonPipedServerAudios = m.audioFormats.filterNot {
                                it.formatId.startsWith("piped_", ignoreCase = true)
                            }
                            if (direct != null && (direct.videoFormats.isNotEmpty() || direct.audioFormats.isNotEmpty())) {
                                val mergedVideos = (direct.videoFormats + verifiedPipedVideos)
                                    .distinctBy { "${it.quality}_${it.ext}_${it.label}" }
                                val mergedAudios = (direct.audioFormats + if (hasOnlyPipedFallback) emptyList() else nonPipedServerAudios)
                                    .distinctBy { "${it.quality}_${it.ext}_${it.label}" }
                                m.copy(
                                    platform = "YouTube HD (Auto)",
                                    videoFormats = mergedVideos,
                                    audioFormats = mergedAudios,
                                )
                            } else if (hasOnlyPipedFallback && verifiedPipedVideos.isEmpty()) {
                                throw IllegalStateException(
                                    "YouTube bloque temporairement le téléchargement direct de cette vidéo (vérification anti-bot / PO-Token). " +
                                        "Aucun lien téléchargeable n'a répondu HTTP 200.",
                                )
                            } else {
                                m.copy(videoFormats = verifiedPipedVideos)
                            }
                        } else {
                            m
                        }
                    }
                    ytId != null -> {
                        fetchYouTubeDirectMetadata(ytId, normalizedUrl) ?: throw primaryMeta.exceptionOrNull()!!
                    }
                    else -> throw primaryMeta.exceptionOrNull()!!
                }
                onLog("INFO", "Extraction OK : ${metadata.platform} • ${metadata.videoFormats.size} vidéos / ${metadata.audioFormats.size} audios")
                _state.update { cur ->
                    val nextRecent = (listOf(cleaned) + cur.recentUrls.filterNot { it == cleaned }).take(6)
                    cur.copy(
                        isAnalyzing = false,
                        media = metadata,
                        errorMessage = null,
                        recentUrls = nextRecent,
                    )
                }

                // Load HD thumbnail in background (with fallback to YouTube hqdefault.jpg if WebP fails)
                val thumbUrl = metadata.thumbnailUrl
                if (!thumbUrl.isNullOrBlank()) {
                    _state.update { it.copy(isThumbnailLoading = true) }
                    var bmp = fetchBitmap(thumbUrl)
                    if (bmp == null && !metadata.id.isNullOrBlank() && metadata.platform.contains("youtube", ignoreCase = true)) {
                        bmp = fetchBitmap("https://i.ytimg.com/vi/${metadata.id}/hqdefault.jpg")
                    }
                    _state.update { cur ->
                        if (cur.media?.url == metadata.url) {
                            cur.copy(thumbnail = bmp, isThumbnailLoading = false)
                        } else {
                            cur.copy(isThumbnailLoading = false)
                        }
                    }
                }
            } catch (e: Exception) {
                val rawErr = e.message ?: "Impossible d'analyser ce média pour le moment."
                onLog("ERROR", "Échec analyse Izy : $rawErr (VPN=$vpnNow)")
                val isBlockErr = rawErr.contains("bot", ignoreCase = true) ||
                    rawErr.contains("sign in", ignoreCase = true) ||
                    rawErr.contains("403", ignoreCase = true) ||
                    rawErr.contains("proxy", ignoreCase = true) ||
                    rawErr.contains("PO-Token", ignoreCase = true)
                val friendlyErr = buildString {
                    append(rawErr)
                    if (vpnNow && isBlockErr) {
                        append("\n\nVPN détecté : YouTube bloque ou interrompt souvent les téléchargements sur les IP VPN (erreur 403 / proxy). Essaie de mettre ton VPN en pause ou de changer de pays.")
                    } else if (isBlockErr && !rawErr.contains("Réseau")) {
                        append("\n\nAstuce : vérifie que « Contournement auto IzyDownloader » est activé dans Paramètres ou configure un proxy/cookies dans Réseau.")
                    }
                }
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        isThumbnailLoading = false,
                        errorMessage = friendlyErr,
                    )
                }
            }
        }
    }

    fun buildDownloadUrl(media: IzyMediaMetadata, format: IzyFormatItem): String {
        // Direct CDN streams download straight from YouTube CDN with the matching User-Agent
        if (!format.directUrl.isNullOrBlank() && !format.needsMerge) {
            return format.directUrl
        }
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val apiBase = _state.value.apiBaseUrl.trimEnd('/').ifBlank { API_BASE }
        return StringBuilder("$apiBase/api/v1/download")
            .append("?url=").append(enc(media.url))
            .append("&format_id=").append(enc(format.formatId))
            .append("&title=").append(enc(media.title.take(72)))
            .toString()
    }

    fun buildFallbackDownloadUrl(media: IzyMediaMetadata, format: IzyFormatItem): String? {
        if (!format.fallbackDownloadUrl.isNullOrBlank()) return format.fallbackDownloadUrl
        return null
    }

    /**
     * Fetches a fresh signed CDN URL for an expired YouTube download (HTTP 403 mid-download or after Pause).
     * Returns Pair(freshDirectUrl, matchingUserAgent), or null if unavailable.
     */
    suspend fun refreshDirectStreamUrl(
        sourceUrl: String,
        formatId: String?,
        autoBypassEnabled: Boolean = true,
    ): Pair<String, String?>? {
        if (!autoBypassEnabled) return null
        val ytId = extractYouTubeVideoId(sourceUrl) ?: return null
        val normalizedUrl = "https://www.youtube.com/watch?v=$ytId"
        val freshMeta = runCatching { fetchYouTubeDirectMetadata(ytId, normalizedUrl) }.getOrNull() ?: return null
        val allFormats = freshMeta.videoFormats + freshMeta.audioFormats
        val matched = if (!formatId.isNullOrBlank()) {
            allFormats.firstOrNull { it.formatId == formatId }
        } else {
            null
        } ?: freshMeta.videoFormats.firstOrNull() ?: freshMeta.audioFormats.firstOrNull()
        val freshUrl = matched?.directUrl?.takeIf { it.isNotBlank() } ?: return null
        return Pair(freshUrl, matched.userAgent)
    }

    fun buildSuggestedFileName(media: IzyMediaMetadata, format: IzyFormatItem): String {
        val safeTitle = media.title
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(56)
            .ifBlank { "izy_media" }
        val safeQuality = format.quality
            .replace(Regex("[^a-zA-Z0-9]"), "")
            .take(12)
        val ext = format.ext.lowercase().ifBlank { if (format.type == "audio") "mp3" else "mp4" }
        return if (safeQuality.isNotBlank()) "${safeTitle}_${safeQuality}.$ext" else "$safeTitle.$ext"
    }

    private suspend fun fetchMetadata(targetUrl: String, cfg: IzyDownloaderUiState): IzyMediaMetadata = withContext(Dispatchers.IO) {
        val apiBase = cfg.apiBaseUrl.trimEnd('/').ifBlank { API_BASE }
        val conn = (URL("$apiBase/api/v1/extract").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 55_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty(
                "User-Agent",
                if (cfg.useBrowserSessionHeaders) {
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                } else {
                    "KronoBrowser/1.2 (IzyDownloader)"
                },
            )
            setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8")
        }
        try {
            val payloadObj = JSONObject().put("url", targetUrl)
            if (cfg.useBrowserSessionHeaders) {
                if (cfg.customProxyUrl.isNotBlank()) {
                    payloadObj.put("proxy", cfg.customProxyUrl)
                }
                if (cfg.customCookieHeader.isNotBlank()) {
                    payloadObj.put("cookies", cfg.customCookieHeader)
                }
            }
            conn.outputStream.use { it.write(payloadObj.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: throw IllegalStateException("Réponse vide du serveur IzyDownloader (HTTP $code)")

            if (code !in 200..299) {
                val parsedErr = runCatching { JSONObject(body).optString("error").ifBlank { JSONObject(body).optString("detail") } }.getOrNull()
                throw IllegalStateException(parsedErr?.takeIf { it.isNotBlank() } ?: "Erreur serveur IzyDownloader (HTTP $code)")
            }

            val root = JSONObject(body)
            if (!root.optBoolean("success", false)) {
                throw IllegalStateException(root.optString("error", "Extraction refusée par le serveur"))
            }
            val data = root.optJSONObject("data")
                ?: throw IllegalStateException("Aucune métadonnée trouvée pour ce lien")

            IzyMediaMetadata(
                id = data.optString("id").takeIf { it.isNotBlank() && it != "null" },
                url = data.optString("url", targetUrl),
                title = data.optString("title", "Média sans titre"),
                durationHuman = data.optString("duration_human", "--:--"),
                thumbnailUrl = data.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" },
                uploader = data.optString("uploader", "Créateur inconnu"),
                platform = data.optString("platform", detectPlatformLabel(targetUrl) ?: "Web"),
                isPlaylist = data.optBoolean("is_playlist", false),
                videoFormats = parseFormats(data.optJSONArray("video_formats"), "video"),
                audioFormats = parseFormats(data.optJSONArray("audio_formats"), "audio"),
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun parseFormats(arr: JSONArray?, fallbackType: String): List<IzyFormatItem> {
        if (arr == null) return emptyList()
        val list = ArrayList<IzyFormatItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val fid = obj.optString("format_id")
            if (fid.isBlank()) continue
            list.add(
                IzyFormatItem(
                    formatId = fid,
                    label = obj.optString("label", fid),
                    quality = obj.optString("quality", "Standard"),
                    ext = obj.optString("ext", if (fallbackType == "audio") "mp3" else "mp4"),
                    type = obj.optString("type", fallbackType),
                    filesizeHuman = obj.optString("filesize_human", "Taille auto"),
                    filesizeBytes = if (obj.isNull("filesize_bytes")) null else obj.optLong("filesize_bytes"),
                    directUrl = obj.optString("direct_url").takeIf { it.isNotBlank() && it != "null" },
                    needsMerge = obj.optBoolean("needs_merge", false),
                ),
            )
        }
        return list
    }

    private suspend fun fetchBitmap(urlStr: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/jpeg,image/png,image/webp,image/*,*/*")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36",
                )
            }
            try {
                if (conn.responseCode in 200..299) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.isNotEmpty()) {
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else {
                        null
                    }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun fetchFreshVisitorData(): String {
        return runCatching {
            val conn = (URL("https://www.youtube.com/sw.js_data").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    Regex("\"(Cg[A-Za-z0-9_%-]{16,})\"").find(txt)?.groupValues?.get(1) ?: ""
                } else {
                    ""
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault("")
    }

    private fun isStreamReachable(urlStr: String, userAgent: String): Boolean {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9_000
                readTimeout = 9_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Range", "bytes=0-1023")
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private data class InnertubeClientSpec(
        val clientName: String,
        val clientVersion: String,
        val clientIdHeader: String,
        val userAgent: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null,
    )

    private suspend fun fetchYouTubeDirectMetadata(videoId: String, originalUrl: String): IzyMediaMetadata? = withContext(Dispatchers.IO) {
        val visitorData = fetchFreshVisitorData()
        val clientSpecs = listOf(
            InnertubeClientSpec(
                clientName = "ANDROID_VR",
                clientVersion = "1.60.19",
                clientIdHeader = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                osName = "Android",
                osVersion = "12L",
                androidSdkVersion = 32,
            ),
            InnertubeClientSpec(
                clientName = "ANDROID",
                clientVersion = "20.10.38",
                clientIdHeader = "3",
                userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
                androidSdkVersion = 34,
            ),
            InnertubeClientSpec(
                clientName = "IOS",
                clientVersion = "20.10.4",
                clientIdHeader = "5",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
            ),
            InnertubeClientSpec(
                clientName = "VISIONOS",
                clientVersion = "0.1",
                clientIdHeader = "101",
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1",
                osName = "visionOS",
                osVersion = "1.3.21O771",
            ),
        )
        var bestMeta: IzyMediaMetadata? = null

        for (spec in clientSpecs) {
            val result = runCatching {
                val conn = (URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 16_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", spec.userAgent)
                    setRequestProperty("Origin", "https://www.youtube.com")
                    setRequestProperty("X-YouTube-Client-Name", spec.clientIdHeader)
                    setRequestProperty("X-YouTube-Client-Version", spec.clientVersion)
                    if (visitorData.isNotBlank()) {
                        setRequestProperty("X-Goog-Visitor-Id", visitorData)
                    }
                }
                try {
                    val clientObj = JSONObject()
                        .put("clientName", spec.clientName)
                        .put("clientVersion", spec.clientVersion)
                        .put("hl", "fr")
                        .put("gl", "FR")
                    if (visitorData.isNotBlank()) clientObj.put("visitorData", visitorData)
                    if (spec.deviceMake != null) clientObj.put("deviceMake", spec.deviceMake)
                    if (spec.deviceModel != null) clientObj.put("deviceModel", spec.deviceModel)
                    if (spec.osName != null) clientObj.put("osName", spec.osName)
                    if (spec.osVersion != null) clientObj.put("osVersion", spec.osVersion)
                    if (spec.androidSdkVersion != null) clientObj.put("androidSdkVersion", spec.androidSdkVersion)

                    val body = JSONObject().apply {
                        put("videoId", videoId)
                        put("contentCheckOk", true)
                        put("racyCheckOk", true)
                        put("context", JSONObject().put("client", clientObj))
                    }
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val root = JSONObject(raw)
                    val playability = root.optJSONObject("playabilityStatus")?.optString("status") ?: ""
                    if (playability != "OK") return@runCatching null

                    val details = root.optJSONObject("videoDetails") ?: return@runCatching null
                    val streaming = root.optJSONObject("streamingData") ?: return@runCatching null
                    val title = details.optString("title", "Vidéo YouTube")
                    val author = details.optString("author", "YouTube")
                    val lenSec = details.optString("lengthSeconds", "0").toLongOrNull() ?: 0L
                    val durationStr = if (lenSec > 0) "%d:%02d".format(lenSec / 60, lenSec % 60) else "--:--"

                    val muxedVideos = ArrayList<IzyFormatItem>()
                    val adaptiveVideos = ArrayList<IzyFormatItem>()
                    val audios = ArrayList<IzyFormatItem>()

                    fun parseStreamArray(arr: JSONArray?, isMuxed: Boolean) {
                        if (arr == null) return
                        for (i in 0 until arr.length()) {
                            val f = arr.optJSONObject(i) ?: continue
                            val directUrl = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                            val mime = f.optString("mimeType", "")
                            val itag = f.optInt("itag", i).toString()
                            val rawLen = f.optString("contentLength").toLongOrNull()
                            val bitrate = f.optLong("averageBitrate", f.optLong("bitrate", 0L))
                            val sizeBytes = rawLen ?: if (bitrate > 0L && lenSec > 0L) (bitrate * lenSec) / 8L else null
                            val sizeHuman = if (sizeBytes != null && sizeBytes > 0) {
                                "%.1f Mo".format(sizeBytes / (1024.0 * 1024.0))
                            } else {
                                "Direct"
                            }
                            if (mime.startsWith("video/")) {
                                val height = f.optInt("height", 0)
                                val qLabel = f.optString("qualityLabel").ifBlank {
                                    if (height > 0) "${height}p" else f.optString("quality", "HD")
                                }
                                val ext = if (mime.contains("webm")) "webm" else "mp4"
                                val item = IzyFormatItem(
                                    formatId = itag,
                                    label = if (isMuxed) "$qLabel (${ext.uppercase()} Audio+Vidéo)" else "$qLabel (${ext.uppercase()} Vidéo HD)",
                                    quality = qLabel,
                                    ext = ext,
                                    type = "video",
                                    filesizeHuman = sizeHuman,
                                    filesizeBytes = sizeBytes,
                                    directUrl = directUrl,
                                    needsMerge = false,
                                    userAgent = spec.userAgent,
                                )
                                if (isMuxed) muxedVideos.add(item) else adaptiveVideos.add(item)
                            } else if (mime.startsWith("audio/")) {
                                val ext = if (mime.contains("mp4")) "m4a" else "webm"
                                val kbps = (f.optInt("averageBitrate", 128000) / 1000).coerceAtLeast(64)
                                audios.add(
                                    IzyFormatItem(
                                        formatId = itag,
                                        label = "Audio ${kbps} kbps (${ext.uppercase()})",
                                        quality = "${kbps}kbps",
                                        ext = ext,
                                        type = "audio",
                                        filesizeHuman = sizeHuman,
                                        filesizeBytes = sizeBytes,
                                        directUrl = directUrl,
                                        needsMerge = false,
                                        userAgent = spec.userAgent,
                                    ),
                                )
                            }
                        }
                    }

                    parseStreamArray(streaming.optJSONArray("formats"), isMuxed = true)
                    parseStreamArray(streaming.optJSONArray("adaptiveFormats"), isMuxed = false)

                    if (muxedVideos.isEmpty() && adaptiveVideos.isEmpty() && audios.isEmpty()) return@runCatching null

                    // Verify ACTUAL playability with the EXACT matching User-Agent before exposing formats!
                    val muxedOk = muxedVideos.firstOrNull()?.directUrl?.let { isStreamReachable(it, spec.userAgent) } ?: false
                    val adaptiveOk = adaptiveVideos.firstOrNull()?.directUrl?.let { isStreamReachable(it, spec.userAgent) } ?: false
                    val audioOk = audios.firstOrNull()?.directUrl?.let { isStreamReachable(it, spec.userAgent) } ?: false

                    val verifiedMuxed = if (muxedOk) muxedVideos else emptyList()
                    val verifiedAdaptive = if (adaptiveOk) adaptiveVideos else emptyList()
                    val verifiedAudios = if (audioOk) audios else emptyList()

                    if (verifiedMuxed.isEmpty() && verifiedAdaptive.isEmpty() && verifiedAudios.isEmpty()) {
                        return@runCatching null
                    }

                    val sortedAdaptive = verifiedAdaptive
                        .distinctBy { "${it.quality}_${it.ext}" }
                        .sortedByDescending { item ->
                            Regex("(\\d{3,4})p").find(item.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        }
                    val allVideos = (verifiedMuxed + sortedAdaptive)
                        .distinctBy { "${it.quality}_${it.label}" }
                        .take(10)

                    val sortedAudios = verifiedAudios
                        .distinctBy { "${it.quality}_${it.ext}" }
                        .sortedByDescending { item ->
                            Regex("(\\d+)").find(item.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        }
                        .take(5)

                    IzyMediaMetadata(
                        id = videoId,
                        url = originalUrl,
                        title = title,
                        durationHuman = durationStr,
                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        uploader = author,
                        platform = "YouTube Direct (${spec.clientName})",
                        isPlaylist = false,
                        videoFormats = allVideos,
                        audioFormats = sortedAudios,
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()

            if (result != null) {
                if (bestMeta == null || result.videoFormats.size > bestMeta.videoFormats.size) {
                    bestMeta = result
                }
                if (bestMeta.videoFormats.isNotEmpty()) {
                    return@withContext bestMeta
                }
            }
        }
        bestMeta
    }

    companion object {
        const val API_BASE = "https://izydownloader.yellowbooster.site"
        const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun extractYouTubeVideoId(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val patterns = listOf(
                Regex("(?:youtube\\.com/watch\\?.*v=|youtu\\.be/|youtube\\.com/shorts/|youtube\\.com/embed/)([A-Za-z0-9_-]{11})"),
            )
            for (p in patterns) {
                val m = p.find(url)
                if (m != null) return m.groupValues[1]
            }
            return null
        }

        fun detectPlatformLabel(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val lower = url.lowercase()
            return when {
                lower.contains("youtube.com/watch") || lower.contains("youtube.com/shorts") || lower.contains("youtu.be/") -> "YouTube"
                lower.contains("tiktok.com/") || lower.contains("vm.tiktok.com/") -> "TikTok"
                lower.contains("instagram.com/reel") || lower.contains("instagram.com/p/") || lower.contains("instagram.com/tv/") -> "Instagram"
                lower.contains("facebook.com/watch") || lower.contains("facebook.com/reel") || lower.contains("fb.watch/") || lower.contains("facebook.com/share/v/") -> "Facebook"
                lower.contains("twitter.com/") && lower.contains("/status/") -> "X / Twitter"
                lower.contains("x.com/") && lower.contains("/status/") -> "X / Twitter"
                lower.contains("soundcloud.com/") -> "SoundCloud"
                lower.contains("vimeo.com/") -> "Vimeo"
                lower.contains("dailymotion.com/video/") -> "Dailymotion"
                lower.contains("reddit.com/r/") && lower.contains("/comments/") -> "Reddit"
                else -> null
            }
        }

        fun isSupportedSocialMediaUrl(url: String?): Boolean = detectPlatformLabel(url) != null
    }
}
