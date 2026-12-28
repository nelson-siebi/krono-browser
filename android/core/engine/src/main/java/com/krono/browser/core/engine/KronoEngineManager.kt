package com.krono.browser.core.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

data class BrowserSessionState(
    val currentUrl: String = DEFAULT_TEST_URL,
    val title: String = "Krono",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isLongTaskPinned: Boolean = false,
    val isSessionActive: Boolean = true,
) {
    companion object {
        const val DEFAULT_TEST_URL = "http://10.0.2.2:8765"
    }
}

/**
 * Owns the process-scoped [GeckoRuntime] and primary [GeckoSession].
 *
 * By keeping the session here (application scope) instead of inside the Activity,
 * the Gecko content process and JavaScript timers can remain alive when the user
 * switches to another app (e.g., WhatsApp) or turns off the screen while
 * [BrowserSessionState.isLongTaskPinned] is enabled.
 */
class KronoEngineManager(appContext: Context) {

    private val runtime: GeckoRuntime
    val session: GeckoSession

    private val _state = MutableStateFlow(BrowserSessionState())
    val state: StateFlow<BrowserSessionState> = _state.asStateFlow()

    init {
        val runtimeSettings = GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(true)
            .consoleOutput(true)
            .build()

        runtime = GeckoRuntime.create(appContext, runtimeSettings)
        session = GeckoSession().apply {
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    if (!url.isNullOrBlank()) {
                        _state.update { it.copy(currentUrl = url) }
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                    _state.update { it.copy(canGoBack = canGoBack) }
                }

                override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                    _state.update { it.copy(canGoForward = canGoForward) }
                }
            }

            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) {
                        _state.update { it.copy(title = title) }
                    }
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    _state.update { it.copy(isLoading = true, progress = 10, currentUrl = url) }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    _state.update { it.copy(progress = progress) }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    _state.update { it.copy(isLoading = false, progress = 100) }
                }
            }
        }

        session.open(runtime)
        session.setActive(true)
    }

    fun loadUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
        _state.update { it.copy(currentUrl = normalized) }
        session.loadUri(normalized)
    }

    fun reload() {
        session.reload()
    }

    fun goBack() {
        if (_state.value.canGoBack) {
            session.goBack()
        }
    }

    fun goForward() {
        if (_state.value.canGoForward) {
            session.goForward()
        }
    }

    /**
     * Pins or unpins the session for Long-Task Mode.
     * When pinned, GeckoSession stays active (`setActive(true)`) even when the Activity
     * moves to the background or the display turns off.
     */
    fun setLongTaskPinned(pinned: Boolean) {
        _state.update { it.copy(isLongTaskPinned = pinned) }
        if (pinned) {
            session.setActive(true)
            _state.update { it.copy(isSessionActive = true) }
        }
    }

    /**
     * Called by the host Activity when it enters or leaves the foreground.
     */
    fun onHostForegroundChanged(inForeground: Boolean) {
        val shouldStayActive = inForeground || _state.value.isLongTaskPinned
        session.setActive(shouldStayActive)
        _state.update { it.copy(isSessionActive = shouldStayActive) }
    }

    fun attachToView(geckoView: GeckoView) {
        if (geckoView.session !== session) {
            geckoView.setSession(session)
        }
    }

    fun detachFromView(geckoView: GeckoView) {
        if (geckoView.session === session) {
            geckoView.releaseSession()
        }
    }
}
