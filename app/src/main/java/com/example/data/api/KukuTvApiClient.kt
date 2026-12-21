package com.example.data.api

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class KukuTvTab(
    val slug: String,
    val title: String,
    val uri: String = ""
)

@Immutable
data class KukuTvGenreFilter(
    val slug: String,
    val title: String,
    val uri: String = "",
    val imageUrl: String = "",
    val colorHex: Long = 0xFFFF6B35L
)

@Immutable
data class KukuTvSearchLanguage(
    val id: String,
    val title: String,
    val slug: String,
    val isSelected: Boolean = false,
    val colorHex: Long = 0xFFFF6B35L
)

@Immutable
data class KukuTvEpisodeItem(
    val index: Int,
    val id: String = "",
    val title: String = "",
    val hlsUrl: String = "",
    val thumb: String = "",
    val durationSec: Int = 0,
    val subtitlesUrl: String = ""
)

@Immutable
data class KukuTvEpisodesResult(
    val episodes: List<KukuTvEpisodeItem> = emptyList(),
    val totalEpisodes: Int = 0,
    val hasMore: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1
)

@Immutable
data class KukuTvSearchResult(
    val items: List<MovieItem> = emptyList(),
    val languages: List<KukuTvSearchLanguage> = emptyList(),
    val selectedLanguageId: String = "",
    val hasMore: Boolean = false
)

@Immutable
data class KukuTvHomeFeed(
    val tabs: List<KukuTvTab> = emptyList(),
    val filters: List<KukuTvGenreFilter> = emptyList(),
    val heroItems: List<MovieItem> = emptyList(),
    val sections: List<CategorySection> = emptyList(),
    val gridShows: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false
)

object KukuTvApiClient {
    private const val TAG = "KukuTvApiClient"
    const val BASE_URL = "https://kukurlx.ixadrama.in"
    const val USER_AGENT = "kukufm-android-reels/6.0.6"
    const val PACKAGE_NAME = "com.vlv.aravali.reels"
    const val RLX_TAG = "RLX_SK"

    private val AUTH_TOKENS = listOf(
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjkwOTk3NTkyODM3MjU2NTIwMDAsImV4cCI6MTgwNDIzNzIyNywiaWF0IjoxNzk2NDYwOTI3fQ.qzJxuNkASVwl1iBesAP33XGgsrPc5HWrRc-Xbj_SLFI",
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs",
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjY2MjE1MzIxNTUwMDcwOTI5ODQsImV4cCI6MTc5ODc4MTQzMCwiaWF0IjoxNzkxMDA1MTMwfQ.6BQxSttGKMYAS06mbEnDP-YuiShZN8rMqPogwbQFebY",
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEzNzc5NDUxNDIxODgwNDAwNDgsImF0cCI6MywiZXh0IjoiMTc4OTkwNTk2NyIsImV4cCI6MTc5NzY4MTk2NywiaWF0IjoxNzg5OTA1NjY3fQ.nu-oeO3EcNKS1WUqxDeH2MKM7-v9-l1EPTvSmlQNiio",
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjc5MTY5NjY1MDE2OTIyMDQ4NDgsImF0cCI6MywiZXh0IjoiMTc4OTAxNDE4OSIsImV4cCI6MTc5Njc5MDE4OSwiaWF0IjoxNzg5MDEzODg5fQ.9-OmrTY-your3sdzcSvH-YjFc-WgmhJL7YmtiaDY42k",
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjY2MjE1MzIxNTUwMDcwOTI5ODQsImV4cCI6MTc5MjA4NTQyNywiaWF0IjoxNzg0MzA5MTI3fQ.tnk6Dd4Zf0AGywV95jtSEblaRusY7Hm2XY9btBpmGBg"
    )

    private val activeTokenIndex = AtomicInteger(0)

    val DEFAULT_TABS = listOf(
        KukuTvTab(slug = "popular", title = "Popular"),
        KukuTvTab(slug = "love", title = "Romance"),
        KukuTvTab(slug = "billionaire", title = "Billionaire"),
        KukuTvTab(slug = "revenge", title = "Revenge"),
        KukuTvTab(slug = "k-drama", title = "K-Drama"),
        KukuTvTab(slug = "thriller", title = "Thriller")
    )

