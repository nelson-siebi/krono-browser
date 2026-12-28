package com.krono.browser.core.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SearchEngine(
    val displayName: String,
    val queryTemplate: String,
) {
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=%s");

    fun buildSearchUrl(query: String): String =
        queryTemplate.replace("%s", Uri.encode(query))
}

enum class ThemePreference(val label: String) {
    SYSTEM("Système"),
    DARK("Sombre"),
    LIGHT("Clair"),
}

data class KronoSettings(
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val desktopModeByDefault: Boolean = false,
    val trackingProtectionStrict: Boolean = true,
    val wakeLockByDefault: Boolean = false,
    val autoFreezeRestoredTabs: Boolean = true,
)

class KronoSettingsRepository(appContext: Context) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<KronoSettings> = _settings.asStateFlow()

    fun update(transform: (KronoSettings) -> KronoSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        save(next)
    }

    private fun load(): KronoSettings {
        val engine = runCatching {
            SearchEngine.valueOf(prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.GOOGLE.name) ?: "")
        }.getOrDefault(SearchEngine.GOOGLE)

        val theme = runCatching {
            ThemePreference.valueOf(prefs.getString(KEY_THEME, ThemePreference.DARK.name) ?: "")
        }.getOrDefault(ThemePreference.DARK)

        return KronoSettings(
            searchEngine = engine,
            themePreference = theme,
            desktopModeByDefault = prefs.getBoolean(KEY_DESKTOP_DEFAULT, false),
            trackingProtectionStrict = prefs.getBoolean(KEY_TRACKING_STRICT, true),
            wakeLockByDefault = prefs.getBoolean(KEY_WAKELOCK_DEFAULT, false),
            autoFreezeRestoredTabs = prefs.getBoolean(KEY_AUTO_FREEZE, true),
        )
    }

    private fun save(s: KronoSettings) {
        prefs.edit()
            .putString(KEY_SEARCH_ENGINE, s.searchEngine.name)
            .putString(KEY_THEME, s.themePreference.name)
            .putBoolean(KEY_DESKTOP_DEFAULT, s.desktopModeByDefault)
            .putBoolean(KEY_TRACKING_STRICT, s.trackingProtectionStrict)
            .putBoolean(KEY_WAKELOCK_DEFAULT, s.wakeLockByDefault)
            .putBoolean(KEY_AUTO_FREEZE, s.autoFreezeRestoredTabs)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "krono_browser_settings"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_DESKTOP_DEFAULT = "desktop_default"
        private const val KEY_TRACKING_STRICT = "tracking_strict"
        private const val KEY_WAKELOCK_DEFAULT = "wakelock_default"
        private const val KEY_AUTO_FREEZE = "auto_freeze"
    }
}
