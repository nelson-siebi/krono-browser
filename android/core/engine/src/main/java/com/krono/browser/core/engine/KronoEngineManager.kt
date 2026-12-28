package com.krono.browser.core.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

/**
 * Process-scoped multi-tab GeckoView engine with real RAM management.
 *
 * Key architectural guarantees:
 * 1. Start-page tabs allocate zero GeckoSession memory until navigation occurs.
 * 2. Pinned Long-Task tabs stay `setActive(true)` even when another tab is focused
 *    or when the Activity moves to the background / display turns off.
 * 3. Frozen tabs close their GeckoSession while retaining URL & Gecko SessionState,
 *    reclaiming content-process RAM immediately and restoring seamlessly on tap.
 */
class KronoEngineManager(appContext: Context) {

    val geckoRuntime: GeckoRuntime
    private val sessions = LinkedHashMap<String, GeckoSession>()
    private val savedStates = HashMap<String, GeckoSession.SessionState>()
    private var hostInForeground: Boolean = true

    private val _state = MutableStateFlow(KronoBrowserState())
    val state: StateFlow<KronoBrowserState> = _state.asStateFlow()

    init {
        val runtimeSettings = GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(true)
            .consoleOutput(true)
            .build()
        geckoRuntime = GeckoRuntime.create(appContext, runtimeSettings)

        // Start with a zero-RAM Start Page tab
        createTab(url = null, select = true)
    }

    fun createTab(
        url: String? = null,
        select: Boolean = true,
        pinLongTask: Boolean = false,
        desktopMode: Boolean = false,
    ): String {
        val tab = KronoTab(
            url = url ?: "",
            title = if (url.isNullOrBlank()) "Krono" else url,
            isDesktopMode = desktopMode,
            lifecycleState = if (pinLongTask) TabLifecycleState.PINNED_LONG_TASK else TabLifecycleState.ACTIVE,
            pinnedSinceEpochMs = if (pinLongTask) System.currentTimeMillis() else null,
            isStartPage = url.isNullOrBlank(),
        )

        _state.update { current ->
            current.copy(
                tabs = current.tabs + tab,
                selectedTabId = if (select) tab.id else current.selectedTabId,
            )
        }

        if (!url.isNullOrBlank()) {
            val session = ensureSessionOpen(tab.id, desktopMode)
            session.loadUri(normalizeInputToUrl(url))
        }
        syncSessionActiveStates()
        return tab.id
    }

    fun selectTab(tabId: String) {
        val target = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        _state.update { it.copy(selectedTabId = tabId) }

        if (target.isFrozen) {
            wakeFrozenTab(target)
        }
        syncSessionActiveStates()
    }

