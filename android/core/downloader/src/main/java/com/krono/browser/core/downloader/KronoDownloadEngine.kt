package com.krono.browser.core.downloader

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class DownloadStatus {
    PROBING,
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
}

data class DownloadSegment(
    val index: Int,
    val startByte: Long,
    val endByte: Long, // inclusive; -1 if unknown total size
    val downloadedBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = if (endByte >= startByte) endByte - startByte + 1L else 0L

    val isComplete: Boolean
        get() = totalBytes > 0 && downloadedBytes >= totalBytes

    val progressFraction: Float
        get() = if (totalBytes <= 0) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class RefreshedStream(
    val url: String,
    val userAgent: String? = null,
)

data class DownloadTaskItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val outputPath: String,
    val totalBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val requestedSegments: Int = 8,
    val segments: List<DownloadSegment> = emptyList(),
    val status: DownloadStatus = DownloadStatus.PROBING,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val customUserAgent: String? = null,
    val fallbackUrl: String? = null,
    val fallbackUserAgent: String? = null,
    val sourceUrl: String? = null,
    val sourceFormatId: String? = null,
) {
    val downloadedBytes: Long
        get() = segments.sumOf { it.downloadedBytes }

    val progressFraction: Float
        get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)

    /** Estimated remaining time in seconds, or -1 if unknown. */
    val etaSeconds: Long
        get() {
            if (status != DownloadStatus.RUNNING || totalBytes <= 0L || speedBytesPerSec <= 0L) return -1L
            val remaining = (totalBytes - downloadedBytes).coerceAtLeast(0L)
            return remaining / speedBytesPerSec
        }
}

private class PermanentHttpException(val statusCode: Int, message: String) : RuntimeException(message)

/**
 * IDM-style multi-segment HTTP Range download engine for Android with:
 * - Atomic JSON disk persistence (`krono_downloads.json`) for exact byte-level resume after restart
 * - Real-time speed & ETA calculation
 * - Automatic ForegroundService notification hook so downloads survive app switching & screen-off
 * - Fail-fast handling on permanent HTTP errors (403/404/410/500) + automatic YouTube URL refresh & ?range= fallback
 */
