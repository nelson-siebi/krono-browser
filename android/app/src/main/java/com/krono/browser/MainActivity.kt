package com.krono.browser

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.FrameLayout
import android.widget.Toast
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WifiLock
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.krono.browser.core.engine.WebFileUploadRequest
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.runtime.BatteryOptimizationHelper
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.runtime.RuntimeMetrics
import com.krono.browser.core.runtime.RuntimeTelemetry
import androidx.compose.material.icons.rounded.GraphicEq
import com.krono.browser.core.storage.HistoryEntry
import com.krono.browser.core.storage.KronoDiagnosticLogger
import com.krono.browser.core.storage.KronoSettings
import com.krono.browser.core.storage.KronoSettingsRepository
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.core.storage.SearchEngine
import com.krono.browser.core.storage.SpeedDialBookmark
import com.krono.browser.core.storage.ThemePreference
import com.krono.browser.feature.ai.AiAssistantSheetContent
import com.krono.browser.feature.ai.AiOpenTabContext
import com.krono.browser.feature.ai.AiPageState
import com.krono.browser.feature.ai.KronoAiManager
import com.krono.browser.feature.downloads.DownloadsSheetContent
import com.krono.browser.feature.extensions.ExtensionsSheetContent
import com.krono.browser.feature.izydownloader.IzyDownloaderManager
import com.krono.browser.feature.izydownloader.IzyDownloaderPageContent
import com.krono.browser.feature.tabs.TabManagerSheetContent
import com.krono.browser.feature.tasks.TaskControlSheetContent
import org.mozilla.geckoview.GeckoView
import java.io.File

private enum class KronoPageRoute {
    BROWSER,
    SETTINGS,
    HISTORY,
    DOWNLOADS,
    IZY_DOWNLOADER,
    EXTENSIONS,
    AI,
}

private enum class ActiveSheet {
    NONE,
    TABS,
    TOOLS,
}

open class MainActivity : ComponentActivity() {

    open val defaultSessionProfile: com.krono.browser.core.engine.KronoSessionProfile
        get() = com.krono.browser.core.engine.KronoSessionProfile.SESSION_1

