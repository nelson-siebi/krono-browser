package com.krono.browser.core.storage

/**
 * Pluggable contract for connecting future Nelsius Studio services (News / Actualités,
 * NelsiusPay alerts, widgets, or partner feeds) into Krono Start Page without modifying core code.
 */
data class KronoFeedCard(
    val id: String,
    val sourceName: String,
    val category: String,
    val title: String,
    val summary: String,
    val targetUrl: String,
    val imageUrl: String? = null,
    val publishedAtEpochMs: Long = System.currentTimeMillis(),
)

interface KronoFeedProvider {
    val providerId: String
    val displayName: String
    suspend fun fetchFeed(limit: Int = 10): List<KronoFeedCard>
}

/**
 * Central modular registry for optional Start-Page services (e.g. Nelsius News).
 * Register any [KronoFeedProvider] at app startup or via a feature module.
 */
object KronoServiceRegistry {
    private val providers = LinkedHashMap<String, KronoFeedProvider>()

    fun registerFeedProvider(provider: KronoFeedProvider) {
        providers[provider.providerId] = provider
    }

    fun unregisterFeedProvider(providerId: String) {
        providers.remove(providerId)
    }

    fun listFeedProviders(): List<KronoFeedProvider> = providers.values.toList()
}
