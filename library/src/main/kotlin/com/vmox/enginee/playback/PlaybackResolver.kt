package com.vmox.enginee.playback

import com.vmox.enginee.model.CatalogItem
import java.net.URI

/** Resolves playback through a provider-authorized playback interface. */
interface PlaybackResolver {
    val sourceId: String
    suspend fun resolve(item: CatalogItem, episodeId: String? = null): PlaybackAsset?
}

data class PlaybackAsset(val uri: URI, val mimeType: String? = null, val title: String? = null) {
    init {
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Playback URI must use HTTPS"
        }
    }
}
