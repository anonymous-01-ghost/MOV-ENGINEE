package com.vmox.enginee.registry

import com.vmox.enginee.playback.PlaybackResolver
import com.vmox.enginee.source.MediaSource

/** In-memory registry owned by the host application. */
class SourceRegistry {
    private val catalogSources = linkedMapOf<String, MediaSource>()
    private val playbackResolvers = linkedMapOf<String, PlaybackResolver>()

    fun register(source: MediaSource) {
        require(source.id.isNotBlank() && source.displayName.isNotBlank())
        check(!catalogSources.containsKey(source.id)) {
            "Catalog source already registered: ${source.id}"
        }
        catalogSources[source.id] = source
    }

    fun register(resolver: PlaybackResolver) {
        require(resolver.sourceId.isNotBlank())
        check(!playbackResolvers.containsKey(resolver.sourceId)) {
            "Playback resolver already registered: ${resolver.sourceId}"
        }
        playbackResolvers[resolver.sourceId] = resolver
    }

    fun sources(): List<MediaSource> = catalogSources.values.toList()
    fun source(id: String): MediaSource? = catalogSources[id]
    fun playbackResolver(sourceId: String): PlaybackResolver? = playbackResolvers[sourceId]
}
