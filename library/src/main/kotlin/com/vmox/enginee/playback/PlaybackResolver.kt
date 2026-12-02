package com.vmox.enginee.playback

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.isHttpsUrl

/** Resolves playback only through a provider-authorized playback interface. */
interface PlaybackResolver {
    val sourceId: String
    suspend fun resolve(item: CatalogItem, episodeId: String? = null): PlaybackAsset?
}

data class PlaybackAsset(val uri: String, val mimeType: String? = null, val title: String? = null) {
    init {
        require(uri.isHttpsUrl()) { "Playback URI must be an absolute HTTPS URL" }
    }
}
