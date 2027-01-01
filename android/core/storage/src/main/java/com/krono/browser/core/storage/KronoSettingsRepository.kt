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

enum class StartBackgroundPattern {
    AURORA_MESH,
    ARCH_GRID,
    TOPO_WAVES,
    PRISM_GLASS,
    CONSTELLATION,
    PURE_MINIMAL,
}

enum class StartBackgroundStyle(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val pattern: StartBackgroundPattern,
) {
    COBALT_AURORA("Aurore Cobalt", 0xFF2563EBL, 0xFF06B6D4L, StartBackgroundPattern.AURORA_MESH),
    PURE_MINIMAL("Grille Studio", 0xFF3B82F6L, 0xFF1E293BL, StartBackgroundPattern.ARCH_GRID),
    CYAN_NEBULA("Ondes Topo", 0xFF0891B2L, 0xFF4F46E5L, StartBackgroundPattern.TOPO_WAVES),
    EMERALD_NIGHT("Prisme Verre", 0xFF059669L, 0xFF0284C7L, StartBackgroundPattern.PRISM_GLASS),
    VIOLET_DUSK("Constellation", 0xFF6366F1L, 0xFF22D3EEL, StartBackgroundPattern.CONSTELLATION),
    WARM_GRAPHITE("Minimal Pur", 0xFF334155L, 0xFF0F172AL, StartBackgroundPattern.PURE_MINIMAL),
}

enum class ProxyMode(val label: String) {
    SYSTEM("Système / Auto"),
    HTTP("HTTP"),
    SOCKS("SOCKS5"),
}

