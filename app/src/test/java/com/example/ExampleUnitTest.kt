package com.example

import com.example.data.model.toMovieItem
import com.example.ui.home.components.PlayerDoubleTapFeedback
import com.example.ui.home.components.PlayerGestureType
import com.example.ui.home.components.PlayerSeekHudState
import com.example.ui.home.components.formatGestureTime
import com.example.ui.home.components.shouldUseCompactMovieBoxCards
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests verifying player gestures and helper logic.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun formatGestureTime_formatsCorrectly() {
    assertEquals("00:00", formatGestureTime(0L))
    assertEquals("00:10", formatGestureTime(10_000L))
    assertEquals("01:30", formatGestureTime(90_000L))
    assertEquals("1:05:30", formatGestureTime(3_930_000L))
  }

  @Test
  fun playerDoubleTapFeedback_initializesProperly() {
    val forward = PlayerDoubleTapFeedback(isRight = true)
    val rewind = PlayerDoubleTapFeedback(isRight = false)
    assertTrue(forward.isRight)
    assertFalse(rewind.isRight)
  }

  @Test
  fun playerSeekHudState_computesForwardStatus() {
    val forwardState = PlayerSeekHudState(targetMs = 45000L, durationMs = 120000L, deltaMs = 15000L, isForward = true)
    val rewindState = PlayerSeekHudState(targetMs = 15000L, durationMs = 120000L, deltaMs = -15000L, isForward = false)
    assertTrue(forwardState.isForward)
    assertFalse(rewindState.isForward)
    assertEquals(PlayerGestureType.SWIPE_SEEK, PlayerGestureType.valueOf("SWIPE_SEEK"))
  }

  @Test
  fun shouldUseCompactMovieBoxCards_matchesTitleAndDestinationRules() {
    // Has View More / All -> always normal size (compact = false)
    assertFalse(shouldUseCompactMovieBoxCards(hasDestination = true, totalCount = 5, titledCount = 0))
    assertFalse(shouldUseCompactMovieBoxCards(hasDestination = true, totalCount = 5, titledCount = 5))

    // No View More / All, and most/all cards show titles -> normal size (compact = false)
    assertFalse(shouldUseCompactMovieBoxCards(hasDestination = false, totalCount = 6, titledCount = 6))
    assertFalse(shouldUseCompactMovieBoxCards(hasDestination = false, totalCount = 5, titledCount = 4))

    // No View More / All, and cards have no titles -> compact size (compact = true)
    assertTrue(shouldUseCompactMovieBoxCards(hasDestination = false, totalCount = 6, titledCount = 0))
    assertTrue(shouldUseCompactMovieBoxCards(hasDestination = false, totalCount = 5, titledCount = 1))
  }

  @Test
  fun storyTvApiClient_endpointsAndCursorUpdateCorrectly() {
    assertEquals("https://storytv.ixadrama.in", com.example.data.api.StoryTvApiClient.PRIMARY_BASE_URL)
    assertEquals("https://elitemods-tv.onrender.com", com.example.data.api.StoryTvApiClient.FALLBACK_BASE_URL)
    assertEquals(0, com.example.data.api.StoryTvApiClient.computeEpisodeCursor(1))
    assertEquals(1, com.example.data.api.StoryTvApiClient.computeEpisodeCursor(2))
    assertEquals(4, com.example.data.api.StoryTvApiClient.computeEpisodeCursor(5))
    assertEquals(0, com.example.data.api.StoryTvApiClient.computeEpisodeCursor(0))
  }

  @Test
  fun storyTvCategoryAndMixedModels_handleViewMoreAndEntries() {
    val withViewMore = com.example.data.model.CategorySection(
      id = "storytv_sec_568",
      title = "Trending Now",
      type = "STORYTV_SECTION",
      items = emptyList(),
      genreTopId = "568",
      opId = "568",
      isVskitSection = true
    )
    val withoutViewMore = com.example.data.model.CategorySection(
      id = "storytv_sec_119",
      title = "Story TV Specials",
      type = "STORYTV_SECTION",
      items = emptyList(),
      genreTopId = "",
      opId = "119",
      isVskitSection = true
    )
    assertTrue(withViewMore.hasViewMoreDestination)
    assertFalse(withoutViewMore.hasViewMoreDestination)

    val single = com.example.data.api.StoryTvMixedEntry.SingleShow(
      com.example.data.model.MovieItem(id = "4593", title = "Adhura")
    )
    val row = com.example.data.api.StoryTvMixedEntry.CollectionRow(
      id = "col_1",
      title = "Top Picks",
      items = listOf(com.example.data.model.MovieItem(id = "4594", title = "Show 2"))
    )
    val feed = com.example.data.api.StoryTvHomeFeed(
      heroItems = listOf(com.example.data.model.MovieItem(id = "79", title = "Hero")),
      sections = listOf(withViewMore, withoutViewMore),
      trendingSectionId = "133",
      trendingEntries = listOf(single, row),
      trendingHasMore = true
    )
    assertEquals(1, feed.heroItems.size)
    assertEquals(2, feed.sections.size)
    assertEquals(2, feed.trendingEntries.size)
    assertTrue(feed.trendingHasMore)
  }

  @Test
  fun playerDoubleTapFeedback_supportsProgressiveMultiTapSeconds() {
    val tap1 = PlayerDoubleTapFeedback(isRight = true, totalSeconds = 10)
    val tap2 = tap1.copy(totalSeconds = tap1.totalSeconds + 10)
    val tap3 = tap2.copy(totalSeconds = tap2.totalSeconds + 10)
    assertEquals(10, tap1.totalSeconds)
    assertEquals(20, tap2.totalSeconds)
    assertEquals(30, tap3.totalSeconds)

    val rev1 = PlayerDoubleTapFeedback(isRight = false, totalSeconds = 10)
    val rev2 = rev1.copy(totalSeconds = rev1.totalSeconds + 10)
    assertFalse(rev2.isRight)
    assertEquals(20, rev2.totalSeconds)
  }

  @Test
  fun movieItem_strictSubjectType7ShortsGatingForMovieBoxAndLookr() {
    val nonShortsWithShortCorner = com.example.data.model.MovieItem(
      id = "m1",
      title = "Short Title",
      genre = "Short",
      corner = "Shorts",
      subjectType = 2,
      isSeries = true,
      source = "moviebox"
    )
    assertFalse(nonShortsWithShortCorner.isShortsContent)

    val lookrNonShorts = com.example.data.model.MovieItem(
      id = "l1",
      title = "Lookr Portrait Drama",
      corner = "ShortTV",
      subjectType = 2,
      isSeries = true,
      source = "lookr"
    )
    assertFalse(lookrNonShorts.isShortsContent)

    val movieBoxShorts = com.example.data.model.MovieItem(
      id = "s1",
      title = "True Short",
      subjectType = 7,
      source = "moviebox"
    )
    assertTrue(movieBoxShorts.isShortsContent)

    val lookrShorts = com.example.data.model.MovieItem(
      id = "s2",
      title = "Lookr True Short",
      subjectType = 7,
      source = "lookr"
    )
    assertTrue(lookrShorts.isShortsContent)

    val storyTvItem = com.example.data.model.MovieItem(
      id = "st1",
      title = "Story TV Show",
      subjectType = 1,
      isStoryTvServer = true
    )
    val freeReelsItem = com.example.data.model.MovieItem(
      id = "fr1",
      title = "FreeReels Show",
      subjectType = 2,
      isFreeReelsServer = true
    )
    val vskitItem = com.example.data.model.MovieItem(
      id = "vk1",
      title = "VSKit Show",
      subjectType = 2,
      isVskitServer = true
    )
    assertTrue(storyTvItem.isShortsContent)
    assertTrue(freeReelsItem.isShortsContent)
    assertTrue(vskitItem.isShortsContent)

    val bannerNonShorts = com.example.data.model.HeroBanner(
      id = "b1",
      title = "Short Film",
      genre = "Short",
      corner = "Shorts",
      subjectType = 1
    ).toMovieItem()
    assertFalse(bannerNonShorts.isShort)
    assertFalse(bannerNonShorts.isShortsContent)

    val bannerShorts = com.example.data.model.HeroBanner(
      id = "b2",
      title = "Mini Short",
      subjectType = 7
    ).toMovieItem()
    assertTrue(bannerShorts.isShort)
    assertTrue(bannerShorts.isShortsContent)
  }

  @Test
  fun movieBoxSearchBff_tabsAndFallbackFiltersWorkAcrossAll8Categories() {
    assertEquals(
      listOf("All", "Movie", "TV", "ShortTV", "Sports", "Music", "People", "Education"),
      com.example.data.model.MovieBoxSearchTab.entries.map { it.apiTabId }
    )
    assertEquals(
      listOf("All", "Movies", "Series", "Shorts", "Sports", "Music", "People", "Education"),
      com.example.data.model.MovieBoxSearchTab.entries.map { it.label }
    )

    val items = listOf(
      com.example.data.model.MovieItem(id = "m1", title = "Krrish", subjectType = 1, source = "moviebox"),
      com.example.data.model.MovieItem(id = "s1", title = "Krrish Series", subjectType = 2, isSeries = true, source = "moviebox"),
      com.example.data.model.MovieItem(id = "sh1", title = "Quick Short", subjectType = 7, isShort = true, source = "moviebox"),
      com.example.data.model.MovieItem(id = "sp1", title = "IPL Match", subjectType = 9, genre = "Sports", source = "moviebox"),
      com.example.data.model.MovieItem(id = "mu1", title = "Dil Na Diya", subjectType = 6, genre = "Music", source = "moviebox"),
      com.example.data.model.MovieItem(id = "st1", title = "Hrithik Roshan", subjectType = 0, source = "staff", genre = "Actor"),
      com.example.data.model.MovieItem(id = "ed1", title = "Physics 101", subjectType = 5, genre = "Education", source = "moviebox")
    )

    assertEquals(7, com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.ALL).size)
    assertEquals(listOf("m1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.MOVIES).map { it.id })
    assertEquals(listOf("s1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.SERIES).map { it.id })
    assertEquals(listOf("sh1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.SHORTS).map { it.id })
    assertEquals(listOf("sp1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.SPORTS).map { it.id })
    assertEquals(listOf("mu1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.MUSIC).map { it.id })
    assertEquals(listOf("st1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.PEOPLE).map { it.id })
    assertEquals(listOf("ed1"), com.example.data.repository.MovieBoxRepository.filterFallbackSearchItems(items, com.example.data.model.MovieBoxSearchTab.EDUCATION).map { it.id })
  }

  @Test
  fun starProfile_formatFilmographyTitleFormatsCountCorrectly() {
    assertEquals("Filmography (307)", com.example.ui.home.formatFilmographyTitle(307))
    assertEquals("Filmography (1)", com.example.ui.home.formatFilmographyTitle(1))
    assertEquals("Filmography", com.example.ui.home.formatFilmographyTitle(0))
    assertEquals("Filmography", com.example.ui.home.formatFilmographyTitle(-5))
  }

  @Test
  fun movieBoxBff_familyModeOffOnlyForSearchAndSuggestions() {
    assertEquals(
      "0",
      com.example.data.api.MovieBoxBffApiClient.effectiveFamilyModeForEndpoint("subject-api/search-suggest")
    )
    assertEquals(
      "0",
      com.example.data.api.MovieBoxBffApiClient.effectiveFamilyModeForEndpoint("subject-api/search/v2")
    )
    assertEquals(
      "1",
      com.example.data.api.MovieBoxBffApiClient.effectiveFamilyModeForEndpoint("tab-operating")
    )
    assertEquals(
      "1",
      com.example.data.api.MovieBoxBffApiClient.effectiveFamilyModeForEndpoint("subject-api/trending/v2")
    )
    assertEquals(
      "1",
      com.example.data.api.MovieBoxBffApiClient.effectiveFamilyModeForEndpoint("subject-api/genre-top")
    )
    assertTrue(
      com.example.data.api.MovieBoxBffApiClient.buildClientInfoJson("b1")
        .contains(""""X-Family-Mode":"1"""")
    )
    assertTrue(
      com.example.data.api.MovieBoxBffApiClient.buildClientInfoJson("b1", familyMode = "0")
        .contains(""""X-Family-Mode":"0"""")
    )
  }

  @Test
  fun lookrApiClient_detectsExpiredJwtAndNormalizesBearer() {
    val expiredBearer =
      "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTc5NzA0OTI1NiwiaWF0IjoxNzg5MjcyOTU2fQ.9lDW-RX6eRIdW0GYGIn-Q9HvHRASck7WC8SlTJC0yE0"
    val freshBearer =
      "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs"

    assertTrue(com.example.data.api.LookrApiClient.isJwtExpired(expiredBearer, nowSeconds = 1797135906L))
    assertFalse(com.example.data.api.LookrApiClient.isJwtExpired(freshBearer, nowSeconds = 1797135906L))
    assertTrue(com.example.data.api.LookrApiClient.isJwtExpired("malformed"))
    assertEquals("Bearer raw.jwt", com.example.data.api.LookrApiClient.normalizeBearerToken("raw.jwt"))
    assertEquals("Bearer raw.jwt", com.example.data.api.LookrApiClient.normalizeBearerToken("Bearer raw.jwt"))
    assertEquals("", com.example.data.api.LookrApiClient.normalizeBearerToken("   "))
  }
}

