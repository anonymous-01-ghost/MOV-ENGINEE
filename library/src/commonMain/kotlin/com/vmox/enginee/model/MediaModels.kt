package com.vmox.enginee.model

enum class MediaKind { MOVIE, SERIES }

data class CatalogItem(
    val id: String,
    val sourceId: String,
    val title: String,
    val kind: MediaKind,
    val description: String? = null,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val genres: List<String> = emptyList()
) {
    init {
        require(id.isNotBlank() && sourceId.isNotBlank() && title.isNotBlank())
        require(releaseYear == null || releaseYear in 1888..3000)
        require(posterUrl == null || posterUrl.startsWith("https://", ignoreCase = true))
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
        require(page >= 1)
        require(pageSize in 1..100)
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
        require(id.isNotBlank() && number >= 1 && title.isNotBlank())
    }
}
