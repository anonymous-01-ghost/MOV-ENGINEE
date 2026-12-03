package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.ProviderHttpResponse
import com.vmox.enginee.network.ProviderHttpTransport
import com.vmox.enginee.network.ProviderRequestPolicy
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.source.HtmlMetadataCatalogSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class HtmlMetadataCatalogSourceTest {

    @Test
    fun searchExtractsCatalogItemsFromStructuredHtml() = runTest {
        val transport = FakeTransport(
            mapOf(
                "https://catalog.example.org/search?q=sample" to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <script type="application/ld+json">
                    {
                      "@type": "ItemList",
                      "itemListElement": [
                        {"@type":"ListItem","item":{
                          "@type":"Movie",
                          "name":"Sample Film",
                          "url":"https://catalog.example.org/movies/sample",
                          "description":"Sample synopsis",
                          "datePublished":"2021-01-01"
                        }},
                        {"@type":"ListItem","item":{
                          "@type":"TVSeries",
                          "name":"Sample Series",
                          "url":"https://catalog.example.org/series/sample"
                        }}
                      ]
                    }
                    </script>
                    """.trimIndent()
                )
            )
        )
        val source = source(transport)

        val page = source.search(CatalogQuery(text = "sample", pageSize = 10))

        assertEquals(2, page.items.size)
        assertEquals("Sample Film", page.items[0].title)
        assertEquals("https://catalog.example.org/movies/sample", page.items[0].id)
        assertEquals(MediaKind.SERIES, page.items[1].kind)
        assertFalse(page.hasMore)
    }

    @Test
    fun searchAppliesKindFilterAndPagination() = runTest {
        val transport = FakeTransport(
            mapOf(
                "https://catalog.example.org/search?q=sample" to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <script type="application/ld+json">
                    {
                      "@type":"ItemList",
                      "itemListElement":[
                        {"@type":"ListItem","item":{"@type":"Movie","name":"Movie A","url":"https://catalog.example.org/a"}},
                        {"@type":"ListItem","item":{"@type":"Movie","name":"Movie B","url":"https://catalog.example.org/b"}},
                        {"@type":"ListItem","item":{"@type":"TVSeries","name":"Series C","url":"https://catalog.example.org/c"}}
                      ]
                    }
                    </script>
                    """.trimIndent()
                )
            )
        )
        val page = source(transport).search(
            CatalogQuery(text = "sample", kind = MediaKind.MOVIE, page = 1, pageSize = 1)
        )

        assertEquals(1, page.items.size)
        assertEquals("Movie A", page.items.single().title)
        assertEquals(1, page.page)
        assertEquals(true, page.hasMore)
    }

    @Test
    fun detailsExtractSynopsisAndSeasonEpisodeMetadata() = runTest {
        val detailsUrl = "https://catalog.example.org/series/details"
        val transport = FakeTransport(
            mapOf(
                detailsUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <script type="application/ld+json">
                    {
                      "@type":"TVSeries",
                      "name":"Complete Series",
                      "description":"Complete synopsis",
                      "containsSeason":[{
                        "@type":"TVSeason",
                        "seasonNumber":1,
                        "episode":[
                          {"@type":"TVEpisode","episodeNumber":1,"name":"Pilot"}
                        ]
                      }]
                    }
                    </script>
                    """.trimIndent()
                )
            )
        )
        val item = CatalogItem(
            id = "series-id",
            sourceId = "sample-html",
            title = "Old title",
            kind = MediaKind.SERIES
        )

        val result = source(transport, detailsUrl).getDetails(item)

        assertNotNull(result)
        assertEquals("Complete Series", result.item.title)
        assertEquals("Complete synopsis", result.synopsis)
        assertEquals("Pilot", result.seasons.single().episodes.single().title)
    }

    @Test
    fun detailsReturnsNullForNotFound() = runTest {
        val transport = FakeTransport(
            mapOf("https://catalog.example.org/details/missing" to ProviderHttpResponse(404, emptyMap(), ""))
        )
        val item = CatalogItem("missing", "sample-html", "Missing", MediaKind.MOVIE)

        assertNull(source(transport).getDetails(item))
    }

    private fun source(
        transport: FakeTransport,
        detailsUrl: String = "https://catalog.example.org/details/missing"
    ) = HtmlMetadataCatalogSource(
        id = "sample-html",
        displayName = "Sample HTML catalog",
        client = SafeProviderClient(
            transport,
            ProviderRequestPolicy(setOf("catalog.example.org"))
        ),
        searchPageUrl = { "https://catalog.example.org/search?q=${it.text}" },
        detailsPageUrl = { detailsUrl }
    )

    private class FakeTransport(
        private val responses: Map<String, ProviderHttpResponse>
    ) : ProviderHttpTransport {
        override suspend fun get(
            url: String,
            headers: Map<String, String>
        ): ProviderHttpResponse = responses[url]
            ?: ProviderHttpResponse(500, emptyMap(), "No fixture for requested URL: $url")
    }
}
