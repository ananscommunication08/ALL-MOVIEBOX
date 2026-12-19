package com.example.data.repository

import android.content.Context
import com.example.data.api.MovieBoxApiClient
import com.example.data.api.VskitShortsApiClient
import com.example.data.model.HomeFeedData
import com.example.data.model.MovieItem
import com.example.data.model.VskitEpisodeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class MovieBoxRepository(private val context: Context) {

    /**
     * Emits the instant local cache first for 0% lag startup,
     * then queries the live MovieBox API and emits updated feed.
     */
    fun getHomeFeedStream(): Flow<HomeFeedData> = flow {
        // 1. Instant emit from cached bundle (< 5ms)
        val initialData = MovieBoxApiClient.loadBundledHomeFeed(context)
        emit(initialData)

        // 2. Fetch live data from network
        try {
            val liveData = MovieBoxApiClient.fetchHomeFeed(context)
            if (liveData.sections.isNotEmpty() || liveData.heroBanners.isNotEmpty()) {
                val existingTitles = liveData.sections.map { it.title.trim().lowercase() }.toSet()
                val additionalSections = initialData.sections.filter { initialSec ->
                    initialSec.items.isNotEmpty() && !existingTitles.contains(initialSec.title.trim().lowercase())
                }
                val mergedFeed = liveData.copy(
                    sections = liveData.sections + additionalSections,
                    heroBanners = if (liveData.heroBanners.isNotEmpty()) liveData.heroBanners else initialData.heroBanners
                )
                emit(mergedFeed)
            }
        } catch (_: Exception) {
            // If offline, initialData already emitted
        }
    }.flowOn(Dispatchers.IO)

    suspend fun refreshHomeFeed(): HomeFeedData = withContext(Dispatchers.IO) {
        val initialData = MovieBoxApiClient.loadBundledHomeFeed(context)
        val liveData = MovieBoxApiClient.fetchHomeFeed(context)
        if (liveData.sections.isNotEmpty() || liveData.heroBanners.isNotEmpty()) {
            val existingTitles = liveData.sections.map { it.title.trim().lowercase() }.toSet()
            val additionalSections = initialData.sections.filter { initialSec ->
                initialSec.items.isNotEmpty() && !existingTitles.contains(initialSec.title.trim().lowercase())
            }
            liveData.copy(
                sections = liveData.sections + additionalSections,
                heroBanners = if (liveData.heroBanners.isNotEmpty()) liveData.heroBanners else initialData.heroBanners
            )
        } else {
            initialData
        }
    }

    /**
     * Server 2: Shorts TV feed stream
     */
    fun getShortsTvFeedStream(): Flow<HomeFeedData> = flow {
        try {
            val liveData = VskitShortsApiClient.fetchShortsTabOperations()
            if (liveData.sections.isNotEmpty() || liveData.heroBanners.isNotEmpty()) {
                emit(liveData)
            }
        } catch (_: Exception) {
        }
    }

    suspend fun refreshShortsTvFeed(): HomeFeedData {
        return VskitShortsApiClient.fetchShortsTabOperations()
    }

    suspend fun fetchShortsRecommendList(page: Int = 1, perPage: Int = 20): Pair<List<MovieItem>, Boolean> {
        return VskitShortsApiClient.fetchShortsRecommendList(page, perPage)
    }

    suspend fun fetchFilterShortsList(
        page: Int = 1,
        perPage: Int = 24,
        channelId: Int = 1012
    ): Pair<List<MovieItem>, Boolean> {
        return VskitShortsApiClient.fetchFilterShortsList(page, perPage, channelId)
    }

    suspend fun fetchShortsEpisodes(subjectId: String): List<VskitEpisodeItem> {
        return VskitShortsApiClient.fetchShortsEpisodes(subjectId)
    }

    suspend fun searchShorts(keyword: String, page: Int = 1, perPage: Int = 20): List<MovieItem> {
        return VskitShortsApiClient.searchShorts(keyword, page, perPage)
    }

    suspend fun fetchEveryoneSearchShorts(): List<MovieItem> {
        return VskitShortsApiClient.fetchEveryoneSearch()
    }

    suspend fun fetchShortsSearchSuggestions(keyword: String): List<String> {
        return VskitShortsApiClient.fetchSearchSuggestions(keyword)
    }

    suspend fun fetchSearchSuggestions(keyword: String): List<String> {
        val primary = try {
            com.example.data.api.MovieBoxBffApiClient.fetchSearchSuggestions(keyword)
        } catch (_: Exception) {
            emptyList()
        }
        if (primary.isNotEmpty()) return primary
        return MovieBoxApiClient.fetchSearchSuggestions(context, keyword)
    }

    suspend fun fetchGenreRanking(
        genreTopId: String,
        page: Int = 1,
        perPage: Int = 20
    ): Pair<List<MovieItem>, Boolean> {
        return MovieBoxApiClient.fetchRankingListContent(context, genreTopId, page, perPage)
    }

    suspend fun searchMovies(keyword: String): List<MovieItem> {
        val primary = try {
            com.example.data.api.MovieBoxBffApiClient.searchV2(keyword)
        } catch (_: Exception) {
            com.example.data.model.MobileBffSearchPageResult(isSuccess = false)
        }
        if (primary.isSuccess) return primary.items
        return MovieBoxApiClient.searchMoviesApi(context, keyword)
    }

    suspend fun searchMoviesPage(
        keyword: String,
        page: Int = 1,
        perPage: Int = 20,
        tab: com.example.data.model.MovieBoxSearchTab = com.example.data.model.MovieBoxSearchTab.ALL
    ): Pair<List<MovieItem>, Boolean> {
        val primary = try {
            com.example.data.api.MovieBoxBffApiClient.searchV2(
                keyword = keyword,
                tab = tab,
                page = page,
                perPage = perPage
            )
        } catch (_: Exception) {
            com.example.data.model.MobileBffSearchPageResult(isSuccess = false)
        }
        if (primary.isSuccess) {
            return Pair(primary.items, primary.hasMore)
        }
        val (fallbackItems, fallbackHasMore) = MovieBoxApiClient.searchMoviesPage(context, keyword, page, perPage)
        return Pair(filterFallbackSearchItems(fallbackItems, tab), fallbackHasMore)
    }

    companion object {
        internal fun filterFallbackSearchItems(
            items: List<MovieItem>,
            tab: com.example.data.model.MovieBoxSearchTab
        ): List<MovieItem> {
            return when (tab) {
                com.example.data.model.MovieBoxSearchTab.ALL -> items
                com.example.data.model.MovieBoxSearchTab.MOVIES -> items.filter {
                    !it.isSeries &&
                        !it.isShortsContent &&
                        it.subjectType != 2 &&
                        it.subjectType != 5 &&
                        it.subjectType != 6 &&
                        it.subjectType != 7 &&
                        it.subjectType != 9 &&
                        !it.source.equals("staff", ignoreCase = true)
                }
                com.example.data.model.MovieBoxSearchTab.SERIES -> items.filter {
                    it.subjectType == 2 || (it.isSeries && !it.isShortsContent && it.subjectType != 7)
                }
                com.example.data.model.MovieBoxSearchTab.SHORTS -> items.filter {
                    it.subjectType == 7
                }
                com.example.data.model.MovieBoxSearchTab.SPORTS -> items.filter {
                    it.subjectType == 9 || it.genre.contains("Sport", ignoreCase = true)
                }
                com.example.data.model.MovieBoxSearchTab.MUSIC -> items.filter {
                    it.subjectType == 6 || it.genre.contains("Music", ignoreCase = true)
                }
                com.example.data.model.MovieBoxSearchTab.PEOPLE -> items.filter {
                    it.source.equals("staff", ignoreCase = true)
                }
                com.example.data.model.MovieBoxSearchTab.EDUCATION -> items.filter {
                    it.subjectType == 5 ||
                        it.genre.contains("Education", ignoreCase = true) ||
                        it.genre.contains("Kids", ignoreCase = true) ||
                        it.genre.contains("Documentary", ignoreCase = true)
                }
            }
        }
    }

    suspend fun fetchPlayStreams(
        subjectId: String,
        detailPath: String = "",
        isShort: Boolean = false,
        season: Int? = null,
        episode: Int? = null
    ): com.example.data.model.StreamPlayResult {
        return MovieBoxApiClient.fetchPlayStreams(context, subjectId, detailPath, isShort, season, episode)
    }

    /**
     * Server 4: Story TV methods
     */
    suspend fun fetchStoryTvHomepageFeed(forceRefresh: Boolean = false): com.example.data.api.StoryTvHomeFeed {
        return com.example.data.api.StoryTvApiClient.fetchHomepageFeed(forceRefresh = forceRefresh)
    }

    suspend fun fetchStoryTvSectionShows(
        sectionId: String,
        page: Int = 0,
        size: Int = 20
    ): Pair<List<MovieItem>, Boolean> {
        return com.example.data.api.StoryTvApiClient.fetchSectionShows(sectionId, page, size)
    }

    suspend fun fetchStoryTvMixedGridPage(
        sectionId: String = "133",
        page: Int = 0,
        size: Int = 20
    ): Pair<List<com.example.data.api.StoryTvMixedEntry>, Boolean> {
        return com.example.data.api.StoryTvApiClient.fetchMixedGridPage(sectionId, page, size)
    }

    suspend fun fetchStoryTvShows(page: Int = 0, size: Int = 50): Pair<List<MovieItem>, Boolean> {
        return com.example.data.api.StoryTvApiClient.fetchExploreShows(page, size)
    }

    suspend fun fetchStoryTvLanguages(): List<com.example.data.api.StoryTvLanguage> {
        return com.example.data.api.StoryTvApiClient.fetchLanguages()
    }

    suspend fun selectStoryTvLanguage(langId: Int): Boolean {
        return com.example.data.api.StoryTvApiClient.selectLanguage(langId)
    }

    suspend fun fetchStoryTvEpisodeList(showId: String): Pair<Int, List<com.example.data.api.StoryTvEpisodeItem>> {
        return com.example.data.api.StoryTvApiClient.fetchEpisodeList(showId)
    }

    suspend fun fetchStoryTvEpisodeMetadata(showId: String, cursor: Int = 0): List<com.example.data.api.StoryTvEpisodeItem> {
        return com.example.data.api.StoryTvApiClient.fetchEpisodeMetadata(showId, cursor)
    }

    suspend fun fetchStoryTvEpisodeStream(showId: String, episodeIndex: Int, forceRefresh: Boolean = false): String? {
        return com.example.data.api.StoryTvApiClient.fetchEpisodeStream(showId, episodeIndex, forceRefresh)
    }

    suspend fun fetchStoryTvStreamQualities(masterUrl: String): List<com.example.data.model.MovieStream> {
        return com.example.data.api.StoryTvApiClient.fetchHlsStreamQualities(masterUrl)
    }

    suspend fun fetchStoryTvSearchSuggestions(query: String): List<String> {
        return com.example.data.api.StoryTvApiClient.fetchSearchSuggestions(query)
    }

    suspend fun searchStoryTv(query: String): List<MovieItem> {
        return com.example.data.api.StoryTvApiClient.searchShows(query)
    }

    /**
     * Server 5: FreeReels methods (Default Dubbed tab 514)
     */
    suspend fun fetchFreeReelsHome(
        tabKey: String = "514",
        positionIndex: String = "10003"
    ): Pair<List<MovieItem>, String?> {
        return com.example.data.api.FreeReelsApiClient.fetchHomeTab(tabKey, positionIndex)
    }

    suspend fun fetchFreeReelsFeed(
        nextCursor: String,
        moduleKey: String = com.example.data.api.FreeReelsApiClient.activeModuleKey
    ): Pair<List<MovieItem>, Pair<String?, Boolean>> {
        return com.example.data.api.FreeReelsApiClient.fetchFeed(nextCursor, moduleKey)
    }

    suspend fun fetchFreeReelsEpisodes(seriesId: String): List<com.example.data.model.FreeReelsEpisodeItem> {
        return com.example.data.api.FreeReelsApiClient.fetchEpisodes(seriesId)
    }

    suspend fun searchFreeReels(query: String): List<MovieItem> {
        return com.example.data.api.FreeReelsApiClient.searchDramas(query)
    }

    /**
     * Server 7: KukuTV methods
     */
    suspend fun fetchKukuTvHomepageFeed(
        tabSlug: String = "popular",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): com.example.data.api.KukuTvHomeFeed {
        return com.example.data.api.KukuTvApiClient.fetchHomepageFeed(tabSlug, page, forceRefresh)
    }

    suspend fun fetchKukuTvMoreShows(
        uriOrPath: String,
        page: Int = 1
    ): Pair<List<MovieItem>, Boolean> {
        return com.example.data.api.KukuTvApiClient.fetchMoreShows(uriOrPath, page)
    }

    suspend fun fetchKukuTvEpisodes(
        showSlugOrId: String,
        maxInitialPages: Int = 5
    ): com.example.data.api.KukuTvEpisodesResult {
        return com.example.data.api.KukuTvApiClient.fetchEpisodes(showSlugOrId, maxInitialPages)
    }

    suspend fun fetchKukuTvEpisodeStream(
        showSlugOrId: String,
        episodeIndex: Int,
        forceRefresh: Boolean = false
    ): String? {
        return com.example.data.api.KukuTvApiClient.fetchEpisodeStream(showSlugOrId, episodeIndex, forceRefresh)
    }

    suspend fun fetchKukuTvHlsQualities(masterUrl: String): List<com.example.data.model.MovieStream> {
        return com.example.data.api.KukuTvApiClient.fetchHlsStreamQualities(masterUrl)
    }

    suspend fun fetchKukuTvShowDetail(showSlugOrId: String): com.example.data.model.SubjectDetailResult? {
        return com.example.data.api.KukuTvApiClient.fetchShowDetail(showSlugOrId)
    }

    suspend fun fetchKukuTvSearchSuggestions(query: String): List<String> {
        return com.example.data.api.KukuTvApiClient.fetchSearchSuggestions(query)
    }

    suspend fun searchKukuTv(query: String, page: Int = 1): List<MovieItem> {
        return com.example.data.api.KukuTvApiClient.searchShows(query, page)
    }

    suspend fun searchKukuTvWithLanguages(
        query: String,
        languageId: String = "",
        page: Int = 1
    ): com.example.data.api.KukuTvSearchResult {
        return com.example.data.api.KukuTvApiClient.searchShowsWithLanguages(query, languageId, page)
    }

    /**
     * Server 1 Primary: MovieBox Mobile BFF APIs (https://api6.aoneroom.com/wefeed-mobile-bff/)
     */
    suspend fun fetchMobileBffTabOperatingPage(
        tab: com.example.data.model.MovieBoxBffTab,
        pageNum: Int = 1,
        version: String = tab.initialVersion,
        pageSize: Int = 12
    ): com.example.data.model.MobileBffOperatingPageResult {
        return com.example.data.api.MovieBoxBffApiClient.fetchTabOperatingPage(
            tab = tab,
            pageNum = pageNum,
            version = version,
            pageSize = pageSize
        )
    }

    suspend fun fetchMobileBffTrendingV2(
        tab: com.example.data.model.MovieBoxBffTab,
        page: Int,
        sessionId: String,
        perPage: Int = 12
    ): Pair<List<MovieItem>, Boolean> {
        return com.example.data.api.MovieBoxBffApiClient.fetchTrendingV2(
            tab = tab,
            page = page,
            sessionId = sessionId,
            perPage = perPage
        )
    }

    suspend fun fetchMobileBffShortsTrending(
        page: Int,
        sessionId: String,
        perPage: Int = 8
    ): Pair<List<MovieItem>, Boolean> {
        return com.example.data.api.MovieBoxBffApiClient.fetchShortsMostTrending(
            page = page,
            sessionId = sessionId,
            perPage = perPage
        )
    }

    suspend fun fetchMobileBffGenreTop(
        categoryType: String,
        page: Int = 1,
        perPage: Int = 10
    ): com.example.data.model.GenreTopPageResult {
        return com.example.data.api.MovieBoxBffApiClient.fetchGenreTop(
            categoryType = categoryType,
            page = page,
            perPage = perPage
        )
    }

    suspend fun fetchMobileBffRankingList(
        tabId: String,
        rankingListId: String,
        categoryType: String = "",
        page: Int = 1,
        perPage: Int = 12
    ): com.example.data.model.RankingListPageResult {
        return com.example.data.api.MovieBoxBffApiClient.fetchTabRankingList(
            tabId = tabId,
            rankingListId = rankingListId,
            categoryType = categoryType,
            page = page,
            perPage = perPage
        )
    }

    suspend fun fetchMobileBffOperatingRankListMulti(
        opId: String,
        categoryId: String,
        isShortTab: Boolean = false
    ): List<MovieItem> {
        return com.example.data.api.MovieBoxBffApiClient.fetchOperatingRankListMulti(
            opId = opId,
            categoryId = categoryId,
            isShortTab = isShortTab
        )
    }

    suspend fun fetchMobileBffStaffInfo(
        staffId: String
    ): com.example.data.model.StaffProfileInfo? {
        return com.example.data.api.MovieBoxBffApiClient.fetchStaffInfo(staffId)
    }

    suspend fun fetchMobileBffStaffSubjects(
        staffId: String,
        start: Int = 1,
        end: Int = 15
    ): com.example.data.model.StaffSubjectListResult {
        return com.example.data.api.MovieBoxBffApiClient.fetchStaffSubjectList(
            staffId = staffId,
            start = start,
            end = end
        )
    }
}
