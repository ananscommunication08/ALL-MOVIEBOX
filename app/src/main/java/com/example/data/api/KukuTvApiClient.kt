package com.example.data.api

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.SeasonInfo
import com.example.data.model.SubjectDetailResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.GzipSource
import okio.buffer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@Immutable
data class KukuTvTab(
    val slug: String,
    val title: String,
    val isSelected: Boolean = false
)

@Immutable
data class KukuTvGenreFilter(
    val slug: String,
    val title: String,
    val uri: String,
    val imageUrl: String = ""
)

@Immutable
data class KukuTvEpisodeItem(
    val index: Int,
    val id: String = "",
    val title: String = "",
    val hlsUrl: String = "",
    val subtitleUrl: String = "",
    val durationSec: Int = 0,
    val thumbUrl: String = "",
    val seasonNo: Int = 1
)

@Immutable
data class KukuTvHomeFeed(
    val tabs: List<KukuTvTab> = emptyList(),
    val filters: List<KukuTvGenreFilter> = emptyList(),
    val heroItems: List<MovieItem> = emptyList(),
    val sections: List<CategorySection> = emptyList(),
    val gridShows: List<MovieItem> = emptyList(),
    val hasMore: Boolean = false,
    val nextPageNum: Int = 2
)

@Immutable
data class KukuTvEpisodesResult(
    val totalEpisodes: Int = 0,
    val totalPages: Int = 1,
    val episodes: List<KukuTvEpisodeItem> = emptyList()
)

@Immutable
data class KukuTvSearchLanguage(
    val id: String,
    val title: String,
    val slug: String = "",
    val isSelected: Boolean = false
)

@Immutable
data class KukuTvSearchResult(
    val items: List<MovieItem> = emptyList(),
    val languages: List<KukuTvSearchLanguage> = emptyList(),
    val selectedLanguageId: String = "",
    val hasMore: Boolean = false
)

object KukuTvApiClient {
    private const val TAG = "KukuTvApiClient"
    const val BASE_URL = "https://kukurlx.ixadrama.in"
    const val FALLBACK_BASE_URL = "https://kukufm.com"

    const val USER_AGENT = "kukufm-android-reels/6.0.6"

    @Volatile
    private var activeAuthHeader: String = ""

    @Volatile
    private var primaryHostDownUntilMs: Long = 0L
    private const val PRIMARY_HOST_COOLDOWN_MS = 2 * 60 * 1000L

