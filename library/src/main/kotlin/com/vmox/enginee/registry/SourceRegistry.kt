package com.vmox.enginee.registry

import com.vmox.enginee.playback.PlaybackResolver
import com.vmox.enginee.source.MediaSource

/** In-memory registry controlled by the host application. */
class SourceRegistry {
    private val catalogSources = linkedMapOf<String, MediaSource>()
    private val playbackResolvers = linkedMapOf<String, PlaybackResolver>()

    fun register(source: MediaSource) {
        require(source.id.isNotBlank())
        require(source.displayName.isNotBlank())
        check(catalogSources.putIfAbsent(source.id, source) == null) {
            "Catalog source already registered: " + source.id
        }
    }

    fun register(resolver: PlaybackResolver) {
        require(resolver.sourceId.isNotBlank())
        check(playbackResolvers.putIfAbsent(resolver.sourceId, resolver) == null) {
            "Playback resolver already registered: " + resolver.sourceId
        }
    }

    fun sources(): List<MediaSource> = catalogSources.values.toList()
    fun source(id: String): MediaSource? = catalogSources[id]
    fun playbackResolver(sourceId: String): PlaybackResolver? = playbackResolvers[sourceId]
}
