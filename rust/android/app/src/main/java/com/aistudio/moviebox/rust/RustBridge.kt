package com.aistudio.moviebox.rust

import com.aistudio.moviebox.rust.data.ActorProfile
import com.aistudio.moviebox.rust.data.CastActor
import com.aistudio.moviebox.rust.data.DubLanguage
import com.aistudio.moviebox.rust.data.HomeFeed
import com.aistudio.moviebox.rust.data.HomeSection
import com.aistudio.moviebox.rust.data.MovieItem
import com.aistudio.moviebox.rust.data.PlayResult
import com.aistudio.moviebox.rust.data.SeasonInfo
import com.aistudio.moviebox.rust.data.StreamItem
import com.aistudio.moviebox.rust.data.SubjectDetail
import com.aistudio.moviebox.rust.data.SubtitleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object RustBridge {
    init {
        System.loadLibrary("moviebox_rust")
    }

    private external fun nativeRefreshToken(): String
    private external fun nativeFetchHome(tab: String): String
    private external fun nativeFetchCollection(tag: String, subTag: String, opId: String, page: Int): String
    private external fun nativeSearch(keyword: String, page: Int): String
    private external fun nativeFetchDetail(subjectId: String): String
    private external fun nativeFetchStreams(subjectId: String, season: Int, episode: Int): String
    private external fun nativeFetchActor(staffId: String, name: String, avatarUrl: String, role: String): String
    private external fun nativeStartDownload(id: String, url: String, destPath: String, headersJson: String)
    private external fun nativePauseDownload(id: String)
    private external fun nativeCancelDownload(id: String)
    private external fun nativeDownloadsJson(): String

    suspend fun refreshToken(): String = withContext(Dispatchers.IO) {
        val env = JSONObject(nativeRefreshToken())
        env.optString("data", "")
    }

    suspend fun fetchHome(tab: String): Result<HomeFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val env = JSONObject(nativeFetchHome(tab))
            if (!env.optBoolean("ok", false)) {
                throw IllegalStateException(env.optString("error", "Failed to load feed"))
            }
            val data = env.getJSONObject("data")
            val banners = parseMovieList(data.optJSONArray("banners"))
            val secArr = data.optJSONArray("sections") ?: JSONArray()
            val sections = buildList {
                for (i in 0 until secArr.length()) {
                    val o = secArr.optJSONObject(i) ?: continue
                    val tabsArr = o.optJSONArray("subTabs") ?: JSONArray()
                    val subTabs = buildList {
                        for (t in 0 until tabsArr.length()) add(tabsArr.optString(t))
                    }
                    add(
                        HomeSection(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            tagName = o.optString("tagName"),
                            subTag = o.optString("subTag"),
                            opId = o.optString("opId"),
                            showRank = o.optBoolean("showRank", false),
                            subTabs = subTabs,
                            items = parseMovieList(o.optJSONArray("items"))
                        )
                    )
                }
            }
            HomeFeed(tab = data.optString("tab", tab), banners = banners, sections = sections)
        }
    }

    suspend fun fetchCollection(tag: String, subTag: String, opId: String, page: Int = 1): Result<List<MovieItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = JSONObject(nativeFetchCollection(tag, subTag, opId, page))
                if (!env.optBoolean("ok", false)) {
                    throw IllegalStateException(env.optString("error", "Failed to load collection"))
                }
                parseMovieList(env.optJSONArray("data"))
            }
        }

    suspend fun search(keyword: String, page: Int = 1): Result<List<MovieItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = JSONObject(nativeSearch(keyword, page))
                if (!env.optBoolean("ok", false)) {
                    throw IllegalStateException(env.optString("error", "Search failed"))
                }
                parseMovieList(env.optJSONArray("data"))
            }
        }

    suspend fun fetchDetail(subjectId: String): Result<SubjectDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = JSONObject(nativeFetchDetail(subjectId))
                if (!env.optBoolean("ok", false)) {
                    throw IllegalStateException(env.optString("error", "Failed to load details"))
                }
                val d = env.getJSONObject("data")
                val seArr = d.optJSONArray("seasons") ?: JSONArray()
                val seasons = buildList {
                    for (i in 0 until seArr.length()) {
                        val s = seArr.optJSONObject(i) ?: continue
                        val rArr = s.optJSONArray("resolutions") ?: JSONArray()
                        val resList = buildList { for (j in 0 until rArr.length()) add(rArr.optString(j)) }
                        add(SeasonInfo(s.optInt("seasonNumber"), s.optInt("maxEpisode"), resList))
                    }
                }
                val dArr = d.optJSONArray("dubs") ?: JSONArray()
                val dubs = buildList {
                    for (i in 0 until dArr.length()) {
                        val obj = dArr.optJSONObject(i) ?: continue
                        add(DubLanguage(obj.optString("subjectId"), obj.optString("language"), obj.optString("detailPath")))
                    }
                }
                val cArr = d.optJSONArray("cast") ?: JSONArray()
                val cast = buildList {
                    for (i in 0 until cArr.length()) {
                        val obj = cArr.optJSONObject(i) ?: continue
                        add(
                            CastActor(
                                staffId = obj.optString("staffId"),
                                name = obj.optString("name"),
                                character = obj.optString("character"),
                                role = obj.optString("role"),
                                avatarUrl = obj.optString("avatarUrl")
                            )
                        )
                    }
                }
                SubjectDetail(
                    subjectId = d.optString("subjectId"),
                    title = d.optString("title"),
                    description = d.optString("description"),
                    posterUrl = d.optString("posterUrl"),
                    backdropUrl = d.optString("backdropUrl"),
                    rating = d.optString("rating"),
                    year = d.optString("year"),
                    country = d.optString("country"),
                    genre = d.optString("genre"),
                    uploadedBy = d.optString("uploadedBy"),
                    durationSeconds = d.optLong("durationSeconds", 0L),
                    isSeries = d.optBoolean("isSeries", false),
                    detailPath = d.optString("detailPath"),
                    seasons = seasons,
                    dubs = dubs,
                    cast = cast
                )
            }
        }

    suspend fun fetchStreams(subjectId: String, season: Int, episode: Int): Result<PlayResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = JSONObject(nativeFetchStreams(subjectId, season, episode))
                if (!env.optBoolean("ok", false)) {
                    throw IllegalStateException(env.optString("error", "No streams available"))
                }
                val d = env.getJSONObject("data")
                val sArr = d.optJSONArray("streams") ?: JSONArray()
                val streams = buildList {
                    for (i in 0 until sArr.length()) {
                        val o = sArr.optJSONObject(i) ?: continue
                        val hdrObj = o.optJSONObject("headers") ?: JSONObject()
                        val hdrs = mutableMapOf<String, String>()
                        val keys = hdrObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            hdrs[k] = hdrObj.optString(k)
                        }
                        add(
                            StreamItem(
                                id = o.optString("id"),
                                resolution = o.optString("resolution"),
                                resolutionValue = o.optInt("resolutionValue", 720),
                                format = o.optString("format", "MP4"),
                                url = o.optString("url"),
                                sizeBytes = o.optLong("sizeBytes", 0L),
                                durationSeconds = o.optLong("durationSeconds", 0L),
                                codecName = o.optString("codecName"),
                                isPremiumQuality = o.optBoolean("isPremiumQuality", false),
                                headers = hdrs
                            )
                        )
                    }
                }
                val subArr = d.optJSONArray("subtitles") ?: JSONArray()
                val subs = buildList {
                    for (i in 0 until subArr.length()) {
                        val o = subArr.optJSONObject(i) ?: continue
                        add(SubtitleItem(o.optString("id"), o.optString("lan"), o.optString("lanName"), o.optString("url")))
                    }
                }
                PlayResult(streams = streams, subtitles = subs, hasResource = d.optBoolean("hasResource", streams.isNotEmpty()))
            }
        }

    suspend fun fetchActor(actor: CastActor): Result<ActorProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = JSONObject(nativeFetchActor(actor.staffId, actor.name, actor.avatarUrl, actor.role))
                if (!env.optBoolean("ok", false)) {
                    throw IllegalStateException(env.optString("error", "Actor unavailable"))
                }
                val d = env.getJSONObject("data")
                ActorProfile(
                    staffId = d.optString("staffId"),
                    name = d.optString("name"),
                    role = d.optString("role"),
                    avatarUrl = d.optString("avatarUrl"),
                    bio = d.optString("bio"),
                    filmography = parseMovieList(d.optJSONArray("filmography"))
                )
            }
        }

    fun startDownload(id: String, url: String, destPath: String, headers: Map<String, String>) {
        val hdr = JSONObject().apply { headers.forEach { (k, v) -> put(k, v) } }.toString()
        nativeStartDownload(id, url, destPath, hdr)
    }

    fun pauseDownload(id: String) = nativePauseDownload(id)

    fun cancelDownload(id: String) = nativeCancelDownload(id)

    suspend fun pollDownloads(): JSONArray = withContext(Dispatchers.IO) {
        val env = JSONObject(nativeDownloadsJson())
        env.optJSONArray("data") ?: JSONArray()
    }

    private fun parseMovieList(arr: JSONArray?): List<MovieItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MovieItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        posterUrl = o.optString("posterUrl"),
                        backdropUrl = o.optString("backdropUrl"),
                        rating = o.optString("rating"),
                        year = o.optString("year"),
                        genre = o.optString("genre"),
                        country = o.optString("country"),
                        cornerBadge = o.optString("cornerBadge"),
                        description = o.optString("description"),
                        detailPath = o.optString("detailPath"),
                        isSeries = o.optBoolean("isSeries", false),
                        isShort = o.optBoolean("isShort", false),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        rank = o.optInt("rank", i + 1),
                        subjectType = o.optInt("subjectType", 1)
                    )
                )
            }
        }
    }
}