    val LANGUAGE_PALETTE = listOf(
        0xFFFF6B35L, // Hindi
        0xFF3B82F6L, // English
        0xFFE11D48L, // Tamil
        0xFF0EA5E9L, // Telugu
        0xFF10B981L, // Bengali
        0xFF8B5CF6L, // Marathi
        0xFFF59E0BL, // Malayalam
        0xFFEC4899L, // Kannada
        0xFF14B8A6L, // Gujarati
        0xFF6366F1L  // Punjabi
    )

    fun languageColorFor(keyOrSlug: String, index: Int = 0): Long {
        val lower = keyOrSlug.trim().lowercase()
        return when {
            lower.contains("hindi") || lower == "1" -> 0xFFFF6B35L
            lower.contains("english") || lower == "2" -> 0xFF3B82F6L
            lower.contains("tamil") || lower == "8" -> 0xFFE11D48L
            lower.contains("telugu") || lower == "3" -> 0xFF0EA5E9L
            lower.contains("bengali") || lower.contains("bangla") || lower == "5" -> 0xFF10B981L
            lower.contains("marathi") || lower == "4" -> 0xFF8B5CF6L
            lower.contains("malayalam") || lower == "7" -> 0xFFF59E0BL
            lower.contains("kannada") || lower == "6" -> 0xFFEC4899L
            lower.contains("gujarati") || lower == "9" -> 0xFF14B8A6L
            lower.contains("punjabi") || lower == "10" -> 0xFF6366F1L
            else -> LANGUAGE_PALETTE[kotlin.math.abs(index) % LANGUAGE_PALETTE.size]
        }
    }

    val DEFAULT_SEARCH_LANGUAGES = listOf(
        KukuTvSearchLanguage(id = "1", title = "Hindi", slug = "hindi", isSelected = true, colorHex = 0xFFFF6B35L),
        KukuTvSearchLanguage(id = "2", title = "English", slug = "english", colorHex = 0xFF3B82F6L),
        KukuTvSearchLanguage(id = "8", title = "Tamil", slug = "tamil", colorHex = 0xFFE11D48L),
        KukuTvSearchLanguage(id = "3", title = "Telugu", slug = "telugu", colorHex = 0xFF0EA5E9L),
        KukuTvSearchLanguage(id = "5", title = "Bengali", slug = "bengali", colorHex = 0xFF10B981L),
        KukuTvSearchLanguage(id = "4", title = "Marathi", slug = "marathi", colorHex = 0xFF8B5CF6L),
        KukuTvSearchLanguage(id = "7", title = "Malayalam", slug = "malayalam", colorHex = 0xFFF59E0BL),
        KukuTvSearchLanguage(id = "6", title = "Kannada", slug = "kannada", colorHex = 0xFFEC4899L)
    )

    val DEFAULT_GENRE_CARDS = listOf(
        KukuTvGenreFilter(slug = "love", title = "Romance", uri = "kukutv_query:love", colorHex = 0xFFE11D48L),
        KukuTvGenreFilter(slug = "billionaire", title = "Billionaire", uri = "kukutv_query:billionaire", colorHex = 0xFFF59E0BL),
        KukuTvGenreFilter(slug = "revenge", title = "Revenge", uri = "kukutv_query:revenge", colorHex = 0xFF7C3AEDL),
        KukuTvGenreFilter(slug = "k-drama", title = "K-Drama", uri = "kukutv_query:k drama", colorHex = 0xFFEC4899L),
        KukuTvGenreFilter(slug = "thriller", title = "Thriller", uri = "kukutv_query:thriller", colorHex = 0xFF0EA5E9L),
        KukuTvGenreFilter(slug = "marriage", title = "Marriage", uri = "kukutv_query:marriage", colorHex = 0xFF10B981L),
        KukuTvGenreFilter(slug = "mafia", title = "Mafia", uri = "kukutv_query:mafia", colorHex = 0xFF6366F1L),
        KukuTvGenreFilter(slug = "horror", title = "Horror", uri = "kukutv_query:horror", colorHex = 0xFF14B8A6L)
    )

    private data class CachedHomeEntry(val feed: KukuTvHomeFeed, val timestampMs: Long)
    private val homeCache = ConcurrentHashMap<String, CachedHomeEntry>()
    private const val HOME_CACHE_TTL_MS = 4 * 60 * 1000L

