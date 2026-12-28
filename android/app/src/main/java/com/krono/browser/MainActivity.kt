package com.krono.browser

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.designsystem.KronoTheme
import com.krono.browser.core.designsystem.KronoType
import com.krono.browser.core.downloader.DownloadStatus
import com.krono.browser.core.downloader.DownloadTaskItem
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.engine.KronoTab
import com.krono.browser.core.engine.SplitPane
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.runtime.BatteryOptimizationHelper
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.runtime.RuntimeTelemetry
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.core.storage.SpeedDialBookmark
import com.krono.browser.feature.ai.AiAssistantSheetContent
import com.krono.browser.feature.ai.KronoAiManager
import com.krono.browser.feature.downloads.DownloadsSheetContent
import com.krono.browser.feature.extensions.ExtensionsSheetContent
import com.krono.browser.feature.tabs.TabManagerSheetContent
import com.krono.browser.feature.tasks.TaskControlSheetContent
import org.mozilla.geckoview.GeckoView

private enum class ActiveSheet {
    NONE,
    TABS,
    TASKS,
    EXTENSIONS,
    DOWNLOADS,
    AI,
}

class MainActivity : ComponentActivity() {

    private lateinit var engineManager: KronoEngineManager
    private var isBatteryExempt by mutableStateOf(false)
    private var wakeLockDesired by mutableStateOf(false)
    private var darkThemeOverride by mutableStateOf<Boolean?>(null)
    private var pendingPinTabId: String? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingPinTabId?.let { tabId ->
            pendingPinTabId = null
            togglePinAndSyncService(tabId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engineManager = (application as KronoApplication).engineManager
        refreshLocalRuntimeState()

        setContent {
            val systemDark = isSystemInDarkTheme()
            val isDark = darkThemeOverride ?: systemDark

            KronoTheme(darkTheme = isDark) {
                val app = application as KronoApplication
                val browserState by engineManager.state.collectAsStateWithLifecycle()
                val runtimeMetrics by RuntimeTelemetry.metrics.collectAsStateWithLifecycle()

                LaunchedEffect(runtimeMetrics.isServiceRunning) {
                    if (!runtimeMetrics.isServiceRunning && browserState.pinnedCount > 0) {
                        engineManager.unpinAllLongTasks()
                    }
                }

                KronoBrowserShell(
                    engineManager = engineManager,
                    storageRepository = app.storageRepository,
                    extensionManagerProvider = { app.extensionManager },
                    downloadEngineProvider = { app.downloadEngine },
                    aiManagerProvider = { app.aiManager },
                    browserState = browserState,
                    runtimeMetrics = runtimeMetrics,
                    isBatteryExempt = isBatteryExempt,
                    wakeLockDesired = wakeLockDesired,
                    isDarkTheme = isDark,
                    onToggleTheme = { darkThemeOverride = !isDark },
                    onTogglePinTab = { tabId -> requestTogglePinTab(tabId) },
                    onToggleWakeLock = { enabled ->
                        wakeLockDesired = enabled
                        if (runtimeMetrics.isServiceRunning) {
                            KronoForegroundService.setWakeLock(this, enabled)
                        }
                    },
                    onRequestBatteryExemption = { openBatteryOptimizationSettings() },
                    onReleaseAllTasks = {
                        engineManager.unpinAllLongTasks()
                        KronoForegroundService.stop(this)
                    },
                    onCloseTab = { tabId ->
                        engineManager.closeTab(tabId)
                        KronoForegroundService.sync(
                            context = this,
                            pinnedTaskCount = engineManager.state.value.pinnedCount,
                            enableWakeLock = wakeLockDesired,
                        )
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        engineManager.onHostForegroundChanged(true)
        refreshLocalRuntimeState()
    }

    override fun onStop() {
        super.onStop()
        engineManager.onHostForegroundChanged(false)
    }

    private fun refreshLocalRuntimeState() {
        isBatteryExempt = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(this)
        val current = RuntimeTelemetry.metrics.value
        if (!current.isServiceRunning) {
            RuntimeTelemetry.sampleSystemMetrics(
                context = this,
                isServiceRunning = false,
                isWakeLockHeld = false,
                pinnedTaskCount = engineManager.state.value.pinnedCount,
                uptimeSeconds = 0L,
                initialBatteryPercent = null,
            )
        }
    }

    private fun requestTogglePinTab(tabId: String) {
        val target = engineManager.state.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (!target.isPinned && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingPinTabId = tabId
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        togglePinAndSyncService(tabId)
    }

    private fun togglePinAndSyncService(tabId: String) {
        val pinnedCount = engineManager.togglePinLongTask(tabId)
        KronoForegroundService.sync(
            context = this,
            pinnedTaskCount = pinnedCount,
            enableWakeLock = wakeLockDesired,
        )
    }

    private fun openBatteryOptimizationSettings() {
        try {
            startActivity(BatteryOptimizationHelper.createRequestExemptionIntent(this))
        } catch (_: Throwable) {
            startActivity(BatteryOptimizationHelper.createBatterySettingsFallbackIntent())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KronoBrowserShell(
    engineManager: KronoEngineManager,
    storageRepository: KronoStorageRepository,
    extensionManagerProvider: () -> KronoExtensionManager,
    downloadEngineProvider: () -> KronoDownloadEngine,
    aiManagerProvider: () -> KronoAiManager,
    browserState: KronoBrowserState,
    runtimeMetrics: RuntimeMetrics,
    isBatteryExempt: Boolean,
    wakeLockDesired: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onTogglePinTab: (String) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onReleaseAllTasks: () -> Unit,
    onCloseTab: (String) -> Unit,
) {
    val focusedTab = browserState.focusedTab
    val dlEngine = remember { downloadEngineProvider() }
    val downloads by dlEngine.downloads.collectAsStateWithLifecycle()
    val activeDownload = downloads.firstOrNull {
        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PAUSED
    }

    var bookmarks by remember { mutableStateOf(storageRepository.loadBookmarks()) }
    var recentHistory by remember(browserState.tabs) { mutableStateOf(storageRepository.loadHistory()) }

    val onAddCustomBookmark: (String, String) -> Unit = { label, rawUrl ->
        val normalized = KronoEngineManager.normalizeInputToUrl(rawUrl)
        val badge = label.trim().take(2).uppercase().ifBlank { "W" }
        val updated = bookmarks + SpeedDialBookmark(
            label = label,
            badge = badge,
            url = normalized,
            colorHex = 0xFF3B82F6L,
        )
        bookmarks = updated
        storageRepository.saveBookmarks(updated)
    }

    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var urlDraft by remember(focusedTab?.id, focusedTab?.url) {
        mutableStateOf(focusedTab?.url ?: "")
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = activeSheet != ActiveSheet.NONE || isEditingUrl || focusedTab?.canGoBack == true) {
        when {
            activeSheet != ActiveSheet.NONE -> activeSheet = ActiveSheet.NONE
            isEditingUrl -> {
                isEditingUrl = false
                focusManager.clearFocus()
            }
            focusedTab?.canGoBack == true -> engineManager.goBackFocusedTab()
        }
    }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            focusRequester.requestFocus()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(KronoColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        color = KronoColors.Canvas,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Single-Pane OR Dual-Pane Internal Split-Screen Viewport
            if (browserState.isSplitScreen) {
                SplitScreenViewport(
                    engineManager = engineManager,
                    browserState = browserState,
                    runtimeMetrics = runtimeMetrics,
                    activeDownload = activeDownload,
                    bookmarks = bookmarks,
                    recentHistory = recentHistory,
                    onAddBookmark = onAddCustomBookmark,
                    onFocusPane = { pane -> engineManager.setActivePane(pane) },
                    onSwapPanes = { engineManager.swapSplitPanes() },
                    onExitSplit = { engineManager.exitSplitScreen() },
                    onRatioChange = { ratio -> engineManager.setSplitRatio(ratio) },
                    onOpenDownloads = { activeSheet = ActiveSheet.DOWNLOADS },
                    onFocusOmnibarForPane = { pane ->
                        engineManager.setActivePane(pane)
                        urlDraft = ""
                        isEditingUrl = true
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 78.dp),
                )
            } else {
                val primary = browserState.selectedTab
                if (primary == null || primary.isStartPage) {
                    KronoStartPage(
                        browserState = browserState,
                        metrics = runtimeMetrics,
                        activeDownload = activeDownload,
                        bookmarks = bookmarks,
                        recentHistory = recentHistory,
                        onAddBookmark = onAddCustomBookmark,
                        onOpenWorkspace = { url, desktopMode ->
                            if (desktopMode && primary != null && !primary.isDesktopMode) {
                                engineManager.toggleDesktopMode(primary.id)
                            }
                            engineManager.loadInputInFocusedTab(url)
                        },
                        onSelectPinnedTab = { tabId -> engineManager.selectTab(tabId) },
                        onOpenDownloads = { activeSheet = ActiveSheet.DOWNLOADS },
                        onFocusOmnibar = {
                            urlDraft = ""
                            isEditingUrl = true
                        },
                    )
                } else {
                    GeckoViewHost(
                        engineManager = engineManager,
                        tabId = primary.id,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 76.dp),
                    )
                }
            }

            // 2. Top thin progress indicator when focused tab is loading
            if (focusedTab?.isLoading == true) {
                LinearProgressIndicator(
                    progress = { (focusedTab.progress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .align(Alignment.TopCenter),
                    color = KronoColors.ChronoAmber,
                    trackColor = Color.Transparent,
                )
            }

            // 3. Flagship v2 Floating Pill Bottom Toolbar
            FloatingPillBottomToolbar(
                selectedTab = focusedTab,
                totalTabCount = browserState.tabs.size,
                pinnedCount = browserState.pinnedCount,
                isSplitScreen = browserState.isSplitScreen,
                activePane = browserState.activePane,
                isEditingUrl = isEditingUrl,
                urlDraft = urlDraft,
                focusRequester = focusRequester,
                onUrlDraftChange = { urlDraft = it },
                onStartEditingUrl = {
                    urlDraft = focusedTab?.url ?: ""
                    isEditingUrl = true
                },
                onSubmitUrl = {
                    isEditingUrl = false
                    focusManager.clearFocus()
                    engineManager.loadInputInFocusedTab(urlDraft)
                },
                onCancelEditUrl = {
                    isEditingUrl = false
                    focusManager.clearFocus()
                },
                onReloadOrStop = {
                    if (focusedTab?.isLoading == true) engineManager.stopFocusedTab()
                    else engineManager.reloadFocusedTab()
                },
                onTogglePinCurrent = {
                    focusedTab?.let { if (!it.isStartPage) onTogglePinTab(it.id) }
                },
                onOpenTabs = { activeSheet = ActiveSheet.TABS },
                onOpenTools = { activeSheet = ActiveSheet.TASKS },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }

    if (activeSheet != ActiveSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = if (activeSheet == ActiveSheet.TABS) KronoColors.Canvas else KronoColors.Surface,
            shape = RoundedCornerShape(topStart = KronoRadii.Sheet, topEnd = KronoRadii.Sheet),
            dragHandle = null,
        ) {
            when (activeSheet) {
                ActiveSheet.TABS -> TabManagerSheetContent(
                    browserState = browserState,
                    onSelectTab = { tabId ->
                        engineManager.selectTab(tabId)
                        activeSheet = ActiveSheet.NONE
                    },
                    onCloseTab = onCloseTab,
                    onTogglePinTab = onTogglePinTab,
                    onFreezeTab = { tabId -> engineManager.freezeTab(tabId) },
                    onFreezeAllBackground = { engineManager.freezeAllNonPinnedBackgroundTabs() },
                    onNewTab = {
                        engineManager.createTab(url = null, select = true)
                        activeSheet = ActiveSheet.NONE
                    },
                )
                ActiveSheet.TASKS -> TaskControlSheetContent(
                    browserState = browserState,
                    metrics = runtimeMetrics,
                    activeDownloadCount = downloads.count { it.status == DownloadStatus.RUNNING },
                    wakeLockEnabled = wakeLockDesired,
                    isBatteryExempt = isBatteryExempt,
                    isDarkTheme = isDarkTheme,
                    onTogglePinCurrentTab = {
                        focusedTab?.let { if (!it.isStartPage) onTogglePinTab(it.id) }
                    },
                    onToggleSplitScreen = {
                        engineManager.toggleSplitScreen()
                        activeSheet = ActiveSheet.NONE
                    },
                    onToggleWakeLock = onToggleWakeLock,
                    onRequestBatteryExemption = onRequestBatteryExemption,
                    onToggleDesktopModeCurrentTab = {
                        focusedTab?.let { engineManager.toggleDesktopMode(it.id) }
                    },
                    onToggleTheme = onToggleTheme,
                    onOpenExtensions = { activeSheet = ActiveSheet.EXTENSIONS },
                    onOpenDownloads = { activeSheet = ActiveSheet.DOWNLOADS },
                    onOpenAi = { activeSheet = ActiveSheet.AI },
                    onReleaseAllTasks = onReleaseAllTasks,
                )
                ActiveSheet.EXTENSIONS -> {
                    val extManager = remember { extensionManagerProvider() }
                    val extState by extManager.state.collectAsStateWithLifecycle()
                    ExtensionsSheetContent(
                        uiState = extState,
                        onInstallUrl = { url -> extManager.installFromUrl(url) },
                        onToggleEnabled = { id, enabled -> extManager.setEnabled(id, enabled) },
                        onUninstall = { id -> extManager.uninstall(id) },
                    )
                }
                ActiveSheet.DOWNLOADS -> {
                    DownloadsSheetContent(
                        downloads = downloads,
                        onStartDownload = { url, segs -> dlEngine.enqueue(url, segs) },
                        onPause = { id -> dlEngine.pause(id) },
                        onResume = { id -> dlEngine.resume(id) },
                        onRemove = { id -> dlEngine.remove(id) },
                    )
                }
                ActiveSheet.AI -> {
                    val aiManager = remember { aiManagerProvider() }
                    val aiState by aiManager.state.collectAsStateWithLifecycle()
                    AiAssistantSheetContent(
                        uiState = aiState,
                        activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
                        activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                        onSendPrompt = { prompt ->
                            aiManager.sendPrompt(
                                userPrompt = prompt,
                                activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
                                activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                            )
                        },
                        onSaveConfig = { provider, key, model, endpoint ->
                            aiManager.updateConfig(provider, key, model, endpoint)
                        },
                        onClearChat = { aiManager.clearConversation() },
                    )
                }
                ActiveSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun SplitScreenViewport(
    engineManager: KronoEngineManager,
    browserState: KronoBrowserState,
    runtimeMetrics: RuntimeMetrics,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onAddBookmark: (String, String) -> Unit,
    onFocusPane: (SplitPane) -> Unit,
    onSwapPanes: () -> Unit,
    onExitSplit: () -> Unit,
    onRatioChange: (Float) -> Unit,
    onOpenDownloads: () -> Unit,
    onFocusOmnibarForPane: (SplitPane) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryTab = browserState.selectedTab
    val secondaryTab = browserState.secondaryTab
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Pane (PRIMARY)
            SplitPaneContainer(
                pane = SplitPane.PRIMARY,
                tab = primaryTab,
                isFocused = browserState.activePane == SplitPane.PRIMARY,
                engineManager = engineManager,
                browserState = browserState,
                runtimeMetrics = runtimeMetrics,
                activeDownload = activeDownload,
                bookmarks = bookmarks,
                recentHistory = recentHistory,
                onAddBookmark = onAddBookmark,
                onFocus = { onFocusPane(SplitPane.PRIMARY) },
                onOpenDownloads = onOpenDownloads,
                onFocusOmnibar = { onFocusOmnibarForPane(SplitPane.PRIMARY) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(browserState.splitRatio),
            )

            // Draggable Split Handle + Swap / Exit Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(KronoColors.Surface)
                    .pointerInput(totalHeightPx, browserState.splitRatio) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaRatio = dragAmount / totalHeightPx
                            onRatioChange(browserState.splitRatio + deltaRatio)
                        }
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onSwapPanes, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = "Inverser les volets",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(KronoColors.HairlineStrong),
                )

                IconButton(onClick = onExitSplit, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Quitter l'écran partagé",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            // Bottom Pane (SECONDARY)
            SplitPaneContainer(
                pane = SplitPane.SECONDARY,
                tab = secondaryTab,
                isFocused = browserState.activePane == SplitPane.SECONDARY,
                engineManager = engineManager,
                browserState = browserState,
                runtimeMetrics = runtimeMetrics,
                activeDownload = activeDownload,
                bookmarks = bookmarks,
                recentHistory = recentHistory,
                onAddBookmark = onAddBookmark,
                onFocus = { onFocusPane(SplitPane.SECONDARY) },
                onOpenDownloads = onOpenDownloads,
                onFocusOmnibar = { onFocusOmnibarForPane(SplitPane.SECONDARY) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - browserState.splitRatio),
            )
        }
    }
}

@Composable
private fun SplitPaneContainer(
    pane: SplitPane,
    tab: KronoTab?,
    isFocused: Boolean,
    engineManager: KronoEngineManager,
    browserState: KronoBrowserState,
    runtimeMetrics: RuntimeMetrics,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onAddBookmark: (String, String) -> Unit,
    onFocus: () -> Unit,
    onOpenDownloads: () -> Unit,
    onFocusOmnibar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (isFocused) KronoColors.ChronoAmber else KronoColors.Hairline

    Column(
        modifier = modifier
            .border(if (isFocused) 1.5.dp else 0.5.dp, accent),
    ) {
        // Compact Pane Header Bar (tap to focus this pane)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(if (isFocused) KronoColors.SurfaceElevated else KronoColors.Surface)
                .clickable(onClick = onFocus)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) KronoColors.ChronoAmber else KronoColors.InkMuted),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${if (pane == SplitPane.PRIMARY) "HAUT" else "BAS"} • ${tab?.displayHost ?: "krono://start"}",
                    style = KronoType.MonoData.copy(fontSize = 10.5.sp),
                    color = if (isFocused) KronoColors.InkPrimary else KronoColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tab?.isPinned == true) {
                Text(
                    text = "⚡",
                    fontSize = 11.sp,
                    color = KronoColors.ChronoAmber,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (tab == null || tab.isStartPage) {
                KronoStartPage(
                    browserState = browserState,
                    metrics = runtimeMetrics,
                    activeDownload = activeDownload,
                    bookmarks = bookmarks,
                    recentHistory = recentHistory,
                    onAddBookmark = onAddBookmark,
                    onOpenWorkspace = { url, desktopMode ->
                        onFocus()
                        if (desktopMode && tab != null && !tab.isDesktopMode) {
                            engineManager.toggleDesktopMode(tab.id)
                        }
                        if (tab != null) {
                            engineManager.loadInputInTab(tab.id, url)
                        }
                    },
                    onSelectPinnedTab = { tabId ->
                        onFocus()
                        engineManager.selectTab(tabId)
                    },
                    onOpenDownloads = onOpenDownloads,
                    onFocusOmnibar = onFocusOmnibar,
                )
            } else {
                GeckoViewHost(
                    engineManager = engineManager,
                    tabId = tab.id,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun FloatingPillBottomToolbar(
    selectedTab: KronoTab?,
    totalTabCount: Int,
    pinnedCount: Int,
    isSplitScreen: Boolean,
    activePane: SplitPane,
    isEditingUrl: Boolean,
    urlDraft: String,
    focusRequester: FocusRequester,
    onUrlDraftChange: (String) -> Unit,
    onStartEditingUrl: () -> Unit,
    onSubmitUrl: () -> Unit,
    onCancelEditUrl: () -> Unit,
    onReloadOrStop: () -> Unit,
    onTogglePinCurrent: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPinned = selectedTab?.isPinned == true
    val isStartPage = selectedTab == null || selectedTab.isStartPage
    val pillBorder = when {
        isEditingUrl -> KronoColors.ChronoAmber
        isPinned -> KronoColors.ChronoAmber.copy(alpha = 0.65f)
        isSplitScreen -> KronoColors.FrozenIce.copy(alpha = 0.65f)
        else -> KronoColors.HairlineStrong
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .shadow(14.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.Glass)
                .border(1.dp, pillBorder, RoundedCornerShape(KronoRadii.Pill))
                .clickable(enabled = !isEditingUrl, onClick = onStartEditingUrl)
                .padding(start = 15.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isEditingUrl) {
                BasicTextField(
                    value = urlDraft,
                    onValueChange = onUrlDraftChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = KronoColors.InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmitUrl() }),
                    decorationBox = { inner ->
                        if (urlDraft.isEmpty()) {
                            Text(
                                text = "Rechercher ou URL…",
                                fontSize = 14.sp,
                                color = KronoColors.InkMuted,
                            )
                        }
                        inner()
                    },
                )
                IconButton(onClick = onCancelEditUrl, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Annuler",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = if (isPinned) KronoColors.ChronoAmber else KronoColors.InkMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(9.dp))
                val prefix = if (isSplitScreen) {
                    if (activePane == SplitPane.PRIMARY) "[H] " else "[B] "
                } else {
                    ""
                }
                Text(
                    text = if (isStartPage) "${prefix}Rechercher ou URL…" else "$prefix${selectedTab.displayHost}",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isStartPage) KronoColors.InkMuted else KronoColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (!isStartPage) {
                    IconButton(onClick = onTogglePinCurrent, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = "Mode Tâche Longue",
                            tint = if (isPinned) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onReloadOrStop, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (selectedTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = "Recharger",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenTabs),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(23.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .border(
                                1.8.dp,
                                if (pinnedCount > 0) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                                RoundedCornerShape(7.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = totalTabCount.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = KronoColors.InkPrimary,
                        )
                    }
                }
            }
        }

        if (!isEditingUrl) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(14.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(KronoColors.Glass)
                    .border(
                        1.dp,
                        if (isSplitScreen) KronoColors.FrozenIce.copy(alpha = 0.7f) else KronoColors.HairlineStrong,
                        CircleShape,
                    )
                    .clickable(onClick = onOpenTools),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.GridView,
                    contentDescription = "Outils Krono",
                    tint = when {
                        isSplitScreen -> KronoColors.FrozenIce
                        pinnedCount > 0 -> KronoColors.ChronoAmber
                        else -> KronoColors.InkPrimary
                    },
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun GeckoViewHost(
    engineManager: KronoEngineManager,
    tabId: String,
    modifier: Modifier = Modifier,
) {
    var viewRef by remember { mutableStateOf<GeckoView?>(null) }

    DisposableEffect(engineManager) {
        onDispose {
            viewRef?.let { engineManager.detachFromView(it) }
        }
    }

    AndroidView(
        modifier = modifier.background(Color.Black),
        factory = { context ->
            GeckoView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                engineManager.attachTabToView(tabId, this)
                viewRef = this
            }
        },
        update = { view ->
            engineManager.attachTabToView(tabId, view)
        },
    )
}
