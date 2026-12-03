package com.vmox.enginee.source

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.SafeProviderClient
import com.vmox.enginee.playback.PlaybackAsset
import com.vmox.enginee.playback.PlaybackResolver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Real provider adapter for Internet Archive items whose metadata declares an
 * open licence. Search and metadata are fetched from Archive's public JSON API.
 *
 * Playback is exposed only when the item metadata declares a recognized open
 * licence and an MP4 file is listed. This adapter does not bypass access controls.
 */
class InternetArchiveSource(
    private val client: SafeProviderClient,
    override val id: String = SOURCE_ID,
    override val displayName: String = "Internet Archive · Open Media"
) : MediaSource, PlaybackResolver {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override val sourceId: String get() = id

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val text = query.text?.trim().orEmpty()
        if (query.kind == MediaKind.SERIES) {
            return CatalogPage(emptyList(), query.page, false)
        }
        val mediaFilter = " AND mediatype:movies"
        val safeText = text.replace("\\", " ").replace("\"", " ")
        val searchTerm = if (safeText.isBlank()) "collection:feature_films$mediaFilter"
            else "collection:feature_films$mediaFilter AND title:\"$safeText\""
        val url = "https://archive.org/advancedsearch.php?q=${encode(searchTerm)}" +
            "&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&fl[]=licenseurl" +
            "&rows=${query.pageSize}&page=${query.page}&output=json"
        val response = client.get(url, mapOf("Accept" to "application/json"))
        check(response.isSuccessful) { "Internet Archive search failed: HTTP ${response.statusCode}" }
        val root = json.parseToJsonElement(response.body) as? JsonObject
            ?: return CatalogPage(emptyList(), query.page, false)
        val responseObject = root["response"] as? JsonObject
            ?: return CatalogPage(emptyList(), query.page, false)
        val docs = responseObject["docs"] as? JsonArray ?: JsonArray(emptyList())
        val items = docs.mapNotNull { element ->
            val doc = element as? JsonObject ?: return@mapNotNull null
            val identifier = doc.string("identifier") ?: return@mapNotNull null
            val title = doc.string("title") ?: return@mapNotNull null
            if (!isOpenLicence(doc.string("licenseurl"))) return@mapNotNull null
            CatalogItem(
                id = identifier,
                sourceId = id,
                title = title,
                kind = MediaKind.MOVIE,
                description = doc.string("description"),
                releaseYear = doc.string("year")?.take(4)?.toIntOrNull()?.takeIf { it in 1888..3000 }
            )
        }
        val total = responseObject["numFound"].asInt() ?: 0
        return CatalogPage(items, query.page, query.page * query.pageSize < total)
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id) { "The item belongs to another source" }
        val response = client.get(metadataUrl(item.id), mapOf("Accept" to "application/json"))
        if (response.statusCode == 404) return null
        check(response.isSuccessful) { "Internet Archive metadata failed: HTTP ${response.statusCode}" }
        val root = json.parseToJsonElement(response.body) as? JsonObject ?: return null
        val metadata = root["metadata"] as? JsonObject ?: return null
        val title = metadata.string("title") ?: item.title
        val description = metadata.string("description") ?: item.description
        val year = metadata.string("year")?.take(4)?.toIntOrNull()?.takeIf { it in 1888..3000 }
            ?: item.releaseYear
        return MediaDetails(
            item = item.copy(title = title, description = description, releaseYear = year),
            synopsis = description
        )
    }

    override suspend fun resolve(item: CatalogItem, episodeId: String?): PlaybackAsset? {
        require(item.sourceId == id) { "The item belongs to another source" }
        val response = client.get(metadataUrl(item.id), mapOf("Accept" to "application/json"))
        if (!response.isSuccessful) return null
        val root = json.parseToJsonElement(response.body) as? JsonObject ?: return null
        val metadata = root["metadata"] as? JsonObject ?: return null
        if (!isOpenLicence(metadata.string("licenseurl"))) return null
        val files = root["files"] as? JsonArray ?: return null
        val file = files.mapNotNull { it as? JsonObject }
            .firstOrNull { candidate ->
                val name = candidate.string("name")?.lowercase().orEmpty()
                val format = candidate.string("format")?.lowercase().orEmpty()
                name.endsWith(".mp4") && (format.contains("mpeg4") || format == "mp4")
            } ?: return null
        val filename = file.string("name") ?: return null
        val encodedPath = filename.split("/").joinToString("/") { encode(it) }
        return PlaybackAsset(
            url = "https://archive.org/download/${encode(item.id)}/$encodedPath",
            mimeType = "video/mp4",
            title = item.title
        )
    }

    private fun isOpenLicence(value: String?): Boolean {
        val licence = value?.lowercase() ?: return false
        return OPEN_LICENCES.any { licence.startsWith(it) }
    }

    private fun metadataUrl(identifier: String) =
        "https://archive.org/metadata/${encode(identifier)}"

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun kotlinx.serialization.json.JsonElement?.asInt(): Int? =
        (this as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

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

    private companion object {
        const val SOURCE_ID = "internet-archive-open"
        val OPEN_LICENCES = listOf(
            "https://creativecommons.org/publicdomain/mark/1.0/",
            "http://creativecommons.org/publicdomain/mark/1.0/",
            "https://creativecommons.org/publicdomain/zero/1.0/",
            "http://creativecommons.org/publicdomain/zero/1.0/",
            "https://creativecommons.org/licenses/by/",
            "http://creativecommons.org/licenses/by/",
            "https://creativecommons.org/licenses/by-sa/",
            "http://creativecommons.org/licenses/by-sa/"
        )
    }
}
