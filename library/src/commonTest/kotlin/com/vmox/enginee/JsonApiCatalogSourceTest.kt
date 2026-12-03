package com.vmox.enginee

import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.network.ProviderHttpResponse
import com.vmox.enginee.network.ProviderHttpTransport
import com.vmox.enginee.network.ProviderRequestPolicy
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.source.JsonApiCatalogSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JsonApiCatalogSourceTest {

    @Test
    fun jsonApiSearchParsesItemsSuccessfully() = runTest {
        val searchUrl = "https://api.example.org/search?keyword=Inception&page=1&pageSize=20"
        val transport = object : ProviderHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): ProviderHttpResponse {
                if (url == searchUrl) {
                    return ProviderHttpResponse(
                        200,
                        emptyMap(),
                        """
                        {
                          "items": [
                            {
                              "id": "mov-1",
                              "title": "Inception",
                              "kind": "movie",
                              "year": 2010,
                              "poster": "https://images.example.org/inception.jpg",
                              "genres": ["Sci-Fi"]
                            }
                          ],
                          "hasMore": false
                        }
                        """.trimIndent()
                    )
                }
                return ProviderHttpResponse(404, emptyMap(), "")
            }
        }

        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("api.example.org"))
        )

        val source = JsonApiCatalogSource(
            id = "test-api",
            displayName = "Test API",
            client = client,
            apiBaseUrl = "https://api.example.org"
        )

        val page = source.search(CatalogQuery(text = "Inception"))
        assertEquals(1, page.items.size)
        assertEquals("Inception", page.items[0].title)
        assertEquals(2010, page.items[0].releaseYear)
        assertEquals("https://images.example.org/inception.jpg", page.items[0].posterUrl)
    }
}
