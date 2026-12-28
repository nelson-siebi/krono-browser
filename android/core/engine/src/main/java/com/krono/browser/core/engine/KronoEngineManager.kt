package com.krono.browser.core.engine

import android.content.Context
import android.graphics.Bitmap
import com.krono.browser.core.storage.KronoSettingsRepository
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.core.storage.PersistedTabRecord
import com.krono.browser.core.storage.SearchEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError

/**
 * Process-scoped multi-tab GeckoView engine with:
 * - Google default search (configurable via [KronoSettingsRepository])
 * - Immediate loading feedback & reliable first-load session activation
 * - Long-press Context Menu (`onContextMenu`) for downloading media / copying / opening links
 * - Real webpage thumbnail capture (`GeckoView.capturePixels()`) for visual tab cards
 * - Real RAM freezing, disk persistence, and internal dual-pane Split-Screen
 */
class KronoEngineManager(
    appContext: Context,
    private val storage: KronoStorageRepository? = null,
    private val settingsRepo: KronoSettingsRepository? = null,
) {

    val geckoRuntime: GeckoRuntime
    private val sessions = LinkedHashMap<String, GeckoSession>()
    private val savedStates = HashMap<String, GeckoSession.SessionState>()
    private val attachedTabIds = HashSet<String>()
    private val pendingUrls = HashMap<String, String>()
    private val tabScrollY = HashMap<String, Int>()
    private var hostInForeground: Boolean = true

    fun isTabAtTop(tabId: String): Boolean = (tabScrollY[tabId] ?: 0) <= 4

    private val _state = MutableStateFlow(KronoBrowserState())
    val state: StateFlow<KronoBrowserState> = _state.asStateFlow()

    private val _contextMenu = MutableStateFlow<ContextMenuRequest?>(null)
    val contextMenu: StateFlow<ContextMenuRequest?> = _contextMenu.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<String, Bitmap>> = _thumbnails.asStateFlow()

    init {
        val runtimeSettings = GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(true)
            .consoleOutput(true)
            .build()
        geckoRuntime = GeckoRuntime.create(appContext, runtimeSettings)

        val (restoredRecords, savedSelectedId) = storage?.loadTabs() ?: (emptyList<PersistedTabRecord>() to null)
        if (restoredRecords.isNotEmpty()) {
            val selectedId = savedSelectedId?.takeIf { sid -> restoredRecords.any { it.id == sid } }
                ?: restoredRecords.first().id
            val autoFreeze = settingsRepo?.settings?.value?.autoFreezeRestoredTabs ?: true
            val restoredTabs = restoredRecords.map { rec ->
                KronoTab(
                    id = rec.id,
                    url = rec.url,
                    title = rec.title,
                    isDesktopMode = rec.isDesktopMode,
                    lifecycleState = if (rec.isStartPage || !autoFreeze) TabLifecycleState.ACTIVE else TabLifecycleState.FROZEN,
                    isStartPage = rec.isStartPage,
                )
            }
            _state.value = KronoBrowserState(tabs = restoredTabs, selectedTabId = selectedId)
            val active = restoredTabs.firstOrNull { it.id == selectedId }
            if (active != null && !active.isStartPage) {
                wakeFrozenTab(active)
            }
        } else {
            createTab(url = null, select = true)
        }
    }

    fun dismissContextMenu() {
        _contextMenu.value = null
    }

    fun captureThumbnail(tabId: String, geckoView: GeckoView) {
        if (geckoView.width <= 0 || geckoView.height <= 0 || geckoView.session == null) return
        runCatching {
            geckoView.capturePixels().accept(
                { bitmap ->
                    if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                        val targetW = 320
                        val targetH = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * targetW)
                            .toInt()
                            .coerceIn(120, 480)
                        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                        if (scaled !== bitmap) bitmap.recycle()
                        _thumbnails.update { it + (tabId to scaled) }
                    }
                },
                { /* Ignore capture errors while surface is detaching */ },
            )
        }
    }

    fun clearBrowsingData() {
        runCatching {
            geckoRuntime.storageController.clearData(StorageController.ClearFlags.ALL)
        }
        storage?.clearHistory()
    }

    fun clearSiteData(rawHost: String): Boolean {
        val cleanHost = rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .lowercase()
        if (cleanHost.isBlank()) return false
        return runCatching {
            geckoRuntime.storageController.clearDataFromHost(cleanHost, StorageController.ClearFlags.ALL)
            true
        }.getOrDefault(false)
    }

    fun createTab(
        url: String? = null,
        select: Boolean = true,
        pinLongTask: Boolean = false,
        desktopMode: Boolean = settingsRepo?.settings?.value?.desktopModeByDefault ?: false,
    ): String {
        val searchEngine = currentSearchEngine()
        val resolvedUrl = if (url.isNullOrBlank()) "" else normalizeInputToUrl(url, searchEngine)
        val tab = KronoTab(
            url = resolvedUrl,
            title = if (resolvedUrl.isBlank()) "Krono" else resolvedUrl,
            isDesktopMode = desktopMode,
            isLoading = resolvedUrl.isNotBlank(),
            progress = if (resolvedUrl.isNotBlank()) 15 else 0,
            lifecycleState = if (pinLongTask) TabLifecycleState.PINNED_LONG_TASK else TabLifecycleState.ACTIVE,
            pinnedSinceEpochMs = if (pinLongTask) System.currentTimeMillis() else null,
            isStartPage = resolvedUrl.isBlank(),
        )

        _state.update { current ->
            if (!select) {
                current.copy(tabs = current.tabs + tab)
            } else if (current.isSplitScreen && current.activePane == SplitPane.SECONDARY) {
                current.copy(tabs = current.tabs + tab, secondaryTabId = tab.id)
            } else {
                current.copy(tabs = current.tabs + tab, selectedTabId = tab.id)
            }
        }

        if (resolvedUrl.isNotBlank()) {
            ensureSessionOpen(tab.id, desktopMode)
            scheduleOrLoadUrl(tab.id, resolvedUrl)
        }
        syncSessionActiveStates()
        return tab.id
    }

    fun selectTab(tabId: String) {
        val current = _state.value
        val target = current.tabs.firstOrNull { it.id == tabId } ?: return

        if (current.isSplitScreen) {
            if (tabId == current.selectedTabId) {
                _state.update { it.copy(activePane = SplitPane.PRIMARY) }
            } else if (tabId == current.secondaryTabId) {
                _state.update { it.copy(activePane = SplitPane.SECONDARY) }
            } else if (current.activePane == SplitPane.SECONDARY) {
                _state.update { it.copy(secondaryTabId = tabId) }
            } else {
                _state.update { it.copy(selectedTabId = tabId) }
            }
        } else {
            _state.update { it.copy(selectedTabId = tabId) }
        }

        if (target.isFrozen) {
            wakeFrozenTab(target)
        }
        syncSessionActiveStates()
    }

    fun toggleSplitScreen() {
        val current = _state.value
        if (current.isSplitScreen) {
            exitSplitScreen()
            return
        }

        val existingOther = current.tabs.firstOrNull { it.id != current.selectedTabId }
        val secId = if (existingOther != null) {
            if (existingOther.isFrozen) wakeFrozenTab(existingOther)
            existingOther.id
        } else {
            createTab(url = null, select = false)
        }

        _state.update {
            it.copy(
                secondaryTabId = secId,
                activePane = SplitPane.SECONDARY,
                splitRatio = 0.5f,
            )
        }
        syncSessionActiveStates()
    }

    fun exitSplitScreen() {
        _state.update {
            it.copy(
                secondaryTabId = null,
                activePane = SplitPane.PRIMARY,
            )
        }
        syncSessionActiveStates()
    }

    fun setActivePane(pane: SplitPane) {
        if (!_state.value.isSplitScreen) return
        _state.update { it.copy(activePane = pane) }
    }

    fun swapSplitPanes() {
        val current = _state.value
        val secId = current.secondaryTabId ?: return
        _state.update {
            it.copy(
                selectedTabId = secId,
                secondaryTabId = current.selectedTabId,
                activePane = if (current.activePane == SplitPane.PRIMARY) SplitPane.SECONDARY else SplitPane.PRIMARY,
            )
        }
    }

    fun setSplitRatio(ratio: Float) {
        _state.update { it.copy(splitRatio = ratio.coerceIn(0.25f, 0.75f)) }
    }

    fun closeTab(tabId: String) {
        sessions.remove(tabId)?.let { session ->
            session.setActive(false)
            session.close()
        }
        savedStates.remove(tabId)
        attachedTabIds.remove(tabId)
        pendingUrls.remove(tabId)
        _thumbnails.update { it - tabId }

        _state.update { current ->
            val remaining = current.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = KronoTab()
                current.copy(
                    tabs = listOf(fresh),
                    selectedTabId = fresh.id,
                    secondaryTabId = null,
                    activePane = SplitPane.PRIMARY,
                )
            } else {
                var nextPrimary = current.selectedTabId
                var nextSecondary = current.secondaryTabId
                var nextPane = current.activePane

                if (tabId == nextSecondary) {
                    nextSecondary = null
                    nextPane = SplitPane.PRIMARY
                }
                if (tabId == nextPrimary) {
                    if (nextSecondary != null) {
                        nextPrimary = nextSecondary
                        nextSecondary = null
                        nextPane = SplitPane.PRIMARY
                    } else {
                        nextPrimary = remaining.last().id
                    }
                }
                current.copy(
                    tabs = remaining,
                    selectedTabId = nextPrimary,
                    secondaryTabId = nextSecondary,
                    activePane = nextPane,
                )
            }
        }
        syncSessionActiveStates()
    }

    fun loadInputInFocusedTab(rawInput: String) {
        val focused = _state.value.focusedTab ?: return
        loadInputInTab(focused.id, rawInput)
    }

    fun loadInputInTab(tabId: String, rawInput: String) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        val normalizedUrl = normalizeInputToUrl(rawInput, currentSearchEngine())
        if (normalizedUrl.isEmpty()) return

        // Set loading state IMMEDIATELY so the user sees an instant loader & progress bar
        updateTab(tab.id) {
            it.copy(
                url = normalizedUrl,
                title = normalizedUrl.removePrefix("https://").removePrefix("http://").substringBefore("/"),
                isStartPage = false,
                isLoading = true,
                progress = 15,
                lifecycleState = if (it.isFrozen) TabLifecycleState.ACTIVE else it.lifecycleState,
            )
        }

        ensureSessionOpen(tab.id, tab.isDesktopMode)
        scheduleOrLoadUrl(tab.id, normalizedUrl)
        syncSessionActiveStates()
    }

    fun reloadFocusedTab() {
        val focused = _state.value.focusedTab ?: return
        if (focused.isStartPage) return
        updateTab(focused.id) { it.copy(isLoading = true, progress = 15) }
        sessions[focused.id]?.reload()
    }

    fun stopFocusedTab() {
        val focused = _state.value.focusedTab ?: return
        updateTab(focused.id) { it.copy(isLoading = false, progress = 0) }
        sessions[focused.id]?.stop()
    }

    fun goBackFocusedTab() {
        val focused = _state.value.focusedTab ?: return
        if (focused.canGoBack) {
            sessions[focused.id]?.goBack()
        } else if (!focused.isStartPage) {
            returnTabToStartPage(focused.id)
        }
    }

    fun returnTabToStartPage(tabId: String) {
        pendingUrls.remove(tabId)
        sessions[tabId]?.stop()
        updateTab(tabId) {
            it.copy(
                url = "",
                title = "Krono",
                isStartPage = true,
                isLoading = false,
                progress = 0,
                canGoBack = false,
            )
        }
        syncSessionActiveStates()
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
                updateTab(tabId) { it.copy(isLoading = true, progress = 15) }
                session.reload()
            }
        }
    }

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

    fun freezeTab(tabId: String): Boolean {
        val current = _state.value
        val tab = current.tabs.firstOrNull { it.id == tabId } ?: return false
        if (tab.isPinned || tab.isStartPage || tab.isFrozen) return false
        if (tab.id == current.selectedTabId || tab.id == current.secondaryTabId) return false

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

    fun freezeAllNonPinnedBackgroundTabs(): Int {
        val current = _state.value
        var frozenNow = 0
        current.tabs.forEach { tab ->
            val isVisible = tab.id == current.selectedTabId || tab.id == current.secondaryTabId
            if (!isVisible && !tab.isPinned && !tab.isFrozen && !tab.isStartPage) {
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

    fun attachTabToView(tabId: String, geckoView: GeckoView) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId }
        val session = if (tab == null || tab.isStartPage || tab.isFrozen) {
            null
        } else {
            sessions[tabId] ?: ensureSessionOpen(tab.id, tab.isDesktopMode)
        }
        if (session == null) {
            releaseViewSession(geckoView)
            return
        }
        if (geckoView.session !== session) {
            releaseViewSession(geckoView)
            geckoView.setSession(session)
        }
        attachedTabIds.add(tabId)
        session.setActive(true)

        // Flush any URL that was requested before GeckoView attached its GeckoDisplay
        val queuedUrl = pendingUrls.remove(tabId)
        if (!queuedUrl.isNullOrBlank()) {
            session.loadUri(queuedUrl)
        }
    }

    fun detachFromView(geckoView: GeckoView) {
        releaseViewSession(geckoView)
    }

    private fun releaseViewSession(geckoView: GeckoView) {
        val currentSession = geckoView.session ?: return
        val matchingTabId = sessions.entries.firstOrNull { it.value === currentSession }?.key
        if (matchingTabId != null) {
            attachedTabIds.remove(matchingTabId)
        }
        geckoView.releaseSession()
    }

    private fun scheduleOrLoadUrl(tabId: String, url: String) {
        val session = sessions[tabId] ?: return
        if (tabId in attachedTabIds) {
            pendingUrls.remove(tabId)
            session.setActive(true)
            session.loadUri(url)
        } else {
            // Defer loadUri until GeckoView mounts and attaches a GeckoDisplay surface
            pendingUrls[tabId] = url
        }
    }

    private fun wakeFrozenTab(tab: KronoTab) {
        updateTab(tab.id) {
            it.copy(
                lifecycleState = TabLifecycleState.ACTIVE,
                isLoading = true,
                progress = 15,
            )
        }
        val session = ensureSessionOpen(tab.id, tab.isDesktopMode)
        session.setActive(true)
        val saved = savedStates[tab.id]
        if (saved != null) {
            session.restoreState(saved)
        } else if (tab.url.isNotBlank()) {
            scheduleOrLoadUrl(tab.id, tab.url)
        }
    }

    private fun ensureSessionOpen(tabId: String, desktopMode: Boolean): GeckoSession {
        sessions[tabId]?.let { return it }

        val strictTracking = settingsRepo?.settings?.value?.trackingProtectionStrict ?: true
        val settings = GeckoSessionSettings.Builder()
            .useTrackingProtection(strictTracking)
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
            )
            .build()

        val session = GeckoSession(settings).apply {
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest,
                ): GeckoResult<AllowOrDeny> {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String,
                ): GeckoResult<GeckoSession> {
                    val newTabId = createTab(url = null, select = true)
                    updateTab(newTabId) {
                        it.copy(
                            url = uri,
                            title = uri.removePrefix("https://").removePrefix("http://").substringBefore("/"),
                            isStartPage = false,
                            isLoading = true,
                            progress = 15,
                        )
                    }
                    val newSession = ensureSessionOpen(newTabId, desktopMode)
                    return GeckoResult.fromValue(newSession)
                }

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

                override fun onLoadError(
                    session: GeckoSession,
                    uri: String?,
                    error: WebRequestError,
                ): GeckoResult<String>? {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    return null
                }
            }

            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }

                override fun onCrash(session: GeckoSession) {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    runCatching {
                        if (!session.isOpen) session.open(geckoRuntime)
                        val url = _state.value.tabs.firstOrNull { it.id == tabId }?.url
                        if (!url.isNullOrBlank()) session.loadUri(url)
                    }
                }

                override fun onKill(session: GeckoSession) {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                }

                override fun onContextMenu(
                    session: GeckoSession,
                    screenX: Int,
                    screenY: Int,
                    element: GeckoSession.ContentDelegate.ContextElement,
                ) {
                    val link = element.linkUri?.takeIf { it.isNotBlank() }
                    val media = element.srcUri?.takeIf { it.isNotBlank() }
                    if (link == null && media == null) return

                    val mediaType = when (element.type) {
                        GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE -> ContextMediaType.IMAGE
                        GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO -> ContextMediaType.VIDEO
                        GeckoSession.ContentDelegate.ContextElement.TYPE_AUDIO -> ContextMediaType.AUDIO
                        else -> ContextMediaType.NONE
                    }

                    _contextMenu.value = ContextMenuRequest(
                        tabId = tabId,
                        linkUri = link,
                        mediaUri = media,
                        mediaType = mediaType,
                        title = element.title?.takeIf { it.isNotBlank() }
                            ?: element.altText?.takeIf { it.isNotBlank() },
                    )
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    updateTab(tabId) {
                        it.copy(isLoading = true, progress = 18, url = url, isStartPage = false)
                    }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    updateTab(tabId) { it.copy(progress = progress.coerceIn(10, 100)) }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                    if (success) {
                        val finished = _state.value.tabs.firstOrNull { it.id == tabId }
                        if (finished != null && !finished.isStartPage && finished.url.isNotBlank()) {
                            storage?.recordHistoryVisit(finished.url, finished.title)
                        }
                        persistTabsSnapshot()
                    }
                }

                override fun onSessionStateChange(
                    session: GeckoSession,
                    sessionState: GeckoSession.SessionState,
                ) {
                    savedStates[tabId] = sessionState
                }
            }

            scrollDelegate = object : GeckoSession.ScrollDelegate {
                override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                    tabScrollY[tabId] = scrollY
                }
            }
        }

        session.open(geckoRuntime)
        sessions[tabId] = session
        return session
    }

    private fun syncSessionActiveStates() {
        val current = _state.value
        current.tabs.forEach { tab ->
            val session = sessions[tab.id] ?: return@forEach
            val isVisiblePane = tab.id == current.selectedTabId || tab.id == current.secondaryTabId
            val keepActive = tab.isPinned || (hostInForeground && isVisiblePane)
            session.setActive(keepActive)
        }
        persistTabsSnapshot()
    }

    private fun persistTabsSnapshot() {
        val current = _state.value
        if (current.tabs.isEmpty()) return
        storage?.saveTabs(
            tabs = current.tabs.map { tab ->
                PersistedTabRecord(
                    id = tab.id,
                    url = tab.url,
                    title = tab.title,
                    isDesktopMode = tab.isDesktopMode,
                    isPinned = tab.isPinned,
                    isStartPage = tab.isStartPage,
                )
            },
            selectedTabId = current.selectedTabId,
        )
    }

    private fun currentSearchEngine(): SearchEngine =
        settingsRepo?.settings?.value?.searchEngine ?: SearchEngine.GOOGLE

    private fun updateTab(tabId: String, transform: (KronoTab) -> KronoTab) {
        _state.update { current ->
            current.copy(
                tabs = current.tabs.map { if (it.id == tabId) transform(it) else it },
            )
        }
    }

    companion object {
        const val DEFAULT_TEST_SERVER_URL = "http://10.0.2.2:8765"

        fun normalizeInputToUrl(
            rawInput: String,
            searchEngine: SearchEngine = SearchEngine.GOOGLE,
        ): String {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            val looksLikeHost = !trimmed.contains(" ") && (
                trimmed.startsWith("localhost", ignoreCase = true) ||
                    trimmed.contains(".") ||
                    trimmed.contains(":")
                )
            return if (looksLikeHost) {
                val scheme = if (
                    trimmed.startsWith("localhost", ignoreCase = true) ||
                    trimmed.startsWith("10.") ||
                    trimmed.startsWith("192.168.") ||
                    trimmed.startsWith("127.")
                ) {
                    "http://"
                } else {
                    "https://"
                }
                "$scheme$trimmed"
            } else {
                searchEngine.buildSearchUrl(trimmed)
            }
        }
    }
}
