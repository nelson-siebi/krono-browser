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
)

/**
 * Dedicated client for the live IzyDownloader Universal Media API v2.0.0
 * (`https://izydownloader.yellowbooster.site/api/v1/`).
 *
 * Supports configurable backend/proxy URL and optional browser session cookies/User-Agent
 * to handle YouTube datacenter IP blocks cleanly.
 */
class IzyDownloaderManager {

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

        _state.update {
            it.copy(
                inputUrl = cleaned,
                isAnalyzing = true,
                errorMessage = null,
                media = null,
                thumbnail = null,
            )
        }

        scope.launch {
            try {
                val cfg = _state.value
                val ytId = if (autoBypassEnabled) extractYouTubeVideoId(cleaned) else null
                val primaryMeta = runCatching { fetchMetadata(cleaned, cfg) }
                val metadata = when {
                    primaryMeta.isSuccess -> {
                        val m = primaryMeta.getOrThrow()
                        // If YouTube server returned <= 1 video format (e.g. datacenter throttle without proxy),
                        // silently enrich with all resolutions directly from the phone's own IP!
                        if (ytId != null && m.videoFormats.size <= 1) {
                            val direct = fetchYouTubeDirectMetadata(ytId, cleaned)
                            if (direct != null && direct.videoFormats.size > m.videoFormats.size) {
                                val mergedVideos = (m.videoFormats + direct.videoFormats)
                                    .distinctBy { "${it.quality}_${it.ext}" }
                                val mergedAudios = (m.audioFormats + direct.audioFormats)
                                    .distinctBy { "${it.quality}_${it.ext}" }
                                m.copy(
                                    platform = "YouTube HD (Auto)",
                                    videoFormats = mergedVideos,
                                    audioFormats = mergedAudios,
                                )
                            } else {
                                m
                            }
                        } else {
                            m
                        }
                    }
                    ytId != null -> {
                        fetchYouTubeDirectMetadata(ytId, cleaned) ?: throw primaryMeta.exceptionOrNull()!!
                    }
                    else -> throw primaryMeta.exceptionOrNull()!!
                }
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
                val friendlyErr = if (rawErr.contains("bot", ignoreCase = true) ||
                    rawErr.contains("sign in", ignoreCase = true) ||
                    rawErr.contains("403", ignoreCase = true) ||
                    rawErr.contains("youtube", ignoreCase = true)
                ) {
                    "$rawErr\n\nAstuce : vérifiez que « Contournement auto IzyDownloader » est activé dans Paramètres ou configurez un proxy dans ⚙ Proxy."
                } else {
                    rawErr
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
        // Direct device-extracted streams download straight from CDN on the phone's own IP!
        if (!format.directUrl.isNullOrBlank() && !format.needsMerge &&
            (media.platform.contains("Direct", ignoreCase = true) || media.platform.contains("Auto", ignoreCase = true))
        ) {
            return format.directUrl
        }
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val apiBase = _state.value.apiBaseUrl.trimEnd('/').ifBlank { API_BASE }
        val base = StringBuilder("$apiBase/api/v1/download")
            .append("?url=").append(enc(media.url))
            .append("&format_id=").append(enc(format.formatId))
            .append("&title=").append(enc(media.title.take(72)))
        if (!format.directUrl.isNullOrBlank() && !format.needsMerge) {
            base.append("&direct_url=").append(enc(format.directUrl))
        }
        return base.toString()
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
            connectTimeout = 15_000
            readTimeout = 45_000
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

    private suspend fun fetchYouTubeDirectMetadata(videoId: String, originalUrl: String): IzyMediaMetadata? = withContext(Dispatchers.IO) {
        val clients = listOf(
            Triple("ANDROID_VR", "1.60.19", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"),
            Triple("ANDROID_TESTSUITE", "1.9", "com.google.android.youtube/1.9 (Linux; U; Android 14) gzip"),
            Triple("IOS", "19.45.4", "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"),
            Triple("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36"),
        )
        var bestMeta: IzyMediaMetadata? = null

        for ((clientName, clientVersion, ua) in clients) {
            val result = runCatching {
                val conn = (URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 16_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Origin", "https://www.youtube.com")
                }
                try {
                    val body = JSONObject().apply {
                        put("videoId", videoId)
                        put("contentCheckOk", true)
                        put("racyCheckOk", true)
                        put(
                            "context",
                            JSONObject().put(
                                "client",
                                JSONObject()
                                    .put("clientName", clientName)
                                    .put("clientVersion", clientVersion)
                                    .put("hl", "fr")
                                    .put("gl", "FR"),
                            ),
                        )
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

                    val videos = ArrayList<IzyFormatItem>()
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
                                val tag = if (isMuxed) "${ext.uppercase()} Audio+Vidéo" else "${ext.uppercase()} HD"
                                videos.add(
                                    IzyFormatItem(
                                        formatId = itag,
                                        label = "$qLabel ($tag)",
                                        quality = qLabel,
                                        ext = ext,
                                        type = "video",
                                        filesizeHuman = sizeHuman,
                                        filesizeBytes = sizeBytes,
                                        directUrl = directUrl,
                                        needsMerge = false,
                                    ),
                                )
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
                                    ),
                                )
                            }
                        }
                    }

                    parseStreamArray(streaming.optJSONArray("formats"), isMuxed = true)
                    parseStreamArray(streaming.optJSONArray("adaptiveFormats"), isMuxed = false)

                    if (videos.isEmpty() && audios.isEmpty()) return@runCatching null

                    val sortedVideos = videos
                        .distinctBy { "${it.quality}_${it.ext}" }
                        .sortedByDescending { item ->
                            Regex("(\\d{3,4})p").find(item.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        }
                        .take(10)

                    val sortedAudios = audios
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
                        platform = "YouTube Direct Auto",
                        isPlaylist = false,
                        videoFormats = sortedVideos,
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
                if (bestMeta.videoFormats.size >= 4) {
                    return@withContext bestMeta
                }
            }
        }
        bestMeta
    }

    companion object {
        const val API_BASE = "https://izydownloader.yellowbooster.site"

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
