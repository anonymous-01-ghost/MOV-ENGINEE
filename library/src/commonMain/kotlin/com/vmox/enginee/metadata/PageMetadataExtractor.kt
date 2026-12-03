package com.vmox.enginee.metadata

import com.vmox.enginee.model.Episode
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.model.Season
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Extracts structured movie and series metadata from provider-authorized HTML pages.
 *
 * Supported inputs are JSON-LD (Movie, TVSeries, TVSeason, TVEpisode, ItemList),
 * Open Graph metadata, Twitter card metadata, and the document title.
 * This class extracts catalog metadata only; it does not inspect scripts for
 * media streams, player configuration, tokens, cookies, or protected resources.
 */
object PageMetadataExtractor {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val metaTagRegex = Regex("(?is)<meta\\b([^>]*)>")
    private val linkTagRegex = Regex("(?is)<link\\b([^>]*)>")
    private val scriptTagRegex = Regex("(?is)<script\\b([^>]*)>(.*?)</script\\s*>")
    private val titleTagRegex = Regex("(?is)<title\\b[^>]*>(.*?)</title\\s*>")
    private val attributeRegex = Regex(
        """([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))"""
    )
    private val yearRegex = Regex("\\b(18[89]\\d|19\\d{2}|20\\d{2}|21\\d{2})\\b")

    data class ExtractedMediaMetadata(
        val title: String,
        val kind: MediaKind,
        val pageUrl: String?,
        val description: String? = null,
        val posterUrl: String? = null,
        val releaseYear: Int? = null,
        val genres: List<String> = emptyList(),
        val seasons: List<Season> = emptyList()
    )

    /**
     * Returns every supported movie/series item found in structured page data.
     * When the page contains only Open Graph/title metadata, returns one fallback item.
     */
    fun extract(
        html: String,
        fallbackKind: MediaKind = MediaKind.MOVIE,
        fallbackPageUrl: String? = null
    ): List<ExtractedMediaMetadata> {
        if (html.isBlank()) return emptyList()

        val meta = readMeta(html)
        val canonicalUrl = readCanonicalUrl(html) ?: meta["og:url"]?.httpsUrl()
        val documentTitle = titleTagRegex.find(html)?.groupValues?.getOrNull(1)
            ?.let(::cleanText)
        val mediaObjects = readJsonLd(html).flatMap(::findMediaObjects)
        val singleItemFallbackUrl = if (mediaObjects.size == 1) {
            canonicalUrl ?: fallbackPageUrl
        } else {
            null
        }
        val jsonLdItems = mediaObjects
            .mapNotNull { parseMediaObject(it, singleItemFallbackUrl) }
            .distinctBy { it.pageUrl ?: "${it.kind}:${it.title.lowercase()}" }

        if (jsonLdItems.isNotEmpty()) return jsonLdItems

        val title = meta["og:title"]
            ?: meta["twitter:title"]
            ?: meta["title"]
            ?: documentTitle
            ?: return emptyList()

        val metaKind = when (meta["og:type"]?.lowercase()) {
            "video.tv_show", "tv_show", "tvseries" -> MediaKind.SERIES
            "video.movie", "movie" -> MediaKind.MOVIE
            else -> fallbackKind
        }

        return listOf(
            ExtractedMediaMetadata(
                title = title,
                kind = metaKind,
                pageUrl = canonicalUrl ?: fallbackPageUrl?.httpsUrl(),
                description = (
                    meta["og:description"]
                        ?: meta["twitter:description"]
                        ?: meta["description"]
                    )?.takeIf(String::isNotBlank),
                posterUrl = (
                    meta["og:image"]
                        ?: meta["twitter:image"]
                    )?.httpsUrl(),
                releaseYear = extractYear(meta["article:published_time"]),
                genres = emptyList()
            )
        )
    }

    private fun readMeta(html: String): Map<String, String> =
        metaTagRegex.findAll(html).mapNotNull { match ->
            val attrs = attributes(match.groupValues[1])
            val key = (attrs["property"] ?: attrs["name"])?.lowercase()
            val value = attrs["content"]?.let(::cleanText)
            if (key.isNullOrBlank() || value.isNullOrBlank()) null else key to value
        }.toMap()

    private fun readCanonicalUrl(html: String): String? =
        linkTagRegex.findAll(html).firstNotNullOfOrNull { match ->
            val attrs = attributes(match.groupValues[1])
            if (attrs["rel"]?.equals("canonical", ignoreCase = true) == true) {
                attrs["href"]?.httpsUrl()
            } else null
        }

    private fun readJsonLd(html: String): List<JsonElement> =
        scriptTagRegex.findAll(html).mapNotNull { match ->
            val attrs = attributes(match.groupValues[1])
            if (!attrs["type"].equals("application/ld+json", ignoreCase = true)) {
                return@mapNotNull null
            }
            runCatching { json.parseToJsonElement(match.groupValues[2].trim()) }.getOrNull()
        }.toList()

