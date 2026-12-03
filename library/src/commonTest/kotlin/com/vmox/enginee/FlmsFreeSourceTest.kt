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

    private class FakeFlmsTransport(
        private val responses: Map<String, ProviderHttpResponse>
    ) : ProviderHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>): ProviderHttpResponse {
            return responses[url] ?: ProviderHttpResponse(404, emptyMap(), "")
        }
    }
}
