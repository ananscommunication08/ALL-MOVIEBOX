package com.example.data.model

import androidx.compose.runtime.Immutable
import java.net.URLDecoder
import java.util.UUID

enum class MovieBoxBffTab(
    val id: String,
    val label: String,
    val operatingEndpoint: String,
    val operatingTabId: String,
    val trendingTabId: String,
    val disablePlaylist: Boolean,
    val trendingClientStatus: String,
    val initialVersion: String
) {
    HOME(
        id = "home",
        label = "Home",
        operatingEndpoint = "tab-operating-page",
        operatingTabId = "0",
        trendingTabId = "1",
        disablePlaylist = true,
        trendingClientStatus = "1",
        initialVersion = "44de04c2a3e3f44a3552bb44da7c9a75"
    ),
    MOVIES(
        id = "movies",
        label = "Movies",
        operatingEndpoint = "tab-operating-page",
        operatingTabId = "2",
        trendingTabId = "2",
        disablePlaylist = false,
        trendingClientStatus = "1",
        initialVersion = "7cd4bec23a5b5fa485784f26605760cd"
    ),
    TV_SERIES(
        id = "tv_series",
        label = "TV Series",
        operatingEndpoint = "tab-operating-page",
        operatingTabId = "5",
        trendingTabId = "5",
        disablePlaylist = false,
        trendingClientStatus = "0",
        initialVersion = "caa3cc1f653656a22c4fb3f640670bd0"
    ),
    ANIME(
        id = "anime",
        label = "Anime",
        operatingEndpoint = "tab-operating-page",
        operatingTabId = "8",
        trendingTabId = "8",
        disablePlaylist = false,
        trendingClientStatus = "1",
        initialVersion = "ac5f0c0f773867eb99ef33ace44a84f5"
    ),
    INDIAN(
        id = "indian",
        label = "Indian",
        operatingEndpoint = "tab-operating-page",
        operatingTabId = "20",
        trendingTabId = "20",
        disablePlaylist = false,
        trendingClientStatus = "1",
        initialVersion = "eabea8d9150338e2b5b77f12f64af83d"
    ),
    SHORTS(
        id = "shorts",
        label = "Shorts",
        operatingEndpoint = "tab-operating",
        operatingTabId = "13",
        trendingTabId = "13",
        disablePlaylist = false,
        trendingClientStatus = "1",
        initialVersion = ""
    )
}

sealed interface MovieBoxDeepLinkRoute {
    data class RankAll(
        val tabId: String,
        val rankingListId: String,
        val categoryType: String,
        val title: String
    ) : MovieBoxDeepLinkRoute

    data class HomeCategory(
        val categoryType: String,
        val title: String
    ) : MovieBoxDeepLinkRoute

    data class StaffProfile(
        val staffId: String,
        val name: String = ""
    ) : MovieBoxDeepLinkRoute

    data class MovieDetail(
        val subjectId: String,
        val detailPath: String = "",
        val subjectType: Int = 0
    ) : MovieBoxDeepLinkRoute
}

object MovieBoxDeepLinkParser {
    fun parseParams(rawDeepLink: String): Map<String, String> {
        val raw = rawDeepLink.trim()
        if (raw.isBlank()) return emptyMap()
        val decoded = try {
            URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            raw
        }
        val queryPart = when {
            decoded.contains('?') -> decoded.substringAfter('?')
            decoded.contains("://") -> decoded.substringAfter("://").substringAfter('/', missingDelimiterValue = decoded.substringAfter("://"))
            else -> decoded
        }
        val map = linkedMapOf<String, String>()
        queryPart.split('&').forEach { segment ->
            val idx = segment.indexOf('=')
            if (idx > 0) {
                val key = segment.substring(0, idx).trim()
                val value = segment.substring(idx + 1).trim()
                if (key.isNotBlank()) {
                    map[key] = value
                }
            }
        }
        if (!map.containsKey("type")) {
            val typeIdx = decoded.indexOf("type=")
            if (typeIdx >= 0) {
                val tail = decoded.substring(typeIdx + 5).substringBefore('&')
                if (tail.isNotBlank()) map["type"] = tail
            }
        }
        return map
    }

