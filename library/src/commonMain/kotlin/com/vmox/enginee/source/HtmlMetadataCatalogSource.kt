package com.vmox.enginee.source

import com.vmox.enginee.metadata.PageMetadataExtractor
import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.SafeProviderClient

/**
 * Catalog source for provider-authorized HTML pages that publish structured metadata.
 *
 * Search and details URLs are supplied by the provider adapter from its documented
 * page contract. Results are built from JSON-LD/Open Graph metadata. This class does
 * not search HTML for embedded players or media stream URLs.
 */
class HtmlMetadataCatalogSource(
    override val id: String,
    override val displayName: String,
    private val client: SafeProviderClient,
    private val searchPageUrl: (CatalogQuery) -> String,
    private val detailsPageUrl: (CatalogItem) -> String,
    private val defaultKind: MediaKind = MediaKind.MOVIE,
    private val headers: Map<String, String> = emptyMap()
) : MediaSource {

    init {
        require(id.isNotBlank()) { "Source id must not be blank" }
        require(displayName.isNotBlank()) { "Source display name must not be blank" }
    }

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val response = client.get(searchPageUrl(query), headers)
        check(response.isSuccessful) {
            "Catalog page request failed with HTTP ${response.statusCode}"
        }

        val extracted = PageMetadataExtractor.extract(
            html = response.body,
            fallbackKind = query.kind ?: defaultKind
        )
            .asSequence()
            .filter { query.kind == null || it.kind == query.kind }
            .mapNotNull { metadata ->
                val stablePageUrl = metadata.pageUrl ?: return@mapNotNull null
                CatalogItem(
                    id = stablePageUrl,
                    sourceId = id,
                    title = metadata.title,
                    kind = metadata.kind,
                    description = metadata.description,
                    releaseYear = metadata.releaseYear,
                    posterUrl = metadata.posterUrl,
                    genres = metadata.genres
                )
            }
            .distinctBy(CatalogItem::id)
            .toList()

        val offset = (query.page - 1) * query.pageSize
        val pageItems = extracted.drop(offset).take(query.pageSize)
        return CatalogPage(
            items = pageItems,
            page = query.page,
            hasMore = extracted.size > offset + pageItems.size
        )
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id) { "The catalog item belongs to another source" }

        val url = detailsPageUrl(item)
        val response = client.get(url, headers)
        if (response.statusCode == 404) return null
        check(response.isSuccessful) {
            "Catalog details request failed with HTTP ${response.statusCode}"
        }

        val metadata = PageMetadataExtractor.extract(
            html = response.body,
            fallbackKind = item.kind,
            fallbackPageUrl = url
        ).firstOrNull { it.kind == item.kind } ?: return null

        val enrichedItem = item.copy(
            title = metadata.title,
            description = metadata.description ?: item.description,
            releaseYear = metadata.releaseYear ?: item.releaseYear,
            posterUrl = metadata.posterUrl ?: item.posterUrl,
            genres = metadata.genres.ifEmpty { item.genres }
        )

        return MediaDetails(
            item = enrichedItem,
            synopsis = metadata.description ?: item.description,
            seasons = metadata.seasons
        )
    }
}
