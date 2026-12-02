package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.ProviderHttpResponse
import com.vmox.enginee.network.ProviderHttpTransport
import com.vmox.enginee.network.ProviderRequestPolicy
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.source.CatalogResponseParser
import com.vmox.enginee.source.HttpCatalogSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class HttpCatalogSourceTest {
    private val item = CatalogItem(
        id = "movie-1",
        sourceId = "sample",
        title = "Sample",
        kind = MediaKind.MOVIE
    )

    @Test
    fun searchUsesConfiguredUrlAndParsesResponse() = runTest {
        val transport = FakeTransport(ProviderHttpResponse(200, emptyMap(), "catalog-body"))
        val source = source(transport)

        val page = source.search(CatalogQuery(text = "sample"))

        assertEquals("https://catalog.example.org/search?q=sample", transport.lastUrl)
        assertEquals("catalog-body", page.items.single().title)
    }

    @Test
    fun detailsReturnsNullForNotFound() = runTest {
        val source = source(FakeTransport(ProviderHttpResponse(404, emptyMap(), "")))

        assertNull(source.getDetails(item))
    }

    @Test
    fun detailsRejectsItemsFromAnotherSource() = runTest {
        val source = source(FakeTransport(ProviderHttpResponse(200, emptyMap(), "details")))

        assertFailsWith<IllegalArgumentException> {
            source.getDetails(item.copy(sourceId = "other"))
        }
    }

    @Test
    fun searchFailsForUnsuccessfulHttpResponse() = runTest {
        val source = source(FakeTransport(ProviderHttpResponse(503, emptyMap(), "")))

        assertFailsWith<IllegalStateException> {
            source.search(CatalogQuery(text = "sample"))
        }
    }

    private fun source(transport: FakeTransport) = HttpCatalogSource(
        id = "sample",
        displayName = "Sample catalog",
        client = SafeProviderClient(
            transport,
            ProviderRequestPolicy(setOf("catalog.example.org"))
        ),
        parser = object : CatalogResponseParser {
            override fun parseSearch(body: String, query: CatalogQuery) =
                CatalogPage(listOf(item.copy(title = body)), page = query.page, hasMore = false)

            override fun parseDetails(body: String, item: CatalogItem) =
                MediaDetails(item = item, synopsis = body)
        },
        searchUrl = { "https://catalog.example.org/search?q=${it.text}" },
        detailsUrl = { "https://catalog.example.org/details/${it.id}" }
    )

    private class FakeTransport(
        private val response: ProviderHttpResponse
    ) : ProviderHttpTransport {
        var lastUrl: String? = null
            private set

        override suspend fun get(
            url: String,
            headers: Map<String, String>
        ): ProviderHttpResponse {
            lastUrl = url
            return response
        }
    }
}
