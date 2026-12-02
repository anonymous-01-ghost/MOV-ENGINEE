package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogPage
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaDetails
import com.vmox.enginee.playback.PlaybackAsset
import com.vmox.enginee.registry.SourceRegistry

/** Public facade consumed by VMOX PLAY through a published Gradle artifact. */
class VMOXLibrary(private val registry: SourceRegistry) {
    fun availableSources(): List<SourceInfo> =
        registry.sources().map { SourceInfo(it.id, it.displayName) }

    suspend fun search(query: CatalogQuery): List<CatalogPage> =
        registry.sources().map { it.search(query) }

    suspend fun details(item: CatalogItem): MediaDetails? =
        registry.source(item.sourceId)?.getDetails(item)

    suspend fun playback(item: CatalogItem, episodeId: String? = null): PlaybackAsset? =
        registry.playbackResolver(item.sourceId)?.resolve(item, episodeId)
}

data class SourceInfo(val id: String, val displayName: String)
