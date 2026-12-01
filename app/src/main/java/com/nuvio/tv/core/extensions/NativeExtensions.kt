package com.nuvio.tv.core.extensions

import com.nuvio.tv.core.addons.EmbeddedAddonInterceptor
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.Meta

internal object UltimateHomeExtension : HomeOrderExtension {
    override val descriptor = ExtensionDescriptor(
        id = "ultimate.home", name = "Ultimate · Главная", priority = 100,
        capabilities = setOf(ExtensionCapability.HOME_ORDER)
    )
    override fun order(keys: List<String>): List<String> =
        EmbeddedAddonInterceptor.suggestHomeOrder(keys)
}

internal object UltimateArtworkExtension : CatalogCardExtension, DetailMetadataExtension {
    override val descriptor = ExtensionDescriptor(
        id = "ultimate.artwork", name = "Ultimate · Оформление карточек",
        capabilities = setOf(ExtensionCapability.CATALOG_CARD, ExtensionCapability.DETAIL_METADATA)
    )

    override fun decorateDetail(sourceAddonUrl: String, meta: Meta): CardArtworkPatch? {
        if (!EmbeddedAddonInterceptor.isEmbeddedUrl(sourceAddonUrl)) return null
        if (!meta.landscapePoster.isNullOrBlank()) return null
        return meta.background?.takeIf { it.startsWith("https://image.tmdb.org/") }
            ?.let { CardArtworkPatch(landscapePoster = it) }
    }

    override fun decorate(row: CatalogRow, card: MetaPreview): CardArtworkPatch? {
        if (!EmbeddedAddonInterceptor.isEmbeddedUrl(row.addonBaseUrl)) return null
        if (!card.landscapePoster.isNullOrBlank()) return null
        return card.background?.takeIf { it.startsWith("https://image.tmdb.org/") }
            ?.let { CardArtworkPatch(landscapePoster = it) }
    }
}

/** Compiled-in allowlist; external JS providers keep their existing isolated runtime. */
object NativeExtensions {
    val registry = NativeExtensionRegistry(listOf(UltimateHomeExtension, UltimateArtworkExtension))
}
