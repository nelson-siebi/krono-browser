package com.krono.browser.core.extensions

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

data class KronoExtensionItem(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
)

data class CuratedExtension(
    val slug: String,
    val name: String,
    val summary: String,
    val xpiUrl: String,
)

data class ExtensionsUiState(
    val installed: List<KronoExtensionItem> = emptyList(),
    val isInstalling: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * Manages Firefox WebExtensions (.xpi) natively through GeckoView's [WebExtensionController].
 * Supports listing, installing from AMO/URL, enabling/disabling, and uninstalling.
 */
class KronoExtensionManager(runtime: GeckoRuntime) {

    private val controller: WebExtensionController = runtime.webExtensionController
    private val rawExtensions = LinkedHashMap<String, WebExtension>()

    private val _state = MutableStateFlow(ExtensionsUiState())
    val state: StateFlow<ExtensionsUiState> = _state.asStateFlow()

    init {
        refreshInstalled()
    }

    fun refreshInstalled() {
        controller.list().accept(
            { list ->
                rawExtensions.clear()
                val items = (list ?: emptyList()).map { ext ->
                    rawExtensions[ext.id] = ext
                    ext.toKronoItem()
                }
                _state.update { it.copy(installed = items, errorMessage = null) }
            },
            { err ->
                _state.update { it.copy(errorMessage = err?.message ?: "Impossible de lister les extensions") }
            },
        )
    }

    fun installFromUrl(xpiUrl: String) {
        val trimmed = xpiUrl.trim()
        if (trimmed.isEmpty()) return

        _state.update {
            it.copy(
                isInstalling = true,
                statusMessage = "Installation en cours…",
                errorMessage = null,
            )
        }

        controller.install(trimmed).accept(
            { ext ->
                if (ext != null) {
                    rawExtensions[ext.id] = ext
                }
                _state.update {
                    it.copy(
                        isInstalling = false,
                        statusMessage = "Extension installée : ${ext?.metaData?.name ?: ext?.id ?: "OK"}",
                        errorMessage = null,
                    )
                }
                refreshInstalled()
            },
            { err ->
                _state.update {
                    it.copy(
                        isInstalling = false,
                        statusMessage = null,
                        errorMessage = err?.message ?: "Échec de l'installation (.xpi invalide ou réseau)",
                    )
                }
            },
        )
    }

    fun setEnabled(extensionId: String, enabled: Boolean) {
        val ext = rawExtensions[extensionId] ?: return
        val result = if (enabled) {
            controller.enable(ext, WebExtensionController.EnableSource.USER)
        } else {
            controller.disable(ext, WebExtensionController.EnableSource.USER)
        }
        result.accept(
            { refreshInstalled() },
            { err ->
                _state.update { it.copy(errorMessage = err?.message ?: "Impossible de modifier l'état") }
            },
        )
    }

    fun uninstall(extensionId: String) {
        val ext = rawExtensions[extensionId] ?: return
        controller.uninstall(ext).accept(
            {
                rawExtensions.remove(extensionId)
                _state.update { it.copy(statusMessage = "Extension désinstallée", errorMessage = null) }
                refreshInstalled()
            },
            { err ->
                _state.update { it.copy(errorMessage = err?.message ?: "Échec de la désinstallation") }
            },
        )
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun WebExtension.toKronoItem(): KronoExtensionItem {
        val meta = metaData
        return KronoExtensionItem(
            id = id,
            name = meta?.name?.takeIf { it.isNotBlank() } ?: id,
            version = meta?.version?.takeIf { it.isNotBlank() } ?: "1.0",
            description = meta?.description ?: "",
            isEnabled = meta?.enabled ?: true,
            isBuiltIn = isBuiltIn,
        )
    }

    companion object {
        val CuratedCatalog = listOf(
            CuratedExtension(
                slug = "ublock-origin",
                name = "uBlock Origin",
                summary = "Bloqueur de publicités & trackers ultra-léger",
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
            ),
            CuratedExtension(
                slug = "darkreader",
                name = "Dark Reader",
                summary = "Mode sombre adaptatif sur tous les sites web",
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi",
            ),
            CuratedExtension(
                slug = "violentmonkey",
                name = "Violentmonkey",
                summary = "Exécution de scripts utilisateur (Userscripts)",
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/violentmonkey/latest.xpi",
            ),
            CuratedExtension(
                slug = "sponsorblock",
                name = "SponsorBlock",
                summary = "Saute automatiquement les segments sponsorisés YouTube",
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/sponsorblock/latest.xpi",
            ),
        )
    }
}
