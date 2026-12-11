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
    fun parseOperatingResponse_filtersPromosAndFiltersWhileKeepingContentBlocks() {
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
                        },
                        {
                          "id": "102",
                          "title": "Invite New Friends, Get Free Premium",
                          "image": { "url": "https://img.example/refer.jpg" },
                          "deepLink": "oneroom://com.community.oneroom?type=/web/web&url=https://activity.aoneroom.com/invite-friends"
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
                        { "id": "ci1", "title": "Marvel", "image": { "url": "https://img.example/c1.jpg" }, "deepLink": "oneroom://open?type=/home/category&categoryType=marvel&title=Marvel" },
                        { "id": "ci_ad", "title": "Watch on TV & Web", "image": { "url": "https://img.example/tv.jpg" }, "deepLink": "oneroom://com.community.oneroom?type=/web/web&url=https://movieboxhd.net" }
                      ]
                    }
                  },
                  {
                    "type": "SINGLE_IMAGE",
                    "opId": "si1",
                    "title": "Watch on TV & Web",
                    "singleImage": {
                      "image": { "url": "https://img.example/promo.jpg" },
                      "deepLink": "oneroom://open?type=/web/web&url=https://movieboxhd.net"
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
        assertEquals(2, result.blocks.size)

        assertTrue(result.blocks.none { it is MobileBffBlock.FilterBarBlock })
        assertTrue(result.blocks.none { it is MobileBffBlock.PromoBannerBlock })
        assertTrue(
            result.blocks.none {
                it is MobileBffBlock.CarouselSectionBlock &&
                    (it.section.type == "SPORT_LIVE" || it.section.items.any { item -> item.isLive || item.corner.equals("LIVE", ignoreCase = true) })
            }
        )
        assertTrue(result.blocks[0] is MobileBffBlock.MultiTabRankingUiBlock)
        val rankingBlock = (result.blocks[0] as MobileBffBlock.MultiTabRankingUiBlock).ranking
        assertTrue(rankingBlock.hasAllDestination)
        val custom = result.blocks[1] as MobileBffBlock.CustomGridBlock
        assertEquals(2, custom.rowCount)
        assertEquals(1, custom.items.size)
        assertEquals("ci1", custom.items.first().id)
        assertFalse(custom.hasViewMoreDestination)
    }

    @Test
    fun tvSeriesTab_usesClientStatusZeroForTrending() {
        assertEquals("0", MovieBoxBffTab.TV_SERIES.trendingClientStatus)
        assertEquals("1", MovieBoxBffTab.HOME.trendingClientStatus)
        assertTrue(MovieBoxBffTab.HOME.disablePlaylist)
        assertFalse(MovieBoxBffTab.MOVIES.disablePlaylist)
        assertNotNull(MovieBoxBffTab.SHORTS.operatingEndpoint)
    }

    @Test
    fun liveApi_fetchHomeOperatingAndTrending_succeeds() = kotlinx.coroutines.runBlocking {
        var homeFirstRankingBlock: MobileBffBlock.MultiTabRankingUiBlock? = null
        for (tab in listOf(
            MovieBoxBffTab.HOME,
            MovieBoxBffTab.MOVIES,
            MovieBoxBffTab.TV_SERIES,
            MovieBoxBffTab.ANIME,
            MovieBoxBffTab.INDIAN,
            MovieBoxBffTab.SHORTS
        )) {
            var page = 1
            var ver = tab.initialVersion
            var op = MovieBoxBffApiClient.fetchTabOperatingPage(
                tab = tab,
                pageNum = page,
                version = ver,
                pageSize = 8
            )
            while (op.isSuccess && op.banners.isEmpty() && op.blocks.isEmpty() && op.hasMore && page < 5) {
                page++
                if (op.version.isNotBlank()) ver = op.version
                op = MovieBoxBffApiClient.fetchTabOperatingPage(
                    tab = tab,
                    pageNum = page,
                    version = ver,
                    pageSize = 8
                )
            }
            assertTrue("FilterBarBlock must be excluded on ${tab.label}", op.blocks.none { it is MobileBffBlock.FilterBarBlock })
            assertTrue("PromoBannerBlock must be excluded on ${tab.label}", op.blocks.none { it is MobileBffBlock.PromoBannerBlock })
            assertTrue(
                "Promo/web banners must be excluded on ${tab.label}",
                op.banners.none {
                    it.deepLink.contains("invite-friends", ignoreCase = true) ||
                        it.deepLink.contains("movieboxhd", ignoreCase = true) ||
                        it.deepLink.contains("/web/web", ignoreCase = true) ||
                        it.title.contains("free premium", ignoreCase = true)
                }
            )
            if (tab == MovieBoxBffTab.HOME) {
                homeFirstRankingBlock = op.blocks.filterIsInstance<MobileBffBlock.MultiTabRankingUiBlock>().firstOrNull()
            }
            if (tab == MovieBoxBffTab.INDIAN) {
                assertTrue("Indian operating call should succeed", op.isSuccess)
            } else {
                assertTrue(
                    "${tab.label} operating should succeed (banners=${op.banners.size}, blocks=${op.blocks.size})",
                    op.isSuccess && (op.banners.isNotEmpty() || op.blocks.isNotEmpty())
                )
            }
        }

        val (trendingHome, _) = MovieBoxBffApiClient.fetchTrendingV2(
            tab = MovieBoxBffTab.HOME,
            page = 1,
            sessionId = "90b175f1-dc6a-4e05-b6af-024c6eea87de",
            perPage = 12
        )
        assertTrue("Home trending/v2 should return items (size=${trendingHome.size})", trendingHome.isNotEmpty())

        val (trendingTv, _) = MovieBoxBffApiClient.fetchTrendingV2(
            tab = MovieBoxBffTab.TV_SERIES,
            page = 1,
            sessionId = "90b175f1-dc6a-4e05-b6af-024c6eea87de",
            perPage = 12
        )
        assertTrue("TV trending/v2 should return items (size=${trendingTv.size})", trendingTv.isNotEmpty())

        val (trendingIndian, _) = MovieBoxBffApiClient.fetchTrendingV2(
            tab = MovieBoxBffTab.INDIAN,
            page = 1,
            sessionId = "90b175f1-dc6a-4e05-b6af-024c6eea87de",
            perPage = 12
        )
        assertTrue("Indian trending/v2 should return items (size=${trendingIndian.size})", trendingIndian.isNotEmpty())

        val (shortsItems, _) = MovieBoxBffApiClient.fetchShortsMostTrending(
            page = 1,
            sessionId = "a1372913-a2d5-42c5-8901-0a0d6cab8ea9",
            perPage = 8
        )
        assertTrue("Shorts most-trending should return items (size=${shortsItems.size})", shortsItems.isNotEmpty())

        val genreRes = MovieBoxBffApiClient.fetchGenreTop("5324741664882279848", page = 1, perPage = 10)
        assertTrue("Genre top should succeed (items=${genreRes.items.size})", genreRes.isSuccess && genreRes.items.isNotEmpty())

        assertNotNull("Home should expose at least one ranking block", homeFirstRankingBlock)
        val realRankRes = MovieBoxBffApiClient.fetchTabRankingList(
            tabId = homeFirstRankingBlock!!.ranking.tabId,
            rankingListId = homeFirstRankingBlock.ranking.rankingListId,
            categoryType = homeFirstRankingBlock.ranking.tabs.firstOrNull()?.categoryId ?: "",
            page = 1,
            perPage = 12
        )
        assertTrue("tab/ranking-list should return subjects", realRankRes.isSuccess && realRankRes.subjects.isNotEmpty())

        val staffInfo = MovieBoxBffApiClient.fetchStaffInfo("2096560681788000944")
        assertNotNull("Staff info should return actor profile", staffInfo)
        assertTrue("Staff name should be non-blank", !staffInfo?.name.isNullOrBlank())

        val staffSubjects = MovieBoxBffApiClient.fetchStaffSubjectList("2096560681788000944", start = 1, end = 9)
        assertTrue("Staff subject list should return filmography", staffSubjects.isSuccess && staffSubjects.items.isNotEmpty())

        val secondSubTab = homeFirstRankingBlock.ranking.tabs.getOrNull(1)
        if (secondSubTab != null && secondSubTab.categoryId.isNotBlank()) {
            val subTabItems = MovieBoxBffApiClient.fetchOperatingRankListMulti(
                opId = homeFirstRankingBlock.ranking.id,
                categoryId = secondSubTab.categoryId
            )
            assertTrue(
                "tab-operating-ranklistmulti should return items for opId=${homeFirstRankingBlock.ranking.id} categoryId=${secondSubTab.categoryId}",
                subTabItems.isNotEmpty()
            )
        }
    }

    @Test
    fun parseOperatingResponse_preservesUntitledImageItemsWithoutForcingTitles() {
        val sampleJson = """
            {
              "code": 0,
              "data": {
                "hasMore": false,
                "version": "ver_3",
                "items": [
                  {
                    "type": "BANNER",
                    "opId": "b_no_title",
                    "banner": {
                      "banners": [
                        {
                          "id": "b1",
                          "title": "",
                          "image": { "url": "https://img.example/banner_art.jpg" },
                          "subject": { "subjectId": "s200", "title": "" }
                        }
                      ]
                    }
                  },
                  {
                    "type": "SUBJECTS_MOVIE",
                    "opId": "sec_no_title",
                    "title": "",
                    "subjects": [
                      { "subjectId": "m_img_only", "title": "", "cover": { "url": "https://img.example/only_cover.jpg" }, "subjectType": 1 },
                      { "subjectId": "m_no_img", "title": "Should Be Excluded Because No Image", "subjectType": 1 }
                    ]
                  },
                  {
                    "type": "CUSTOM",
                    "opId": "cu_art",
                    "title": "Classic Anime Series",
                    "customData": {
                      "rowCount": 1,
                      "items": [
                        {
                          "id": "c_art_1",
                          "title": "",
                          "image": { "url": "https://img.example/doraemon_art.jpg", "width": 315, "height": 402 },
                          "subject": { "subjectId": "sub_1", "title": "Should Not Force On Custom Artwork", "cover": { "url": "https://img.example/other.jpg" } }
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = MovieBoxBffApiClient.parseOperatingResponse(sampleJson, MovieBoxBffTab.ANIME)
        assertTrue(result.isSuccess)
        assertEquals(1, result.banners.size)
        assertEquals("", result.banners.first().title)
        assertEquals("https://img.example/banner_art.jpg", result.banners.first().backdropUrl)

        assertEquals(2, result.blocks.size)
        val movieSec = (result.blocks[0] as MobileBffBlock.CarouselSectionBlock).section
        assertEquals("", movieSec.title)
        assertEquals(1, movieSec.items.size)
        assertEquals("", movieSec.items.first().title)
        assertEquals("https://img.example/only_cover.jpg", movieSec.items.first().coverUrl)

        val customSec = result.blocks[1] as MobileBffBlock.CustomGridBlock
        assertEquals(1, customSec.items.size)
        assertEquals("", customSec.items.first().title)
        assertEquals("https://img.example/doraemon_art.jpg", customSec.items.first().imageUrl)
    }

    @Test
    fun parseOperatingRankListMultiResponse_parsesSubjects() {
        val sampleJson = """
            {
              "code": 0,
              "message": "ok",
              "data": {
                "subjects": [
                  {
                    "subjectId": "103356882055843208",
                    "title": "Clayface [Hindi]",
                    "imdbRatingValue": "7.5",
                    "subjectType": 1,
                    "releaseDate": "2026-09-11",
                    "genre": "Action, Adventure, Horror",
                    "cover": { "url": "https://img.example/clayface.jpg", "width": 2024, "height": 3000 }
                  }
                ],
                "more": {
                  "image": { "url": "https://img.example/view_more.jpg", "width": 300, "height": 450 },
                  "deepLink": "oneroom://open?type=/rank/all&rankingListId=rl_1"
                }
              }
            }
        """.trimIndent()
        val parsed = MovieBoxBffApiClient.parseOperatingRankListMultiResponse(sampleJson)
        assertEquals(2, parsed.size)
        assertEquals("103356882055843208", parsed.first().id)
        assertEquals("Clayface [Hindi]", parsed.first().title)
        assertEquals("7.5", parsed.first().rating)
        assertEquals("https://img.example/clayface.jpg", parsed.first().coverUrl)
        assertEquals("__more_card__", parsed.last().id)
        assertEquals("", parsed.last().title)
        assertEquals("https://img.example/view_more.jpg", parsed.last().coverUrl)
    }

    @Test
    fun parseSearchSuggestAndSearchV2_parsesResultsStaffAndDetailUrlFallback() {
        val suggestJson = """
            {
              "code": 0,
              "data": {
                "items": [
                  {"type": 0, "word": "Krrish 3", "subject": null, "staff": null},
                  {"type": 0, "word": "krrish 3"},
                  {"type": 1, "word": null, "subject": {"title": "Koi... Mil Gaya"}},
                  {"type": 2, "word": "", "staff": {"name": "Hrithik Roshan"}}
                ]
              }
            }
        """.trimIndent()
        val suggestions = MovieBoxBffApiClient.parseSearchSuggestionsResponse(suggestJson)
        assertEquals(listOf("Krrish 3", "Koi... Mil Gaya", "Hrithik Roshan"), suggestions)

        val searchV2Json = """
            {
              "code": 0,
              "data": {
                "pager": {"hasMore": true, "nextPage": "2", "page": "1", "perPage": 10},
                "results": [
                  {
                    "topicType": "SUBJECT",
                    "subjects": [
                      {
                        "subjectId": "101",
                        "subjectType": 1,
                        "title": "Krrish",
                        "detailPath": null,
                        "detailUrl": "https://movie-box.co/detail/krrish-hindi-e9jud4zbPK5",
                        "cover": {"url": "https://img.example.com/krrish.jpg"}
                      },
                      {
                        "subjectId": "707",
                        "subjectType": 7,
                        "title": "Quick Drama Short",
                        "detailUrl": "https://movie-box.co/detail/quick-short-abc123",
                        "cover": {"url": "https://img.example.com/short.jpg"}
                      },
                      {
                        "subjectId": "505",
                        "subjectType": 5,
                        "title": "Science Lesson",
                        "genre": "Education",
                        "cover": {"url": "https://img.example.com/edu.jpg"}
                      }
                    ],
                    "staffs": []
                  },
                  {
                    "topicType": "STAFF",
                    "subjects": [],
                    "staffs": [
                      {
                        "staffId": "st_1",
                        "name": "Master Hrithik",
                        "avatarUrl": "",
                        "description": "Actor",
                        "subjectNum": 4,
                        "staffTypes": [{"id": 1, "name": "Actor"}]
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = MovieBoxBffApiClient.parseSearchV2Response(searchV2Json)
        assertTrue(parsed.isSuccess)
        assertTrue(parsed.hasMore)
        assertEquals(4, parsed.items.size)
        assertEquals("krrish-hindi-e9jud4zbPK5", parsed.items[0].detailPath)
        assertEquals(7, parsed.items[1].subjectType)
        assertTrue(parsed.items[1].isShortsContent)
        assertEquals("quick-short-abc123", parsed.items[1].detailPath)
        assertEquals(5, parsed.items[2].subjectType)
        assertEquals("st_1", parsed.items[3].id)
        assertEquals("staff", parsed.items[3].source)
        assertEquals("Actor", parsed.items[3].genre)
        assertEquals("4 works", parsed.items[3].corner)
    }
}
