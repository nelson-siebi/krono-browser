package com.krono.browser.core.storage

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class PersistedTabRecord(
    val id: String,
    val url: String,
    val title: String,
    val isDesktopMode: Boolean,
    val isPinned: Boolean,
    val isStartPage: Boolean,
)

data class SpeedDialBookmark(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val badge: String,
    val url: String,
    val colorHex: Long = 0xFF3B82F6L,
    val desktopMode: Boolean = false,
)

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val title: String,
    val visitedAtEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight atomic JSON disk persistence for Krono Browser Android:
 * - Restores tabs cleanly across process kills / app restarts (waking non-pinned tabs as FROZEN to save RAM!)
 * - Stores customizable Speed Dial bookmarks
 * - Stores recent browsing history (capped to 200 entries)
 */
class KronoStorageRepository(appContext: Context) {

    private val storageDir = File(appContext.filesDir, "krono_state").apply { mkdirs() }
    private val tabsFile = File(storageDir, "tabs.json")
    private val bookmarksFile = File(storageDir, "bookmarks.json")
    private val historyFile = File(storageDir, "history.json")

    // --- TABS ---

    fun saveTabs(tabs: List<PersistedTabRecord>, selectedTabId: String) {
        runCatching {
            val root = JSONObject().apply {
                put("selectedTabId", selectedTabId)
                put(
                    "tabs",
                    JSONArray().apply {
                        tabs.forEach { t ->
                            put(
                                JSONObject().apply {
                                    put("id", t.id)
                                    put("url", t.url)
                                    put("title", t.title)
                                    put("isDesktopMode", t.isDesktopMode)
                                    put("isPinned", t.isPinned)
                                    put("isStartPage", t.isStartPage)
                                },
                            )
                        }
                    },
                )
            }
            writeAtomic(tabsFile, root.toString())
        }
    }

    fun loadTabs(): Pair<List<PersistedTabRecord>, String?> {
        if (!tabsFile.exists()) return emptyList<PersistedTabRecord>() to null
        return runCatching {
            val root = JSONObject(tabsFile.readText(Charsets.UTF_8))
            val selectedId = root.optString("selectedTabId").takeIf { it.isNotBlank() }
            val arr = root.optJSONArray("tabs") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PersistedTabRecord(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            url = o.optString("url", ""),
                            title = o.optString("title", "Krono"),
                            isDesktopMode = o.optBoolean("isDesktopMode", false),
                            isPinned = o.optBoolean("isPinned", false),
                            isStartPage = o.optBoolean("isStartPage", true),
                        ),
                    )
                }
            }
            list to selectedId
        }.getOrDefault(emptyList<PersistedTabRecord>() to null)
    }

    // --- SPEED DIAL BOOKMARKS ---

    fun loadBookmarks(): List<SpeedDialBookmark> {
        if (!bookmarksFile.exists()) return DefaultBookmarks
        return runCatching {
            val arr = JSONArray(bookmarksFile.readText(Charsets.UTF_8))
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SpeedDialBookmark(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            label = o.optString("label", "Site"),
                            badge = o.optString("badge", "W"),
                            url = o.optString("url", ""),
                            colorHex = o.optLong("colorHex", 0xFF3B82F6L),
                            desktopMode = o.optBoolean("desktopMode", false),
                        ),
                    )
                }
            }
            list.ifEmpty { DefaultBookmarks }
        }.getOrDefault(DefaultBookmarks)
    }

    fun saveBookmarks(bookmarks: List<SpeedDialBookmark>) {
        runCatching {
            val arr = JSONArray().apply {
                bookmarks.forEach { b ->
                    put(
                        JSONObject().apply {
                            put("id", b.id)
                            put("label", b.label)
                            put("badge", b.badge)
                            put("url", b.url)
                            put("colorHex", b.colorHex)
                            put("desktopMode", b.desktopMode)
                        },
                    )
                }
            }
            writeAtomic(bookmarksFile, arr.toString())
        }
    }

    // --- HISTORY ---

    fun loadHistory(): List<HistoryEntry> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(historyFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            url = o.optString("url", ""),
                            title = o.optString("title", ""),
                            visitedAtEpochMs = o.optLong("visitedAtEpochMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordHistoryVisit(url: String, title: String): List<HistoryEntry> {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("about:")) return loadHistory()

        val existing = loadHistory().filterNot { it.url == cleanUrl }
        val updated = (listOf(
            HistoryEntry(
                url = cleanUrl,
                title = title.ifBlank { cleanUrl },
                visitedAtEpochMs = System.currentTimeMillis(),
            ),
        ) + existing).take(MAX_HISTORY)

        saveHistory(updated)
        return updated
    }

    fun clearHistory() {
        runCatching {
            if (historyFile.exists()) historyFile.delete()
        }
    }

    private fun saveHistory(entries: List<HistoryEntry>) {
        runCatching {
            val arr = JSONArray().apply {
                entries.forEach { h ->
                    put(
                        JSONObject().apply {
                            put("id", h.id)
                            put("url", h.url)
                            put("title", h.title)
                            put("visitedAtEpochMs", h.visitedAtEpochMs)
                        },
                    )
                }
            }
            writeAtomic(historyFile, arr.toString())
        }
    }

    private fun writeAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val MAX_HISTORY = 200

        val DefaultBookmarks = listOf(
            SpeedDialBookmark("nelsiuspay", "NelsiusPay", "NP", "https://nelsiuspay.com", 0xFFF59E0BL),
            SpeedDialBookmark("google", "Google", "G", "https://www.google.com", 0xFF4285F4L),
            SpeedDialBookmark("youtube", "YouTube", "▶", "https://m.youtube.com", 0xFFFF0033L),
            SpeedDialBookmark("colab", "Colab PC", "CO", "https://colab.research.google.com", 0xFFF9AB00L, desktopMode = true),
            SpeedDialBookmark("github", "GitHub", "GH", "https://github.com", 0xFF2B3137L),
            SpeedDialBookmark("gemini", "Chat / IA", "AI", "https://gemini.google.com", 0xFF10A37FL),
            SpeedDialBookmark("wiki", "Wikipedia", "W", "https://fr.wikipedia.org", 0xFF3B82F6L),
        )
    }
}