class KronoDownloadEngine(
    private val appContext: Context,
    private val onActiveDownloadsChanged: (List<DownloadTaskItem>) -> Unit = {},
    private val onDownloadCompleted: (DownloadTaskItem) -> Unit = {},
    private val onRefreshStreamUrl: (suspend (DownloadTaskItem) -> RefreshedStream?)? = null,
    private val maxConcurrentDownloadsProvider: () -> Int = { 2 },
    private val autoRetryEnabledProvider: () -> Boolean = { true },
    private val wifiOnlyProvider: () -> Boolean = { false },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val manifestFile = File(appContext.filesDir, "krono_downloads.json")

    private val _downloads = MutableStateFlow<List<DownloadTaskItem>>(emptyList())
    val downloads: StateFlow<List<DownloadTaskItem>> = _downloads.asStateFlow()

    init {
        val restored = loadManifest()
        if (restored.isNotEmpty()) {
            _downloads.value = restored
        }
    }

    fun enqueue(
        rawUrl: String,
        requestedSegments: Int = 8,
        customFileName: String? = null,
        customUserAgent: String? = null,
        fallbackUrl: String? = null,
        fallbackUserAgent: String? = null,
        sourceUrl: String? = null,
        sourceFormatId: String? = null,
    ): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null

        // 1. Native support for inline Base64 data: URIs (very common on Google Images!)
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            return enqueueDataUri(trimmed, customFileName)
        }

        // 2. Unwrap Google Images /imgres?imgurl=... redirect wrappers
        val url = unwrapGoogleImageUrl(trimmed)

        val fileName = sanitizeFileName(customFileName) ?: deriveFileName(url)
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        val outFile = File(dir, fileName)

        val task = DownloadTaskItem(
            url = url,
            fileName = fileName,
            outputPath = outFile.absolutePath,
            requestedSegments = requestedSegments.coerceIn(1, 8),
            status = DownloadStatus.QUEUED,
            customUserAgent = customUserAgent?.takeIf { it.isNotBlank() },
            fallbackUrl = fallbackUrl?.takeIf { it.isNotBlank() && it != url },
            fallbackUserAgent = fallbackUserAgent?.takeIf { it.isNotBlank() },
            sourceUrl = sourceUrl?.takeIf { it.isNotBlank() },
            sourceFormatId = sourceFormatId?.takeIf { it.isNotBlank() },
        )
        _downloads.update { listOf(task) + it }
        saveManifestAsync()
        dispatchQueuedTasks()
        notifyForegroundState()
        return task.id
    }

    private fun enqueueDataUri(dataUri: String, customFileName: String?): String? {
        val commaIdx = dataUri.indexOf(',')
        if (commaIdx <= 5) return null
        val meta = dataUri.substring(5, commaIdx) // e.g. "image/jpeg;base64"
        val mime = meta.substringBefore(';').trim().lowercase()
        val isBase64 = meta.contains("base64", ignoreCase = true)
        val payload = dataUri.substring(commaIdx + 1)

        val ext = extensionForMimeType(mime) ?: "jpg"
        val baseName = sanitizeFileName(customFileName)?.substringBeforeLast('.')
            ?: "krono_image_${System.currentTimeMillis() / 1000}"
        val fileName = "$baseName.$ext"
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        dir.mkdirs()
        val outFile = File(dir, fileName)

        val task = DownloadTaskItem(
            url = dataUri.take(120),
            fileName = fileName,
            outputPath = outFile.absolutePath,
            requestedSegments = 1,
            status = DownloadStatus.RUNNING,
        )
        _downloads.update { listOf(task) + it }

        scope.launch {
            try {
                val bytes = if (isBase64) {
                    android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
                } else {
                    java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
                }
                outFile.writeBytes(bytes)
                exportToPublicDownloads(outFile, fileName)
                val size = bytes.size.toLong()
                updateTask(task.id) {
                    it.copy(
                        totalBytes = size,
                        segments = listOf(DownloadSegment(0, 0L, (size - 1L).coerceAtLeast(0L), size)),
                        status = DownloadStatus.COMPLETED,
                        speedBytesPerSec = 0L,
                    )
                }
                saveManifestAsync()
                _downloads.value.firstOrNull { it.id == task.id }?.let { onDownloadCompleted(it) }
            } catch (t: Throwable) {
                updateTask(task.id) {
                    it.copy(status = DownloadStatus.FAILED, errorMessage = t.message ?: "Image invalide")
                }
                saveManifestAsync()
            } finally {
                notifyForegroundState()
            }
        }
        return task.id
    }

    private fun unwrapGoogleImageUrl(rawUrl: String): String {
        return runCatching {
            val uri = android.net.Uri.parse(rawUrl)
            if (uri.path?.contains("imgres") == true) {
                uri.getQueryParameter("imgurl")?.takeIf { it.startsWith("http") } ?: rawUrl
            } else {
                rawUrl
            }
        }.getOrDefault(rawUrl)
    }

    private fun sanitizeFileName(name: String?): String? {
        val clean = name?.trim()?.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")?.take(96)
        return clean?.takeIf { it.isNotBlank() }
    }

    fun pause(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PROBING || it.status == DownloadStatus.QUEUED) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, errorMessage = null)
            } else {
                it
            }
        }
        saveManifestAsync()
        dispatchQueuedTasks()
        notifyForegroundState()
    }

    fun resume(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.PROBING || task.status == DownloadStatus.COMPLETED) return
        updateTask(taskId) { it.copy(status = DownloadStatus.QUEUED, errorMessage = null) }
        saveManifestAsync()
        dispatchQueuedTasks()
        notifyForegroundState()
    }

    fun remove(taskId: String, deleteFile: Boolean = false) {
        activeJobs.remove(taskId)?.cancel()
        val target = _downloads.value.firstOrNull { it.id == taskId }
        if (deleteFile && target != null) {
            runCatching { File(target.outputPath).delete() }
        }
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        saveManifestAsync()
        dispatchQueuedTasks()
        notifyForegroundState()
    }

    @Synchronized
    private fun dispatchQueuedTasks() {
        val maxConcurrent = maxConcurrentDownloadsProvider().coerceIn(1, 5)
        if (wifiOnlyProvider() && !isOnWifi()) {
            _downloads.update { list ->
                list.map { item ->
                    if (item.status == DownloadStatus.QUEUED) {
                        item.copy(errorMessage = "En attente du Wi-Fi…")
                    } else {
                        item
                    }
                }
            }
            return
        }
        while (activeJobs.size < maxConcurrent) {
            val next = _downloads.value
                .lastOrNull { it.status == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id) }
                ?: break
            updateTask(next.id) { it.copy(status = DownloadStatus.PROBING, errorMessage = null) }
            launchTask(next.id)
        }
    }

    private fun isOnWifi(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }

    private fun launchTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            try {
                val current = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch

                // 1. Probe real Content-Length & Range support
                //    - Skip HEAD on server-merged /api/v1/download (prevents duplicate ffmpeg merge)
                //    - Skip HEAD on googlevideo.com (prevents extra 403/throttling & uses 1 clean resumable stream)
                val isServerMergeStream = current.url.contains("/api/v1/download", ignoreCase = true)
                val isYouTubeCdn = current.url.contains("googlevideo.com", ignoreCase = true)
                val planned = if (current.segments.isEmpty()) {
                    val probe = if (isServerMergeStream || isYouTubeCdn) {
                        ProbeResult(contentLength = 0L, supportsRange = false)
                    } else {
                        probeRemoteFile(current.url, current.customUserAgent, current.fileName)
                    }
                    val resolvedName = refineFileNameWithProbe(
                        currentName = current.fileName,
                        dispositionName = probe.dispositionFileName,
                        contentType = probe.contentType,
                    )
                    val dir = File(current.outputPath).parentFile
                        ?: appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: appContext.filesDir
                    val resolvedPath = File(dir, resolvedName).absolutePath

                    val effectiveSegments = when {
                        isServerMergeStream || isYouTubeCdn || current.requestedSegments <= 1 -> 1
                        probe.supportsRange -> current.requestedSegments
                        else -> 1
                    }
                    val segs = planSegments(
                        totalBytes = probe.contentLength,
                        requestedSegments = effectiveSegments,
                    )
                    val updated = current.copy(
                        fileName = resolvedName,
                        outputPath = resolvedPath,
                        totalBytes = probe.contentLength,
                        supportsRange = probe.supportsRange,
                        segments = segs,
                        status = DownloadStatus.RUNNING,
                    )
                    updateTask(taskId) { updated }
                    saveManifestAsync()
                    notifyForegroundState()
                    updated
                } else {
                    val updated = current.copy(status = DownloadStatus.RUNNING, errorMessage = null)
                    updateTask(taskId) { updated }
                    notifyForegroundState()
                    updated
                }

                // 2. Pre-allocate file when size is known & multi-segment; NEVER wipe partial file if resuming!
                val outFile = File(planned.outputPath)
                outFile.parentFile?.mkdirs()
                if (planned.totalBytes > 0L && planned.supportsRange && planned.segments.size > 1) {
                    RandomAccessFile(outFile, "rw").use { raf ->
                        if (raf.length() != planned.totalBytes) {
                            raf.setLength(planned.totalBytes)
                        }
                    }
                } else if (!planned.supportsRange && planned.downloadedBytes == 0L && outFile.exists()) {
                    outFile.delete()
                }

                // 3. Download all incomplete segments concurrently with 2s crash-safe manifest checkpointing
                val bytesWindow = AtomicLong(0L)
                val speedJob = launch {
                    var persistTick = 0
                    while (isActive) {
                        kotlinx.coroutines.delay(1000L)
                        val bps = bytesWindow.getAndSet(0L)
                        updateTask(taskId) { it.copy(speedBytesPerSec = bps) }
                        notifyForegroundState()
                        persistTick += 1
                        if (persistTick % 2 == 0) {
                            saveManifestAsync()
                        }
                    }
                }

                try {
                    coroutineScope {
                        planned.segments.map { seg ->
                            async(Dispatchers.IO) {
                                if (!seg.isComplete) {
                                    downloadSegment(
                                        taskId = taskId,
                                        url = planned.url,
                                        customUserAgent = planned.customUserAgent,
                                        outputFile = outFile,
                                        segment = seg,
                                        supportsRange = planned.supportsRange,
                                        bytesCounter = bytesWindow,
                                        fileNameHint = planned.fileName,
                                    )
                                }
                            }
                        }.awaitAll()
                    }
                } finally {
                    speedJob.cancel()
                }

                // 4. Mirror completed file to the PUBLIC Downloads/Krono/ folder so it stays visible
                // in Android Files/Gallery and survives app uninstalls!
                exportToPublicDownloads(outFile, planned.fileName)

                updateTask(taskId) {
                    val finalSize = if (it.totalBytes > 0L) it.totalBytes else outFile.length()
                    it.copy(
                        totalBytes = finalSize,
                        status = DownloadStatus.COMPLETED,
                        speedBytesPerSec = 0L,
                    )
                }
                saveManifestAsync()
                val doneTask = _downloads.value.firstOrNull { it.id == taskId }
                if (doneTask != null) {
                    onDownloadCompleted(doneTask)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (pe: PermanentHttpException) {
                // Automatic 1-shot fallback to backup stream URL (e.g. direct CDN 403 -> server merge)
                val cur = _downloads.value.firstOrNull { it.id == taskId }
                val fb = cur?.fallbackUrl?.takeIf { it.isNotBlank() && it != cur.url }
                if (fb != null) {
                    runCatching { File(cur.outputPath).delete() }
                    updateTask(taskId) {
                        it.copy(
                            url = fb,
                            customUserAgent = it.fallbackUserAgent,
                            fallbackUrl = null,
                            fallbackUserAgent = null,
                            totalBytes = 0L,
                            supportsRange = false,
                            requestedSegments = 1,
                            segments = emptyList(),
                            speedBytesPerSec = 0L,
                            errorMessage = "Source directe refusée (HTTP ${pe.statusCode}) — bascule automatique…",
                        )
                    }
                    saveManifestAsync()
                    activeJobs.remove(taskId)
                    launchTask(taskId)
                    return@launch
                }
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = pe.message ?: "Erreur HTTP ${pe.statusCode}",
                    )
                }
                saveManifestAsync()
            } catch (t: Throwable) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = t.message ?: "Erreur réseau",
                    )
                }
                saveManifestAsync()
            } finally {
                activeJobs.remove(taskId)
                dispatchQueuedTasks()
                notifyForegroundState()
            }
        }
        activeJobs[taskId] = job
    }

    private fun exportToPublicDownloads(sourceFile: File, fileName: String) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return
        runCatching {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val mime = when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "pdf" -> "application/pdf"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Krono")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                }
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, doneValues, null, null)
            } else {
                @Suppress("DEPRECATION")
                val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Krono")
                if (pubDir.exists() || pubDir.mkdirs()) {
                    val dest = File(pubDir, fileName)
                    sourceFile.copyTo(dest, overwrite = true)
                }
            }
        }
    }

    private fun notifyForegroundState() {
        val active = _downloads.value.filter {
            it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PROBING
        }
        runCatching { onActiveDownloadsChanged(active) }
    }

    private suspend fun downloadSegment(
        taskId: String,
        url: String,
        customUserAgent: String?,
        outputFile: File,
        segment: DownloadSegment,
        supportsRange: Boolean,
        bytesCounter: AtomicLong,
        fileNameHint: String,
    ) {
        val retryDelaysMs = longArrayOf(2_000L, 4_000L, 6_000L, 8_000L, 10_000L, 12_000L, 15_000L, 20_000L)
        val youtubeChunkBytes = 4L * 1024L * 1024L // 4 MB chunks: fewer requests & bypasses YouTube adaptive throttling
        val isImageTarget = fileNameHint.substringAfterLast('.', "").lowercase() in setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "avif",
        )

        var activeUrl = url
        var activeUa = customUserAgent?.takeIf { it.isNotBlank() } ?: BROWSER_USER_AGENT
        var useQueryRangeParam = false
        var triedQueryRangeFallback = false
        var urlRefreshCount = 0
        val maxUrlRefreshes = 3

        var writtenForSegment = segment.downloadedBytes
        var knownTotalBytes = if (segment.endByte >= segment.startByte) segment.endByte - segment.startByte + 1L else -1L
        var attempt = 0

        while (true) {
            kotlinx.coroutines.yield()
            val isYouTubeCdn = activeUrl.contains("googlevideo.com", ignoreCase = true)
            val isMergeUrl = activeUrl.contains("/api/v1/download", ignoreCase = true)
            val resumeStart = segment.startByte + writtenForSegment

            // If we're downloading YouTube CDN in chunks and already reached total length, we're done!
            if (isYouTubeCdn && knownTotalBytes > 0L && writtenForSegment >= knownTotalBytes) {
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                return
            }

            val hasKnownEnd = segment.endByte >= resumeStart
            val useChunkedYouTube = isYouTubeCdn
            val rangeEnd = when {
                useChunkedYouTube -> {
                    val proposedEnd = resumeStart + youtubeChunkBytes - 1L
                    if (knownTotalBytes > 0L) minOf(proposedEnd, segment.startByte + knownTotalBytes - 1L) else proposedEnd
                }
                hasKnownEnd -> segment.endByte
                else -> -1L
            }
            val requestRange = useChunkedYouTube || ((supportsRange || writtenForSegment > 0L) && (hasKnownEnd || writtenForSegment > 0L))
            val sendQueryRange = useChunkedYouTube && useQueryRangeParam && rangeEnd >= resumeStart
            val requestUrl = if (sendQueryRange) {
                val sep = if (activeUrl.contains('?')) "&" else "?"
                "$activeUrl${sep}range=$resumeStart-$rangeEnd"
            } else {
                activeUrl
            }

            val conn = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = if (isMergeUrl) 120_000 else 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", activeUa)
                setRequestProperty(
                    "Accept",
                    if (isImageTarget) "image/avif,image/webp,image/apng,image/*,*/*;q=0.8" else "*/*",
                )
                if (isYouTubeCdn) {
                    setRequestProperty("Accept-Encoding", "identity")
                }
                if (requestRange && !sendQueryRange) {
                    val rangeHeader = if (rangeEnd >= resumeStart) "bytes=$resumeStart-$rangeEnd" else "bytes=$resumeStart-"
                    setRequestProperty("Range", rangeHeader)
                }
            }

            try {
                conn.connect()
                val code = conn.responseCode
                if (code == 416 && writtenForSegment > 0L) {
                    // Already complete on server
                    updateSegmentProgress(taskId, segment.index, writtenForSegment)
                    return
                }
                // Mid-download YouTube HTTP 403 recovery:
                // 1) Try native YouTube ?range=start-end query param
                // 2) Automatically refresh the signed YouTube URL and resume from exact byte offset!
                if (code == 403 && isYouTubeCdn) {
                    updateSegmentProgress(taskId, segment.index, writtenForSegment)
                    saveManifestAsync()
                    if (!triedQueryRangeFallback && rangeEnd >= resumeStart) {
                        triedQueryRangeFallback = true
                        useQueryRangeParam = true
                        updateTask(taskId) {
                            it.copy(
                                speedBytesPerSec = 0L,
                                errorMessage = "Adaptation YouTube (?range)…",
                            )
                        }
                        kotlinx.coroutines.delay(400L)
                        updateTask(taskId) { it.copy(errorMessage = null) }
                        continue
                    }
                    val currentTask = _downloads.value.firstOrNull { it.id == taskId }
                    val refresher = onRefreshStreamUrl
                    if (urlRefreshCount < maxUrlRefreshes && refresher != null && currentTask != null && !currentTask.sourceUrl.isNullOrBlank()) {
                        urlRefreshCount += 1
                        updateTask(taskId) {
                            it.copy(
                                speedBytesPerSec = 0L,
                                errorMessage = "Lien YouTube expiré — renouvellement auto ($urlRefreshCount/$maxUrlRefreshes)…",
                            )
                        }
                        val refreshed = runCatching { refresher.invoke(currentTask) }.getOrNull()
                        if (refreshed != null && refreshed.url.isNotBlank()) {
                            activeUrl = refreshed.url
                            if (!refreshed.userAgent.isNullOrBlank()) {
                                activeUa = refreshed.userAgent
                            }
                            useQueryRangeParam = false
                            triedQueryRangeFallback = false
                            updateTask(taskId) {
                                it.copy(
                                    url = activeUrl,
                                    customUserAgent = activeUa,
                                    errorMessage = null,
                                )
                            }
                            saveManifestAsync()
                            kotlinx.coroutines.delay(500L)
                            continue
                        }
                    }
                }
                // Permanent HTTP errors: NEVER retry 8 times! Fail fast (or trigger fallbackUrl switch)
                if (code in setOf(400, 401, 403, 404, 410, 422, 451, 500, 501)) {
                    val friendly = when (code) {
                        403 -> if (isYouTubeCdn) {
                            "HTTP 403 : lien YouTube expiré ou protégé"
                        } else {
                            "HTTP 403 : accès refusé par le serveur"
                        }
                        404, 410 -> "HTTP $code : fichier introuvable ou lien expiré"
                        500 -> if (isMergeUrl) {
                            "HTTP 500 : serveur YouTube bloqué (vérification anti-bot)"
                        } else {
                            "HTTP 500 : erreur du serveur distant"
                        }
                        else -> "HTTP $code : erreur du serveur"
                    }
                    throw PermanentHttpException(code, friendly)
                }
                if (code !in 200..299) {
                    throw java.io.IOException("HTTP $code sur le segment #${segment.index + 1}")
                }
                // Prevent silent file corruption if CDN ignores Range on multi-segment > 0
                if (requestRange && !sendQueryRange && segment.index > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
                    throw IllegalStateException("Le serveur ne supporte pas le téléchargement multi-segments (HTTP $code)")
                }

                // Always sync the EXACT real file size from Content-Range or Content-Length!
                val contentRangeTotal = conn.getHeaderField("Content-Range")
                    ?.substringAfter('/', "")
                    ?.trim()
                    ?.toLongOrNull()
                val headerLen = conn.contentLengthLong
                val detectedTotal = when {
                    contentRangeTotal != null && contentRangeTotal > 0L -> contentRangeTotal
                    code == HttpURLConnection.HTTP_PARTIAL && !useChunkedYouTube && headerLen > 0L && segment.index == 0 -> resumeStart + headerLen
                    code == HttpURLConnection.HTTP_OK && !sendQueryRange && headerLen > 0L && segment.index == 0 -> headerLen
                    else -> 0L
                }
                if (detectedTotal > 0L && segment.index == 0) {
                    knownTotalBytes = detectedTotal
                    updateTask(taskId) { task ->
                        if (task.totalBytes != detectedTotal && task.segments.size <= 1) {
                            task.copy(
                                totalBytes = detectedTotal,
                                segments = listOf(DownloadSegment(0, 0L, detectedTotal - 1L, writtenForSegment)),
                            )
                        } else {
                            task
                        }
                    }
                }

                // With ?range=start-end YouTube returns HTTP 200 containing ONLY that slice!
                // Never truncate/reset writtenForSegment when sendQueryRange is true.
                val restartFromZero = !sendQueryRange && code != HttpURLConnection.HTTP_PARTIAL
                val seekOffset = if (!restartFromZero) {
                    resumeStart
                } else {
                    writtenForSegment = 0L
                    0L
                }

                var lastUiEmitMs = System.currentTimeMillis()
                var bytesThisRequest = 0L
                val buffer = ByteArray(32 * 1024)

                RandomAccessFile(outputFile, "rw").use { raf ->
                    if (restartFromZero && segment.index == 0 && raf.length() > 0L) {
                        raf.setLength(0L)
                    }
                    raf.seek(seekOffset)
                    conn.inputStream.use { input ->
                        while (true) {
                            kotlinx.coroutines.yield()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            raf.write(buffer, 0, read)
                            writtenForSegment += read
                            bytesThisRequest += read
                            bytesCounter.addAndGet(read.toLong())

                            val now = System.currentTimeMillis()
                            if (now - lastUiEmitMs >= 300L) {
                                lastUiEmitMs = now
                                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                            }
                        }
                    }
                }
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                attempt = 0 // Reset retry counter after every healthy chunk!

                // Continue looping for the next 4MB chunk on YouTube CDN until all bytes are downloaded
                val isChunkResponse = code == HttpURLConnection.HTTP_PARTIAL || sendQueryRange
                if (useChunkedYouTube && isChunkResponse && bytesThisRequest > 0L) {
                    if (knownTotalBytes > 0L && writtenForSegment >= knownTotalBytes) {
                        return
                    }
                    if (rangeEnd >= resumeStart && bytesThisRequest < (rangeEnd - resumeStart + 1L) && knownTotalBytes <= 0L) {
                        return
                    }
                    continue
                }
                return // Segment completed cleanly!
            } catch (ce: kotlinx.coroutines.CancellationException) {
                // Save exact byte offset immediately on user Pause!
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                saveManifestAsync()
                throw ce
            } catch (pe: PermanentHttpException) {
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                saveManifestAsync()
                throw pe
            } catch (io: java.io.IOException) {
                // Network drop / timeout / cell switch: save progress & auto-retry seamlessly!
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                saveManifestAsync()
                if (!autoRetryEnabledProvider() || attempt >= retryDelaysMs.size) {
                    throw io
                }
                val waitMs = retryDelaysMs[attempt]
                attempt += 1
                updateTask(taskId) {
                    it.copy(
                        speedBytesPerSec = 0L,
                        errorMessage = "Réseau perturbé — reprise auto ($attempt/${retryDelaysMs.size})…",
                    )
                }
                kotlinx.coroutines.delay(waitMs)
                updateTask(taskId) { it.copy(errorMessage = null) }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun updateSegmentProgress(taskId: String, segIndex: Int, downloadedBytes: Long) {
        updateTask(taskId) { task ->
            task.copy(
                segments = task.segments.map { seg ->
                    if (seg.index == segIndex) seg.copy(downloadedBytes = downloadedBytes) else seg
                },
            )
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        _downloads.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun saveManifestAsync() {
        val snapshot = _downloads.value.take(60)
        scope.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { item ->
                    val segsArr = JSONArray()
                    item.segments.forEach { s ->
                        segsArr.put(
                            JSONObject()
                                .put("index", s.index)
                                .put("startByte", s.startByte)
                                .put("endByte", s.endByte)
                                .put("downloadedBytes", s.downloadedBytes),
                        )
                    }
                    arr.put(
                        JSONObject()
                            .put("id", item.id)
                            .put("url", item.url)
                            .put("fileName", item.fileName)
                            .put("outputPath", item.outputPath)
                            .put("totalBytes", item.totalBytes)
                            .put("supportsRange", item.supportsRange)
                            .put("requestedSegments", item.requestedSegments)
                            .put("status", item.status.name)
                            .put("customUserAgent", item.customUserAgent ?: "")
                            .put("fallbackUrl", item.fallbackUrl ?: "")
                            .put("fallbackUserAgent", item.fallbackUserAgent ?: "")
                            .put("sourceUrl", item.sourceUrl ?: "")
                            .put("sourceFormatId", item.sourceFormatId ?: "")
                            .put("segments", segsArr),
                    )
                }
                val tmp = File(manifestFile.parentFile, "${manifestFile.name}.tmp")
                tmp.writeText(arr.toString(), Charsets.UTF_8)
                tmp.renameTo(manifestFile)
            }
        }
    }

    private fun loadManifest(): List<DownloadTaskItem> {
        if (!manifestFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(manifestFile.readText(Charsets.UTF_8))
            val out = ArrayList<DownloadTaskItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val statusRaw = runCatching { DownloadStatus.valueOf(obj.optString("status")) }
                    .getOrDefault(DownloadStatus.PAUSED)
                // Any previously running download becomes PAUSED on cold restart so the user can resume cleanly
                val restoredStatus = when (statusRaw) {
                    DownloadStatus.RUNNING, DownloadStatus.PROBING -> DownloadStatus.PAUSED
                    else -> statusRaw
                }
                val segsJson = obj.optJSONArray("segments")
                val segs = ArrayList<DownloadSegment>()
                if (segsJson != null) {
                    for (j in 0 until segsJson.length()) {
                        val s = segsJson.optJSONObject(j) ?: continue
                        segs.add(
                            DownloadSegment(
                                index = s.optInt("index", j),
                                startByte = s.optLong("startByte", 0L),
                                endByte = s.optLong("endByte", -1L),
                                downloadedBytes = s.optLong("downloadedBytes", 0L),
                            ),
                        )
                    }
                }
                out.add(
                    DownloadTaskItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        url = obj.optString("url"),
                        fileName = obj.optString("fileName", "fichier"),
                        outputPath = obj.optString("outputPath"),
                        totalBytes = obj.optLong("totalBytes", 0L),
                        supportsRange = obj.optBoolean("supportsRange", false),
                        requestedSegments = obj.optInt("requestedSegments", 8),
                        segments = segs,
                        status = restoredStatus,
                        customUserAgent = obj.optString("customUserAgent").takeIf { it.isNotBlank() },
                        fallbackUrl = obj.optString("fallbackUrl").takeIf { it.isNotBlank() },
                        fallbackUserAgent = obj.optString("fallbackUserAgent").takeIf { it.isNotBlank() },
                        sourceUrl = obj.optString("sourceUrl").takeIf { it.isNotBlank() },
                        sourceFormatId = obj.optString("sourceFormatId").takeIf { it.isNotBlank() },
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private data class ProbeResult(
        val contentLength: Long,
        val supportsRange: Boolean,
        val contentType: String? = null,
        val dispositionFileName: String? = null,
    )

    private fun probeRemoteFile(
        url: String,
        customUserAgent: String? = null,
        fileNameHint: String = "",
    ): ProbeResult {
        val isImageTarget = fileNameHint.substringAfterLast('.', "").lowercase() in setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "avif",
        )
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", customUserAgent?.takeIf { it.isNotBlank() } ?: BROWSER_USER_AGENT)
            setRequestProperty(
                "Accept",
                if (isImageTarget) "image/avif,image/webp,image/apng,image/*,*/*;q=0.8" else "*/*",
            )
        }
        return try {
            conn.connect()
            val length = conn.contentLengthLong
            val acceptRanges = conn.getHeaderField("Accept-Ranges") ?: ""
            val supportsRange = length > 0L && acceptRanges.contains("bytes", ignoreCase = true)
            val contentType = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
            val dispHeader = conn.getHeaderField("Content-Disposition")
            val dispName = dispHeader?.let { header ->
                Regex("filename\\*?=(?:UTF-8'')?\"?([^\";\\r\\n]+)\"?", RegexOption.IGNORE_CASE)
                    .find(header)?.groupValues?.getOrNull(1)?.trim()
                    ?.let { raw -> runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
            }
            ProbeResult(
                contentLength = length.coerceAtLeast(0L),
                supportsRange = supportsRange,
                contentType = contentType,
                dispositionFileName = dispName,
            )
        } catch (_: Throwable) {
            ProbeResult(contentLength = 0L, supportsRange = false)
        } finally {
            conn.disconnect()
        }
    }

    private fun refineFileNameWithProbe(
        currentName: String,
        dispositionName: String?,
        contentType: String?,
    ): String {
        val fromDisp = sanitizeFileName(dispositionName)
        if (!fromDisp.isNullOrBlank() && fromDisp.contains('.')) {
            return fromDisp
        }
        val mimeExt = extensionForMimeType(contentType)
        val hasRealExt = currentName.contains('.') &&
            !currentName.endsWith(".bin", ignoreCase = true) &&
            currentName.substringAfterLast('.').length in 2..5
        if (!hasRealExt && mimeExt != null) {
            val base = currentName
                .substringBeforeLast('.')
                .takeIf { it.isNotBlank() && it.lowercase() !in setOf("images", "image", "img", "download", "file", "index") }
                ?: "krono_${mimeExt}_${System.currentTimeMillis() / 1000}"
            return "$base.$mimeExt"
        }
        return currentName
    }

    private fun extensionForMimeType(mime: String?): String? {
        val clean = mime?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return when (clean) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/svg+xml" -> "svg"
            "image/avif" -> "avif"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "application/vnd.android.package-archive" -> "apk"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(clean)
        }
    }

    companion object {
        private const val MIN_CHUNK_BYTES = 256L * 1024L
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun planSegments(totalBytes: Long, requestedSegments: Int): List<DownloadSegment> {
            if (totalBytes <= 0L) {
                return listOf(DownloadSegment(index = 0, startByte = 0L, endByte = -1L))
            }
            val safeCount = requestedSegments.coerceIn(1, 8)
            val maxBySize = (totalBytes / MIN_CHUNK_BYTES).coerceAtLeast(1L).toInt()
            val count = minOf(safeCount, maxBySize).coerceAtLeast(1)
            val base = totalBytes / count
            val rem = totalBytes % count

            var cursor = 0L
            return List(count) { idx ->
                val len = base + if (idx < rem) 1L else 0L
                val end = cursor + len - 1L
                val seg = DownloadSegment(index = idx, startByte = cursor, endByte = end)
                cursor = end + 1L
                seg
            }
        }

        private fun deriveFileName(url: String): String {
            val clean = url.substringBefore("?").substringAfterLast("/", "")
            return if (clean.isNotBlank() && clean.length <= 64) {
                clean
            } else {
                "krono-download-${System.currentTimeMillis() / 1000}.bin"
            }
        }
    }
}
