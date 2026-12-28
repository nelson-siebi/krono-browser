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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoBrowserState
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.engine.KronoTab
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.runtime.BatteryOptimizationHelper
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.runtime.RuntimeTelemetry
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
}

class MainActivity : ComponentActivity() {

    private lateinit var engineManager: KronoEngineManager
    private var isBatteryExempt by mutableStateOf(false)
    private var wakeLockDesired by mutableStateOf(false)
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
            KronoTheme {
                val app = application as KronoApplication
                val browserState by engineManager.state.collectAsStateWithLifecycle()
                val runtimeMetrics by RuntimeTelemetry.metrics.collectAsStateWithLifecycle()

                // If user stopped the ForegroundService from the Android notification, unpin all tabs
                LaunchedEffect(runtimeMetrics.isServiceRunning) {
                    if (!runtimeMetrics.isServiceRunning && browserState.pinnedCount > 0) {
                        engineManager.unpinAllLongTasks()
                    }
                }

                KronoBrowserShell(
                    engineManager = engineManager,
                    extensionManagerProvider = { app.extensionManager },
                    downloadEngineProvider = { app.downloadEngine },
                    browserState = browserState,
                    runtimeMetrics = runtimeMetrics,
                    isBatteryExempt = isBatteryExempt,
                    wakeLockDesired = wakeLockDesired,
                    onTogglePinTab = { tabId ->
                        requestTogglePinTab(tabId)
                    },
                    onToggleWakeLock = { enabled ->
                        wakeLockDesired = enabled
                        if (runtimeMetrics.isServiceRunning) {
                            KronoForegroundService.setWakeLock(this, enabled)
                        }
                    },
                    onRequestBatteryExemption = {
                        openBatteryOptimizationSettings()
                    },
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
    extensionManagerProvider: () -> KronoExtensionManager,
    downloadEngineProvider: () -> KronoDownloadEngine,
    browserState: KronoBrowserState,
    runtimeMetrics: RuntimeMetrics,
    isBatteryExempt: Boolean,
    wakeLockDesired: Boolean,
    onTogglePinTab: (String) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onReleaseAllTasks: () -> Unit,
    onCloseTab: (String) -> Unit,
) {
    val selectedTab = browserState.selectedTab
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var urlDraft by remember(selectedTab?.id, selectedTab?.url) {
        mutableStateOf(selectedTab?.url ?: "")
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = activeSheet != ActiveSheet.NONE || isEditingUrl || selectedTab?.canGoBack == true) {
        when {
            activeSheet != ActiveSheet.NONE -> activeSheet = ActiveSheet.NONE
            isEditingUrl -> {
                isEditingUrl = false
                focusManager.clearFocus()
            }
            selectedTab?.canGoBack == true -> engineManager.goBackSelectedTab()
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
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Flush Full-Bleed Viewport (Start Page OR GeckoView)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (selectedTab == null || selectedTab.isStartPage) {
                    KronoStartPage(
                        browserState = browserState,
                        metrics = runtimeMetrics,
                        onOpenWorkspace = { url, desktopMode ->
                            if (desktopMode && selectedTab != null && !selectedTab.isDesktopMode) {
                                engineManager.toggleDesktopMode(selectedTab.id)
                            }
                            engineManager.loadInputInSelectedTab(url)
                        },
                        onFocusOmnibar = {
                            urlDraft = ""
                            isEditingUrl = true
                        },
                    )
                } else {
                    GeckoViewHost(
                        engineManager = engineManager,
                        selectedTabId = selectedTab.id,
                    )
                }
            }

            // 2. Thin 2dp Loading Progress Rail
            if (selectedTab?.isLoading == true) {
                LinearProgressIndicator(
                    progress = { (selectedTab.progress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = KronoColors.ChronoAmber,
                    trackColor = KronoColors.Surface,
                )
            } else {
                HorizontalDivider(thickness = 1.dp, color = KronoColors.Hairline)
            }

            // 3. Thumb-First Bottom Chronometer Dock
            BottomChronometerDock(
                selectedTab = selectedTab,
                totalTabCount = browserState.tabs.size,
                pinnedCount = browserState.pinnedCount,
                isEditingUrl = isEditingUrl,
                urlDraft = urlDraft,
                focusRequester = focusRequester,
                onUrlDraftChange = { urlDraft = it },
                onStartEditingUrl = {
                    urlDraft = selectedTab?.url ?: ""
                    isEditingUrl = true
                },
                onSubmitUrl = {
                    isEditingUrl = false
                    focusManager.clearFocus()
                    engineManager.loadInputInSelectedTab(urlDraft)
                },
                onCancelEditUrl = {
                    isEditingUrl = false
                    focusManager.clearFocus()
                },
                onBack = { engineManager.goBackSelectedTab() },
                onReloadOrStop = {
                    if (selectedTab?.isLoading == true) engineManager.stopSelectedTab()
                    else engineManager.reloadSelectedTab()
                },
                onTogglePinCurrent = {
                    selectedTab?.let { if (!it.isStartPage) onTogglePinTab(it.id) }
                },
                onOpenTabs = { activeSheet = ActiveSheet.TABS },
                onOpenTasks = { activeSheet = ActiveSheet.TASKS },
            )
        }
    }

    if (activeSheet != ActiveSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = KronoColors.Surface,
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
                    wakeLockEnabled = wakeLockDesired,
                    isBatteryExempt = isBatteryExempt,
                    onToggleWakeLock = onToggleWakeLock,
                    onRequestBatteryExemption = onRequestBatteryExemption,
                    onToggleDesktopModeCurrentTab = {
                        selectedTab?.let { engineManager.toggleDesktopMode(it.id) }
                    },
                    onOpenExtensions = { activeSheet = ActiveSheet.EXTENSIONS },
                    onOpenDownloads = { activeSheet = ActiveSheet.DOWNLOADS },
                    onSelectPinnedTab = { tabId ->
                        engineManager.selectTab(tabId)
                        activeSheet = ActiveSheet.NONE
                    },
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
                    val dlEngine = remember { downloadEngineProvider() }
                    val downloads by dlEngine.downloads.collectAsStateWithLifecycle()
                    DownloadsSheetContent(
                        downloads = downloads,
                        onStartDownload = { url, segs -> dlEngine.enqueue(url, segs) },
                        onPause = { id -> dlEngine.pause(id) },
                        onResume = { id -> dlEngine.resume(id) },
                        onRemove = { id -> dlEngine.remove(id) },
                    )
                }
                ActiveSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun BottomChronometerDock(
    selectedTab: KronoTab?,
    totalTabCount: Int,
    pinnedCount: Int,
    isEditingUrl: Boolean,
    urlDraft: String,
    focusRequester: FocusRequester,
    onUrlDraftChange: (String) -> Unit,
    onStartEditingUrl: () -> Unit,
    onSubmitUrl: () -> Unit,
    onCancelEditUrl: () -> Unit,
    onBack: () -> Unit,
    onReloadOrStop: () -> Unit,
    onTogglePinCurrent: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenTasks: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(KronoColors.Surface)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!isEditingUrl) {
            IconButton(
                onClick = onBack,
                enabled = selectedTab?.canGoBack == true,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Retour",
                    tint = if (selectedTab?.canGoBack == true) KronoColors.InkPrimary else KronoColors.InkMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // Omnibar Pill
        val isPinned = selectedTab?.isPinned == true
        val omnibarBorder = when {
            isEditingUrl -> KronoColors.ChronoAmber
            isPinned -> KronoColors.ChronoAmber.copy(alpha = 0.6f)
            else -> KronoColors.HairlineStrong
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(KronoRadii.Surface))
                .background(KronoColors.SurfaceElevated)
                .border(1.dp, omnibarBorder, RoundedCornerShape(KronoRadii.Surface))
                .clickable(enabled = !isEditingUrl, onClick = onStartEditingUrl)
                .padding(horizontal = 12.dp),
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
                    ),
                    cursorBrush = SolidColor(KronoColors.ChronoAmber),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmitUrl() }),
                )
                IconButton(onClick = onCancelEditUrl, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Annuler",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                Text(
                    text = selectedTab?.displayHost ?: "krono://start",
                    style = KronoType.MonoData.copy(fontSize = 12.5.sp),
                    color = if (selectedTab?.isStartPage == true) KronoColors.InkMuted else KronoColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selectedTab != null && !selectedTab.isStartPage) {
                    IconButton(onClick = onReloadOrStop, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (selectedTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = "Recharger",
                            tint = KronoColors.InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        if (!isEditingUrl) {
            // 1-Tap Long-Task Pin Toggle
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(if (isPinned) KronoColors.ChronoAmberDim else KronoColors.SurfaceElevated)
                    .border(
                        1.dp,
                        if (isPinned) KronoColors.ChronoAmber else KronoColors.Hairline,
                        RoundedCornerShape(KronoRadii.Control),
                    )
                    .clickable(enabled = selectedTab != null && !selectedTab.isStartPage, onClick = onTogglePinCurrent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Mode Tâche Longue",
                    tint = when {
                        isPinned -> KronoColors.ChronoAmber
                        selectedTab?.isStartPage == true -> KronoColors.InkMuted.copy(alpha = 0.45f)
                        else -> KronoColors.InkSecondary
                    },
                    modifier = Modifier.size(19.dp),
                )
            }

            // Tab Counter Badge (Tabular Monospace)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                    .clickable(onClick = onOpenTabs),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = totalTabCount.toString(),
                    style = KronoType.MonoData.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                    color = KronoColors.InkPrimary,
                )
                if (pinnedCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(KronoColors.ChronoAmber),
                    )
                }
            }

            // Task & Runtime Control Center
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(KronoRadii.Control))
                    .background(KronoColors.SurfaceElevated)
                    .border(1.dp, KronoColors.Hairline, RoundedCornerShape(KronoRadii.Control))
                    .clickable(onClick = onOpenTasks),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Centre de contrôle",
                    tint = if (pinnedCount > 0) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun GeckoViewHost(
    engineManager: KronoEngineManager,
    selectedTabId: String,
) {
    var viewRef by remember { mutableStateOf<GeckoView?>(null) }

    DisposableEffect(engineManager) {
        onDispose {
            // Release visual surface only; keep all open GeckoSessions alive in KronoEngineManager
            viewRef?.let { engineManager.detachFromView(it) }
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        factory = { context ->
            GeckoView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                engineManager.attachSelectedToView(this)
                viewRef = this
            }
        },
        update = { view ->
            // Re-bind whenever the selected tab changes
            selectedTabId.length // ensure Compose tracks selectedTabId
            engineManager.attachSelectedToView(view)
        },
    )
}
