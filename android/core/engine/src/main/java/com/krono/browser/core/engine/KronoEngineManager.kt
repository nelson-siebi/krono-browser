package com.krono.browser.core.engine

import android.app.Activity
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
import org.mozilla.geckoview.BasicSelectionActionDelegate
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * Process-scoped multi-tab GeckoView engine with:
 * - Google default search (configurable via [KronoSettingsRepository])
 * - Immediate loading feedback & reliable first-load session activation
 * - Long-press Context Menu (`onContextMenu`) for downloading media / copying / opening links
 * - Real webpage thumbnail capture (`GeckoView.capturePixels()`) for visual tab cards
 * - Real RAM freezing, disk persistence, and internal dual-pane Split-Screen
 */
class KronoEngineManager(
    private val appContext: Context,
    private val storage: KronoStorageRepository? = null,
    private val settingsRepo: KronoSettingsRepository? = null,
) {

    val geckoRuntime: GeckoRuntime
    private val sessions = LinkedHashMap<String, GeckoSession>()
    private val savedStates = HashMap<String, GeckoSession.SessionState>()
    private val attachedTabIds = HashSet<String>()
    private val pendingUrls = HashMap<String, String>()
    private val deadSessionTabIds = HashSet<String>()
    private val tabScrollY = HashMap<String, Int>()
    private var hostInForeground: Boolean = true
    private var selectionActionDelegate: BasicSelectionActionDelegate? = null

    fun attachActivity(activity: Activity) {
        val delegate = BasicSelectionActionDelegate(activity, true)
        selectionActionDelegate = delegate
        sessions.values.forEach { s ->
            s.selectionActionDelegate = delegate
        }
    }

    fun detachActivity() {
        selectionActionDelegate = null
        sessions.values.forEach { s ->
            s.selectionActionDelegate = null
        }
    }

    fun isTabAtTop(tabId: String): Boolean = (tabScrollY[tabId] ?: 0) <= 4

    private val _state = MutableStateFlow(KronoBrowserState())
    val state: StateFlow<KronoBrowserState> = _state.asStateFlow()

    private val _contextMenu = MutableStateFlow<ContextMenuRequest?>(null)
    val contextMenu: StateFlow<ContextMenuRequest?> = _contextMenu.asStateFlow()

    private val _fileUploadRequest = MutableStateFlow<WebFileUploadRequest?>(null)
    val fileUploadRequest: StateFlow<WebFileUploadRequest?> = _fileUploadRequest.asStateFlow()

    private val _permissionRequest = MutableStateFlow<WebPermissionRequest?>(null)
    val permissionRequest: StateFlow<WebPermissionRequest?> = _permissionRequest.asStateFlow()

    private val _androidPermissionRequest = MutableStateFlow<AndroidRuntimePermissionRequest?>(null)
    val androidPermissionRequest: StateFlow<AndroidRuntimePermissionRequest?> = _androidPermissionRequest.asStateFlow()

    private val _dialogRequest = MutableStateFlow<WebDialogRequest?>(null)
    val dialogRequest: StateFlow<WebDialogRequest?> = _dialogRequest.asStateFlow()

    private val _externalDownload = MutableStateFlow<WebExternalDownloadRequest?>(null)
    val externalDownload: StateFlow<WebExternalDownloadRequest?> = _externalDownload.asStateFlow()

    private val _externalUriRequest = MutableStateFlow<ExternalUriRequest?>(null)
    val externalUriRequest: StateFlow<ExternalUriRequest?> = _externalUriRequest.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<String, Bitmap>> = _thumbnails.asStateFlow()

    fun clearExternalDownload() { _externalDownload.value = null }
    fun clearExternalUriRequest() { _externalUriRequest.value = null }
    fun clearFileUploadRequest() { _fileUploadRequest.value = null }
    fun clearPermissionRequest() { _permissionRequest.value = null }
    fun clearAndroidPermissionRequest() { _androidPermissionRequest.value = null }
    fun clearDialogRequest() { _dialogRequest.value = null }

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
        isPrivate: Boolean = false,
        sessionProfile: KronoSessionProfile = KronoSessionProfile.SESSION_1,
    ): String {
        val searchEngine = currentSearchEngine()
        val resolvedUrl = if (url.isNullOrBlank()) "" else normalizeInputToUrl(url, searchEngine)
        val tab = KronoTab(
            url = resolvedUrl,
            title = if (resolvedUrl.isBlank()) (if (isPrivate) "Navigation privée" else "Krono") else resolvedUrl,
            isDesktopMode = desktopMode,
            isLoading = resolvedUrl.isNotBlank(),
            progress = if (resolvedUrl.isNotBlank()) 15 else 0,
            lifecycleState = if (pinLongTask) TabLifecycleState.PINNED_LONG_TASK else TabLifecycleState.ACTIVE,
            pinnedSinceEpochMs = if (pinLongTask) System.currentTimeMillis() else null,
            isStartPage = resolvedUrl.isBlank(),
            isPrivate = isPrivate,
            sessionProfile = sessionProfile,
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
        val closingTab = _state.value.tabs.firstOrNull { it.id == tabId }
        sessions.remove(tabId)?.let { session ->
            session.setActive(false)
            session.close()
        }
        savedStates.remove(tabId)
        attachedTabIds.remove(tabId)
        pendingUrls.remove(tabId)
        deadSessionTabIds.remove(tabId)
        _thumbnails.update { it - tabId }

        _state.update { current ->
            val updatedRecent = if (closingTab != null && !closingTab.isStartPage && closingTab.url.isNotBlank()) {
                val rec = ClosedTabRecord(
                    url = closingTab.url,
                    title = closingTab.title.ifBlank { closingTab.displayHost },
                )
                (listOf(rec) + current.recentlyClosedTabs.filterNot { it.url == closingTab.url }).take(15)
            } else {
                current.recentlyClosedTabs
            }
            val remaining = current.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = KronoTab()
                current.copy(
                    tabs = listOf(fresh),
                    recentlyClosedTabs = updatedRecent,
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
                    recentlyClosedTabs = updatedRecent,
                    selectedTabId = nextPrimary,
                    secondaryTabId = nextSecondary,
                    activePane = nextPane,
                )
            }
        }
        syncSessionActiveStates()
    }

    fun reopenClosedTab(closedId: String) {
        val record = _state.value.recentlyClosedTabs.firstOrNull { it.id == closedId } ?: return
        _state.update { cur ->
            cur.copy(recentlyClosedTabs = cur.recentlyClosedTabs.filterNot { it.id == closedId })
        }
        createTab(url = record.url, select = true)
    }

    fun closeTabs(tabIds: Set<String>) {
        tabIds.forEach { closeTab(it) }
    }

    fun freezeTabs(tabIds: Set<String>): Int {
        var count = 0
        tabIds.forEach { if (freezeTab(it)) count++ }
        return count
    }

    fun loadInputInFocusedTab(rawInput: String) {
        val focused = _state.value.focusedTab ?: return
        loadInputInTab(focused.id, rawInput)
    }

    fun loadInputInTab(tabId: String, rawInput: String) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        val normalizedUrl = normalizeInputToUrl(rawInput, currentSearchEngine())
        if (normalizedUrl.isEmpty()) return

        deadSessionTabIds.remove(tab.id)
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

        ensureSessionOpen(tab.id, tab.isDesktopMode, tab.userAgentProfile)
        scheduleOrLoadUrl(tab.id, normalizedUrl)
        syncSessionActiveStates()
    }

    fun reloadFocusedTab() {
        val focused = _state.value.focusedTab ?: return
        if (focused.isStartPage) return
        updateTab(focused.id) { it.copy(isLoading = true, progress = 15) }
        val existing = sessions[focused.id]
        if (focused.id in deadSessionTabIds || existing == null || !existing.isOpen) {
            val fresh = recoverDeadSession(focused.id)
            if (fresh != null && focused.url.isNotBlank()) {
                fresh.setActive(true)
                fresh.loadUri(focused.url)
            }
        } else {
            existing.setActive(true)
            existing.reload()
        }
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

    // --- VOICE & AI PAGE ACTION BRIDGE ---

    fun runPageJavaScript(jsBody: String) {
        val focused = _state.value.focusedTab ?: return
        if (focused.isStartPage) return
        val session = sessions[focused.id] ?: return
        session.loadUri("javascript:(function(){try{$jsBody}catch(e){}})();")
    }

    fun pageScrollBy(deltaY: Int) {
        runPageJavaScript("window.scrollBy({top:$deltaY,behavior:'smooth'});")
    }

    fun pageStartAutoScroll(pixelsPerTick: Int = 28) {
        runPageJavaScript(
            "if(window.__kronoScroll){clearInterval(window.__kronoScroll);}" +
                "window.__kronoScroll=setInterval(function(){window.scrollBy(0,$pixelsPerTick);" +
                "if((window.innerHeight+window.scrollY)>=document.body.scrollHeight-4){clearInterval(window.__kronoScroll);}},80);",
        )
    }

    fun pageStopAutoScroll() {
        runPageJavaScript("if(window.__kronoScroll){clearInterval(window.__kronoScroll);window.__kronoScroll=null;}")
    }

    /**
     * Native GeckoView PDF export ("Imprimer / Enregistrer en PDF") for the focused tab.
     */
    fun saveFocusedPageAsPdf(
        outputFile: java.io.File,
        onResult: (success: Boolean, error: String?) -> Unit,
    ) {
        val tab = _state.value.focusedTab
        val session = tab?.let { sessions[it.id] }
        if (tab == null || tab.isStartPage || session == null) {
            onResult(false, "Ouvrez d'abord une page web à enregistrer en PDF.")
            return
        }
        runCatching {
            session.saveAsPdf().accept(
                { inputStream ->
                    if (inputStream == null) {
                        onResult(false, "Flux PDF vide.")
                        return@accept
                    }
                    Thread {
                        try {
                            outputFile.parentFile?.mkdirs()
                            inputStream.use { inp ->
                                outputFile.outputStream().use { out ->
                                    inp.copyTo(out, 64 * 1024)
                                }
                            }
                            onResult(true, null)
                        } catch (t: Throwable) {
                            onResult(false, t.message ?: "Erreur d'écriture PDF")
                        }
                    }.start()
                },
                { err ->
                    onResult(false, err?.message ?: "Impossible de générer le PDF")
                },
            )
        }.onFailure {
            onResult(false, it.message ?: "Export PDF indisponible")
        }
    }

    private fun aiCursorHelperJs(): String =
        "(function(){if(window.__kronoAiMove)return;" +
            "var st=document.createElement('style');st.textContent=" +
            "'@keyframes kronoRipple{0%{transform:translate(-50%,-50%) scale(0.3);opacity:0.95;}100%{transform:translate(-50%,-50%) scale(2.4);opacity:0;}}';" +
            "document.head.appendChild(st);" +
            "window.__kronoAiMove=function(el,label){" +
            "var cur=document.getElementById('krono-ai-cursor');" +
            "if(!cur){cur=document.createElement('div');cur.id='krono-ai-cursor';" +
            "cur.style.cssText='position:fixed;z-index:2147483647;pointer-events:none;left:50%;top:80%;transform:translate(-10px,-10px);transition:left 0.45s cubic-bezier(.22,1,.36,1),top 0.45s cubic-bezier(.22,1,.36,1),opacity 0.3s ease;display:flex;align-items:center;gap:6px;';" +
            "cur.innerHTML='<div style=\"width:20px;height:20px;border-radius:50%;background:linear-gradient(135deg,#06B6D4,#7C3AED);border:2.5px solid #fff;box-shadow:0 0 18px rgba(6,182,212,0.9);\"></div><div id=\"krono-ai-tag\" style=\"padding:3px 9px;border-radius:999px;background:rgba(10,16,32,0.88);color:#67E8F9;font:700 11px system-ui,sans-serif;border:1px solid rgba(56,189,248,0.6);white-space:nowrap;\">Krono IA</div>';" +
            "document.body.appendChild(cur);}" +
            "var r=el.getBoundingClientRect();" +
            "var x=Math.max(16,Math.min(window.innerWidth-40,r.left+r.width*0.5));" +
            "var y=Math.max(16,Math.min(window.innerHeight-40,r.top+r.height*0.5));" +
            "cur.style.opacity='1';cur.style.left=x+'px';cur.style.top=y+'px';" +
            "var tag=document.getElementById('krono-ai-tag');if(tag&&label){tag.textContent=label;}" +
            "clearTimeout(window.__kronoAiHide);window.__kronoAiHide=setTimeout(function(){if(cur)cur.style.opacity='0';},2600);" +
            "return {x:x,y:y};};" +
            "window.__kronoAiRipple=function(x,y){" +
            "var rp=document.createElement('div');" +
            "rp.style.cssText='position:fixed;z-index:2147483646;pointer-events:none;left:'+x+'px;top:'+y+'px;width:28px;height:28px;border-radius:50%;border:3px solid #22D3EE;box-shadow:0 0 18px #8B5CF6;animation:kronoRipple 0.55s ease-out forwards;';" +
            "document.body.appendChild(rp);setTimeout(function(){rp.remove();},600);};})();"

    fun pageClickElement(query: String) {
        val safe = escapeJs(query.trim().lowercase())
        runPageJavaScript(
            aiCursorHelperJs() +
                "var q='$safe';var els=Array.from(document.querySelectorAll('button,input[type=submit],input[type=button],a,[role=button]'));" +
                "var target=els.find(function(e){var t=((e.innerText||e.value||e.getAttribute('aria-label')||'')+'').toLowerCase();return t.indexOf(q)!==-1;});" +
                "if(!target&&(q==='valider'||q==='valide'||q==='envoyer'||q==='ok'||q==='submit'||q==='creer'||q==='créer'||q==='inscription')){target=document.querySelector('button[type=submit],input[type=submit]');}" +
                "if(target){target.scrollIntoView({behavior:'smooth',block:'center'});" +
                "setTimeout(function(){" +
                "var pos=window.__kronoAiMove(target,'Clic • '+q.slice(0,18));" +
                "var prev=target.style.boxShadow;target.style.transition='box-shadow 0.25s ease';target.style.boxShadow='0 0 0 3px #22D3EE, 0 0 24px rgba(139,92,246,0.9)';" +
                "setTimeout(function(){window.__kronoAiRipple(pos.x,pos.y);target.click();setTimeout(function(){target.style.boxShadow=prev;},1000);},480);" +
                "},240);}",
        )
    }

    fun pageFillInput(fieldHint: String, value: String) {
        val hint = escapeJs(fieldHint.trim().lowercase())
        val valEsc = escapeJs(value)
        runPageJavaScript(
            aiCursorHelperJs() +
                "var h='$hint',v='$valEsc';" +
                "var inputs=Array.from(document.querySelectorAll('input:not([type=hidden]):not([type=submit]):not([type=button]):not([type=checkbox]):not([type=radio]),textarea,[contenteditable=true]'));" +
                "var target=inputs.find(function(el){var lbl=el.labels&&el.labels[0]?el.labels[0].innerText:'';var meta=((el.placeholder||'')+' '+(el.name||'')+' '+(el.id||'')+' '+(el.type||'')+' '+(el.getAttribute('aria-label')||'')+' '+lbl).toLowerCase();return h&&meta.indexOf(h)!==-1;})||document.activeElement||inputs[0];" +
                "if(target){target.scrollIntoView({behavior:'smooth',block:'center'});" +
                "setTimeout(function(){" +
                "target.focus();var pos=window.__kronoAiMove(target,'Saisie • '+(h||'champ').slice(0,16));" +
                "window.__kronoAiRipple(pos.x,pos.y);" +
                "var prev=target.style.boxShadow;target.style.transition='box-shadow 0.25s ease';target.style.boxShadow='0 0 0 3px #22D3EE, 0 0 22px rgba(79,70,229,0.85)';" +
                "var proto=target.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;" +
                "var setter=Object.getOwnPropertyDescriptor(proto,'value')?.set;" +
                "function setVal(txt){if(target.isContentEditable){target.innerText=txt;}else if(setter){setter.call(target,txt);}else{target.value=txt;}target.dispatchEvent(new Event('input',{bubbles:true}));}" +
                "var i=0;var stepMs=v.length>35?22:45;" +
                "var iv=setInterval(function(){i++;setVal(v.slice(0,i));if(i>=v.length){clearInterval(iv);target.dispatchEvent(new Event('change',{bubbles:true}));setTimeout(function(){target.style.boxShadow=prev;},1100);}},stepMs);" +
                "},240);}",
        )
    }

    fun pageFindAndHighlight(query: String) {
        val safe = escapeJs(query.trim())
        if (safe.isBlank()) return
        runPageJavaScript("window.find('$safe',false,false,true);")
    }

    fun translateCurrentPage(targetLang: String = "fr") {
        runPageJavaScript(KronoTranslateEngine.translateScript(targetLang))
    }

    private fun escapeJs(s: String): String =
        s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "")

    fun toggleDesktopMode(tabId: String) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        val nextProfile = if (tab.isDesktopMode) {
            DeviceUserAgentProfile.ANDROID_MOBILE
        } else {
            DeviceUserAgentProfile.WINDOWS_DESKTOP
        }
        setUserAgentProfile(tabId, nextProfile)
    }

    fun setUserAgentProfile(tabId: String, profile: DeviceUserAgentProfile) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        updateTab(tabId) {
            it.copy(
                isDesktopMode = profile.isDesktopViewport,
                userAgentProfile = profile,
            )
        }
        sessions[tabId]?.let { session ->
            session.settings.userAgentMode = if (profile.isDesktopViewport) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            session.settings.viewportMode = if (profile.isDesktopViewport) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            session.settings.userAgentOverride = profile.customUserAgent
            if (!tab.isStartPage && tab.url.isNotBlank()) {
                updateTab(tabId) { it.copy(isLoading = true, progress = 15) }
                if (tabId in deadSessionTabIds || !session.isOpen) {
                    recoverDeadSession(tabId)?.load(
                        GeckoSession.Loader().uri(tab.url).flags(GeckoSession.LOAD_FLAGS_BYPASS_CACHE),
                    )
                } else {
                    // Force fresh HTTP request with new User-Agent header & desktop/mobile viewport
                    session.load(
                        GeckoSession.Loader().uri(tab.url).flags(GeckoSession.LOAD_FLAGS_BYPASS_CACHE),
                    )
                }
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
        } else if (tabId in deadSessionTabIds) {
            recoverDeadSession(tabId)
        } else {
            sessions[tabId] ?: ensureSessionOpen(tab.id, tab.isDesktopMode, tab.userAgentProfile)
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
        session.setFocused(true)

        // Flush any URL that was requested before GeckoView attached its GeckoDisplay
        val queuedUrl = pendingUrls.remove(tabId)
        if (!queuedUrl.isNullOrBlank()) {
            session.loadUri(queuedUrl)
        }
    }

    private fun recoverDeadSession(tabId: String): GeckoSession? {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return null
        deadSessionTabIds.remove(tabId)
        sessions.remove(tabId)?.let { old ->
            runCatching { old.setActive(false) }
            runCatching { old.close() }
        }
        val fresh = ensureSessionOpen(tab.id, tab.isDesktopMode, tab.userAgentProfile)
        fresh.setActive(true)
        val saved = savedStates[tabId]
        if (saved != null) {
            updateTab(tabId) { it.copy(isLoading = true, progress = 18) }
            fresh.restoreState(saved)
        } else if (tab.url.isNotBlank()) {
            updateTab(tabId) { it.copy(isLoading = true, progress = 18) }
            pendingUrls[tabId] = tab.url
        }
        return fresh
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
        deadSessionTabIds.remove(tab.id)
        updateTab(tab.id) {
            it.copy(
                lifecycleState = TabLifecycleState.ACTIVE,
                isLoading = true,
                progress = 15,
            )
        }
        val session = ensureSessionOpen(tab.id, tab.isDesktopMode, tab.userAgentProfile)
        session.setActive(true)
        val saved = savedStates[tab.id]
        if (saved != null) {
            session.restoreState(saved)
        } else if (tab.url.isNotBlank()) {
            scheduleOrLoadUrl(tab.id, tab.url)
        }
    }

    private fun ensureSessionOpen(
        tabId: String,
        desktopMode: Boolean,
        userAgentProfile: DeviceUserAgentProfile = if (desktopMode) {
            DeviceUserAgentProfile.WINDOWS_DESKTOP
        } else {
            DeviceUserAgentProfile.ANDROID_MOBILE
        },
        openImmediately: Boolean = true,
    ): GeckoSession {
        sessions[tabId]?.let { existing ->
            if (tabId !in deadSessionTabIds) {
                if (existing.isOpen || !openImmediately) return existing
            }
            sessions.remove(tabId)
            runCatching { existing.close() }
        }
        deadSessionTabIds.remove(tabId)

        val strictTracking = settingsRepo?.settings?.value?.trackingProtectionStrict ?: true
        val tabMeta = _state.value.tabs.firstOrNull { it.id == tabId }
        val tabIsPrivate = tabMeta?.isPrivate == true
        val tabProfile = tabMeta?.sessionProfile ?: KronoSessionProfile.SESSION_1
        val effectiveDesktop = desktopMode || userAgentProfile.isDesktopViewport
        val settingsBuilder = GeckoSessionSettings.Builder()
            .useTrackingProtection(strictTracking)
            .usePrivateMode(tabIsPrivate)
            .userAgentMode(
                if (effectiveDesktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
            )
            .viewportMode(
                if (effectiveDesktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE,
            )
        if (!tabIsPrivate && !tabProfile.contextId.isNullOrBlank()) {
            settingsBuilder.contextId(tabProfile.contextId)
        }
        if (!userAgentProfile.customUserAgent.isNullOrBlank()) {
            settingsBuilder.userAgentOverride(userAgentProfile.customUserAgent)
        }
        val settings = settingsBuilder.build()

        val session = GeckoSession(settings).apply {
            selectionActionDelegate = this@KronoEngineManager.selectionActionDelegate
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest,
                ): GeckoResult<AllowOrDeny> {
                    val uriStr = request.uri.trim()
                    val lower = uriStr.lowercase()
                    if (lower.startsWith("krono://start")) {
                        returnTabToStartPage(tabId)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    if (lower.startsWith("krono://captive-portal")) {
                        loadInputInTab(tabId, CAPTIVE_PORTAL_TRIGGER_URL)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    val scheme = runCatching { android.net.Uri.parse(uriStr).scheme?.lowercase() }.getOrNull()
                    if (scheme != null && scheme !in INTERNAL_ALLOWED_SCHEMES) {
                        val fallbackUrl = if (scheme == "intent") {
                            extractIntentFallbackUrl(uriStr)
                        } else {
                            null
                        }
                        com.krono.browser.core.storage.KronoDiagnosticLogger.info(
                            "REDIRECT",
                            "Schéma externe détecté ($scheme) — délégation système",
                        )
                        _externalUriRequest.value = ExternalUriRequest(
                            uri = uriStr,
                            fallbackUrl = fallbackUrl,
                        )
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String,
                ): GeckoResult<GeckoSession> {
                    val parentTab = _state.value.tabs.firstOrNull { it.id == tabId }
                    val newTabId = createTab(
                        url = null,
                        select = true,
                        isPrivate = parentTab?.isPrivate == true,
                        sessionProfile = parentTab?.sessionProfile ?: KronoSessionProfile.SESSION_1,
                    )
                    updateTab(newTabId) {
                        it.copy(
                            url = uri,
                            title = uri.removePrefix("https://").removePrefix("http://").substringBefore("/"),
                            isStartPage = false,
                            isLoading = true,
                            progress = 15,
                        )
                    }
                    // CRITICAL GeckoView contract: onNewSession MUST return an UNOPENED GeckoSession!
                    // GeckoView opens it internally; returning an opened session crashes the app.
                    val newSession = ensureSessionOpen(
                        tabId = newTabId,
                        desktopMode = desktopMode,
                        userAgentProfile = userAgentProfile,
                        openImmediately = false,
                    )
                    return GeckoResult.fromValue(newSession)
                }

                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    if (!url.isNullOrBlank() && !url.startsWith("data:text/html")) {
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
                ): GeckoResult<String> {
                    val isOffline = com.krono.browser.core.storage.KronoDiagnosticLogger.isOffline(appContext)
                    val isCaptive = com.krono.browser.core.storage.KronoDiagnosticLogger.isCaptivePortal(appContext)
                    com.krono.browser.core.storage.KronoDiagnosticLogger.warn(
                        "NAV_ERR",
                        "Erreur ${error.code} sur ${uri ?: "url inconnue"} (offline=$isOffline, captive=$isCaptive)",
                    )
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    val errorDataUri = KronoErrorPages.buildErrorDataUri(
                        failedUrl = uri ?: _state.value.tabs.firstOrNull { it.id == tabId }?.url,
                        error = error,
                        isOffline = isOffline,
                        isCaptivePortal = isCaptive,
                    )
                    return GeckoResult.fromValue(errorDataUri)
                }
            }

            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }

                override fun onCrash(session: GeckoSession) {
                    deadSessionTabIds.add(tabId)
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    if (tabId in attachedTabIds) {
                        runCatching {
                            if (!session.isOpen) session.open(geckoRuntime)
                            deadSessionTabIds.remove(tabId)
                            val url = _state.value.tabs.firstOrNull { it.id == tabId }?.url
                            if (!url.isNullOrBlank()) {
                                updateTab(tabId) { it.copy(isLoading = true, progress = 18) }
                                session.loadUri(url)
                            }
                        }
                    }
                }

                override fun onKill(session: GeckoSession) {
                    deadSessionTabIds.add(tabId)
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    if (tabId in attachedTabIds) {
                        runCatching {
                            if (!session.isOpen) session.open(geckoRuntime)
                            deadSessionTabIds.remove(tabId)
                            val saved = savedStates[tabId]
                            val url = _state.value.tabs.firstOrNull { it.id == tabId }?.url
                            if (saved != null) {
                                updateTab(tabId) { it.copy(isLoading = true, progress = 18) }
                                session.restoreState(saved)
                            } else if (!url.isNullOrBlank()) {
                                updateTab(tabId) { it.copy(isLoading = true, progress = 18) }
                                session.loadUri(url)
                            }
                        }
                    }
                }

                override fun onContextMenu(
                    session: GeckoSession,
                    screenX: Int,
                    screenY: Int,
                    element: GeckoSession.ContentDelegate.ContextElement,
                ) {
                    val link = element.linkUri?.takeIf { it.isNotBlank() }
                    val rawMedia = element.srcUri?.takeIf { it.isNotBlank() }
                    if (link == null && rawMedia == null) return

                    // Unwrap Google Images /imgres?imgurl=... links so users get the full-res real image!
                    val unwrappedImgUrl = link?.let { l ->
                        runCatching {
                            val parsed = android.net.Uri.parse(l)
                            if (parsed.path?.contains("imgres") == true) {
                                parsed.getQueryParameter("imgurl")?.takeIf { it.startsWith("http") }
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                    val bestMedia = when {
                        unwrappedImgUrl != null -> unwrappedImgUrl
                        rawMedia != null -> rawMedia
                        else -> null
                    }

                    val mediaType = when {
                        element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE -> ContextMediaType.IMAGE
                        element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO -> ContextMediaType.VIDEO
                        element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_AUDIO -> ContextMediaType.AUDIO
                        unwrappedImgUrl != null -> ContextMediaType.IMAGE
                        else -> ContextMediaType.NONE
                    }

                    _contextMenu.value = ContextMenuRequest(
                        tabId = tabId,
                        linkUri = link,
                        mediaUri = bestMedia,
                        mediaType = mediaType,
                        title = element.title?.takeIf { it.isNotBlank() }
                            ?: element.altText?.takeIf { it.isNotBlank() },
                    )
                }

                override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                    val uri = response.uri
                    if (uri.isBlank() || uri.startsWith("blob:")) return
                    val contentDisp = response.headers["content-disposition"]
                        ?: response.headers["Content-Disposition"]
                    val extractedName = contentDisp?.let { header ->
                        Regex("filename\\*?=(?:UTF-8'')?\"?([^\";\\r\\n]+)\"?", RegexOption.IGNORE_CASE)
                            .find(header)?.groupValues?.getOrNull(1)?.trim()
                            ?.let { raw -> runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
                    }
                    _externalDownload.value = WebExternalDownloadRequest(
                        url = uri,
                        suggestedFileName = extractedName,
                    )
                }

                override fun onCloseRequest(session: GeckoSession) {
                    closeTab(tabId)
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    val isErrorPage = url.startsWith("data:text/html")
                    updateTab(tabId) {
                        if (isErrorPage) {
                            it.copy(isLoading = false, progress = 0)
                        } else {
                            it.copy(isLoading = true, progress = 18, url = url, isStartPage = false)
                        }
                    }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    updateTab(tabId) { it.copy(progress = progress.coerceIn(10, 100)) }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                    if (success) {
                        val finished = _state.value.tabs.firstOrNull { it.id == tabId }
                        if (finished != null &&
                            !finished.isStartPage &&
                            !finished.isPrivate &&
                            finished.url.isNotBlank() &&
                            !finished.url.startsWith("data:text/html")
                        ) {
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

            // Full PromptDelegate: File Upload (<input type="file">), <select> dropdowns, Alert / Confirm / Prompt
            promptDelegate = object : GeckoSession.PromptDelegate {
                override fun onFilePrompt(
                    session: GeckoSession,
                    prompt: GeckoSession.PromptDelegate.FilePrompt,
                ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                    val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                    val allowMulti = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                    val mimes = prompt.mimeTypes?.filter { it.isNotBlank() }?.ifEmpty { listOf("*/*") } ?: listOf("*/*")
                    _fileUploadRequest.value = WebFileUploadRequest(
                        allowMultiple = allowMulti,
                        mimeTypes = mimes,
                        onConfirmUris = { uris ->
                            _fileUploadRequest.value = null
                            if (uris.isEmpty()) {
                                result.complete(prompt.dismiss())
                            } else if (allowMulti) {
                                result.complete(prompt.confirm(appContext, uris.toTypedArray()))
                            } else {
                                result.complete(prompt.confirm(appContext, uris.first()))
                            }
                        },
                        onCancel = {
                            _fileUploadRequest.value = null
                            result.complete(prompt.dismiss())
                        },
                    )
                    return result
                }

                override fun onAlertPrompt(
                    session: GeckoSession,
                    prompt: GeckoSession.PromptDelegate.AlertPrompt,
                ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                    val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                    _dialogRequest.value = WebDialogRequest.Alert(
                        title = prompt.title?.ifBlank { "Information" } ?: "Information",
                        message = prompt.message ?: "",
                        onDismiss = {
                            _dialogRequest.value = null
                            result.complete(prompt.dismiss())
                        },
                    )
                    return result
                }

                override fun onButtonPrompt(
                    session: GeckoSession,
                    prompt: GeckoSession.PromptDelegate.ButtonPrompt,
                ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                    val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                    _dialogRequest.value = WebDialogRequest.Confirm(
                        title = prompt.title?.ifBlank { "Confirmation" } ?: "Confirmation",
                        message = prompt.message ?: "",
                        onConfirm = {
                            _dialogRequest.value = null
                            result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE))
                        },
                        onCancel = {
                            _dialogRequest.value = null
                            result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                        },
                    )
                    return result
                }

                override fun onTextPrompt(
                    session: GeckoSession,
                    prompt: GeckoSession.PromptDelegate.TextPrompt,
                ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                    val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                    _dialogRequest.value = WebDialogRequest.TextInput(
                        title = prompt.title?.ifBlank { "Saisie requise" } ?: "Saisie requise",
                        message = prompt.message ?: "",
                        defaultValue = prompt.defaultValue ?: "",
                        onConfirm = { text ->
                            _dialogRequest.value = null
                            result.complete(prompt.confirm(text))
                        },
                        onCancel = {
                            _dialogRequest.value = null
                            result.complete(prompt.dismiss())
                        },
                    )
                    return result
                }

                override fun onChoicePrompt(
                    session: GeckoSession,
                    prompt: GeckoSession.PromptDelegate.ChoicePrompt,
                ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                    val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                    val options = prompt.choices.map { c ->
                        WebChoiceOption(id = c.id, label = c.label, selected = c.selected)
                    }
                    _dialogRequest.value = WebDialogRequest.ChoicePicker(
                        title = prompt.title?.ifBlank { "Sélectionner une option" } ?: "Sélectionner une option",
                        options = options,
                        onSelect = { chosenId ->
                            _dialogRequest.value = null
                            result.complete(prompt.confirm(chosenId))
                        },
                        onCancel = {
                            _dialogRequest.value = null
                            result.complete(prompt.dismiss())
                        },
                    )
                    return result
                }
            }

            // Full PermissionDelegate: Site Permissions (Mic, Camera, Storage, Clipboard, Geo) & Android Runtime Permissions
            permissionDelegate = object : GeckoSession.PermissionDelegate {
                override fun onContentPermissionRequest(
                    session: GeckoSession,
                    perm: GeckoSession.PermissionDelegate.ContentPermission,
                ): GeckoResult<Int> {
                    val result = GeckoResult<Int>()
                    val host = perm.uri.removePrefix("https://").removePrefix("http://").substringBefore("/")
                    val label = when (perm.permission) {
                        GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Position géographique"
                        GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
                        GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Stockage persistant (Google Colab / Apps)"
                        GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> "Accès aux cookies / stockage tiers"
                        GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                        GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> "Lecture automatique média"
                        else -> "Autorisation du site"
                    }
                    // Auto-allow persistent storage & media autoplay for smooth Colab/YouTube UX, prompt for sensitive perms
                    if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE ||
                        perm.permission == GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS ||
                        perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE ||
                        perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE
                    ) {
                        result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        return result
                    }
                    _permissionRequest.value = WebPermissionRequest(
                        host = host.ifBlank { perm.uri },
                        permissionLabel = label,
                        onGrant = {
                            _permissionRequest.value = null
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        },
                        onDeny = {
                            _permissionRequest.value = null
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        },
                    )
                    return result
                }

                override fun onAndroidPermissionsRequest(
                    session: GeckoSession,
                    permissions: Array<out String>?,
                    callback: GeckoSession.PermissionDelegate.Callback,
                ) {
                    val list = permissions?.filter { it.isNotBlank() } ?: emptyList()
                    if (list.isEmpty()) {
                        callback.grant()
                        return
                    }
                    _androidPermissionRequest.value = AndroidRuntimePermissionRequest(
                        permissions = list,
                        onResult = { granted ->
                            _androidPermissionRequest.value = null
                            if (granted) callback.grant() else callback.reject()
                        },
                    )
                }
            }
        }

        if (openImmediately && !session.isOpen) {
            session.open(geckoRuntime)
        }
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
        val nonPrivate = current.tabs.filterNot { it.isPrivate }
        if (nonPrivate.isEmpty()) return
        storage?.saveTabs(
            tabs = nonPrivate.map { tab ->
                PersistedTabRecord(
                    id = tab.id,
                    url = tab.url,
                    title = tab.title,
                    isDesktopMode = tab.isDesktopMode,
                    isPinned = tab.isPinned,
                    isStartPage = tab.isStartPage,
                )
            },
            selectedTabId = current.selectedTabId.takeIf { id -> nonPrivate.any { it.id == id } } ?: nonPrivate.first().id,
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
        const val CAPTIVE_PORTAL_TRIGGER_URL = "http://connectivitycheck.gstatic.com/generate_204"
        private val INTERNAL_ALLOWED_SCHEMES = setOf(
            "http",
            "https",
            "about",
            "data",
            "blob",
            "file",
            "moz-extension",
            "resource",
            "chrome",
            "javascript",
        )

        private fun extractIntentFallbackUrl(intentUri: String): String? = runCatching {
            val parsed = android.content.Intent.parseUri(intentUri, android.content.Intent.URI_INTENT_SCHEME)
            parsed.getStringExtra("browser_fallback_url")?.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
        }.getOrNull()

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