    fun parse(
        rawDeepLink: String,
        fallbackTitle: String = "",
        fallbackTabId: String = "0",
        fallbackRankingListId: String = "",
        fallbackGenreTopId: String = ""
    ): MovieBoxDeepLinkRoute? {
        val params = parseParams(rawDeepLink)
        val type = params["type"].orEmpty().lowercase()
        val lowerRaw = rawDeepLink.lowercase()

        if (type.contains("/rank/all") ||
            type.contains("/ranking") ||
            lowerRaw.contains("type=/rank/all") ||
            lowerRaw.contains("%2frank%2fall")
        ) {
            val rankingListId = params["rankingListId"]?.ifBlank { null }
                ?: params["id"]?.ifBlank { null }
                ?: fallbackRankingListId
            val tabId = params["tabId"]?.ifBlank { null } ?: fallbackTabId
            val categoryType = params["categoryType"]?.ifBlank { null }
                ?: params["category"]?.ifBlank { null }
                ?: ""
            val title = params["title"]?.ifBlank { null } ?: fallbackTitle.ifBlank { "Rankings" }
            if (rankingListId.isNotBlank() || tabId.isNotBlank()) {
                return MovieBoxDeepLinkRoute.RankAll(
                    tabId = tabId,
                    rankingListId = rankingListId,
                    categoryType = categoryType,
                    title = title
                )
            }
        }

        if (type.contains("/home/category") ||
            type.contains("/category") ||
            type.contains("/collection") ||
            type.contains("/subject/list") ||
            type.contains("/topic") ||
            type.contains("/genre") ||
            type.contains("/custom") ||
            type.contains("/grid") ||
            lowerRaw.contains("type=/home/category") ||
            lowerRaw.contains("%2fhome%2fcategory")
        ) {
            val categoryType = params["categoryType"]?.ifBlank { null }
                ?: params["categoryId"]?.ifBlank { null }
                ?: params["genreTopId"]?.ifBlank { null }
                ?: params["collectionId"]?.ifBlank { null }
                ?: params["topicId"]?.ifBlank { null }
                ?: params["id"]?.ifBlank { null }
                ?: fallbackGenreTopId
            val title = params["title"]?.ifBlank { null }
                ?: params["name"]?.ifBlank { null }
                ?: fallbackTitle.ifBlank { "Category" }
            if (categoryType.isNotBlank()) {
                return MovieBoxDeepLinkRoute.HomeCategory(
                    categoryType = categoryType,
                    title = title
                )
            }
        }

        if (type.contains("/movie/staff") ||
            type.contains("/staff") ||
            lowerRaw.contains("type=/movie/staff") ||
            lowerRaw.contains("%2fmovie%2fstaff")
        ) {
            val staffId = params["staffId"]?.ifBlank { null }
                ?: params["id"]?.ifBlank { null }
                ?: ""
            val name = params["name"]?.ifBlank { null }
                ?: params["title"]?.ifBlank { null }
                ?: fallbackTitle
            if (staffId.isNotBlank()) {
                return MovieBoxDeepLinkRoute.StaffProfile(
                    staffId = staffId,
                    name = name
                )
            }
        }

        val isExplicitShortsRoute = type.contains("/shorts/detail") ||
            lowerRaw.contains("type=/shorts/detail") ||
            lowerRaw.contains("%2fshorts%2fdetail")
        val isExplicitMusicRoute = type.contains("/music/detail") ||
            type.contains("/song/detail") ||
            type.contains("/mv/detail")
        if (isExplicitShortsRoute ||
            isExplicitMusicRoute ||
            type.contains("/movie/detail") ||
            type.contains("/subject/detail") ||
            type.contains("/detail") ||
            lowerRaw.contains("type=/movie/detail") ||
            lowerRaw.contains("%2fmovie%2fdetail")
        ) {
            val subjectId = params["subjectId"]?.ifBlank { null }
                ?: params["id"]?.ifBlank { null }
                ?: ""
            val detailPath = params["detailPath"]?.ifBlank { null }
                ?: Regex("""/detail/([^/?#]+)""").find(rawDeepLink)?.groupValues?.getOrNull(1).orEmpty()
            val inferredType = params["subjectType"]?.toIntOrNull()?.takeIf { it > 0 }
                ?: when {
                    isExplicitShortsRoute -> 7
                    isExplicitMusicRoute -> 6
                    else -> 0
                }
            if (subjectId.isNotBlank() || detailPath.isNotBlank()) {
                return MovieBoxDeepLinkRoute.MovieDetail(
                    subjectId = subjectId,
                    detailPath = detailPath,
                    subjectType = inferredType
                )
            }
        }

        // Handle unknown / query-param-only cards (e.g. grid / collection cards without explicit type= path)
        val paramRankingId = params["rankingListId"]?.ifBlank { null }
        if (paramRankingId != null) {
            return MovieBoxDeepLinkRoute.RankAll(
                tabId = params["tabId"]?.ifBlank { null } ?: fallbackTabId,
                rankingListId = paramRankingId,
                categoryType = params["categoryType"].orEmpty(),
                title = params["title"]?.ifBlank { null } ?: fallbackTitle.ifBlank { "Rankings" }
            )
        }

        val paramCategoryType = params["categoryType"]?.ifBlank { null }
            ?: params["genreTopId"]?.ifBlank { null }
            ?: params["categoryId"]?.ifBlank { null }
            ?: params["collectionId"]?.ifBlank { null }
            ?: params["topicId"]?.ifBlank { null }
        if (paramCategoryType != null) {
            return MovieBoxDeepLinkRoute.HomeCategory(
                categoryType = paramCategoryType,
                title = params["title"]?.ifBlank { null }
                    ?: params["name"]?.ifBlank { null }
                    ?: fallbackTitle.ifBlank { "Category" }
            )
        }

        val paramStaffId = params["staffId"]?.ifBlank { null }
        if (paramStaffId != null) {
            return MovieBoxDeepLinkRoute.StaffProfile(
                staffId = paramStaffId,
                name = params["name"]?.ifBlank { null } ?: fallbackTitle
            )
        }

        val paramSubjectId = params["subjectId"]?.ifBlank { null }
        val paramDetailPath = params["detailPath"]?.ifBlank { null }
            ?: Regex("""/detail/([^/?#]+)""").find(rawDeepLink)?.groupValues?.getOrNull(1)
        if (paramSubjectId != null || !paramDetailPath.isNullOrBlank()) {
            return MovieBoxDeepLinkRoute.MovieDetail(
                subjectId = paramSubjectId.orEmpty(),
                detailPath = paramDetailPath.orEmpty(),
                subjectType = params["subjectType"]?.toIntOrNull() ?: 0
            )
        }

        // Direct fallback when no explicit deepLink route matched, using rankingListId / genreTopId
        if (fallbackRankingListId.isNotBlank()) {
            return MovieBoxDeepLinkRoute.RankAll(
                tabId = fallbackTabId,
                rankingListId = fallbackRankingListId,
                categoryType = "",
                title = fallbackTitle.ifBlank { "Rankings" }
            )
        }
        if (fallbackGenreTopId.isNotBlank()) {
            return MovieBoxDeepLinkRoute.HomeCategory(
                categoryType = fallbackGenreTopId,
                title = fallbackTitle.ifBlank { "Category" }
            )
        }

        return null
    }
}

