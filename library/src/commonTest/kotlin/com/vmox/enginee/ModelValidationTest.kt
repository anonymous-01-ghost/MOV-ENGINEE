package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.playback.PlaybackAsset
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ModelValidationTest {
    @Test
    fun rejectsInvalidPagination() {
        assertFailsWith<IllegalArgumentException> { CatalogQuery(page = 0) }
        assertFailsWith<IllegalArgumentException> { CatalogQuery(pageSize = 101) }
    }

    @Test
    fun rejectsNonHttpsPoster() {
        assertFailsWith<IllegalArgumentException> {
            CatalogItem("1", "sample", "Title", MediaKind.MOVIE, posterUrl = "http://example.com/poster.jpg")
        }
    }

    @Test
    fun rejectsNonHttpsPlayback() {
        assertFailsWith<IllegalArgumentException> { PlaybackAsset("http://example.com/video.mp4") }
    }
}
