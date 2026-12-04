package com.vmox.enginee.source

import com.vmox.enginee.metadata.PageMetadataExtractor
import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.Episode
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.model.Season
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.playback.PlaybackAsset
import com.vmox.enginee.playback.PlaybackResolver

/**
 * Adaptador y extractor de enlaces para fuentes basadas en el catálogo de 123flmsfree (ww1.123flmsfree.com).
 *
 * Implementa [MediaSource] para búsqueda y detalles, y [PlaybackResolver] para extraer
 * la URL del video de reproducción (HLS .m3u8 o MP4) desde los reproductores e embebidos.
 */
class FlmsFreeSource(
    private val client: SafeProviderClient,
    override val id: String = SOURCE_ID,
    override val displayName: String = "123FlmsFree"
) : MediaSource, PlaybackResolver {

    override val sourceId: String get() = id

    private val iframeRegex = Regex("""(?is)<iframe\b[^>]*src=["']([^"']+)["']""")
    private val episodeLinkRegex = Regex("""(?is)<a\b[^>]*href=["']([^"']*/episode/[^"']+)["'][^>]*>(.*?)</a>""")
    private val m3u8Regex = Regex("""https?://[^\s"'<>]+\.m3u8[^\s"'<>]*""")
    private val mp4Regex = Regex("""https?://[^\s"'<>]+\.mp4[^\s"'<>]*""")
    private val fileUrlRegex = Regex("""file:\s*["'](https?://[^"']+)["']""")
    private val packedJsRegex = Regex("""eval\(function\(p,a,c,k,e,d\).+?\}\('(.+?)',(\d+),(\d+),'(.+?)'\.split\('\|'\)""")

    private fun ensureHttps(url: String): String {
        return if (url.startsWith("http://", ignoreCase = true)) {
            url.replaceFirst("http://", "https://", ignoreCase = true)
        } else {
            url
        }
    }

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val keyword = query.text?.trim().orEmpty()

        if (keyword.startsWith("https://", ignoreCase = true) || keyword.startsWith("http://", ignoreCase = true)) {
            val secureKeyword = ensureHttps(keyword)
            val response = client.get(secureKeyword, defaultHeaders(secureKeyword))
            check(response.isSuccessful) { "Direct URL search request failed with HTTP ${response.statusCode}" }
            val metadataList = PageMetadataExtractor.extract(
                html = response.body,
                fallbackKind = query.kind ?: MediaKind.MOVIE,
                fallbackPageUrl = secureKeyword
            )
            val items = metadataList.map { meta ->
                CatalogItem(
                    id = ensureHttps(meta.pageUrl ?: secureKeyword),
                    sourceId = id,
                    title = meta.title,
                    kind = meta.kind,
                    description = meta.description,
                    releaseYear = meta.releaseYear,
                    posterUrl = meta.posterUrl?.let(::ensureHttps),
                    genres = meta.genres
                )
            }.ifEmpty {
                listOf(
                    CatalogItem(
                        id = secureKeyword,
                        sourceId = id,
                        title = "Enlace Directo",
                        kind = query.kind ?: MediaKind.MOVIE,
                        description = secureKeyword
                    )
                )
            }
            return CatalogPage(items, query.page, false)
        }

        val searchUrls = if (keyword.isBlank()) {
            listOf("$BASE_URL/es/movies", "$BASE_URL/movies")
        } else {
            listOf(
                "$BASE_URL/es/search?keyword=${encode(keyword)}",
                "$BASE_URL/search?s=${encode(keyword)}",
                "$BASE_URL/search/${encode(keyword)}"
            )
        }

        var htmlBody = ""
        var lastStatusCode = 200
        var hasSuccessfulRequest = false

        for (url in searchUrls) {
            val response = client.get(url, defaultHeaders(url))
            lastStatusCode = response.statusCode
            if (response.isSuccessful) {
                hasSuccessfulRequest = true
                if (response.body.isNotBlank()) {
                    htmlBody = response.body
                    break
                }
            }
        }

        if (!hasSuccessfulRequest) {
            error("Catalog search failed with HTTP $lastStatusCode across all search endpoints")
        }

        if (htmlBody.isBlank()) return CatalogPage(emptyList(), query.page, false)

        val extracted = mutableListOf<CatalogItem>()
        val yearRegex = Regex("\\b(18[89]\\d|19\\d{2}|20\\d{2}|21\\d{2})\\b")

        val cardRegex = Regex("""(?is)<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
        cardRegex.findAll(htmlBody).forEach { match ->
            val href = match.groupValues[1]
            val innerHtml = match.groupValues[2]

            if (href.contains("/search") || href.contains("?s=") || href.contains("keyword=") ||
                href.contains("/page/") || href.contains("/tag/") || href.contains("/genre/") ||
                href.contains("/country/") || href.contains("/login") || href.contains("/register") ||
                href.endsWith(".css") || href.endsWith(".js") || href.startsWith("#") || href.startsWith("javascript:")) {
                return@forEach
            }

            val fullUrl = ensureHttps(if (href.startsWith("http")) href else "$BASE_URL$href")

            val titleAttrRegex = Regex("""title=["']([^"']+)["']""")
            val altAttrRegex = Regex("""alt=["']([^"']+)["']""")
            val imgMatch = Regex("""<img\b[^>]*>""").find(innerHtml)
            val imgTag = imgMatch?.value ?: ""

            val title = titleAttrRegex.find(match.value)?.groupValues?.get(1)
                ?: altAttrRegex.find(imgTag)?.groupValues?.get(1)
                ?: titleAttrRegex.find(innerHtml)?.groupValues?.get(1)
                ?: innerHtml.replace(Regex("(?is)<[^>]+>"), " ").trim()

            val cleanTitle = title.replace("&amp;", "&")
                .replace("&#039;", "'")
                .replace("&quot;", "\"")
                .replace(Regex("\\s+"), " ")
                .trim()

            if (cleanTitle.isNotBlank() && cleanTitle.length > 1 &&
                !cleanTitle.contains("Search Results", ignoreCase = true) &&
                !cleanTitle.contains("Search Result", ignoreCase = true) &&
                !cleanTitle.equals("Home", true) &&
                !cleanTitle.equals("Movies", true) &&
                !cleanTitle.equals("Series", true) &&
                !cleanTitle.equals("Search", true) &&
                !extracted.any { it.id == fullUrl }) {

                val srcRegex = Regex("""(?:src|data-src)=["'](https?://[^"']+)["']""")
                val posterUrl = srcRegex.find(innerHtml)?.groupValues?.get(1)?.let(::ensureHttps)

                val year = yearRegex.find(cleanTitle)?.groupValues?.get(1)?.toIntOrNull()
                    ?: yearRegex.find(innerHtml)?.groupValues?.get(1)?.toIntOrNull()

                val kind = if (fullUrl.contains("/tv/") || fullUrl.contains("/series/") || cleanTitle.contains("season", true) || cleanTitle.contains("temporada", true)) {
                    MediaKind.SERIES
                } else {
                    MediaKind.MOVIE
                }

                extracted.add(
                    CatalogItem(
                        id = fullUrl,
                        sourceId = id,
                        title = cleanTitle,
                        kind = kind,
                        releaseYear = year,
                        posterUrl = posterUrl
                    )
                )
            }
        }

        val items = extracted.take(query.pageSize)
        return CatalogPage(items, query.page, extracted.size > items.size)
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id) { "El elemento no pertenece a esta fuente ($id)" }
        val response = client.get(item.id, defaultHeaders(item.id))
        if (response.statusCode == 404 || !response.isSuccessful) return null

        val html = response.body
        val metadataList = PageMetadataExtractor.extract(
            html = html,
            fallbackKind = item.kind,
            fallbackPageUrl = item.id
        )

        val metadata = metadataList.firstOrNull()
        val title = metadata?.title ?: item.title
        val description = metadata?.description ?: item.description
        val poster = metadata?.posterUrl ?: item.posterUrl
        val year = metadata?.releaseYear ?: item.releaseYear

        // Extraer episodios si es una serie
        val seasons = if (item.kind == MediaKind.SERIES) {
            val episodes = episodeLinkRegex.findAll(html).mapIndexedNotNull { index, match ->
                val epUrl = match.groupValues[1].let { if (it.startsWith("http")) it else "$BASE_URL$it" }
                val epTitle = match.groupValues[2].replace(Regex("<[^>]*>"), "").trim().ifBlank { "Episodio ${index + 1}" }
                Episode(
                    id = epUrl,
                    number = index + 1,
                    title = epTitle
                )
            }.toList()

            if (episodes.isNotEmpty()) {
                listOf(Season(number = 1, title = "Temporada 1", episodes = episodes))
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val enrichedItem = item.copy(
            title = title,
            description = description,
            posterUrl = poster,
            releaseYear = year
        )

        return MediaDetails(
            item = enrichedItem,
            synopsis = description,
            seasons = seasons
        )
    }

    override suspend fun resolve(item: CatalogItem, episodeId: String?): PlaybackAsset? {
        require(item.sourceId == id) { "El elemento no pertenece a esta fuente ($id)" }
        val targetUrl = episodeId ?: item.id

        // 1. Obtener el HTML de la página de la película/episodio
        val pageResponse = client.get(targetUrl, defaultHeaders(targetUrl))
        if (!pageResponse.isSuccessful) return null

        val html = pageResponse.body

        // 2. Intentar encontrar directamente un enlace de stream en la página
        val directAsset = extractMediaFromHtml(html, item.title)
        if (directAsset != null) return directAsset

        // 3. Buscar la URL del iframe del reproductor incrustado
        val iframeSrc = iframeRegex.find(html)?.groupValues?.get(1) ?: return null
        val fullIframeUrl = if (iframeSrc.startsWith("http")) iframeSrc else "$BASE_URL$iframeSrc"

        // 4. Obtener el HTML del iframe reproductor
        val iframeResponse = client.get(fullIframeUrl, defaultHeaders(targetUrl))
        if (!iframeResponse.isSuccessful) return null

        // 5. Extraer la URL del stream desde el iframe
        return extractMediaFromHtml(iframeResponse.body, item.title)
    }

    private fun extractMediaFromHtml(html: String, title: String): PlaybackAsset? {
        // Buscar .m3u8 directo
        val m3u8Match = m3u8Regex.find(html)?.value
        if (m3u8Match != null) {
            return PlaybackAsset(
                url = cleanUrl(m3u8Match),
                mimeType = "application/x-mpegURL",
                title = title
            )
        }

        // Buscar file: 'https://...' (JWPlayer / VideoJS)
        val fileMatch = fileUrlRegex.find(html)?.groupValues?.get(1)
        if (fileMatch != null) {
            val isM3u8 = fileMatch.contains(".m3u8", ignoreCase = true)
            return PlaybackAsset(
                url = cleanUrl(fileMatch),
                mimeType = if (isM3u8) "application/x-mpegURL" else "video/mp4",
                title = title
            )
        }

        // Buscar .mp4 directo
        val mp4Match = mp4Regex.find(html)?.value
        if (mp4Match != null) {
            return PlaybackAsset(
                url = cleanUrl(mp4Match),
                mimeType = "video/mp4",
                title = title
            )
        }

        // Desempaquetar Dean Edwards Packer si está presente eval(function(p,a,c,k,e,d)...)
        val packedMatch = packedJsRegex.find(html)
        if (packedMatch != null) {
            val unpacked = unpackJs(html)
            val extractedUrl = m3u8Regex.find(unpacked)?.value ?: mp4Regex.find(unpacked)?.value
            if (extractedUrl != null) {
                val isM3u8 = extractedUrl.contains(".m3u8", ignoreCase = true)
                return PlaybackAsset(
                    url = cleanUrl(extractedUrl),
                    mimeType = if (isM3u8) "application/x-mpegURL" else "video/mp4",
                    title = title
                )
            }
        }

        return null
    }

    private fun cleanUrl(raw: String): String = ensureHttps(raw.replace("\\/", "/").trim())

    private fun unpackJs(html: String): String {
        val match = packedJsRegex.find(html) ?: return ""
        val (p, aStr, _, kStr) = match.destructured
        val base = aStr.toIntOrNull() ?: 36
        val keywords = kStr.split("|")
        var result = p
        keywords.forEachIndexed { index, keyword ->
            if (keyword.isNotEmpty()) {
                val token = index.toString(base)
                result = result.replace(Regex("\\b$token\\b"), keyword)
            }
        }
        return result
    }

    private fun defaultHeaders(referer: String): Map<String, String> = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
        "Referer" to referer,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
        "Accept-Language" to "es-ES,es;q=0.9,en;q=0.8"
    )

    private fun encode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xff
            val char = code.toChar()
            if (char.isLetterOrDigit() && code < 128 || char in "-_.~") append(char)
            else if (char == ' ') append("%20")
            else {
                val hex = "0123456789ABCDEF"
                append('%')
                append(hex[code ushr 4])
                append(hex[code and 0x0f])
            }
        }
    }

    companion object {
        const val SOURCE_ID = "123moviesfree"
        const val BASE_URL = "https://ww8.123moviesfree.net"
    }
}
