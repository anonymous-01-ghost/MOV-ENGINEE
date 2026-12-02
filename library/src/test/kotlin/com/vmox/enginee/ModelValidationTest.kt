package com.vmox.enginee

import com.vmox.enginee.model.CatalogItem
import com.vmox.enginee.model.CatalogQuery
import com.vmox.enginee.model.MediaKind
import com.vmox.enginee.playback.PlaybackAsset
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ModelValidationTest {
    @Test
    fun catalogItemRejectsNonHttpsPoster() {
        assertFailsWith<IllegalArgumentException> {
            CatalogItem("sample", "provider", "Sample", MediaKind.MOVIE,
                posterUri = URI("http://example.org/poster.jpg"))
        }
    }

    @Test
    fun catalogQueryValidatesPagination() {
        assertFailsWith<IllegalArgumentException> { CatalogQuery(page = 0) }
    }

    @Test
    fun playbackAssetRejectsNonHttpsUri() {
        assertFailsWith<IllegalArgumentException> {
            PlaybackAsset(URI("http://example.org/video.mp4"))
        }
    }
}