@Immutable
data class MobileFilterChip(
    val id: String,
    val title: String,
    val deepLink: String = "",
    val categoryType: String = "",
    val imageUrl: String = ""
)

@Immutable
data class MultiTabRankingSubTab(
    val categoryId: String,
    val title: String,
    val subjects: List<MovieItem> = emptyList(),
    val isLoading: Boolean = false
)

@Immutable
data class MultiTabRankingBlock(
    val id: String,
    val title: String,
    val rankingListId: String = "",
    val deepLink: String = "",
    val tabId: String = "0",
    val tabs: List<MultiTabRankingSubTab> = emptyList()
) {
    val hasAllDestination: Boolean
        get() = deepLink.isNotBlank() || rankingListId.isNotBlank()
}

@Immutable
data class CustomCollectionItem(
    val id: String,
    val title: String,
    val imageUrl: String,
    val deepLink: String = "",
    val subject: MovieItem? = null,
    val rowCount: Int = 1,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0
)

@Immutable
data class SingleImageBannerBlock(
    val id: String,
    val title: String,
    val imageUrl: String,
    val deepLink: String = "",
    val subject: MovieItem? = null
)

@Immutable
sealed interface MobileBffBlock {
    val blockId: String

    @Immutable
    data class FilterBarBlock(
        override val blockId: String,
        val filters: List<MobileFilterChip>,
        val title: String = "Categories"
    ) : MobileBffBlock

