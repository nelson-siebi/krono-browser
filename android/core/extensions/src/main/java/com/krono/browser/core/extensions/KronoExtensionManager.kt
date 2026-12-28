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
    val creator: String,
    val description: String,
    val permissions: List<String>,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
)

data class CuratedExtension(
    val slug: String,
    val name: String,
    val creator: String,
    val category: String,
    val rating: String,
    val badgeText: String,
    val accentHex: Long,
    val summary: String,
    val permissions: List<String>,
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
 * Supports listing with full metadata (creator, permissions, version), installing from AMO/URL,
 * enabling/disabling, and uninstalling.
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
                statusMessage = "Installation de l'extension…",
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
            creator = meta?.creatorName?.takeIf { it.isNotBlank() } ?: "Créateur WebExtension",
            description = meta?.description?.takeIf { it.isNotBlank() } ?: "Extension Firefox compatible GeckoView.",
            permissions = meta?.requiredPermissions?.toList() ?: emptyList(),
            isEnabled = meta?.enabled ?: true,
            isBuiltIn = isBuiltIn,
        )
    }

    companion object {
        val CuratedCatalog = listOf(
            CuratedExtension(
                slug = "ublock-origin",
                name = "uBlock Origin",
                creator = "Raymond Hill (gorhill)",
                category = "Sécurité",
                rating = "4.9 ★",
                badgeText = "uB",
                accentHex = 0xFFDC2626L,
                summary = "Bloqueur de publicités, trackers et scripts malveillants ultra-rapide et économe en RAM.",
                permissions = listOf("Accès aux requêtes réseau", "Stockage local", "Onglets du navigateur"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
            ),
            CuratedExtension(
                slug = "darkreader",
                name = "Dark Reader",
                creator = "Alexander Shutau",
                category = "Apparence",
                rating = "4.8 ★",
                badgeText = "DR",
                accentHex = 0xFF4F46E5L,
                summary = "Applique un thème sombre intelligent avec contrôle de luminosité et contraste sur tous les sites web.",
                permissions = listOf("Modifier le style des pages", "Stockage des préférences"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi",
            ),
            CuratedExtension(
                slug = "privacy-badger17",
                name = "Privacy Badger",
                creator = "Electronic Frontier Foundation",
                category = "Vie privée",
                rating = "4.7 ★",
                badgeText = "PB",
                accentHex = 0xFFD97706L,
                summary = "Apprend automatiquement à bloquer les traqueurs invisibles qui suivent votre navigation.",
                permissions = listOf("Analyse des cookies tiers", "Blocage réseau"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/privacy-badger17/latest.xpi",
            ),
            CuratedExtension(
                slug = "bitwarden-password-manager",
                name = "Bitwarden",
                creator = "Bitwarden Inc.",
                category = "Sécurité",
                rating = "4.8 ★",
                badgeText = "BW",
                accentHex = 0xFF2563EBL,
                summary = "Gestionnaire de mots de passe open-source chiffré avec remplissage automatique sécurisé.",
                permissions = listOf("Remplissage de formulaires", "Presse-papiers sécurisé", "Stockage chiffré"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/bitwarden-password-manager/latest.xpi",
            ),
            CuratedExtension(
                slug = "sponsorblock",
                name = "SponsorBlock",
                creator = "Ajay Ramachandran",
                category = "Média",
                rating = "4.9 ★",
                badgeText = "SB",
                accentHex = 0xFF059669L,
                summary = "Passe automatiquement les segments sponsorisés, intros et rappels sur YouTube.",
                permissions = listOf("Accès à youtube.com", "Stockage local"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/sponsorblock/latest.xpi",
            ),
            CuratedExtension(
                slug = "violentmonkey",
                name = "Violentmonkey",
                creator = "Gerald (gera2ld)",
                category = "DevTools",
                rating = "4.8 ★",
                badgeText = "VM",
                accentHex = 0xFF7C3AEDL,
                summary = "Exécutez vos propres UserScripts JavaScript pour personnaliser n'importe quel site web.",
                permissions = listOf("Injection de scripts utilisateur", "Stockage des scripts"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/violentmonkey/latest.xpi",
            ),
            CuratedExtension(
                slug = "cookie-editor",
                name = "Cookie-Editor",
                creator = "Moustachauve",
                category = "DevTools",
                rating = "4.7 ★",
                badgeText = "CK",
                accentHex = 0xFF0891B2L,
                summary = "Inspectez, modifiez, importez et exportez facilement les cookies de la page active.",
                permissions = listOf("Lecture/écriture cookies", "Onglet actif"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/cookie-editor/latest.xpi",
            ),
            CuratedExtension(
                slug = "istilldontcareaboutcookies",
                name = "I still don't care about cookies",
                creator = "OhMyGuus",
                category = "Productivité",
                rating = "4.8 ★",
                badgeText = "NC",
                accentHex = 0xFF0D9488L,
                summary = "Supprime automatiquement les bannières de consentement cookies gênantes sur le web.",
                permissions = listOf("Modification du DOM", "Règles de masquage"),
                xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/istilldontcareaboutcookies/latest.xpi",
            ),
        )
    }
}
