package com.nuvio.tv.domain.model

/**
 * Artwork for the built-in thematic collection, inspired by Prisma Collections'
 * dedicated backdrop cards. Reuse matching, already-loaded TMDB rows, never
 * fetch a new request per tile. The resulting copy is presentation-only.
 */
internal object NativeCollectionArtwork {
    fun apply(
        collection: Collection,
        rows: List<CatalogRow>,
        onlyHomeReleased: Boolean,
        previous: Collection? = null
    ): Collection {
        if (collection.id != LampaCatalogPack.ID || !collection.backdropImageUrl.isNullOrBlank()) {
            return collection
        }
        val byRecipe = rows.asSequence()
            .filter { it.addonId == NativeLampaHomeCatalogs.ID &&
                NativeLampaHomeCatalogs.isNative(it.addonBaseUrl) && it.items.isNotEmpty() }
            .mapNotNull { row ->
                val recipe = NativeLampaHomeCatalogs.source(row.catalogId, row.apiType, onlyHomeReleased)
                    ?: return@mapNotNull null
                recipe.copy(title = "") to row.items
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, batches) -> batches.flatten() }
        val previousById = previous?.takeIf { it.id == collection.id }?.folders.orEmpty().associateBy { it.id }
        val usedCovers = collection.folders.mapNotNull { folder ->
            folder.coverImageUrl?.takeIf { it.isNotBlank() && !folder.generatedCover }
        }.toMutableSet()
        val folders = collection.folders.map { folder ->
            if (!folder.coverImageUrl.isNullOrBlank() || !folder.coverEmoji.isNullOrBlank() ||
                !folder.heroBackdropUrl.isNullOrBlank() || !folder.heroVideoUrl.isNullOrBlank() ||
                !folder.titleLogoUrl.isNullOrBlank() || !folder.focusGifUrl.isNullOrBlank() || folder.hideTitle) {
                return@map folder
            }
            val candidates = folder.sources.filterIsInstance<TmdbCollectionSource>()
                .flatMap { byRecipe[it.copy(title = "")].orEmpty() }
                .mapNotNull { item ->
                    val backdrop = item.background?.takeIf { it.isNotBlank() }
                        ?: item.landscapePoster?.takeIf { it.isNotBlank() }
                    val poster = item.rawPosterUrl?.takeIf { it.isNotBlank() }
                        ?: item.poster?.takeIf { it.isNotBlank() }
                    val cover = when (folder.tileShape) {
                        PosterShape.POSTER -> poster
                        PosterShape.LANDSCAPE -> backdrop
                        else -> backdrop ?: poster
                    } ?: return@mapNotNull null
                    cover to backdrop
                }.distinctBy { it.first }
            val oldCover = previousById[folder.id]?.takeIf { it.generatedCover }?.coverImageUrl
            val chosen = candidates.firstOrNull { it.first == oldCover && it.first !in usedCovers }
                ?: candidates.firstOrNull { it.first !in usedCovers }
                ?: return@map folder
            usedCovers += chosen.first
            folder.copy(coverImageUrl = chosen.first, heroBackdropUrl = chosen.second,
                generatedCover = true)
        }
        return if (folders == collection.folders) collection else collection.copy(folders = folders)
    }
}
