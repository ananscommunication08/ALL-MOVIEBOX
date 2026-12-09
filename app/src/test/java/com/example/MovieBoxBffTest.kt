package com.example

import com.example.data.api.MovieBoxBffApiClient
import com.example.data.model.MobileBffBlock
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieBoxDeepLinkParser
import com.example.data.model.MovieBoxDeepLinkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MovieBoxBffTest {

    @Test
    fun buildClientBuild_formatsStampAndMd5Deterministically() {
        val ts = 1712345678901L
        val rand = 42
        val result = MovieBoxBffApiClient.buildClientBuild(ts, rand)
        val expectedStamp = "${ts}00042"
        val expectedHash = MovieBoxBffApiClient.md5Hex(
            ("03d4b741632d136bc23e2de4c6adcdb7712f1980b619c183221801730bbd0410oneroom$expectedStamp")
                .toByteArray(Charsets.UTF_8)
        )
        assertEquals("$expectedStamp.$expectedHash", result)
    }

    @Test
    fun buildCanonicalString_getRequestMatches7LineSpecWithSortedParams() {
        val canonical = MovieBoxBffApiClient.buildCanonicalString(
            method = "GET",
            acceptHeader = "",
            contentTypeHeader = "",
            bodyBytes = null,
            timestampMs = 1700000000000L,
            endpoint = "tab-operating-page",
            queryParams = mapOf(
                "version" to "v1",
                "tabId" to "0",
                "pageSize" to "8",
                "pageNum" to "1"
            )
        )
        val lines = canonical.split("\n")
        assertEquals(7, lines.size)
        assertEquals("GET", lines[0])
        assertEquals("", lines[1])
        assertEquals("", lines[2])
        assertEquals("", lines[3])
        assertEquals("1700000000000", lines[4])
        assertEquals("", lines[5])
        assertEquals("/wefeed-mobile-bff/tab-operating-page?pageNum=1&pageSize=8&tabId=0&version=v1", lines[6])
    }

    @Test
    fun buildCanonicalString_postRequestHashesFirst102400BytesOnly() {
        val oversizedBody = ByteArray(110_000) { (it % 97).toByte() }
        val canonical = MovieBoxBffApiClient.buildCanonicalString(
            method = "POST",
            acceptHeader = "",
            contentTypeHeader = "application/json; charset=UTF-8",
            bodyBytes = oversizedBody,
            timestampMs = 1700000000123L,
            endpoint = "subject-api/trending/v2",
            queryParams = emptyMap()
        )
        val lines = canonical.split("\n")
        assertEquals(7, lines.size)
        assertEquals("POST", lines[0])
        assertEquals("application/json; charset=UTF-8", lines[2])
        assertEquals("110000", lines[3])
        assertEquals("1700000000123", lines[4])
        assertEquals(MovieBoxBffApiClient.md5Hex(oversizedBody.copyOf(102_400)), lines[5])
        assertEquals("/wefeed-mobile-bff/subject-api/trending/v2", lines[6])
    }

    @Test
    fun buildTrSignature_returnsTimestampVersionAndBase64Hmac() {
        val sig = MovieBoxBffApiClient.buildTrSignature(
            method = "GET",
            acceptHeader = "",
            contentTypeHeader = "",
            bodyBytes = null,
            timestampMs = 1700000000000L,
            endpoint = "tab-operating",
            queryParams = mapOf("tabId" to "13", "version" to "")
        )
        val parts = sig.split("|")
        assertEquals(3, parts.size)
        assertEquals("1700000000000", parts[0])
        assertEquals("2", parts[1])
        assertTrue(parts[2].isNotBlank())
    }

    @Test
    fun deepLinkParser_parsesAllSupportedRoutes() {
        val rankRoute = MovieBoxDeepLinkParser.parse(
            rawDeepLink = "oneroom://open?type=%2Frank%2Fall&tabId=2&rankingListId=rl_55&categoryType=action&title=Top%20Action"
        )
        assertTrue(rankRoute is MovieBoxDeepLinkRoute.RankAll)
        rankRoute as MovieBoxDeepLinkRoute.RankAll
        assertEquals("2", rankRoute.tabId)
        assertEquals("rl_55", rankRoute.rankingListId)
        assertEquals("action", rankRoute.categoryType)
        assertEquals("Top Action", rankRoute.title)

        val categoryRoute = MovieBoxDeepLinkParser.parse(
            rawDeepLink = "oneroom://open?type=/home/category&categoryType=998&title=Sci-Fi"
        )
        assertTrue(categoryRoute is MovieBoxDeepLinkRoute.HomeCategory)
        categoryRoute as MovieBoxDeepLinkRoute.HomeCategory
        assertEquals("998", categoryRoute.categoryType)
        assertEquals("Sci-Fi", categoryRoute.title)

        val staffRoute = MovieBoxDeepLinkParser.parse(
            rawDeepLink = "oneroom://open?type=/movie/staff&staffId=777&name=Keanu"
        )
        assertTrue(staffRoute is MovieBoxDeepLinkRoute.StaffProfile)
        staffRoute as MovieBoxDeepLinkRoute.StaffProfile
        assertEquals("777", staffRoute.staffId)
        assertEquals("Keanu", staffRoute.name)

        val detailRoute = MovieBoxDeepLinkParser.parse(
            rawDeepLink = "oneroom://open?type=/movie/detail&subjectId=1234&detailPath=john-wick"
        )
        assertTrue(detailRoute is MovieBoxDeepLinkRoute.MovieDetail)
        detailRoute as MovieBoxDeepLinkRoute.MovieDetail
        assertEquals("1234", detailRoute.subjectId)
        assertEquals("john-wick", detailRoute.detailPath)
    }

    @Test
    fun parseOperatingResponse_handlesAllBlockTypes() {
        val sampleJson = """
            {
              "code": 0,
              "data": {
                "hasMore": true,
                "version": "ver_2",
                "items": [
                  {
                    "type": "BANNER",
                    "opId": "b1",
                    "banner": {
                      "banners": [
                        {
                          "id": "101",
                          "title": "Hero Title",
                          "image": { "url": "https://img.example/hero.jpg" },
                          "subject": { "subjectId": "s101", "title": "Hero Title", "subjectType": 1, "releaseDate": "2026-01-01" }
                        }
                      ]
                    }
                  },
                  {
                    "type": "FILTER",
                    "opId": "f1",
                    "filters": [
                      { "id": "fc1", "title": "Action", "categoryType": "act_1", "deepLink": "oneroom://open?type=/home/category&categoryType=act_1&title=Action" }
                    ]
                  },
                  {
                    "type": "RANKING_LIST_MULTI_TAB",
                    "opId": "r1",
                    "title": "Top Charts",
                    "rankingListData": {
                      "rankingListId": "rl_1",
                      "items": [
                        {
                          "categoryId": "c1",
                          "title": "All",
                          "subjects": [
                            { "subjectId": "m1", "title": "Rank 1 Movie", "cover": { "url": "https://img.example/m1.jpg" }, "subjectType": 1 }
                          ]
                        }
                      ]
                    }
                  },
                  {
                    "type": "CUSTOM",
                    "opId": "cu1",
                    "title": "Collections",
                    "customData": {
                      "rowCount": 2,
                      "items": [
                        { "id": "ci1", "title": "Marvel", "image": { "url": "https://img.example/c1.jpg" }, "deepLink": "oneroom://open?type=/home/category&categoryType=marvel&title=Marvel" }
                      ]
                    }
                  },
                  {
                    "type": "SINGLE_IMAGE",
                    "opId": "si1",
                    "title": "Promo",
                    "singleImage": {
                      "image": { "url": "https://img.example/promo.jpg" },
                      "deepLink": "oneroom://open?type=/home/category&categoryType=promo&title=Promo"
                    }
                  },
                  {
                    "type": "SPORT_LIVE",
                    "opId": "sp1",
                    "title": "Live Sports",
                    "liveList": [
                      { "id": "lv1", "homeName": "India", "awayName": "Australia", "image": { "url": "https://img.example/live.jpg" }, "leagueName": "Cricket" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val result = MovieBoxBffApiClient.parseOperatingResponse(sampleJson, MovieBoxBffTab.HOME)
        assertTrue(result.isSuccess)
        assertTrue(result.hasMore)
        assertEquals("ver_2", result.version)
        assertEquals(1, result.banners.size)
        assertEquals("s101", result.banners.first().subjectId)
        assertEquals(5, result.blocks.size)

        assertTrue(result.blocks[0] is MobileBffBlock.FilterBarBlock)
        assertTrue(result.blocks[1] is MobileBffBlock.MultiTabRankingUiBlock)
        val custom = result.blocks[2] as MobileBffBlock.CustomGridBlock
        assertEquals(2, custom.rowCount)
        assertTrue(result.blocks[3] is MobileBffBlock.PromoBannerBlock)
        val liveSection = (result.blocks[4] as MobileBffBlock.CarouselSectionBlock).section
        assertEquals("India vs Australia", liveSection.items.first().title)
        assertTrue(liveSection.items.first().isLive)
    }

    @Test
    fun tvSeriesTab_usesClientStatusZeroForTrending() {
        assertEquals("0", MovieBoxBffTab.TV_SERIES.trendingClientStatus)
        assertEquals("1", MovieBoxBffTab.HOME.trendingClientStatus)
        assertTrue(MovieBoxBffTab.HOME.disablePlaylist)
        assertFalse(MovieBoxBffTab.MOVIES.disablePlaylist)
        assertNotNull(MovieBoxBffTab.SHORTS.operatingEndpoint)
    }
}