    private val episodeListCache = ConcurrentHashMap<String, List<KukuTvEpisodeItem>>()
    private val showDetailCache = ConcurrentHashMap<String, MovieItem>()
    private val hlsQualitiesCache = ConcurrentHashMap<String, List<MovieStream>>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(okhttp3.Dispatcher().apply {
                maxRequests = 16
                maxRequestsPerHost = 6
            })
            .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun defaultStreamHeaders(): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "package-name" to PACKAGE_NAME,
        "x-rlx-tag" to RLX_TAG,
        "Authorization" to AUTH_TOKENS[activeTokenIndex.get() % AUTH_TOKENS.size],
        "Accept" to "*/*"
    )

    fun imageHeadersForUrl(url: String): Map<String, String> {
        val lower = url.trim().lowercase()
        if (lower.contains("kukufm") || lower.contains("kukurlx") || lower.contains("ixadrama")) {
            return mapOf(
                "User-Agent" to USER_AGENT,
                "package-name" to PACKAGE_NAME,
                "x-rlx-tag" to RLX_TAG,
                "Referer" to "https://kukufm.com/"
            )
        }
        return emptyMap()
    }

    fun fallbackRawImageUrl(url: String): String {
        val clean = url.trim()
        if (clean.contains("images.cdn.kukufm.com")) {
            return clean
                .replace("https://images.cdn.kukufm.com/", "https://kukufm.s3.amazonaws.com/")
                .replace("http://images.cdn.kukufm.com/", "https://kukufm.s3.amazonaws.com/")
                .substringBefore("?")
        }
        return clean
    }

    private fun extractSlug(rawIdOrPath: String): String {
        var clean = rawIdOrPath.trim()
        if (clean.startsWith("kukutv_")) {
            clean = clean.removePrefix("kukutv_")
        }
        if (clean.startsWith("http")) {
            val idx = clean.indexOf("/channels/")
            if (idx >= 0) {
                clean = clean.substring(idx + "/channels/".length)
            }
        }
        return clean.trim('/').substringBefore('/').substringBefore('?')
    }

    private fun normalizeImageUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.equals("null", true)) return ""
        if (clean.startsWith("//")) return "https:$clean"
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        if (clean.startsWith("/")) return "$BASE_URL$clean"
        return clean
    }

    private suspend fun httpGet(
        pathOrUrl: String,
        includeAuth: Boolean = true,
        retryOn429: Boolean = true
    ): String? = withContext(Dispatchers.IO) {
        val fullUrl = if (pathOrUrl.startsWith("http")) pathOrUrl else "$BASE_URL$pathOrUrl"
        val attempts = if (includeAuth) minOf(3, AUTH_TOKENS.size) else 1
        var delayMs = 350L

        for (i in 0 until attempts) {
            val tokenIdx = (activeTokenIndex.get() + i) % AUTH_TOKENS.size
            val reqBuilder = Request.Builder()
                .url(fullUrl)
                .header("User-Agent", USER_AGENT)
                .header("package-name", PACKAGE_NAME)
                .header("x-rlx-tag", RLX_TAG)
                .header("Accept", "application/json, text/plain, */*")
            if (includeAuth) {
                reqBuilder.header("Authorization", AUTH_TOKENS[tokenIdx])
            }
            try {
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val code = resp.code
                    if (code in 200..299) {
                        if (includeAuth && i > 0) activeTokenIndex.set(tokenIdx)
                        return@withContext resp.body?.string()
                    }
                    if (code == 429 && retryOn429) {
                        delay(delayMs)
                        delayMs *= 2
                    } else if (code == 401 && includeAuth && i < attempts - 1) {
                        // Rotate token
                    } else if (code == 404) {
                        return@withContext null
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "GET failed for $fullUrl: ${e.message}")
                if (i == attempts - 1) return@withContext null
            }
        }
        null
    }

    private fun parseShowEntry(obj: JSONObject): MovieItem? {
        val slug = obj.optString("slug").trim()
        val idRaw = obj.optString("id").trim()
        val effectiveSlug = slug.ifBlank { idRaw }
        val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
        if (effectiveSlug.isBlank() || title.isBlank()) return null

        val imageCandidates = listOf(
            obj.optString("image"),
            obj.optString("poster_image"),
            obj.optString("cover_image"),
            obj.optString("thumbnail"),
            obj.optString("banner_image")
        ).map(::normalizeImageUrl).filter { it.isNotBlank() }

        val cover = imageCandidates.firstOrNull().orEmpty()
        val backdrop = normalizeImageUrl(obj.optString("banner_image")).ifBlank { cover }
        val titleImage = normalizeImageUrl(obj.optString("title_image"))

        val desc = obj.optString("description")
            .ifBlank { obj.optString("short_description") }
            .ifBlank { obj.optString("synopsis") }
            .trim()

        val epCount = obj.optInt("n_episodes", 0)
            .takeIf { it > 0 } ?: obj.optInt("total_episodes", 0)

        val genreStr = parseNameField(obj.opt("genre"))
            .ifBlank { parseNameField(obj.opt("content_type")) }
            .ifBlank { parseNameField(obj.opt("category")) }

        val langStr = parseNameField(obj.opt("language"))
        val ratingStr = obj.optString("avg_rating").ifBlank { obj.optString("rating") }.takeIf {
            it.isNotBlank() && it != "null" && it != "0" && it != "0.0"
        }.orEmpty()

        val cleanId = if (effectiveSlug.startsWith("kukutv_")) effectiveSlug else "kukutv_$effectiveSlug"
        return MovieItem(
            id = cleanId,
            title = title,
            description = desc,
            coverUrl = cover,
            backdropUrl = backdrop,
            rating = ratingStr,
            genre = genreStr.ifBlank { "Short Drama" },
            language = langStr,
            detailPath = effectiveSlug,
            source = "kukutv",
            isShort = true,
            isSeries = true,
            isKukuTvServer = true,
            subjectType = 7,
            totalEpisodes = epCount,
            titleImageUrl = titleImage,
            customHeaders = imageHeadersForUrl(cover)
        )
    }

    private fun parseNameField(raw: Any?): String = when (raw) {
        is String -> raw.trim().takeUnless { it.equals("null", true) }.orEmpty()
        is JSONObject -> raw.optString("title")
            .ifBlank { raw.optString("name") }
            .ifBlank { raw.optString("slug") }
            .trim()
        else -> ""
    }

    suspend fun fetchHomepageFeed(
        tabSlug: String = "popular",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): KukuTvHomeFeed = withContext(Dispatchers.IO) {
        val cleanTab = tabSlug.trim().ifBlank { "popular" }
        val cacheKey = "$cleanTab#$page"
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh) {
            homeCache[cacheKey]?.let { cached ->
                if (nowMs - cached.timestampMs < HOME_CACHE_TTL_MS) {
                    return@withContext cached.feed
                }
            }
        }

        // Primary attempt: v3 home endpoint
        if (cleanTab == "popular") {
            val v3Body = httpGet("/api/v3/home/all/?page=$page", retryOn429 = false)
            if (!v3Body.isNullOrBlank()) {
                val parsed = parseV3HomeResponse(v3Body, page)
                if (parsed.heroItems.isNotEmpty() || parsed.sections.isNotEmpty() || parsed.gridShows.isNotEmpty()) {
                    homeCache[cacheKey] = CachedHomeEntry(parsed, nowMs)
                    return@withContext parsed
                }
            }
        }

        // Reliable fallback built from live KukuTV public search endpoints
        val fallback = fetchPublicHomepageFeed(cleanTab, page)
        if (fallback.heroItems.isNotEmpty() || fallback.sections.isNotEmpty() || fallback.gridShows.isNotEmpty()) {
            homeCache[cacheKey] = CachedHomeEntry(fallback, nowMs)
        }
        fallback
    }

    private fun parseV3HomeResponse(body: String, page: Int): KukuTvHomeFeed {
        return try {
            val json = JSONObject(body)
            val itemsArr = json.optJSONArray("items") ?: JSONArray()
            val hero = mutableListOf<MovieItem>()
            val sections = mutableListOf<CategorySection>()
            val grid = mutableListOf<MovieItem>()

            for (i in 0 until itemsArr.length()) {
                val entry = itemsArr.optJSONObject(i) ?: continue
                val nested = entry.optJSONArray("items") ?: entry.optJSONArray("shows")
                if (nested != null && nested.length() > 0) {
                    val secTitle = entry.optString("title").ifBlank { entry.optString("label", "Dramas") }.trim()
                    val secShows = mutableListOf<MovieItem>()
                    for (j in 0 until nested.length()) {
                        nested.optJSONObject(j)?.let { parseShowEntry(it) }?.let { secShows.add(it) }
                    }
                    if (secShows.isNotEmpty()) {
                        sections.add(
                            CategorySection(
                                id = "kukutv_sec_${page}_$i",
                                title = secTitle,
                                type = "KUKUTV_SECTION",
                                items = secShows,
                                genreTopId = entry.optString("uri").ifBlank { entry.optString("more_uri") },
                                isVskitSection = true
                            )
                        )
                        if (hero.isEmpty()) hero.addAll(secShows.take(6))
                    }
                } else {
                    parseShowEntry(entry)?.let { grid.add(it) }
                }
            }

            val hasMore = json.optBoolean("has_more", false) || grid.size >= 10 || sections.isNotEmpty()
            KukuTvHomeFeed(
                tabs = DEFAULT_TABS,
                filters = DEFAULT_GENRE_CARDS,
                heroItems = hero.ifEmpty { grid.take(6) },
                sections = buildList {
                    if (page == 1) add(buildGenreCardsSection())
                    addAll(sections)
                },
                gridShows = grid,
                hasMore = hasMore
            )
        } catch (_: Exception) {
            KukuTvHomeFeed()
        }
    }

    private fun buildGenreCardsSection(): CategorySection {
        val cards = DEFAULT_GENRE_CARDS.map { g ->
            MovieItem(
                id = "kukutv_cat_${g.slug}",
                title = g.title,
                genre = g.title,
                description = g.title,
                detailPath = g.uri,
                source = "kukutv_category",
                isKukuTvServer = true,
                isShort = true,
                subjectType = 7,
                coverWidth = (g.colorHex and 0xFFFFFFFFL).toInt()
            )
        }
        return CategorySection(
            id = "kukutv_genre_cards",
            title = "Browse Genres",
            type = "KUKUTV_GENRE_CARDS",
            items = cards,
            isVskitSection = true
        )
    }

    private suspend fun fetchPublicHomepageFeed(tabSlug: String, page: Int): KukuTvHomeFeed = coroutineScope {
        val queryForTab = when (tabSlug.lowercase()) {
            "love", "romance" -> "love"
            "billionaire", "ceo" -> "billionaire"
            "revenge" -> "revenge"
            "k-drama", "kdrama" -> "k drama"
            "thriller" -> "thriller"
            "popular" -> "love"
            else -> tabSlug.replace("-", " ").trim().ifBlank { "love" }
        }

        if (page > 1 || tabSlug.lowercase() != "popular") {
            val shows = fetchPublicQuery(queryForTab, page = page)
            val seen = HashSet<String>()
            val unique = shows.filter { seen.add(it.id) }
            val hero = if (page == 1) unique.take(6) else emptyList()
            val rest = if (page == 1 && unique.size > 6) unique else unique
            val label = DEFAULT_TABS.firstOrNull { it.slug == tabSlug }?.title ?: tabSlug.replaceFirstChar { it.uppercase() }
            return@coroutineScope KukuTvHomeFeed(
                tabs = DEFAULT_TABS,
                filters = DEFAULT_GENRE_CARDS,
                heroItems = hero,
                sections = if (page == 1 && unique.isNotEmpty()) {
                    listOf(
                        CategorySection(
                            id = "kukutv_tab_$tabSlug",
                            title = "Top $label Dramas",
                            type = "KUKUTV_SECTION",
                            items = unique.take(18),
                            genreTopId = "kukutv_query:$queryForTab",
                            isVskitSection = true
                        )
                    )
                } else {
                    emptyList()
                },
                gridShows = rest,
                hasMore = shows.size >= 10
            )
        }

        // Popular homepage: gentle pairs of 2 to avoid HTTP 429 bursts
        val loveDef = async { fetchPublicQuery("love", page = 1) }
        val billDef = async { fetchPublicQuery("billionaire", page = 1) }
        val loveList = loveDef.await()
        val billList = billDef.await()

        val revDef = async { fetchPublicQuery("revenge", page = 1) }
        val kdDef = async { fetchPublicQuery("k drama", page = 1) }
        val revList = revDef.await()
        val kdList = kdDef.await()

        val sections = mutableListOf<CategorySection>()
        if (loveList.isNotEmpty()) {
            sections.add(
                CategorySection(
                    id = "kukutv_sec_love",
                    title = "Trending Romance",
                    type = "KUKUTV_SECTION",
                    items = loveList.take(18),
                    genreTopId = "kukutv_query:love",
                    isVskitSection = true
                )
            )
        }
        sections.add(buildGenreCardsSection())
        if (billList.isNotEmpty()) {
            sections.add(
                CategorySection(
                    id = "kukutv_sec_billionaire",
                    title = "Billionaire & CEO Hits",
                    type = "KUKUTV_SECTION",
                    items = billList.take(18),
                    genreTopId = "kukutv_query:billionaire",
                    isVskitSection = true
                )
            )
        }
        if (revList.isNotEmpty()) {
            sections.add(
                CategorySection(
                    id = "kukutv_sec_revenge",
                    title = "Revenge & Suspense",
                    type = "KUKUTV_SECTION",
                    items = revList.take(18),
                    genreTopId = "kukutv_query:revenge",
                    isVskitSection = true
                )
            )
        }
        if (kdList.isNotEmpty()) {
            sections.add(
                CategorySection(
                    id = "kukutv_sec_kdrama",
                    title = "Popular K-Dramas",
                    type = "KUKUTV_SECTION",
                    items = kdList.take(18),
                    genreTopId = "kukutv_query:k drama",
                    isVskitSection = true
                )
            )
        }

        val seen = HashSet<String>()
        val pool = (loveList + billList + revList + kdList).filter { seen.add(it.id) }
        KukuTvHomeFeed(
            tabs = DEFAULT_TABS,
            filters = DEFAULT_GENRE_CARDS,
            heroItems = pool.take(7),
            sections = sections,
            gridShows = pool,
            hasMore = true
        )
    }

    suspend fun fetchCategoryShows(
        uriOrQuery: String,
        page: Int = 1
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val clean = uriOrQuery.trim()
        val query = when {
            clean.startsWith("kukutv_query:") -> clean.removePrefix("kukutv_query:").trim()
            clean.isNotBlank() && !clean.startsWith("/") && !clean.startsWith("http") -> clean
            else -> "love"
        }
        val items = fetchPublicQuery(query, page = page)
        items to (items.size >= 10)
    }

    private suspend fun fetchPublicQuery(query: String, page: Int = 1): List<MovieItem> {
        val encoded = URLEncoder.encode(query.trim().ifBlank { "love" }, "UTF-8")
        // Try v3 search first, then v2.2 search
        val body = httpGet("/api/v3/search/?q=$encoded&page=$page")
            ?: httpGet("/api/v2.2/search/?q=$encoded&page=$page")
            ?: return emptyList()
        return parseSearchItems(body)
    }

    private fun parseSearchItems(body: String): List<MovieItem> {
        return try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("items")
                ?: json.optJSONArray("results")
                ?: json.optJSONObject("data")?.optJSONArray("items")
                ?: return emptyList()
            val out = mutableListOf<MovieItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nested = obj.optJSONArray("items")
                if (nested != null && nested.length() > 0 && !obj.has("slug")) {
                    for (j in 0 until nested.length()) {
                        nested.optJSONObject(j)?.let(::parseShowEntry)?.let(out::add)
                    }
                } else {
                    val showObj = obj.optJSONObject("channel") ?: obj
                    parseShowEntry(showObj)?.let(out::add)
                }
            }
            out.distinctBy { it.id }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchShows(
        query: String,
        languageId: String = "",
        page: Int = 1
    ): KukuTvSearchResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        val encoded = URLEncoder.encode(q.ifBlank { "love" }, "UTF-8")
        val langParam = if (languageId.isNotBlank()) "&language_id=${URLEncoder.encode(languageId, "UTF-8")}" else ""
        val body = httpGet("/api/v3/search/?q=$encoded&page=$page$langParam")
            ?: httpGet("/api/v2.2/search/?q=$encoded&page=$page$langParam")
        if (body.isNullOrBlank()) {
            return@withContext KukuTvSearchResult(
                languages = DEFAULT_SEARCH_LANGUAGES,
                selectedLanguageId = languageId
            )
        }
        val items = parseSearchItems(body)
        val parsedLanguages = mutableListOf<KukuTvSearchLanguage>()
        try {
            val json = JSONObject(body)
            val langArr = json.optJSONArray("languages")
            if (langArr != null) {
                for (i in 0 until langArr.length()) {
                    val lObj = langArr.optJSONObject(i) ?: continue
                    val lid = lObj.optString("id").trim()
                    val lTitle = lObj.optString("title").ifBlank { lObj.optString("name") }.trim()
                    val lSlug = lObj.optString("slug").ifBlank { lTitle.lowercase() }.trim()
                    if (lid.isBlank() || lTitle.isBlank()) continue
                    parsedLanguages.add(
                        KukuTvSearchLanguage(
                            id = lid,
                            title = lTitle,
                            slug = lSlug,
                            isSelected = (languageId.isNotBlank() && lid == languageId) || lObj.optBoolean("is_selected", false),
                            colorHex = languageColorFor(lSlug.ifBlank { lid }, i)
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        val finalLangs = if (parsedLanguages.isNotEmpty()) parsedLanguages else DEFAULT_SEARCH_LANGUAGES.mapIndexed { idx, l ->
            l.copy(
                isSelected = if (languageId.isNotBlank()) l.id == languageId else idx == 0,
                colorHex = languageColorFor(l.slug.ifBlank { l.id }, idx)
            )
        }
        KukuTvSearchResult(
            items = items,
            languages = finalLangs,
            selectedLanguageId = languageId,
            hasMore = items.size >= 10
        )
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val body = httpGet("/api/v1/search/suggestions/?q=$encoded", retryOn429 = false) ?: return@withContext emptyList()
        try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("suggestions") ?: json.optJSONArray("items") ?: JSONArray()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val s = when (item) {
                    is String -> item.trim()
                    is JSONObject -> item.optString("title").ifBlank { item.optString("text") }.trim()
                    else -> ""
                }
                if (s.isNotBlank()) out.add(s)
            }
            out.distinct().take(10)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchShowDetail(idOrSlug: String): MovieItem? = withContext(Dispatchers.IO) {
        val slug = extractSlug(idOrSlug)
        if (slug.isBlank()) return@withContext null
        showDetailCache[slug]?.let { return@withContext it }

        val body = httpGet("/api/v1.2/channels/$slug/") ?: return@withContext null
        try {
            val json = JSONObject(body)
            val channelObj = json.optJSONObject("channel") ?: json
            parseShowEntry(channelObj)?.also { showDetailCache[slug] = it }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchEpisodesPage(
        idOrSlug: String,
        page: Int = 1
    ): KukuTvEpisodesResult = withContext(Dispatchers.IO) {
        val slug = extractSlug(idOrSlug)
        if (slug.isBlank()) return@withContext KukuTvEpisodesResult()

        val body = httpGet("/api/v2.3/channels/$slug/episodes/?page=$page")
            ?: httpGet("/api/v2/channels/$slug/episodes/?page=$page")
            ?: return@withContext KukuTvEpisodesResult()

        try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("episodes") ?: json.optJSONArray("items") ?: JSONArray()
            val parsed = mutableListOf<KukuTvEpisodeItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val content = obj.optJSONObject("content")
                val epIndex = obj.optInt("index", 0)
                    .takeIf { it > 0 } ?: obj.optInt("episode_number", (page - 1) * 10 + i + 1)
                val hls = content?.optString("hls_url")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: content?.optString("video_hls_url")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: obj.optString("hls_url").takeIf { it.isNotBlank() && it != "null" }
                    ?: obj.optString("video_hls_url").takeIf { it.isNotBlank() && it != "null" }
                    ?: content?.optString("url")?.takeIf { it.isNotBlank() && it != "null" }
                    .orEmpty()
                val thumb = normalizeImageUrl(obj.optString("image").ifBlank { obj.optString("thumbnail") })
                val subUrl = content?.optString("subtitle_url")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                val dur = content?.optInt("duration_in_sec", 0)
                    ?.takeIf { it > 0 } ?: obj.optInt("duration_in_sec", 0)
                parsed.add(
                    KukuTvEpisodeItem(
                        index = epIndex,
                        id = obj.optString("id").trim().ifBlank { "$slug#$epIndex" },
                        title = obj.optString("title").trim().ifBlank { "Episode $epIndex" },
                        hlsUrl = normalizeImageUrl(hls),
                        thumb = thumb,
                        durationSec = dur,
                        subtitlesUrl = normalizeImageUrl(subUrl)
                    )
                )
            }
            val totalEps = json.optInt("n_episodes", 0).takeIf { it > 0 }
                ?: json.optInt("total_episodes", 0)
            val totalPages = json.optInt("total_pages", 0).takeIf { it > 0 } ?: 1
            val hasMore = json.optBoolean("has_more", false) ||
                json.optString("next").let { it.isNotBlank() && it != "null" } ||
                page < totalPages

            KukuTvEpisodesResult(
                episodes = parsed,
                totalEpisodes = maxOf(totalEps, parsed.size),
                hasMore = hasMore,
                page = page,
                totalPages = totalPages
            )
        } catch (_: Exception) {
            KukuTvEpisodesResult()
        }
    }

    suspend fun fetchEpisodes(idOrSlug: String, forceRefresh: Boolean = false): List<KukuTvEpisodeItem> =
        withContext(Dispatchers.IO) {
            val slug = extractSlug(idOrSlug)
            if (slug.isBlank()) return@withContext emptyList()
            if (!forceRefresh) {
                episodeListCache[slug]?.let { return@withContext it }
            }

            val all = mutableListOf<KukuTvEpisodeItem>()
            var page = 1
            var maxPages = 15
            while (page <= maxPages) {
                val res = fetchEpisodesPage(slug, page)
                if (res.episodes.isEmpty()) break
                all.addAll(res.episodes)
                if (res.totalPages > 1) {
                    maxPages = minOf(res.totalPages, 25)
                }
                if (!res.hasMore) break
                page++
            }
            val unique = all.distinctBy { it.index }.sortedBy { it.index }
            if (unique.isNotEmpty()) {
                episodeListCache[slug] = unique
            }
            unique
        }

    suspend fun fetchEpisodeStream(
        idOrSlug: String,
        episodeIndex: Int,
        knownHlsUrl: String = ""
    ): String? = withContext(Dispatchers.IO) {
        if (knownHlsUrl.isNotBlank()) return@withContext knownHlsUrl
        val slug = extractSlug(idOrSlug)
        if (slug.isBlank()) return@withContext null

        val cached = episodeListCache[slug]?.firstOrNull { it.index == episodeIndex }?.hlsUrl
        if (!cached.isNullOrBlank()) return@withContext cached

        val targetPage = ((episodeIndex - 1).coerceAtLeast(0) / 10) + 1
        val pageRes = fetchEpisodesPage(slug, targetPage)
        pageRes.episodes.firstOrNull { it.index == episodeIndex && it.hlsUrl.isNotBlank() }?.let {
            return@withContext it.hlsUrl
        }
        val fullList = fetchEpisodes(slug)
        fullList.firstOrNull { it.index == episodeIndex && it.hlsUrl.isNotBlank() }?.hlsUrl
    }

    /**
     * Parses HLS master playlist into sorted quality options (highest first).
     * Never injects an "Auto" option.
     */
    suspend fun fetchHlsStreamQualities(masterUrl: String): List<MovieStream> = withContext(Dispatchers.IO) {
        val cleanUrl = masterUrl.trim()
        if (cleanUrl.isBlank()) return@withContext emptyList()
        hlsQualitiesCache[cleanUrl]?.let { return@withContext it }

        val variants = mutableListOf<Pair<Int, MovieStream>>()
        try {
            val body = httpGet(cleanUrl, includeAuth = true, retryOn429 = false)
            if (!body.isNullOrBlank() && body.contains("#EXTM3U")) {
                val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val baseUri = java.net.URI(cleanUrl)
                var i = 0
                while (i < lines.size) {
                    val line = lines[i]
                    if (line.startsWith("#EXT-X-STREAM-INF:")) {
                        val resMatch = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line)
                        val bwMatch = Regex("""BANDWIDTH=(\d+)""").find(line)
                        val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                        val shortSide = if (w > 0 && h > 0) minOf(w, h) else maxOf(w, h)
                        val bw = bwMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        val nextUrlLine = lines.getOrNull(i + 1).orEmpty()
                        if (nextUrlLine.isNotBlank() && !nextUrlLine.startsWith("#")) {
                            val resolvedUrl = try {
                                if (nextUrlLine.startsWith("http")) nextUrlLine else baseUri.resolve(nextUrlLine).toString()
                            } catch (_: Exception) {
                                nextUrlLine
                            }
                            val label = if (shortSide > 0) "${shortSide}p" else if (bw > 0) "${bw / 1000}kbps" else "HD"
                            variants.add(
                                (if (shortSide > 0) shortSide else bw / 1000) to MovieStream(
                                    id = "kukutv_${label}_$bw",
                                    resolution = label,
                                    format = "HLS",
                                    url = resolvedUrl
                                )
                            )
                        }
                    }
                    i++
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "HLS parse failed for $cleanUrl: ${e.message}")
        }

        val sorted = variants
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.resolution }

        val finalList = if (sorted.isNotEmpty()) {
            sorted
        } else {
            listOf(
                MovieStream(
                    id = "kukutv_hd",
                    resolution = "720p",
                    format = "HLS",
                    url = cleanUrl
                )
            )
        }
        hlsQualitiesCache[cleanUrl] = finalList
        finalList
    }
}