    private fun findMediaObjects(root: JsonElement): List<JsonObject> {
        val output = mutableListOf<JsonObject>()

        fun visit(element: JsonElement, depth: Int) {
            if (depth > 20) return
            when (element) {
                is JsonArray -> element.forEach { visit(it, depth + 1) }
                is JsonObject -> {
                    val types = element["@type"].asStringList().map { it.substringAfterLast('/') }
                    if (types.any { it.equals("Movie", true) || it.equals("TVSeries", true) || it.equals("TVShow", true) }) {
                        output += element
                    }

                    element["@graph"]?.let { visit(it, depth + 1) }
                    element["itemListElement"]?.let { visit(it, depth + 1) }
                    element["item"]?.let { visit(it, depth + 1) }
                    element["mainEntity"]?.let { visit(it, depth + 1) }
                    element["containsSeason"]?.let { visit(it, depth + 1) }
                }
                else -> Unit
            }
        }

        visit(root, 0)
        return output
    }

    private fun parseMediaObject(
        obj: JsonObject,
        fallbackPageUrl: String?
    ): ExtractedMediaMetadata? {
        val types = obj["@type"].asStringList().map { it.substringAfterLast('/') }
        val kind = when {
            types.any { it.equals("TVSeries", true) || it.equals("TVShow", true) } -> MediaKind.SERIES
            types.any { it.equals("Movie", true) } -> MediaKind.MOVIE
            else -> return null
        }
        val title = obj["name"].asText()
            ?: obj["headline"].asText()
            ?: return null
        val pageUrl = listOf(
            obj["url"].asText(),
            obj["@id"].asText(),
            fallbackPageUrl
        ).firstNotNullOfOrNull { it?.httpsUrl() }
        val image = obj["image"].asImageUrl()?.httpsUrl()
        val genres = obj["genre"].asStringList()
            .map(::cleanText)
            .filter(String::isNotBlank)
            .distinct()
        val seasons = if (kind == MediaKind.SERIES) {
            obj["containsSeason"].asElements().mapIndexedNotNull { index, element ->
                parseSeason(element, index + 1, pageUrl)
            }
        } else emptyList()

        return ExtractedMediaMetadata(
            title = cleanText(title),
            kind = kind,
            pageUrl = pageUrl,
            description = obj["description"].asText()?.let(::cleanText)?.takeIf(String::isNotBlank),
            posterUrl = image,
            releaseYear = extractYear(obj["datePublished"].asText()),
            genres = genres,
            seasons = seasons
        ).takeIf { it.title.isNotBlank() }
    }

    private fun parseSeason(
        element: JsonElement,
        fallbackNumber: Int,
        seriesUrl: String?
    ): Season? {
        val season = element as? JsonObject ?: return null
        val number = season["seasonNumber"].asText()?.toIntOrNull()
            ?: season["position"].asText()?.toIntOrNull()
            ?: fallbackNumber
        if (number < 1) return null

        val episodes = season["episode"].asElements().mapIndexedNotNull { index, value ->
            parseEpisode(value, index + 1, number, seriesUrl)
        }
        return Season(
            number = number,
            title = season["name"].asText(),
            episodes = episodes
        )
    }

    private fun parseEpisode(
        element: JsonElement,
        fallbackNumber: Int,
        seasonNumber: Int,
        seriesUrl: String?
    ): Episode? {
        val episode = element as? JsonObject ?: return null
        val title = episode["name"].asText()?.let(::cleanText) ?: return null
        val number = episode["episodeNumber"].asText()?.toIntOrNull()
            ?: episode["position"].asText()?.toIntOrNull()
            ?: fallbackNumber
        if (number < 1) return null
        val id = (
            episode["url"].asText()
                ?: episode["@id"].asText()
                ?: seriesUrl?.let { "$it#season-$seasonNumber-episode-$number" }
            ) ?: return null
        return Episode(
            id = id,
            number = number,
            title = title,
            description = episode["description"].asText()?.let(::cleanText)
        )
    }

    private fun attributes(raw: String): Map<String, String> =
        attributeRegex.findAll(raw).associate { match ->
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()
            key to decodeEntities(value)
        }

    private fun JsonElement?.asText(): String? = when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonObject -> this["url"].asText()
        else -> null
    }

    private fun JsonElement?.asStringList(): List<String> = when (this) {
        is JsonPrimitive -> listOfNotNull(contentOrNull)
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> emptyList()
    }

    private fun JsonElement?.asElements(): List<JsonElement> = when (this) {
        is JsonArray -> toList()
        null -> emptyList()
        else -> listOf(this)
    }

    private fun JsonElement?.asImageUrl(): String? = when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonObject -> this["url"].asText() ?: this["@id"].asText()
        is JsonArray -> firstNotNullOfOrNull { it.asImageUrl() }
        else -> null
    }

    private fun extractYear(value: String?): Int? =
        value?.let { yearRegex.find(it)?.value?.toIntOrNull() }
            ?.takeIf { it in 1888..3000 }

    private fun String.httpsUrl(): String? =
        takeIf { startsWith("https://", ignoreCase = true) && none { it.isWhitespace() } }

    private fun cleanText(value: String): String =
        decodeEntities(value.replace(Regex("(?is)<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun decodeEntities(value: String): String =
        value.replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("&#(\\d+);")) { match ->
                match.groupValues[1].toIntOrNull()?.let { it.toChar().toString() } ?: match.value
            }
            .replace(Regex("&#x([0-9a-fA-F]+);")) { match ->
                match.groupValues[1].toIntOrNull(16)?.let { it.toChar().toString() } ?: match.value
            }
}
