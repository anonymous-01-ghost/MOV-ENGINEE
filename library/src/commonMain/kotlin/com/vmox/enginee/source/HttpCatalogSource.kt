package com.vmox.enginee.source

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.network.SafeProviderClient

/**
 * Reusable catalog adapter for providers that expose a documented or authorized
 * HTTPS catalog endpoint. URL construction and response parsing stay provider-specific.
 */
interface CatalogResponseParser {
    fun parseSearch(body: String, query: CatalogQuery): CatalogPage
    fun parseDetails(body: String, item: CatalogItem): MediaDetails?
}

class HttpCatalogSource(
    override val id: String,
    override val displayName: String,
    private val client: SafeProviderClient,
    private val parser: CatalogResponseParser,
    private val searchUrl: (CatalogQuery) -> String,
    private val detailsUrl: (CatalogItem) -> String,
    private val headers: Map<String, String> = emptyMap()
) : MediaSource {
    init {
        require(id.isNotBlank()) { "Source id must not be blank" }
        require(displayName.isNotBlank()) { "Source display name must not be blank" }
    }

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val response = client.get(searchUrl(query), headers)
        check(response.isSuccessful) { "Catalog search failed with HTTP ${response.statusCode}" }
        return parser.parseSearch(response.body, query)
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id) { "The catalog item belongs to another source" }
        val response = client.get(detailsUrl(item), headers)
        if (response.statusCode == 404) return null
        check(response.isSuccessful) { "Catalog details failed with HTTP ${response.statusCode}" }
        return parser.parseDetails(response.body, item)
    }
}
