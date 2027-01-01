package com.krono.browser.core.storage

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class KronoLogEntry(
    val timestamp: String,
    val level: String, // "INFO", "WARN", "ERROR"
    val tag: String,
    val message: String,
) {
    fun formatLine(): String = "[$timestamp] [$level] [$tag] $message"
}

/**
 * Lightweight, privacy-safe ring-buffer diagnostic logger for Krono Browser.
 * Stores up to 250 recent events in memory and persists a rolling log file
 * (`krono_diagnostics.log`, max ~256 KB) in app-private storage so users can
 * inspect, copy, or share errors without needing ADB/logcat.
 *
 * NEVER log passwords, API keys, OAuth tokens, or cookies here.
 */
object KronoDiagnosticLogger {
    private const val MAX_MEMORY_ENTRIES = 250
    private const val MAX_FILE_BYTES = 256 * 1024L
    private const val LOG_FILE_NAME = "krono_diagnostics.log"

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val buffer = ArrayDeque<KronoLogEntry>(MAX_MEMORY_ENTRIES)

    private var logFile: File? = null
    private val _entries = MutableStateFlow<List<KronoLogEntry>>(emptyList())
    val entries: StateFlow<List<KronoLogEntry>> = _entries.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (logFile != null) return
            val file = File(context.applicationContext.filesDir, LOG_FILE_NAME)
            logFile = file
            runCatching {
                if (file.exists() && file.length() > MAX_FILE_BYTES) {
                    val tail = file.readText(Charsets.UTF_8).takeLast((MAX_FILE_BYTES / 2).toInt())
                    file.writeText(tail, Charsets.UTF_8)
                }
            }
        }
        info("APP", "Session Krono initialisée (${detectNetworkSummary(context)})")
    }

    fun info(tag: String, message: String) = record("INFO", tag, message)
    fun warn(tag: String, message: String) = record("WARN", tag, message)
    fun error(tag: String, message: String) = record("ERROR", tag, message)

    private fun record(level: String, tag: String, rawMessage: String) {
        val clean = sanitize(rawMessage)
        val entry = KronoLogEntry(
            timestamp = synchronized(lock) { timeFormat.format(Date()) },
            level = level,
            tag = tag.take(16).uppercase(Locale.US),
            message = clean,
        )
        synchronized(lock) {
            if (buffer.size >= MAX_MEMORY_ENTRIES) buffer.removeFirst()
            buffer.addLast(entry)
            _entries.value = buffer.toList()
            runCatching {
                logFile?.let { file ->
                    if (file.length() > MAX_FILE_BYTES) {
                        val trimmed = file.readText(Charsets.UTF_8).takeLast((MAX_FILE_BYTES / 2).toInt())
                        file.writeText(trimmed, Charsets.UTF_8)
                    }
                    file.appendText(
                        "[${dateTimeFormat.format(Date())}] [${entry.level}] [${entry.tag}] ${entry.message}\n",
                        Charsets.UTF_8,
                    )
                }
            }
        }
    }

    fun exportText(): String {
        synchronized(lock) {
            val fileText = runCatching { logFile?.takeIf { it.exists() }?.readText(Charsets.UTF_8) }.getOrNull()
            if (!fileText.isNullOrBlank()) return fileText.trim()
            return buffer.joinToString("\n") { it.formatLine() }
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
            runCatching { logFile?.writeText("", Charsets.UTF_8) }
        }
        info("APP", "Journal de diagnostic effacé")
    }

    fun isVpnActive(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }.getOrDefault(false)
    }

    fun isCaptivePortal(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        }.getOrDefault(false)
    }

    fun isOffline(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val active = cm.activeNetwork ?: return@runCatching true
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching true
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    fun detectNetworkSummary(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching "Réseau inconnu"
            val active = cm.activeNetwork ?: return@runCatching "Hors ligne"
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching "Hors ligne"
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return@runCatching "Hors ligne"
            val base = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Données mobiles"
                else -> "En ligne"
            }
            val captive = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) " · Portail captif" else ""
            val vpn = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) " · VPN actif" else ""
            "$base$captive$vpn"
        }.getOrDefault("Réseau inconnu")
    }

    private fun sanitize(input: String): String {
        return input
            .replace(Regex("(key|token|authorization|cookie|secret)=[^&\\s]+", RegexOption.IGNORE_CASE), "$1=[MASKED]")
            .replace(Regex("Bearer\\s+[A-Za-z0-9._\\-]+", RegexOption.IGNORE_CASE), "Bearer [MASKED]")
            .replace("\n", " ")
            .take(400)
    }
}