    @Immutable
    data class MultiTabRankingUiBlock(
        override val blockId: String,
        val ranking: MultiTabRankingBlock
    ) : MobileBffBlock

    @Immutable
    data class CarouselSectionBlock(
        override val blockId: String,
        val section: CategorySection
    ) : MobileBffBlock

    @Immutable
    data class CustomGridBlock(
        override val blockId: String,
        val title: String,
        val deepLink: String,
        val rowCount: Int,
        val items: List<CustomCollectionItem>
    ) : MobileBffBlock {
        val hasViewMoreDestination: Boolean
            get() = deepLink.isNotBlank()
    }

    @Immutable
    data class PromoBannerBlock(
        override val blockId: String,
        val banner: SingleImageBannerBlock
    ) : MobileBffBlock
}

data class MobileBffOperatingPageResult(
    val banners: List<HeroBanner> = emptyList(),
    val blocks: List<MobileBffBlock> = emptyList(),
    val version: String = "",
    val hasMore: Boolean = false,
    val isSuccess: Boolean = false
)

@Immutable
data class MobileBffTabFeedState(
    val tab: MovieBoxBffTab,
    val banners: List<HeroBanner> = emptyList(),
    val blocks: List<MobileBffBlock> = emptyList(),
    val trendingItems: List<MovieItem> = emptyList(),
    val operatingPageNum: Int = 1,
    val operatingVersion: String = tab.initialVersion,
    val operatingHasMore: Boolean = tab != MovieBoxBffTab.SHORTS,
    val trendingPageNum: Int = 0,
    val trendingHasMore: Boolean = true,
    val sessionId: String = UUID.randomUUID().toString(),
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val hasFailed: Boolean = false
)

data class RankingCategoryTab(
    val name: String,
    val type: String
)

data class RankingListPageResult(
    val title: String = "",
    val categories: List<RankingCategoryTab> = emptyList(),
    val currentCategoryType: String = "",
    val subjects: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false,
    val nextPage: Int = 2,
    val isSuccess: Boolean = false
)

data class GenreTopPageResult(
    val desc: String = "",
    val items: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false,
    val isSuccess: Boolean = false
)

data class StaffProfileInfo(
    val staffId: String,
    val name: String,
    val avatarUrl: String = "",
    val description: String = "",
    val staffTypes: List<String> = emptyList(),
    val subjectNum: Int = 0
)

data class StaffSubjectListResult(
    val items: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false,
    val totalCount: Int = 0,
    val isSuccess: Boolean = false
)

enum class MovieBoxSearchTab(
    val label: String,
    val apiTabId: String
) {
    ALL("All", "All"),
    MOVIES("Movies", "Movie"),
    SERIES("Series", "TV"),
    SHORTS("Shorts", "ShortTV"),
    SPORTS("Sports", "Sports"),
    MUSIC("Music", "Music"),
    PEOPLE("People", "People"),
    EDUCATION("Education", "Education")
}

data class MobileBffSearchPageResult(
    val items: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false,
    val isSuccess: Boolean = false
)

