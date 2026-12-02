package com.vmox.enginee.playback

import com.vmox.enginee.model.CatalogItem

/** Playback integration exposed only by providers that authorize playback access. */
interface PlaybackResolver {
    val sourceId: String
    suspend fun resolve(item: CatalogItem, episodeId: String? = null): PlaybackAsset?
}

data class PlaybackAsset(val url: String, val mimeType: String? = null, val title: String? = null) {
    init { require(url.startsWith("https://", ignoreCase = true)) { "Playback URL must use HTTPS" } }
}
