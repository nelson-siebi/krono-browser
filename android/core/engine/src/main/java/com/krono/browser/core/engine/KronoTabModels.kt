package com.krono.browser.core.engine

import android.net.Uri
import java.util.UUID

enum class TabLifecycleState {
    /** Protected tab: GeckoSession stays active (`setActive(true)`) even in background/screen-off. */
    PINNED_LONG_TASK,

    /** Standard live tab with an open GeckoSession in memory. */
    ACTIVE,

    /** Unloaded tab: GeckoSession closed to reclaim RAM; URL & SessionState preserved for instant wake. */
    FROZEN,
}

enum class SplitPane {
    PRIMARY,
    SECONDARY,
}

enum class ContextMediaType {
    NONE,
    IMAGE,
    VIDEO,
    AUDIO,
}

data class ContextMenuRequest(
    val tabId: String,
    val linkUri: String?,
    val mediaUri: String?,
    val mediaType: ContextMediaType,
    val title: String?,
)

data class WebFileUploadRequest(
    val id: String = UUID.randomUUID().toString(),
    val allowMultiple: Boolean,
    val mimeTypes: List<String>,
    val onConfirmUris: (List<Uri>) -> Unit,
    val onCancel: () -> Unit,
)

data class WebPermissionRequest(
    val id: String = UUID.randomUUID().toString(),
    val host: String,
    val permissionLabel: String,
    val onGrant: () -> Unit,
    val onDeny: () -> Unit,
)

data class AndroidRuntimePermissionRequest(
    val id: String = UUID.randomUUID().toString(),
    val permissions: List<String>,
    val onResult: (granted: Boolean) -> Unit,
)

data class WebChoiceOption(
    val id: String,
    val label: String,
    val selected: Boolean,
)

sealed interface WebDialogRequest {
    data class Alert(
        val title: String,
        val message: String,
        val onDismiss: () -> Unit,
    ) : WebDialogRequest

    data class Confirm(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit,
    ) : WebDialogRequest

    data class TextInput(
        val title: String,
        val message: String,
        val defaultValue: String,
        val onConfirm: (String) -> Unit,
        val onCancel: () -> Unit,
    ) : WebDialogRequest

    data class ChoicePicker(
        val title: String,
        val options: List<WebChoiceOption>,
        val onSelect: (String) -> Unit,
        val onCancel: () -> Unit,
    ) : WebDialogRequest
}

data class WebExternalDownloadRequest(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val suggestedFileName: String?,
)

data class ExternalUriRequest(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val fallbackUrl: String? = null,
)

enum class DeviceUserAgentProfile(
    val label: String,
    val shortLabel: String,
    val isDesktopViewport: Boolean,
    val customUserAgent: String?,
) {
    ANDROID_MOBILE(
        label = "Android Mobile",
        shortLabel = "Android",
        isDesktopViewport = false,
        customUserAgent = null,
    ),
    WINDOWS_DESKTOP(
        label = "PC Windows",
        shortLabel = "Windows",
        isDesktopViewport = true,
        customUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    ),
    MACOS_DESKTOP(
        label = "macOS Desktop",
        shortLabel = "macOS",
        isDesktopViewport = true,
        customUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
    ),
    IPHONE_IOS(
        label = "iPhone (iOS)",
        shortLabel = "iPhone",
        isDesktopViewport = false,
        customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
    ),
    IPAD_TABLET(
        label = "iPad (Tablette)",
        shortLabel = "iPad",
        isDesktopViewport = true,
        customUserAgent = "Mozilla/5.0 (iPad; CPU OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
    ),
}

data class ClosedTabRecord(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val title: String,
    val closedAtMs: Long = System.currentTimeMillis(),
)

enum class KronoSessionProfile(
    val label: String,
    val shortTag: String,
    val contextId: String?,
) {
    SESSION_1(
        label = "Session 1 (Principal)",
        shortTag = "S1",
        contextId = null,
    ),
    SESSION_2(
        label = "Session 2 (Isolée)",
        shortTag = "S2",
        contextId = "krono_isolated_session_2",
    ),
}

data class KronoTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "Nouvel onglet",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val userAgentProfile: DeviceUserAgentProfile = DeviceUserAgentProfile.ANDROID_MOBILE,
    val lifecycleState: TabLifecycleState = TabLifecycleState.ACTIVE,
    val pinnedSinceEpochMs: Long? = null,
    val isStartPage: Boolean = true,
    val isPrivate: Boolean = false,
    val sessionProfile: KronoSessionProfile = KronoSessionProfile.SESSION_1,
) {
    val isPinned: Boolean
        get() = lifecycleState == TabLifecycleState.PINNED_LONG_TASK

    val isFrozen: Boolean
        get() = lifecycleState == TabLifecycleState.FROZEN

    val displayHost: String
        get() {
            if (isStartPage || url.isBlank()) return if (isPrivate) "krono://private" else "krono://start"
            return url
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
        }
}

data class KronoBrowserState(
    val tabs: List<KronoTab> = emptyList(),
    val recentlyClosedTabs: List<ClosedTabRecord> = emptyList(),
    val selectedTabId: String = "",
    val secondaryTabId: String? = null,
    val activePane: SplitPane = SplitPane.PRIMARY,
    val splitRatio: Float = 0.5f,
) {
    val isSplitScreen: Boolean
        get() = secondaryTabId != null && tabs.any { it.id == secondaryTabId }

    val selectedTab: KronoTab?
        get() = tabs.firstOrNull { it.id == selectedTabId } ?: tabs.firstOrNull()

    val secondaryTab: KronoTab?
        get() = secondaryTabId?.let { secId -> tabs.firstOrNull { it.id == secId } }

    /** The tab currently targeted by the omnibar, back, reload, Desktop Mode, and Pin controls. */
    val focusedTab: KronoTab?
        get() = if (isSplitScreen && activePane == SplitPane.SECONDARY) {
            secondaryTab ?: selectedTab
        } else {
            selectedTab
        }

    val pinnedTabs: List<KronoTab>
        get() = tabs.filter { it.lifecycleState == TabLifecycleState.PINNED_LONG_TASK }

    val activeStandardTabs: List<KronoTab>
        get() = tabs.filter { it.lifecycleState == TabLifecycleState.ACTIVE }

    val frozenTabs: List<KronoTab>
        get() = tabs.filter { it.lifecycleState == TabLifecycleState.FROZEN }

    val pinnedCount: Int
        get() = pinnedTabs.size

    val inMemorySessionCount: Int
        get() = tabs.count { !it.isFrozen && !it.isStartPage }
}
