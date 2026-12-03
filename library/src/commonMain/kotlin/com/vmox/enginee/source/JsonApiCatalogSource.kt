package com.vmox.enginee.source

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.network.SafeProviderClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reusable JSON API catalog source that connects directly to clean JSON search and detail endpoints,
 * avoiding HTML scraping and Cloudflare challenges.
 */
class JsonApiCatalogSource(
    override val id: String = "json-api-source",
    override val displayName: String = "API Catalog Source",
    private val client: SafeProviderClient,
    private val apiBaseUrl: String,
    private val headers: Map<String, String> = emptyMap()
) : MediaSource {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(query: CatalogQuery): CatalogPage {
        val keyword = query.text?.trim().orEmpty()
        val url = if (keyword.isBlank()) {
            "$apiBaseUrl/movies"
        } else {
            "$apiBaseUrl/search?keyword=${encode(keyword)}&page=${query.page}&pageSize=${query.pageSize}"
        }

        val response = client.get(url, headers)
        if (!response.isSuccessful) {
            error("JSON API search failed with HTTP ${response.statusCode}")
        }

        val apiResponse = runCatching {
            json.decodeFromString<ApiResponseDto>(response.body)
        }.getOrElse {
            ApiResponseDto(emptyList(), false)
        }

        val items = apiResponse.items.map { dto ->
            CatalogItem(
                id = dto.id,
                sourceId = id,
                title = dto.title,
                kind = if (dto.kind.equals("series", true) || dto.kind.equals("tv", true)) MediaKind.SERIES else MediaKind.MOVIE,
                description = dto.description,
                releaseYear = dto.year,
                posterUrl = dto.poster?.let { if (it.startsWith("https://")) it else null },
                genres = dto.genres
            )
        }

        return CatalogPage(items, query.page, apiResponse.hasMore)
    }

    override suspend fun getDetails(item: CatalogItem): MediaDetails? {
        require(item.sourceId == id) { "El elemento no pertenece a esta fuente ($id)" }
        val url = "$apiBaseUrl/details?id=${encode(item.id)}"
        val response = client.get(url, headers)
        if (response.statusCode == 404 || !response.isSuccessful) return null

        val dto = runCatching {
            json.decodeFromString<ApiDetailDto>(response.body)
        }.getOrNull() ?: return null

        val enrichedItem = item.copy(
            title = dto.title.ifBlank { item.title },
            description = dto.description ?: item.description,
            releaseYear = dto.year ?: item.releaseYear,
            posterUrl = dto.poster?.let { if (it.startsWith("https://")) it else null } ?: item.posterUrl,
            genres = dto.genres.ifEmpty { item.genres }
        )

        return MediaDetails(
            item = enrichedItem,
            synopsis = dto.description ?: enrichedItem.description,
            seasons = emptyList()
        )
    }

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
}

@Serializable
data class ApiResponseDto(
    val items: List<ApiItemDto> = emptyList(),
    val hasMore: Boolean = false
)

@Serializable
data class ApiItemDto(
    val id: String,
    val title: String,
    val kind: String? = null,
    val description: String? = null,
    val year: Int? = null,
    val poster: String? = null,
    val genres: List<String> = emptyList()
)

@Serializable
data class ApiDetailDto(
    val id: String,
    val title: String,
    val description: String? = null,
    val year: Int? = null,
    val poster: String? = null,
    val genres: List<String> = emptyList()
)
