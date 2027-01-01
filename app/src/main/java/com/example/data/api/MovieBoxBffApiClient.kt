package com.example.data.api

import android.util.Log
import com.example.data.model.CastActor
import com.example.data.model.CategorySection
import com.example.data.model.CustomCollectionItem
import com.example.data.model.DubLanguage
import com.example.data.model.GenreTopPageResult
import com.example.data.model.HeroBanner
import com.example.data.model.MobileBffBlock
import com.example.data.model.MobileBffOperatingPageResult
import com.example.data.model.MobileBffSearchPageResult
import com.example.data.model.MobileFilterChip
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieBoxDeepLinkParser
import com.example.data.model.MovieBoxDeepLinkRoute
import com.example.data.model.MovieBoxSearchTab
import com.example.data.model.MovieItem
import com.example.data.model.MultiTabRankingBlock
import com.example.data.model.MultiTabRankingSubTab
import com.example.data.model.RankingCategoryTab
import com.example.data.model.RankingListPageResult
import com.example.data.model.SeasonInfo
import com.example.data.model.SingleImageBannerBlock
import com.example.data.model.StaffProfileInfo
import com.example.data.model.StaffSubjectListResult
import com.example.data.model.SubjectDetailResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object MovieBoxBffApiClient {
    private const val TAG = "MovieBoxBffApiClient"
    private const val BASE_URL = "https://api6.aoneroom.com/wefeed-mobile-bff/"
    private const val CLIENT_BUILD_SALT =
        "03d4b741632d136bc23e2de4c6adcdb7712f1980b619c183221801730bbd0410"
    private const val HMAC_KEY_B64 = "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O"
    private const val POST_CONTENT_TYPE = "application/json; charset=UTF-8"
    private const val USER_AGENT =
        "com.community.oneroom.clone1/50020134 (Linux; U; Android 14; en_IN; Infinix X6711; Build/UP1A.231005.007; Cronet/158.0.8127.36)"

    private const val PRIMARY_JWT =
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjkwOTk3NTkyODM3MjU2NTIwMDAsImV4cCI6MTgwNDIzNzIyNywiaWF0IjoxNzk2NDYwOTI3fQ.qzJxuNkASVwl1iBesAP33XGgsrPc5HWrRc-Xbj_SLFI"
    private const val SECONDARY_JWT =
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEzNzc5NDUxNDIxODgwNDAwNDgsImF0cCI6MywiZXh0IjoiMTc4OTkwNTk2NyIsImV4cCI6MTc5NzY4MTk2NywiaWF0IjoxNzg5OTA1NjY3fQ.nu-oeO3EcNKS1WUqxDeH2MKM7-v9-l1EPTvSmlQNiio"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile
    private var preferredTokenIndex: Int = 0

    @Volatile
    private var cachePrefs: android.content.SharedPreferences? = null

    private val tabOperatingPageCache = ConcurrentHashMap<String, MobileBffOperatingPageResult>()
    private val genreTopCache = ConcurrentHashMap<String, GenreTopPageResult>()
    private val tabRankingListCache = ConcurrentHashMap<String, RankingListPageResult>()
    private val rankListMultiCache = ConcurrentHashMap<String, List<MovieItem>>()

    fun initDiskCache(context: android.content.Context) {
        if (cachePrefs == null) {
            cachePrefs = context.applicationContext.getSharedPreferences(
                "moviebox_bff_page_cache",
                android.content.Context.MODE_PRIVATE
            )
        }
    }

    fun getCachedTabOperatingPage(tab: MovieBoxBffTab): MobileBffOperatingPageResult? {
        tabOperatingPageCache[tab.id]?.let { return it }
        val raw = cachePrefs?.getString("tab_${tab.id}", null) ?: return null
        val parsed = parseOperatingResponse(raw, tab)
        if (parsed.isSuccess && (parsed.banners.isNotEmpty() || parsed.blocks.isNotEmpty())) {
            tabOperatingPageCache[tab.id] = parsed
            return parsed
        }
        return null
    }

    fun getCachedGenreTop(categoryType: String, page: Int = 1, perPage: Int = 12): GenreTopPageResult? {
        return genreTopCache["$categoryType:$page:$perPage"]
    }

    fun getCachedTabRankingList(
        tabId: String,
        rankingListId: String,
        categoryType: String = "",
        page: Int = 1,
        perPage: Int = 12
    ): RankingListPageResult? {
        return tabRankingListCache["$tabId:$rankingListId:$categoryType:$page:$perPage"]
    }

    internal fun md5Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun base64Decode(encoded: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(encoded)
        } catch (_: Throwable) {
            android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
        }
    }

    private fun base64EncodeNoWrap(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }

    internal fun buildClientBuild(
        timestampMs: Long,
        randomPart: Int = ThreadLocalRandom.current().nextInt(1000)
    ): String {
        val stamp = "${timestampMs}000$randomPart"
        val hash = md5Hex((CLIENT_BUILD_SALT + "oneroom" + stamp).toByteArray(Charsets.UTF_8))
        return "$stamp.$hash"
    }

    internal fun buildClientInfoJson(
        clientBuild: String,
        familyMode: String = "1"
    ): String {
        return """{"package_name":"com.community.oneroom.clone1","version_name":"4.0.03.1029.03","version_code":50020134,"os":"android","os_version":"14","install_ch":"ps","device_id":"7687b2810a9648b3aeb459373125c9e4","install_store":"ps","gaid":"dfa2b45c-0134-49be-87b0-47203e73a707","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia\/Kolkata","sp_code":"405872","X-Child-UID":"","X-PM-Active":"true","X-Client-Build":"$clientBuild","X-PM-Level":"2","X-Lab-Info":"1","X-Play-Mode":"2","X-Idle-Data":"0","X-Family-Mode":"$familyMode","X-Content-Mode":"0"}"""
    }

    internal fun effectiveFamilyModeForEndpoint(endpoint: String): String {
        val clean = endpoint.trimStart('/')
        return if (clean == "subject-api/search-suggest" || clean == "subject-api/search/v2") {
            "0"
        } else {
            "1"
        }
    }

    internal fun buildSignedUrlPath(endpoint: String, queryParams: Map<String, String>): String {
        val cleanEndpoint = endpoint.trimStart('/')
        if (queryParams.isEmpty()) {
            return "/wefeed-mobile-bff/$cleanEndpoint"
        }
        val sortedQuery = queryParams.entries
            .sortedBy { it.key }
            .joinToString("&") { "${it.key}=${it.value}" }
        return "/wefeed-mobile-bff/$cleanEndpoint?$sortedQuery"
    }

    internal fun buildCanonicalString(
        method: String,
        acceptHeader: String,
        contentTypeHeader: String,
        bodyBytes: ByteArray?,
        timestampMs: Long,
        endpoint: String,
        queryParams: Map<String, String>
    ): String {
        val upperMethod = method.uppercase()
        val bodyLength = if (upperMethod == "GET" || bodyBytes == null) "" else bodyBytes.size.toString()
        val bodyMd5 = if (upperMethod == "GET" || bodyBytes == null) {
            ""
        } else {
            val slice = if (bodyBytes.size > 102_400) bodyBytes.copyOf(102_400) else bodyBytes
            md5Hex(slice)
        }
        val pathWithSortedQuery = buildSignedUrlPath(endpoint, queryParams)
        return listOf(
            upperMethod,
            acceptHeader,
            contentTypeHeader,
            bodyLength,
            timestampMs.toString(),
            bodyMd5,
            pathWithSortedQuery
        ).joinToString("\n")
    }

    internal fun buildTrSignature(
        method: String,
        acceptHeader: String,
        contentTypeHeader: String,
        bodyBytes: ByteArray?,
        timestampMs: Long,
        endpoint: String,
        queryParams: Map<String, String>
    ): String {
        val canonical = buildCanonicalString(
            method = method,
            acceptHeader = acceptHeader,
            contentTypeHeader = contentTypeHeader,
            bodyBytes = bodyBytes,
            timestampMs = timestampMs,
            endpoint = endpoint,
            queryParams = queryParams
        )
        val keyBytes = base64Decode(HMAC_KEY_B64)
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(keyBytes, "HmacMD5"))
        val signatureB64 = base64EncodeNoWrap(mac.doFinal(canonical.toByteArray(Charsets.UTF_8)))
        return "$timestampMs|2|$signatureB64"
    }

    private fun buildWireUrl(endpoint: String, queryParams: Map<String, String>): String {
        val cleanEndpoint = endpoint.trimStart('/')
        if (queryParams.isEmpty()) return "$BASE_URL$cleanEndpoint"
        val encodedQuery = queryParams.entries
            .sortedBy { it.key }
            .joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8").replace("+", "%20")}"
            }
        return "$BASE_URL$cleanEndpoint?$encodedQuery"
    }

    internal fun executeRequest(
        method: String,
        endpoint: String,
        queryParams: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        clientStatus: String = "1",
        familyMode: String = effectiveFamilyModeForEndpoint(endpoint)
    ): String? {
        val candidateTokens = if (preferredTokenIndex == 1) {
            listOf(SECONDARY_JWT, PRIMARY_JWT)
        } else {
            listOf(PRIMARY_JWT, SECONDARY_JWT)
        }
        val activeTokens = candidateTokens.filterNot { LookrApiClient.isJwtExpired(it) }
            .ifEmpty { listOf(PRIMARY_JWT) }
        for ((idx, token) in activeTokens.withIndex()) {
            val timestampMs = System.currentTimeMillis()
            val clientBuild = buildClientBuild(timestampMs)
            val clientInfo = buildClientInfoJson(clientBuild, familyMode = familyMode)
            val upperMethod = method.uppercase()
            val bodyBytes = if (upperMethod == "POST") {
                (jsonBody ?: "{}").toByteArray(Charsets.UTF_8)
            } else {
                null
            }
            val requestBody = if (upperMethod == "POST" && bodyBytes != null) {
                bodyBytes.toRequestBody(POST_CONTENT_TYPE.toMediaType())
            } else {
                null
            }
            val wireContentType = if (upperMethod == "POST") {
                requestBody?.contentType()?.toString() ?: POST_CONTENT_TYPE
            } else {
                ""
            }
            val trSignature = buildTrSignature(
                method = upperMethod,
                acceptHeader = "",
                contentTypeHeader = wireContentType,
                bodyBytes = bodyBytes,
                timestampMs = timestampMs,
                endpoint = endpoint,
                queryParams = queryParams
            )

            val reqBuilder = Request.Builder()
                .url(buildWireUrl(endpoint, queryParams))
                .header("User-Agent", USER_AGENT)
                .header("authorization", token)
                .header("x-child-uid", "")
                .header("x-pm-active", "true")
                .header("x-pm-level", "2")
                .header("x-lab-info", "1")
                .header("x-play-mode", "2")
                .header("x-idle-data", "0")
                .header("x-family-mode", familyMode)
                .header("x-content-mode", "0")
                .header("x-client-status", clientStatus)
                .header("priority", "u=1, i")
                .header("x-client-build", clientBuild)
                .header("x-client-info", clientInfo)
                .header("x-tr-signature", trSignature)

            if (upperMethod == "POST" && requestBody != null) {
                reqBuilder.header("Content-Type", wireContentType)
                reqBuilder.post(requestBody)
            } else {
                reqBuilder.get()
            }

            try {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val respText = resp.body?.string()
                    if (resp.isSuccessful && !respText.isNullOrBlank()) {
                        val root = JSONObject(respText)
                        val code = root.optInt("code", 0)
                        if (code == 0 && !root.isNull("data")) {
                            preferredTokenIndex = if (token == SECONDARY_JWT) 1 else 0
                            return respText
                        }
                        Log.w(TAG, "BFF API business error on $endpoint code=$code msg=${root.optString("message")}")
                        if (idx == 0) {
                            return@use
                        }
                        return null
                    } else {
                        Log.w(TAG, "BFF API HTTP ${resp.code} on $endpoint body=${respText?.take(200)}")
                        if ((resp.code == 401 || resp.code == 403 || resp.code == 407) && idx == 0) {
                            return@use
                        }
                        return null
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "BFF API exception on $endpoint: ${e.message}")
                if (idx == 0) continue
                return null
            }
        }
        return null
    }

    // 1) Main Paginated Sections (Home, Movies, TV Series, Anime, Indian)
    suspend fun fetchTabOperatingPage(
        tab: MovieBoxBffTab,
        pageNum: Int = 1,
        version: String = tab.initialVersion,
        pageSize: Int = 12
    ): MobileBffOperatingPageResult = withContext(Dispatchers.IO) {
        if (tab == MovieBoxBffTab.SHORTS) {
            return@withContext fetchShortsTabOperating(version)
        }
        val query = linkedMapOf(
            "tabId" to tab.operatingTabId,
            "pageNum" to pageNum.toString(),
            "pageSize" to pageSize.toString(),
            "version" to version
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "tab-operating-page",
            queryParams = query
        ) ?: return@withContext MobileBffOperatingPageResult(isSuccess = false)

        val parsed = parseOperatingResponse(jsonStr, tab)
        if (pageNum == 1 && parsed.isSuccess && (parsed.banners.isNotEmpty() || parsed.blocks.isNotEmpty())) {
            tabOperatingPageCache[tab.id] = parsed
            cachePrefs?.edit()?.putString("tab_${tab.id}", jsonStr)?.apply()
        }
        parsed
    }

    // 2) Shorts Sections (GET tab-operating?tabId=13&version="")
    suspend fun fetchShortsTabOperating(
        version: String = ""
    ): MobileBffOperatingPageResult = withContext(Dispatchers.IO) {
        val query = linkedMapOf(
            "tabId" to MovieBoxBffTab.SHORTS.operatingTabId,
            "version" to version
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "tab-operating",
            queryParams = query
        ) ?: return@withContext MobileBffOperatingPageResult(isSuccess = false)

        val parsed = parseOperatingResponse(jsonStr, MovieBoxBffTab.SHORTS)
        if (parsed.isSuccess && (parsed.banners.isNotEmpty() || parsed.blocks.isNotEmpty())) {
            tabOperatingPageCache[MovieBoxBffTab.SHORTS.id] = parsed
            cachePrefs?.edit()?.putString("tab_${MovieBoxBffTab.SHORTS.id}", jsonStr)?.apply()
        }
        parsed
    }

    // 3) Infinite Trending Grid (POST subject-api/trending/v2)
    suspend fun fetchTrendingV2(
        tab: MovieBoxBffTab,
        page: Int,
        sessionId: String,
        perPage: Int = 12
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val latestEvents = if (tab.disablePlaylist) {
            JSONArray()
        } else {
            JSONArray().apply {
                repeat(3) {
                    put(
                        JSONObject().apply {
                            put("groupId", "0")
                            put("id", 1)
                            put("playCount", 0)
                            put("playDuration", 0)
                            put("postId", "0")
                            put("source", 1)
                            put("subjectId", "0")
                        }
                    )
                }
            }
        }
        val bodyJson = JSONObject().apply {
            put("deepLink", "")
            put("disablePlaylist", tab.disablePlaylist)
            put("grade", JSONObject.NULL)
            put("latest_events", latestEvents)
            put("page", page.toString())
            put("perPage", perPage)
            put("sessionId", sessionId)
            put("tabCode", JSONObject.NULL)
            put("tabId", tab.trendingTabId)
        }.toString()

        val jsonStr = executeRequest(
            method = "POST",
            endpoint = "subject-api/trending/v2",
            jsonBody = bodyJson,
            clientStatus = tab.trendingClientStatus
        ) ?: return@withContext Pair(emptyList(), false)

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext Pair(emptyList(), false)
            val items = mutableListOf<MovieItem>()
            val itemsArray = dataObj.optJSONArray("items")
            if (itemsArray != null) {
                for (i in 0 until itemsArray.length()) {
                    val elem = itemsArray.optJSONObject(i) ?: continue
                    val subjectObj = elem.optJSONObject("subject") ?: elem.optJSONObject("info") ?: elem
                    val movie = parseBffMovieItem(subjectObj, defaultDeepLink = elem.optString("deepLink"))
                    if (movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                        items.add(movie)
                    }
                }
            }
            if (items.isEmpty()) {
                val subjectList = dataObj.optJSONArray("subjectList") ?: JSONArray()
                for (i in 0 until subjectList.length()) {
                    val sObj = subjectList.optJSONObject(i) ?: continue
                    val movie = parseBffMovieItem(sObj)
                    if (movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                        items.add(movie)
                    }
                }
            }
            val pager = dataObj.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", items.isNotEmpty()) ?: (items.size >= perPage)
            Pair(items, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing trending/v2", e)
            Pair(emptyList(), false)
        }
    }

    // 4) Infinite Shorts Grid (POST shorts/most-trending)
    suspend fun fetchShortsMostTrending(
        page: Int,
        sessionId: String,
        perPage: Int = 8
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("deepLink", "")
            put("immersiveRecType", 0)
            put("page", page.toString())
            put("perPage", perPage)
            put("postId", "")
            put("sessionId", sessionId)
            put("tabId", 0)
            put("userPrefer", "")
        }.toString()

        val jsonStr = executeRequest(
            method = "POST",
            endpoint = "shorts/most-trending",
            jsonBody = bodyJson
        ) ?: return@withContext Pair(emptyList(), false)

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext Pair(emptyList(), false)
            val itemsArray = dataObj.optJSONArray("items") ?: JSONArray()
            val list = mutableListOf<MovieItem>()
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val nestedSubj = obj.optJSONObject("subject")
                if (nestedSubj != null) {
                    val movie = parseBffMovieItem(
                        nestedSubj,
                        isShortCategory = false,
                        defaultDeepLink = obj.optString("deepLink")
                    )
                    if (movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                        list.add(movie)
                    }
                } else {
                    val subjectId = obj.optString("subjectId").ifBlank { obj.optString("postId") }
                    val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
                    val coverObj = obj.optJSONObject("cover")
                    val coverUrl = coverObj?.optString("url")
                        ?.ifBlank { obj.optString("coverUrl") }
                        ?: obj.optString("cover")
                    val viewCount = obj.optLong("viewCount", 0L)
                    val cornerText = obj.optString("corner").ifBlank {
                        if (viewCount > 0) formatViewCount(viewCount) else ""
                    }
                    val directUrl = obj.optJSONObject("videoAddress")?.optString("url")
                        ?.ifBlank { obj.optString("videoUrl") }
                        ?: ""
                    val rawSt = obj.optInt("subjectType", 0)
                    val st = if (rawSt > 0) rawSt else 7
                    if (coverUrl.isNotBlank()) {
                        list.add(
                            MovieItem(
                                id = subjectId,
                                title = title,
                                coverUrl = coverUrl,
                                backdropUrl = coverUrl,
                                corner = cornerText,
                                detailPath = obj.optString("detailPath"),
                                directUrl = directUrl,
                                isShort = st == 7,
                                isSeries = true,
                                subjectType = st,
                                coverWidth = coverObj?.optInt("width", 540) ?: 540,
                                coverHeight = coverObj?.optInt("height", 720) ?: 720,
                                deepLink = obj.optString("deepLink")
                            )
                        )
                    }
                }
            }
            val pager = dataObj.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", list.isNotEmpty()) ?: (list.isNotEmpty())
            Pair(list, hasMore)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing shorts/most-trending", e)
            Pair(emptyList(), false)
        }
    }

    // 5) Sub-Tabs & Category / Unknown Collection Grid (POST subject-api/genre-top)
    suspend fun fetchGenreTop(
        categoryType: String,
        page: Int = 1,
        perPage: Int = 10
    ): GenreTopPageResult = withContext(Dispatchers.IO) {
        if (categoryType.isBlank()) return@withContext GenreTopPageResult()
        val cacheKey = "$categoryType:$page:$perPage"
        genreTopCache[cacheKey]?.let { return@withContext it }

        val bodyJson = JSONObject().apply {
            put("type", categoryType)
            put("page", page)
            put("perPage", perPage)
        }.toString()

        val jsonStr = executeRequest(
            method = "POST",
            endpoint = "subject-api/genre-top",
            jsonBody = bodyJson
        ) ?: return@withContext GenreTopPageResult(isSuccess = false)

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext GenreTopPageResult(isSuccess = false)
            val desc = dataObj.optString("desc").trim()
            val listArr = dataObj.optJSONArray("list") ?: dataObj.optJSONArray("items") ?: JSONArray()
            val items = mutableListOf<MovieItem>()
            for (i in 0 until listArr.length()) {
                val elem = listArr.optJSONObject(i) ?: continue
                val infoObj = elem.optJSONObject("info") ?: elem.optJSONObject("subject") ?: elem
                val movie = parseBffMovieItem(infoObj, defaultDeepLink = elem.optString("deepLink"))
                if (movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                    items.add(movie)
                }
            }
            val pager = dataObj.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", items.size >= perPage) ?: (items.size >= perPage)
            val res = GenreTopPageResult(
                desc = desc,
                items = items,
                hasMore = hasMore,
                isSuccess = true
            )
            if (res.items.isNotEmpty()) {
                if (genreTopCache.size >= 60) genreTopCache.clear()
                genreTopCache[cacheKey] = res
            }
            res
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing genre-top for $categoryType", e)
            GenreTopPageResult(isSuccess = false)
        }
    }

    // 6) Section "All >" Ranking List Page (GET tab/ranking-list)
    suspend fun fetchTabRankingList(
        tabId: String,
        rankingListId: String,
        categoryType: String = "",
        page: Int = 1,
        perPage: Int = 12
    ): RankingListPageResult = withContext(Dispatchers.IO) {
        val cacheKey = "$tabId:$rankingListId:$categoryType:$page:$perPage"
        tabRankingListCache[cacheKey]?.let { return@withContext it }

        val query = linkedMapOf(
            "tabId" to tabId,
            "categoryType" to categoryType,
            "page" to page.toString(),
            "perPage" to perPage.toString(),
            "rankingListId" to rankingListId
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "tab/ranking-list",
            queryParams = query
        ) ?: return@withContext RankingListPageResult(isSuccess = false)

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext RankingListPageResult(isSuccess = false)
            val title = dataObj.optString("title").trim()
            val currentCategory = dataObj.optString("currentCategoryType")
            val catArray = dataObj.optJSONArray("categoryList") ?: JSONArray()
            val categories = mutableListOf<RankingCategoryTab>()
            for (i in 0 until catArray.length()) {
                val cObj = catArray.optJSONObject(i) ?: continue
                val cName = cObj.optString("name").trim()
                val cType = cObj.optString("type")
                if (cName.isNotBlank()) {
                    categories.add(RankingCategoryTab(name = cName, type = cType))
                }
            }
            val subjectsArray = dataObj.optJSONArray("subjects") ?: JSONArray()
            val subjects = parseSubjectArray(subjectsArray, isShortCategory = false)
            val pager = dataObj.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", subjects.size >= perPage) ?: (subjects.size >= perPage)
            val nextPage = pager?.optInt("nextPage", page + 1) ?: (page + 1)
            val res = RankingListPageResult(
                title = title,
                categories = categories,
                currentCategoryType = currentCategory,
                subjects = subjects,
                hasMore = hasMore,
                nextPage = nextPage,
                isSuccess = true
            )
            if (res.subjects.isNotEmpty()) {
                if (tabRankingListCache.size >= 60) tabRankingListCache.clear()
                tabRankingListCache[cacheKey] = res
            }
            res
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing tab/ranking-list", e)
            RankingListPageResult(isSuccess = false)
        }
    }

    // 6b) Inline Multi-Tab Ranking Sub-Tab Data (GET tab-operating-ranklistmulti)
    suspend fun fetchOperatingRankListMulti(
        opId: String,
        categoryId: String,
        isShortTab: Boolean = false
    ): List<MovieItem> = withContext(Dispatchers.IO) {
        if (opId.isBlank() || categoryId.isBlank()) return@withContext emptyList()
        val cacheKey = "$opId:$categoryId:$isShortTab"
        rankListMultiCache[cacheKey]?.let { return@withContext it }

        val query = linkedMapOf(
            "opId" to opId,
            "categoryId" to categoryId
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "tab-operating-ranklistmulti",
            queryParams = query,
            clientStatus = "0"
        ) ?: return@withContext emptyList()

        val items = parseOperatingRankListMultiResponse(jsonStr, isShortTab = isShortTab)
        if (items.isNotEmpty()) {
            if (rankListMultiCache.size >= 60) rankListMultiCache.clear()
            rankListMultiCache[cacheKey] = items
        }
        items
    }

    internal fun parseOperatingRankListMultiResponse(
        jsonStr: String,
        isShortTab: Boolean = false
    ): List<MovieItem> {
        return try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return emptyList()
            val subjectsArr = dataObj.optJSONArray("subjects")
                ?: dataObj.optJSONArray("items")
                ?: JSONArray()
            val items = parseSubjectArray(subjectsArr, isShortCategory = false).toMutableList()
            val moreCard = parseMoreCard(dataObj.optJSONObject("more"))
            if (moreCard != null && items.none { it.title.isBlank() }) {
                items.add(moreCard)
            }
            items
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing tab-operating-ranklistmulti", e)
            emptyList()
        }
    }

    private val staffInfoCache = ConcurrentHashMap<String, StaffProfileInfo>()
    private val staffSubjectPageCache = ConcurrentHashMap<String, StaffSubjectListResult>()

    fun getCachedStaffInfo(staffId: String): StaffProfileInfo? = staffInfoCache[staffId]

    fun getCachedStaffSubjects(
        staffId: String,
        start: Int = 1,
        end: Int = 15
    ): StaffSubjectListResult? = staffSubjectPageCache["$staffId:$start:$end"]

    // 7) Star / Actor Profile Details (GET subject-api/staff-info)
    suspend fun fetchStaffInfo(staffId: String): StaffProfileInfo? = withContext(Dispatchers.IO) {
        if (staffId.isBlank()) return@withContext null
        staffInfoCache[staffId]?.let { return@withContext it }
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "subject-api/staff-info",
            queryParams = mapOf("staffId" to staffId)
        ) ?: return@withContext null

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext null
            val typesArr = dataObj.optJSONArray("staffTypes") ?: JSONArray()
            val types = mutableListOf<String>()
            for (i in 0 until typesArr.length()) {
                val tObj = typesArr.optJSONObject(i) ?: continue
                val name = tObj.optString("name").trim()
                if (name.isNotBlank()) types.add(name)
            }
            val parsed = StaffProfileInfo(
                staffId = dataObj.optString("staffId").ifBlank { staffId },
                name = dataObj.optString("name").trim(),
                avatarUrl = dataObj.optString("avatarUrl"),
                description = dataObj.optString("description").trim(),
                staffTypes = types,
                subjectNum = dataObj.optInt("subjectNum", 0)
            )
            if (staffInfoCache.size > 40) staffInfoCache.clear()
            staffInfoCache[staffId] = parsed
            parsed
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing staff-info for $staffId", e)
            null
        }
    }

    // 8) Star Filmography List (GET subject-api/staff-subject-list)
    suspend fun fetchStaffSubjectList(
        staffId: String,
        start: Int = 1,
        end: Int = 15
    ): StaffSubjectListResult = withContext(Dispatchers.IO) {
        if (staffId.isBlank()) return@withContext StaffSubjectListResult()
        val cacheKey = "$staffId:$start:$end"
        staffSubjectPageCache[cacheKey]?.let { return@withContext it }
        val query = linkedMapOf(
            "staffId" to staffId,
            "start" to start.toString(),
            "end" to end.toString(),
            "pagerMode" to "1"
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "subject-api/staff-subject-list",
            queryParams = query
        ) ?: return@withContext StaffSubjectListResult(isSuccess = false)

        try {
            val root = JSONObject(jsonStr)
            val dataObj = root.optJSONObject("data") ?: return@withContext StaffSubjectListResult(isSuccess = false)
            val itemsArray = dataObj.optJSONArray("items") ?: dataObj.optJSONArray("subjects") ?: JSONArray()
            val items = parseSubjectArray(itemsArray, isShortCategory = false)
            val pager = dataObj.optJSONObject("pager")
            val totalCount = pager?.optInt("totalCount", 0) ?: 0
            val hasMore = pager?.optBoolean("hasMore", items.isNotEmpty()) ?: false
            val parsed = StaffSubjectListResult(
                items = items,
                hasMore = hasMore,
                totalCount = totalCount,
                isSuccess = true
            )
            if (parsed.items.isNotEmpty()) {
                if (staffSubjectPageCache.size > 60) staffSubjectPageCache.clear()
                staffSubjectPageCache[cacheKey] = parsed
            }
            parsed
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing staff-subject-list for $staffId", e)
            StaffSubjectListResult(isSuccess = false)
        }
    }

    // 9) Search Suggestions (GET subject-api/search-suggest)
    suspend fun fetchSearchSuggestions(
        keyword: String,
        perPage: Int = 20
    ): List<String> = withContext(Dispatchers.IO) {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val query = linkedMapOf(
            "keyword" to trimmed,
            "perPage" to perPage.toString(),
            "resultMode" to "2"
        )
        val jsonStr = executeRequest(
            method = "GET",
            endpoint = "subject-api/search-suggest",
            queryParams = query,
            clientStatus = "0",
            familyMode = "0"
        ) ?: return@withContext emptyList()

        parseSearchSuggestionsResponse(jsonStr)
    }

    internal fun parseSearchSuggestionsResponse(jsonStr: String): List<String> {
        return try {
            val root = JSONObject(jsonStr)
            if (root.optInt("code", 0) != 0) return emptyList()
            val dataObj = root.optJSONObject("data") ?: return emptyList()
            val items = dataObj.optJSONArray("items") ?: return emptyList()
            val suggestions = mutableListOf<String>()
            val seen = HashSet<String>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val word = listOf(
                    if (item.isNull("word")) "" else item.optString("word"),
                    item.optJSONObject("subject")?.optString("title").orEmpty(),
                    item.optJSONObject("subject")?.optString("name").orEmpty(),
                    item.optJSONObject("staff")?.optString("name").orEmpty()
                ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
                if (word.isNotBlank() && seen.add(word.lowercase())) {
                    suggestions.add(word)
                }
            }
            suggestions
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing search-suggest response", e)
            emptyList()
        }
    }

    // 10) Search Results V2 (POST subject-api/search/v2)
    suspend fun searchV2(
        keyword: String,
        tab: MovieBoxSearchTab = MovieBoxSearchTab.ALL,
        page: Int = 1,
        perPage: Int = 20
    ): MobileBffSearchPageResult = withContext(Dispatchers.IO) {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return@withContext MobileBffSearchPageResult(isSuccess = false)
        val bodyJson = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
            put("keyword", trimmed)
            put("tabId", tab.apiTabId)
        }.toString()

        val jsonStr = executeRequest(
            method = "POST",
            endpoint = "subject-api/search/v2",
            jsonBody = bodyJson,
            clientStatus = "1",
            familyMode = "0"
        ) ?: return@withContext MobileBffSearchPageResult(isSuccess = false)

        parseSearchV2Response(jsonStr)
    }

    internal fun parseSearchV2Response(jsonStr: String): MobileBffSearchPageResult {
        return try {
            val root = JSONObject(jsonStr)
            if (root.optInt("code", 0) != 0) {
                return MobileBffSearchPageResult(isSuccess = false)
            }
            val dataObj = root.optJSONObject("data")
                ?: return MobileBffSearchPageResult(isSuccess = false)

            val items = mutableListOf<MovieItem>()
            val seenKeys = HashSet<String>()

            fun appendSubjectArray(arr: JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val sObj = arr.optJSONObject(i) ?: continue
                    val movie = parseBffMovieItem(sObj, isShortCategory = false)
                    if (movie.title.isNotBlank() || movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                        val key = "subj_${movie.id.ifBlank { movie.title }}"
                        if (seenKeys.add(key)) {
                            items.add(movie)
                        }
                    }
                }
            }

            fun appendStaffArray(arr: JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val stObj = arr.optJSONObject(i) ?: continue
                    val staffId = stObj.optString("staffId").ifBlank { stObj.optString("id") }.trim()
                    val name = stObj.optString("name").trim()
                    if (staffId.isBlank() || name.isBlank()) continue
                    val avatarUrl = if (stObj.isNull("avatarUrl")) "" else stObj.optString("avatarUrl").trim()
                    val desc = if (stObj.isNull("description")) "" else stObj.optString("description").trim()
                    val subjectNum = stObj.optInt("subjectNum", 0)
                    val typesArr = stObj.optJSONArray("staffTypes")
                    val roleNames = mutableListOf<String>()
                    if (typesArr != null) {
                        for (t in 0 until typesArr.length()) {
                            val role = typesArr.optJSONObject(t)?.optString("name")?.trim().orEmpty()
                            if (role.isNotBlank()) roleNames.add(role)
                        }
                    }
                    val key = "staff_$staffId"
                    if (seenKeys.add(key)) {
                        items.add(
                            MovieItem(
                                id = staffId,
                                title = name,
                                description = desc,
                                coverUrl = avatarUrl,
                                backdropUrl = avatarUrl,
                                genre = roleNames.joinToString(", ").ifBlank { "Star" },
                                corner = if (subjectNum > 0) "$subjectNum works" else "Star",
                                source = "staff",
                                subjectType = 0,
                                isSeries = false,
                                isShort = false
                            )
                        )
                    }
                }
            }

            val resultsArr = dataObj.optJSONArray("results")
            if (resultsArr != null) {
                for (rIdx in 0 until resultsArr.length()) {
                    val group = resultsArr.optJSONObject(rIdx) ?: continue
                    appendSubjectArray(group.optJSONArray("subjects") ?: group.optJSONArray("items"))
                    appendStaffArray(group.optJSONArray("staffs"))
                }
            } else {
                appendSubjectArray(dataObj.optJSONArray("subjects") ?: dataObj.optJSONArray("items"))
                appendStaffArray(dataObj.optJSONArray("staffs"))
            }

            val pager = dataObj.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", false) ?: false

            MobileBffSearchPageResult(
                items = items,
                hasMore = hasMore,
                isSuccess = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing search/v2 response", e)
            MobileBffSearchPageResult(isSuccess = false)
        }
    }

    internal fun parseOperatingResponse(
        jsonString: String,
        tab: MovieBoxBffTab
    ): MobileBffOperatingPageResult {
        return try {
            val root = JSONObject(jsonString)
            val dataObj = root.optJSONObject("data")
                ?: return MobileBffOperatingPageResult(isSuccess = false)
            val hasMore = dataObj.optBoolean("hasMore", false)
            val version = dataObj.optString("version")
            val itemsArray = dataObj.optJSONArray("items")
                ?: dataObj.optJSONArray("operatingList")
                ?: JSONArray()

            val banners = mutableListOf<HeroBanner>()
            val blocks = mutableListOf<MobileBffBlock>()
            val isShortsTab = tab == MovieBoxBffTab.SHORTS

            for (i in 0 until itemsArray.length()) {
                val opObj = itemsArray.optJSONObject(i) ?: continue
                val type = opObj.optString("type").trim().uppercase()
                val title = cleanTitle(opObj.optString("title"))
                val opId = opObj.optString("opId", opObj.optString("id", "$i"))
                val playListData = opObj.optJSONObject("playListData")
                val customData = opObj.optJSONObject("customData")
                val rankData = opObj.optJSONObject("rankingListData")
                val rankingObj = opObj.optJSONObject("rankingData")
                val blockDeepLink = resolveValidDeepLink(
                    opObj.optString("deepLink"),
                    opObj.optJSONObject("more")?.optString("deepLink"),
                    opObj.optString("moreDeepLink"),
                    playListData?.optString("deepLink"),
                    playListData?.optJSONObject("more")?.optString("deepLink"),
                    customData?.optString("deepLink"),
                    customData?.optJSONObject("more")?.optString("deepLink"),
                    rankingObj?.optString("deepLink"),
                    rankingObj?.optJSONObject("more")?.optString("deepLink")
                )
                val genreTopId = opObj.optString("genreTopId")
                    .ifBlank { playListData?.optString("genreTopId") ?: "" }
                    .ifBlank { rankingObj?.optString("genreTopId") ?: "" }
                val rowRankingListId = opObj.optString("rankingListId")
                    .ifBlank { playListData?.optString("rankingListId") ?: "" }
                    .ifBlank { rankingObj?.optString("rankingListId") ?: "" }

                when (type) {
                    "BANNER" -> {
                        val bannerObj = opObj.optJSONObject("banner")
                        val bannerArr = bannerObj?.optJSONArray("banners")
                            ?: bannerObj?.optJSONArray("items")
                            ?: JSONArray()
                        for (bIdx in 0 until bannerArr.length()) {
                            val bItem = bannerArr.optJSONObject(bIdx) ?: continue
                            val parsedBanner = parseBannerItem(
                                bItem = bItem,
                                bIndex = bIdx,
                                isShortTab = isShortsTab,
                                operatingTabId = tab.operatingTabId
                            )
                            val rawBannerType = bItem.optString("type").trim().uppercase()
                            val rawBannerBiz = bItem.optString("bizType").trim().uppercase()
                            val rawBannerAction = bItem.optString("actionType").trim().uppercase()
                            val isExplicitAdSlide = bItem.optBoolean("isAd", false) ||
                                bItem.optBoolean("ad", false) ||
                                bItem.optString("adId").isNotBlank() ||
                                bItem.optString("adType").isNotBlank() ||
                                bItem.optString("adUnitId").isNotBlank() ||
                                rawBannerType.contains("AD") ||
                                rawBannerType.contains("PROMO") ||
                                rawBannerType.contains("WEB") ||
                                rawBannerType.contains("POST") ||
                                rawBannerType.contains("INVITE") ||
                                rawBannerType.contains("ACTIVITY") ||
                                rawBannerType.contains("GAME") ||
                                rawBannerType.contains("VIP") ||
                                rawBannerType.contains("PREMIUM") ||
                                rawBannerBiz.contains("AD") ||
                                rawBannerAction.contains("WEB") ||
                                rawBannerAction.contains("EXTERNAL") ||
                                rawBannerAction.contains("BROWSER")
                            val hasArtwork = parsedBanner.backdropUrl.isNotBlank() || parsedBanner.posterUrl.isNotBlank()
                            val hasMediaIdentity = parsedBanner.subjectId.isNotBlank() || parsedBanner.detailPath.isNotBlank()
                            val hasRealNavigableEntity = hasMediaIdentity ||
                                parsedBanner.embeddedSubjects.isNotEmpty() ||
                                parsedBanner.rankingListId.isNotBlank() ||
                                parsedBanner.staffId.isNotBlank()
                            val lowerBannerTitle = parsedBanner.title.lowercase()
                            val lowerBannerDl = parsedBanner.deepLink.lowercase()
                            val looksLikePromoOrUnknown = lowerBannerDl.contains("http://") ||
                                lowerBannerDl.contains("https://") ||
                                lowerBannerDl.contains("/web") ||
                                lowerBannerDl.contains("%2fweb") ||
                                lowerBannerDl.contains("/post") ||
                                lowerBannerDl.contains("reward") ||
                                lowerBannerDl.contains("invite") ||
                                lowerBannerDl.contains("premium") ||
                                lowerBannerDl.contains("vip") ||
                                lowerBannerDl.contains("telegram") ||
                                lowerBannerDl.contains("whatsapp") ||
                                lowerBannerDl.contains("download") ||
                                lowerBannerTitle.contains("year-end") ||
                                lowerBannerTitle.contains("savings") ||
                                lowerBannerTitle.contains("premium") ||
                                lowerBannerTitle.contains("subscribe") ||
                                lowerBannerTitle.contains("download app") ||
                                lowerBannerTitle.contains("join now") ||
                                lowerBannerTitle.contains("telegram") ||
                                lowerBannerTitle.contains("whatsapp") ||
                                lowerBannerTitle.contains("giveaway") ||
                                lowerBannerTitle.contains("claim now") ||
                                lowerBannerTitle.contains("refer & earn") ||
                                lowerBannerTitle.contains("cashback") ||
                                lowerBannerTitle.contains("bonus") ||
                                lowerBannerTitle.contains("vip")
                            val isLiveSlide = parsedBanner.subjectType == 9 ||
                                parsedBanner.corner.trim().equals("LIVE", ignoreCase = true)
                            val isNonMediaOrPromo = isExplicitAdSlide ||
                                isPromoOrAdEntry(
                                    title = parsedBanner.title,
                                    deepLink = parsedBanner.deepLink
                                ) ||
                                !hasArtwork ||
                                parsedBanner.title.isBlank() ||
                                (!hasRealNavigableEntity && looksLikePromoOrUnknown) ||
                                !hasRealNavigableEntity ||
                                isLiveSlide
                            if (!isNonMediaOrPromo) {
                                banners.add(parsedBanner)
                            }
                        }
                    }

                    "FILTER" -> {
                        val filterItemsArr = opObj.optJSONArray("filters")
                            ?: opObj.optJSONArray("filterItems")
                            ?: opObj.optJSONArray("categories")
                            ?: opObj.optJSONArray("items")
                            ?: opObj.optJSONArray("groups")
                            ?: opObj.optJSONArray("tags")
                            ?: opObj.optJSONArray("tabs")
                            ?: customData?.optJSONArray("items")
                            ?: customData?.optJSONArray("filters")
                            ?: JSONArray()
                        val parsedFilters = parseFilterChipsArray(filterItemsArr, opId)
                        if (parsedFilters.isNotEmpty()) {
                            blocks.add(
                                MobileBffBlock.FilterBarBlock(
                                    blockId = "filter_${opId}_$i",
                                    filters = parsedFilters,
                                    title = title.ifBlank { "Categories" }
                                )
                            )
                        }
                    }

                    "RANKING_LIST_MULTI_TAB" -> {
                        val rankingListId = rankData?.optString("rankingListId")
                            ?.ifBlank { opObj.optString("rankingListId") }
                            ?: opId
                        val rankDeepLink = resolveValidDeepLink(
                            blockDeepLink,
                            rankData?.optString("deepLink"),
                            rankData?.optJSONObject("more")?.optString("deepLink")
                        )
                        val rankTitle = title.ifBlank {
                            cleanTitle(rankData?.optString("title") ?: "")
                        }
                        val subItemsArr = rankData?.optJSONArray("items") ?: JSONArray()
                        val subTabs = mutableListOf<MultiTabRankingSubTab>()
                        for (tIdx in 0 until subItemsArr.length()) {
                            val tObj = subItemsArr.optJSONObject(tIdx) ?: continue
                            val subTitle = tObj.optString("title")
                                .ifBlank { tObj.optString("name") }
                                .trim()
                            val catId = tObj.optString("categoryId")
                                .ifBlank { tObj.optString("type") }
                                .ifBlank { tObj.optString("id") }
                            val subjects = parseSubjectArray(
                                tObj.optJSONArray("subjects") ?: JSONArray(),
                                isShortCategory = false
                            ).toMutableList()
                            val subMoreCard = parseMoreCard(tObj.optJSONObject("more"))
                            if (subMoreCard != null && subjects.none { it.title.isBlank() }) {
                                subjects.add(subMoreCard)
                            }
                            if (subTitle.isNotBlank()) {
                                subTabs.add(
                                    MultiTabRankingSubTab(
                                        categoryId = catId,
                                        title = subTitle,
                                        subjects = subjects
                                    )
                                )
                            }
                        }
                        if (subTabs.isNotEmpty()) {
                            blocks.add(
                                MobileBffBlock.MultiTabRankingUiBlock(
                                    blockId = "ranking_multi_${opId}_$i",
                                    ranking = MultiTabRankingBlock(
                                        id = opId,
                                        title = rankTitle,
                                        rankingListId = rankingListId,
                                        deepLink = rankDeepLink,
                                        tabId = tab.operatingTabId,
                                        tabs = subTabs
                                    )
                                )
                            )
                        }
                    }

                    "SUBJECTS_MOVIE", "SUBJECTS_TV", "PLAY_LIST", "APPOINTMENT_LIST" -> {
                        val subjectsArr = opObj.optJSONArray("subjects")
                            ?: playListData?.optJSONArray("subjects")
                            ?: playListData?.optJSONArray("items")
                            ?: opObj.optJSONArray("subjectList")
                            ?: JSONArray()
                        val resolvedTitle = title
                            .ifBlank { cleanTitle(playListData?.optString("label") ?: "") }
                        val isComingSoonSection = type == "APPOINTMENT_LIST" ||
                            resolvedTitle.contains("Coming Soon", ignoreCase = true)
                        val movies = parseSubjectArray(
                            subjectsArr,
                            isShortCategory = false,
                            isComingSoonSection = isComingSoonSection
                        )
                            .filterNot { it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true) }
                        if (movies.isNotEmpty()) {
                            blocks.add(
                                MobileBffBlock.CarouselSectionBlock(
                                    blockId = "sec_${type}_${opId}_$i",
                                    section = CategorySection(
                                        id = opId,
                                        title = resolvedTitle,
                                        type = type,
                                        items = movies,
                                        genreTopId = genreTopId,
                                        detailPath = opObj.optString("detailPath"),
                                        opId = opId,
                                        deepLink = blockDeepLink,
                                        rankingListId = rowRankingListId
                                    )
                                )
                            )
                        }
                    }

                    "CUSTOM" -> {
                        val rowCount = customData?.optInt("rowCount", 1)?.coerceAtLeast(1) ?: 1
                        val customItemsArr = customData?.optJSONArray("items")
                            ?: customData?.optJSONArray("filters")
                            ?: opObj.optJSONArray("items")
                            ?: opObj.optJSONArray("filters")
                            ?: opObj.optJSONArray("categories")
                            ?: opObj.optJSONArray("groups")
                            ?: opObj.optJSONArray("icons")
                            ?: JSONArray()
                        val parsedCustomItems = mutableListOf<CustomCollectionItem>()
                        for (cIdx in 0 until customItemsArr.length()) {
                            val cObj = customItemsArr.optJSONObject(cIdx) ?: continue
                            val cSubjectObj = cObj.optJSONObject("subject")
                            val cDeepLink = cObj.optString("deepLink")
                                .ifBlank { cObj.optString("url") }
                                .ifBlank { cObj.optString("link") }
                                .trim()
                            val cSubjectId = cObj.optString("subjectId")
                            val (cImg, cImgW, cImgH) = extractFlexibleImage(cObj)
                            val parsedSubject = when {
                                cSubjectObj != null -> parseBffMovieItem(
                                    cSubjectObj,
                                    isShortCategory = false,
                                    defaultDeepLink = cDeepLink
                                )
                                cSubjectId.isNotBlank() && (cDeepLink.isBlank() || cDeepLink.contains("/movie/detail", ignoreCase = true)) -> {
                                    MovieItem(
                                        id = cSubjectId,
                                        title = extractFlexibleTitle(cObj),
                                        coverUrl = cImg,
                                        backdropUrl = cImg,
                                        deepLink = cDeepLink
                                    )
                                }
                                else -> null
                            }
                            if (parsedSubject != null &&
                                (parsedSubject.isLive || parsedSubject.corner.trim().equals("LIVE", ignoreCase = true))
                            ) {
                                continue
                            }
                            val resolvedImg = cImg.ifBlank { parsedSubject?.coverUrl.orEmpty() }
                            val rawWrapperTitle = extractFlexibleTitle(cObj)
                            val cTitle = rawWrapperTitle.ifBlank {
                                if (cImg.isBlank()) parsedSubject?.title.orEmpty() else ""
                            }
                            val cId = cObj.optString("id")
                                .ifBlank { cSubjectId }
                                .ifBlank { parsedSubject?.id ?: "${opId}_$cIdx" }
                            val isCategoryLikeBlock = title.contains("Categor", ignoreCase = true) ||
                                title.contains("Genre", ignoreCase = true) ||
                                title.contains("Filter", ignoreCase = true)
                            val allowItem = !isPromoOrAdEntry(cTitle.ifBlank { parsedSubject?.title.orEmpty() }, cDeepLink) &&
                                (resolvedImg.isNotBlank() || (isCategoryLikeBlock && cTitle.isNotBlank()))
                            if (allowItem) {
                                parsedCustomItems.add(
                                    CustomCollectionItem(
                                        id = cId,
                                        title = cTitle,
                                        imageUrl = resolvedImg,
                                        deepLink = cDeepLink,
                                        subject = parsedSubject,
                                        rowCount = cObj.optInt("rowCount", rowCount),
                                        imageWidth = cImgW,
                                        imageHeight = cImgH
                                    )
                                )
                            }
                        }
                        if (parsedCustomItems.isNotEmpty()) {
                            blocks.add(
                                MobileBffBlock.CustomGridBlock(
                                    blockId = "custom_${opId}_$i",
                                    title = title,
                                    deepLink = blockDeepLink,
                                    rowCount = rowCount,
                                    items = parsedCustomItems
                                )
                            )
                        }
                    }

                    "SINGLE_IMAGE", "SPORT_LIVE" -> {
                        // Promotional / ad banners and LIVE-tagged card rows are intentionally omitted
                    }

                    else -> {
                        val fallbackArr = opObj.optJSONArray("subjects")
                            ?: opObj.optJSONArray("verticalStyleSubjects")
                            ?: opObj.optJSONArray("postData")
                            ?: opObj.optJSONArray("subjectList")
                            ?: opObj.optJSONArray("rankings")
                            ?: opObj.optJSONArray("items")
                            ?: playListData?.optJSONArray("subjects")
                            ?: playListData?.optJSONArray("items")
                            ?: rankingObj?.optJSONArray("subjects")
                            ?: JSONArray()
                        val movies = parseSubjectArray(fallbackArr, isShortCategory = false)
                            .filterNot { it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true) }
                        if (movies.isNotEmpty()) {
                            blocks.add(
                                MobileBffBlock.CarouselSectionBlock(
                                    blockId = "other_${opId}_$i",
                                    section = CategorySection(
                                        id = opId,
                                        title = title,
                                        type = type,
                                        items = movies,
                                        genreTopId = genreTopId,
                                        deepLink = blockDeepLink,
                                        rankingListId = rowRankingListId
                                    )
                                )
                            )
                        } else {
                            // Try customData.items / filters / categories / groups / icons / tags as a custom strip or filter row
                            val altItems = customData?.optJSONArray("items")
                                ?: customData?.optJSONArray("filters")
                                ?: opObj.optJSONArray("filters")
                                ?: opObj.optJSONArray("filterItems")
                                ?: opObj.optJSONArray("categories")
                                ?: opObj.optJSONArray("groups")
                                ?: opObj.optJSONArray("icons")
                                ?: opObj.optJSONArray("tags")
                                ?: opObj.optJSONArray("items")
                            if (altItems != null && altItems.length() > 0) {
                                val looksLikeFilter = type.contains("FILTER", ignoreCase = true) ||
                                    type.contains("CATEGORY", ignoreCase = true) ||
                                    type.contains("GENRE", ignoreCase = true) ||
                                    type.contains("TAG", ignoreCase = true) ||
                                    title.contains("Categor", ignoreCase = true) ||
                                    title.contains("Genre", ignoreCase = true)
                                if (looksLikeFilter) {
                                    val parsedFilters = parseFilterChipsArray(altItems, opId)
                                    if (parsedFilters.isNotEmpty()) {
                                        blocks.add(
                                            MobileBffBlock.FilterBarBlock(
                                                blockId = "other_filter_${opId}_$i",
                                                filters = parsedFilters,
                                                title = title.ifBlank { "Categories" }
                                            )
                                        )
                                    }
                                } else {
                                    val parsedAlt = mutableListOf<CustomCollectionItem>()
                                    for (aIdx in 0 until altItems.length()) {
                                        val aObj = altItems.optJSONObject(aIdx) ?: continue
                                        val aSubjObj = aObj.optJSONObject("subject")
                                        val aDeepLink = aObj.optString("deepLink")
                                            .ifBlank { aObj.optString("url") }
                                            .ifBlank { aObj.optString("link") }
                                            .trim()
                                        val parsedSubj = aSubjObj?.let { parseBffMovieItem(it, isShortCategory = false, defaultDeepLink = aDeepLink) }
                                        if (parsedSubj != null &&
                                            (parsedSubj.isLive || parsedSubj.corner.trim().equals("LIVE", ignoreCase = true))
                                        ) {
                                            continue
                                        }
                                        val (aImg, aImgW, aImgH) = extractFlexibleImage(aObj)
                                        val resolvedImg = aImg.ifBlank { parsedSubj?.coverUrl.orEmpty() }
                                        val rawAltTitle = extractFlexibleTitle(aObj)
                                        val aTitle = rawAltTitle.ifBlank {
                                            if (aImg.isBlank()) parsedSubj?.title.orEmpty() else ""
                                        }
                                        if (!isPromoOrAdEntry(aTitle.ifBlank { parsedSubj?.title.orEmpty() }, aDeepLink) &&
                                            (resolvedImg.isNotBlank() || aTitle.isNotBlank())
                                        ) {
                                            parsedAlt.add(
                                                CustomCollectionItem(
                                                    id = aObj.optString("id").ifBlank { parsedSubj?.id ?: "${opId}_alt_$aIdx" },
                                                    title = aTitle,
                                                    imageUrl = resolvedImg,
                                                    deepLink = aDeepLink,
                                                    subject = parsedSubj,
                                                    imageWidth = aImgW,
                                                    imageHeight = aImgH
                                                )
                                            )
                                        }
                                    }
                                    if (parsedAlt.isNotEmpty()) {
                                        blocks.add(
                                            MobileBffBlock.CustomGridBlock(
                                                blockId = "other_custom_${opId}_$i",
                                                title = title,
                                                deepLink = blockDeepLink,
                                                rowCount = 1,
                                                items = parsedAlt
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MobileBffOperatingPageResult(
                banners = banners,
                blocks = blocks,
                version = version,
                hasMore = hasMore,
                isSuccess = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing operating page response for ${tab.label}", e)
            MobileBffOperatingPageResult(isSuccess = false)
        }
    }

    private fun parseBannerItem(
        bItem: JSONObject,
        bIndex: Int,
        isShortTab: Boolean,
        operatingTabId: String = "0"
    ): HeroBanner {
        val bSubject = bItem.optJSONObject("subject")
        val bCustomData = bItem.optJSONObject("customData")
        val bImage = bItem.optJSONObject("image")
            ?: bItem.optJSONObject("cover")
            ?: bItem.optJSONObject("banner")

        val embeddedSubjectsArr = bItem.optJSONArray("subjects")
            ?: bItem.optJSONArray("subjectList")
            ?: bCustomData?.optJSONArray("subjects")
        val embeddedSubjects = if (embeddedSubjectsArr != null && embeddedSubjectsArr.length() > 0) {
            parseSubjectArray(embeddedSubjectsArr, isShortCategory = isShortTab)
                .filterNot { it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true) }
        } else {
            emptyList()
        }

        val bannerTitle = listOfNotNull(
            bItem.optString("title").takeIf { it.isNotBlank() },
            bItem.optString("name").takeIf { it.isNotBlank() },
            bItem.optString("content").takeIf { it.isNotBlank() },
            bSubject?.optString("title")?.takeIf { it.isNotBlank() },
            bCustomData?.optString("title")?.takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty().trim()

        val backdropUrl = listOfNotNull(
            bImage?.optString("url")?.takeIf { it.isNotBlank() },
            bSubject?.optJSONObject("stills")?.optString("url")?.takeIf { it.isNotBlank() },
            bSubject?.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() },
            bItem.optString("coverUrl").takeIf { it.isNotBlank() },
            embeddedSubjects.firstOrNull()?.backdropUrl?.takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty()

        val posterUrl = listOfNotNull(
            bSubject?.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() },
            bItem.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() && it != backdropUrl },
            embeddedSubjects.firstOrNull()?.coverUrl?.takeIf { it.isNotBlank() && bSubject == null },
            backdropUrl.takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty()

        val deepLink = listOfNotNull(
            bItem.optString("deepLink").takeIf { it.isNotBlank() },
            bSubject?.optString("deepLink")?.takeIf { it.isNotBlank() },
            bItem.optString("moreDeepLink").takeIf { it.isNotBlank() },
            bItem.optJSONObject("more")?.optString("deepLink")?.takeIf { it.isNotBlank() },
            bCustomData?.optString("deepLink")?.takeIf { it.isNotBlank() },
            bItem.optString("jumpUrl").takeIf { it.isNotBlank() },
            bItem.optString("url").takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty().trim()

        val deepLinkParams = MovieBoxDeepLinkParser.parseParams(deepLink)
        val resolvedBannerTitle = bannerTitle.ifBlank {
            listOfNotNull(
                deepLinkParams["title"]?.takeIf { it.isNotBlank() },
                deepLinkParams["name"]?.takeIf { it.isNotBlank() },
                bCustomData?.optString("name")?.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty().trim()
        }
        val parsedRoute = if (deepLink.isNotBlank()) {
            MovieBoxDeepLinkParser.parse(
                rawDeepLink = deepLink,
                fallbackTitle = resolvedBannerTitle,
                fallbackTabId = operatingTabId
            )
        } else {
            null
        }

        val rDate = bSubject?.optString("releaseDate") ?: bItem.optString("releaseDate")
        val rYear = if (rDate.length >= 4) rDate.substring(0, 4) else ""
        val bGenre = bSubject?.optString("genre") ?: bItem.optString("genre")
        val bCorner = bSubject?.optString("corner")
            ?.ifBlank { bItem.optString("corner") }
            ?.ifBlank { bSubject.optString("appointmentDate") }
            ?: bItem.optString("corner")

        val rawTabId = bItem.optString("tabId")
            .ifBlank { deepLinkParams["tabId"].orEmpty() }
            .ifBlank { (parsedRoute as? MovieBoxDeepLinkRoute.RankAll)?.tabId.orEmpty() }
            .ifBlank { operatingTabId }

        val rawRankingListId = bItem.optString("rankingListId")
            .ifBlank { bCustomData?.optString("rankingListId").orEmpty() }
            .ifBlank { deepLinkParams["rankingListId"].orEmpty() }
            .ifBlank { (parsedRoute as? MovieBoxDeepLinkRoute.RankAll)?.rankingListId.orEmpty() }

        val rawCategoryType = bItem.optString("categoryType")
            .ifBlank { bItem.optString("genreTopId") }
            .ifBlank { bItem.optString("categoryId") }
            .ifBlank { bCustomData?.optString("categoryType").orEmpty() }
            .ifBlank { bCustomData?.optString("genreTopId").orEmpty() }
            .ifBlank { deepLinkParams["categoryType"].orEmpty() }
            .ifBlank { deepLinkParams["genreTopId"].orEmpty() }
            .ifBlank { deepLinkParams["categoryId"].orEmpty() }
            .ifBlank { (parsedRoute as? MovieBoxDeepLinkRoute.HomeCategory)?.categoryType.orEmpty() }

        val rawStaffId = bItem.optString("staffId")
            .ifBlank { deepLinkParams["staffId"].orEmpty() }
            .ifBlank { (parsedRoute as? MovieBoxDeepLinkRoute.StaffProfile)?.staffId.orEmpty() }

        val routeDetail = parsedRoute as? MovieBoxDeepLinkRoute.MovieDetail
        val rawSubjectId = listOfNotNull(
            bSubject?.optString("subjectId")?.takeIf { it.isNotBlank() && it != "0" },
            bSubject?.optString("id")?.takeIf { it.isNotBlank() && it != "0" },
            bItem.optString("subjectId").takeIf { it.isNotBlank() && it != "0" },
            routeDetail?.subjectId?.takeIf { it.isNotBlank() && it != "0" },
            deepLinkParams["subjectId"]?.takeIf { it.isNotBlank() && it != "0" }
        ).firstOrNull().orEmpty()

        val rawDetailPath = listOfNotNull(
            bSubject?.optString("detailPath")?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
            bItem.optString("detailPath")?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
            routeDetail?.detailPath?.trim()?.takeIf { it.isNotBlank() },
            deepLinkParams["detailPath"]?.trim()?.takeIf { it.isNotBlank() },
            Regex("""/detail/([^/?#]+)""").find(deepLink)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty()

        val bSubjectType = bSubject?.optInt("subjectType", 0)?.takeIf { it > 0 }
            ?: bItem.optInt("subjectType", 0).takeIf { it > 0 }
            ?: routeDetail?.subjectType?.takeIf { it > 0 }
            ?: deepLinkParams["subjectType"]?.toIntOrNull()?.takeIf { it > 0 }
            ?: 0

        val totalEpCount = Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").find(bCorner)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: bSubject?.optInt("totalEpisodes", 0)?.takeIf { it > 0 }
            ?: bSubject?.optInt("maxEp", 0)?.takeIf { it > 0 }
            ?: 0

        val isMusicHint = bSubjectType == 6 ||
            bGenre.contains("Music", ignoreCase = true) ||
            bGenre.contains("Song", ignoreCase = true) ||
            deepLink.contains("/music", ignoreCase = true) ||
            deepLink.contains("/song", ignoreCase = true)
        val isShortsHint = bSubjectType == 7 ||
            deepLink.contains("/shorts/detail", ignoreCase = true) ||
            (isShortTab && bSubjectType == 0 && rawSubjectId.isNotBlank())
        val isKidsHint = bSubjectType == 5 ||
            bGenre.contains("Kids", ignoreCase = true) ||
            bGenre.contains("Cartoon", ignoreCase = true)
        val isSportsHint = bSubjectType == 9 ||
            bGenre.contains("Sport", ignoreCase = true) ||
            bCorner.trim().equals("LIVE", ignoreCase = true)

        val isSeries = when {
            isMusicHint -> false
            bSubjectType == 1 -> false
            bSubjectType == 2 || isShortsHint -> true
            totalEpCount > 1 -> true
            Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").containsMatchIn(bCorner) -> true
            bCorner.contains("Season", ignoreCase = true) || bCorner.contains("Series", ignoreCase = true) -> true
            bGenre.contains("TV Series", ignoreCase = true) ||
                bGenre.contains("TV Show", ignoreCase = true) ||
                bGenre.contains("Drama Series", ignoreCase = true) ||
                bGenre.equals("Series", ignoreCase = true) -> true
            else -> false
        }

        val effectiveType = when {
            bSubjectType > 0 -> bSubjectType
            isShortsHint -> 7
            isMusicHint -> 6
            isKidsHint -> 5
            isSportsHint -> 9
            isSeries -> 2
            else -> 1
        }

        val hasMediaSubject = bSubject != null || rawSubjectId.isNotBlank() || rawDetailPath.isNotBlank()
        val itemTypeRaw = bItem.optString("type").trim().uppercase()
        val analyzedContentType = when {
            parsedRoute is MovieBoxDeepLinkRoute.RankAll || rawRankingListId.isNotBlank() ->
                com.example.data.model.HeroBannerContentType.RANKING_LIST
            parsedRoute is MovieBoxDeepLinkRoute.StaffProfile || rawStaffId.isNotBlank() ->
                com.example.data.model.HeroBannerContentType.STAR_PROFILE
            parsedRoute is MovieBoxDeepLinkRoute.HomeCategory || (!hasMediaSubject && rawCategoryType.isNotBlank()) ->
                com.example.data.model.HeroBannerContentType.CATEGORY_GRID
            !hasMediaSubject && embeddedSubjects.isNotEmpty() ->
                com.example.data.model.HeroBannerContentType.SUBJECT_LIST
            !hasMediaSubject && (itemTypeRaw.contains("CUSTOM") || itemTypeRaw.contains("GRID") || itemTypeRaw.contains("CATEGORY")) ->
                com.example.data.model.HeroBannerContentType.CATEGORY_GRID
            hasMediaSubject && effectiveType == 7 ->
                com.example.data.model.HeroBannerContentType.SHORTS
            hasMediaSubject && effectiveType == 6 ->
                com.example.data.model.HeroBannerContentType.MUSIC
            hasMediaSubject && isSeries ->
                com.example.data.model.HeroBannerContentType.SERIES
            hasMediaSubject ->
                com.example.data.model.HeroBannerContentType.MOVIE
            else ->
                com.example.data.model.HeroBannerContentType.UNKNOWN
        }

        val badgeLabel = when (analyzedContentType) {
            com.example.data.model.HeroBannerContentType.RANKING_LIST -> "Ranking"
            com.example.data.model.HeroBannerContentType.STAR_PROFILE -> "Artist"
            com.example.data.model.HeroBannerContentType.CATEGORY_GRID -> "Collection"
            com.example.data.model.HeroBannerContentType.SUBJECT_LIST -> "Collection"
            com.example.data.model.HeroBannerContentType.SHORTS -> "Shorts"
            com.example.data.model.HeroBannerContentType.MUSIC -> "Music"
            com.example.data.model.HeroBannerContentType.SERIES -> "Series"
            com.example.data.model.HeroBannerContentType.MOVIE -> if (effectiveType == 5) "Kids" else "Movie"
            com.example.data.model.HeroBannerContentType.UNKNOWN -> if (deepLink.isNotBlank()) "Featured" else ""
        }

        return HeroBanner(
            id = rawSubjectId.ifBlank { bItem.optString("id", "banner_$bIndex") },
            title = bannerTitle,
            description = bSubject?.optString("description") ?: bItem.optString("description"),
            backdropUrl = backdropUrl.ifBlank { posterUrl },
            posterUrl = posterUrl.ifBlank { backdropUrl },
            subjectId = rawSubjectId,
            rating = bSubject?.optString("imdbRatingValue")?.takeIf { it.isNotBlank() && it != "0" } ?: "",
            genre = bGenre,
            releaseDate = rDate,
            releaseYear = rYear,
            country = bSubject?.optString("countryName") ?: "",
            corner = bCorner,
            detailPath = rawDetailPath,
            isSeries = isSeries,
            subjectType = effectiveType,
            deepLink = deepLink,
            contentType = analyzedContentType,
            contentBadge = badgeLabel,
            categoryType = rawCategoryType,
            rankingListId = rawRankingListId,
            staffId = rawStaffId,
            tabId = rawTabId,
            embeddedSubjects = embeddedSubjects
        )
    }

    private fun parseSubjectArray(
        array: JSONArray,
        isShortCategory: Boolean,
        isComingSoonSection: Boolean = false
    ): List<MovieItem> {
        val list = mutableListOf<MovieItem>()
        for (i in 0 until array.length()) {
            val sObj = array.optJSONObject(i) ?: continue
            val movie = parseBffMovieItem(
                sObj,
                isShortCategory = isShortCategory,
                isComingSoonSection = isComingSoonSection
            )
            if (movie.coverUrl.isNotBlank() || movie.backdropUrl.isNotBlank()) {
                list.add(movie)
            }
        }
        return list
    }

    internal fun parseBffMovieItem(
        sObj: JSONObject,
        isShortCategory: Boolean = false,
        defaultDeepLink: String = "",
        isComingSoonSection: Boolean = false
    ): MovieItem {
        val subjectId = sObj.optString("subjectId").ifBlank { sObj.optString("id") }
        val title = sObj.optString("title").ifBlank { sObj.optString("name") }
        val description = sObj.optString("description")
        val releaseDate = sObj.optString("releaseDate")
        val releaseYear = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
        val rawRating = sObj.optString("imdbRatingValue").ifBlank { sObj.optString("imdbRate", "") }
        val rating = if (rawRating.isBlank() || rawRating == "0") "" else rawRating
        val ratingCount = sObj.optInt("imdbRatingCount", 0)

        val coverObj = sObj.optJSONObject("cover")
        val stillsObj = sObj.optJSONObject("stills")
        val imageObj = sObj.optJSONObject("image")
        val iconObj = sObj.optJSONObject("icon")
        val bannerObj = sObj.optJSONObject("banner")
        val coverUrl = listOfNotNull(
            coverObj?.optString("url"),
            imageObj?.optString("url"),
            sObj.optString("coverUrl"),
            stillsObj?.optString("url"),
            iconObj?.optString("url"),
            bannerObj?.optString("url")
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        val stillsUrl = stillsObj?.optString("url")?.ifBlank { null } ?: coverUrl
        val coverWidth = coverObj?.optInt("width", 0)?.takeIf { it > 0 } ?: imageObj?.optInt("width", 0) ?: 0
        val coverHeight = coverObj?.optInt("height", 0)?.takeIf { it > 0 } ?: imageObj?.optInt("height", 0) ?: 0
        val genre = sObj.optString("genre", "")
        val country = sObj.optString("countryName", "")
        val appointmentDate = sObj.optString("appointmentDate", "").trim()
        val hasResource = if (sObj.has("hasResource")) sObj.optBoolean("hasResource", true) else true
        val bookedCount = extractBookedCount(sObj)
        val isComingSoon = isComingSoonSection || appointmentDate.isNotBlank() || !hasResource
        val corner = sObj.optString("corner")
            .ifBlank { sObj.optString("tag") }
            .ifBlank { if (isComingSoon) "" else appointmentDate }
        val durationSec = sObj.optLong("duration", 0L)
        val durationFormatted = formatDuration(durationSec)
        val source = sObj.optString("source")
        val uploadBy = sObj.optString("uploadBy")
        val deepLink = sObj.optString("deepLink").ifBlank { defaultDeepLink }

        val dubsArray = sObj.optJSONArray("dubs")
        val parsedDubs = mutableListOf<DubLanguage>()
        if (dubsArray != null) {
            for (d in 0 until dubsArray.length()) {
                val dObj = dubsArray.optJSONObject(d) ?: continue
                val orig = dObj.optBoolean("original", false)
                val dSubjId = dObj.optString("subjectId")
                    .ifBlank { dObj.optString("id") }
                    .ifBlank { if (orig) subjectId else "" }
                val lanName = dObj.optString("lanName")
                val lanCode = dObj.optString("lanCode")
                val dDetailPath = dObj.optString("detailPath")
                if (lanName.isNotBlank() || dSubjId.isNotBlank()) {
                    parsedDubs.add(
                        DubLanguage(
                            subjectId = dSubjId,
                            lanName = lanName,
                            lanCode = lanCode,
                            original = orig,
                            detailPath = dDetailPath
                        )
                    )
                }
            }
        }

        val rawSubjectType = sObj.optInt("subjectType", 0)
        val totalEpCount = Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").find(corner)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: sObj.optInt("totalEpisodes", 0).takeIf { it > 0 }
            ?: sObj.optInt("maxEp", 0).takeIf { it > 0 }
            ?: 0

        @Suppress("UNUSED_VARIABLE")
        val unusedIsShortCategory = isShortCategory

        val effectiveSubjectType = when {
            rawSubjectType > 0 -> rawSubjectType
            genre.contains("Music", ignoreCase = true) || genre.contains("Song", ignoreCase = true) -> 6
            genre.contains("Kids", ignoreCase = true) || genre.contains("Cartoon", ignoreCase = true) -> 5
            genre.contains("Sport", ignoreCase = true) || genre.contains("Live", ignoreCase = true) -> 9
            totalEpCount > 1 || corner.contains("Season", ignoreCase = true) || genre.contains("TV Series", ignoreCase = true) -> 2
            else -> 1
        }

        val isSeriesItem = when {
            effectiveSubjectType == 6 -> false
            effectiveSubjectType == 1 -> false
            effectiveSubjectType == 2 || effectiveSubjectType == 7 -> true
            totalEpCount > 1 -> true
            Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").containsMatchIn(corner) -> true
            corner.contains("Season", ignoreCase = true) || corner.contains("Series", ignoreCase = true) -> true
            genre.contains("TV Series", ignoreCase = true) ||
                genre.contains("TV Show", ignoreCase = true) ||
                genre.contains("Drama Series", ignoreCase = true) ||
                genre.equals("Series", ignoreCase = true) -> true
            else -> false
        }

        val rawDetailPath = if (sObj.isNull("detailPath")) {
            ""
        } else {
            sObj.optString("detailPath").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
        }
        val resolvedDetailPath = rawDetailPath.ifBlank {
            val dUrl = if (sObj.isNull("detailUrl")) "" else sObj.optString("detailUrl").trim()
            Regex("""/detail/([^/?#]+)""").find(dUrl)?.groupValues?.getOrNull(1).orEmpty()
        }

        return MovieItem(
            id = subjectId,
            title = title,
            description = description,
            coverUrl = coverUrl,
            backdropUrl = stillsUrl,
            rating = rating,
            ratingCount = ratingCount,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            genre = genre,
            country = country,
            corner = corner,
            duration = durationFormatted,
            isShort = effectiveSubjectType == 7,
            detailPath = resolvedDetailPath,
            source = source,
            uploadBy = uploadBy,
            coverWidth = coverWidth,
            coverHeight = coverHeight,
            dubs = parsedDubs,
            totalEpisodes = totalEpCount,
            isSeries = isSeriesItem,
            subjectType = effectiveSubjectType,
            deepLink = deepLink,
            appointmentDate = appointmentDate,
            bookedCount = bookedCount,
            isComingSoon = isComingSoon
        )
    }

    private fun extractBookedCount(obj: JSONObject, fallbackObj: JSONObject? = null): Long {
        val keys = listOf(
            "appointmentCnt",
            "appointmentCount",
            "bookedCount",
            "bookingCount",
            "subscribeCount",
            "reserveCount",
            "wantSeeCount",
            "wishCount",
            "requestCount",
            "resourceRequestCount",
            "collectCount"
        )
        for (key in keys) {
            val v = obj.optLong(key, -1L)
            if (v > 0L) return v
            val s = obj.optString(key, "").replace(",", "").trim().toLongOrNull()
            if (s != null && s > 0L) return s
        }
        if (fallbackObj != null) {
            for (key in keys) {
                val v = fallbackObj.optLong(key, -1L)
                if (v > 0L) return v
                val s = fallbackObj.optString(key, "").replace(",", "").trim().toLongOrNull()
                if (s != null && s > 0L) return s
            }
        }
        return 0L
    }

    private fun formatDuration(durationMillisOrSeconds: Long): String {
        if (durationMillisOrSeconds <= 0) return ""
        val seconds = if (durationMillisOrSeconds > 100000) durationMillisOrSeconds / 1000 else durationMillisOrSeconds
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    private fun formatViewCount(count: Long): String {
        return when {
            count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
            count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
            else -> "$count"
        }
    }

    private fun cleanTitle(title: String): String {
        return title.replace("Banner_Africa", "Featured Releases").trim()
    }

    private fun extractFlexibleTitle(obj: JSONObject): String {
        return listOf(
            obj.optString("title"),
            obj.optString("content"),
            obj.optString("name"),
            obj.optString("label"),
            obj.optString("text"),
            obj.optString("categoryName"),
            obj.optString("genre")
        ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
    }

    private fun extractFlexibleImage(obj: JSONObject): Triple<String, Int, Int> {
        val objCandidates = listOfNotNull(
            obj.optJSONObject("image"),
            obj.optJSONObject("icon"),
            obj.optJSONObject("cover"),
            obj.optJSONObject("bgImage"),
            obj.optJSONObject("background"),
            obj.optJSONObject("backgroundImage"),
            obj.optJSONObject("pic"),
            obj.optJSONObject("banner")
        )
        for (imgObj in objCandidates) {
            val url = imgObj.optString("url").trim()
            if (url.isNotBlank() && !url.equals("null", ignoreCase = true)) {
                return Triple(url, imgObj.optInt("width", 0), imgObj.optInt("height", 0))
            }
        }
        val strUrl = listOf(
            obj.optString("imageUrl"),
            obj.optString("coverUrl"),
            obj.optString("iconUrl"),
            obj.optString("bgImageUrl"),
            obj.optString("picUrl"),
            obj.optString("image").takeIf { !it.trim().startsWith("{") }.orEmpty(),
            obj.optString("cover").takeIf { !it.trim().startsWith("{") }.orEmpty(),
            obj.optString("icon").takeIf { !it.trim().startsWith("{") }.orEmpty(),
            obj.optString("pic").takeIf { !it.trim().startsWith("{") }.orEmpty(),
            obj.optString("bgImage").takeIf { !it.trim().startsWith("{") }.orEmpty(),
            obj.optString("backgroundImage").takeIf { !it.trim().startsWith("{") }.orEmpty()
        ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
        return Triple(strUrl, 0, 0)
    }

    private fun parseFilterChipsArray(
        arr: JSONArray,
        opId: String
    ): List<MobileFilterChip> {
        val result = mutableListOf<MobileFilterChip>()
        for (idx in 0 until arr.length()) {
            val fObj = arr.optJSONObject(idx) ?: continue
            val fTitle = extractFlexibleTitle(fObj)
            val fDeepLink = fObj.optString("deepLink")
                .ifBlank { fObj.optString("url") }
                .ifBlank { fObj.optString("link") }
                .trim()
            if (isPromoOrAdEntry(fTitle, fDeepLink)) continue
            val (fImg, _, _) = extractFlexibleImage(fObj)
            val fCatType = fObj.optString("categoryType")
                .ifBlank { fObj.optString("categoryId") }
                .ifBlank { fObj.optString("genreTopId") }
                .ifBlank { fObj.optString("type") }
                .ifBlank { fObj.optString("value") }
                .trim()
            val fId = fObj.optString("id")
                .ifBlank { fCatType }
                .ifBlank { "${opId}_f_$idx" }
            if (fTitle.isNotBlank() || fImg.isNotBlank()) {
                result.add(
                    MobileFilterChip(
                        id = fId,
                        title = fTitle,
                        deepLink = fDeepLink,
                        categoryType = fCatType,
                        imageUrl = fImg
                    )
                )
            }
        }
        return result
    }

    private fun isPromoOrAdEntry(title: String, deepLink: String): Boolean {
        val dl = deepLink.lowercase()
        val t = title.lowercase()
        val isInternalNavigableUrl = (dl.startsWith("http://") || dl.startsWith("https://")) &&
            (dl.contains("/detail/") ||
                dl.contains("subjectid=") ||
                dl.contains("categorytype=") ||
                dl.contains("categoryid=") ||
                dl.contains("genretopid=") ||
                dl.contains("collectionid=") ||
                dl.contains("topicid=") ||
                dl.contains("rankinglistid=") ||
                dl.contains("staffid=") ||
                dl.contains("tabid=") ||
                dl.contains("filter") ||
                dl.contains("category") ||
                dl.contains("genre") ||
                dl.contains("channel="))
        return dl.contains("/post/detail") ||
            dl.contains("type=/post") ||
            dl.contains("%2fpost%2f") ||
            dl.contains("invite-friends") ||
            dl.contains("fission_reward") ||
            dl.contains("spaactivity") ||
            dl.contains("movieboxhd") ||
            dl.contains("tvdownload") ||
            ((dl.contains("/web/web") || dl.contains("type=/web") || dl.contains("%2fweb%2f")) && !isInternalNavigableUrl) ||
            ((dl.startsWith("http://") || dl.startsWith("https://")) && !isInternalNavigableUrl) ||
            t.contains("free premium") ||
            t.contains("get premium") ||
            t.contains("invite new friends") ||
            t.contains("watch on tv")
    }

    private fun resolveValidDeepLink(vararg candidates: String?): String {
        for (raw in candidates) {
            val dl = raw?.trim().orEmpty()
            if (dl.isEmpty()) continue
            if (isPromoOrAdEntry(title = "", deepLink = dl)) continue
            if (MovieBoxDeepLinkParser.parse(dl, fallbackTabId = "") != null) {
                return dl
            }
        }
        return ""
    }

    private fun parseMoreCard(moreObj: JSONObject?): MovieItem? {
        if (moreObj == null) return null
        val imgObj = moreObj.optJSONObject("image")
            ?: moreObj.optJSONObject("cover")
            ?: moreObj.optJSONObject("icon")
        val imgUrl = listOfNotNull(
            imgObj?.optString("url"),
            moreObj.optString("imageUrl"),
            moreObj.optString("coverUrl"),
            moreObj.optString("image").takeIf { !it.startsWith("{") }
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        if (imgUrl.isBlank()) return null
        val dl = moreObj.optString("deepLink").trim()
        if (isPromoOrAdEntry(title = "", deepLink = dl)) return null
        return MovieItem(
            id = moreObj.optString("id").ifBlank { "__more_card__" },
            title = "",
            coverUrl = imgUrl,
            backdropUrl = imgUrl,
            deepLink = dl,
            coverWidth = imgObj?.optInt("width", 0) ?: 0,
            coverHeight = imgObj?.optInt("height", 0) ?: 0
        )
    }

    suspend fun fetchSubjectDetail(
        subjectId: String,
        detailPathHint: String = ""
    ): SubjectDetailResult? = withContext(Dispatchers.IO) {
        val cleanId = subjectId.trim().removePrefix("lookr_")
        if (cleanId.isBlank() || cleanId == "0") return@withContext null

        val rawGet = executeRequest(
            method = "GET",
            endpoint = "subject-api/get",
            queryParams = mapOf("subjectId" to cleanId)
        ) ?: return@withContext null

        try {
            val root = JSONObject(rawGet)
            if (root.optInt("code", -1) != 0) return@withContext null
            val dataObj = root.optJSONObject("data") ?: return@withContext null
            val subj = dataObj.optJSONObject("subject") ?: dataObj

            val resolvedSubjectId = subj.optString("subjectId").ifBlank { cleanId }
            val subjectType = subj.optInt("subjectType", 0)
            val title = subj.optString("title").ifBlank { dataObj.optString("title") }
            val description = subj.optString("description").ifBlank { dataObj.optString("description") }
            val releaseDate = subj.optString("releaseDate").ifBlank { dataObj.optString("releaseDate") }
            val releaseYear = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
            val durationRaw = subj.optLong("duration", 0L)
                .takeIf { it > 0L }
                ?: subj.optLong("durationSeconds", 0L)
            val durationFormatted = formatDuration(durationRaw)
            val genre = subj.optString("genre").ifBlank { dataObj.optString("genre") }
            val country = subj.optString("countryName").ifBlank { dataObj.optString("countryName") }
            val rating = subj.optString("imdbRatingValue")
                .ifBlank { subj.optString("imdbRate") }
                .takeIf { it.isNotBlank() && it != "0" }
                ?: ""
            val ratingCount = subj.optInt("imdbRatingCount", 0)
            val subtitles = subj.optString("subtitles")
            val corner = subj.optString("corner")
            val hasResource = subj.optBoolean("hasResource", true)
            val detailAppointmentDate = subj.optString("appointmentDate")
                .ifBlank { dataObj.optString("appointmentDate") }
                .trim()
            val detailBookedCount = extractBookedCount(subj, dataObj)
            val resourceObj = dataObj.optJSONObject("resource") ?: subj.optJSONObject("resource")
            val source = subj.optString("source")
                .ifBlank { dataObj.optString("source") }
                .ifBlank { resourceObj?.optString("source").orEmpty() }
            val uploadBy = subj.optString("uploadBy")
                .ifBlank { dataObj.optString("uploadBy") }
                .ifBlank { resourceObj?.optString("uploadBy").orEmpty() }

            val coverUrl = subj.optJSONObject("cover")?.optString("url")
                ?.ifBlank { null }
                ?: dataObj.optJSONObject("cover")?.optString("url").orEmpty()
            val stillsUrl = subj.optJSONObject("stills")?.optString("url")
                ?.ifBlank { null }
                ?: dataObj.optJSONObject("stills")?.optString("url")?.ifBlank { null }
                ?: coverUrl
            val trailerUrl = subj.optJSONObject("trailer")?.optJSONObject("videoAddress")?.optString("url")
                ?.ifBlank { null }
                ?: subj.optJSONObject("trailer")?.optString("url").orEmpty()

            // Fetch authoritative seasons list from subject-api/season-info
            val seasonInfoRaw = try {
                executeRequest(
                    method = "GET",
                    endpoint = "subject-api/season-info",
                    queryParams = mapOf("subjectId" to resolvedSubjectId)
                )
            } catch (_: Exception) {
                null
            }
            val seasonInfoData = seasonInfoRaw?.let {
                try {
                    val sRoot = JSONObject(it)
                    if (sRoot.optInt("code", -1) == 0) sRoot.optJSONObject("data") else null
                } catch (_: Exception) {
                    null
                }
            }
            val seasonsArray = seasonInfoData?.optJSONArray("seasons")
                ?: resourceObj?.optJSONArray("seasons")
                ?: subj.optJSONArray("seasons")
                ?: dataObj.optJSONArray("seasons")
                ?: JSONArray()
            val seasonResourceHolder = seasonInfoData ?: resourceObj

            val rawSeasonsList = mutableListOf<SeasonInfo>()
            var hasExplicitMultiEpisodesOrSeasons = false
            for (sIdx in 0 until seasonsArray.length()) {
                val sObj = seasonsArray.optJSONObject(sIdx) ?: continue
                val se = sObj.optInt("se", 0).takeIf { it > 0 }
                    ?: sObj.optString("se").trim().toIntOrNull()?.takeIf { it > 0 }
                    ?: 0
                val rawMaxEp = sObj.optInt("maxEp", 0).takeIf { it > 0 }
                    ?: sObj.optString("maxEp").trim().toIntOrNull()?.takeIf { it > 0 }
                    ?: 0
                val parsedEps = parseSeasonEpisodeNumbers(
                    seasonObj = sObj,
                    maxEp = rawMaxEp,
                    resourceObj = seasonResourceHolder,
                    allowResourceFallback = seasonsArray.length() == 1
                )
                val maxEp = maxOf(rawMaxEp, parsedEps.lastOrNull() ?: 0)
                val resArr = sObj.optJSONArray("resolutions") ?: JSONArray()
                val resList = mutableListOf<Int>()
                for (rIdx in 0 until resArr.length()) {
                    val rObj = resArr.optJSONObject(rIdx) ?: continue
                    val resVal = rObj.optInt("resolution", 0)
                    if (resVal > 0) resList.add(resVal)
                }
                if (se > 0 || maxEp > 0 || parsedEps.isNotEmpty()) {
                    if (se > 0 || maxEp > 1 || parsedEps.size > 1 || (parsedEps.firstOrNull() ?: 0) > 1) {
                        hasExplicitMultiEpisodesOrSeasons = true
                    }
                    rawSeasonsList.add(
                        SeasonInfo(
                            seasonNumber = if (se > 0) se else 1,
                            maxEp = if (maxEp > 0) maxEp else 1,
                            resolutions = resList,
                            episodeNumbers = parsedEps
                        )
                    )
                }
            }

            // Parse cast from staffList / stars
            val starsArray = dataObj.optJSONArray("staffList")
                ?: subj.optJSONArray("staffList")
                ?: dataObj.optJSONArray("stars")
                ?: subj.optJSONArray("stars")
                ?: JSONArray()
            val castList = mutableListOf<CastActor>()
            for (cIdx in 0 until starsArray.length()) {
                val starObj = starsArray.optJSONObject(cIdx) ?: continue
                val name = starObj.optString("name")
                if (name.isNotBlank()) {
                    castList.add(
                        CastActor(
                            staffId = starObj.optString("staffId"),
                            name = name,
                            character = starObj.optString("character"),
                            avatarUrl = starObj.optString("avatarUrl")
                        )
                    )
                }
            }

            // Parse dub languages
            val dubsArray = subj.optJSONArray("dubs") ?: dataObj.optJSONArray("dubs") ?: JSONArray()
            val dubList = mutableListOf<DubLanguage>()
            for (dIdx in 0 until dubsArray.length()) {
                val dObj = dubsArray.optJSONObject(dIdx) ?: continue
                val original = dObj.optBoolean("original", false)
                val dubSubjId = dObj.optString("subjectId")
                    .ifBlank { dObj.optString("id") }
                    .ifBlank { dObj.optString("targetId") }
                    .ifBlank { if (original) resolvedSubjectId else "" }
                val lanName = dObj.optString("lanName")
                val lanCode = dObj.optString("lanCode")
                val type = dObj.optInt("type", 0)
                val dubDetailPath = dObj.optString("detailPath")
                if (lanName.isNotBlank() || dubSubjId.isNotBlank()) {
                    dubList.add(
                        DubLanguage(
                            subjectId = dubSubjId,
                            lanName = lanName,
                            lanCode = lanCode,
                            original = original,
                            type = type,
                            detailPath = dubDetailPath
                        )
                    )
                }
            }

            val cornerHasEpisodes = Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").containsMatchIn(corner) ||
                corner.contains("Season", ignoreCase = true) ||
                corner.contains("Series", ignoreCase = true)
            val titleHasEpisodesOrSeason = Regex("""\b(Season\s*\d+|Episode\s*\d+|S\d{1,2}\s*E\d{1,2}|S\d{1,2})\b""", RegexOption.IGNORE_CASE).containsMatchIn(title)
            val genreHasSeries = genre.contains("TV Series", ignoreCase = true) ||
                genre.contains("TV Show", ignoreCase = true) ||
                genre.contains("Drama Series", ignoreCase = true) ||
                genre.contains("Anime Series", ignoreCase = true) ||
                genre.contains("Mini-Series", ignoreCase = true) ||
                genre.equals("Series", ignoreCase = true)

            val effectiveDetailSubjectType = when {
                subjectType > 0 -> subjectType
                genre.contains("Music", ignoreCase = true) || genre.contains("Song", ignoreCase = true) -> 6
                genre.contains("Kids", ignoreCase = true) || genre.contains("Cartoon", ignoreCase = true) || corner.contains("Kids", ignoreCase = true) -> 5
                genre.contains("Sport", ignoreCase = true) || genre.contains("Wrestling", ignoreCase = true) || genre.contains("Live", ignoreCase = true) -> 9
                genreHasSeries || cornerHasEpisodes || titleHasEpisodesOrSeason || hasExplicitMultiEpisodesOrSeasons -> 2
                else -> 1
            }

            val isSeries = when {
                effectiveDetailSubjectType == 6 -> false
                effectiveDetailSubjectType == 1 -> false
                effectiveDetailSubjectType == 2 || effectiveDetailSubjectType == 7 -> true
                hasExplicitMultiEpisodesOrSeasons -> true
                cornerHasEpisodes -> true
                titleHasEpisodesOrSeason -> true
                genreHasSeries -> true
                else -> false
            }

            val finalSeasonsList = if (isSeries) {
                rawSeasonsList.sortedBy { it.seasonNumber }
            } else {
                emptyList()
            }

            val rawDetailPath = subj.optString("detailPath")
                .takeUnless { it.equals("null", ignoreCase = true) }
                .orEmpty()
                .ifBlank {
                    val dUrl = subj.optString("detailUrl").ifBlank { dataObj.optString("detailUrl") }
                    Regex("""/detail/([^/?#]+)""").find(dUrl)?.groupValues?.getOrNull(1).orEmpty()
                }
                .ifBlank { detailPathHint.trim() }

            val prettyDetailJson = try {
                root.toString(2)
            } catch (_: Exception) {
                rawGet
            }

            SubjectDetailResult(
                subjectId = resolvedSubjectId,
                subjectType = effectiveDetailSubjectType,
                title = title,
                description = description,
                coverUrl = coverUrl,
                backdropUrl = stillsUrl,
                releaseDate = releaseDate,
                releaseYear = releaseYear,
                genre = genre,
                country = country,
                rating = rating,
                ratingCount = ratingCount,
                durationFormatted = durationFormatted,
                corner = corner,
                subtitles = subtitles,
                isSeries = isSeries,
                totalEpisodes = if (isSeries) finalSeasonsList.sumOf { it.episodeCount } else 0,
                seasons = finalSeasonsList,
                cast = castList,
                detailPath = rawDetailPath,
                hasResource = hasResource,
                appointmentDate = detailAppointmentDate,
                bookedCount = detailBookedCount,
                trailerUrl = trailerUrl,
                source = source,
                uploadBy = uploadBy,
                dubs = dubList,
                rawJson = prettyDetailJson
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing BFF subject detail for $cleanId", e)
            null
        }
    }
}
