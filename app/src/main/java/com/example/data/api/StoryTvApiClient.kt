package com.example.data.api

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@Immutable
data class StoryTvLanguage(
    val langId: Int,
    val title: String,
    val thumbnailUrl: String = "",
    val isPreSelected: Boolean = false
)

@Immutable
data class StoryTvEpisodeItem(
    val index: Int,
    val contentId: String = "",
    val title: String = "",
    val url: String = "",
    val thumb: String = "",
    val subTxt: String = ""
)

@Immutable
data class StoryTvStructSection(
    val id: String,
    val lyt: String,
    val text: String = "",
    val actionText: String = "",
    val btnOver: String = ""
)

@Immutable
sealed class StoryTvMixedEntry {
    @Immutable
    data class SingleShow(val movie: MovieItem) : StoryTvMixedEntry()
    @Immutable
    data class CollectionRow(
        val id: String,
        val title: String,
        val items: List<MovieItem>
    ) : StoryTvMixedEntry()
}

@Immutable
data class StoryTvHomeFeed(
    val heroItems: List<MovieItem> = emptyList(),
    val sections: List<CategorySection> = emptyList(),
    val trendingSectionId: String = "133",
    val trendingEntries: List<StoryTvMixedEntry> = emptyList(),
    val trendingHasMore: Boolean = false,
    val isFallbackExplore: Boolean = false
)

object StoryTvApiClient {
    private const val TAG = "StoryTvApiClient"
    const val PRIMARY_BASE_URL = "https://storytv.ixadrama.in"
    const val FALLBACK_BASE_URL = "https://elitemods-tv.onrender.com"

    private const val AUTH_TOKEN =
        "Bearer eyJhbGciOiJIUzI1NiJ9.eyJjcmVhdGVkRGF0ZSI6IkZyaSBKdW4gMTIgMDc6MDQ6MTAgVVRDIDIwMjYiLCJzZXNzaW9uSWQiOiIxNTI0MDExNDMiLCJkZXZpY2VJZCI6IjI4MDhkNDliN2UwOGI3MTYiLCJzdWIiOiIxMTYwMDQ2NDciLCJleHAiOjE3ODE1MDcwNTB9._GKqF_5WtYkgAIJVhkt3L27t9fvgLkFtfgaOLSPsrOA"
    private const val APP_VERSION = "60"
    private const val OS_NAME = "Android 14 (API 34)"
    private const val DEVICE_ID = "2808d49b7e08b716"
    private const val PLATFORM = "0"
    private const val NETWORK_TYPE = "WIFI"
    private const val X_RLX_TAG = "RLX_SK"
    private const val USER_AGENT = "ktor-client"

    private val HOST_URLS = listOf(PRIMARY_BASE_URL, FALLBACK_BASE_URL)

    @Volatile
    var activeLanguageId: Int = 2 // Default Hindi

    // Thread-safe in-memory cache for episode stream URLs: key = "${showId}_${episodeIndex}"
    private val episodeStreamCache = ConcurrentHashMap<String, String>()
    private val zeroBasedByShow = ConcurrentHashMap<String, Boolean>()
    private val initializedLangs = ConcurrentHashMap<Int, Boolean>()
    private val cachedSuggestionTitles = CopyOnWriteArrayList<String>()

