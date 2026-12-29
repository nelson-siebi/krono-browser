package com.krono.browser.core.downloader

import android.content.ContentValues
import android.content.Context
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

/**
 * IDM-style multi-segment HTTP Range download engine for Android with:
 * - Atomic JSON disk persistence (`krono_downloads.json`) for exact byte-level resume after restart
 * - Real-time speed & ETA calculation
 * - Automatic ForegroundService notification hook so downloads survive app switching & screen-off
 */
class KronoDownloadEngine(
    private val appContext: Context,
    private val onActiveDownloadsChanged: (List<DownloadTaskItem>) -> Unit = {},
    private val onDownloadCompleted: (DownloadTaskItem) -> Unit = {},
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
            status = DownloadStatus.PROBING,
        )
        _downloads.update { listOf(task) + it }
        saveManifestAsync()
        notifyForegroundState()
        launchTask(task.id)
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
            if (it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PROBING) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else {
                it
            }
        }
        saveManifestAsync()
        notifyForegroundState()
    }

    fun resume(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.COMPLETED) return
        updateTask(taskId) { it.copy(errorMessage = null) }
        launchTask(taskId)
    }

    fun remove(taskId: String, deleteFile: Boolean = false) {
        activeJobs.remove(taskId)?.cancel()
        val target = _downloads.value.firstOrNull { it.id == taskId }
        if (deleteFile && target != null) {
            runCatching { File(target.outputPath).delete() }
        }
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        saveManifestAsync()
        notifyForegroundState()
    }

    private fun launchTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            try {
                val current = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch

                // 1. Probe real Content-Length & Range support (skip HEAD on server-merged /api/v1/download
                // so we never trigger a duplicate ffmpeg merge on the server!)
                val isServerMergeStream = current.url.contains("/api/v1/download", ignoreCase = true)
                val isYouTubeCdn = current.url.contains("googlevideo.com", ignoreCase = true)
                val planned = if (current.segments.isEmpty()) {
                    val probe = if (isServerMergeStream) {
                        ProbeResult(contentLength = 0L, supportsRange = false)
                    } else {
                        probeRemoteFile(current.url)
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
                        isServerMergeStream || current.requestedSegments <= 1 -> 1
                        isYouTubeCdn && probe.supportsRange -> minOf(current.requestedSegments, 2)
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
                                        outputFile = outFile,
                                        segment = seg,
                                        supportsRange = planned.supportsRange,
                                        bytesCounter = bytesWindow,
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
        outputFile: File,
        segment: DownloadSegment,
        supportsRange: Boolean,
        bytesCounter: AtomicLong,
    ) {
        val retryDelaysMs = longArrayOf(2_000L, 4_000L, 6_000L, 8_000L, 10_000L, 12_000L, 15_000L, 20_000L)
        var writtenForSegment = segment.downloadedBytes
        var attempt = 0

        while (true) {
            kotlinx.coroutines.yield()
            val resumeStart = segment.startByte + writtenForSegment
            val hasKnownEnd = segment.endByte >= resumeStart
            val requestRange = (supportsRange || writtenForSegment > 0L) && (hasKnownEnd || writtenForSegment > 0L)

            val isMergeUrl = url.contains("/api/v1/download", ignoreCase = true)
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = if (isMergeUrl) 120_000 else 45_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                if (requestRange) {
                    val rangeHeader = if (hasKnownEnd) "bytes=$resumeStart-${segment.endByte}" else "bytes=$resumeStart-"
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
                if (code !in 200..299) {
                    throw java.io.IOException("HTTP $code sur le segment #${segment.index + 1}")
                }
                // Prevent silent file corruption if CDN ignores Range on multi-segment > 0
                if (requestRange && segment.index > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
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
                    code == HttpURLConnection.HTTP_PARTIAL && headerLen > 0L && segment.index == 0 -> resumeStart + headerLen
                    code == HttpURLConnection.HTTP_OK && headerLen > 0L && segment.index == 0 -> headerLen
                    else -> 0L
                }
                if (detectedTotal > 0L && segment.index == 0) {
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

                // If server ignored Range and sent HTTP 200 OK on segment 0, cleanly restart from byte 0
                val seekOffset = if (code == HttpURLConnection.HTTP_PARTIAL) {
                    resumeStart
                } else {
                    writtenForSegment = 0L
                    0L
                }

                var lastUiEmitMs = System.currentTimeMillis()
                val buffer = ByteArray(32 * 1024)

                RandomAccessFile(outputFile, "rw").use { raf ->
                    raf.seek(seekOffset)
                    conn.inputStream.use { input ->
                        while (true) {
                            kotlinx.coroutines.yield()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            raf.write(buffer, 0, read)
                            writtenForSegment += read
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
                return // Segment completed cleanly!
            } catch (ce: kotlinx.coroutines.CancellationException) {
                // Save exact byte offset immediately on user Pause!
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                saveManifestAsync()
                throw ce
            } catch (io: java.io.IOException) {
                // Network drop / timeout / cell switch: save progress & auto-retry seamlessly!
                updateSegmentProgress(taskId, segment.index, writtenForSegment)
                saveManifestAsync()
                if (attempt >= retryDelaysMs.size) {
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

    private fun probeRemoteFile(url: String): ProbeResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", BROWSER_USER_AGENT)
            setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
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
