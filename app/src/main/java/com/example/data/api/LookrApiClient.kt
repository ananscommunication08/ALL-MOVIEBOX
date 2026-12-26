package com.example.data.api

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.model.DubLanguage
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.SeasonInfo
import com.example.data.model.SubjectDetailResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
data class LookrSubTag(
    val tagName: String,
    val tagDisplayName: String,
    val opId: String
)

@Immutable
data class LookrCategory(
    val tagName: String,
    val tagDisplayName: String,
    val order: Int,
    val subTags: List<LookrSubTag>
)

object LookrApiClient {
    private const val TAG = "LookrApiClient"
    private const val GOGO_BFF_BASE_URL = "https://api.lookr.cloud/wefeed-gogo-bff"
    private const val VISITOR_LOGIN_URL = "$GOGO_BFF_BASE_URL/user/visitor-login"
    private const val RECOMMEND_BASE_URL = "$GOGO_BFF_BASE_URL/recommend"
    private const val H5_PLAY_BASE_URL = "https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play"
    private const val H5_DETAIL_BASE_URL = "https://h5-api.aoneroom.com/wefeed-h5api-bff/detail"

    private const val DEFAULT_BEARER =
        "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs"

    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    private data class TimedCacheEntry<T>(
        val value: T,
        val timestampMs: Long = System.currentTimeMillis()
    ) {
        fun isFresh(): Boolean = (System.currentTimeMillis() - timestampMs) < CACHE_TTL_MS
    }

    private val subjectDetailCache = ConcurrentHashMap<String, TimedCacheEntry<SubjectDetailResult>>()
    private val streamCache = ConcurrentHashMap<String, TimedCacheEntry<List<MovieStream>>>()
    private val resourceIndexCache = ConcurrentHashMap<String, TimedCacheEntry<Map<Pair<Int, Int>, List<MovieStream>>>>()
    private val resourceLocks = ConcurrentHashMap<String, Any>()

    @Volatile
    private var cachedBearer: String = DEFAULT_BEARER
    @Volatile
    private var hasRefreshedThisSession: Boolean = false
    private val tokenLock = Any()

    internal fun clearResponseCaches() {
        subjectDetailCache.clear()
        streamCache.clear()
        resourceIndexCache.clear()
    }

    private const val CLIENT_INFO =
        "{\"package_name\":\"com.wecloud.lookr\",\"version_name\":\"3.0.16.0706.03\",\"version_code\":316,\"os\":\"android\",\"os_version\":\"14\",\"install_ch\":\"google-play\",\"device_id\":\"45fc9f58647307f975f5c2e70048a08e\",\"install_store\":\"ps\",\"gaid\":\"ad74fab5dc9bf1f9\",\"brand\":\"Infinix\",\"model\":\"Infinix X6711\",\"system_language\":\"en\",\"net\":\"NETWORK_WIFI\",\"region\":\"IN\",\"timezone\":\"Asia/Kolkata\",\"sp_code\":\"405872\"}"

