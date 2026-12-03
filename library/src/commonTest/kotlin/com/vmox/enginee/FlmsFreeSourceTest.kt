package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.ProviderHttpResponse
import com.vmox.enginee.network.ProviderHttpTransport
import com.vmox.enginee.network.ProviderRequestPolicy
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.source.FlmsFreeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class FlmsFreeSourceTest {

    @Test
    fun resolveExtractsM3u8FromEmbedIframe() = runTest {
        val detailPageUrl = "https://ww8.123moviesfree.net/es/detail/drama/lucifer-season-6/1"
        val iframeUrl = "https://ww8.123moviesfree.net/embed/v/lucifer-ep1"
        val m3u8StreamUrl = "https://stream.server.org/hls/lucifer_s6_ep1.m3u8"

        val transport = FakeFlmsTransport(
            mapOf(
                detailPageUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <html>
                    <head><title>Lucifer Season 6 - 123MoviesFree</title></head>
                    <body>
                        <iframe src="/embed/v/lucifer-ep1"></iframe>
                    </body>
                    </html>
                    """.trimIndent()
                ),
                iframeUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <html>
                    <body>
                        <script>
                            var player = new Player({ file: "$m3u8StreamUrl" });
                        </script>
                    </body>
                    </html>
                    """.trimIndent()
                )
            )
        )

        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net", "stream.server.org"))
        )

        val source = FlmsFreeSource(client = client)
        val item = CatalogItem(
            id = detailPageUrl,
            sourceId = source.id,
            title = "Lucifer Season 6",
            kind = MediaKind.SERIES
        )

        val asset = source.resolve(item)
        assertNotNull(asset)
        assertEquals(m3u8StreamUrl, asset.url)
        assertEquals("application/x-mpegURL", asset.mimeType)
    }

    @Test
    fun searchHandlesDirectUrlInput() = runTest {
        val detailPageUrl = "https://ww8.123moviesfree.net/es/detail/drama/iIEC2maxVJiMixTXmzs02-Lucifer-Season-6/1"
        val transport = FakeFlmsTransport(
            mapOf(
                detailPageUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <html>
                    <head><title>Lucifer Season 6</title></head>
                    <body><h1>Lucifer</h1></body>
                    </html>
                    """.trimIndent()
                )
            )
        )
        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net"))
        )
        val source = FlmsFreeSource(client = client)
        val page = source.search(com.vmox.enginee.model.CatalogQuery(text = detailPageUrl))
        assertEquals(1, page.items.size)
        assertEquals(detailPageUrl, page.items[0].id)
    }

    @Test
    fun searchKeywordReturnsItemsOnSuccess() = runTest {
        val searchUrl = "https://ww8.123moviesfree.net/es/search?keyword=Inception"
        val transport = FakeFlmsTransport(
            mapOf(
                searchUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    """
                    <html>
                    <head><title>Inception</title></head>
                    <body>
                        <a href="/es/detail/movie/inception/1">Inception</a>
                    </body>
                    </html>
                    """.trimIndent()
                )
            )
        )
        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net"))
        )
        val source = FlmsFreeSource(client = client)
        val page = source.search(com.vmox.enginee.model.CatalogQuery(text = "Inception"))
        assertEquals(1, page.items.size)
        assertEquals("Inception", page.items[0].title)
    }

    @Test
    fun searchThrowsExceptionOnHttpError() = runTest {
        val transport = object : ProviderHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): ProviderHttpResponse {
                return ProviderHttpResponse(500, emptyMap(), "Error")
            }
        }
        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net"))
        )
        val source = FlmsFreeSource(client = client)
        assertFailsWith<IllegalStateException> {
            source.search(com.vmox.enginee.model.CatalogQuery(text = "Interstellar"))
        }
    }

    @Test
    fun safeProviderClientFollowsRedirectsSecurely() = runTest {
        val initialUrl = "https://ww8.123moviesfree.net/old-path"
        val redirectedUrl = "https://ww8.123moviesfree.net/new-path"
        val transport = FakeFlmsTransport(
            mapOf(
                initialUrl to ProviderHttpResponse(
                    301,
                    mapOf("Location" to redirectedUrl),
                    ""
                ),
                redirectedUrl to ProviderHttpResponse(
                    200,
                    emptyMap(),
                    "Success Body"
                )
            )
        )
        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net"))
        )
        val response = client.get(initialUrl)
        assertEquals(200, response.statusCode)
        assertEquals("Success Body", response.body)
    }

    @Test
    fun safeProviderClientThrowsOn3xxWithoutLocation() = runTest {
        val url = "https://ww8.123moviesfree.net/redirect-no-location"
        val transport = FakeFlmsTransport(
            mapOf(
                url to ProviderHttpResponse(
                    302,
                    emptyMap(),
                    ""
                )
            )
        )
        val client = SafeProviderClient(
            transport = transport,
            policy = ProviderRequestPolicy(setOf("ww8.123moviesfree.net"))
        )
        assertFailsWith<IllegalStateException> {
            client.get(url)
        }
    }

    private class FakeFlmsTransport(
        private val responses: Map<String, ProviderHttpResponse>
    ) : ProviderHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>): ProviderHttpResponse {
            return responses[url] ?: ProviderHttpResponse(404, emptyMap(), "")
        }
    }
}