    val STREAM_HEADERS: Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Accept" to "*/*"
    )

    val DEFAULT_TABS: List<KukuTvTab> = listOf(
        KukuTvTab("popular", "Popular", true),
        KukuTvTab("ai-drama", "AI Drama", false),
        KukuTvTab("originals", "Originals", false),
        KukuTvTab("k-drama", "K Drama", false),
        KukuTvTab("ranking", "Ranking", false)
    )

    val DEFAULT_LANGUAGE_CARDS: List<Pair<String, String>> = listOf(
        "Hindi" to "hindi",
        "English" to "english",
        "Telugu" to "telugu",
        "Bangla" to "bangla",
        "Tamil" to "tamil",
        "Malayalam" to "malayalam",
        "Kannada" to "kannada"
    )

    val DEFAULT_SEARCH_LANGUAGES: List<KukuTvSearchLanguage> = listOf(
        KukuTvSearchLanguage(id = "1", title = "Hindi", slug = "hindi", isSelected = true),
        KukuTvSearchLanguage(id = "2", title = "English", slug = "english", isSelected = false),
        KukuTvSearchLanguage(id = "8", title = "Tamil", slug = "tamil", isSelected = false),
        KukuTvSearchLanguage(id = "3", title = "Telugu", slug = "telugu", isSelected = false),
        KukuTvSearchLanguage(id = "13", title = "Kannada", slug = "kannada", isSelected = false),
        KukuTvSearchLanguage(id = "9", title = "Malayalam", slug = "malayalam", isSelected = false),
        KukuTvSearchLanguage(id = "5", title = "Bengali", slug = "bengali", isSelected = false),
        KukuTvSearchLanguage(id = "7", title = "Punjabi", slug = "punjabi", isSelected = false),
        KukuTvSearchLanguage(id = "23", title = "Haryanvi", slug = "haryanvi", isSelected = false)
    )

    val DEFAULT_GENRE_CARDS: List<Pair<String, String>> = listOf(
        "Action" to "action",
        "Rebirth" to "rebirth",
        "Fantasy" to "fantasy",
        "Sports" to "sports",
        "Mythology" to "mythology",
        "Supernatural" to "supernatural",
        "Drama" to "drama",
        "Billionaire" to "billionaire",
        "Period drama" to "period-drama",
        "Politics" to "politics",
        "Crime" to "crime",
        "Romance" to "romance",
        "Horror" to "horror",
        "Revenge" to "revenge",
        "Mystery" to "mystery",
        "Thriller" to "thriller",
        "Reality" to "reality"
    )

    private val cachedSuggestionTitles = CopyOnWriteArrayList<String>()
    private val episodeStreamCache = ConcurrentHashMap<String, String>()
    private val showTotalEpisodesCache = ConcurrentHashMap<String, Int>()
    private val episodePageCache = ConcurrentHashMap<String, KukuTvEpisodesResult>()
    private val episodePageMutexes = ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()
    private val hlsQualitiesCache = ConcurrentHashMap<String, List<MovieStream>>()

    /**
     * Rewrites raw KukuFM CDN URLs (which often serve 2+ MB uncompressed PNGs)
     * to lightweight WebP thumbnails (~25 KB, ~89x smaller) for fast scrolling.
     */
    internal fun optimizeImageUrl(rawUrl: String, width: Int = 360, quality: Int = 70): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val prefix = "https://images.cdn.kukufm.com/"
        if (trimmed.startsWith(prefix, ignoreCase = true)) {
            val rest = trimmed.substring(prefix.length)
            if (!rest.startsWith("http://", ignoreCase = true) && !rest.startsWith("https://", ignoreCase = true)) {
                return trimmed
            }
            return "${prefix}f:webp/w:$width/q:$quality/$rest"
        }
        val lower = trimmed.lowercase()
        val isRawKukuS3 = lower.contains("kukufm.s3.amazonaws.com") ||
            lower.contains("kukufm.s3.ap-south-1.amazonaws.com") ||
            lower.contains("s3.ap-south-1.amazonaws.com/kukufm") ||
            lower.contains("s3.amazonaws.com/kukufm")
        if (isRawKukuS3) {
            return "${prefix}f:webp/w:$width/q:$quality/$trimmed"
        }
        return trimmed
    }

    internal fun cleanSearchLanguageTitle(rawTitle: String, slug: String = ""): String {
        val beforeBullet = rawTitle.substringBefore("•").substringBefore("·").trim()
        val englishOnly = beforeBullet.takeIf { it.isNotBlank() && it.any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' } }
        return englishOnly ?: slug.replace("-", " ").trim().replaceFirstChar { it.uppercase() }.ifBlank { rawTitle.trim() }
    }

    @Volatile
    private var isHomeV3AuthRejected: Boolean = false

    @Volatile
    private var isSearchV3AuthRejected: Boolean = false

    internal fun isJwtExpired(authHeader: String): Boolean {
        val trimmed = authHeader.trim()
        if (trimmed.isBlank()) return true
        val token = trimmed.replace(Regex("^(jwt|bearer)\\s+", RegexOption.IGNORE_CASE), "").trim()
        val parts = token.split('.')
        if (parts.size != 3) return true
        return try {
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
            )
            val exp = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            if (exp <= 0L) return true
            val nowSec = System.currentTimeMillis() / 1000L
            nowSec >= (exp - 60L)
        } catch (_: Exception) {
            true
        }
    }

    fun setAuthToken(rawToken: String) {
        val trimmed = rawToken.trim()
        if (trimmed.isBlank()) return
        val formatted = if (Regex("^(jwt|bearer)\\s+", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
            trimmed
        } else {
            "jwt $trimmed"
        }
        if (!isJwtExpired(formatted)) {
            activeAuthHeader = formatted
            isHomeV3AuthRejected = false
            isSearchV3AuthRejected = false
        }
    }

    private fun hasValidAuthToken(): Boolean =
        activeAuthHeader.isNotBlank() && !isJwtExpired(activeAuthHeader)

    fun resetSessionForRefresh() {
        isHomeV3AuthRejected = false
        isSearchV3AuthRejected = false
        primaryHostDownUntilMs = 0L
        if (isJwtExpired(activeAuthHeader)) {
            activeAuthHeader = ""
        }
        homeFeedCache.keys.removeAll { it.endsWith("_1") }
    }

    private fun captureRefreshedToken(headers: okhttp3.Headers) {
        for (name in listOf("x-auth-token", "x-jwt-token", "x-access-token", "authorization")) {
            val value = headers[name]
            if (!value.isNullOrBlank()) {
                setAuthToken(value)
                return
            }
        }
    }

    private data class CachedHomeEntry(val feed: KukuTvHomeFeed, val timestampMs: Long)
    private val homeFeedCache = ConcurrentHashMap<String, CachedHomeEntry>()
    private const val HOME_CACHE_TTL_MS = 4 * 60 * 1000L

    private class GzipDecompressingInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val response = chain.proceed(chain.request())
            val encoding = response.header("Content-Encoding")
            return if (encoding != null && encoding.equals("gzip", ignoreCase = true)) {
                val body = response.body ?: return response
                val gzipSource = GzipSource(body.source())
                val strippedHeaders = response.headers.newBuilder()
                    .removeAll("Content-Encoding")
                    .removeAll("Content-Length")
                    .build()
                response.newBuilder()
                    .headers(strippedHeaders)
                    .body(gzipSource.buffer().asResponseBody(body.contentType(), -1))
                    .build()
            } else {
                response
            }
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(okhttp3.Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            })
            .connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(GzipDecompressingInterceptor())
            .retryOnConnectionFailure(true)
            .build()
    }

    private val probeHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }

    private fun buildRequest(url: String, includeAuth: Boolean = false): Request {
        val attachAuth = includeAuth && hasValidAuthToken()
        return Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "gzip")
            .header("cache-control", "no-cache")
            .header("content-type", "application/json")
            .header("client-country", "IN")
            .apply {
                if (attachAuth) {
                    header("authorization", activeAuthHeader)
                }
            }
            .header("install-source", "google_play")
            .header("lang", "english")
            .header("app-version", "60006")
            .header("package-name", "com.vlv.aravali.reels")
            .header("build-number", "6000600")
            .header("os-version", "34")
            .header("play-store-country", "IN")
            .get()
            .build()
    }

    private fun extractRelativePath(pathOrUrl: String): String? {
        val trimmed = pathOrUrl.trim()
        if (trimmed.isBlank()) return null
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        }
        return try {
            val uri = java.net.URI(trimmed)
            val host = uri.host?.lowercase().orEmpty()
            if (host == "kukurlx.ixadrama.in" || host == "kukufm.com" || host.endsWith(".kukufm.com")) {
                val query = uri.rawQuery?.let { "?$it" }.orEmpty()
                "${uri.rawPath}$query"
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private data class HostResult(val body: String?, val statusCode: Int, val networkFailed: Boolean)

    private fun getSingleHost(
        client: OkHttpClient,
        fullUrl: String,
        includeAuth: Boolean
    ): HostResult {
        return try {
            client.newCall(buildRequest(fullUrl, includeAuth = includeAuth)).execute().use { resp ->
                captureRefreshedToken(resp.headers)
                if (resp.isSuccessful) {
                    val body = resp.body?.string()?.takeIf { it.isNotBlank() }
                    HostResult(body, resp.code, false)
                } else {
                    Log.w(TAG, "GET $fullUrl HTTP ${resp.code}")
                    HostResult(null, resp.code, resp.code >= 500)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET failed $fullUrl: ${e.message}")
            HostResult(null, 0, true)
        }
    }

    private fun executeGet(pathOrUrl: String, requireAuth: Boolean = false): String? {
        val trimmed = pathOrUrl.trim()
        if (trimmed.isBlank()) return null

        val relativePath = extractRelativePath(trimmed)
        val checkPath = relativePath ?: trimmed
        val isHomeV3 = checkPath.contains("/api/v3/home/")
        val isSearchV3 = checkPath.contains("/api/v3/search/")
        val isV3 = checkPath.contains("/api/v3/")

        if (isHomeV3 && isHomeV3AuthRejected) return null
        if (isSearchV3 && isSearchV3AuthRejected) return null

        val shouldIncludeAuth = requireAuth || isV3

        if (relativePath == null) {
            return getSingleHost(httpClient, trimmed, includeAuth = shouldIncludeAuth).body
        }

        val nowMs = System.currentTimeMillis()
        val primaryInCooldown = nowMs < primaryHostDownUntilMs

        if (!primaryInCooldown) {
            val primaryRes = getSingleHost(probeHttpClient, "$BASE_URL$relativePath", includeAuth = shouldIncludeAuth)
            if (primaryRes.body != null) return primaryRes.body
            if (primaryRes.statusCode == 401 || primaryRes.statusCode == 403) {
                if (shouldIncludeAuth && hasValidAuthToken()) {
                    if (isHomeV3) isHomeV3AuthRejected = true
                    else if (isSearchV3) isSearchV3AuthRejected = true
                }
                if (isV3 && !hasValidAuthToken()) return null
            }
            if (primaryRes.networkFailed) {
                primaryHostDownUntilMs = System.currentTimeMillis() + PRIMARY_HOST_COOLDOWN_MS
            }
            if (!primaryRes.networkFailed &&
                primaryRes.statusCode != 401 &&
                primaryRes.statusCode != 403 &&
                primaryRes.statusCode != 404
            ) {
                return null
            }
        }

        if (isV3 && !hasValidAuthToken()) return null

        val fallbackRes = getSingleHost(httpClient, "$FALLBACK_BASE_URL$relativePath", includeAuth = shouldIncludeAuth)
        if (fallbackRes.statusCode == 401 || fallbackRes.statusCode == 403) {
            if (shouldIncludeAuth) {
                if (isHomeV3) isHomeV3AuthRejected = true
                else if (isSearchV3) isSearchV3AuthRejected = true
            }
            return null
        }
        return fallbackRes.body
    }

    private fun rememberTitle(title: String) {
        val t = title.trim()
        if (t.isNotBlank() && !cachedSuggestionTitles.contains(t) && cachedSuggestionTitles.size < 400) {
            cachedSuggestionTitles.add(t)
        }
    }

    fun cleanShowSlug(rawIdOrSlug: String): String {
        val trimmed = rawIdOrSlug.trim().removePrefix("kukutv_")
        val uriMatch = Regex("""kukufm/show/([^/?#]+)""").find(trimmed)
        if (uriMatch != null) return uriMatch.groupValues[1].trim('/')
        return trimmed.trim('/')
    }

    internal fun parseShowEntry(obj: JSONObject, fallbackIndex: Int = 0): MovieItem? {
        val entryType = obj.optString("view_type", "").trim()
        if (entryType.equals("feedback", ignoreCase = true)) return null

        val showObj = obj.optJSONObject("show") ?: obj
        val showType = showObj.optString("show_type", "").trim()
        if (showType.isNotBlank() && !showType.equals("reel", ignoreCase = true)) return null
        if (showObj.has("is_reel") && !showObj.optBoolean("is_reel", true)) return null

        val uri = obj.optString("uri", "").ifBlank { showObj.optString("uri", "") }.trim()
        val slugFromUri = Regex("""kukufm/show/([^/?#]+)""").find(uri)?.groupValues?.get(1).orEmpty()

        val slug = showObj.optString("slug", "").trim()
            .ifBlank { obj.optString("slug", "").trim() }
            .ifBlank { slugFromUri }
        val rawNumericId = showObj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }.orEmpty()
        val resolvedId = slug.ifBlank { rawNumericId }
        if (resolvedId.isBlank()) return null

        val title = showObj.optString("title", "").trim()
            .ifBlank { obj.optString("title", "").trim() }
            .ifBlank { slug.replace("-", " ").replaceFirstChar { it.uppercase() } }
        rememberTitle(title)

        val description = showObj.optString("description", "").trim()
        val otherImages = showObj.optJSONObject("other_images")
        val thumbData = showObj.optJSONObject("thumbnail_data")
            ?: otherImages?.optJSONObject("thumbnail_data")
        val titleImgSizes = otherImages?.optJSONObject("title_image_sizes")

        val rawPortraitUrl = listOf(
            thumbData?.optString("dvd_portrait", ""),
            otherImages?.optString("dvd_portrait", ""),
            otherImages?.optString("reel_image", ""),
            otherImages?.optString("vertical_thumbnail", ""),
            showObj.optString("image", ""),
            obj.optString("image", ""),
            thumbData?.optString("key_art", ""),
            otherImages?.optString("landscape_image", "")
        ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
        val portraitUrl = optimizeImageUrl(rawPortraitUrl, width = 360, quality = 70)

        val rawLandscapeUrl = listOf(
            thumbData?.optString("key_art", ""),
            otherImages?.optString("landscape_image", ""),
            obj.optString("image", ""),
            showObj.optString("image", ""),
            rawPortraitUrl
        ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
        val landscapeUrl = optimizeImageUrl(rawLandscapeUrl, width = 720, quality = 75)

        val rawTitleImageUrl = listOf(
            thumbData?.optString("title_image", ""),
            otherImages?.optJSONObject("thumbnail_data")?.optString("title_image", ""),
            titleImgSizes?.optString("360", ""),
            otherImages?.optString("title_image", "")
        ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
        val titleImageUrl = optimizeImageUrl(rawTitleImageUrl, width = 360, quality = 85)

        val metaObj = obj.optJSONObject("metadata")
        val showMetaObj = showObj.optJSONObject("metadata")

        val tags = mutableListOf<String>()
        val genreArr = showMetaObj?.optJSONArray("genres")
        if (genreArr != null) {
            for (i in 0 until genreArr.length()) {
                val g = genreArr.optString(i, "").trim()
                if (g.isNotBlank()) tags.add(g)
            }
        }
        val styledTropes = metaObj?.optJSONArray("styled_tropes")
        if (styledTropes != null) {
            for (i in 0 until styledTropes.length()) {
                val stObj = styledTropes.optJSONObject(i) ?: continue
                val tArr = stObj.optJSONArray("tropes") ?: continue
                for (j in 0 until tArr.length()) {
                    val t = tArr.optJSONObject(j)?.optString("text", "")?.trim().orEmpty()
                    if (t.isNotBlank() && !tags.contains(t)) tags.add(t)
                }
            }
        }
        val metaTags = metaObj?.optJSONArray("tags")
        if (metaTags != null) {
            for (i in 0 until metaTags.length()) {
                val t = metaTags.optJSONObject(i)?.optString("tag_text", "")?.trim().orEmpty()
                if (t.isNotBlank() && !tags.contains(t)) tags.add(t)
            }
        }

        val epiInfoText = metaObj?.optString("epi_info_text", "")?.trim().orEmpty()
        val parsedEpFromText = Regex("""(\d+)""").find(epiInfoText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val rawNEpisodes = if (showObj.isNull("n_episodes")) 0 else showObj.optInt("n_episodes", 0)
        val totalEpisodes = if (rawNEpisodes > 0) rawNEpisodes else parsedEpFromText
        if (totalEpisodes > 0) {
            showTotalEpisodesCache[resolvedId] = totalEpisodes
        }

        val topLabel = metaObj?.optString("top_label_text", "")?.trim()
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: showMetaObj?.optString("top_label", "")?.trim()
                ?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""

        val genreStr = tags.take(2).joinToString(" • ").ifBlank { "Short Drama" }
        val cornerText = epiInfoText.ifBlank {
            if (totalEpisodes > 0) "$totalEpisodes Eps" else topLabel
        }

        return MovieItem(
            id = resolvedId.ifBlank { "kukutv_$fallbackIndex" },
            title = title,
            description = description.ifBlank { tags.joinToString(" • ") },
            coverUrl = portraitUrl,
            backdropUrl = landscapeUrl.ifBlank { portraitUrl },
            rating = "",
            genre = genreStr,
            country = "KukuTV",
            corner = cornerText,
            duration = "",
            isShort = true,
            detailPath = resolvedId,
            directUrl = "",
            source = "kukutv",
            uploadBy = "KukuTV",
            customHeaders = STREAM_HEADERS,
            totalEpisodes = totalEpisodes,
            isSeries = true,
            isVskitServer = false,
            isStoryTvServer = false,
            isFreeReelsServer = false,
            isKukuTvServer = true,
            subjectType = 7,
            titleImageUrl = titleImageUrl
        )
    }

    internal fun parseHomepageFeed(body: String, tabSlug: String, page: Int): KukuTvHomeFeed {
        return try {
            val root = JSONObject(body)
            val navArr = root.optJSONArray("nav_bar_items")
            val tabs = mutableListOf<KukuTvTab>()
            if (navArr != null) {
                for (i in 0 until navArr.length()) {
                    val tObj = navArr.optJSONObject(i) ?: continue
                    val slug = tObj.optString("slug", "").trim()
                    val title = tObj.optString("title", "").trim()
                    if (slug.isNotBlank() && title.isNotBlank()) {
                        tabs.add(KukuTvTab(slug = slug, title = title, isSelected = tObj.optBoolean("is_selected", slug == tabSlug)))
                    }
                }
            }

            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val heroItems = mutableListOf<MovieItem>()
            val sections = mutableListOf<CategorySection>()
            val gridShows = mutableListOf<MovieItem>()
            val filters = mutableListOf<KukuTvGenreFilter>()

            for (i in 0 until itemsArr.length()) {
                val secObj = itemsArr.optJSONObject(i) ?: continue
                val viewType = secObj.optString("view_type", "").trim()
                val secTitle = secObj.optString("title", "").trim()
                val secSlug = secObj.optString("slug", "").trim().ifBlank { "kuku_sec_${page}_$i" }
                val secUri = if (secObj.isNull("uri")) "" else secObj.optString("uri", "").trim()
                val innerArr = secObj.optJSONArray("items") ?: JSONArray()

                when (viewType) {
                    "banner" -> {
                        for (j in 0 until innerArr.length()) {
                            val bObj = innerArr.optJSONObject(j) ?: continue
                            parseShowEntry(bObj, j)?.let { heroItems.add(it) }
                        }
                    }

                    "filters" -> {
                        for (j in 0 until innerArr.length()) {
                            val fWrap = innerArr.optJSONObject(j) ?: continue
                            val fObj = fWrap.optJSONObject("filter") ?: fWrap
                            val fTitle = fObj.optString("title", "").trim()
                            val fSlug = fObj.optString("slug", "").trim().ifBlank { "filter_$j" }
                            val fUri = fObj.optString("uri", "").trim().ifBlank { fWrap.optString("uri", "").trim() }
                            if (fTitle.isNotBlank() && fUri.isNotBlank()) {
                                filters.add(KukuTvGenreFilter(slug = fSlug, title = fTitle, uri = fUri))
                            }
                        }
                    }

                    "grid_genres_tray", "grid_genres" -> {
                        val genreCards = mutableListOf<MovieItem>()
                        for (j in 0 until innerArr.length()) {
                            val gWrap = innerArr.optJSONObject(j) ?: continue
                            val gObj = gWrap.optJSONObject("genre") ?: gWrap
                            val gTitle = gObj.optString("title", "").trim()
                            val gSlug = gObj.optString("slug", "").trim().ifBlank { gWrap.optString("slug", "genre_$j") }
                            val gUri = gObj.optString("uri", "").trim().ifBlank { gWrap.optString("uri", "").trim() }
                            val rawGImg = gObj.optString("image", "").trim().takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                            val gImg = optimizeImageUrl(rawGImg, width = 360, quality = 70)
                            if (gImg.isNotBlank() && gUri.isNotBlank()) {
                                genreCards.add(
                                    MovieItem(
                                        id = "kukutv_cat_${gSlug}",
                                        title = "",
                                        description = gTitle,
                                        coverUrl = gImg,
                                        backdropUrl = gImg,
                                        genre = gTitle,
                                        country = "KukuTV",
                                        detailPath = gUri,
                                        source = "kukutv_category",
                                        customHeaders = STREAM_HEADERS,
                                        coverWidth = 352,
                                        coverHeight = 122,
                                        isShort = false,
                                        isSeries = false,
                                        isKukuTvServer = true,
                                        subjectType = 0
                                    )
                                )
                            }
                        }
                        if (genreCards.isNotEmpty()) {
                            sections.add(
                                CategorySection(
                                    id = "${tabSlug}_${secSlug}_$i",
                                    title = secTitle.ifBlank { "Popular Genres" },
                                    type = "KUKUTV_GENRE_CARDS",
                                    items = genreCards,
                                    genreTopId = "",
                                    detailPath = secSlug,
                                    isVskitSection = false
                                )
                            )
                        }
                    }

                    "grid_single_show", "grid_ranking_single_show" -> {
                        for (j in 0 until innerArr.length()) {
                            val sObj = innerArr.optJSONObject(j) ?: continue
                            parseShowEntry(sObj, i * 100 + j)?.let { gridShows.add(it) }
                        }
                    }

                    else -> {
                        val shows = mutableListOf<MovieItem>()
                        for (j in 0 until innerArr.length()) {
                            val sObj = innerArr.optJSONObject(j) ?: continue
                            parseShowEntry(sObj, i * 100 + j)?.let { shows.add(it) }
                        }
                        if (shows.isNotEmpty()) {
                            if (page > 1 && secUri.isBlank()) {
                                gridShows.addAll(shows)
                            } else {
                                sections.add(
                                    CategorySection(
                                        id = "${tabSlug}_${secSlug}_$i",
                                        title = secTitle.ifBlank { "Featured Dramas" },
                                        type = "KUKUTV_SECTION",
                                        items = shows,
                                        genreTopId = secUri,
                                        detailPath = secSlug,
                                        isVskitSection = true
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val hasMore = root.optBoolean("has_more", false)
            val nextPage = root.optInt("next_page_num", page + 1)

            KukuTvHomeFeed(
                tabs = if (tabs.isNotEmpty()) tabs else DEFAULT_TABS,
                filters = filters.distinctBy { it.slug },
                heroItems = heroItems.distinctBy { it.id },
                sections = sections,
                gridShows = gridShows.distinctBy { it.id },
                hasMore = hasMore,
                nextPageNum = nextPage
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing homepage feed tab=$tabSlug page=$page", e)
            KukuTvHomeFeed(tabs = DEFAULT_TABS)
        }
    }

    private fun buildDefaultLanguageSection(tabSlug: String): CategorySection {
        val cards = DEFAULT_LANGUAGE_CARDS.map { (title, iconSlug) ->
            val imgUrl = optimizeImageUrl(
                "https://images.cdn.kukufm.com/https://kukufm.s3.ap-south-1.amazonaws.com/lang_icons/home-section/${iconSlug}_v2.webp",
                width = 360,
                quality = 70
            )
            val enc = URLEncoder.encode(title, "UTF-8")
            MovieItem(
                id = "kukutv_lang_$iconSlug",
                title = "",
                description = title,
                coverUrl = imgUrl,
                backdropUrl = imgUrl,
                genre = title,
                country = "KukuTV",
                detailPath = "/api/v3/home/category_more_shows?size=10&show_category=$enc&selected_tab=popular&item_type=language",
                source = "kukutv_category",
                customHeaders = STREAM_HEADERS,
                coverWidth = 352,
                coverHeight = 122,
                isShort = false,
                isSeries = false,
                isKukuTvServer = true,
                subjectType = 0
            )
        }
        return CategorySection(
            id = "${tabSlug}_browse_by_language",
            title = "Browse by Language",
            type = "KUKUTV_GENRE_CARDS",
            items = cards,
            genreTopId = "",
            detailPath = "ml_popular_language_3_9",
            isVskitSection = false
        )
    }

    private fun buildDefaultGenreSection(tabSlug: String): CategorySection {
        val cards = DEFAULT_GENRE_CARDS.map { (title, iconSlug) ->
            val imgUrl = optimizeImageUrl(
                "https://images.cdn.kukufm.com/https://kukufm.s3.ap-south-1.amazonaws.com/genre_icons/${iconSlug}-col.webp",
                width = 360,
                quality = 70
            )
            val enc = URLEncoder.encode(title, "UTF-8")
            MovieItem(
                id = "kukutv_cat_$iconSlug",
                title = "",
                description = title,
                coverUrl = imgUrl,
                backdropUrl = imgUrl,
                genre = title,
                country = "KukuTV",
                detailPath = "/api/v3/home/category_more_shows?size=10&show_category=$enc&selected_tab=popular&item_type=genre",
                source = "kukutv_category",
                customHeaders = STREAM_HEADERS,
                coverWidth = 352,
                coverHeight = 122,
                isShort = false,
                isSeries = false,
                isKukuTvServer = true,
                subjectType = 0
            )
        }
        return CategorySection(
            id = "${tabSlug}_popular_genres",
            title = "Popular Genres",
            type = "KUKUTV_GENRE_CARDS",
            items = cards,
            genreTopId = "",
            detailPath = "popular_genres",
            isVskitSection = false
        )
    }

    internal fun extractSearchQueryFromUri(uriOrPath: String): String {
        val catMatch = Regex("""[?&]show_category=([^&]+)""").find(uriOrPath)
        if (catMatch != null) {
            return try {
                java.net.URLDecoder.decode(catMatch.groupValues[1], "UTF-8")
                    .replace("_", " ")
                    .trim()
                    .ifBlank { "drama" }
            } catch (_: Exception) {
                catMatch.groupValues[1].replace("+", " ").replace("_", " ").trim()
            }
        }
        val qMatch = Regex("""[?&]q=([^&]+)""").find(uriOrPath)
        if (qMatch != null) {
            return try {
                java.net.URLDecoder.decode(qMatch.groupValues[1], "UTF-8").trim().ifBlank { "drama" }
            } catch (_: Exception) {
                qMatch.groupValues[1].replace("+", " ").trim()
            }
        }
        val lower = uriOrPath.lowercase()
        return when {
            lower.contains("top_10") || lower.contains("most_searched") -> "love"
            lower.contains("new_on_kuku") || lower.contains("new_releases") -> "drama"
            lower.contains("most_watched") -> "revenge"
            lower.contains("trending") -> "billionaire"
            lower.contains("top_shows") -> "thriller"
            else -> "drama"
        }
    }

    private suspend fun fetchPublicReelsQuery(query: String, page: Int = 1): List<MovieItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().ifBlank { "drama" }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val body = executeGet("/api/v2.2/search/?q=$encoded&page=$page", requireAuth = false)
            ?: return@withContext emptyList()
        parseShowListPage(body).first
    }

    private suspend fun fetchPublicHomepageFeed(tabSlug: String, page: Int): KukuTvHomeFeed = coroutineScope {
        val rankingFilters = listOf(
            KukuTvGenreFilter("trending", "Trending", "/api/v2.2/search/?q=love"),
            KukuTvGenreFilter("most_searched", "Most Searched", "/api/v2.2/search/?q=billionaire"),
            KukuTvGenreFilter("most_watched", "Most Watched", "/api/v2.2/search/?q=revenge"),
            KukuTvGenreFilter("new_releases", "New Releases", "/api/v2.2/search/?q=thriller")
        )

        if (page > 1) {
            val pageQuery = when (tabSlug) {
                "ai-drama" -> "fantasy"
                "originals" -> "hindi"
                "k-drama" -> "romance"
                "ranking" -> "thriller"
                else -> "drama"
            }
            val gridShows = fetchPublicReelsQuery(pageQuery, page = page)
            return@coroutineScope KukuTvHomeFeed(
                tabs = DEFAULT_TABS,
                filters = if (tabSlug == "ranking") rankingFilters else emptyList(),
                gridShows = gridShows,
                hasMore = gridShows.size >= 10,
                nextPageNum = page + 1
            )
        }

        when (tabSlug) {
            "ai-drama" -> {
                val hotDeferred = async { fetchPublicReelsQuery("ai", page = 1) }
                val gridDeferred = async { fetchPublicReelsQuery("fantasy", page = 1) }
                val hot = hotDeferred.await()
                val grid = gridDeferred.await()
                val sections = if (hot.isNotEmpty()) {
                    listOf(
                        CategorySection(
                            id = "ai_drama_hottest",
                            title = "Hottest AI Dramas",
                            type = "KUKUTV_SECTION",
                            items = hot,
                            genreTopId = "/api/v2.2/search/?q=ai",
                            detailPath = "ai_drama_hottest",
                            isVskitSection = true
                        )
                    )
                } else emptyList()
                KukuTvHomeFeed(
                    tabs = DEFAULT_TABS,
                    sections = sections,
                    gridShows = grid.ifEmpty { hot },
                    hasMore = grid.size >= 10,
                    nextPageNum = 2
                )
            }
            "originals" -> {
                val origDeferred = async { fetchPublicReelsQuery("original", page = 1) }
                val gridDeferred = async { fetchPublicReelsQuery("hindi", page = 1) }
                val orig = origDeferred.await()
                val grid = gridDeferred.await()
                val sections = if (orig.isNotEmpty()) {
                    listOf(
                        CategorySection(
                            id = "originals_featured",
                            title = "KukuTV Originals",
                            type = "KUKUTV_SECTION",
                            items = orig,
                            genreTopId = "/api/v2.2/search/?q=original",
                            detailPath = "originals_featured",
                            isVskitSection = true
                        )
                    )
                } else emptyList()
                KukuTvHomeFeed(
                    tabs = DEFAULT_TABS,
                    sections = sections,
                    gridShows = grid.ifEmpty { orig },
                    hasMore = grid.size >= 10,
                    nextPageNum = 2
                )
            }
            "k-drama" -> {
                val kDeferred = async { fetchPublicReelsQuery("k drama", page = 1) }
                val romDeferred = async { fetchPublicReelsQuery("romance", page = 1) }
                val kList = kDeferred.await()
                val rom = romDeferred.await()
                val sections = if (kList.isNotEmpty()) {
                    listOf(
                        CategorySection(
                            id = "kdrama_hottest",
                            title = "Hottest K-Dramas",
                            type = "KUKUTV_SECTION",
                            items = kList,
                            genreTopId = "/api/v2.2/search/?q=k+drama",
                            detailPath = "kdrama_hottest",
                            isVskitSection = true
                        )
                    )
                } else emptyList()
                KukuTvHomeFeed(
                    tabs = DEFAULT_TABS,
                    sections = sections,
                    gridShows = rom.ifEmpty { kList },
                    hasMore = rom.size >= 10,
                    nextPageNum = 2
                )
            }
            "ranking" -> {
                val top = fetchPublicReelsQuery("love", page = 1)
                KukuTvHomeFeed(
                    tabs = DEFAULT_TABS,
                    filters = rankingFilters,
                    gridShows = top,
                    hasMore = top.size >= 10,
                    nextPageNum = 2
                )
            }
            else -> {
                val loveDef = async { fetchPublicReelsQuery("love", page = 1) }
                val picksDef = async { fetchPublicReelsQuery("billionaire", page = 1) }
                val newDef = async { fetchPublicReelsQuery("revenge", page = 1) }
                val gridDef = async { fetchPublicReelsQuery("drama", page = 1) }

                val love = loveDef.await()
                val picks = picksDef.await()
                val newly = newDef.await()
                val grid = gridDef.await()

                val hero = love.take(10)
                val sections = buildList {
                    if (picks.isNotEmpty()) {
                        add(
                            CategorySection(
                                id = "popular_top_picks",
                                title = "Top Picks For You",
                                type = "KUKUTV_SECTION",
                                items = picks,
                                genreTopId = "/api/v2.2/search/?q=billionaire",
                                detailPath = "top_picks",
                                isVskitSection = true
                            )
                        )
                    }
                    add(buildDefaultLanguageSection(tabSlug))
                    if (love.size > 4) {
                        add(
                            CategorySection(
                                id = "popular_top_10",
                                title = "Top 10 in India",
                                type = "KUKUTV_SECTION",
                                items = love.drop(2).take(12),
                                genreTopId = "/api/v2.2/search/?q=love",
                                detailPath = "top_10_in_india",
                                isVskitSection = true
                            )
                        )
                    }
                    if (newly.isNotEmpty()) {
                        add(
                            CategorySection(
                                id = "popular_new_on_kuku",
                                title = "New on Kuku",
                                type = "KUKUTV_SECTION",
                                items = newly,
                                genreTopId = "/api/v2.2/search/?q=revenge",
                                detailPath = "new_on_kuku",
                                isVskitSection = true
                            )
                        )
                    }
                    add(buildDefaultGenreSection(tabSlug))
                }
                KukuTvHomeFeed(
                    tabs = DEFAULT_TABS,
                    heroItems = hero,
                    sections = sections,
                    gridShows = grid.ifEmpty { love },
                    hasMore = grid.size >= 10 || love.size >= 10,
                    nextPageNum = 2
                )
            }
        }
    }

    suspend fun fetchHomepageFeed(
        tabSlug: String = "popular",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): KukuTvHomeFeed = withContext(Dispatchers.IO) {
        val cleanTab = tabSlug.ifBlank { "popular" }
        val cacheKey = "${cleanTab}_$page"
        if (forceRefresh) {
            resetSessionForRefresh()
        } else if (page == 1) {
            val cached = homeFeedCache[cacheKey]
            if (cached != null &&
                (System.currentTimeMillis() - cached.timestampMs) < HOME_CACHE_TTL_MS &&
                (cached.feed.heroItems.isNotEmpty() || cached.feed.sections.isNotEmpty() || cached.feed.gridShows.isNotEmpty())
            ) {
                return@withContext cached.feed
            }
        }

        val v3Path = "/api/v3/home/all/?page=$page&selected_tab=${URLEncoder.encode(cleanTab, "UTF-8")}"
        val v3Body = executeGet(v3Path, requireAuth = true)
        val feed = if (v3Body != null) {
            val parsed = parseHomepageFeed(v3Body, cleanTab, page)
            if (parsed.heroItems.isNotEmpty() || parsed.sections.isNotEmpty() || parsed.gridShows.isNotEmpty()) {
                parsed
            } else {
                fetchPublicHomepageFeed(cleanTab, page)
            }
        } else {
            fetchPublicHomepageFeed(cleanTab, page)
        }

        if (page == 1 && (feed.heroItems.isNotEmpty() || feed.sections.isNotEmpty() || feed.gridShows.isNotEmpty())) {
            homeFeedCache[cacheKey] = CachedHomeEntry(feed, System.currentTimeMillis())
        }
        feed
    }

    internal fun parseShowListPage(body: String): Pair<List<MovieItem>, Boolean> {
        return try {
            val root = JSONObject(body)
            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val out = mutableListOf<MovieItem>()
            for (i in 0 until itemsArr.length()) {
                val itemObj = itemsArr.optJSONObject(i) ?: continue
                val innerArr = itemObj.optJSONArray("items")
                if (innerArr != null && innerArr.length() > 0) {
                    for (j in 0 until innerArr.length()) {
                        val sObj = innerArr.optJSONObject(j) ?: continue
                        parseShowEntry(sObj, i * 100 + j)?.let { out.add(it) }
                    }
                } else {
                    parseShowEntry(itemObj, i)?.let { out.add(it) }
                }
            }
            val distinct = out.distinctBy { it.id }
            val hasMore = if (root.has("has_more")) {
                root.optBoolean("has_more", false)
            } else {
                distinct.size >= 10
            }
            Pair(distinct, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing show list page", e)
            Pair(emptyList(), false)
        }
    }

    suspend fun fetchMoreShows(
        uriOrPath: String,
        page: Int = 1
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val raw = uriOrPath.trim()
        if (raw.isBlank()) return@withContext Pair(emptyList(), false)
        val withoutPage = raw.replace(Regex("""([?&])page=\d+&?""")) { match ->
            if (match.value.startsWith("?")) "?" else "&"
        }.trimEnd('&', '?')
        val sep = if (withoutPage.contains("?")) "&" else "?"
        val pagedUri = "$withoutPage${sep}page=$page"

        val body = executeGet(pagedUri, requireAuth = pagedUri.contains("/api/v3/"))
        if (body != null) {
            val parsed = parseShowListPage(body)
            if (parsed.first.isNotEmpty() || !pagedUri.contains("/api/v3/")) {
                return@withContext parsed
            }
        }

        // Seamless no-auth fallback using /api/v2.2/search/ with extracted category/collection query
        val fallbackQuery = extractSearchQueryFromUri(raw)
        val encoded = URLEncoder.encode(fallbackQuery, "UTF-8")
        val fallbackBody = executeGet("/api/v2.2/search/?q=$encoded&page=$page", requireAuth = false)
            ?: return@withContext Pair(emptyList(), false)
        parseShowListPage(fallbackBody)
    }

    internal fun parseShowDetail(body: String): SubjectDetailResult? {
        return try {
            val root = JSONObject(body)
            val showObj = root.optJSONObject("show") ?: root
            val slug = showObj.optString("slug", "").trim()
            val numericId = showObj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }.orEmpty()
            val resolvedSlug = slug.ifBlank { numericId }
            if (resolvedSlug.isBlank()) return null

            val title = showObj.optString("title", "").trim()
                .ifBlank { resolvedSlug.replace("-", " ").replaceFirstChar { it.uppercase() } }
            val description = showObj.optString("description", "").trim()

            val otherImages = showObj.optJSONObject("other_images")
            val thumbData = showObj.optJSONObject("thumbnail_data")
                ?: otherImages?.optJSONObject("thumbnail_data")
            val rawPortraitUrl = listOf(
                thumbData?.optString("dvd_portrait", ""),
                otherImages?.optString("dvd_portrait", ""),
                otherImages?.optString("reel_image", ""),
                otherImages?.optString("vertical_thumbnail", ""),
                showObj.optString("image", "")
            ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
            val portraitUrl = optimizeImageUrl(rawPortraitUrl, width = 540, quality = 75)
            val rawLandscapeUrl = listOf(
                thumbData?.optString("key_art", ""),
                otherImages?.optString("landscape_image", ""),
                showObj.optString("image", ""),
                rawPortraitUrl
            ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
            val landscapeUrl = optimizeImageUrl(rawLandscapeUrl, width = 720, quality = 75)

            val nEpisodes = showObj.optInt("n_episodes", 0)
                .takeIf { it > 0 }
                ?: showObj.optInt("total_episodes", 0)
            if (nEpisodes > 0) {
                showTotalEpisodesCache[resolvedSlug] = nEpisodes
                if (numericId.isNotBlank()) showTotalEpisodesCache[numericId] = nEpisodes
            }

            val previewHls = showObj.optString("banner_preview_url", "").trim()
                .takeIf { it.isNotBlank() && it != "null" && it.contains(".m3u8", ignoreCase = true) }
                .orEmpty()
            if (previewHls.isNotBlank()) {
                episodeStreamCache.putIfAbsent("${resolvedSlug}_1", previewHls)
                if (numericId.isNotBlank()) {
                    episodeStreamCache.putIfAbsent("${numericId}_1", previewHls)
                }
            }

            val metaData = showObj.optJSONObject("meta_data")
            val genres = mutableListOf<String>()
            val gArr = metaData?.optJSONArray("genres")
            if (gArr != null) {
                for (i in 0 until gArr.length()) {
                    val g = gArr.optString(i, "").trim()
                    if (g.isNotBlank()) genres.add(g)
                }
            }
            val lang = showObj.optString("language_label", "").trim()
                .ifBlank { showObj.optString("language", "").trim().replaceFirstChar { it.uppercase() } }
            val cornerText = if (nEpisodes > 0) "$nEpisodes Eps" else ""

            SubjectDetailResult(
                subjectId = numericId.ifBlank { resolvedSlug },
                subjectType = 7,
                title = title,
                description = description,
                coverUrl = portraitUrl,
                backdropUrl = landscapeUrl,
                releaseDate = showObj.optString("published_on", "").take(10),
                genre = genres.take(3).joinToString(" • ").ifBlank { "Short Drama" },
                country = lang.ifBlank { "KukuTV" },
                rating = "",
                durationFormatted = "",
                corner = cornerText,
                isSeries = true,
                totalEpisodes = nEpisodes,
                seasons = listOf(
                    SeasonInfo(
                        seasonNumber = 1,
                        maxEp = nEpisodes.coerceAtLeast(1)
                    )
                ),
                cast = emptyList(),
                detailPath = resolvedSlug,
                source = "kukutv",
                uploadBy = "KukuTV",
                dubs = emptyList()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing KukuTV show detail", e)
            null
        }
    }

    suspend fun fetchShowDetail(showSlugOrId: String): SubjectDetailResult? = withContext(Dispatchers.IO) {
        val cleanId = cleanShowSlug(showSlugOrId)
        if (cleanId.isBlank()) return@withContext null
        val encoded = URLEncoder.encode(cleanId, "UTF-8")
        val path = "/api/v1.2/channels/$encoded/details/?play_store_country_code=IN&is_store_visited=false&lang=english&is_coin_based_monetization=false"
        val body = executeGet(path) ?: return@withContext null
        parseShowDetail(body)
    }

    internal fun parseEpisodesResponse(showSlug: String, body: String): KukuTvEpisodesResult {
        return try {
            val root = JSONObject(body)
            val showObj = root.optJSONObject("show")
            val nEpisodes = root.optInt("n_episodes", 0).takeIf { it > 0 }
                ?: showObj?.optInt("n_episodes", 0)
                ?: 0
            val nPages = root.optInt("n_pages", 1).coerceAtLeast(1)
            val epArr = root.optJSONArray("episodes") ?: JSONArray()
            val list = mutableListOf<KukuTvEpisodeItem>()

            for (i in 0 until epArr.length()) {
                val epObj = epArr.optJSONObject(i) ?: continue
                val epId = epObj.opt("id")?.toString()?.takeIf { it != "null" }.orEmpty()
                val index = epObj.optInt("index", i + 1).coerceAtLeast(1)
                val title = epObj.optString("title", "").trim().ifBlank { "Episode $index" }
                val durationSec = epObj.optInt("duration_s", 0)
                val seasonNo = epObj.optInt("season_no", 1).coerceAtLeast(1)
                val thumbUrl = epObj.optString("video_thumbnail", "")
                    .ifBlank { epObj.optString("image", "") }
                    .ifBlank { epObj.optString("original_image", "") }
                    .trim()

                val contentObj = epObj.optJSONObject("content")
                val hlsUrl = listOf(
                    contentObj?.optString("hls_url", ""),
                    contentObj?.optString("video_hls_url", ""),
                    contentObj?.optString("url", "")
                ).firstOrNull { !it.isNullOrBlank() && it != "null" }.orEmpty().trim()
                val subtitleUrl = contentObj?.optString("subtitle_url", "")?.takeIf { it != "null" }.orEmpty().trim()

                if (hlsUrl.isNotBlank()) {
                    episodeStreamCache["${cleanShowSlug(showSlug)}_$index"] = hlsUrl
                }

                list.add(
                    KukuTvEpisodeItem(
                        index = index,
                        id = epId,
                        title = title,
                        hlsUrl = hlsUrl,
                        subtitleUrl = subtitleUrl,
                        durationSec = durationSec,
                        thumbUrl = thumbUrl,
                        seasonNo = seasonNo
                    )
                )
            }

            val finalTotal = maxOf(nEpisodes, list.maxOfOrNull { it.index } ?: 0)
            if (finalTotal > 0) {
                showTotalEpisodesCache[cleanShowSlug(showSlug)] = finalTotal
            }
            KukuTvEpisodesResult(
                totalEpisodes = finalTotal,
                totalPages = nPages,
                episodes = list.sortedBy { it.index }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing episodes for $showSlug", e)
            KukuTvEpisodesResult()
        }
    }

    suspend fun fetchEpisodesPage(showSlugOrId: String, page: Int = 1): KukuTvEpisodesResult = withContext(Dispatchers.IO) {
        val slug = cleanShowSlug(showSlugOrId)
        if (slug.isBlank()) return@withContext KukuTvEpisodesResult()
        val cacheKey = "${slug}_p$page"
        episodePageCache[cacheKey]?.let { if (it.episodes.isNotEmpty()) return@withContext it }

        val mutex = episodePageMutexes.getOrPut(cacheKey) { kotlinx.coroutines.sync.Mutex() }
        mutex.lock()
        try {
            episodePageCache[cacheKey]?.let { if (it.episodes.isNotEmpty()) return@withContext it }
            val encodedSlug = URLEncoder.encode(slug, "UTF-8")
            val body = executeGet("/api/v2.3/channels/$encodedSlug/episodes/?page=$page")
                ?: return@withContext KukuTvEpisodesResult()
            val parsed = parseEpisodesResponse(slug, body)
            if (parsed.episodes.isNotEmpty()) {
                episodePageCache[cacheKey] = parsed
            }
            parsed
        } finally {
            mutex.unlock()
        }
    }

    suspend fun prefetchEpisodePage(showSlugOrId: String, episodeIndex: Int = 1) {
        val targetPage = ((episodeIndex - 1).coerceAtLeast(0) / 10) + 1
        fetchEpisodesPage(showSlugOrId, page = targetPage)
    }

    /**
     * Fetches page 1 immediately and prefetches pages 2..maxInitialPages concurrently so shows
     * start playing instantaneously even when a drama has 1000+ episodes.
     */
    suspend fun fetchEpisodes(
        showSlugOrId: String,
        maxInitialPages: Int = 3
    ): KukuTvEpisodesResult = withContext(Dispatchers.IO) {
        val slug = cleanShowSlug(showSlugOrId)
        if (slug.isBlank()) return@withContext KukuTvEpisodesResult()

        val firstPage = fetchEpisodesPage(slug, page = 1)
        if (firstPage.episodes.isEmpty()) return@withContext firstPage

        val totalPagesToLoad = firstPage.totalPages.coerceAtMost(maxInitialPages)
        if (totalPagesToLoad <= 1) return@withContext firstPage

        val extraPages = coroutineScope {
            (2..totalPagesToLoad).map { p ->
                async { fetchEpisodesPage(slug, page = p) }
            }.awaitAll()
        }
        val combined = (firstPage.episodes + extraPages.flatMap { it.episodes })
            .distinctBy { it.index }
            .sortedBy { it.index }

        firstPage.copy(episodes = combined)
    }

    /**
     * Resolves a stream URL for any episode index (including high episode numbers > 50 by computing page).
     */
    suspend fun fetchEpisodeStream(
        showSlugOrId: String,
        episodeIndex: Int,
        forceRefresh: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        val slug = cleanShowSlug(showSlugOrId)
        if (slug.isBlank()) return@withContext null
        val cacheKey = "${slug}_$episodeIndex"
        if (!forceRefresh) {
            episodeStreamCache[cacheKey]?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        }

        val pageSize = 10
        val estimatedPage = ((episodeIndex - 1).coerceAtLeast(0) / pageSize) + 1
        val pageRes = fetchEpisodesPage(slug, page = estimatedPage)
        val match = pageRes.episodes.find { it.index == episodeIndex && it.hlsUrl.isNotBlank() }
        if (match != null) {
            episodeStreamCache[cacheKey] = match.hlsUrl
            return@withContext match.hlsUrl
        }

        if (estimatedPage > 1) {
            val prevRes = fetchEpisodesPage(slug, page = estimatedPage - 1)
            val prevMatch = prevRes.episodes.find { it.index == episodeIndex && it.hlsUrl.isNotBlank() }
            if (prevMatch != null) {
                episodeStreamCache[cacheKey] = prevMatch.hlsUrl
                return@withContext prevMatch.hlsUrl
            }
        }
        null
    }

    suspend fun fetchHlsStreamQualities(masterUrl: String): List<MovieStream> = withContext(Dispatchers.IO) {
        if (!masterUrl.contains(".m3u8", ignoreCase = true)) return@withContext emptyList()
        hlsQualitiesCache[masterUrl]?.let { if (it.isNotEmpty()) return@withContext it }
        try {
            val body = httpClient.newCall(
                Request.Builder()
                    .url(masterUrl)
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
            ).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                resp.body?.string() ?: return@withContext emptyList()
            }
            if (!body.contains("#EXT-X-STREAM-INF")) return@withContext emptyList()

            val baseDir = masterUrl.substringBeforeLast("/") + "/"
            val streams = mutableListOf<MovieStream>()
            var currentRes = ""
            var currentBandwidth = 0L

            for (line in body.lines()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("#EXT-X-STREAM-INF:")) {
                    val resMatch = Regex("""RESOLUTION=(\d+)[xX](\d+)""").find(trimmed)
                    currentRes = if (resMatch != null) {
                        "${resMatch.groupValues[1]} × ${resMatch.groupValues[2]}"
                    } else {
                        ""
                    }
                    val bwMatch = Regex("""BANDWIDTH=(\d+)""").find(trimmed)
                    currentBandwidth = bwMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                } else if (trimmed.isNotBlank() && !trimmed.startsWith("#")) {
                    if (currentRes.isNotBlank()) {
                        val fullUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                            trimmed
                        } else {
                            baseDir + trimmed.removePrefix("/")
                        }
                        streams.add(
                            MovieStream(
                                id = "kukutv_hls_${currentRes.replace(" ", "")}",
                                resolution = currentRes,
                                format = "HLS",
                                url = fullUrl,
                                size = currentBandwidth
                            )
                        )
                    }
                    currentRes = ""
                    currentBandwidth = 0L
                }
            }

            val sorted = streams.sortedByDescending { stream ->
                val parts = stream.resolution.split("×").mapNotNull { it.trim().toIntOrNull() }
                parts.minOrNull() ?: parts.maxOrNull() ?: 0
            }
            if (sorted.isNotEmpty()) {
                hlsQualitiesCache[masterUrl] = sorted
            }
            sorted
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse HLS qualities for $masterUrl", e)
            emptyList()
        }
    }

    internal fun parseSearchResponse(body: String, requestedLanguageId: String = ""): KukuTvSearchResult {
        return try {
            val root = JSONObject(body)
            val langArr = root.optJSONArray("languages") ?: JSONArray()
            val languages = mutableListOf<KukuTvSearchLanguage>()
            var serverSelectedId = ""
            for (i in 0 until langArr.length()) {
                val lObj = langArr.optJSONObject(i) ?: continue
                val id = lObj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }.orEmpty()
                val rawTitle = lObj.optString("title", "").trim()
                val slug = lObj.optString("slug", "").trim()
                val title = cleanSearchLanguageTitle(rawTitle, slug)
                val isSelected = lObj.optBoolean("is_selected", false)
                if (id.isNotBlank() && title.isNotBlank()) {
                    if (isSelected && serverSelectedId.isBlank()) {
                        serverSelectedId = id
                    }
                    languages.add(
                        KukuTvSearchLanguage(
                            id = id,
                            title = title,
                            slug = slug,
                            isSelected = isSelected
                        )
                    )
                }
            }

            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val list = mutableListOf<MovieItem>()
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                parseShowEntry(obj, i)?.let { list.add(it) }
            }
            val distinct = list.distinctBy { it.id }
            val hasMore = if (root.has("has_more")) {
                root.optBoolean("has_more", false)
            } else {
                distinct.size >= 20
            }
            val resolvedSelectedId = requestedLanguageId.ifBlank { serverSelectedId }
            KukuTvSearchResult(
                items = distinct,
                languages = languages,
                selectedLanguageId = resolvedSelectedId,
                hasMore = hasMore
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing KukuTV search response", e)
            KukuTvSearchResult()
        }
    }

    suspend fun searchShowsWithLanguages(
        query: String,
        languageId: String = "",
        page: Int = 1
    ): KukuTvSearchResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext KukuTvSearchResult()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        // KukuTV /api/v3/search/ treats omitted language_ids as ALL languages (mixed/duplicate results)
        // even when it marks Hindi (id=1) as selected. Always pass an explicit language_ids value.
        val effectiveLangId = languageId.ifBlank { "1" }
        val langParam = "&language_ids=${URLEncoder.encode(effectiveLangId, "UTF-8")}"
        val pageParam = if (page > 1) "&page=$page" else ""
        val v3Url = "/api/v3/search/?q=$encoded$langParam&is_kid_profile=false&click_analytics=true&lang=english&user_set=6&has_premium=false$pageParam"
        val v3Body = executeGet(v3Url, requireAuth = true)
        if (v3Body != null) {
            return@withContext parseSearchResponse(v3Body, requestedLanguageId = effectiveLangId)
        }
        val v22Body = executeGet("/api/v2.2/search/?q=$encoded$langParam&page=$page", requireAuth = false)
            ?: return@withContext KukuTvSearchResult()
        val parsed = parseSearchResponse(v22Body, requestedLanguageId = effectiveLangId)
        if (parsed.languages.isEmpty()) {
            parsed.copy(languages = DEFAULT_SEARCH_LANGUAGES, selectedLanguageId = effectiveLangId)
        } else {
            parsed
        }
    }

    suspend fun searchShows(query: String, page: Int = 1): List<MovieItem> {
        return searchShowsWithLanguages(query = query, languageId = "1", page = page).items
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val lower = trimmed.lowercase()
        val out = mutableListOf<String>()

        for (title in cachedSuggestionTitles) {
            if (title.lowercase().contains(lower) && !out.contains(title)) {
                out.add(title)
                if (out.size >= 10) return@withContext out
            }
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val sugBody = executeGet("/api/v1/search/suggestions/?q=$encoded", requireAuth = false)
        if (sugBody != null) {
            try {
                val sugArr = JSONObject(sugBody).optJSONArray("suggestions") ?: JSONArray()
                for (i in 0 until sugArr.length()) {
                    val t = sugArr.optString(i, "").trim()
                    if (t.isNotBlank() && !out.contains(t)) {
                        out.add(t)
                        if (out.size >= 10) return@withContext out
                    }
                }
            } catch (_: Exception) {}
        }

        val remote = searchShows(trimmed, page = 1)
        for (item in remote) {
            val t = item.title.trim()
            if (t.isNotBlank() && !out.contains(t)) {
                out.add(t)
                if (out.size >= 10) break
            }
        }
        out
    }
}
