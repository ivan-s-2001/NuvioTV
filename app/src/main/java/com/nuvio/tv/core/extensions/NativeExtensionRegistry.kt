package com.nuvio.tv.core.extensions

import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.Meta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Versioned, trusted APK extension API. No reflection, downloaded DEX, arbitrary
 * Compose mutations, or access to credentials. Hooks are deliberately narrow.
 */
enum class ExtensionCapability { HOME_ORDER, CATALOG_CARD, DETAIL_METADATA }

data class ExtensionDescriptor(
    val id: String,
    val name: String,
    val apiVersion: Int = 1,
    val priority: Int = 0,
    val capabilities: Set<ExtensionCapability>
)

interface NativeExtension {
    val descriptor: ExtensionDescriptor
}

/** Receives only unsaved visible catalog keys; existing user choices are authoritative. */
interface HomeOrderExtension : NativeExtension {
    fun order(keys: List<String>): List<String>
}

/** Only an optional missing artwork field can be filled through v1. */
data class CardArtworkPatch(val landscapePoster: String? = null)

interface CatalogCardExtension : NativeExtension {
    fun decorate(row: CatalogRow, card: MetaPreview): CardArtworkPatch?
}

/** Detail hooks may fill optional artwork, not replace IDs, episodes or streams. */
interface DetailMetadataExtension : NativeExtension {
    fun decorateDetail(sourceAddonUrl: String, meta: Meta): CardArtworkPatch?
}

sealed interface ExtensionEvent {
    data class HomeOrderResolved(val rowCount: Int) : ExtensionEvent
    data class CatalogLoaded(val addonId: String, val itemCount: Int) : ExtensionEvent
    data class DetailLoaded(val type: String) : ExtensionEvent
    data class HookFailed(val extensionId: String, val capability: ExtensionCapability) : ExtensionEvent
}

/** Best-effort observation, not a blocking or replaying application command bus. */
class ExtensionEventBus {
    private val mutableEvents = MutableSharedFlow<ExtensionEvent>(
        replay = 0, extraBufferCapacity = 32, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<ExtensionEvent> = mutableEvents.asSharedFlow()
    internal fun publish(event: ExtensionEvent) { mutableEvents.tryEmit(event) }
}

class NativeExtensionRegistry(
    extensions: List<NativeExtension>,
    val eventBus: ExtensionEventBus = ExtensionEventBus()
) {
    companion object { const val API_VERSION = 1 }

    init {
        require(extensions.map { it.descriptor.id }.distinct().size == extensions.size) {
            "Duplicate native extension ID"
        }
        require(extensions.all { it.descriptor.apiVersion == API_VERSION }) {
            "Unsupported native extension API version"
        }
    }

    private val registered = extensions.sortedWith(
        compareByDescending<NativeExtension> { it.descriptor.priority }.thenBy { it.descriptor.id }
    ).toList()
    val descriptors: List<ExtensionDescriptor> get() = registered.map { it.descriptor }
    private val failures = ConcurrentHashMap<String, AtomicLong>()

    fun failureCounts(): Map<String, Long> = failures.mapValues { it.value.get() }

    private fun failed(extension: NativeExtension, capability: ExtensionCapability) {
        failures.computeIfAbsent(extension.descriptor.id) { AtomicLong() }.incrementAndGet()
        eventBus.publish(ExtensionEvent.HookFailed(extension.descriptor.id, capability))
    }

    fun orderHome(keys: List<String>): List<String> {
        var current = keys.toList()
        val expected = keys.groupingBy { it }.eachCount()
        for (extension in registered.filterIsInstance<HomeOrderExtension>()) {
            val capability = ExtensionCapability.HOME_ORDER
            if (capability !in extension.descriptor.capabilities) continue
            try {
                val result = extension.order(current.toList()).toList()
                // Extensions may reorder but never inject/drop/duplicate rows.
                if (result.groupingBy { it }.eachCount() != expected) {
                    failed(extension, capability)
                } else {
                    current = result
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed(extension, capability)
            }
        }
        eventBus.publish(ExtensionEvent.HomeOrderResolved(current.size))
        return current
    }

    fun decorateDetail(sourceAddonUrl: String, meta: Meta): Meta {
        var current = meta
        for (extension in registered.filterIsInstance<DetailMetadataExtension>()) {
            val capability = ExtensionCapability.DETAIL_METADATA
            if (capability !in extension.descriptor.capabilities) continue
            try {
                val landscape = extension.decorateDetail(sourceAddonUrl, current)?.landscapePoster
                    ?.takeIf { it.startsWith("https://") && it.length <= 2048 }
                if (current.landscapePoster.isNullOrBlank() && landscape != null) {
                    current = current.copy(landscapePoster = landscape)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed(extension, capability)
            }
        }
        eventBus.publish(ExtensionEvent.DetailLoaded(current.apiType))
        return current
    }

    fun decorateCatalog(row: CatalogRow): CatalogRow {
        var items = row.items
        for (extension in registered.filterIsInstance<CatalogCardExtension>()) {
            val capability = ExtensionCapability.CATALOG_CARD
            if (capability !in extension.descriptor.capabilities) continue
            try {
                val input = row.copy(items = items.toList())
                // Commit only after the whole page succeeds; no partial mutation.
                items = items.map { card ->
                    val patch = extension.decorate(input, card)
                    val landscape = patch?.landscapePoster
                        ?.takeIf { it.startsWith("https://") && it.length <= 2048 }
                    if (card.landscapePoster.isNullOrBlank() && landscape != null)
                        card.copy(landscapePoster = landscape)
                    else card
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed(extension, capability)
            }
        }
        eventBus.publish(ExtensionEvent.CatalogLoaded(row.addonId, items.size))
        return row.copy(items = items)
    }
}
