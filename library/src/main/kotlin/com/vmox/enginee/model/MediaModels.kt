package com.vmox.enginee.model

import java.net.URI

enum class MediaKind { MOVIE, SERIES }

data class CatalogItem(
    val id: String,
    val sourceId: String,
    val title: String,
    val kind: MediaKind,
    val description: String? = null,
    val releaseYear: Int? = null,
    val posterUri: URI? = null,
    val genres: List<String> = emptyList()
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(sourceId.isNotBlank()) { "sourceId must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(releaseYear == null || releaseYear in 1888..3000)
        require(posterUri == null || posterUri.scheme.equals("https", ignoreCase = true)) {
            "posterUri must use HTTPS"
        }
    }
}

data class CatalogQuery(
    val text: String? = null,
    val kind: MediaKind? = null,
    val genre: String? = null,
    val releaseYear: Int? = null,
    val page: Int = 1,
    val pageSize: Int = 20
) {
    init {
        require(page >= 1) { "page must be at least 1" }
        require(pageSize in 1..100) { "pageSize must be between 1 and 100" }
    }
}

data class CatalogPage(val items: List<CatalogItem>, val page: Int, val hasMore: Boolean)

data class MediaDetails(
    val item: CatalogItem,
    val synopsis: String? = item.description,
    val seasons: List<Season> = emptyList()
)

data class Season(val number: Int, val title: String? = null, val episodes: List<Episode> = emptyList()) {
    init { require(number >= 1) }
}

data class Episode(
    val id: String,
    val number: Int,
    val title: String,
    val description: String? = null
) {
    init {
        require(id.isNotBlank())
        require(number >= 1)
        require(title.isNotBlank())
    }
}
