package com.example

import com.example.data.api.KukuTvApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KukuTvParserTest {

    @Test
    fun parseHomepageFeed_placesGenreTrayAsTitlelessLandscapeSectionWithoutFiltersOrViewMore() {
        val homeJson = """
            {
              "nav_bar_items": [
                { "slug": "popular", "title": "Popular", "is_selected": true },
                { "slug": "ranking", "title": "Ranking", "is_selected": false }
              ],
              "has_more": true,
              "next_page_num": 2,
              "items": [
                {
                  "slug": "popular_genres",
                  "view_type": "grid_genres_tray",
                  "title": "Popular Genres",
                  "uri": null,
                  "items": [
                    {
                      "slug": "action-1",
                      "genre": {
                        "title": "Action",
                        "image": "https://images.cdn.kukufm.com/genre_icons/action-col.webp",
                        "uri": "/api/v3/home/category_more_shows?size=10&show_category=Action&selected_tab=popular&item_type=genre",
                        "slug": "action-1"
                      }
                    },
                    {
                      "slug": "hindi-lang",
                      "genre": {
                        "title": "Hindi",
                        "image": "https://images.cdn.kukufm.com/lang_icons/hindi.webp",
                        "uri": "/api/v3/home/category_more_shows?size=10&show_category=Hindi&selected_tab=popular&item_type=language",
                        "slug": "hindi-lang"
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val feed = KukuTvApiClient.parseHomepageFeed(homeJson, tabSlug = "popular", page = 1)
        assertTrue("Popular tab must not render Action/Rebirth in top filters", feed.filters.isEmpty())
        assertEquals(1, feed.sections.size)

        val genreSection = feed.sections.first()
        assertEquals("KUKUTV_GENRE_CARDS", genreSection.type)
        assertEquals("Popular Genres", genreSection.title)
        assertEquals("", genreSection.genreTopId)
        assertEquals(2, genreSection.items.size)

        val actionCard = genreSection.items[0]
        assertEquals("", actionCard.title)
        assertEquals("Action", actionCard.genre)
        assertEquals("kukutv_category", actionCard.source)
        assertEquals("/api/v3/home/category_more_shows?size=10&show_category=Action&selected_tab=popular&item_type=genre", actionCard.detailPath)
        assertTrue(actionCard.coverWidth > actionCard.coverHeight)
    }

    @Test
    fun parseShowDetail_extractsMetadataAndTotalEpisodes() {
        val detailJson = """
            {
              "audio_track_visible_s": 20,
              "auto_play_in_mini_player": true,
              "show": {
                "id": 280668,
                "slug": "the-sea-kings-bride",
                "title": "The Sea King's Bride",
                "description": "Born illegitimate and condemned to a life of humiliation.",
                "image": "https://images.cdn.kukufm.com/banners/test.png",
                "language": "hindi",
                "language_label": "Hindi",
                "n_episodes": 404,
                "banner_preview_url": "https://kukurlx.ixadrama.in/video-episode/0d1b8fbb/1699298/master.m3u8",
                "meta_data": {
                  "genres": ["Fantasy", "Romance"]
                }
              }
            }
        """.trimIndent()

        val detail = KukuTvApiClient.parseShowDetail(detailJson)
        assertNotNull(detail)
        assertEquals("280668", detail!!.subjectId)
        assertEquals("the-sea-kings-bride", detail.detailPath)
        assertEquals("The Sea King's Bride", detail.title)
        assertEquals(404, detail.totalEpisodes)
        assertEquals("Born illegitimate and condemned to a life of humiliation.", detail.description)
        assertEquals("Hindi", detail.country)
    }

    @Test
    fun parseShowListPage_parsesCategoryMoreShowsResponse() {
        val catJson = """
            {
              "has_more": true,
              "next_page_num": 2,
              "items": [
                {
                  "slug": "lang_more_shows_hindi",
                  "view_type": "grid_single_show",
                  "title": "Hindi",
                  "items": [
                    {
                      "uri": "app://kukufm/show/coolie-ka-tatkal-love/",
                      "image": "https://images.cdn.kukufm.com/banners/coolie.png",
                      "slug": "coolie-ka-tatkal-love",
                      "metadata": {
                        "epi_info_text": "68 Eps"
                      },
                      "show": {
                        "id": 284226,
                        "slug": "coolie-ka-tatkal-love",
                        "title": "Coolie Ka Tatkal Love",
                        "n_episodes": 68
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val (items, hasMore) = KukuTvApiClient.parseShowListPage(catJson)
        assertTrue(hasMore)
        assertEquals(1, items.size)
        assertEquals("coolie-ka-tatkal-love", items.first().detailPath)
        assertEquals(68, items.first().totalEpisodes)
        assertTrue(items.first().isKukuTvServer)
    }

    @Test
    fun parseShowListPage_skipsFeedbackAndNonReelEntriesInPublicV22Search() {
        val v22Items = (1..10).joinToString(",") { idx ->
            """
            {
              "view_type": "show",
              "slug": "reel-show-$idx",
              "metadata": { "epi_info_text": "${idx + 10} Eps" },
              "show": {
                "id": ${1000 + idx},
                "slug": "reel-show-$idx",
                "title": "Reel Show $idx",
                "show_type": "reel",
                "image": "https://images.cdn.kukufm.com/banners/r$idx.png"
              }
            }
            """.trimIndent()
        }
        val body = """
            {
              "items": [
                $v22Items,
                {
                  "view_type": "show",
                  "slug": "audio-only",
                  "show": {
                    "id": 9999,
                    "slug": "audio-only",
                    "title": "Audio Book",
                    "show_type": "audio"
                  }
                },
                {
                  "view_type": "feedback",
                  "text": "Are these results helpful?"
                }
              ]
            }
        """.trimIndent()

        val (items, hasMore) = KukuTvApiClient.parseShowListPage(body)
        assertEquals(10, items.size)
        assertTrue(hasMore)
        assertTrue(items.all { it.isKukuTvServer && it.title.startsWith("Reel Show") })
    }

    @Test
    fun extractSearchQueryFromUri_handlesCategoryAndCollectionPaths() {
        assertEquals(
            "Love Triangle",
            KukuTvApiClient.extractSearchQueryFromUri(
                "/api/v3/home/category_more_shows?size=10&show_category=Love+Triangle&selected_tab=popular&item_type=trope"
            )
        )
        assertEquals(
            "Hindi",
            KukuTvApiClient.extractSearchQueryFromUri(
                "/api/v3/home/category_more_shows?size=10&show_category=Hindi&selected_tab=popular&item_type=language"
            )
        )
        assertEquals(
            "revenge",
            KukuTvApiClient.extractSearchQueryFromUri("/api/v2.2/search/?q=revenge")
        )
        assertEquals(
            "love",
            KukuTvApiClient.extractSearchQueryFromUri("/api/v3/home/top_10_in_india/see_more_shows?size=10")
        )
    }

    @Test
    fun parseHomepageFeed_parsesBrowseByLanguageSectionWithInnerTitleMetadata() {
        val homeJson = """
            {
              "nav_bar_items": [
                { "slug": "popular", "title": "Popular", "is_selected": true }
              ],
              "items": [
                {
                  "id": 83187,
                  "slug": "ml_popular_language_3_9",
                  "view_type": "grid_genres_tray",
                  "title": "Browse by Language",
                  "items": [
                    {
                      "slug": "hindi",
                      "genre": {
                        "title": "Hindi",
                        "image": "https://images.cdn.kukufm.com/lang_icons/home-section/hindi_v2.webp",
                        "uri": "/api/v3/home/category_more_shows?size=10&show_category=Hindi&selected_tab=popular&item_type=language",
                        "slug": "hindi"
                      }
                    },
                    {
                      "slug": "english",
                      "genre": {
                        "title": "English",
                        "image": "https://images.cdn.kukufm.com/lang_icons/home-section/english_v2.webp",
                        "uri": "/api/v3/home/category_more_shows?size=10&show_category=English&selected_tab=popular&item_type=language",
                        "slug": "english"
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val feed = KukuTvApiClient.parseHomepageFeed(homeJson, tabSlug = "popular", page = 1)
        assertEquals(1, feed.sections.size)
        val langSection = feed.sections.first()
        assertEquals("Browse by Language", langSection.title)
        assertEquals("KUKUTV_GENRE_CARDS", langSection.type)
        assertEquals("", langSection.genreTopId)
        assertEquals(2, langSection.items.size)
        assertEquals("", langSection.items[0].title)
        assertEquals("Hindi", langSection.items[0].genre)
        assertEquals("English", langSection.items[1].genre)
        assertTrue(langSection.items[0].detailPath.contains("item_type=language"))
    }

    @Test
    fun parseSearchResponse_extractsLanguagesAndFiltersFeedback() {
        val searchJson = """
            {
              "languages": [
                { "is_selected": false, "id": 1, "title": "Hindi • हिंदी", "slug": "hindi" },
                { "is_selected": true, "id": 2, "title": "English", "slug": "english" },
                { "is_selected": false, "id": 8, "title": "Tamil • தமிழ்", "slug": "tamil" }
              ],
              "items": [
                {
                  "view_type": "show",
                  "slug": "love-and-century",
                  "metadata": { "epi_info_text": "52 Eps" },
                  "show": {
                    "id": 280111,
                    "slug": "love-and-century",
                    "title": "Love And Century",
                    "image": "https://images.cdn.kukufm.com/banners/lac.png"
                  }
                },
                {
                  "view_type": "feedback",
                  "text": "Was this helpful?"
                }
              ]
            }
        """.trimIndent()

        val res = KukuTvApiClient.parseSearchResponse(searchJson)
        assertEquals(3, res.languages.size)
        assertEquals("2", res.selectedLanguageId)
        assertEquals("Hindi", res.languages[0].title)
        assertEquals("English", res.languages[1].title)
        assertEquals("Tamil", res.languages[2].title)
        assertTrue(res.languages[1].isSelected)
        assertEquals(1, res.items.size)
        assertEquals("Love And Century", res.items[0].title)
        assertEquals("love-and-century", res.items[0].detailPath)
    }

    @Test
    fun optimizeImageUrl_rewritesRawKukuCdnToFastWebpThumbnail() {
        val raw = "https://images.cdn.kukufm.com/https://kukufm.s3.amazonaws.com/banners/test.png"
        assertEquals(
            "https://images.cdn.kukufm.com/f:webp/w:360/q:70/https://kukufm.s3.amazonaws.com/banners/test.png",
            KukuTvApiClient.optimizeImageUrl(raw, width = 360, quality = 70)
        )
        val rawS3ApSouth = "https://s3.ap-south-1.amazonaws.com/kukufm/banners/8b3fc4d2.png"
        assertEquals(
            "https://images.cdn.kukufm.com/f:webp/w:360/q:70/https://s3.ap-south-1.amazonaws.com/kukufm/banners/8b3fc4d2.png",
            KukuTvApiClient.optimizeImageUrl(rawS3ApSouth, width = 360, quality = 70)
        )
        val rawS3UsEast = "https://kukufm.s3.amazonaws.com/banners/13750db1.png"
        assertEquals(
            "https://images.cdn.kukufm.com/f:webp/w:360/q:70/https://kukufm.s3.amazonaws.com/banners/13750db1.png",
            KukuTvApiClient.optimizeImageUrl(rawS3UsEast, width = 360, quality = 70)
        )
        val alreadyOptimized = "https://images.cdn.kukufm.com/f:webp/w:360/q:70/https://kukufm.s3.amazonaws.com/banners/test.png"
        assertEquals(alreadyOptimized, KukuTvApiClient.optimizeImageUrl(alreadyOptimized))
    }

    @Test
    fun cleanSearchLanguageTitle_returnsEnglishOnly() {
        assertEquals("Hindi", KukuTvApiClient.cleanSearchLanguageTitle("Hindi • हिंदी", "hindi"))
        assertEquals("English", KukuTvApiClient.cleanSearchLanguageTitle("English", "english"))
        assertEquals("Bengali", KukuTvApiClient.cleanSearchLanguageTitle("Bengali • বাংলা", "bengali"))
    }

    @Test
    fun parseSearchResponse_extractsDirectThumbnailDataTitleImageAndPortrait() {
        val searchJson = """
            {
              "languages": [{ "id": 1, "title": "Hindi • हिंदी", "slug": "hindi", "is_selected": true }],
              "items": [
                {
                  "view_type": "show",
                  "slug": "super-dad-and-son",
                  "show": {
                    "id": 274245,
                    "slug": "super-dad-and-son",
                    "title": "Pitaji : The BOSS",
                    "image": "https://kukufm.s3.amazonaws.com/banners/raw.png",
                    "other_images": null,
                    "thumbnail_data": {
                      "dvd_portrait": "https://images.cdn.kukufm.com/w:400/f:webp/q:85/https://kukufm.s3.amazonaws.com/banners/portrait.png",
                      "key_art": "https://images.cdn.kukufm.com/h:720/f:webp/q:85/https://kukufm.s3.amazonaws.com/banners/keyart.png",
                      "title_image": "https://images.cdn.kukufm.com/h:300/f:webp/q:85/https://kukufm.s3.amazonaws.com/banners/logo.png"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val res = KukuTvApiClient.parseSearchResponse(searchJson, requestedLanguageId = "1")
        assertEquals(1, res.items.size)
        val item = res.items.first()
        assertEquals(
            "https://images.cdn.kukufm.com/w:400/f:webp/q:85/https://kukufm.s3.amazonaws.com/banners/portrait.png",
            item.coverUrl
        )
        assertEquals(
            "https://images.cdn.kukufm.com/h:300/f:webp/q:85/https://kukufm.s3.amazonaws.com/banners/logo.png",
            item.titleImageUrl
        )
    }
}
