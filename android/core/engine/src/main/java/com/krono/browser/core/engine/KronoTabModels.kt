package com.krono.browser.core.engine

import java.util.UUID

enum class TabLifecycleState {
    /** Protected tab: GeckoSession stays active (`setActive(true)`) even in background/screen-off. */
    PINNED_LONG_TASK,

    /** Standard live tab with an open GeckoSession in memory. */
    ACTIVE,

    /** Unloaded tab: GeckoSession closed to reclaim RAM; URL & SessionState preserved for instant wake. */
    FROZEN,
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
    val lifecycleState: TabLifecycleState = TabLifecycleState.ACTIVE,
    val pinnedSinceEpochMs: Long? = null,
    val isStartPage: Boolean = true,
) {
    val isPinned: Boolean
        get() = lifecycleState == TabLifecycleState.PINNED_LONG_TASK

    val isFrozen: Boolean
        get() = lifecycleState == TabLifecycleState.FROZEN

    val displayHost: String
        get() {
            if (isStartPage || url.isBlank()) return "krono://start"
            return url
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
        }
}

data class KronoBrowserState(
    val tabs: List<KronoTab> = emptyList(),
    val selectedTabId: String = "",
) {
    val selectedTab: KronoTab?
        get() = tabs.firstOrNull { it.id == selectedTabId } ?: tabs.firstOrNull()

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
