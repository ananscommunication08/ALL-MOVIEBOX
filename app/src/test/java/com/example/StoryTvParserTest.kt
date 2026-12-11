package com.example

import com.example.data.api.StoryTvApiClient
import com.example.data.api.StoryTvMixedEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoryTvParserTest {

    @Test
    fun parseHomepageStruct_extractsHeroRowsAndMixedGrid() {
        val structJson = """
            {
              "data": {
                "sections": [
                  { "id": "79", "lyt": "F1", "text": null, "acttxt": null },
                  { "id": "568", "lyt": "TS1", "text": "Trending", "acttxt": "See All" },
                  { "id": "120", "lyt": "CW1", "text": "Continue Watching", "acttxt": null },
                  { "id": "133", "lyt": "AD2", "text": "All Dramas", "acttxt": null }
                ]
              }
            }
        """.trimIndent()

        val parsed = StoryTvApiClient.parseHomepageStruct(structJson)
        assertEquals(4, parsed.size)
        assertEquals("F1", parsed[0].lyt)
        assertEquals("See All", parsed[1].actionText)
        assertEquals("", parsed[2].actionText)
        assertEquals("133", parsed[3].id)
    }

    @Test
    fun parseSectionShowsResponse_handlesLastTruePaginationQuirkAndWatchInfoTotalEpisodes() {
        val itemsJson = (1..20).joinToString(",") { idx ->
            """
            {
              "id": "${4500 + idx}",
              "title": "Drama $idx",
              "imageUrl": "https://img.example/$idx.jpg",
              "numOfEpisodes": null,
              "epUrl": "https://cdn.example/$idx.m3u8",
              "watchInfo": { "totalEpisodes": "${20 + idx}" },
              "metadata": { "genre": "Romance", "tags": ["Hot"] }
            }
            """.trimIndent()
        }
        val body = """{ "data": { "content": [$itemsJson], "last": true, "totalPages": 1 } }"""

        val (items, hasMore) = StoryTvApiClient.parseSectionShowsResponse(body, size = 20)
        assertEquals(20, items.size)
        assertTrue("20 items must signal hasMore even when API says last=true", hasMore)
        assertEquals(21, items.first().totalEpisodes)
        assertEquals("https://cdn.example/1.m3u8", items.first().directUrl)
        assertTrue(items.first().isStoryTvServer)

        val smallBody = """{ "data": { "content": [{ "id": "5681", "title": "Short", "imageUrl": "https://img.example/s.jpg" }], "last": false } }"""
        val (smallItems, smallHasMore) = StoryTvApiClient.parseSectionShowsResponse(smallBody, size = 20)
        assertEquals(1, smallItems.size)
        assertFalse(smallHasMore)
    }

    @Test
    fun parseMixedGridResponse_parsesSingleShowsAndCollectionRows() {
        val mixedJson = """
            {
              "data": {
                "content": [
                  {
                    "type": 0,
                    "cardDetails": {
                      "id": "4593",
                      "title": "Adhura Ishq",
                      "imageUrl": "https://img.example/adhura.jpg",
                      "watchInfo": { "totalEpisodes": "49" }
                    }
                  },
                  {
                    "type": 1,
                    "cardDetails": {
                      "id": "196",
                      "title": "Top Mystery Picks",
                      "shows": [
                        { "id": "7001", "title": "Hidden Truth", "imageUrl": "https://img.example/7001.jpg" },
                        { "id": "7002", "title": "Dark Secret", "imageUrl": "https://img.example/7002.jpg" }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val (entries, hasMore) = StoryTvApiClient.parseMixedGridResponse(mixedJson, size = 20)
        assertEquals(2, entries.size)
        assertFalse(hasMore)

        val first = entries[0] as StoryTvMixedEntry.SingleShow
        assertEquals("4593", first.movie.id)
        assertEquals(49, first.movie.totalEpisodes)

        val second = entries[1] as StoryTvMixedEntry.CollectionRow
        assertEquals("196", second.id)
        assertEquals("Top Mystery Picks", second.title)
        assertEquals(2, second.items.size)
    }

    @Test
    fun parseEpisodeMetadataResponse_usesUpdatedCursorAndIndices() {
        val metaJson = """
            {
              "data": {
                "content": [
                  { "index": 3, "contentId": "c3", "epsTitle": "Ep 3", "epsUrl": "https://cdn.example/ep3.m3u8" },
                  { "index": 4, "contentId": "c4", "epsTitle": "Ep 4", "epsUrl": "https://cdn.example/ep4.m3u8" }
                ]
              }
            }
        """.trimIndent()

        val episodes = StoryTvApiClient.parseEpisodeMetadataResponse("4593", metaJson, cursor = 2)
        assertEquals(2, episodes.size)
        assertEquals(3, episodes[0].index)
        assertEquals("https://cdn.example/ep3.m3u8", episodes[0].url)
        assertEquals(4, episodes[1].index)
    }

    @Test
    fun parseSearchResponse_usesTotalPagesForPagination() {
        val searchJson = """
            {
              "data": {
                "content": [
                  { "id": "4593", "title": "Adhura", "imageUrl": "https://img.example/a.jpg" }
                ],
                "last": false,
                "totalPages": 3
              }
            }
        """.trimIndent()

        val (page0, hasMorePage0) = StoryTvApiClient.parseSearchResponse(searchJson, page = 0, size = 20)
        assertEquals(1, page0.size)
        assertTrue(hasMorePage0)

        val (_, hasMoreLastPage) = StoryTvApiClient.parseSearchResponse(searchJson, page = 2, size = 20)
        assertFalse(hasMoreLastPage)
    }
}
