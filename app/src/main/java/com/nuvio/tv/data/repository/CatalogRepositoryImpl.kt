package com.nuvio.tv.data.repository

import android.content.Context
import android.util.Log
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.data.mapper.toDomainOrNull
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.data.mediaserver.messageRes
import com.nuvio.tv.data.mediaserver.serverFailure
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.repository.CatalogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AddonApi,
    private val layoutPreferenceDataStore: LayoutPreferenceDataStore,
    private val serverCatalog: ServerCatalog,
    private val tmdbCollectionSourceResolver: com.nuvio.tv.core.tmdb.TmdbCollectionSourceResolver,
    private val tmdbSettingsDataStore: com.nuvio.tv.data.local.TmdbSettingsDataStore,
    private val historyRecommendations: com.nuvio.tv.core.tmdb.LampaHistoryRecommendations
) : CatalogRepository {
    companion object {
        private const val TAG = "CatalogRepository"
    }

    override fun getCatalog(
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int,
        skipStep: Int,
        extraArgs: Map<String, String>,
        supportsSkip: Boolean,
        posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
    ): Flow<NetworkResult<CatalogRow>> = flow {
        emit(NetworkResult.Loading)

        if (com.nuvio.tv.domain.model.NativeLampaHomeCatalogs.isNative(addonBaseUrl)) {
            val provider = com.nuvio.tv.domain.model.NativeLampaHomeCatalogs
            val settings = tmdbSettingsDataStore.settings.first()
            val homeReleaseOnly = settings.onlyHomeReleasedCatalogs &&
                posterScreen == com.nuvio.tv.core.poster.CustomPosterScreen.HOME &&
                extraArgs["native_kind"] == null
            if (addonId == provider.ID && catalogId == provider.RECOMMENDATIONS_ID && type == "movie" && skip >= 0 && skip % provider.PAGE_SIZE == 0) {
                val items = historyRecommendations.load(settings.language, homeReleaseOnly)
                val pattern = layoutPreferenceDataStore.customPosterUrlPattern.first()
                val screens = layoutPreferenceDataStore.customPosterEnabledScreens.first()
                val pageItems = items.drop(skip).take(provider.PAGE_SIZE).withCustomPosterUrls(
                    com.nuvio.tv.core.poster.patternForScreen(pattern, posterScreen, screens))
                emit(NetworkResult.Success(CatalogRow(addonId = addonId, addonName = addonName,
                    addonBaseUrl = addonBaseUrl, catalogId = catalogId, catalogName = catalogName,
                    type = ContentType.MOVIE, items = pageItems, currentPage = skip / provider.PAGE_SIZE,
                    supportsSkip = true, skipStep = provider.PAGE_SIZE, nextSkip = skip + provider.PAGE_SIZE,
                    hasMore = skip + provider.PAGE_SIZE < items.size)))
                return@flow
            }
            val source = provider.source(catalogId, type, homeReleaseOnly, extraArgs["genre"],
                com.nuvio.tv.domain.model.NativeDiscoverFilters.fromArgs(extraArgs),
                extraArgs["native_kind"]?.let { name -> com.nuvio.tv.domain.model.NativeDiscoverKind.entries.firstOrNull { it.name == name } })
            if (addonId != provider.ID || source == null || skip < 0 || skip % provider.PAGE_SIZE != 0) {
                emit(NetworkResult.Error(context.getString(com.nuvio.tv.R.string.tmdb_error_load_source)))
                return@flow
            }
            val pattern = layoutPreferenceDataStore.customPosterUrlPattern.first()
            val screens = layoutPreferenceDataStore.customPosterEnabledScreens.first()
            tmdbCollectionSourceResolver.resolve(source, skip / provider.PAGE_SIZE + 1, homeReleaseOnly).collect { result ->
                when (result) {
                    is NetworkResult.Success -> {
                        val row = result.data
                        emit(NetworkResult.Success(row.copy(
                            addonId = addonId, addonName = addonName, addonBaseUrl = addonBaseUrl,
                            catalogId = catalogId, catalogName = catalogName, rawType = type,
                            items = row.items.withCustomPosterUrls(
                                com.nuvio.tv.core.poster.patternForScreen(pattern, posterScreen, screens)
                            ),
                            currentPage = (row.currentPage - 1).coerceAtLeast(0),
                            supportsSkip = true, skipStep = provider.PAGE_SIZE,
                            nextSkip = row.currentPage * provider.PAGE_SIZE
                        )))
                    }
                    is NetworkResult.Error -> emit(result)
                    NetworkResult.Loading -> Unit
                }
            }
            return@flow
        }

        if (ServerCatalog.isServerAddon(addonBaseUrl)) {
            val row = try {
                serverCatalog.catalog(addonBaseUrl, addonId, addonName, catalogId, catalogName, type, skip, extraArgs)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                emit(NetworkResult.Error(context.getString(error.serverFailure().messageRes())))
                return@flow
            }
            emit(NetworkResult.Success(row))
            return@flow
        }

        val url = buildCatalogUrl(addonBaseUrl, type, catalogId, skip, extraArgs)
        Log.d(
            TAG,
            "Fetching catalog addonId=$addonId addonName=$addonName type=$type catalogId=$catalogId skip=$skip skipStep=$skipStep supportsSkip=$supportsSkip url=$url"
        )

        when (val result = safeApiCall(context) { api.getCatalog(url) }) {
            is NetworkResult.Success -> {
                val rawItemCount = result.data.metas.size
                val posterPattern = layoutPreferenceDataStore.customPosterUrlPattern
                    .let { flow -> flow.first() }
                val enabledScreens = layoutPreferenceDataStore.customPosterEnabledScreens.first()

                val items = result.data.metas
                    .mapNotNull { it?.toDomainOrNull(type, addonBaseUrl) }
                    .distinctBy { it.id }
                    .withCustomPosterUrls(
                        com.nuvio.tv.core.poster.patternForScreen(posterPattern, posterScreen, enabledScreens)
                    )
                Log.d(
                    TAG,
                    "Catalog fetch success addonId=$addonId type=$type catalogId=$catalogId items=${items.size}"
                )

                val catalogRow = CatalogRow(
                    addonId = addonId,
                    addonName = addonName,
                    addonBaseUrl = addonBaseUrl,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = ContentType.fromString(type),
                    rawType = type,
                    items = items,
                    isLoading = false,
                    hasMore = supportsSkip && rawItemCount > 0,
                    currentPage = if (skipStep > 0) skip / skipStep else 0,
                    supportsSkip = supportsSkip,
                    skipStep = skipStep,
                    nextSkip = if (supportsSkip && rawItemCount > 0) skip + rawItemCount else skip,
                    extraArgs = extraArgs
                )
                emit(NetworkResult.Success(catalogRow))
            }
            is NetworkResult.Error -> {
                Log.w(
                    TAG,
                    "Catalog fetch failed addonId=$addonId type=$type catalogId=$catalogId code=${result.code} message=${result.message} url=$url"
                )
                emit(result)
            }
            NetworkResult.Loading -> { /* Already emitted */ }
        }
    }

    private fun buildCatalogUrl(
        baseUrl: String,
        type: String,
        catalogId: String,
        skip: Int,
        extraArgs: Map<String, String>
    ): String {
        val trimmedBase = baseUrl.trimEnd('/')
        val queryStart = trimmedBase.indexOf('?')
        val basePath = if (queryStart >= 0) trimmedBase.substring(0, queryStart).trimEnd('/') else trimmedBase
        val baseQuery = if (queryStart >= 0) trimmedBase.substring(queryStart) else ""

        val catalogPath = if (extraArgs.isEmpty()) {
            if (skip > 0) {
                "$basePath/catalog/$type/$catalogId/skip=$skip.json"
            } else {
                "$basePath/catalog/$type/$catalogId.json"
            }
        } else {
            val allArgs = LinkedHashMap<String, String>()
            allArgs.putAll(extraArgs)

            if (!allArgs.containsKey("skip") && skip > 0) {
                allArgs["skip"] = skip.toString()
            }

            val encodedArgs = allArgs.entries.joinToString("&") { (key, value) ->
                "${encodeArg(key)}=${encodeArg(value)}"
            }

            "$basePath/catalog/$type/$catalogId/$encodedArgs.json"
        }

        return catalogPath + baseQuery
    }

    private fun encodeArg(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