    val CATEGORIES = listOf(
        LookrCategory(
            tagName = "Movies",
            tagDisplayName = "Movies",
            order = 1,
            subTags = listOf(
                LookrSubTag("Popular Movies", "Popular Movies", "0"),
                LookrSubTag("Hollywood Movies", "Hollywood Movies", "4674513975244114264"),
                LookrSubTag("Bollywood Movies", "Bollywood Movies", "6017853301595819040"),
                LookrSubTag("For you", "For you", "0")
            )
        ),
        LookrCategory(
            tagName = "Series",
            tagDisplayName = "Series",
            order = 2,
            subTags = listOf(
                LookrSubTag("Trending drama", "Trending drama", "0"),
                LookrSubTag("Indian Drama", "Indian Drama", "933386079317675808"),
                LookrSubTag("Western Drama", "Western Drama", "8398270291826328248"),
                LookrSubTag("Korean Drama", "Korean Drama", "4736632688541585768"),
                LookrSubTag("For you", "For you", "0")
            )
        ),
        LookrCategory(
            tagName = "Anime",
            tagDisplayName = "Anime",
            order = 3,
            subTags = listOf(
                LookrSubTag("Trending Anime", "Trending Anime", "9019462595941650792"),
                LookrSubTag("Burning with Ardour", "Burning with Ardour", "4503689175828416400"),
                LookrSubTag("Adventurers' Saga", "Adventurers' Saga", "3134335833860375240"),
                LookrSubTag("For you", "For you", "0")
            )
        ),
        LookrCategory(
            tagName = "Short TV",
            tagDisplayName = "Short TV",
            order = 4,
            subTags = emptyList()
        )
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Common video headers for Lookr CDN streams.
     * Note: bcdn.hakunaymatata.com returns HTTP 429 for Referer: fzmovienow.top / movieboxph.org
     * and HTTP 428 for browser Chrome User-Agents. okhttp UA without Referer/Origin returns 200/206.
     */
    val LOOKR_VIDEO_HEADERS: Map<String, String> = mapOf(
        "User-Agent" to "okhttp/4.12.0",
        "Accept" to "*/*"
    )

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val raw = optString(key, "").trim()
        return if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) fallback else raw
    }

    internal fun normalizeBearerToken(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("Bearer ")) trimmed else "Bearer $trimmed"
    }

    internal fun isJwtExpired(
        bearerOrJwt: String,
        nowSeconds: Long = System.currentTimeMillis() / 1000L
    ): Boolean {
        val raw = bearerOrJwt.removePrefix("Bearer").trim()
        val parts = raw.split('.')
        if (parts.size < 2) return true
        return try {
            val payloadBytes = try {
                java.util.Base64.getUrlDecoder().decode(parts[1])
            } catch (_: Throwable) {
                android.util.Base64.decode(
                    parts[1],
                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                )
            }
            val payloadJson = String(payloadBytes, Charsets.UTF_8)
            val exp = Regex(""""exp"\s*:\s*(\d+)""")
                .find(payloadJson)
                ?.groupValues
                ?.get(1)
                ?.toLongOrNull() ?: 0L
            exp <= 0L || exp <= nowSeconds + 60L
        } catch (_: Exception) {
            true
        }
    }

    internal fun currentBearerOrEmpty(): String {
        val current = cachedBearer
        return if (current.isNotBlank() && !isJwtExpired(current)) current else ""
    }

    internal fun isPlaceholderOrDummyStream(url: String, size: Long = 0L, duration: Long = 0L): Boolean {
        val lower = url.trim().lowercase()
        if (lower.isEmpty()) return true
        return lower.contains("80da52722ee7de7a4303290af6783424.mp4") ||
            lower.contains("macdn.aoneroom.com/other/") ||
            (size == 824720L && duration in 1L..30L)
    }

    private fun generateClientToken(): String {
        val now = System.currentTimeMillis() / 1000L
        val reversed = now.toString().reversed()
        val md5Hash = try {
            val md = java.security.MessageDigest.getInstance("MD5")
            val digest = md.digest(reversed.toByteArray(Charsets.UTF_8))
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
        return "$now,$md5Hash"
    }

    suspend fun refreshSessionToken(forceRefresh: Boolean = true): String = withContext(Dispatchers.IO) {
        ensureAuthBearer(forceRefresh = forceRefresh)
    }

    internal fun ensureAuthBearer(forceRefresh: Boolean = false): String {
        val current = cachedBearer
        if (!forceRefresh && hasRefreshedThisSession && current.isNotBlank() && !isJwtExpired(current)) {
            return current
        }
        synchronized(tokenLock) {
            val lockedCurrent = cachedBearer
            if (!forceRefresh && hasRefreshedThisSession && lockedCurrent.isNotBlank() && !isJwtExpired(lockedCurrent)) {
                return lockedCurrent
            }
            val fresh = fetchVisitorBearerToken()
            return if (!fresh.isNullOrBlank()) {
                fresh
            } else {
                lockedCurrent
            }
        }
    }

    private fun fetchVisitorBearerToken(): String? {
        val timestamp = System.currentTimeMillis()
        val req = Request.Builder()
            .url(VISITOR_LOGIN_URL)
            .addHeader("User-Agent", "okhttp/4.12.0")
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .addHeader("x-client-info", CLIENT_INFO)
            .addHeader("x-client-status", "0")
            .addHeader("x-tr-signature", "$timestamp|2|")
            .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || respBody.isBlank()) {
                    Log.w(TAG, "Visitor login failed code=${resp.code}")
                    return null
                }
                val token = JSONObject(respBody).optJSONObject("data")?.optString("token").orEmpty()
                val normalized = normalizeBearerToken(token)
                if (normalized.isNotBlank()) {
                    cachedBearer = normalized
                    hasRefreshedThisSession = true
                    streamCache.clear()
                    resourceIndexCache.clear()
                    Log.d(TAG, "Refreshed Lookr visitor bearer token successfully")
                    normalized
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error refreshing Lookr visitor token", e)
            null
        }
    }

    private fun isAuthExpiredResponse(response: okhttp3.Response): Boolean {
        if (response.code == 401 || response.code == 403) return true
        if (!response.isSuccessful) return false
        return try {
            val peekBytes = response.peekBody(2048L).bytes()
            val text = decodeResponseBody(peekBytes)
            if (text.isBlank() || !text.trimStart().startsWith("{")) return false
            val root = JSONObject(text)
            val code = root.optInt("code", 0)
            if (code == 0) return false
            val msg = root.optString("message", "").lowercase()
            code == 401 || code == 403 || code == 40001 || code == 40100 || code == 40101 ||
                msg.contains("token") ||
                msg.contains("expired") ||
                msg.contains("unauthoriz") ||
                msg.contains("login")
        } catch (_: Exception) {
            false
        }
    }

    private fun executeWithAuthRetry(buildRequest: (String) -> Request): okhttp3.Response {
        val bearer = ensureAuthBearer(forceRefresh = false)
        val firstResp = httpClient.newCall(buildRequest(bearer)).execute()
        if (!isAuthExpiredResponse(firstResp)) {
            return firstResp
        }
        firstResp.close()
        val freshBearer = ensureAuthBearer(forceRefresh = true)
        return httpClient.newCall(buildRequest(freshBearer)).execute()
    }

    /**
     * Fetch recommend media items for a given tag, subTag, and opId
     */
    suspend fun fetchRecommend(
        tag: String,
        subTag: String = "",
        opId: String = "0",
        page: Int = 1,
        pageSize: Int = 10
    ): Pair<List<MovieItem>, Boolean> = withContext(Dispatchers.IO) {
        val encodedTag = URLEncoder.encode(tag, "UTF-8")
        val effectiveSubTag = if (tag.equals("Short TV", ignoreCase = true)) "" else subTag
        val encodedSubTag = if (effectiveSubTag.isNotBlank()) URLEncoder.encode(effectiveSubTag, "UTF-8") else ""
        val effectiveOpId = if (opId.isNotBlank()) opId else "0"
        val url = "$RECOMMEND_BASE_URL?tag=$encodedTag&subTag=$encodedSubTag&opId=$effectiveOpId&page=$page&pageSize=$pageSize"

        try {
            executeWithAuthRetry { bearer ->
                val timestamp = System.currentTimeMillis()
                Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "okhttp/4.12.0")
                    .addHeader("x-client-info", CLIENT_INFO)
                    .addHeader("x-client-status", "0")
                    .addHeader("x-tr-signature", "$timestamp|2|")
                    .addHeader("authorization", bearer)
                    .build()
            }.use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) {
                    Log.w(TAG, "Recommend response failed code=${response.code}")
                    return@withContext Pair(emptyList(), false)
                }

            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return@withContext Pair(emptyList(), false)
            val itemsArray = dataObj.optJSONArray("items") ?: dataObj.optJSONArray("movieItems") ?: return@withContext Pair(emptyList(), false)

            val results = mutableListOf<MovieItem>()
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val id = obj.optCleanString("id").ifBlank { obj.optCleanString("subjectId") }
                val name = obj.optCleanString("name").ifBlank { obj.optCleanString("title") }
                val describe = obj.optCleanString("describe").ifBlank { obj.optCleanString("description") }
                val cover = if (obj.optJSONObject("cover") != null) {
                    obj.optJSONObject("cover")?.optCleanString("url").orEmpty()
                } else {
                    obj.optCleanString("cover")
                }
                val tagStr = obj.optCleanString("tag") // e.g. "2024 · Japan · Anime"
                val itemUrl = obj.optCleanString("itemUrl")
                val classification = obj.optCleanString("classification")
                val subjectType = obj.optCleanString("subjectType")
                val rawDetailPath = obj.optCleanString("detailPath")
                val rawCorner = obj.optCleanString("corner")

                val detailPath = rawDetailPath.ifBlank {
                    if (itemUrl.isNotBlank()) {
                        Regex("""[?&]detailPath=([^&]+)""").find(itemUrl)?.groupValues?.get(1)?.let {
                            try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
                        }.orEmpty()
                    } else ""
                }

                val effectiveId = id.ifBlank {
                    if (itemUrl.isNotBlank()) {
                        Regex("""[?&]subjectId=([^&]+)""").find(itemUrl)?.groupValues?.get(1).orEmpty()
                    } else ""
                }

                // Extract corner episodes if present
                val cornerEp = Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").find(rawCorner)?.groupValues?.get(1)?.toIntOrNull()
                    ?: obj.optInt("episodeCount", 0).takeIf { it > 0 }
                    ?: obj.optInt("maxEp", 0).takeIf { it > 0 }
                    ?: 0

                val normalizedTypeStr = subjectType.lowercase()
                val normalizedClassStr = classification.lowercase()
                val rawSubjectType = obj.optInt("subjectType", 0).takeIf { it > 0 }
                    ?: when {
                        normalizedTypeStr.contains("short") || normalizedClassStr.contains("short") || tag.equals("Short TV", ignoreCase = true) -> 7
                        normalizedTypeStr == "tv" ||
                            normalizedTypeStr.contains("series") ||
                            normalizedTypeStr.contains("drama") ||
                            normalizedTypeStr.contains("anime") ||
                            normalizedClassStr.contains("series") ||
                            normalizedClassStr.contains("anime") ||
                            normalizedClassStr == "tv" -> 2
                        normalizedTypeStr.contains("movie") || normalizedClassStr.contains("movie") -> 1
                        else -> 0
                    }

                val effectiveSubjectType = when {
                    rawSubjectType > 0 -> rawSubjectType
                    tag.contains("Music", ignoreCase = true) || classification.contains("Music", ignoreCase = true) -> 6
                    tag.contains("Kids", ignoreCase = true) || classification.contains("Kids", ignoreCase = true) -> 5
                    tag.contains("Sport", ignoreCase = true) || classification.contains("Sport", ignoreCase = true) -> 9
                    tag.equals("Series", ignoreCase = true) || tag.equals("Anime", ignoreCase = true) -> 2
                    cornerEp > 1 || rawCorner.contains("Season", ignoreCase = true) || rawCorner.contains("Series", ignoreCase = true) -> 2
                    else -> 1
                }

                val isSeries = when {
                    effectiveSubjectType == 6 -> false // Music Video Song { no episode and season }
                    effectiveSubjectType == 1 -> false
                    effectiveSubjectType == 2 || effectiveSubjectType == 7 -> true
                    cornerEp > 1 -> true
                    rawCorner.contains("Season", ignoreCase = true) || rawCorner.contains("Series", ignoreCase = true) -> true
                    Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").containsMatchIn(rawCorner) -> true
                    name.contains("Season ", ignoreCase = true) -> true
                    else -> false
                }

                // Extract release year from tag string
                val parts = tagStr.split("·")
                val year = parts.firstOrNull()?.trim().orEmpty()
                val country = if (parts.size > 1) parts[1].trim() else ""
                val genre = if (parts.size > 2) parts[2].trim() else ""

                results.add(
                    MovieItem(
                        id = effectiveId,
                        title = name,
                        description = describe,
                        coverUrl = cover,
                        releaseYear = year,
                        country = country,
                        genre = genre.ifBlank { tagStr },
                        directUrl = itemUrl,
                        detailPath = detailPath,
                        source = "lookr",
                        isShort = effectiveSubjectType == 7,
                        totalEpisodes = cornerEp,
                        isSeries = isSeries,
                        corner = rawCorner,
                        customHeaders = LOOKR_VIDEO_HEADERS,
                        subjectType = effectiveSubjectType
                    )
                )
            }

                val pager = dataObj.optJSONObject("pager")
                val hasMore = pager?.optBoolean("hasMore", false) ?: (results.size >= pageSize)
                Pair(results, hasMore)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching recommend for tag=$tag subTag=$subTag", e)
            Pair(emptyList(), false)
        }
    }

    private fun buildGogoGetRequest(url: String, bearer: String): Request {
        val timestamp = System.currentTimeMillis()
        return Request.Builder()
            .url(url)
            .addHeader("User-Agent", "okhttp/4.12.0")
            .addHeader("x-client-info", CLIENT_INFO)
            .addHeader("x-client-status", "0")
            .addHeader("x-tr-signature", "$timestamp|2|")
            .addHeader("authorization", bearer)
            .build()
    }

    private fun decodeResponseBody(bytes: ByteArray?): String {
        if (bytes == null || bytes.isEmpty()) return ""
        return if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            java.util.zip.GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
            String(bytes, Charsets.UTF_8)
        }
    }

    private fun fetchGogoJson(url: String): JSONObject? {
        return try {
            val (isOk, code, bytes) = executeWithAuthRetry { bearer ->
                buildGogoGetRequest(url, bearer)
            }.use { response ->
                Triple(response.isSuccessful, response.code, response.body?.bytes())
            }
            if (!isOk || bytes == null || bytes.isEmpty()) {
                Log.w(TAG, "Gogo API failed code=$code url=$url")
                return null
            }
            val body = decodeResponseBody(bytes)
            if (body.isBlank()) return null
            JSONObject(body)
        } catch (e: Exception) {
            Log.e(TAG, "Error calling Gogo API url=$url", e)
            null
        }
    }

    private fun fetchGogoSeasons(subjectId: String): List<SeasonInfo> {
        val root = fetchGogoJson("$GOGO_BFF_BASE_URL/subject/season-info?subjectId=$subjectId") ?: return emptyList()
        if (root.optInt("code", -1) != 0) return emptyList()
        val dataObj = root.optJSONObject("data") ?: return emptyList()
        val seasonsArray = dataObj.optJSONArray("seasons") ?: return emptyList()
        val list = mutableListOf<SeasonInfo>()
        for (i in 0 until seasonsArray.length()) {
            val sObj = seasonsArray.optJSONObject(i) ?: continue
            val seNum = sObj.optInt("se", 0).takeIf { it > 0 }
                ?: sObj.optString("se").trim().toIntOrNull()?.takeIf { it > 0 }
                ?: 0
            val rawMaxEp = sObj.optInt("maxEp", 0).takeIf { it > 0 }
                ?: sObj.optString("maxEp").trim().toIntOrNull()?.takeIf { it > 0 }
                ?: 0
            val parsedEps = parseSeasonEpisodeNumbers(
                seasonObj = sObj,
                maxEp = rawMaxEp,
                resourceObj = dataObj,
                allowResourceFallback = seasonsArray.length() == 1
            )
            val maxEp = maxOf(rawMaxEp, parsedEps.lastOrNull() ?: 0)
            val resolutions = mutableListOf<Int>()
            val resArr = sObj.optJSONArray("resolutions")
            if (resArr != null) {
                for (r in 0 until resArr.length()) {
                    val resVal = resArr.optJSONObject(r)?.optInt("resolution", 0) ?: 0
                    if (resVal > 0) resolutions.add(resVal)
                }
            }
            if (seNum > 0 || maxEp > 0 || parsedEps.isNotEmpty()) {
                list.add(
                    SeasonInfo(
                        seasonNumber = if (seNum > 0) seNum else 1,
                        maxEp = if (maxEp > 0) maxEp else 1,
                        resolutions = resolutions,
                        episodeNumbers = parsedEps
                    )
                )
            }
        }
        return list.sortedBy { it.seasonNumber }
    }

    private fun fetchGogoSubjectDetail(subjectId: String, fallbackDetailPath: String): SubjectDetailResult? {
        val cleanId = subjectId.trim().removePrefix("lookr_")
        if (cleanId.isBlank() || cleanId == "0") return null

        val root = fetchGogoJson("$GOGO_BFF_BASE_URL/subject/get?subjectId=$cleanId") ?: return null
        if (root.optInt("code", -1) != 0) return null
        val subjObj = root.optJSONObject("data") ?: return null

        val realSubjectId = subjObj.optCleanString("subjectId").ifBlank { cleanId }
        val detailUrl = subjObj.optCleanString("detailUrl")
        val extractedDetailPath = Regex("""/detail/([^/?#]+)""").find(detailUrl)?.groupValues?.getOrNull(1).orEmpty()
        val realDetailPath = subjObj.optCleanString("detailPath")
            .ifBlank { extractedDetailPath }
            .ifBlank { fallbackDetailPath }

        val title = subjObj.optCleanString("title")
        val description = subjObj.optCleanString("description")
        val rawSubjectType = subjObj.optInt("subjectType", 0)
        val releaseDate = subjObj.optCleanString("releaseDate")
        val releaseYear = releaseDate.take(4)
        val durationSeconds = subjObj.optLong("durationSeconds", 0L).takeIf { it > 0L }
            ?: subjObj.optLong("duration", 0L)
        val durationFormatted = when {
            durationSeconds >= 3600 -> "${durationSeconds / 3600}h ${(durationSeconds % 3600) / 60}m"
            durationSeconds > 0 -> "${durationSeconds / 60}m"
            else -> ""
        }
        val genre = subjObj.optCleanString("genre")
        val country = subjObj.optCleanString("countryName")
        val imdbRating = subjObj.optCleanString("imdbRatingValue")
        val imdbRatingCount = subjObj.optInt("imdbRatingCount", 0)
        val subtitles = subjObj.optCleanString("subtitles")
        val corner = subjObj.optCleanString("corner")
        val coverUrl = subjObj.optJSONObject("cover")?.optCleanString("url").orEmpty()
        val backdropUrl = subjObj.optJSONObject("stills")?.optCleanString("url")?.ifBlank { coverUrl } ?: coverUrl
        val trailerUrl = subjObj.optJSONObject("trailer")
            ?.let { it.optJSONObject("videoAddress") ?: it.optJSONObject("VideoAddress") }
            ?.optCleanString("url")
            .orEmpty()

        val castList = mutableListOf<com.example.data.model.CastActor>()
        val staffArr = subjObj.optJSONArray("staffList")
        if (staffArr != null) {
            for (i in 0 until staffArr.length()) {
                val star = staffArr.optJSONObject(i) ?: continue
                val name = star.optString("name").trim()
                if (name.isNotBlank()) {
                    castList.add(
                        com.example.data.model.CastActor(
                            staffId = star.optString("staffId"),
                            name = name,
                            character = star.optString("character"),
                            avatarUrl = star.optString("avatarUrl")
                        )
                    )
                }
            }
        }

        val dubsList = mutableListOf<DubLanguage>()
        val dubsArr = subjObj.optJSONArray("dubs")
        if (dubsArr != null) {
            for (i in 0 until dubsArr.length()) {
                val dObj = dubsArr.optJSONObject(i) ?: continue
                dubsList.add(
                    DubLanguage(
                        subjectId = dObj.optString("subjectId", ""),
                        lanName = dObj.optString("lanName", ""),
                        lanCode = dObj.optString("lanCode", ""),
                        original = dObj.optBoolean("original", false),
                        type = dObj.optInt("type", 0),
                        detailPath = dObj.optString("detailPath", "")
                    )
                )
            }
        }

        val inlineSeasons = mutableListOf<SeasonInfo>()
        val seasonsArr = subjObj.optJSONArray("seasons")
        if (seasonsArr != null) {
            for (i in 0 until seasonsArr.length()) {
                val sObj = seasonsArr.optJSONObject(i) ?: continue
                val seNum = sObj.optInt("se", 0).takeIf { it > 0 } ?: 0
                val rawMaxEp = sObj.optInt("maxEp", 0).takeIf { it > 0 } ?: 0
                val parsedEps = parseSeasonEpisodeNumbers(
                    seasonObj = sObj,
                    maxEp = rawMaxEp,
                    resourceObj = subjObj,
                    allowResourceFallback = seasonsArr.length() == 1
                )
                val maxEp = maxOf(rawMaxEp, parsedEps.lastOrNull() ?: 0)
                if (seNum > 0 || maxEp > 0 || parsedEps.isNotEmpty()) {
                    inlineSeasons.add(
                        SeasonInfo(
                            seasonNumber = if (seNum > 0) seNum else 1,
                            maxEp = if (maxEp > 0) maxEp else 1,
                            episodeNumbers = parsedEps
                        )
                    )
                }
            }
        }

        val effectiveSubjectType = when {
            rawSubjectType > 0 -> rawSubjectType
            genre.contains("Music", ignoreCase = true) || genre.contains("Song", ignoreCase = true) -> 6
            genre.contains("Kids", ignoreCase = true) || genre.contains("Cartoon", ignoreCase = true) -> 5
            genre.contains("Sport", ignoreCase = true) || genre.contains("Live", ignoreCase = true) -> 9
            inlineSeasons.any { it.seasonNumber > 0 || it.maxEp > 1 } -> 2
            else -> 1
        }

        val isSeries = when (effectiveSubjectType) {
            6, 1 -> false
            2, 7 -> true
            else -> inlineSeasons.any { it.seasonNumber > 0 || it.maxEp > 1 }
        }

        val finalSeasons = if (isSeries) {
            val fetched = fetchGogoSeasons(realSubjectId)
            when {
                fetched.isNotEmpty() -> fetched
                inlineSeasons.isNotEmpty() -> inlineSeasons.sortedBy { it.seasonNumber }
                else -> emptyList()
            }
        } else {
            emptyList()
        }

        return SubjectDetailResult(
            subjectId = realSubjectId,
            subjectType = effectiveSubjectType,
            title = title,
            description = description,
            coverUrl = coverUrl,
            backdropUrl = backdropUrl,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            genre = genre,
            country = country,
            rating = imdbRating,
            ratingCount = imdbRatingCount,
            durationFormatted = durationFormatted,
            corner = corner,
            subtitles = subtitles,
            isSeries = isSeries,
            totalEpisodes = if (isSeries) finalSeasons.sumOf { it.episodeCount } else 0,
            seasons = finalSeasons,
            cast = castList,
            detailPath = realDetailPath,
            hasResource = subjObj.optBoolean("hasResource", true),
            trailerUrl = trailerUrl,
            source = "lookr",
            uploadBy = "Lookr",
            dubs = dubsList,
            rawJson = root.toString()
        )
    }

    /**
     * Fetch full subject details (episodes, seasons, type, dubs, metadata) from Lookr detail API.
     * Primary: api.lookr.cloud/wefeed-gogo-bff/subject/get + season-info
     * Fallback: wefeed-h5api-bff/detail (when only detailPath is available or gogo fails)
     */
    suspend fun fetchSubjectDetail(
        detailPath: String = "",
        subjectId: String = ""
    ): SubjectDetailResult? = withContext(Dispatchers.IO) {
        val cleanSubjectId = subjectId.trim().removePrefix("lookr_")
        val cleanPath = detailPath.trim()
        if (cleanPath.isBlank() && cleanSubjectId.isBlank()) return@withContext null

        val cacheKey = "${cleanSubjectId}|${cleanPath}"
        subjectDetailCache[cacheKey]?.takeIf { it.isFresh() }?.let { return@withContext it.value }

        fun executeDetailCall(dPath: String, sId: String): SubjectDetailResult? {
            val query = buildString {
                if (dPath.isNotBlank()) {
                    append("detailPath=").append(URLEncoder.encode(dPath, "UTF-8"))
                }
                if (sId.isNotBlank()) {
                    if (isNotEmpty()) append("&")
                    append("subjectId=").append(sId)
                }
            }

            val url = "$H5_DETAIL_BASE_URL?$query"
            try {
                val (isOk, code, bytes) = executeWithAuthRetry { bearer ->
                    Request.Builder()
                        .url(url)
                        .addHeader("pragma", "no-cache")
                        .addHeader("cache-control", "no-cache")
                        .addHeader("sec-ch-ua-platform", "\"Android\"")
                        .addHeader("authorization", bearer)
                        .addHeader("sec-ch-ua", "\"Chromium\";v=\"154\", \"Android WebView\";v=\"154\", \"Not A(Brand\";v=\"99\"")
                        .addHeader("sec-ch-ua-mobile", "?1")
                        .addHeader("x-client-info", "{\"timezone\":\"Asia/Calcutta\"}")
                        .addHeader("x-source", "lookr")
                        .addHeader("user-agent", "Mozilla/5.0 (Linux; Android 14; Infinix X6711 Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/154.0.8037.0 Mobile Safari/537.36 lookr/3.0.16;")
                        .addHeader("accept", "application/json")
                        .addHeader("x-client-token", generateClientToken())
                        .addHeader("x-request-lang", "en")
                        .addHeader("origin", "https://netnaijafilm.run")
                        .addHeader("x-requested-with", "com.wecloud.lookr")
                        .addHeader("sec-fetch-site", "cross-site")
                        .addHeader("sec-fetch-mode", "cors")
                        .addHeader("sec-fetch-dest", "empty")
                        .addHeader("referer", "https://netnaijafilm.run/")
                        .build()
                }.use { response ->
                    Triple(response.isSuccessful, response.code, response.body?.bytes())
                }
                if (!isOk || bytes == null || bytes.isEmpty()) {
                    Log.w(TAG, "fetchSubjectDetail failed: code=$code url=$url")
                    return null
                }

                val body = decodeResponseBody(bytes)

                val root = JSONObject(body)
                val dataObj = root.optJSONObject("data") ?: return null
                val subjObj = dataObj.optJSONObject("subject") ?: JSONObject()
                val resourceObj = dataObj.optJSONObject("resource") ?: JSONObject()

                val realSubjectId = subjObj.optString("subjectId", sId.ifBlank { cleanSubjectId })
                val realDetailPath = subjObj.optString("detailPath", dPath.ifBlank { detailPath })
                val title = subjObj.optString("title", "")
                val description = subjObj.optString("description", "")
                val subjectType = subjObj.optInt("subjectType", 1) // 1 = Movie, 2 = Series
                val releaseDate = subjObj.optString("releaseDate", "")
                val releaseYear = releaseDate.take(4)
                val durationSeconds = subjObj.optLong("duration", 0L)
                val durationFormatted = if (durationSeconds > 0) "${durationSeconds / 60}m" else ""
                val genre = subjObj.optString("genre", "")
                val country = subjObj.optString("countryName", "")
                val imdbRating = subjObj.optString("imdbRatingValue", "")
                val imdbRatingCount = subjObj.optInt("imdbRatingCount", 0)
                val subtitles = subjObj.optString("subtitles", "")
                val corner = subjObj.optString("corner", "")

                val coverObj = subjObj.optJSONObject("cover")
                val coverUrl = coverObj?.optString("url", "") ?: ""

                val stillsObj = subjObj.optJSONObject("stills")
                val backdropUrl = stillsObj?.optString("url", "") ?: coverUrl

                val trailerObj = subjObj.optJSONObject("trailer")
                val trailerVideo = trailerObj?.optJSONObject("videoAddress")
                val trailerUrl = trailerVideo?.optString("url", "") ?: ""

                val dubsList = mutableListOf<DubLanguage>()
                val dubsArray = subjObj.optJSONArray("dubs")
                if (dubsArray != null) {
                    for (i in 0 until dubsArray.length()) {
                        val dObj = dubsArray.optJSONObject(i) ?: continue
                        dubsList.add(
                            DubLanguage(
                                subjectId = dObj.optString("subjectId", ""),
                                lanName = dObj.optString("lanName", ""),
                                lanCode = dObj.optString("lanCode", ""),
                                original = dObj.optBoolean("original", false),
                                type = dObj.optInt("type", 0),
                                detailPath = dObj.optString("detailPath", "")
                            )
                        )
                    }
                }

                val seasonsArray = resourceObj.optJSONArray("seasons")
                val rawSeasonsList = mutableListOf<SeasonInfo>()
                var hasExplicitMultiEpisodesOrSeasons = false

                if (seasonsArray != null) {
                    for (i in 0 until seasonsArray.length()) {
                        val sObj = seasonsArray.optJSONObject(i) ?: continue
                        val seNum = sObj.optInt("se", 0).takeIf { it > 0 }
                            ?: sObj.optString("se").trim().toIntOrNull()?.takeIf { it > 0 }
                            ?: 0
                        val rawMaxEp = sObj.optInt("maxEp", 0).takeIf { it > 0 }
                            ?: sObj.optString("maxEp").trim().toIntOrNull()?.takeIf { it > 0 }
                            ?: 0
                        val parsedEps = parseSeasonEpisodeNumbers(
                            seasonObj = sObj,
                            maxEp = rawMaxEp,
                            resourceObj = resourceObj,
                            allowResourceFallback = seasonsArray.length() == 1
                        )
                        val maxEp = maxOf(rawMaxEp, parsedEps.lastOrNull() ?: 0)
                        val resolutions = mutableListOf<Int>()
                        val resArr = sObj.optJSONArray("resolutions")
                        if (resArr != null) {
                            for (r in 0 until resArr.length()) {
                                val rObj = resArr.optJSONObject(r)
                                val resVal = rObj?.optInt("resolution", 0) ?: 0
                                if (resVal > 0) resolutions.add(resVal)
                            }
                        }
                        if (seNum > 0 || maxEp > 0 || parsedEps.isNotEmpty()) {
                            if (seNum > 0 || maxEp > 1 || parsedEps.size > 1 || (parsedEps.firstOrNull() ?: 0) > 1) {
                                hasExplicitMultiEpisodesOrSeasons = true
                            }
                            rawSeasonsList.add(
                                SeasonInfo(
                                    seasonNumber = if (seNum > 0) seNum else 1,
                                    maxEp = if (maxEp > 0) maxEp else 1,
                                    resolutions = resolutions,
                                    episodeNumbers = parsedEps
                                )
                            )
                        }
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
                    if (rawSeasonsList.isNotEmpty()) {
                        rawSeasonsList.sortedBy { it.seasonNumber }
                    } else {
                        val fallbackParsedEps = parseSeasonEpisodeNumbers(
                            seasonObj = resourceObj,
                            maxEp = resourceObj.optInt("maxEp", 0),
                            resourceObj = dataObj,
                            allowResourceFallback = true
                        )
                        val fallbackCornerMaxEp = fallbackParsedEps.lastOrNull()
                            ?: Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").find(corner)?.groupValues?.get(1)?.toIntOrNull()
                            ?: subjObj.optInt("episodeCount", 0).takeIf { it > 0 }
                            ?: subjObj.optInt("totalEpisodes", 0).takeIf { it > 0 }
                            ?: dataObj.optInt("episodeCount", 0).takeIf { it > 0 }
                            ?: resourceObj.optInt("maxEp", 0).takeIf { it > 0 }
                            ?: 0
                        if (fallbackParsedEps.isNotEmpty() || fallbackCornerMaxEp > 0) {
                            listOf(
                                SeasonInfo(
                                    seasonNumber = 1,
                                    maxEp = fallbackCornerMaxEp,
                                    resolutions = emptyList(),
                                    episodeNumbers = fallbackParsedEps
                                )
                            )
                        } else {
                            emptyList()
                        }
                    }
                } else {
                    emptyList()
                }

                return SubjectDetailResult(
                    subjectId = realSubjectId,
                    subjectType = effectiveDetailSubjectType,
                    title = title,
                    description = description,
                    coverUrl = coverUrl,
                    backdropUrl = backdropUrl,
                    releaseDate = releaseDate,
                    releaseYear = releaseYear,
                    genre = genre,
                    country = country,
                    rating = imdbRating,
                    ratingCount = imdbRatingCount,
                    durationFormatted = durationFormatted,
                    corner = corner,
                    subtitles = subtitles,
                    isSeries = isSeries,
                    totalEpisodes = if (isSeries) finalSeasonsList.sumOf { it.episodeCount } else 0,
                    seasons = finalSeasonsList,
                    detailPath = realDetailPath,
                    hasResource = subjObj.optBoolean("hasResource", true),
                    trailerUrl = trailerUrl,
                    source = "lookr",
                    uploadBy = resourceObj.optString("uploadBy", "Lookr"),
                    dubs = dubsList,
                    rawJson = body
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching Lookr detail for dPath=$dPath, sId=$sId", e)
                return null
            }
        }

        // Run primary gogo-bff detail and H5 detail enrichment IN PARALLEL so detail page opens immediately.
        val (gogoDetail, initialH5Result) = coroutineScope {
            val gogoDeferred = async(Dispatchers.IO) {
                if (cleanSubjectId.isNotBlank() && cleanSubjectId != "0") {
                    fetchGogoSubjectDetail(cleanSubjectId, cleanPath)
                } else {
                    null
                }
            }
            val h5Deferred = async(Dispatchers.IO) {
                executeDetailCall(cleanPath, cleanSubjectId)
            }
            gogoDeferred.await() to h5Deferred.await()
        }

        var h5Result = initialH5Result
        val targetPath = gogoDetail?.detailPath?.ifBlank { cleanPath } ?: cleanPath
        val targetSid = gogoDetail?.subjectId?.ifBlank { cleanSubjectId } ?: cleanSubjectId
        if (gogoDetail == null && h5Result == null && targetPath.isNotBlank() && targetSid.isNotBlank()) {
            h5Result = executeDetailCall("", targetSid) ?: executeDetailCall(targetPath, "")
        }

        val finalDetail: SubjectDetailResult? = if (gogoDetail != null) {
            var enrichedDubs = if (gogoDetail.dubs.isNotEmpty()) gogoDetail.dubs else h5Result?.dubs.orEmpty()
            var enrichedCast = if (gogoDetail.cast.isNotEmpty()) gogoDetail.cast else h5Result?.cast.orEmpty()
            var enrichedCorner = gogoDetail.corner.ifBlank { h5Result?.corner.orEmpty() }
            var enrichedBackdrop = gogoDetail.backdropUrl.ifBlank { h5Result?.backdropUrl.orEmpty() }
            var enrichedSeasons = if (gogoDetail.seasons.isNotEmpty()) gogoDetail.seasons else h5Result?.seasons.orEmpty()

            if (enrichedDubs.isEmpty() && targetSid.isNotBlank() && targetSid != "0") {
                val bffDetail = try {
                    MovieBoxBffApiClient.fetchSubjectDetail(
                        subjectId = targetSid,
                        detailPathHint = targetPath
                    )
                } catch (_: Exception) {
                    null
                }
                if (bffDetail != null) {
                    if (bffDetail.dubs.isNotEmpty()) enrichedDubs = bffDetail.dubs
                    if (enrichedCast.isEmpty() && bffDetail.cast.isNotEmpty()) enrichedCast = bffDetail.cast
                    if (enrichedCorner.isBlank() && bffDetail.corner.isNotBlank()) enrichedCorner = bffDetail.corner
                    if (enrichedBackdrop.isBlank() && bffDetail.backdropUrl.isNotBlank()) enrichedBackdrop = bffDetail.backdropUrl
                    if (enrichedSeasons.isEmpty() && bffDetail.seasons.isNotEmpty()) enrichedSeasons = bffDetail.seasons
                }
            }

            gogoDetail.copy(
                dubs = enrichedDubs,
                cast = enrichedCast,
                corner = enrichedCorner,
                backdropUrl = enrichedBackdrop.ifBlank { gogoDetail.coverUrl },
                seasons = enrichedSeasons,
                totalEpisodes = if (gogoDetail.isSeries) enrichedSeasons.sumOf { it.episodeCount } else 0
            )
        } else {
            h5Result
        }

        if (finalDetail != null && finalDetail.title.isNotBlank()) {
            subjectDetailCache[cacheKey] = TimedCacheEntry(finalDetail)
            if (finalDetail.subjectId.isNotBlank()) {
                subjectDetailCache["${finalDetail.subjectId}|${finalDetail.detailPath}"] = TimedCacheEntry(finalDetail)
            }
        }
        finalDetail
    }

    private fun parseAllResolutions(rawRes: String): List<Int> {
        if (rawRes.isBlank()) return emptyList()
        val values = mutableSetOf<Int>()
        for (part in rawRes.split(Regex("""[,/|;]+"""))) {
            val clean = part.trim()
            if (clean.isEmpty()) continue
            val dimMatch = Regex("""(\d+)\s*[xX×]\s*(\d+)""").find(clean)
            if (dimMatch != null) {
                val w = dimMatch.groupValues[1].toIntOrNull() ?: 0
                val h = dimMatch.groupValues[2].toIntOrNull() ?: 0
                val shortSide = minOf(w, h)
                if (shortSide in 144..1080) {
                    values.add(shortSide)
                    continue
                }
            }
            val lower = clean.lowercase()
            when {
                Regex("""\b(?:8\s*k|fuhd|4\s*k|uhd|ultra\s*hd|2\s*k|w?qhd)\b""").containsMatchIn(lower) -> { /* hidden: > 1080p */ }
                Regex("""\b(?:fhd|full\s*hd)\b""").containsMatchIn(lower) -> values.add(1080)
                Regex("""\bhd\b""").containsMatchIn(lower) && !Regex("""\d{3,4}""").containsMatchIn(lower) -> values.add(720)
                else -> {
                    for (sub in clean.split(Regex("""\s+"""))) {
                        val stripped = sub.replace(Regex("""(?i)\b(?:x264|x265|h\.?264|h\.?265|hevc|av1|vp9)\b"""), "")
                        val digits = stripped.filter { it.isDigit() }.toIntOrNull()
                        if (digits != null && digits in 144..1080) {
                            values.add(digits)
                        }
                    }
                }
            }
        }
        return values.sortedDescending()
    }

    private fun fetchGogoPlayInfoStreams(subjectId: String, se: Int, ep: Int): List<MovieStream> {
        val url = "$GOGO_BFF_BASE_URL/subject/play-info?subjectId=$subjectId&se=$se&ep=$ep"
        val root = fetchGogoJson(url) ?: return emptyList()
        if (root.optInt("code", -1) != 0) return emptyList()
        val dataObj = root.optJSONObject("data") ?: return emptyList()

        val out = mutableListOf<MovieStream>()
        val sourceKeys = listOf(
            "streams" to "",
            "downloads" to "MP4",
            "dash" to "DASH",
            "hls" to "HLS"
        )
        for ((key, defaultFmt) in sourceKeys) {
            val arr = dataObj.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val sObj = arr.optJSONObject(i) ?: continue
                val streamUrl = sObj.optString("url").trim()
                if (streamUrl.isBlank()) continue
                val streamSize = sObj.optLong("size", 0L)
                val streamDuration = sObj.optLong("duration", 0L)
                if (isPlaceholderOrDummyStream(streamUrl, streamSize, streamDuration)) continue
                val rawRes = sObj.optCleanString("resolutions")
                    .ifBlank { sObj.optCleanString("resolution") }
                    .ifBlank { sObj.optCleanString("quality") }
                val resList = parseAllResolutions(rawRes)
                val signCookie = sObj.optCleanString("signCookie")
                val streamHeaders = if (signCookie.isNotBlank()) {
                    mapOf("Cookie" to signCookie)
                } else {
                    emptyMap()
                }
                val streamFormat = sObj.optCleanString("format").ifBlank {
                    when {
                        defaultFmt.isNotBlank() -> defaultFmt
                        streamUrl.contains(".mpd", ignoreCase = true) -> "DASH"
                        streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                        else -> "MP4"
                    }
                }
                val baseId = sObj.optCleanString("id", "gogo_${key}_$i")
                val codecName = sObj.optCleanString("codecName")
                val cleanSize = if (streamSize >= 65536L) streamSize else 0L
                if (resList.isEmpty()) {
                    if (Regex("""(?i)\b(?:8\s*k|fuhd|4\s*k|uhd|ultra\s*hd|2\s*k|w?qhd|1440|2160|4320)\b""").containsMatchIn(rawRes)) {
                        continue
                    }
                    out.add(
                        MovieStream(
                            id = baseId,
                            resolution = "",
                            format = streamFormat,
                            url = streamUrl,
                            size = cleanSize,
                            duration = streamDuration,
                            codecName = codecName,
                            headers = streamHeaders
                        )
                    )
                } else {
                    val isMultiRes = resList.size > 1
                    for (res in resList) {
                        out.add(
                            MovieStream(
                                id = if (isMultiRes) "${baseId}_${res}p" else baseId,
                                resolution = "${res}P",
                                format = streamFormat,
                                url = streamUrl,
                                size = if (isMultiRes) 0L else cleanSize,
                                duration = streamDuration,
                                codecName = codecName,
                                headers = streamHeaders
                            )
                        )
                    }
                }
            }
        }
        return out
    }

    private suspend fun fetchGogoResourceIndex(subjectId: String): Map<Pair<Int, Int>, List<MovieStream>> {
        resourceIndexCache[subjectId]?.takeIf { it.isFresh() }?.let { return it.value }
        val lock = resourceLocks.computeIfAbsent(subjectId) { Any() }
        return synchronized(lock) {
            resourceIndexCache[subjectId]?.takeIf { it.isFresh() }?.let { return@synchronized it.value }
            null
        } ?: run {
            val built = mutableMapOf<Pair<Int, Int>, MutableList<MovieStream>>()

            fun parsePageInto(dataObj: JSONObject, page: Int) {
                val listArr = dataObj.optJSONArray("list") ?: return
                for (i in 0 until listArr.length()) {
                    val item = listArr.optJSONObject(i) ?: continue
                    val itemSe = item.optInt("se", 0).coerceAtLeast(0)
                    val itemEp = item.optInt("ep", 0).coerceAtLeast(0)

                    val resourceLink = item.optString("resourceLink").trim()
                    if (!resourceLink.startsWith("http")) continue
                    val resSize = item.optLong("size", 0L)
                    val resDuration = item.optLong("duration", 0L)
                    if (isPlaceholderOrDummyStream(resourceLink, resSize, resDuration)) continue
                    val rawRes = item.optCleanString("resolutions")
                        .ifBlank { item.optCleanString("resolution") }
                        .ifBlank { item.optCleanString("quality") }
                    val resList = parseAllResolutions(rawRes)
                    val resFmt = when {
                        resourceLink.contains(".m3u8", ignoreCase = true) -> "HLS"
                        resourceLink.contains(".mpd", ignoreCase = true) -> "DASH"
                        else -> "MP4"
                    }
                    val baseId = item.optString("resourceId", "res_${page}_$i")
                    val codec = item.optString("codecName", "")
                    val bucket = built.getOrPut(itemSe to itemEp) { mutableListOf() }
                    val cleanResSize = if (resSize >= 65536L) resSize else 0L
                    if (resList.isEmpty()) {
                        bucket.add(
                            MovieStream(
                                id = baseId,
                                resolution = "",
                                format = resFmt,
                                url = resourceLink,
                                size = cleanResSize,
                                duration = resDuration,
                                codecName = codec,
                                headers = emptyMap()
                            )
                        )
                    } else {
                        val isMultiRes = resList.size > 1
                        for (r in resList) {
                            bucket.add(
                                MovieStream(
                                    id = if (isMultiRes) "${baseId}_${r}p" else baseId,
                                    resolution = "${r}P",
                                    format = resFmt,
                                    url = resourceLink,
                                    size = if (isMultiRes) 0L else cleanResSize,
                                    duration = resDuration,
                                    codecName = codec,
                                    headers = emptyMap()
                                )
                            )
                        }
                    }
                }
            }

            var hadError = false
            val page1Url = "$GOGO_BFF_BASE_URL/subject/resource?subjectId=$subjectId&page=1&perPage=100"
            val page1Root = fetchGogoJson(page1Url)
            if (page1Root == null || page1Root.optInt("code", -1) != 0) {
                hadError = true
            } else {
                val page1Data = page1Root.optJSONObject("data")
                if (page1Data != null) {
                    parsePageInto(page1Data, 1)
                    val pager = page1Data.optJSONObject("pager")
                    val hasMore = pager?.optBoolean("hasMore", false) ?: false
                    if (hasMore) {
                        val totalCount = pager?.optInt("totalCount", 0) ?: 0
                        val perPage = (pager?.optInt("perPage", 100) ?: 100).coerceAtLeast(1)
                        val estimatedPages = if (totalCount > 0) {
                            ((totalCount + perPage - 1) / perPage).coerceIn(2, 25)
                        } else {
                            10
                        }
                        val nextPages = (2..estimatedPages).toList()
                        for (batch in nextPages.chunked(4)) {
                            val fetchedBatch = coroutineScope {
                                batch.map { p ->
                                    async(Dispatchers.IO) {
                                        val url = "$GOGO_BFF_BASE_URL/subject/resource?subjectId=$subjectId&page=$p&perPage=100"
                                        p to fetchGogoJson(url)
                                    }
                                }.awaitAll()
                            }
                            var reachedEnd = false
                            for ((p, root) in fetchedBatch) {
                                if (root == null || root.optInt("code", -1) != 0) {
                                    hadError = true
                                    continue
                                }
                                val dObj = root.optJSONObject("data") ?: run {
                                    hadError = true
                                    continue
                                }
                                val arr = dObj.optJSONArray("list")
                                if (arr == null || arr.length() == 0) {
                                    reachedEnd = true
                                    continue
                                }
                                parsePageInto(dObj, p)
                                if (dObj.optJSONObject("pager")?.optBoolean("hasMore", false) != true) {
                                    reachedEnd = true
                                }
                            }
                            if (reachedEnd) break
                        }
                    }
                }
            }

            val immutable: Map<Pair<Int, Int>, List<MovieStream>> = built.mapValues { it.value.toList() }
            if (immutable.isNotEmpty() && !hadError) {
                resourceIndexCache[subjectId] = TimedCacheEntry(immutable)
            }
            immutable
        }
    }

    private suspend fun fetchGogoResourceStreams(subjectId: String, se: Int, ep: Int): List<MovieStream> {
        val targetSe = if (se < 0) 0 else se
        val targetEp = if (ep < 0) 0 else ep
        val index = fetchGogoResourceIndex(subjectId)
        return index[targetSe to targetEp].orEmpty()
    }

    /**
     * Fetch video streams for Lookr (and fallback for MovieBox) media item.
     * Primary: api.lookr.cloud/wefeed-gogo-bff/subject/play-info (DASH with signCookie)
     *          + /subject/resource (direct signed MP4 strictly matched on exact se/ep).
     * Never falls back to another episode or season when stream is unavailable.
     */
    suspend fun fetchStreams(
        subjectId: String,
        detailPath: String = "",
        se: Int = 0,
        ep: Int = 0
    ): List<MovieStream> = withContext(Dispatchers.IO) {
        val cleanSubjectId = subjectId.trim().removePrefix("lookr_")
        if (cleanSubjectId.isBlank() && detailPath.isBlank()) return@withContext emptyList()

        val cacheKey = "${cleanSubjectId}|${detailPath.trim()}|$se|$ep"
        streamCache[cacheKey]?.takeIf { it.isFresh() }?.let { return@withContext it.value }

        // 1. Primary live gogo-bff endpoints IN PARALLEL (exact se, ep only)
        if (cleanSubjectId.isNotBlank() && cleanSubjectId != "0") {
            val (playInfoStreams, resourceStreams) = coroutineScope {
                val playDeferred = async(Dispatchers.IO) {
                    fetchGogoPlayInfoStreams(cleanSubjectId, se, ep)
                }
                val resDeferred = async(Dispatchers.IO) {
                    fetchGogoResourceStreams(cleanSubjectId, se, ep)
                }
                playDeferred.await() to resDeferred.await()
            }
            val combined = mutableListOf<MovieStream>()
            combined.addAll(playInfoStreams)

            for (rs in resourceStreams) {
                val rsRes = rs.resolution.filter { it.isDigit() }.toIntOrNull() ?: 0
                if (combined.none {
                    it.url == rs.url && (it.resolution.filter { c -> c.isDigit() }.toIntOrNull() ?: 0) == rsRes
                }) {
                    combined.add(rs)
                }
            }

            if (combined.isNotEmpty()) {
                val sorted = combined.sortedWith(
                    compareByDescending<MovieStream> {
                        it.resolution.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                    }.thenBy {
                        if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                    }.thenBy {
                        com.example.ui.home.components.VideoHardwareHelper.codecPriority(it.codecName)
                    }
                )
                val seenRes = mutableSetOf<Int>()
                val deduped = mutableListOf<MovieStream>()
                for (s in sorted) {
                    val res = s.resolution.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                    if (res > 0) {
                        if (seenRes.add(res)) deduped.add(s)
                    } else {
                        deduped.add(s)
                    }
                }
                if (resourceIndexCache.containsKey(cleanSubjectId)) {
                    streamCache[cacheKey] = TimedCacheEntry(deduped)
                }
                return@withContext deduped
            }
        }

        // 2. Fallback to H5 play endpoint (exact se, ep only — no alternate episode/season fallback)
        fun executePlayCall(sid: String, dpath: String, callSe: Int, callEp: Int): List<MovieStream> {
            val query = buildString {
                if (sid.isNotBlank()) {
                    append("subjectId=").append(sid)
                }
                if (dpath.isNotBlank()) {
                    if (isNotEmpty()) append("&")
                    append("detailPath=").append(URLEncoder.encode(dpath, "UTF-8"))
                }
                if (callSe > 0 || callEp > 0) {
                    if (isNotEmpty()) append("&")
                    append("se=").append(callSe).append("&ep=").append(callEp)
                } else {
                    if (isNotEmpty()) append("&")
                    append("se=0&ep=0")
                }
            }

            val url = "$H5_PLAY_BASE_URL?$query"
            try {
                val (isOk, code, bytes) = executeWithAuthRetry { bearer ->
                    Request.Builder()
                        .url(url)
                        .addHeader("origin", "https://fzmovienow.top")
                        .addHeader("referer", "https://fzmovienow.top/")
                        .addHeader("accept", "application/json")
                        .addHeader("x-source", "lookr")
                        .addHeader("authorization", bearer)
                        .addHeader("user-agent", "okhttp/4.12.0")
                        .build()
                }.use { response ->
                    Triple(response.isSuccessful, response.code, response.body?.bytes())
                }
                if (!isOk || bytes == null || bytes.isEmpty()) {
                    Log.w(TAG, "fetchStreams failed code=$code for query: $query")
                    return emptyList()
                }

                val body = decodeResponseBody(bytes)
                val root = JSONObject(body)
                val dataObj = root.optJSONObject("data") ?: return emptyList()

                val streams = mutableListOf<MovieStream>()
                val sourceKeys = listOf(
                    "streams" to "MP4",
                    "downloads" to "MP4",
                    "dash" to "DASH",
                    "hls" to "HLS"
                )
                for ((key, defaultFmt) in sourceKeys) {
                    val arr = dataObj.optJSONArray(key) ?: continue
                    for (i in 0 until arr.length()) {
                        val sObj = arr.optJSONObject(i) ?: continue
                        val streamUrl = sObj.optString("url").trim()
                        if (streamUrl.isBlank()) continue
                        val size = sObj.optLong("size", 0L)
                        val duration = sObj.optLong("duration", 0L)
                        if (isPlaceholderOrDummyStream(streamUrl, size, duration)) continue
                        val rawRes = sObj.optCleanString("resolutions")
                            .ifBlank { sObj.optCleanString("resolution") }
                            .ifBlank { sObj.optCleanString("quality") }
                        val resList = parseAllResolutions(rawRes)
                        val signCookie = sObj.optCleanString("signCookie")
                        val streamHeaders = if (signCookie.isNotBlank()) {
                            mapOf("Cookie" to signCookie)
                        } else {
                            emptyMap()
                        }
                        val format = sObj.optCleanString("format").ifBlank {
                            when {
                                streamUrl.contains(".mpd", ignoreCase = true) -> "DASH"
                                streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                                else -> defaultFmt
                            }
                        }
                        val baseId = sObj.optCleanString("id", "h5_${key}_$i")
                        val codecName = sObj.optCleanString("codecName")
                        val cleanSize = if (size >= 65536L) size else 0L
                        if (resList.isEmpty()) {
                            streams.add(
                                MovieStream(
                                    id = baseId,
                                    resolution = "",
                                    format = format,
                                    url = streamUrl,
                                    size = cleanSize,
                                    duration = duration,
                                    codecName = codecName,
                                    headers = streamHeaders
                                )
                            )
                        } else {
                            val isMultiRes = resList.size > 1
                            for (res in resList) {
                                streams.add(
                                    MovieStream(
                                        id = if (isMultiRes) "${baseId}_${res}p" else baseId,
                                        resolution = "${res}P",
                                        format = format,
                                        url = streamUrl,
                                        size = if (isMultiRes) 0L else cleanSize,
                                        duration = duration,
                                        codecName = codecName,
                                        headers = streamHeaders
                                    )
                                )
                            }
                        }
                    }
                }
                val sorted = streams.sortedWith(
                    compareByDescending<MovieStream> {
                        it.resolution.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                    }.thenBy {
                        if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                    }.thenBy {
                        com.example.ui.home.components.VideoHardwareHelper.codecPriority(it.codecName)
                    }
                )
                val seenRes = mutableSetOf<Int>()
                val deduped = mutableListOf<MovieStream>()
                for (s in sorted) {
                    val res = s.resolution.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                    if (res > 0) {
                        if (seenRes.add(res)) deduped.add(s)
                    } else {
                        deduped.add(s)
                    }
                }
                return deduped
            } catch (e: Exception) {
                Log.e(TAG, "Error executing play call for sid=$sid, dpath=$dpath, se=$callSe, ep=$callEp", e)
                return emptyList()
            }
        }

        var results = executePlayCall(cleanSubjectId, detailPath, se, ep)
        if (results.isEmpty() && cleanSubjectId.isNotBlank() && detailPath.isNotBlank()) {
            results = executePlayCall(cleanSubjectId, "", se, ep)
        }
        if (results.isEmpty() && detailPath.isNotBlank()) {
            results = executePlayCall("", detailPath, se, ep)
        }

        // Do NOT fall back to ep 0/1 or another season when stream is unavailable
        results
    }

    /**
     * Search suggestions from Lookr
     * GET /wefeed-gogo-bff/subject/search-suggest?keyword={keyword}&perPage=10
     */
    suspend fun fetchSearchSuggestions(keyword: String): List<String> = withContext(Dispatchers.IO) {
        if (keyword.isBlank()) return@withContext emptyList()
        val encodedKeyword = URLEncoder.encode(keyword.trim(), "UTF-8")
        val url = "https://api.lookr.cloud/wefeed-gogo-bff/subject/search-suggest?keyword=$encodedKeyword&perPage=10"
        try {
            val body = executeWithAuthRetry { bearer ->
                val timestamp = System.currentTimeMillis()
                Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "okhttp/4.12.0")
                    .addHeader("x-client-info", CLIENT_INFO)
                    .addHeader("x-client-status", "0")
                    .addHeader("x-tr-signature", "$timestamp|2|")
                    .addHeader("authorization", bearer)
                    .build()
            }.use { response ->
                if (!response.isSuccessful) "" else response.body?.string().orEmpty()
            }
            if (body.isBlank()) {
                return@withContext emptyList()
            }

            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return@withContext emptyList()
            val itemsArray = dataObj.optJSONArray("items") ?: return@withContext emptyList()

            val suggestions = mutableListOf<String>()
            for (i in 0 until itemsArray.length()) {
                val item = itemsArray.optJSONObject(i) ?: continue
                val word = item.optString("word").trim()
                if (word.isNotBlank()) {
                    suggestions.add(word)
                }
            }
            suggestions.distinct()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching Lookr search suggestions for keyword=$keyword", e)
            emptyList()
        }
    }

    /**
     * Search movies/series/anime from Lookr v3 search
     * POST /wefeed-gogo-bff/subject/search/v3
     * body: {"page":"1","perPage":"10","keyword":"...","subjectType":"0"}
     */
    suspend fun searchMovies(
        keyword: String,
        page: Int = 1,
        perPage: Int = 10
    ): List<MovieItem> = withContext(Dispatchers.IO) {
        if (keyword.isBlank()) return@withContext emptyList()
        val url = "https://api.lookr.cloud/wefeed-gogo-bff/subject/search/v3"

        val jsonBody = JSONObject().apply {
            put("page", page.toString())
            put("perPage", perPage.toString())
            put("keyword", keyword.trim())
            put("subjectType", "0")
        }

        val requestBody = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        try {
            val (isOk, code, body) = executeWithAuthRetry { bearer ->
                val timestamp = System.currentTimeMillis()
                Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .addHeader("User-Agent", "okhttp/4.12.0")
                    .addHeader("x-client-info", CLIENT_INFO)
                    .addHeader("x-client-status", "0")
                    .addHeader("x-tr-signature", "$timestamp|2|")
                    .addHeader("authorization", bearer)
                    .build()
            }.use { response ->
                Triple(response.isSuccessful, response.code, response.body?.string().orEmpty())
            }
            if (!isOk || body.isBlank()) {
                Log.w(TAG, "Lookr searchMovies failed code=$code")
                return@withContext emptyList()
            }

            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return@withContext emptyList()
            val cardsArray = dataObj.optJSONArray("cards") ?: return@withContext emptyList()

            val results = mutableListOf<MovieItem>()
            for (i in 0 until cardsArray.length()) {
                val cardObj = cardsArray.optJSONObject(i) ?: continue
                val subjectObj = cardObj.optJSONObject("subject") ?: continue

                val id = subjectObj.optString("subjectId")
                val title = subjectObj.optString("title")
                val description = subjectObj.optString("description")
                val releaseDate = subjectObj.optString("releaseDate")
                val durationSeconds = subjectObj.optLong("durationSeconds", 0L)
                val genre = subjectObj.optString("genre")
                val country = subjectObj.optString("countryName")
                val imdbRating = subjectObj.optString("imdbRatingValue")

                val coverObj = subjectObj.optJSONObject("cover")
                val coverUrl = coverObj?.optString("url").orEmpty()

                val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                val rawCorner = subjectObj.optString("corner")
                val rawSubjType = subjectObj.optInt("subjectType", 0)
                val effectiveSubjectType = when {
                    rawSubjType > 0 -> rawSubjType
                    genre.contains("Music", ignoreCase = true) -> 6
                    genre.contains("Kids", ignoreCase = true) -> 5
                    genre.contains("Sport", ignoreCase = true) -> 9
                    rawCorner.contains("Season", ignoreCase = true) || rawCorner.contains("Series", ignoreCase = true) -> 2
                    else -> 1
                }
                val isSeries = when {
                    effectiveSubjectType == 6 -> false
                    effectiveSubjectType == 1 -> false
                    effectiveSubjectType == 2 || effectiveSubjectType == 7 -> true
                    else -> false
                }

                val detailPath = subjectObj.optString("detailPath")

                results.add(
                    MovieItem(
                        id = id,
                        title = title,
                        description = description,
                        coverUrl = coverUrl,
                        releaseYear = year,
                        releaseDate = releaseDate,
                        country = country,
                        genre = genre,
                        rating = imdbRating,
                        duration = if (durationSeconds > 0) "${durationSeconds / 60}m" else "",
                        detailPath = detailPath,
                        source = "lookr",
                        isShort = effectiveSubjectType == 7,
                        isSeries = isSeries,
                        corner = rawCorner,
                        customHeaders = LOOKR_VIDEO_HEADERS,
                        subjectType = effectiveSubjectType
                    )
                )
            }
            results
        } catch (e: Exception) {
            Log.e(TAG, "Error performing Lookr search for keyword=$keyword", e)
            emptyList()
        }
    }
}