    fun closeTab(tabId: String) {
        sessions.remove(tabId)?.let { session ->
            session.setActive(false)
            session.close()
        }
        savedStates.remove(tabId)

        _state.update { current ->
            val remaining = current.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = KronoTab()
                current.copy(tabs = listOf(fresh), selectedTabId = fresh.id)
            } else {
                val nextSelected = if (current.selectedTabId == tabId) {
                    remaining.last().id
                } else {
                    current.selectedTabId
                }
                current.copy(tabs = remaining, selectedTabId = nextSelected)
            }
        }
        syncSessionActiveStates()
    }

    fun loadInputInSelectedTab(rawInput: String) {
        val selected = _state.value.selectedTab ?: return
        val normalizedUrl = normalizeInputToUrl(rawInput)
        if (normalizedUrl.isEmpty()) return

        updateTab(selected.id) {
            it.copy(
                url = normalizedUrl,
                isStartPage = false,
                lifecycleState = if (it.isFrozen) TabLifecycleState.ACTIVE else it.lifecycleState,
            )
        }

        val session = ensureSessionOpen(selected.id, selected.isDesktopMode)
        session.loadUri(normalizedUrl)
        syncSessionActiveStates()
    }

    fun reloadSelectedTab() {
        val selected = _state.value.selectedTab ?: return
        if (selected.isStartPage) return
        sessions[selected.id]?.reload()
    }

    fun stopSelectedTab() {
        val selected = _state.value.selectedTab ?: return
        sessions[selected.id]?.stop()
    }

    fun goBackSelectedTab() {
        val selected = _state.value.selectedTab ?: return
        if (selected.canGoBack) {
            sessions[selected.id]?.goBack()
        }
    }

    fun goForwardSelectedTab() {
        val selected = _state.value.selectedTab ?: return
        if (selected.canGoForward) {
            sessions[selected.id]?.goForward()
        }
    }

    fun toggleDesktopMode(tabId: String) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        val nextDesktop = !tab.isDesktopMode
        updateTab(tabId) { it.copy(isDesktopMode = nextDesktop) }
        sessions[tabId]?.let { session ->
            session.settings.userAgentMode = if (nextDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            if (!tab.isStartPage) {
                session.reload()
            }
        }
    }

    /**
     * Toggles Long-Task Mode on a specific tab.
     * Returns the updated total number of pinned long-task tabs.
     */
    fun togglePinLongTask(tabId: String): Int {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return _state.value.pinnedCount
        if (tab.isStartPage) return _state.value.pinnedCount

        if (tab.isPinned) {
            updateTab(tabId) {
                it.copy(
                    lifecycleState = TabLifecycleState.ACTIVE,
                    pinnedSinceEpochMs = null,
                )
            }
        } else {
            if (tab.isFrozen) {
                wakeFrozenTab(tab)
            }
            updateTab(tabId) {
                it.copy(
                    lifecycleState = TabLifecycleState.PINNED_LONG_TASK,
                    pinnedSinceEpochMs = System.currentTimeMillis(),
                )
            }
        }
        syncSessionActiveStates()
        return _state.value.pinnedCount
    }

    fun unpinAllLongTasks() {
        _state.update { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.isPinned) {
                        tab.copy(
                            lifecycleState = TabLifecycleState.ACTIVE,
                            pinnedSinceEpochMs = null,
                        )
                    } else {
                        tab
                    }
                },
            )
        }
        syncSessionActiveStates()
    }

    /**
     * Freezes a non-pinned tab by closing its GeckoSession while preserving URL & SessionState.
     */
    fun freezeTab(tabId: String): Boolean {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return false
        if (tab.isPinned || tab.isStartPage || tab.isFrozen) return false

        sessions.remove(tabId)?.let { session ->
            session.setActive(false)
            session.close()
        }
        updateTab(tabId) {
            it.copy(
                lifecycleState = TabLifecycleState.FROZEN,
                isLoading = false,
                progress = 0,
            )
        }
        return true
    }

    /**
     * Reclaims RAM immediately by freezing all background non-pinned tabs,
     * leaving only the selected tab and all Pinned Long-Task tabs in memory.
     */
    fun freezeAllNonPinnedBackgroundTabs(): Int {
        val selectedId = _state.value.selectedTabId
        var frozenNow = 0
        _state.value.tabs.forEach { tab ->
            if (tab.id != selectedId && !tab.isPinned && !tab.isFrozen && !tab.isStartPage) {
                if (freezeTab(tab.id)) {
                    frozenNow += 1
                }
            }
        }
        return frozenNow
    }

    fun onHostForegroundChanged(inForeground: Boolean) {
        hostInForeground = inForeground
        syncSessionActiveStates()
    }

    fun getSelectedGeckoSession(): GeckoSession? {
        val selected = _state.value.selectedTab ?: return null
        if (selected.isStartPage || selected.isFrozen) return null
        return sessions[selected.id]
    }

    fun attachSelectedToView(geckoView: GeckoView) {
        val session = getSelectedGeckoSession()
        if (session == null) {
            if (geckoView.session != null) {
                geckoView.releaseSession()
            }
            return
        }
        if (geckoView.session !== session) {
            if (geckoView.session != null) {
                geckoView.releaseSession()
            }
            geckoView.setSession(session)
        }
    }

    fun detachFromView(geckoView: GeckoView) {
        if (geckoView.session != null) {
            geckoView.releaseSession()
        }
    }

    private fun wakeFrozenTab(tab: KronoTab) {
        updateTab(tab.id) { it.copy(lifecycleState = TabLifecycleState.ACTIVE) }
        val session = ensureSessionOpen(tab.id, tab.isDesktopMode)
        val saved = savedStates[tab.id]
        if (saved != null) {
            session.restoreState(saved)
        } else if (tab.url.isNotBlank()) {
            session.loadUri(tab.url)
        }
    }

    private fun ensureSessionOpen(tabId: String, desktopMode: Boolean): GeckoSession {
        sessions[tabId]?.let { return it }

        val settings = GeckoSessionSettings.Builder()
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
            )
            .build()

        val session = GeckoSession(settings).apply {
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    if (!url.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(url = url, isStartPage = false) }
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                    updateTab(tabId) { it.copy(canGoBack = canGoBack) }
                }

                override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                    updateTab(tabId) { it.copy(canGoForward = canGoForward) }
                }
            }

            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    updateTab(tabId) {
                        it.copy(isLoading = true, progress = 12, url = url, isStartPage = false)
                    }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    updateTab(tabId) { it.copy(progress = progress) }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                }

                override fun onSessionStateChange(
                    session: GeckoSession,
                    sessionState: GeckoSession.SessionState,
                ) {
                    savedStates[tabId] = sessionState
                }
            }
        }

        session.open(geckoRuntime)
        sessions[tabId] = session
        return session
    }

    private fun syncSessionActiveStates() {
        val selectedId = _state.value.selectedTabId
        _state.value.tabs.forEach { tab ->
            val session = sessions[tab.id] ?: return@forEach
            val keepActive = tab.isPinned || (hostInForeground && tab.id == selectedId)
            session.setActive(keepActive)
        }
    }

    private fun updateTab(tabId: String, transform: (KronoTab) -> KronoTab) {
        _state.update { current ->
            current.copy(
                tabs = current.tabs.map { if (it.id == tabId) transform(it) else it },
            )
        }
    }

    companion object {
        const val DEFAULT_TEST_SERVER_URL = "http://10.0.2.2:8765"

        fun normalizeInputToUrl(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return trimmed
            }
            val looksLikeHost = !trimmed.contains(" ") && (
                trimmed.startsWith("localhost") ||
                    trimmed.contains(".") ||
                    trimmed.contains(":")
                )
            return if (looksLikeHost) {
                val scheme = if (trimmed.startsWith("localhost") || trimmed.startsWith("10.") || trimmed.startsWith("192.168.") || trimmed.startsWith("127.")) {
                    "http://"
                } else {
                    "https://"
                }
                "$scheme$trimmed"
            } else {
                "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
            }
        }
    }
}