data class KronoSettings(
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val startBackground: StartBackgroundStyle = StartBackgroundStyle.COBALT_AURORA,
    val developerMode: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val desktopModeByDefault: Boolean = false,
    val trackingProtectionStrict: Boolean = true,
    val wakeLockByDefault: Boolean = false,
    val autoFreezeRestoredTabs: Boolean = true,
    val voiceOrbEnabled: Boolean = true,
    val izyAutoBypassEnabled: Boolean = true,
    val maxConcurrentDownloads: Int = 2,
    val defaultDownloadSegments: Int = 8,
    val autoRetryOnNetworkDrop: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val proxyMode: ProxyMode = ProxyMode.SYSTEM,
    val proxyHost: String = "",
    val proxyPort: Int = 8080,
) {
    fun resolveJavaNetProxy(): java.net.Proxy? {
        if (proxyMode == ProxyMode.SYSTEM) return null
        val host = proxyHost.trim()
        if (host.isEmpty() || proxyPort !in 1..65535) return null
        val type = if (proxyMode == ProxyMode.SOCKS) java.net.Proxy.Type.SOCKS else java.net.Proxy.Type.HTTP
        return runCatching {
            java.net.Proxy(type, java.net.InetSocketAddress.createUnresolved(host, proxyPort))
        }.getOrNull()
    }
}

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

        val bg = runCatching {
            StartBackgroundStyle.valueOf(prefs.getString(KEY_START_BG, StartBackgroundStyle.COBALT_AURORA.name) ?: "")
        }.getOrDefault(StartBackgroundStyle.COBALT_AURORA)

        val proxyMode = runCatching {
            ProxyMode.valueOf(prefs.getString(KEY_PROXY_MODE, ProxyMode.SYSTEM.name) ?: "")
        }.getOrDefault(ProxyMode.SYSTEM)

        return KronoSettings(
            searchEngine = engine,
            themePreference = theme,
            startBackground = bg,
            developerMode = prefs.getBoolean(KEY_DEV_MODE, false),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            desktopModeByDefault = prefs.getBoolean(KEY_DESKTOP_DEFAULT, false),
            trackingProtectionStrict = prefs.getBoolean(KEY_TRACKING_STRICT, true),
            wakeLockByDefault = prefs.getBoolean(KEY_WAKELOCK_DEFAULT, false),
            autoFreezeRestoredTabs = prefs.getBoolean(KEY_AUTO_FREEZE, true),
            voiceOrbEnabled = prefs.getBoolean(KEY_VOICE_ORB, true),
            izyAutoBypassEnabled = prefs.getBoolean(KEY_IZY_AUTO_BYPASS, true),
            maxConcurrentDownloads = prefs.getInt(KEY_MAX_CONCURRENT_DL, 2).coerceIn(1, 5),
            defaultDownloadSegments = prefs.getInt(KEY_DEFAULT_DL_SEGMENTS, 8).coerceIn(1, 8),
            autoRetryOnNetworkDrop = prefs.getBoolean(KEY_AUTO_RETRY_DL, true),
            wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY_DL, false),
            proxyMode = proxyMode,
            proxyHost = prefs.getString(KEY_PROXY_HOST, "") ?: "",
            proxyPort = prefs.getInt(KEY_PROXY_PORT, 8080).coerceIn(1, 65535),
        )
    }

    private fun save(s: KronoSettings) {
        prefs.edit()
            .putString(KEY_SEARCH_ENGINE, s.searchEngine.name)
            .putString(KEY_THEME, s.themePreference.name)
            .putString(KEY_START_BG, s.startBackground.name)
            .putBoolean(KEY_DEV_MODE, s.developerMode)
            .putBoolean(KEY_ONBOARDING_DONE, s.onboardingCompleted)
            .putBoolean(KEY_DESKTOP_DEFAULT, s.desktopModeByDefault)
            .putBoolean(KEY_TRACKING_STRICT, s.trackingProtectionStrict)
            .putBoolean(KEY_WAKELOCK_DEFAULT, s.wakeLockByDefault)
            .putBoolean(KEY_AUTO_FREEZE, s.autoFreezeRestoredTabs)
            .putBoolean(KEY_VOICE_ORB, s.voiceOrbEnabled)
            .putBoolean(KEY_IZY_AUTO_BYPASS, s.izyAutoBypassEnabled)
            .putInt(KEY_MAX_CONCURRENT_DL, s.maxConcurrentDownloads.coerceIn(1, 5))
            .putInt(KEY_DEFAULT_DL_SEGMENTS, s.defaultDownloadSegments.coerceIn(1, 8))
            .putBoolean(KEY_AUTO_RETRY_DL, s.autoRetryOnNetworkDrop)
            .putBoolean(KEY_WIFI_ONLY_DL, s.wifiOnlyDownloads)
            .putString(KEY_PROXY_MODE, s.proxyMode.name)
            .putString(KEY_PROXY_HOST, s.proxyHost.trim())
            .putInt(KEY_PROXY_PORT, s.proxyPort.coerceIn(1, 65535))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "krono_browser_settings"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_START_BG = "start_bg_style"
        private const val KEY_DEV_MODE = "developer_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_DESKTOP_DEFAULT = "desktop_default"
        private const val KEY_TRACKING_STRICT = "tracking_strict"
        private const val KEY_WAKELOCK_DEFAULT = "wakelock_default"
        private const val KEY_AUTO_FREEZE = "auto_freeze"
        private const val KEY_VOICE_ORB = "voice_orb_enabled"
        private const val KEY_IZY_AUTO_BYPASS = "izy_auto_bypass"
        private const val KEY_MAX_CONCURRENT_DL = "max_concurrent_downloads"
        private const val KEY_DEFAULT_DL_SEGMENTS = "default_download_segments"
        private const val KEY_AUTO_RETRY_DL = "auto_retry_downloads"
        private const val KEY_WIFI_ONLY_DL = "wifi_only_downloads"
        private const val KEY_PROXY_MODE = "proxy_mode"
        private const val KEY_PROXY_HOST = "proxy_host"
        private const val KEY_PROXY_PORT = "proxy_port"
    }
}