    private data class CachedHomeEntry(val feed: StoryTvHomeFeed, val timestampMs: Long)
    private val homeFeedCache = ConcurrentHashMap<Int, CachedHomeEntry>()
    private const val HOME_CACHE_TTL_MS = 4 * 60 * 1000L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            })
            .connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun buildRequest(
        url: String,
        method: String = "GET",
        body: okhttp3.RequestBody? = null,
        deviceId: String = DEVICE_ID
    ): Request {
        val ts = (System.currentTimeMillis() / 1000).toString()
        val builder = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "application/json")
            .addHeader("appversion", APP_VERSION)
            .addHeader("platform", PLATFORM)
            .addHeader("deviceid", deviceId)
            .addHeader("os", OS_NAME)
            .addHeader("ts", ts)
            .addHeader("network_type", NETWORK_TYPE)
            .addHeader("x-rlx-tag", X_RLX_TAG)
            .addHeader("authorization", AUTH_TOKEN)
            .addHeader("content-type", "application/json")

        if (method == "POST") {
            builder.post(body ?: "".toRequestBody("application/json".toMediaType()))
        } else {
            builder.get()
        }
        return builder.build()
    }

    private fun cleanShowId(showId: String): String {
        return showId.filter { it.isDigit() }.ifBlank { showId.trim() }
    }

    private fun rememberTitle(title: String) {
        val t = title.trim()
        if (t.isNotBlank() && !cachedSuggestionTitles.contains(t) && cachedSuggestionTitles.size < 400) {
            cachedSuggestionTitles.add(t)
        }
    }

    private fun executeGet(path: String, baseUrl: String, deviceId: String = DEVICE_ID): String? {
        return try {
            val response = httpClient.newCall(buildRequest("$baseUrl$path", deviceId = deviceId)).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "GET $baseUrl$path HTTP ${resp.code}")
                    return null
                }
                resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET failed $baseUrl$path: ${e.message}")
            null
        }
    }

    internal fun parseShowObject(obj: JSONObject, fallbackIndex: Int = 0): MovieItem? {
        val id = obj.optString("id", "").trim()
        val title = obj.optString("title", "").trim()
        if (id.isBlank() && title.isBlank()) return null
        rememberTitle(title)

        val imageUrl = obj.optString("imageUrl", "").trim()
        val metaObj = obj.optJSONObject("metadata")
        val genre = metaObj?.optString("genre", "")?.trim() ?: ""
        val tagsList = mutableListOf<String>()
        val tagsArr = metaObj?.optJSONArray("tags")
        if (tagsArr != null) {
            for (k in 0 until tagsArr.length()) {
                val t = tagsArr.optString(k, "").trim()
                if (t.isNotBlank()) tagsList.add(t)
            }
        }

        val watchInfo = obj.optJSONObject("watchInfo")
        val watchTotalEps = watchInfo?.optString("totalEpisodes", "")?.trim()?.toIntOrNull()
            ?: watchInfo?.optInt("totalEpisodes", 0)
            ?: 0
        val rawNumEps = if (obj.isNull("numOfEpisodes")) 0 else obj.optInt("numOfEpisodes", 0)
        val totalEpisodes = if (rawNumEps > 0) rawNumEps else watchTotalEps

        val epUrl = obj.optString("epUrl", "").trim()
        val realTag = genre.ifBlank { tagsList.firstOrNull() ?: "Drama" }

        return MovieItem(
            id = id.ifBlank { "storytv_$fallbackIndex" },
            title = title,
            description = tagsList.joinToString(" • "),
            coverUrl = imageUrl,
            backdropUrl = imageUrl,
            rating = "",
            genre = realTag,
            country = "Story TV",
            corner = "",
            duration = "",
            isShort = true,
            detailPath = id,
            directUrl = epUrl,
            source = "storytv",
            uploadBy = "StoryTV",
            totalEpisodes = totalEpisodes,
            isSeries = false,
            isVskitServer = false,
            isStoryTvServer = true,
            subjectType = 7
        )
    }

    fun parseHomepageStruct(body: String): List<StoryTvStructSection> {
        return try {
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return emptyList()
            val arr = dataObj.optJSONArray("sections") ?: return emptyList()
            val list = mutableListOf<StoryTvStructSection>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isBlank()) continue
                val lyt = obj.optString("lyt", "").trim()
                val text = if (obj.isNull("text")) "" else obj.optString("text", "").trim()
                val actTxt = if (obj.isNull("acttxt")) "" else obj.optString("acttxt", "").trim()
                val btnOver = if (obj.isNull("btnover")) "" else obj.optString("btnover", "").trim()
                list.add(
                    StoryTvStructSection(
                        id = id,
                        lyt = lyt,
                        text = text,
                        actionText = actTxt,
                        btnOver = btnOver
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing homepage struct", e)
            emptyList()
        }
    }

    fun parseSectionShowsResponse(
        body: String,
        size: Int = 20
    ): Pair<List<MovieItem>, Boolean> {
        return try {
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return Pair(emptyList(), false)
            val contentArray = dataObj.optJSONArray("content") ?: return Pair(emptyList(), false)
            val out = mutableListOf<MovieItem>()
            for (i in 0 until contentArray.length()) {
                val item = contentArray.optJSONObject(i) ?: continue
                if (item.has("cardDetails")) {
                    val itemType = item.optInt("type", 0)
                    val cd = item.optJSONObject("cardDetails") ?: continue
                    if (itemType == 1 && cd.has("shows")) {
                        val nested = cd.optJSONArray("shows")
                        if (nested != null) {
                            for (j in 0 until nested.length()) {
                                val nestedShow = nested.optJSONObject(j) ?: continue
                                parseShowObject(nestedShow, i * 100 + j)?.let { out.add(it) }
                            }
                        }
                    } else {
                        parseShowObject(cd, i)?.let { out.add(it) }
                    }
                } else {
                    parseShowObject(item, i)?.let { out.add(it) }
                }
            }
            val rawLen = contentArray.length()
            val hasMore = rawLen >= size && out.isNotEmpty()
            Pair(out, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing section shows", e)
            Pair(emptyList(), false)
        }
    }

    fun parseMixedGridResponse(
        body: String,
        size: Int = 20
    ): Pair<List<StoryTvMixedEntry>, Boolean> {
        return try {
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return Pair(emptyList(), false)
            val contentArray = dataObj.optJSONArray("content") ?: return Pair(emptyList(), false)
            val entries = mutableListOf<StoryTvMixedEntry>()
            for (i in 0 until contentArray.length()) {
                val obj = contentArray.optJSONObject(i) ?: continue
                if (obj.has("cardDetails")) {
                    val itemType = obj.optInt("type", 0)
                    val cd = obj.optJSONObject("cardDetails") ?: continue
                    if (itemType == 1) {
                        val showsArr = cd.optJSONArray("shows") ?: JSONArray()
                        val colItems = mutableListOf<MovieItem>()
                        for (j in 0 until showsArr.length()) {
                            val sObj = showsArr.optJSONObject(j) ?: continue
                            parseShowObject(sObj, i * 100 + j)?.let { colItems.add(it) }
                        }
                        if (colItems.isNotEmpty()) {
                            entries.add(
                                StoryTvMixedEntry.CollectionRow(
                                    id = cd.optString("id", "col_$i"),
                                    title = cd.optString("title", "").ifBlank { "Curated Dramas" },
                                    items = colItems
                                )
                            )
                        }
                    } else {
                        parseShowObject(cd, i)?.let { entries.add(StoryTvMixedEntry.SingleShow(it)) }
                    }
                } else {
                    parseShowObject(obj, i)?.let { entries.add(StoryTvMixedEntry.SingleShow(it)) }
                }
            }
            val hasMore = contentArray.length() >= size && entries.isNotEmpty()
            Pair(entries, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing mixed grid response", e)
            Pair(emptyList(), false)
        }
    }

    suspend fun fetchSectionShows(
        sectionId: String,
        page: Int = 0,
        size: Int = 20
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val cleanSecId = sectionId.trim()
        if (cleanSecId.isBlank()) return@withContext Pair(emptyList(), false)
        val path = "/feedservice/v1/shows/$cleanSecId?page=$page&size=$size"
        for (base in HOST_URLS) {
            val body = executeGet(path, base) ?: continue
            val parsed = parseSectionShowsResponse(body, size = size)
            if (parsed.first.isNotEmpty()) return@withContext parsed
        }
        Pair(emptyList(), false)
    }

    suspend fun fetchMixedGridPage(
        sectionId: String = "133",
        page: Int = 0,
        size: Int = 20
    ): Pair<List<StoryTvMixedEntry>, Boolean> = withContext(Dispatchers.IO) {
        val cleanSecId = sectionId.trim().ifBlank { "133" }
        val path = "/feedservice/v1/shows/$cleanSecId?page=$page&size=$size"
        for (base in HOST_URLS) {
            val body = executeGet(path, base) ?: continue
            val parsed = parseMixedGridResponse(body, size = size)
            if (parsed.first.isNotEmpty()) return@withContext parsed
        }
        Pair(emptyList(), false)
    }

    /**
     * Primary Story TV Homepage (struct -> hero F1 + horizontal rows + mixed grid AD2)
     * Automatically falls back to legacy /feedservice/v2/explore/shows on current/fallback API if primary fails.
     */
    suspend fun fetchHomepageFeed(forceRefresh: Boolean = false): StoryTvHomeFeed = withContext(Dispatchers.IO) {
        val langKey = activeLanguageId
        if (!forceRefresh) {
            val cached = homeFeedCache[langKey]
            if (cached != null &&
                (System.currentTimeMillis() - cached.timestampMs) < HOME_CACHE_TTL_MS &&
                (cached.feed.heroItems.isNotEmpty() || cached.feed.sections.isNotEmpty() || cached.feed.trendingEntries.isNotEmpty())
            ) {
                return@withContext cached.feed
            }
        }

        if (activeLanguageId > 0 && (forceRefresh || initializedLangs[activeLanguageId] != true)) {
            try {
                selectLanguage(activeLanguageId)
            } catch (_: Exception) {}
        }

        // 1. Try Primary + Fallback /feedservice/v1/homepage/struct
        var structSections: List<StoryTvStructSection> = emptyList()
        var structHost: String? = null
        for (base in HOST_URLS) {
            val body = executeGet("/feedservice/v1/homepage/struct", base) ?: continue
            val parsed = parseHomepageStruct(body)
            if (parsed.isNotEmpty()) {
                structSections = parsed
                structHost = base
                break
            }
        }

        if (structSections.isNotEmpty()) {
            val heroStruct = structSections.firstOrNull { it.lyt.equals("F1", ignoreCase = true) }
            val gridStruct = structSections.lastOrNull {
                it.lyt.equals("AD2", ignoreCase = true) ||
                    it.lyt.equals("AD1", ignoreCase = true) ||
                    it.text.equals("All Dramas", ignoreCase = true)
            }
            val rowStructs = structSections.filter {
                it != heroStruct && it != gridStruct
            }

            val feed = coroutineScope {
                val heroDeferred = async {
                    if (heroStruct != null) {
                        val (items, _) = fetchSectionShows(heroStruct.id, page = 0, size = 15)
                        items
                    } else {
                        emptyList()
                    }
                }
                val gridDeferred = async {
                    val gid = gridStruct?.id ?: "133"
                    fetchMixedGridPage(sectionId = gid, page = 0, size = 20)
                }
                val rowsDeferred = rowStructs.map { sec ->
                    async {
                        val (items, _) = fetchSectionShows(sec.id, page = 0, size = 20)
                        if (items.isEmpty()) return@async null
                        val hasViewMore = sec.actionText.isNotBlank()
                        CategorySection(
                            id = "storytv_sec_${sec.id}",
                            title = sec.text.ifBlank { "Story TV" },
                            type = "STORYTV_SECTION",
                            items = items,
                            genreTopId = if (hasViewMore) sec.id else "",
                            opId = sec.id,
                            isVskitSection = true
                        )
                    }
                }

                val heroItems = heroDeferred.await()
                val (gridEntries, gridHasMore) = gridDeferred.await()
                val sections = rowsDeferred.awaitAll().filterNotNull()

                StoryTvHomeFeed(
                    heroItems = heroItems,
                    sections = sections,
                    trendingSectionId = gridStruct?.id ?: "133",
                    trendingEntries = gridEntries,
                    trendingHasMore = gridHasMore,
                    isFallbackExplore = structHost == FALLBACK_BASE_URL && sections.isEmpty() && gridEntries.isEmpty()
                )
            }

            if (feed.heroItems.isNotEmpty() || feed.sections.isNotEmpty() || feed.trendingEntries.isNotEmpty()) {
                homeFeedCache[langKey] = CachedHomeEntry(feed, System.currentTimeMillis())
                return@withContext feed
            }
        }

        // 2. Fallback to current/legacy /feedservice/v2/explore/shows API (elitemods-tv.onrender.com)
        val (exploreItems, exploreHasMore) = fetchExploreShows(page = 0, size = 50)
        val fallbackFeed = StoryTvHomeFeed(
            heroItems = exploreItems.take(7),
            sections = emptyList(),
            trendingSectionId = "",
            trendingEntries = exploreItems.map { StoryTvMixedEntry.SingleShow(it) },
            trendingHasMore = exploreHasMore,
            isFallbackExplore = true
        )
        if (exploreItems.isNotEmpty()) {
            homeFeedCache[langKey] = CachedHomeEntry(fallbackFeed, System.currentTimeMillis())
        }
        fallbackFeed
    }

    /**
     * Fallback Explore Dramas with pagination (tries primary then elitemods-tv.onrender.com)
     * /feedservice/v2/explore/shows?page={page}&size={size}&intCount=0
     */
    suspend fun fetchExploreShows(page: Int = 0, size: Int = 50): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        if (page == 0 && activeLanguageId > 0) {
            try {
                selectLanguage(activeLanguageId)
            } catch (_: Exception) {}
        }
        val path = "/feedservice/v2/explore/shows?page=$page&size=$size&intCount=0"
        // Try fallback host first for v2 explore when struct already tried primary, or try both hosts safely
        for (base in listOf(FALLBACK_BASE_URL, PRIMARY_BASE_URL)) {
            val body = executeGet(path, base) ?: continue
            try {
                val root = JSONObject(body)
                val dataObj = root.optJSONObject("data") ?: continue
                val contentArray = dataObj.optJSONArray("content") ?: JSONArray()

                val items = mutableListOf<MovieItem>()
                for (i in 0 until contentArray.length()) {
                    val itemWrapper = contentArray.optJSONObject(i) ?: continue
                    val data = itemWrapper.optJSONObject("data") ?: itemWrapper
                    val showInfo = data.optJSONObject("showInfo") ?: continue
                    val contentInfo = data.optJSONObject("contentInfo")

                    val showId = showInfo.optString("id", "")
                    val title = showInfo.optString("title", "")
                    if (showId.isBlank() && title.isBlank()) continue
                    rememberTitle(title)

                    val imageUrl = showInfo.optString("imageUrl", "")
                    val numOfEpisodes = showInfo.optInt("numOfEpisodes", 0)
                    val metaObj = showInfo.optJSONObject("metadata")
                    val genre = metaObj?.optString("genre", "") ?: ""
                    val tagsList = mutableListOf<String>()
                    val tagsArr = metaObj?.optJSONArray("tags")
                    if (tagsArr != null) {
                        for (k in 0 until tagsArr.length()) {
                            val t = tagsArr.optString(k, "").trim()
                            if (t.isNotBlank()) tagsList.add(t)
                        }
                    }

                    val epsIdx = contentInfo?.optInt("index", 0) ?: 0
                    val rawEpsUrl = contentInfo?.optString("epsUrl", "") ?: ""
                    val epsUrl = if (epsIdx == 1) rawEpsUrl else ""
                    val realTag = genre.ifBlank { tagsList.firstOrNull() ?: "Drama" }

                    items.add(
                        MovieItem(
                            id = showId.ifBlank { "storytv_$i" },
                            title = title,
                            description = tagsList.joinToString(" • "),
                            coverUrl = imageUrl,
                            backdropUrl = imageUrl,
                            rating = "",
                            genre = realTag,
                            country = "Story TV",
                            corner = "",
                            duration = "",
                            isShort = true,
                            detailPath = showId,
                            directUrl = epsUrl,
                            source = "storytv",
                            uploadBy = "StoryTV",
                            totalEpisodes = numOfEpisodes,
                            isSeries = false,
                            isVskitServer = false,
                            isStoryTvServer = true,
                            subjectType = 7
                        )
                    )
                }

                if (items.isNotEmpty()) {
                    return@withContext Pair(items, items.size >= size)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing explore shows page=$page from $base", e)
            }
        }
        Pair(emptyList(), false)
    }

    /**
     * Fetch available languages (Primary -> Fallback)
     * /userservice/v1/languages
     */
    suspend fun fetchLanguages(): List<StoryTvLanguage> = withContext(Dispatchers.IO) {
        for (base in HOST_URLS) {
            val body = executeGet("/userservice/v1/languages", base) ?: continue
            try {
                val root = JSONObject(body)
                val dataObj = root.optJSONObject("data") ?: continue
                val langArray = dataObj.optJSONArray("languages") ?: continue

                val list = mutableListOf<StoryTvLanguage>()
                for (i in 0 until langArray.length()) {
                    val obj = langArray.optJSONObject(i) ?: continue
                    val langId = obj.optInt("langId", 0)
                    val title = obj.optString("title", "")
                    val thumb = obj.optString("thumbnailUrl", "")
                    val preSelected = obj.optBoolean("isPreSelected", false)
                    if (langId > 0 && title.isNotBlank()) {
                        list.add(StoryTvLanguage(langId, title, thumb, preSelected))
                    }
                }
                if (list.isNotEmpty()) return@withContext list
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing languages from $base", e)
            }
        }
        emptyList()
    }

    /**
     * Select active language (Primary first, also updates fallback best-effort)
     * /userservice/v1/language/select?langId={langId}
     */
    suspend fun selectLanguage(langId: Int): Boolean = withContext(Dispatchers.IO) {
        activeLanguageId = langId
        homeFeedCache.remove(langId)
        val path = "/userservice/v1/language/select?langId=$langId"
        val jsonBody = JSONObject().apply { put("langId", langId) }.toString()
        var succeeded = false
        for (base in HOST_URLS) {
            try {
                val requestBody = jsonBody.toRequestBody("application/json".toMediaType())
                httpClient.newCall(buildRequest("$base$path", method = "POST", body = requestBody)).execute().use { resp ->
                    if (resp.isSuccessful) {
                        initializedLangs[langId] = true
                        succeeded = true
                    }
                }
                if (succeeded && base == PRIMARY_BASE_URL) break
            } catch (e: Exception) {
                Log.w(TAG, "Error selecting language $langId on $base: ${e.message}")
            }
        }
        succeeded
    }

    /**
     * Drama Episodes List (Primary -> Fallback)
     * /feedservice/v1/episode/list/{showId}
     */
    suspend fun fetchEpisodeList(showId: String): Pair<Int, List<StoryTvEpisodeItem>> = withContext(Dispatchers.IO) {
        val cleanId = cleanShowId(showId)
        val path = "/feedservice/v1/episode/list/$cleanId"
        for (base in HOST_URLS) {
            val body = executeGet(path, base) ?: continue
            try {
                val root = JSONObject(body)
                val dataObj = root.optJSONObject("data") ?: continue
                val epCount = dataObj.optInt("epCount", 0)
                val epDataArray = dataObj.optJSONArray("data") ?: JSONArray()

                val firstObj = (0 until epDataArray.length())
                    .asSequence()
                    .mapNotNull { epDataArray.optJSONObject(it) }
                    .firstOrNull()
                val zeroBased = firstObj != null && firstObj.has("index") && firstObj.optInt("index", -1) == 0
                if (firstObj != null && firstObj.has("index")) {
                    zeroBasedByShow[cleanId] = zeroBased
                }

                val eps = mutableListOf<StoryTvEpisodeItem>()
                for (i in 0 until epDataArray.length()) {
                    val epObj = epDataArray.optJSONObject(i) ?: continue
                    val rawIdx = if (epObj.has("index")) epObj.optInt("index", i + 1) else (i + 1)
                    val idx = if (zeroBased) rawIdx + 1 else rawIdx
                    val epTitle = epObj.optString("epTitle", "")
                        .ifBlank { epObj.optString("epsTitle", "") }
                        .ifBlank { "Episode $idx" }
                    eps.add(StoryTvEpisodeItem(index = idx, title = epTitle))
                }
                if (eps.isNotEmpty() || epCount > 0) {
                    return@withContext Pair(if (epCount > 0) epCount else eps.size, eps)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing episode list for $showId from $base", e)
            }
        }
        Pair(0, emptyList())
    }

    fun parseEpisodeMetadataResponse(
        showId: String,
        body: String,
        cursor: Int = 0
    ): List<StoryTvEpisodeItem> {
        return try {
            val cleanId = cleanShowId(showId)
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return emptyList()
            val contentArray = dataObj.optJSONArray("content")
                ?: dataObj.optJSONArray("metadata")
                ?: dataObj.optJSONArray("data")
                ?: return emptyList()
            if (contentArray.length() == 0) return emptyList()

            val firstObj = contentArray.optJSONObject(0)
            val firstRawIdx = if (firstObj != null && firstObj.has("index")) firstObj.optInt("index", -1) else -1
            if (firstRawIdx == 0) {
                zeroBasedByShow[cleanId] = true
            } else if (cursor == 0 && firstRawIdx == 1) {
                zeroBasedByShow[cleanId] = false
            }
            val zeroBased = zeroBasedByShow[cleanId] ?: (firstRawIdx == 0)

            val list = mutableListOf<StoryTvEpisodeItem>()
            for (i in 0 until contentArray.length()) {
                val obj = contentArray.optJSONObject(i) ?: continue
                val rawIdx = if (obj.has("index")) obj.optInt("index", cursor + i + 1) else (cursor + i + 1)
                val idx = if (zeroBased) rawIdx + 1 else rawIdx
                val contentId = obj.optString("contentId", "")
                val title = obj.optString("epsTitle", "").ifBlank { obj.optString("title", "Episode $idx") }
                val streamUrl = obj.optString("epsUrl", "").ifBlank { obj.optString("url", "") }
                val thumb = obj.optString("thumb", "").ifBlank { obj.optString("imageUrl", "") }
                val subTxt = obj.optString("subTxt", "")
                if (streamUrl.isNotBlank()) {
                    episodeStreamCache["${cleanId}_$idx"] = streamUrl
                }
                list.add(
                    StoryTvEpisodeItem(
                        index = idx,
                        contentId = contentId,
                        title = title,
                        url = streamUrl,
                        thumb = thumb,
                        subTxt = subTxt
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing episode metadata for $showId cursor=$cursor", e)
            emptyList()
        }
    }

    /**
     * Episode Streaming Metadata & Video URLs (Primary -> Fallback)
     * /feedservice/v1/episode/metadata/{showId}?cursor={cursor}&dir=NEXT
     */
    suspend fun fetchEpisodeMetadata(showId: String, cursor: Int = 0): List<StoryTvEpisodeItem> = withContext(Dispatchers.IO) {
        val cleanId = cleanShowId(showId)
        val path = "/feedservice/v1/episode/metadata/$cleanId?cursor=$cursor&dir=NEXT"
        for (base in HOST_URLS) {
            val body = executeGet(path, base) ?: continue
            val parsed = parseEpisodeMetadataResponse(cleanId, body, cursor)
            if (parsed.isNotEmpty()) return@withContext parsed
        }
        emptyList()
    }

    /**
     * Fetch stream URL for a specific episode index.
     * Dynamically sets cursor = (episodeIndex - 1).coerceAtLeast(0) so every episode switch
     * updates the cursor directly and gets fresh signed URLs, falling back to aligned batch if needed.
     */
    fun computeEpisodeCursor(episodeIndex: Int): Int = (episodeIndex - 1).coerceAtLeast(0)

    suspend fun fetchEpisodeStream(showId: String, episodeIndex: Int, forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val cleanId = cleanShowId(showId)
        val cacheKey = "${cleanId}_$episodeIndex"
        if (!forceRefresh) {
            episodeStreamCache[cacheKey]?.let { cachedUrl ->
                if (cachedUrl.isNotBlank()) return@withContext cachedUrl
            }
        }

        // Dynamic per-episode cursor first: ep 1 -> cursor 0, ep 2 -> cursor 1, ep N -> cursor N-1
        val dynamicCursor = computeEpisodeCursor(episodeIndex)
        var metadata = fetchEpisodeMetadata(cleanId, cursor = dynamicCursor)
        var found = metadata.find { it.index == episodeIndex && it.url.isNotBlank() }

        if (found == null) {
            val alignedCursor = ((episodeIndex - 1) / 5) * 5
            if (alignedCursor != dynamicCursor) {
                metadata = fetchEpisodeMetadata(cleanId, cursor = alignedCursor)
                found = metadata.find { it.index == episodeIndex && it.url.isNotBlank() }
            }
        }

        if (found == null) {
            val prevCursor = (episodeIndex - 2).coerceAtLeast(0)
            if (prevCursor != dynamicCursor) {
                metadata = fetchEpisodeMetadata(cleanId, cursor = prevCursor)
                found = metadata.find { it.index == episodeIndex && it.url.isNotBlank() }
            }
        }

        val url = found?.url?.ifBlank { null }
        if (url != null) {
            episodeStreamCache[cacheKey] = url
        }
        url
    }

    /**
     * Fetch & parse HLS qualities from master.m3u8
     */
    suspend fun fetchHlsStreamQualities(masterUrl: String): List<MovieStream> = withContext(Dispatchers.IO) {
        if (!masterUrl.contains(".m3u8", ignoreCase = true)) return@withContext emptyList()
        try {
            val req = Request.Builder().url(masterUrl).get().build()
            val response = httpClient.newCall(req).execute()
            val body = response.use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                resp.body?.string() ?: return@withContext emptyList()
            }
            if (!body.contains("#EXT-X-STREAM-INF")) {
                return@withContext emptyList()
            }

            val baseUrlDir = masterUrl.substringBefore("master.m3u8")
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
                            baseUrlDir + trimmed
                        }
                        streams.add(
                            MovieStream(
                                id = "storytv_hls_${currentRes.replace(" ", "")}",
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

            streams.sortedByDescending { stream ->
                val parts = stream.resolution.split("×").mapNotNull { it.trim().toIntOrNull() }
                parts.maxOrNull() ?: 0
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse HLS qualities for $masterUrl", e)
            emptyList()
        }
    }

    fun parseSearchResponse(
        body: String,
        page: Int = 0,
        size: Int = 20
    ): Pair<List<MovieItem>, Boolean> {
        return try {
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return Pair(emptyList(), false)
            val contentArray = dataObj.optJSONArray("content") ?: return Pair(emptyList(), false)
            val list = mutableListOf<MovieItem>()
            for (i in 0 until contentArray.length()) {
                val obj = contentArray.optJSONObject(i) ?: continue
                parseShowObject(obj, i)?.let { list.add(it) }
            }
            val totalPages = dataObj.optInt("totalPages", 0)
            val isLast = dataObj.optBoolean("last", false)
            val hasMore = if (totalPages > 0) {
                page + 1 < totalPages
            } else {
                !isLast && contentArray.length() >= size
            }
            Pair(list, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing search response", e)
            Pair(emptyList(), false)
        }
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

        val (matches, _) = searchShowsPage(trimmed, page = 0, size = 12)
        for (m in matches) {
            val t = m.title.trim()
            if (t.isNotBlank() && !out.contains(t)) {
                out.add(t)
                if (out.size >= 10) break
            }
        }
        out
    }

    suspend fun searchShowsPage(
        query: String,
        page: Int = 0,
        size: Int = 20
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext Pair(emptyList(), false)
        val cleanQuery = URLEncoder.encode(query.trim(), "UTF-8")
        val path = "/searchservice/v1/search/$cleanQuery?page=$page&size=$size"

        // 1. Try Primary direct global search (storytv.ixadrama.in)
        val primaryBody = executeGet(path, PRIMARY_BASE_URL)
        if (primaryBody != null) {
            val parsed = parseSearchResponse(primaryBody, page = page, size = size)
            if (parsed.first.isNotEmpty()) {
                return@withContext parsed
            }
        }

        // 2. Fallback to Fallback host (direct first, then multi-language sweep)
        val fallbackBody = executeGet(path, FALLBACK_BASE_URL)
        if (fallbackBody != null) {
            val parsed = parseSearchResponse(fallbackBody, page = page, size = size)
            if (parsed.first.isNotEmpty()) {
                return@withContext parsed
            }
        }

        val supportedLangs = listOf(2, 6, 7, 3, 9)
        val allResults = CopyOnWriteArrayList<MovieItem>()
        coroutineScope {
            supportedLangs.forEach { lid ->
                launch {
                    val devId = "storytv_lang_$lid"
                    if (initializedLangs[lid] != true) {
                        try {
                            val selUrl = "$FALLBACK_BASE_URL/userservice/v1/language/select?langId=$lid"
                            val body = JSONObject().apply { put("langId", lid) }.toString()
                                .toRequestBody("application/json".toMediaType())
                            httpClient.newCall(buildRequest(selUrl, method = "POST", body = body, deviceId = devId))
                                .execute().close()
                            initializedLangs[lid] = true
                        } catch (_: Exception) {}
                    }
                    val body = executeGet("/searchservice/v1/search/$cleanQuery?page=$page&size=$size", FALLBACK_BASE_URL, deviceId = devId)
                    if (body != null) {
                        val (items, _) = parseSearchResponse(body, page = page, size = size)
                        allResults.addAll(items)
                    }
                }
            }
        }
        val distinct = allResults.distinctBy { it.id }
        Pair(distinct, distinct.size >= size)
    }

    suspend fun searchShows(query: String): List<MovieItem> {
        val (items, _) = searchShowsPage(query, page = 0, size = 20)
        return items
    }
}
