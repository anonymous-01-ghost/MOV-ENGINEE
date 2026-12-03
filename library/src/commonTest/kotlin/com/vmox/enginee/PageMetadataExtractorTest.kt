package com.vmox.enginee

import com.vmox.enginee.metadata.PageMetadataExtractor
import com.vmox.enginee.model.MediaKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageMetadataExtractorTest {

    @Test
    fun extractsMoviesFromJsonLdItemList() {
        val html = """
            <script type="application/ld+json">
            {
              "@context": "https://schema.org",
              "@type": "ItemList",
              "itemListElement": [
                {
                  "@type": "ListItem",
                  "item": {
                    "@type": "Movie",
                    "name": "The Sample Film",
                    "url": "https://catalog.example.org/movies/sample",
                    "description": "A sample &amp; story",
                    "image": "https://images.example.org/sample.jpg",
                    "datePublished": "2022-04-10",
                    "genre": ["Drama", "Adventure"]
                  }
                }
              ]
            }
            </script>
        """.trimIndent()

        val result = PageMetadataExtractor.extract(html)

        assertEquals(1, result.size)
        assertEquals("The Sample Film", result.single().title)
        assertEquals(MediaKind.MOVIE, result.single().kind)
        assertEquals("https://catalog.example.org/movies/sample", result.single().pageUrl)
        assertEquals("A sample & story", result.single().description)
        assertEquals("https://images.example.org/sample.jpg", result.single().posterUrl)
        assertEquals(2022, result.single().releaseYear)
        assertEquals(listOf("Drama", "Adventure"), result.single().genres)
    }

    @Test
    fun extractsSeriesSeasonsAndEpisodes() {
        val html = """
            <script type="application/ld+json">
            {
              "@type": "TVSeries",
              "name": "Sample Series",
              "description": "Series synopsis",
              "containsSeason": [{
                "@type": "TVSeason",
                "seasonNumber": 2,
                "name": "Second season",
                "episode": [{
                  "@type": "TVEpisode",
                  "episodeNumber": 3,
                  "name": "The Third Episode",
                  "description": "Episode synopsis"
                }]
              }]
            }
            </script>
        """.trimIndent()

        val result = PageMetadataExtractor.extract(
            html = html,
            fallbackKind = MediaKind.MOVIE,
            fallbackPageUrl = "https://catalog.example.org/series/sample"
        )

        val series = result.single()
        assertEquals(MediaKind.SERIES, series.kind)
        assertEquals("Sample Series", series.title)
        assertEquals("Second season", series.seasons.single().title)
        assertEquals(2, series.seasons.single().number)
        assertEquals("The Third Episode", series.seasons.single().episodes.single().title)
        assertEquals(3, series.seasons.single().episodes.single().number)
        assertTrue(series.seasons.single().episodes.single().id.startsWith("https://catalog.example.org/series/sample#"))
    }

    @Test
    fun fallsBackToOpenGraphAndCanonicalMetadata() {
        val html = """
            <html>
              <head>
                <link rel="canonical" href="https://catalog.example.org/title/og-film">
                <meta property="og:type" content="video.movie">
                <meta property="og:title" content="Open Graph Film">
                <meta property="og:description" content="A film description">
                <meta property="og:image" content="https://images.example.org/og.jpg">
                <meta property="article:published_time" content="2020-01-02">
              </head>
            </html>
        """.trimIndent()

        val result = PageMetadataExtractor.extract(html)

        assertEquals("Open Graph Film", result.single().title)
        assertEquals("https://catalog.example.org/title/og-film", result.single().pageUrl)
        assertEquals(2020, result.single().releaseYear)
        assertEquals(MediaKind.MOVIE, result.single().kind)
    }

    @Test
    fun rejectsInsecureMetadataUrls() {
        val html = """
            <meta property="og:title" content="Insecure Poster">
            <meta property="og:image" content="http://images.example.org/poster.jpg">
            <link rel="canonical" href="http://catalog.example.org/movie">
        """.trimIndent()

        val result = PageMetadataExtractor.extract(html)

        assertNull(result.single().posterUrl)
        assertNull(result.single().pageUrl)
    }

    @Test
    fun returnsEmptyWhenPageHasNoCatalogMetadata() {
        assertTrue(PageMetadataExtractor.extract("<html><body>Nothing to extract</body></html>").isEmpty())
    }
    @Test
    fun doesNotReuseSearchPageCanonicalUrlForMultipleItems() {
        val html = """
            <link rel="canonical" href="https://catalog.example.org/search">
            <script type="application/ld+json">
            {
              "@type":"ItemList",
              "itemListElement":[
                {"@type":"ListItem","item":{"@type":"Movie","name":"Film A"}},
                {"@type":"ListItem","item":{"@type":"Movie","name":"Film B"}}
              ]
            }
            </script>
        """.trimIndent()

        val result = PageMetadataExtractor.extract(html)

        assertEquals(2, result.size)
        assertNull(result[0].pageUrl)
        assertNull(result[1].pageUrl)
    }

}