    private lateinit var engineManager: KronoEngineManager
    private lateinit var settingsRepository: KronoSettingsRepository
    private var isBatteryExempt by mutableStateOf(false)
    private var wakeLockDesired by mutableStateOf(false)
    private var pendingPinTabId: String? = null
    private var pendingFileUploadCallback: ((List<Uri>) -> Unit)? = null
    private var pendingRuntimePermCallback: ((Boolean) -> Unit)? = null
    private var pendingAudioPermCallback: (() -> Unit)? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingPinTabId?.let { tabId ->
            pendingPinTabId = null
            togglePinAndSyncService(tabId)
        }
    }

    private val singleFileUploadLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val cb = pendingFileUploadCallback
        pendingFileUploadCallback = null
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            cb?.invoke(listOf(uri))
        } else {
            cb?.invoke(emptyList())
        }
    }

    private val multiFileUploadLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val cb = pendingFileUploadCallback
        pendingFileUploadCallback = null
        uris.forEach { uri ->
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        cb?.invoke(uris)
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val cb = pendingRuntimePermCallback
        pendingRuntimePermCallback = null
        cb?.invoke(results.values.all { it })
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val cb = pendingAudioPermCallback
        pendingAudioPermCallback = null
        if (granted) {
            cb?.invoke()
        } else {
            Toast.makeText(this, "Autorisez le micro pour parler à Krono IA", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val app = application as KronoApplication
        engineManager = app.engineManager
        engineManager.attachActivity(this)
        settingsRepository = app.settingsRepository
        wakeLockDesired = settingsRepository.settings.value.wakeLockByDefault
        refreshLocalRuntimeState()

        val pwaLaunchUrl = intent?.getStringExtra("krono_pwa_url")?.takeIf { it.isNotBlank() }
        if (pwaLaunchUrl != null) {
            engineManager.createTab(url = pwaLaunchUrl, select = true)
        } else if (defaultSessionProfile == com.krono.browser.core.engine.KronoSessionProfile.SESSION_2) {
            val existingS2 = engineManager.state.value.tabs.firstOrNull {
                it.sessionProfile == com.krono.browser.core.engine.KronoSessionProfile.SESSION_2
            }
            if (existingS2 != null) {
                engineManager.selectTab(existingS2.id)
            } else {
                engineManager.createTab(
                    url = null,
                    select = true,
                    sessionProfile = com.krono.browser.core.engine.KronoSessionProfile.SESSION_2,
                )
            }
        }

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themePreference) {
                ThemePreference.SYSTEM -> systemDark
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
            }

            // Always keep status bar clock, Wi-Fi, and battery icons crisp & visible in Dark and Light modes
            SideEffect {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }

            KronoTheme(darkTheme = isDark) {
                val browserState by engineManager.state.collectAsStateWithLifecycle()
                val runtimeMetrics by RuntimeTelemetry.metrics.collectAsStateWithLifecycle()

                val updateState by app.updateManager.state.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    app.updateManager.checkForUpdates(userInitiated = false)
                }

                LaunchedEffect(updateState.readyToInstallApkPath) {
                    val apkPath = updateState.readyToInstallApkPath
                    if (!apkPath.isNullOrBlank()) {
                        app.updateManager.installDownloadedApk(this@MainActivity, apkPath)
                    }
                }

                LaunchedEffect(runtimeMetrics.isServiceRunning) {
                    if (!runtimeMetrics.isServiceRunning && browserState.pinnedCount > 0) {
                        engineManager.unpinAllLongTasks()
                    }
                }

                KronoBrowserShell(
                    engineManager = engineManager,
                    storageRepository = app.storageRepository,
                    settingsRepository = settingsRepository,
                    settings = settings,
                    updateManager = app.updateManager,
                    updateState = updateState,
                    onEnsureNotificationPermission = { ensureNotificationPermissionIfNeeded() },
                    onLaunchFilePicker = { req -> launchFilePicker(req) },
                    onRequestRuntimePermissions = { perms, cb -> requestRuntimePermissions(perms, cb) },
                    onRequestAudioPermission = { onGranted -> requestAudioPermission(onGranted) },
                    extensionManagerProvider = { app.extensionManager },
                    downloadEngineProvider = { app.downloadEngine },
                    aiManagerProvider = { app.aiManager },
                    izyDownloaderProvider = { app.izyDownloaderManager },
                    browserState = browserState,
                    runtimeMetrics = runtimeMetrics,
                    isBatteryExempt = isBatteryExempt,
                    wakeLockDesired = wakeLockDesired,
                    isDarkTheme = isDark,
                    onToggleTheme = {
                        settingsRepository.update {
                            it.copy(
                                themePreference = if (isDark) ThemePreference.LIGHT else ThemePreference.DARK,
                            )
                        }
                    },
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

    override fun onResume() {
        super.onResume()
        (application as KronoApplication).updateManager.resumePendingInstallIfPermitted(this)
    }

    override fun onStop() {
        super.onStop()
        engineManager.onHostForegroundChanged(false)
    }

    override fun onDestroy() {
        engineManager.detachActivity()
        super.onDestroy()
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

    private fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun launchFilePicker(request: WebFileUploadRequest) {
        pendingFileUploadCallback = { uris ->
            if (uris.isEmpty()) request.onCancel() else request.onConfirmUris(uris)
        }
        val mimes = request.mimeTypes
            .map { if (it.contains("/")) it else "*/*" }
            .distinct()
            .ifEmpty { listOf("*/*") }
            .toTypedArray()
        runCatching {
            if (request.allowMultiple) {
                multiFileUploadLauncher.launch(mimes)
            } else {
                singleFileUploadLauncher.launch(mimes)
            }
        }.onFailure {
            pendingFileUploadCallback = null
            request.onCancel()
            Toast.makeText(this, "Impossible d'ouvrir le sélecteur de fichiers", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestRuntimePermissions(permissions: List<String>, onResult: (Boolean) -> Unit) {
        if (permissions.isEmpty()) {
            onResult(true)
            return
        }
        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            onResult(true)
            return
        }
        pendingRuntimePermCallback = onResult
        runtimePermissionsLauncher.launch(permissions.toTypedArray())
    }

    private fun requestAudioPermission(onGranted: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onGranted()
        } else {
            pendingAudioPermCallback = onGranted
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KronoBrowserShell(
    engineManager: KronoEngineManager,
    storageRepository: KronoStorageRepository,
    settingsRepository: KronoSettingsRepository,
    settings: KronoSettings,
    updateManager: KronoUpdateManager,
    updateState: KronoUpdateState,
    onEnsureNotificationPermission: () -> Unit,
    onLaunchFilePicker: (WebFileUploadRequest) -> Unit,
    onRequestRuntimePermissions: (List<String>, (Boolean) -> Unit) -> Unit,
    onRequestAudioPermission: (onGranted: () -> Unit) -> Unit,
    extensionManagerProvider: () -> KronoExtensionManager,
    downloadEngineProvider: () -> KronoDownloadEngine,
    aiManagerProvider: () -> KronoAiManager,
    izyDownloaderProvider: () -> IzyDownloaderManager,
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
    val context = LocalContext.current
    val focusedTab = browserState.focusedTab
    val contextMenuReq by engineManager.contextMenu.collectAsStateWithLifecycle()
    val fileUploadReq by engineManager.fileUploadRequest.collectAsStateWithLifecycle()
    val webPermissionReq by engineManager.permissionRequest.collectAsStateWithLifecycle()
    val androidPermReq by engineManager.androidPermissionRequest.collectAsStateWithLifecycle()
    val webDialogReq by engineManager.dialogRequest.collectAsStateWithLifecycle()
    val externalDownloadReq by engineManager.externalDownload.collectAsStateWithLifecycle()
    val externalUriReq by engineManager.externalUriRequest.collectAsStateWithLifecycle()
    val thumbnails by engineManager.thumbnails.collectAsStateWithLifecycle()

    var isCaptivePortal by remember { mutableStateOf(KronoDiagnosticLogger.isCaptivePortal(context)) }
    var captiveBannerDismissed by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                val captive = KronoDiagnosticLogger.isCaptivePortal(context)
                isCaptivePortal = captive
                if (!captive) captiveBannerDismissed = false
            }

            override fun onCapabilitiesChanged(
                network: android.net.Network,
                networkCapabilities: android.net.NetworkCapabilities,
            ) {
                val captive = networkCapabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                isCaptivePortal = captive
                if (!captive) captiveBannerDismissed = false
            }

            override fun onLost(network: android.net.Network) {
                isCaptivePortal = false
                captiveBannerDismissed = false
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }

    val dlEngine = remember { downloadEngineProvider() }
    val downloads by dlEngine.downloads.collectAsStateWithLifecycle()
    val activeDownload = downloads.firstOrNull {
        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PAUSED
    }

    LaunchedEffect(fileUploadReq?.id) {
        val req = fileUploadReq ?: return@LaunchedEffect
        onLaunchFilePicker(req)
    }

    LaunchedEffect(androidPermReq?.id) {
        val req = androidPermReq ?: return@LaunchedEffect
        onRequestRuntimePermissions(req.permissions, req.onResult)
    }

    LaunchedEffect(externalDownloadReq?.id) {
        val req = externalDownloadReq ?: return@LaunchedEffect
        onEnsureNotificationPermission()
        dlEngine.enqueue(
            rawUrl = req.url,
            requestedSegments = 1,
            customFileName = req.suggestedFileName,
        )
        engineManager.clearExternalDownload()
        Toast.makeText(
            context,
            "Téléchargement lancé dans Téléchargements/Krono",
            Toast.LENGTH_SHORT,
        ).show()
    }

    LaunchedEffect(externalUriReq?.id) {
        val req = externalUriReq ?: return@LaunchedEffect
        engineManager.clearExternalUriRequest()
        val launched = runCatching {
            val intent = if (req.uri.startsWith("intent:", ignoreCase = true)) {
                Intent.parseUri(req.uri, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(req.uri))
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            val fallback = req.fallbackUrl
            if (!fallback.isNullOrBlank()) {
                engineManager.loadInputInFocusedTab(fallback)
            } else {
                Toast.makeText(
                    context,
                    "Aucune application disponible pour ouvrir ce lien.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    var bookmarks by remember { mutableStateOf(storageRepository.loadBookmarks()) }
    var recentHistory by remember(browserState.tabs) { mutableStateOf(storageRepository.loadHistory()) }

    val onAddCustomBookmark: (String, String) -> Unit = { label, rawUrl ->
        val normalized = KronoEngineManager.normalizeInputToUrl(rawUrl, settings.searchEngine)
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

    var currentPage by remember { mutableStateOf(KronoPageRoute.BROWSER) }
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var urlDraft by remember(focusedTab?.id, focusedTab?.url) {
        mutableStateOf(focusedTab?.url ?: "")
    }
    val activeGeckoViewRef = remember { mutableStateOf<GeckoView?>(null) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    BackHandler(
        enabled = currentPage != KronoPageRoute.BROWSER ||
            activeSheet != ActiveSheet.NONE ||
            contextMenuReq != null ||
            isEditingUrl ||
            (focusedTab != null && !focusedTab.isStartPage),
    ) {
        when {
            contextMenuReq != null -> engineManager.dismissContextMenu()
            activeSheet != ActiveSheet.NONE -> activeSheet = ActiveSheet.NONE
            currentPage != KronoPageRoute.BROWSER -> currentPage = KronoPageRoute.BROWSER
            isEditingUrl -> {
                isEditingUrl = false
                focusManager.clearFocus()
            }
            focusedTab != null && !focusedTab.isStartPage -> engineManager.goBackFocusedTab()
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
        if (!settings.onboardingCompleted) {
            KronoOnboardingScreen(
                settings = settings,
                onUpdateSettings = { transform -> settingsRepository.update(transform) },
                onFinish = {
                    settingsRepository.update { it.copy(onboardingCompleted = true) }
                },
            )
            return@Surface
        }

        when (currentPage) {
            KronoPageRoute.SETTINGS -> AdvancedSettingsPage(
                settings = settings,
                isBatteryExempt = isBatteryExempt,
                updateState = updateState,
                onCheckUpdates = { updateManager.checkForUpdates(userInitiated = true) },
                onStartUpdate = {
                    onEnsureNotificationPermission()
                    updateManager.startUpdateDownload(dlEngine)
                    Toast.makeText(context, "Téléchargement de la mise à jour lancé…", Toast.LENGTH_SHORT).show()
                    currentPage = KronoPageRoute.DOWNLOADS
                },
                onInstallUpdate = { apkPath -> updateManager.installDownloadedApk(context, apkPath) },
                onUpdateSettings = { transform -> settingsRepository.update(transform) },
                onRequestBatteryExemption = onRequestBatteryExemption,
                onClearSiteData = { host -> engineManager.clearSiteData(host) },
                onClearBrowsingData = {
                    engineManager.clearBrowsingData()
                    recentHistory = emptyList()
                },
                onBack = { currentPage = KronoPageRoute.BROWSER },
            )

            KronoPageRoute.HISTORY -> HistoryFullPage(
                entries = recentHistory,
                onOpenUrl = { url ->
                    currentPage = KronoPageRoute.BROWSER
                    engineManager.loadInputInFocusedTab(url)
                },
                onClearHistory = {
                    storageRepository.clearHistory()
                    recentHistory = emptyList()
                },
                onBack = { currentPage = KronoPageRoute.BROWSER },
            )

            KronoPageRoute.DOWNLOADS -> KronoFullPageScaffold(
                title = "Téléchargements",
                subtitle = "Vignettes, lecture, partage & reprise multi-segments",
                onBack = { currentPage = KronoPageRoute.BROWSER },
            ) {
                DownloadsSheetContent(
                    downloads = downloads,
                    defaultSegments = settings.defaultDownloadSegments,
                    onStartDownload = { url, segs ->
                        onEnsureNotificationPermission()
                        dlEngine.enqueue(url, segs)
                    },
                    onPause = { id -> dlEngine.pause(id) },
                    onResume = { id ->
                        onEnsureNotificationPermission()
                        dlEngine.resume(id)
                    },
                    onRemove = { id, deleteFile -> dlEngine.remove(id, deleteFile) },
                    onOpenFile = { item -> openDownloadedFile(context, item) },
                    onShareFile = { item -> shareDownloadedFile(context, item) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            KronoPageRoute.IZY_DOWNLOADER -> {
                val izyManager = remember { izyDownloaderProvider() }
                val izyState by izyManager.state.collectAsStateWithLifecycle()
                KronoFullPageScaffold(
                    title = "IzyDownloader",
                    subtitle = "Vidéos & Audios HD • YouTube, TikTok, Instagram, Facebook, X",
                    onBack = { currentPage = KronoPageRoute.BROWSER },
                ) {
                    IzyDownloaderPageContent(
                        uiState = izyState,
                        currentTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                        onInputChange = { izyManager.setInputUrl(it) },
                        onAnalyze = { url -> izyManager.analyzeUrl(url, autoBypassEnabled = settings.izyAutoBypassEnabled) },
                        onUpdateNetworkConfig = { apiBase, useSession, proxy, cookies ->
                            izyManager.updateNetworkConfig(apiBase, useSession, proxy, cookies)
                        },
                        onOpenLogs = { currentPage = KronoPageRoute.SETTINGS },
                        onDownloadFormat = { media, format ->
                            onEnsureNotificationPermission()
                            val downloadUrl = izyManager.buildDownloadUrl(media, format)
                            val fallbackUrl = izyManager.buildFallbackDownloadUrl(media, format)
                            val fileName = izyManager.buildSuggestedFileName(media, format)
                            val isYouTubeCdn = downloadUrl.contains("googlevideo.com", ignoreCase = true)
                            // Direct non-YouTube CDN files can use 8 segments; YouTube CDN & server-merged streams use 1 clean resumable stream
                            val segs = if (format.needsMerge || isYouTubeCdn) 1 else 8
                            dlEngine.enqueue(
                                rawUrl = downloadUrl,
                                requestedSegments = segs,
                                customFileName = fileName,
                                customUserAgent = format.userAgent,
                                fallbackUrl = fallbackUrl,
                                sourceUrl = media.url,
                                sourceFormatId = format.formatId,
                            )
                            Toast.makeText(
                                context,
                                "Téléchargement lancé : $fileName",
                                Toast.LENGTH_SHORT,
                            ).show()
                            currentPage = KronoPageRoute.DOWNLOADS
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            KronoPageRoute.EXTENSIONS -> {
                val extManager = remember { extensionManagerProvider() }
                val extState by extManager.state.collectAsStateWithLifecycle()
                KronoFullPageScaffold(
                    title = "Extensions Firefox (.xpi)",
                    subtitle = "WebExtensions natives GeckoView (UI, VPN, Bloqueurs…)",
                    onBack = { currentPage = KronoPageRoute.BROWSER },
                ) {
                    ExtensionsSheetContent(
                        uiState = extState,
                        onInstallUrl = { url -> extManager.installFromUrl(url) },
                        onToggleEnabled = { id, enabled -> extManager.setEnabled(id, enabled) },
                        onUninstall = { id -> extManager.uninstall(id) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            KronoPageRoute.AI -> {
                val aiManager = remember { aiManagerProvider() }
                val aiState by aiManager.state.collectAsStateWithLifecycle()
                val openTabsContext = browserState.tabs
                    .filter { !it.isStartPage && it.url.isNotBlank() }
                    .map { t ->
                        AiOpenTabContext(
                            title = t.title.ifBlank { t.displayHost },
                            url = t.url,
                            isActive = t.id == focusedTab?.id,
                        )
                    }
                KronoFullPageScaffold(
                    title = "Assistant IA",
                    subtitle = "Gemini, OpenAI, Claude ou serveur Google Colab / Ollama",
                    onBack = { currentPage = KronoPageRoute.BROWSER },
                ) {
                    AiAssistantSheetContent(
                        uiState = aiState,
                        activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
                        activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                        openTabsCount = openTabsContext.size,
                        onSendPrompt = { prompt ->
                            aiManager.sendPrompt(
                                userPrompt = prompt,
                                activeTabTitle = focusedTab?.takeIf { !it.isStartPage }?.title,
                                activeTabUrl = focusedTab?.takeIf { !it.isStartPage }?.url,
                                openTabs = openTabsContext,
                                pageState = AiPageState(
                                    url = focusedTab?.url,
                                    title = focusedTab?.title,
                                    isLoading = focusedTab?.isLoading == true,
                                    progress = focusedTab?.progress ?: 0,
                                    isStartPage = focusedTab == null || focusedTab.isStartPage,
                                    networkStatus = KronoDiagnosticLogger.detectNetworkSummary(context),
                                    isVpnActive = KronoDiagnosticLogger.isVpnActive(context),
                                    isCaptivePortal = KronoDiagnosticLogger.isCaptivePortal(context),
                                    recentDiagnosticErrors = KronoDiagnosticLogger.entries.value
                                        .filter { it.level == "WARN" || it.level == "ERROR" }
                                        .takeLast(5)
                                        .joinToString("\n") { it.formatLine() },
                                ),
                            )
                        },
                        onSaveConfig = { provider, key, model, endpoint, shareTabs ->
                            aiManager.updateConfig(provider, key, model, endpoint, shareTabs)
                        },
                        onTestConnection = { aiManager.testConnection() },
                        onClearChat = { aiManager.clearConversation() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            KronoPageRoute.BROWSER -> Box(modifier = Modifier.fillMaxSize()) {
                // 1. Single-Pane OR Dual-Pane Internal Split-Screen Viewport
                if (browserState.isSplitScreen) {
                    SplitScreenViewport(
                        engineManager = engineManager,
                        browserState = browserState,
                        runtimeMetrics = runtimeMetrics,
                        searchEngine = settings.searchEngine,
                        activeDownload = activeDownload,
                        bookmarks = bookmarks,
                        recentHistory = recentHistory,
                        onAddBookmark = onAddCustomBookmark,
                        onFocusPane = { pane -> engineManager.setActivePane(pane) },
                        onSwapPanes = { engineManager.swapSplitPanes() },
                        onExitSplit = { engineManager.exitSplitScreen() },
                        onRatioChange = { ratio -> engineManager.setSplitRatio(ratio) },
                        onOpenHistory = { currentPage = KronoPageRoute.HISTORY },
                        onOpenDownloads = { currentPage = KronoPageRoute.DOWNLOADS },
                        onOpenExtensions = { currentPage = KronoPageRoute.EXTENSIONS },
                        onOpenSettings = { currentPage = KronoPageRoute.SETTINGS },
                        onGeckoViewReady = { view -> activeGeckoViewRef.value = view },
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
                            searchEngine = settings.searchEngine,
                            activeDownload = activeDownload,
                            bookmarks = bookmarks,
                            recentHistory = recentHistory,
                            startBackground = settings.startBackground,
                            onSearchOrNavigate = { query ->
                                engineManager.loadInputInFocusedTab(query)
                            },
                            onAddBookmark = onAddCustomBookmark,
                            onOpenWorkspace = { url, desktopMode ->
                                if (desktopMode && primary != null && !primary.isDesktopMode) {
                                    engineManager.toggleDesktopMode(primary.id)
                                }
                                engineManager.loadInputInFocusedTab(url)
                            },
                            onSelectPinnedTab = { tabId -> engineManager.selectTab(tabId) },
                            onOpenHistoryPage = { currentPage = KronoPageRoute.HISTORY },
                            onOpenDownloadsPage = { currentPage = KronoPageRoute.DOWNLOADS },
                            onOpenIzyDownloaderPage = { currentPage = KronoPageRoute.IZY_DOWNLOADER },
                            onOpenExtensionsPage = { currentPage = KronoPageRoute.EXTENSIONS },
                            onOpenAiPage = { currentPage = KronoPageRoute.AI },
                            onOpenSettingsPage = { currentPage = KronoPageRoute.SETTINGS },
                            updateState = updateState,
                            onStartUpdate = {
                                onEnsureNotificationPermission()
                                updateManager.startUpdateDownload(dlEngine)
                                Toast.makeText(context, "Téléchargement de la mise à jour lancé…", Toast.LENGTH_SHORT).show()
                                currentPage = KronoPageRoute.DOWNLOADS
                            },
                            onInstallUpdate = { apkPath -> updateManager.installDownloadedApk(context, apkPath) },
                            onDismissUpdate = { updateManager.dismissBanner() },
                        )
                    } else {
                        GeckoViewHost(
                            engineManager = engineManager,
                            tabId = primary.id,
                            onViewReady = { view -> activeGeckoViewRef.value = view },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 76.dp),
                        )
                    }
                }

                // 2. Prominent Loading Progress Bar at Top
                if (focusedTab?.isLoading == true) {
                    LinearProgressIndicator(
                        progress = { (focusedTab.progress / 100f).coerceIn(0.08f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .align(Alignment.TopCenter),
                        color = KronoColors.ChronoAmber,
                        trackColor = KronoColors.SurfaceElevated,
                    )
                }

                // 2.1 Captive Portal Wi-Fi Banner (auto-detected via ConnectivityManager)
                if (isCaptivePortal && !captiveBannerDismissed) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp, start = 14.dp, end = 14.dp)
                            .fillMaxWidth()
                            .shadow(10.dp, RoundedCornerShape(14.dp), clip = false)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KronoColors.Surface)
                            .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiLock,
                            contentDescription = null,
                            tint = KronoColors.ChronoAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Portail Wi-Fi détecté",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KronoColors.InkPrimary,
                            )
                            Text(
                                text = "Authentifie-toi sur le réseau pour rétablir l’accès.",
                                fontSize = 11.sp,
                                color = KronoColors.InkSecondary,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(KronoColors.ChronoAmber)
                                .clickable {
                                    captiveBannerDismissed = true
                                    engineManager.createTab(
                                        url = KronoEngineManager.CAPTIVE_PORTAL_TRIGGER_URL,
                                        select = true,
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Se connecter",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111318),
                            )
                        }
                        IconButton(
                            onClick = { captiveBannerDismissed = true },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fermer",
                                tint = KronoColors.InkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // 2.5 Subtle Compact Glassmorphic Video Download Pill (YouTube / TikTok / Instagram / Facebook / X)
                val socialPlatform = if (focusedTab != null && !focusedTab.isStartPage && !isEditingUrl) {
                    IzyDownloaderManager.detectPlatformLabel(focusedTab.url)
                } else {
                    null
                }
                if (socialPlatform != null && focusedTab != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 78.dp, start = 14.dp)
                            .shadow(8.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(Color(0xFF0A1020).copy(alpha = 0.72f))
                            .border(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF38BDF8).copy(alpha = 0.55f),
                                        Color(0xFF2563EB).copy(alpha = 0.45f),
                                    ),
                                ),
                                RoundedCornerShape(KronoRadii.Pill),
                            )
                            .clickable {
                                val izy = izyDownloaderProvider()
                                izy.setInputUrl(focusedTab.url)
                                izy.analyzeUrl(focusedTab.url, autoBypassEnabled = settings.izyAutoBypassEnabled)
                                currentPage = KronoPageRoute.IZY_DOWNLOADER
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Télécharger",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "HD",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }

                // 2.8 Real-Time Floating Voice + Action AI Orb + Full-Screen Animated AI Aura
                var aiIsWorking by remember { mutableStateOf(false) }
                var aiWorkingLabel by remember { mutableStateOf<String?>(null) }
                var aiStopSignal by remember { mutableStateOf(0) }

                AiWorkingAuraOverlay(
                    visible = aiIsWorking,
                    statusLabel = aiWorkingLabel,
                    modifier = Modifier.fillMaxSize(),
                )

                if (settings.voiceOrbEnabled && !isEditingUrl) {
                    val voiceAiManager = remember { aiManagerProvider() }
                    KronoVoiceAiOrbOverlay(
                        engineManager = engineManager,
                        aiManager = voiceAiManager,
                        browserState = browserState,
                        stopSignal = aiStopSignal,
                        onRequestAudioPermission = onRequestAudioPermission,
                        onOpenFullAiChat = { currentPage = KronoPageRoute.AI },
                        onAiWorkingChanged = { working, label ->
                            aiIsWorking = working
                            aiWorkingLabel = label
                        },
                        onOpenDownloads = { currentPage = KronoPageRoute.DOWNLOADS },
                        onOpenHistory = { currentPage = KronoPageRoute.HISTORY },
                        onOpenExtensions = { currentPage = KronoPageRoute.EXTENSIONS },
                        onOpenSettings = { currentPage = KronoPageRoute.SETTINGS },
                        onOpenIzyDownloader = { currentPage = KronoPageRoute.IZY_DOWNLOADER },
                        onOpenTabs = { activeSheet = ActiveSheet.TABS },
                        onToggleDesktopMode = {
                            focusedTab?.let { engineManager.toggleDesktopMode(it.id) }
                        },
                        onNewPrivateTab = {
                            engineManager.createTab(url = null, select = true, isPrivate = true)
                        },
                        onTranslatePage = {
                            val tab = focusedTab
                            if (tab != null && !tab.isStartPage && tab.url.startsWith("http")) {
                                engineManager.loadInputInFocusedTab(
                                    "https://translate.google.com/translate?sl=auto&tl=fr&u=${Uri.encode(tab.url)}",
                                )
                            }
                        },
                        onSharePage = {
                            val tab = focusedTab
                            if (tab != null && !tab.isStartPage && tab.url.isNotBlank()) {
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, tab.title)
                                        putExtra(Intent.EXTRA_TEXT, tab.url)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Partager la page"))
                                }
                            }
                        },
                        onSavePageAsPdf = {
                            val tab = focusedTab
                            if (tab != null && !tab.isStartPage) {
                                val safeTitle = tab.title
                                    .replace(Regex("[^a-zA-Z0-9._\\- ]"), "")
                                    .trim()
                                    .replace(Regex("\\s+"), "_")
                                    .take(48)
                                    .ifBlank { "page_krono" }
                                val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                                val outFile = File(dir, "$safeTitle.pdf")
                                Toast.makeText(context, "Génération du PDF en cours…", Toast.LENGTH_SHORT).show()
                                engineManager.saveFocusedPageAsPdf(outFile) { ok, err ->
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        Toast.makeText(
                                            context,
                                            if (ok) "PDF enregistré : $safeTitle.pdf" else (err ?: "Échec de l'export PDF"),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 74.dp),
                    )
                }

                // 3. Flagship v2 Floating Pill Bottom Toolbar (with docked animated AI button when active)
                FloatingPillBottomToolbar(
                    selectedTab = focusedTab,
                    searchEngine = settings.searchEngine,
                    totalTabCount = browserState.tabs.size,
                    pinnedCount = browserState.pinnedCount,
                    isSplitScreen = browserState.isSplitScreen,
                    activePane = browserState.activePane,
                    isEditingUrl = isEditingUrl,
                    isAiActive = aiIsWorking,
                    onStopAi = { aiStopSignal += 1 },
                    urlDraft = urlDraft,
                    focusRequester = focusRequester,
                    onUrlDraftChange = { urlDraft = it },
                    onStartEditingUrl = {
                        urlDraft = if (focusedTab?.isStartPage == true) "" else (focusedTab?.url ?: "")
                        isEditingUrl = true
                    },
                    onSubmitUrl = {
                        val query = urlDraft.trim()
                        isEditingUrl = false
                        focusManager.clearFocus()
                        if (query.isNotEmpty()) {
                            engineManager.loadInputInFocusedTab(query)
                        }
                    },
                    onCancelEditUrl = {
                        isEditingUrl = false
                        focusManager.clearFocus()
                    },
                    onReloadOrStop = {
                        if (focusedTab?.isLoading == true) engineManager.stopFocusedTab()
                        else engineManager.reloadFocusedTab()
                    },
                    onGoBack = { engineManager.goBackFocusedTab() },
                    onOpenDownloads = { currentPage = KronoPageRoute.DOWNLOADS },
                    onOpenIzyDownloader = { currentPage = KronoPageRoute.IZY_DOWNLOADER },
                    onTogglePinCurrent = {
                        focusedTab?.let { if (!it.isStartPage) onTogglePinTab(it.id) }
                    },
                    onOpenTabs = {
                        // Capture real webpage screenshot before opening tab grid
                        val tabId = focusedTab?.id
                        val gv = activeGeckoViewRef.value
                        if (tabId != null && gv != null && focusedTab.isStartPage.not()) {
                            engineManager.captureThumbnail(tabId, gv)
                        }
                        activeSheet = ActiveSheet.TABS
                    },
                    onOpenTools = { activeSheet = ActiveSheet.TOOLS },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
    }

    // Bottom Sheets for fast Tab Switching and Quick Tools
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
                    thumbnails = thumbnails,
                    onSelectTab = { tabId ->
                        engineManager.selectTab(tabId)
                        activeSheet = ActiveSheet.NONE
                    },
                    onCloseTab = onCloseTab,
                    onTogglePinTab = onTogglePinTab,
                    onFreezeTab = { tabId -> engineManager.freezeTab(tabId) },
                    onFreezeAllBackground = { engineManager.freezeAllNonPinnedBackgroundTabs() },
                    onCloseTabsBulk = { ids -> engineManager.closeTabs(ids) },
                    onFreezeTabsBulk = { ids -> engineManager.freezeTabs(ids) },
                    onReopenClosedTab = { closedId ->
                        engineManager.reopenClosedTab(closedId)
                        activeSheet = ActiveSheet.NONE
                    },
                    onNewTab = {
                        engineManager.createTab(url = null, select = true)
                        activeSheet = ActiveSheet.NONE
                    },
                )
                ActiveSheet.TOOLS -> TaskControlSheetContent(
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
                    onSelectUserAgentProfile = { profile ->
                        focusedTab?.let { engineManager.setUserAgentProfile(it.id, profile) }
                        activeSheet = ActiveSheet.NONE
                    },
                    onToggleTheme = onToggleTheme,
                    onOpenExtensions = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.EXTENSIONS
                    },
                    onOpenDownloads = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.DOWNLOADS
                    },
                    onOpenIzyDownloader = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.IZY_DOWNLOADER
                    },
                    onOpenHistory = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.HISTORY
                    },
                    onOpenSettings = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.SETTINGS
                    },
                    onOpenAi = {
                        activeSheet = ActiveSheet.NONE
                        currentPage = KronoPageRoute.AI
                    },
                    onNewPrivateTab = {
                        engineManager.createTab(url = null, select = true, isPrivate = true)
                        activeSheet = ActiveSheet.NONE
                        Toast.makeText(context, "Onglet privé ouvert (aucun historique ni cookie)", Toast.LENGTH_SHORT).show()
                    },
                    onNewIsolatedSessionTab = {
                        engineManager.createTab(
                            url = null,
                            select = true,
                            sessionProfile = com.krono.browser.core.engine.KronoSessionProfile.SESSION_2,
                        )
                        activeSheet = ActiveSheet.NONE
                        Toast.makeText(context, "Onglet Session 2 isolée ouvert (comptes séparés)", Toast.LENGTH_SHORT).show()
                    },
                    onOpenSecondWindow = {
                        activeSheet = ActiveSheet.NONE
                        runCatching {
                            val intent = Intent(context, KronoSecondWindowActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                    addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
                                }
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            Toast.makeText(context, "Impossible d'ouvrir la 2e fenêtre", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSavePageAsPdf = {
                        activeSheet = ActiveSheet.NONE
                        val tab = focusedTab
                        if (tab == null || tab.isStartPage) {
                            Toast.makeText(context, "Ouvrez d'abord une page web.", Toast.LENGTH_SHORT).show()
                        } else {
                            val safeTitle = tab.title
                                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "")
                                .trim()
                                .replace(Regex("\\s+"), "_")
                                .take(48)
                                .ifBlank { "page_krono" }
                            val pdfName = "${safeTitle}.pdf"
                            val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                            val outFile = File(dir, pdfName)
                            Toast.makeText(context, "Génération du PDF en cours…", Toast.LENGTH_SHORT).show()
                            engineManager.saveFocusedPageAsPdf(outFile) { ok, err ->
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    if (ok) {
                                        Toast.makeText(context, "PDF enregistré : $pdfName", Toast.LENGTH_LONG).show()
                                        runCatching {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, "application/pdf")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(Intent.createChooser(viewIntent, "Ouvrir / Imprimer le PDF"))
                                        }
                                    } else {
                                        Toast.makeText(context, err ?: "Échec de l'export PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    },
                    onInstallPwa = {
                        activeSheet = ActiveSheet.NONE
                        val tab = focusedTab
                        if (tab == null || tab.isStartPage || tab.url.isBlank()) {
                            Toast.makeText(context, "Ouvrez d'abord une application web (PWA).", Toast.LENGTH_SHORT).show()
                        } else {
                            val label = tab.title.ifBlank { tab.displayHost }.take(28)
                            val launchIntent = Intent(context, MainActivity::class.java).apply {
                                action = Intent.ACTION_VIEW
                                putExtra("krono_pwa_url", tab.url)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            val shortcut = androidx.core.content.pm.ShortcutInfoCompat.Builder(context, "krono_pwa_${tab.url.hashCode()}")
                                .setShortLabel(label)
                                .setLongLabel(label)
                                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                                .setIntent(launchIntent)
                                .build()
                            if (androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                                androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
                                Toast.makeText(context, "Installation PWA de « $label » sur l'écran d'accueil…", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Votre lanceur Android ne supporte pas les raccourcis PWA.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onSharePage = {
                        activeSheet = ActiveSheet.NONE
                        val tab = focusedTab
                        if (tab != null && !tab.isStartPage && tab.url.isNotBlank()) {
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, tab.title)
                                    putExtra(Intent.EXTRA_TEXT, tab.url)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Partager la page"))
                            }
                        }
                    },
                    onTranslatePage = {
                        activeSheet = ActiveSheet.NONE
                        val tab = focusedTab
                        if (tab != null && !tab.isStartPage && tab.url.isNotBlank()) {
                            KronoDiagnosticLogger.info("TRANSLATE", "Traduction en français lancée : ${tab.url}")
                            engineManager.translateCurrentPage("fr")
                            Toast.makeText(context, "Traduction de la page en français…", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onReleaseAllTasks = onReleaseAllTasks,
                )
                ActiveSheet.NONE -> Unit
            }
        }
    }

    // Long-Press Web Context Menu Sheet (Links, Images, Videos, Audio)
    val activeContextMenu = contextMenuReq
    if (activeContextMenu != null) {
        val ctxSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { engineManager.dismissContextMenu() },
            sheetState = ctxSheetState,
            containerColor = KronoColors.Surface,
            shape = RoundedCornerShape(topStart = KronoRadii.Sheet, topEnd = KronoRadii.Sheet),
            dragHandle = null,
        ) {
            WebContextMenuSheetContent(
                request = activeContextMenu,
                onOpenInNewTab = { url ->
                    engineManager.dismissContextMenu()
                    engineManager.createTab(url = url, select = true)
                },
                onOpenInLongTask = { url ->
                    engineManager.dismissContextMenu()
                    val newId = engineManager.createTab(url = url, select = true, pinLongTask = false)
                    onTogglePinTab(newId)
                },
                onDownloadWithIdm = { url ->
                    engineManager.dismissContextMenu()
                    dlEngine.enqueue(url, requestedSegments = 8)
                    Toast.makeText(context, "Téléchargement IDM lancé (8 segments)", Toast.LENGTH_SHORT).show()
                    currentPage = KronoPageRoute.DOWNLOADS
                },
                onCopyUrl = { url ->
                    engineManager.dismissContextMenu()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Krono URL", url))
                    Toast.makeText(context, "Lien copié", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    // Native Website Permission Dialog (Mic, Camera, Location, Notifications, Storage)
    webPermissionReq?.let { permReq ->
        KronoWebPermissionDialog(request = permReq)
    }

    // Native JavaScript & HTML Prompt Dialogs (Alert, Confirm, TextInput, <select> ChoicePicker)
    webDialogReq?.let { dlgReq ->
        KronoWebDialogHost(request = dlgReq)
    }
}

@Composable
private fun SplitScreenViewport(
    engineManager: KronoEngineManager,
    browserState: KronoBrowserState,
    runtimeMetrics: RuntimeMetrics,
    searchEngine: SearchEngine,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onAddBookmark: (String, String) -> Unit,
    onFocusPane: (SplitPane) -> Unit,
    onSwapPanes: () -> Unit,
    onExitSplit: () -> Unit,
    onRatioChange: (Float) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onGeckoViewReady: (GeckoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryTab = browserState.selectedTab
    val secondaryTab = browserState.secondaryTab
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Column(modifier = Modifier.fillMaxSize()) {
            SplitPaneContainer(
                pane = SplitPane.PRIMARY,
                tab = primaryTab,
                isFocused = browserState.activePane == SplitPane.PRIMARY,
                engineManager = engineManager,
                browserState = browserState,
                runtimeMetrics = runtimeMetrics,
                searchEngine = searchEngine,
                activeDownload = activeDownload,
                bookmarks = bookmarks,
                recentHistory = recentHistory,
                onAddBookmark = onAddBookmark,
                onFocus = { onFocusPane(SplitPane.PRIMARY) },
                onOpenHistory = onOpenHistory,
                onOpenDownloads = onOpenDownloads,
                onOpenExtensions = onOpenExtensions,
                onOpenSettings = onOpenSettings,
                onGeckoViewReady = onGeckoViewReady,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(browserState.splitRatio),
            )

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
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "Inverser les volets",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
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
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Quitter l'écran partagé",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            SplitPaneContainer(
                pane = SplitPane.SECONDARY,
                tab = secondaryTab,
                isFocused = browserState.activePane == SplitPane.SECONDARY,
                engineManager = engineManager,
                browserState = browserState,
                runtimeMetrics = runtimeMetrics,
                searchEngine = searchEngine,
                activeDownload = activeDownload,
                bookmarks = bookmarks,
                recentHistory = recentHistory,
                onAddBookmark = onAddBookmark,
                onFocus = { onFocusPane(SplitPane.SECONDARY) },
                onOpenHistory = onOpenHistory,
                onOpenDownloads = onOpenDownloads,
                onOpenExtensions = onOpenExtensions,
                onOpenSettings = onOpenSettings,
                onGeckoViewReady = onGeckoViewReady,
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
    searchEngine: SearchEngine,
    activeDownload: DownloadTaskItem?,
    bookmarks: List<SpeedDialBookmark>,
    recentHistory: List<HistoryEntry>,
    onAddBookmark: (String, String) -> Unit,
    onFocus: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onGeckoViewReady: (GeckoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (isFocused) KronoColors.ChronoAmber else KronoColors.Hairline

    Column(
        modifier = modifier
            .border(if (isFocused) 1.5.dp else 0.5.dp, accent),
    ) {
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
                Text(text = "⚡", fontSize = 11.sp, color = KronoColors.ChronoAmber)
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
                    searchEngine = searchEngine,
                    activeDownload = activeDownload,
                    bookmarks = bookmarks,
                    recentHistory = recentHistory,
                    onSearchOrNavigate = { q ->
                        onFocus()
                        if (tab != null) engineManager.loadInputInTab(tab.id, q)
                    },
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
                    onOpenHistoryPage = onOpenHistory,
                    onOpenDownloadsPage = onOpenDownloads,
                    onOpenExtensionsPage = onOpenExtensions,
                    onOpenSettingsPage = onOpenSettings,
                )
            } else {
                GeckoViewHost(
                    engineManager = engineManager,
                    tabId = tab.id,
                    onViewReady = onGeckoViewReady,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun FloatingPillBottomToolbar(
    selectedTab: KronoTab?,
    searchEngine: SearchEngine,
    totalTabCount: Int,
    pinnedCount: Int,
    isSplitScreen: Boolean,
    activePane: SplitPane,
    isEditingUrl: Boolean,
    isAiActive: Boolean = false,
    onStopAi: () -> Unit = {},
    urlDraft: String,
    focusRequester: FocusRequester,
    onUrlDraftChange: (String) -> Unit,
    onStartEditingUrl: () -> Unit,
    onSubmitUrl: () -> Unit,
    onCancelEditUrl: () -> Unit,
    onReloadOrStop: () -> Unit,
    onGoBack: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenIzyDownloader: () -> Unit = {},
    onTogglePinCurrent: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPinned = selectedTab?.isPinned == true
    val isStartPage = selectedTab == null || selectedTab.isStartPage
    val isLoading = selectedTab?.isLoading == true
    val pillBorder = when {
        isEditingUrl -> KronoColors.ChronoAmber
        isPinned -> KronoColors.ChronoAmber.copy(alpha = 0.65f)
        isSplitScreen -> KronoColors.FrozenIce.copy(alpha = 0.65f)
        else -> KronoColors.HairlineStrong
    }

    val aiInfinite = androidx.compose.animation.core.rememberInfiniteTransition(label = "addrAiGlow")
    val aiShift by aiInfinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1900,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "addrAiShift",
    )
    val aiBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF06B6D4),
            Color(0xFF2563EB),
            Color(0xFF8B5CF6),
            Color(0xFFEC4899),
            Color(0xFF22D3EE),
        ),
        start = androidx.compose.ui.geometry.Offset(600f * aiShift, 0f),
        end = androidx.compose.ui.geometry.Offset(600f * (1f - aiShift), 140f),
    )

    // On Start Page: clean minimal Chrome-style action dock with unified rounded glass icon style
    if (isStartPage && !isEditingUrl) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(56.dp)
                .shadow(14.dp, RoundedCornerShape(KronoRadii.Pill), clip = false)
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.Glass)
                .then(
                    if (isAiActive) {
                        Modifier.border(2.2.dp, aiBorderBrush, RoundedCornerShape(KronoRadii.Pill))
                    } else {
                        Modifier.border(1.dp, KronoColors.HairlineStrong, RoundedCornerShape(KronoRadii.Pill))
                    },
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KronoColors.ChronoAmber.copy(alpha = 0.14f))
                    .border(1.dp, KronoColors.ChronoAmber.copy(alpha = 0.32f), CircleShape)
                    .clickable(onClick = onOpenIzyDownloader),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = "IzyDownloader",
                    tint = KronoColors.ChronoAmber,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KronoColors.SurfaceElevated.copy(alpha = 0.7f))
                    .border(1.dp, KronoColors.Hairline, CircleShape)
                    .clickable(onClick = onOpenDownloads),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Téléchargements",
                    tint = KronoColors.InkPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KronoColors.SurfaceElevated.copy(alpha = 0.7f))
                    .border(1.dp, KronoColors.Hairline, CircleShape)
                    .clickable(onClick = onOpenTabs),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .border(
                            1.7.dp,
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KronoColors.SurfaceElevated.copy(alpha = 0.7f))
                    .border(
                        1.dp,
                        if (pinnedCount > 0) KronoColors.ChronoAmber.copy(alpha = 0.55f) else KronoColors.Hairline,
                        CircleShape,
                    )
                    .clickable(onClick = onOpenTools),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "Menu Krono",
                    tint = if (pinnedCount > 0) KronoColors.ChronoAmber else KronoColors.InkPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isAiActive,
                enter = androidx.compose.animation.scaleIn(
                    androidx.compose.animation.core.spring(dampingRatio = 0.65f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
                ) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
            ) {
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(KronoRadii.Pill))
                        .background(aiBorderBrush)
                        .clickable(onClick = onStopAi)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Arrêter Krono IA",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "IA",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                }
            }
        }
        return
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
                .then(
                    if (isAiActive) {
                        Modifier.border(2.2.dp, aiBorderBrush, RoundedCornerShape(KronoRadii.Pill))
                    } else {
                        Modifier.border(1.dp, pillBorder, RoundedCornerShape(KronoRadii.Pill))
                    },
                )
                .clickable(enabled = !isEditingUrl, onClick = onStartEditingUrl)
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isEditingUrl) {
                var urlFieldValue by remember(isEditingUrl) {
                    mutableStateOf(
                        androidx.compose.ui.text.input.TextFieldValue(
                            text = urlDraft,
                            selection = androidx.compose.ui.text.TextRange(0, urlDraft.length),
                        ),
                    )
                }
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = urlFieldValue,
                    onValueChange = { next ->
                        urlFieldValue = next
                        onUrlDraftChange(next.text)
                    },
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSubmitUrl() },
                        onGo = { onSubmitUrl() },
                    ),
                    decorationBox = { inner ->
                        if (urlFieldValue.text.isEmpty()) {
                            Text(
                                text = "Rechercher sur ${searchEngine.displayName} ou URL…",
                                fontSize = 13.5.sp,
                                color = KronoColors.InkMuted,
                            )
                        }
                        inner()
                    },
                )
                IconButton(onClick = onCancelEditUrl, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Annuler",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(KronoColors.ChronoAmber)
                        .clickable(onClick = onSubmitUrl),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Aller",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                IconButton(onClick = onGoBack, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (selectedTab?.canGoBack == true) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Home,
                        contentDescription = "Retour",
                        tint = KronoColors.InkPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = KronoColors.ChronoAmber,
                    )
                    Spacer(Modifier.width(7.dp))
                } else if (selectedTab != null && !selectedTab.isStartPage && selectedTab.url.isNotBlank()) {
                    val badge = selectedTab.displayHost.trim().take(1).uppercase().ifBlank { "K" }
                    com.krono.browser.core.designsystem.KronoFavicon(
                        urlOrHost = selectedTab.url,
                        fallbackBadge = badge,
                        fallbackColor = KronoColors.SurfaceElevated,
                        size = 18.dp,
                        cornerRadius = 5.dp,
                    )
                    Spacer(Modifier.width(7.dp))
                }
                if (selectedTab?.isPrivate == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFA855F7).copy(alpha = 0.22f))
                            .border(1.dp, Color(0xFFA855F7).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "PRIVÉ",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD8B4FE),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                } else if (selectedTab?.sessionProfile?.contextId != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF06B6D4).copy(alpha = 0.20f))
                            .border(1.dp, Color(0xFF06B6D4).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = selectedTab.sessionProfile.shortTag,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF67E8F9),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                val prefix = if (isSplitScreen) {
                    if (activePane == SplitPane.PRIMARY) "[H] " else "[B] "
                } else {
                    ""
                }
                val hostLabel = selectedTab?.displayHost ?: ""
                val rawTitle = selectedTab?.title?.trim().orEmpty()
                val showTitle = rawTitle.isNotBlank() &&
                    !rawTitle.equals(hostLabel, ignoreCase = true) &&
                    !rawTitle.startsWith("http://", ignoreCase = true) &&
                    !rawTitle.startsWith("https://", ignoreCase = true) &&
                    !rawTitle.startsWith("data:", ignoreCase = true)
                if (showTitle) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "$prefix$rawTitle",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KronoColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14.sp,
                        )
                        Text(
                            text = hostLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Normal,
                            color = KronoColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 12.sp,
                        )
                    }
                } else {
                    Text(
                        text = "$prefix$hostLabel",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = KronoColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                IconButton(onClick = onTogglePinCurrent, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Mode Tâche Longue",
                        tint = if (isPinned) KronoColors.ChronoAmber else KronoColors.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onReloadOrStop, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = "Recharger",
                        tint = KronoColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenTabs),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .border(
                                1.7.dp,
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

                androidx.compose.animation.AnimatedVisibility(
                    visible = isAiActive,
                    enter = androidx.compose.animation.scaleIn(
                        androidx.compose.animation.core.spring(dampingRatio = 0.65f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
                    ) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
                ) {
                    Row(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(KronoRadii.Pill))
                            .background(aiBorderBrush)
                            .clickable(onClick = onStopAi)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Arrêter Krono IA",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "IA",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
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
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "Menu Krono",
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
    onViewReady: (GeckoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewRef by remember { mutableStateOf<GeckoView?>(null) }
    var rawPullProgress by remember { mutableFloatStateOf(0f) }
    var isDraggingPull by remember { mutableStateOf(false) }
    val pullProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = rawPullProgress,
        animationSpec = if (isDraggingPull) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
            )
        },
        label = "pullRefreshProgress",
    )

    DisposableEffect(engineManager) {
        onDispose {
            viewRef?.let { engineManager.detachFromView(it) }
        }
    }

    Box(modifier = modifier.background(KronoColors.Canvas)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val gecko = GeckoView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
                PullToRefreshGeckoContainer(
                    context = context,
                    geckoView = gecko,
                    isAtTop = { engineManager.isTabAtTop(tabId) },
                    onPullProgress = { p, dragging ->
                        isDraggingPull = dragging
                        rawPullProgress = p
                    },
                    onRefresh = {
                        isDraggingPull = false
                        rawPullProgress = 0f
                        engineManager.reloadFocusedTab()
                    },
                ).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    engineManager.attachTabToView(tabId, gecko)
                    viewRef = gecko
                    onViewReady(gecko)
                }
            },
            update = { container ->
                val gecko = container.geckoView
                container.isAtTop = { engineManager.isTabAtTop(tabId) }
                engineManager.attachTabToView(tabId, gecko)
                onViewReady(gecko)
            },
        )

        // Visual Pull-to-Refresh floating indicator with progressive cancel & threshold glow
        if (pullProgress > 0.04f) {
            val isArmed = pullProgress >= 1f
            val yOffset = (pullProgress * 58f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = yOffset - 16.dp)
                    .size(40.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (isArmed) KronoColors.ChronoAmberDim else KronoColors.Surface)
                    .border(
                        1.5.dp,
                        if (isArmed) KronoColors.ChronoAmber else KronoColors.HairlineStrong,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = if (isArmed) "Relâcher pour actualiser" else "Tirer pour actualiser",
                    tint = if (isArmed) KronoColors.ChronoAmber else KronoColors.InkPrimary.copy(alpha = pullProgress.coerceIn(0.35f, 1f)),
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(pullProgress * 320f),
                )
            }
        }
    }
}

private class PullToRefreshGeckoContainer(
    context: Context,
    val geckoView: GeckoView,
    var isAtTop: () -> Boolean,
    private val onPullProgress: (progress: Float, isDragging: Boolean) -> Unit,
    private val onRefresh: () -> Unit,
) : FrameLayout(context) {

    private var startX = 0f
    private var startY = 0f
    private var trackingPull = false
    private var pullEngaged = false
    private var armedHapticFired = false
    private val startSlopPx = 85f
    private val triggerThresholdPx = 285f

    init {
        addView(geckoView)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                armedHapticFired = false
                pullEngaged = false
                if (ev.pointerCount == 1 && isAtTop()) {
                    startX = ev.rawX
                    startY = ev.rawY
                    trackingPull = true
                } else {
                    trackingPull = false
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                trackingPull = false
                pullEngaged = false
                armedHapticFired = false
                onPullProgress(0f, false)
            }
            MotionEvent.ACTION_MOVE -> {
                if (trackingPull) {
                    val dx = kotlin.math.abs(ev.rawX - startX)
                    val dy = ev.rawY - startY

                    // Cancel if user scrolled away from top or swiped mostly horizontally before engaging pull
                    if (!isAtTop() || (!pullEngaged && dx > 44f && dx > dy * 0.8f)) {
                        trackingPull = false
                        pullEngaged = false
                        armedHapticFired = false
                        onPullProgress(0f, false)
                    } else if (dy <= 0f) {
                        // Smoothly retract to 0 when sliding back above origin
                        pullEngaged = false
                        armedHapticFired = false
                        onPullProgress(0f, true)
                    } else if (dy > startSlopPx) {
                        pullEngaged = true
                        val progress = ((dy - startSlopPx) / (triggerThresholdPx - startSlopPx)).coerceIn(0f, 1.15f)
                        val isArmed = progress >= 1f
                        if (isArmed && !armedHapticFired) {
                            armedHapticFired = true
                            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        } else if (!isArmed && armedHapticFired) {
                            // User slid finger back up to cancel refresh
                            armedHapticFired = false
                            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        }
                        onPullProgress(progress, true)
                    } else if (pullEngaged) {
                        // Sliding finger back up below startSlopPx visibly shrinks & cancels the indicator
                        armedHapticFired = false
                        onPullProgress(0f, true)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (trackingPull) {
                    val dy = ev.rawY - startY
                    val wasEngaged = pullEngaged
                    trackingPull = false
                    pullEngaged = false
                    armedHapticFired = false
                    if (ev.actionMasked == MotionEvent.ACTION_UP && wasEngaged && dy >= triggerThresholdPx && isAtTop()) {
                        onRefresh()
                    } else {
                        onPullProgress(0f, false)
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

private fun resolveMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "pdf" -> "application/pdf"
        "apk" -> "application/vnd.android.package-archive"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}

private fun openDownloadedFile(context: Context, item: DownloadTaskItem) {
    val file = File(item.outputPath)
    if (!file.exists()) {
        Toast.makeText(context, "Fichier introuvable sur l'appareil", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = resolveMimeType(item.fileName)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Ouvrir avec"))
    }.onFailure {
        Toast.makeText(context, "Aucune application compatible pour ouvrir ce fichier", Toast.LENGTH_SHORT).show()
    }
}

private fun shareDownloadedFile(context: Context, item: DownloadTaskItem) {
    val file = File(item.outputPath)
    if (!file.exists()) {
        Toast.makeText(context, "Fichier introuvable sur l'appareil", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = resolveMimeType(item.fileName)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, item.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Partager ${item.fileName}"))
    }.onFailure {
        Toast.makeText(context, "Impossible de partager ce fichier", Toast.LENGTH_SHORT).show()
    }
}
