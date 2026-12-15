package com.example.data.api

import android.util.Base64
import android.util.Log
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.SaavnAlbumItem
import com.example.data.model.SaavnHomeData
import com.example.data.model.SaavnPlaylistItem
import com.example.data.model.SaavnSongItem
import com.example.data.model.toSaavnMovieItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object JioSaavnDecoder {
    private const val DES_KEY = "38346591"

    fun decryptMediaUrl(encryptedUrl: String, bitrate: String = "320"): String? {
        if (encryptedUrl.isBlank()) return null
        return try {
            val key = SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, key)

            val decodedBytes = Base64.decode(encryptedUrl.trim(), Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            var decryptedUrl = String(decryptedBytes, Charsets.UTF_8).trim()

            // Bitrate replacement (_96.mp4 / _160.mp4 / _320.mp4)
            decryptedUrl = decryptedUrl.replace(Regex("_\\d+\\.mp4"), "_$bitrate.mp4")
            decryptedUrl = decryptedUrl.replace(Regex("_\\d+\\.m4a"), "_$bitrate.m4a")

            // Ensure HTTPS
            if (decryptedUrl.startsWith("http://")) {
                decryptedUrl = decryptedUrl.replaceFirst("http://", "https://")
            }
            decryptedUrl
        } catch (e: Exception) {
            Log.e("JioSaavnDecoder", "Decryption failed for URL: $encryptedUrl", e)
            null
        }
    }
}

object JioSaavnApiClient {
    private const val TAG = "JioSaavnApiClient"

    // Multi-server mirrors for high resilience:
    // If one server or API domain is rate limited, expired, or down,
    // the client automatically falls back to secondary and tertiary mirrors!
    private val API_BASE_URLS = listOf(
        "https://www.jiosaavn.com/api.php",
        "https://saavn.com/api.php",
        "https://www.saavn.com/api.php"
    )

    private val API_CONTEXTS = listOf(
        "ctx=web6dot0&api_version=4",
        "ctx=android&api_version=4",
        "ctx=wap6dot0&api_version=4"
    )

    @Volatile
    private var currentServerIndex = 0

    @Volatile
    private var currentContextIndex = 0

    @Volatile
    private var cachedHomeData: SaavnHomeData? = null

    @Volatile
    private var cachedHomeAtMs: Long = 0L

    private const val HOME_CACHE_TTL_MS = 5L * 60L * 1000L

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Sanitizes and cleans text so raw JSON or bracketed data like "{}" never appears in the UI.
     */
    fun cleanText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var str = input.trim()

        // Clean out literal raw empty JSON brackets or object indicators
        if (str == "{}" || str == "[]" || str == "null" || str == "{ }") {
            return ""
        }

        // If string contains or begins with JSON structure, parse out readable contents
        if (str.startsWith("{") || str.startsWith("[") || str.contains("{\"") || str.contains("\":")) {
            str = extractReadableTextFromJson(str)
        }

        // Remove any residual braces or raw JSON artifacts
        str = str.replace(Regex("""\{.*?\}"""), "").trim()
        str = str.replace("{", "").replace("}", "").trim()

        // HTML entity decoding and tag stripping
        return str
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("<.*?>"), "") // Strip HTML tags
            .replace(Regex("\\s+"), " ") // Normalize multiple spaces
            .trim()
    }

    /**
     * Extracts human-readable text from raw JSON string (e.g. artist maps, subtitles).
     */
    private fun extractReadableTextFromJson(jsonStr: String): String {
        return try {
            val trimmed = jsonStr.trim()
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                // 1. Check primary_artists list
                val primaryArtists = obj.optJSONArray("primary_artists")
                if (primaryArtists != null && primaryArtists.length() > 0) {
                    val names = mutableListOf<String>()
                    for (i in 0 until primaryArtists.length()) {
                        val artistObj = primaryArtists.optJSONObject(i)
                        val name = artistObj?.optString("name", "") ?: ""
                        if (name.isNotBlank()) names.add(name)
                    }
                    if (names.isNotEmpty()) return names.joinToString(", ")
                }
                // 2. Check artists list
                val artists = obj.optJSONArray("artists")
                if (artists != null && artists.length() > 0) {
                    val names = mutableListOf<String>()
                    for (i in 0 until artists.length()) {
                        val artistObj = artists.optJSONObject(i)
                        val name = artistObj?.optString("name", "") ?: ""
                        if (name.isNotBlank()) names.add(name)
                    }
                    if (names.isNotEmpty()) return names.joinToString(", ")
                }
                // 3. Check simple name or title or firstname
                val name = obj.optString("name", obj.optString("title", obj.optString("firstname", "")))
                if (name.isNotBlank() && !name.startsWith("{")) return name
                ""
            } else if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                val names = mutableListOf<String>()
                for (i in 0 until array.length()) {
                    val item = array.opt(i)
                    if (item is JSONObject) {
                        val n = item.optString("name", item.optString("title", ""))
                        if (n.isNotBlank()) names.add(n)
                    } else if (item is String && item.isNotBlank() && !item.startsWith("{")) {
                        names.add(item)
                    }
                }
                names.joinToString(", ")
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun getHighQualityImage(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return url
            .replace("150x150", "500x500")
            .replace("50x50", "500x500")
            .replace("http://", "https://")
    }

    private fun getActiveBaseUrl(): String {
        return API_BASE_URLS[currentServerIndex % API_BASE_URLS.size]
    }

    private fun getActiveContext(): String {
        return API_CONTEXTS[currentContextIndex % API_CONTEXTS.size]
    }

    /**
     * Automatically rotate to the next backup server mirror if the current one expires or fails.
     */
    private fun rotateToBackupServer() {
        val nextServer = (currentServerIndex + 1) % API_BASE_URLS.size
        val nextContext = (currentContextIndex + 1) % API_CONTEXTS.size
        currentServerIndex = nextServer
        currentContextIndex = nextContext
        Log.w(TAG, "Rotated to backup JioSaavn server: ${getActiveBaseUrl()} context: ${getActiveContext()}")
    }

    private fun buildRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "en-US,en;q=0.9,hi;q=0.8")
            .header("Cookie", "L=hindi%2Cenglish; gdpr_acceptance=true; DL=english")
            .build()
    }

    /**
     * Safely executes an HTTP call with automatic fallback and failover between mirror servers.
     */
    private fun executeWithFailover(callQuery: String): String? {
        for (attempt in 0 until (API_BASE_URLS.size * 2)) {
            val base = getActiveBaseUrl()
            val ctx = getActiveContext()
            val sep = if (callQuery.contains("?")) "&" else "?"
            val ctxParam = if (callQuery.contains("ctx=")) "" else "&$ctx"
            val formatParam = if (callQuery.contains("_format=")) "" else "&_format=json&_marker=0"
            val fullUrl = if (callQuery.startsWith("http")) callQuery else "$base$sep$callQuery$ctxParam$formatParam"

            try {
                val response = httpClient.newCall(buildRequest(fullUrl)).execute()
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank() && !body.contains("\"error\":\"API_EXPIRED\"")) {
                    return body
                } else {
                    Log.w(TAG, "Server $base returned code ${response.code}, rotating...")
                    rotateToBackupServer()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Network failure calling $base: ${e.message}, rotating to next mirror...")
                rotateToBackupServer()
            }
        }
        return null
    }

    private fun parseSongObject(obj: JSONObject): SaavnSongItem {
        val id = obj.optString("id", obj.optString("songid", ""))
        val title = cleanText(obj.optString("title", obj.optString("song", "")))
        val rawSubtitle = obj.optString("subtitle", "")
        val subtitle = cleanText(rawSubtitle)
        val moreInfo = obj.optJSONObject("more_info")

        // Safely extract artist names without raw JSON objects
        var artistName = ""
        val artistMapObj = moreInfo?.optJSONObject("artistMap")
        if (artistMapObj != null) {
            val primaryArray = artistMapObj.optJSONArray("primary_artists")
            if (primaryArray != null && primaryArray.length() > 0) {
                val names = mutableListOf<String>()
                for (k in 0 until primaryArray.length()) {
                    val aObj = primaryArray.optJSONObject(k)
                    val aName = aObj?.optString("name", "") ?: ""
                    if (aName.isNotBlank()) names.add(aName)
                }
                if (names.isNotEmpty()) artistName = names.joinToString(", ")
            }
        }

        if (artistName.isBlank()) {
            artistName = cleanText(
                moreInfo?.optString("singers") ?:
                moreInfo?.optString("music") ?:
                obj.optString("primary_artists", obj.optString("singers", subtitle))
            )
        }

        val album = cleanText(
            moreInfo?.optString("album") ?:
            obj.optString("album", "")
        )
        val albumId = moreInfo?.optString("album_id") ?: obj.optString("albumid", "")
        val durationStr = moreInfo?.optString("duration") ?: obj.optString("duration", "0")
        val durationSec = durationStr.toIntOrNull() ?: 0

        val rawImage = obj.optString("image", moreInfo?.optString("image", ""))
        val image = getHighQualityImage(rawImage)

        val encryptedMediaUrl = moreInfo?.optString("encrypted_media_url") ?:
            obj.optString("encrypted_media_url", "")

        val hasLyrics = (moreInfo?.optString("has_lyrics") ?: obj.optString("has_lyrics", "false")) == "true"
        val lyricsId = moreInfo?.optString("lyrics_id") ?: obj.optString("lyrics_id", "")
        val copyright = cleanText(moreInfo?.optString("copyright_text") ?: obj.optString("copyright_text", ""))
        val releaseDate = moreInfo?.optString("release_date") ?: obj.optString("release_date", "")
        val year = obj.optString("year", "")
        val language = cleanText(obj.optString("language", "hindi"))
        val playCount = (moreInfo?.optString("play_count") ?: "0").toLongOrNull() ?: 0L

        return SaavnSongItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = artistName,
            album = album,
            albumId = albumId,
            durationSec = durationSec,
            image = image,
            encryptedMediaUrl = encryptedMediaUrl,
            hasLyrics = hasLyrics,
            lyricsId = lyricsId,
            copyright = copyright,
            releaseDate = releaseDate,
            year = year,
            language = language,
            playCount = playCount
        )
    }

    private fun parseAlbumObject(obj: JSONObject): SaavnAlbumItem {
        val id = obj.optString("id", obj.optString("albumid", ""))
        val title = cleanText(obj.optString("title", obj.optString("name", "")))
        val subtitle = cleanText(obj.optString("subtitle", ""))
        val rawImage = obj.optString("image", "")
        val image = getHighQualityImage(rawImage)
        val artist = cleanText(obj.optString("artist", obj.optString("primary_artists", subtitle)))
        val year = obj.optString("year", "")
        val language = cleanText(obj.optString("language", ""))
        val songCount = obj.optInt("song_count", 0)

        return SaavnAlbumItem(
            id = id,
            title = title,
            subtitle = subtitle,
            image = image,
            artist = artist,
            year = year,
            language = language,
            songCount = songCount
        )
    }

    private fun parsePlaylistObject(obj: JSONObject): SaavnPlaylistItem {
        val id = obj.optString("id", obj.optString("listid", ""))
        val title = cleanText(obj.optString("title", obj.optString("listname", "")))
        val subtitle = cleanText(obj.optString("subtitle", ""))
        val rawImage = obj.optString("image", "")
        val image = getHighQualityImage(rawImage)
        val songCount = obj.optInt("song_count", obj.optInt("count", 0))
        val followerCount = obj.optLong("follower_count", 0L)

        return SaavnPlaylistItem(
            id = id,
            title = title,
            subtitle = subtitle,
            image = image,
            songCount = songCount,
            followerCount = followerCount
        )
    }

    /**
     * Parse MediaItem from JioSaavn JSON object (Mixed content: Song, Album, Playlist, Artist)
     */
    fun parseMediaItem(obj: JSONObject, defaultType: MediaType? = null): MediaItem {
        val rawType = obj.optString("type", "").lowercase().trim()
        val moreInfo = obj.optJSONObject("more_info")

        val encryptedMediaUrl = (moreInfo?.optString("encrypted_media_url")
            ?: obj.optString("encrypted_media_url", "")).trim()
        val permaUrl = (obj.optString("perma_url")
            .ifBlank { moreInfo?.optString("perma_url").orEmpty() }).trim()
        val stationQuery = cleanText(
            moreInfo?.optString("query")
                ?.ifBlank { moreInfo.optString("featured_station_type") }
                ?.ifBlank { obj.optString("station_display_text") }
                ?: obj.optString("station_display_text")
        )

        val type = when {
            encryptedMediaUrl.isNotEmpty() || rawType == "song" || rawType == "track" -> MediaType.SONG
            rawType == "album" -> MediaType.ALBUM
            rawType == "playlist" ||
                rawType == "chart" ||
                rawType == "channel" ||
                rawType == "mix" ||
                rawType.contains("radio") ||
                rawType == "featured" ||
                rawType == "station" -> MediaType.PLAYLIST
            rawType == "artist" -> MediaType.ARTIST
            else -> defaultType ?: MediaType.SONG
        }

        val id = obj.optString(
            "id",
            obj.optString(
                "listid",
                obj.optString(
                    "songid",
                    obj.optString(
                        "albumid",
                        obj.optString(
                            "artistid",
                            obj.optString(
                                "artistId",
                                moreInfo?.optString("listid").orEmpty()
                            )
                        )
                    )
                )
            )
        ).ifBlank { permaUrl }.trim()

        val title = cleanText(obj.optString("title").ifBlank { obj.optString("name") })

        val subtitle = cleanText(
            obj.optString("subtitle").ifBlank {
                moreInfo?.optString("subtitle")?.ifBlank {
                    moreInfo.optString("music").ifBlank {
                        moreInfo.optString("singers").ifBlank {
                            obj.optString("header_desc")
                        }
                    }
                } ?: obj.optString("header_desc")
            }
        )

        var image = obj.optString("image")
        if (image.isBlank() && moreInfo != null) {
            image = moreInfo.optString("image")
        }
        val hdImage = getHighQualityImage(image)

        val language = cleanText(
            moreInfo?.optString("language")?.ifBlank { obj.optString("language", "hindi") }
                ?: obj.optString("language", "hindi")
        ).ifBlank { "hindi" }
        val followerCount = (moreInfo?.optString("follower_count") ?: "0").toLongOrNull() ?: 0L
        val songCount = (moreInfo?.optString("song_count") ?: "0").toIntOrNull() ?: 0
        val durationSec = (moreInfo?.optString("duration") ?: obj.optString("duration", "0")).toIntOrNull() ?: 0

        return MediaItem(
            id = id,
            title = title,
            subtitle = subtitle,
            imageUrl = hdImage,
            type = type,
            language = language,
            followerCount = followerCount,
            songCount = songCount,
            encryptedMediaUrl = encryptedMediaUrl,
            durationSec = durationSec,
            permaUrl = permaUrl,
            rawType = rawType,
            stationQuery = stationQuery
        )
    }

    private fun isJunkMediaTitle(rawTitle: String): Boolean {
        val lower = rawTitle.trim().lowercase()
        return lower.isEmpty() ||
            lower == "this is a sample track" ||
            lower.startsWith("this is a sample tr") ||
            lower == "sample track" ||
            lower == "test track"
    }

    private fun isJunkSampleTrack(song: SaavnSongItem): Boolean = isJunkMediaTitle(song.title)

    /**
     * Helper to format artist follower counts like 38245100 -> "38.2M Fans"
     */
    fun formatFollowers(countStr: String?): String {
        if (countStr.isNullOrBlank()) return "Artist"
        val clean = countStr.replace(",", "").trim()
        val count = clean.toLongOrNull() ?: return if (clean.contains("Fans", ignoreCase = true)) clean else "$clean Fans"
        return when {
            count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM Fans", count / 1_000_000.0)
            count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK Fans", count / 1_000.0)
            else -> "$count Fans"
        }
    }

    private fun MediaItem.toSaavnArtistItem(): com.example.data.model.SaavnArtistItem =
        com.example.data.model.SaavnArtistItem(
            id = id,
            name = title,
            image = getHighQualityImage(),
            role = subtitle.ifBlank { "Artist" },
            followerCount = if (followerCount > 0L) formatFollowers(followerCount.toString()) else extraInfo,
            isVerified = true
        )

    private fun SaavnSongItem.toHomeMediaItem(): MediaItem =
        MediaItem(
            id = id,
            title = title,
            subtitle = artist.ifBlank { subtitle },
            imageUrl = image,
            type = MediaType.SONG,
            language = language,
            encryptedMediaUrl = encryptedMediaUrl,
            durationSec = durationSec
        )

    private fun SaavnAlbumItem.toHomeMediaItem(): MediaItem =
        MediaItem(
            id = id,
            title = title,
            subtitle = artist.ifBlank { subtitle },
            imageUrl = image,
            type = MediaType.ALBUM,
            language = language,
            songCount = songCount
        )

    private fun SaavnPlaylistItem.toHomeMediaItem(): MediaItem =
        MediaItem(
            id = id,
            title = title,
            subtitle = subtitle,
            imageUrl = image,
            type = MediaType.PLAYLIST,
            songCount = songCount,
            followerCount = followerCount
        )

    private fun com.example.data.model.SaavnArtistItem.toHomeMediaItem(): MediaItem =
        MediaItem(
            id = id,
            title = name,
            subtitle = role.ifBlank { "Artist" },
            imageUrl = image,
            type = MediaType.ARTIST,
            extraInfo = followerCount
        )

    /**
     * Fetch JioSaavn Home Feed matching Flutter JioSaavnApiService.fetchHomeFeed() 100%.
     */
    suspend fun fetchHomeFeed(forceRefresh: Boolean = false): SaavnHomeData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingCache = cachedHomeData
        if (!forceRefresh &&
            existingCache != null &&
            !existingCache.isHomeEmpty() &&
            (now - cachedHomeAtMs) < HOME_CACHE_TTL_MS
        ) {
            return@withContext existingCache
        }

        try {
            val launchDeferred = async {
                fetchJsonObject("__call=webapi.getLaunchData&api_version=4&_format=json&_marker=0&ctx=web6dot0")
            }
            val chartsDeferred = async {
                fetchJsonArray("__call=content.getCharts&_format=json&_marker=0&ctx=web6dot0&api_version=4")
            }
            val albumsDeferred = async {
                fetchJsonArray("__call=content.getAlbums&_format=json&_marker=0&ctx=web6dot0&api_version=4&n=20&p=1")
            }
            val artistsDeferred = async {
                fetchJsonArray("__call=social.getTopArtists&_format=json&_marker=0&ctx=web6dot0&api_version=4")
            }

            val trendingNow = mutableListOf<MediaItem>()
            val editorialPicks = mutableListOf<MediaItem>()
            val newReleasesPopHindi = mutableListOf<MediaItem>()
            val newTrendingAlbums = mutableListOf<MediaItem>()
            val popHindiAlbums = mutableListOf<MediaItem>()
            val topCharts = mutableListOf<MediaItem>()
            val genresAndMoods = mutableListOf<MediaItem>()
            val topArtistItems = mutableListOf<MediaItem>()
            val freeHits = mutableListOf<MediaItem>()
            val bestOf90s = mutableListOf<MediaItem>()

            fun addMediaItems(
                arr: JSONArray?,
                targetList: MutableList<MediaItem>,
                defaultType: MediaType? = null
            ) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val parsed = parseMediaItem(obj, defaultType = defaultType)
                    if (!isJunkMediaTitle(parsed.title) &&
                        targetList.none { e ->
                            (parsed.id.isNotBlank() && e.id == parsed.id) ||
                                e.title.equals(parsed.title, ignoreCase = true)
                        }
                    ) {
                        targetList.add(parsed)
                    }
                }
            }

            val launchDataObj = launchDeferred.await()
            if (launchDataObj != null) {
                addMediaItems(extractArrayFromField(launchDataObj, "new_trending"), trendingNow)
                addMediaItems(extractArrayFromField(launchDataObj, "top_playlists"), editorialPicks, defaultType = MediaType.PLAYLIST)
                addMediaItems(extractArrayFromField(launchDataObj, "new_albums"), newTrendingAlbums, defaultType = MediaType.ALBUM)
                addMediaItems(extractArrayFromField(launchDataObj, "charts"), topCharts, defaultType = MediaType.PLAYLIST)
                addMediaItems(extractArrayFromField(launchDataObj, "browse_discover"), genresAndMoods, defaultType = MediaType.PLAYLIST)
                addMediaItems(
                    extractArrayFromField(launchDataObj, "artist_recos")
                        ?: extractArrayFromField(launchDataObj, "top_artists"),
                    topArtistItems,
                    defaultType = MediaType.ARTIST
                )
                addMediaItems(extractArrayFromField(launchDataObj, "tag_mixes"), genresAndMoods, defaultType = MediaType.PLAYLIST)
                addMediaItems(
                    extractArrayFromField(launchDataObj, "radio")
                        ?: extractArrayFromField(launchDataObj, "featured_stations"),
                    genresAndMoods,
                    defaultType = MediaType.PLAYLIST
                )

                val staticRootKeys = setOf(
                    "new_trending",
                    "top_playlists",
                    "new_albums",
                    "charts",
                    "browse_discover",
                    "artist_recos",
                    "top_artists",
                    "tag_mixes",
                    "radio",
                    "featured_stations",
                    "modules",
                    "global_config"
                )
                val scannedKeys = mutableSetOf<String>()
                val modulesObj = launchDataObj.optJSONObject("modules")

                fun scanPromoList(container: JSONObject?) {
                    if (container == null) return
                    val keys = container.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val keyLower = key.lowercase()
                        if (staticRootKeys.contains(keyLower) || !scannedKeys.add(keyLower)) {
                            continue
                        }
                        val rawVal = container.opt(key)
                        val modTitle = (rawVal as? JSONObject)?.optString("title", "")?.lowercase().orEmpty()
                        val listData: JSONArray? = when (rawVal) {
                            is JSONArray -> rawVal
                            is JSONObject -> rawVal.optJSONArray("data")
                                ?: rawVal.optJSONArray("list")
                                ?: rawVal.optJSONArray("items")
                            else -> null
                        }
                        if (listData == null || listData.length() == 0) continue

                        val combined = "$keyLower $modTitle"
                        when {
                            combined.contains("90s") || combined.contains("retro") ->
                                addMediaItems(listData, bestOf90s, defaultType = MediaType.PLAYLIST)
                            combined.contains("free") || combined.contains("hits") ->
                                addMediaItems(listData, freeHits, defaultType = MediaType.PLAYLIST)
                            combined.contains("pop") && combined.contains("album") ->
                                addMediaItems(listData, popHindiAlbums, defaultType = MediaType.ALBUM)
                            combined.contains("pop") || combined.contains("new release") ->
                                addMediaItems(listData, newReleasesPopHindi, defaultType = MediaType.SONG)
                            combined.contains("artist") ->
                                addMediaItems(listData, topArtistItems, defaultType = MediaType.ARTIST)
                            combined.contains("genre") || combined.contains("mood") || combined.contains("discover") ->
                                addMediaItems(listData, genresAndMoods, defaultType = MediaType.PLAYLIST)
                            combined.contains("editorial") || combined.contains("pick") || combined.contains("playlist") ->
                                addMediaItems(listData, editorialPicks, defaultType = MediaType.PLAYLIST)
                            combined.contains("chart") ->
                                addMediaItems(listData, topCharts, defaultType = MediaType.PLAYLIST)
                            combined.contains("album") ->
                                addMediaItems(listData, newTrendingAlbums, defaultType = MediaType.ALBUM)
                        }
                    }
                }

                scanPromoList(modulesObj)
                scanPromoList(launchDataObj)
            }

            val chartsArray = chartsDeferred.await()
            val albumsArray = albumsDeferred.await()
            val artistsArray = artistsDeferred.await()

            addMediaItems(chartsArray, topCharts, defaultType = MediaType.PLAYLIST)
            addMediaItems(albumsArray, newTrendingAlbums, defaultType = MediaType.ALBUM)
            addMediaItems(artistsArray, topArtistItems, defaultType = MediaType.ARTIST)

            // Parallel topic fill for missing sections — exact parity with Flutter
            val missingJobs = buildList {
                if (trendingNow.isEmpty()) {
                    add(async {
                        searchSongs("Trending Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { trendingNow.add(it) }
                    })
                }
                if (editorialPicks.isEmpty()) {
                    add(async {
                        searchPlaylists("Bollywood Hits", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { editorialPicks.add(it) }
                    })
                }
                if (newReleasesPopHindi.isEmpty()) {
                    add(async {
                        searchSongs("Pop Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { newReleasesPopHindi.add(it) }
                    })
                }
                if (newTrendingAlbums.isEmpty()) {
                    add(async {
                        searchAlbums("Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { newTrendingAlbums.add(it) }
                    })
                }
                if (popHindiAlbums.isEmpty()) {
                    add(async {
                        searchAlbums("Pop Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { popHindiAlbums.add(it) }
                    })
                }
                if (topCharts.isEmpty()) {
                    add(async {
                        searchPlaylists("Top Charts", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { topCharts.add(it) }
                    })
                }
                if (topArtistItems.isEmpty()) {
                    add(async {
                        searchArtists("Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { topArtistItems.add(it) }
                    })
                }
                if (freeHits.isEmpty()) {
                    add(async {
                        searchPlaylists("Hindi Hits", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { freeHits.add(it) }
                    })
                }
                if (bestOf90s.isEmpty()) {
                    add(async {
                        searchPlaylists("90s Hindi", limit = 15)
                            .map { it.toHomeMediaItem() }
                            .forEach { bestOf90s.add(it) }
                    })
                }
                if (genresAndMoods.size < 4) {
                    add(async {
                        searchPlaylists("Hindi Mood", limit = 15).forEach { p ->
                            val m = p.toHomeMediaItem()
                            if (genresAndMoods.none { e ->
                                    (m.id.isNotBlank() && e.id == m.id) ||
                                        e.title.equals(m.title, ignoreCase = true)
                                }
                            ) {
                                genresAndMoods.add(m)
                            }
                        }
                    })
                }
            }
            missingJobs.forEach { it.await() }

            val result = SaavnHomeData(
                trendingNow = trendingNow,
                editorialPicks = editorialPicks,
                newReleasesPopHindi = newReleasesPopHindi,
                newTrendingAlbums = newTrendingAlbums,
                popHindiAlbums = popHindiAlbums,
                topCharts = topCharts,
                genresAndMoods = genresAndMoods,
                topArtistItems = topArtistItems,
                freeHits = freeHits,
                bestOf90s = bestOf90s,
                // Backward-compatible mirrors
                popHindiItems = newReleasesPopHindi,
                topArtists = topArtistItems.map { it.toSaavnArtistItem() },
                trendingItems = trendingNow,
                featuredPlaylists = editorialPicks,
                newReleases = newTrendingAlbums
            )

            if (!result.isHomeEmpty()) {
                cachedHomeData = result
                cachedHomeAtMs = System.currentTimeMillis()
            }

            result.ifEmptyFallback(cachedHomeData)
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching home feed, falling back to cache", e)
            cachedHomeData ?: SaavnHomeData()
        }
    }

    private fun SaavnHomeData.isHomeEmpty(): Boolean =
        trendingNow.isEmpty() &&
            editorialPicks.isEmpty() &&
            newReleasesPopHindi.isEmpty() &&
            newTrendingAlbums.isEmpty() &&
            popHindiAlbums.isEmpty() &&
            topCharts.isEmpty() &&
            genresAndMoods.isEmpty() &&
            topArtistItems.isEmpty() &&
            freeHits.isEmpty() &&
            bestOf90s.isEmpty()

    private fun SaavnHomeData.ifEmptyFallback(fallback: SaavnHomeData?): SaavnHomeData {
        if (isHomeEmpty() && fallback != null) {
            return fallback
        }
        return this
    }

    private fun extractArrayFromField(root: JSONObject, field: String): JSONArray? {
        val direct = root.optJSONArray(field)
        if (direct != null && direct.length() > 0) return direct
        val modules = root.optJSONObject("modules")
        val inModules = modules?.optJSONArray(field)
        if (inModules != null && inModules.length() > 0) return inModules
        val moduleObj = modules?.optJSONObject(field)
        if (moduleObj != null) {
            val modArr = moduleObj.optJSONArray("data")
                ?: moduleObj.optJSONArray("list")
                ?: moduleObj.optJSONArray("results")
                ?: moduleObj.optJSONArray("items")
            if (modArr != null && modArr.length() > 0) return modArr
        }
        val obj = root.optJSONObject(field)
        if (obj != null) {
            return obj.optJSONArray("data")
                ?: obj.optJSONArray("list")
                ?: obj.optJSONArray("results")
                ?: obj.optJSONArray("items")
                ?: obj.optJSONArray("charts")
        }
        return null
    }

    private fun fetchJsonObject(callQuery: String): JSONObject? {
        val body = executeWithFailover(callQuery) ?: return null
        return try {
            val trimmed = body.trim()
            if (trimmed.startsWith("{")) {
                JSONObject(trimmed)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing json object from $callQuery", e)
            null
        }
    }

    private fun fetchJsonArray(callQuery: String): JSONArray? {
        val body = executeWithFailover(callQuery) ?: return null
        return try {
            val trimmed = body.trim()
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                root.optJSONArray("data")
                    ?: root.optJSONArray("results")
                    ?: root.optJSONArray("list")
                    ?: root.optJSONArray("new_albums")
                    ?: root.optJSONArray("albums")
                    ?: root.optJSONArray("new_trending")
                    ?: root.optJSONArray("top_playlists")
                    ?: root.optJSONArray("top_artists")
                    ?: root.optJSONArray("artists")
                    ?: root.optJSONArray("charts")
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing json array from $callQuery", e)
            null
        }
    }

    /**
     * Search songs with query using failover mirrors (returns songs and total available count)
     */
    suspend fun searchSongsWithTotal(query: String, page: Int = 1, limit: Int = 50): Pair<List<SaavnSongItem>, Int> = withContext(Dispatchers.IO) {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val callQuery = "__call=search.getResults&q=$encodedQuery&p=$page&n=$limit"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext Pair(emptyList(), 0)
            val root = JSONObject(body)
            val total = root.optInt("total", 0)
            val results = root.optJSONArray("results") ?: return@withContext Pair(emptyList(), total)
            val songs = mutableListOf<SaavnSongItem>()
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val song = parseSongObject(obj)
                if (!isJunkSampleTrack(song) && song.encryptedMediaUrl.isNotBlank()) {
                    songs.add(song)
                }
            }
            Pair(songs, total)
        } catch (e: Exception) {
            Log.e(TAG, "Error searching songs for query $query", e)
            Pair(emptyList(), 0)
        }
    }

    /**
     * Search songs with query using failover mirrors
     */
    suspend fun searchSongs(query: String, page: Int = 1, limit: Int = 50): List<SaavnSongItem> {
        return searchSongsWithTotal(query, page, limit).first
    }

    /**
     * Search albums with query using failover mirrors
     */
    suspend fun searchAlbums(query: String, page: Int = 1, limit: Int = 40): List<SaavnAlbumItem> = withContext(Dispatchers.IO) {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val callQuery = "__call=search.getAlbumResults&q=$encodedQuery&p=$page&n=$limit"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            val albums = mutableListOf<SaavnAlbumItem>()
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val album = parseAlbumObject(obj)
                if (album.title.isNotBlank()) {
                    albums.add(album)
                }
            }
            albums
        } catch (e: Exception) {
            Log.e(TAG, "Error searching albums for query $query", e)
            emptyList()
        }
    }

    /**
     * Search playlists with query using failover mirrors
     */
    suspend fun searchPlaylists(query: String, page: Int = 1, limit: Int = 40): List<SaavnPlaylistItem> = withContext(Dispatchers.IO) {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val callQuery = "__call=search.getPlaylistResults&q=$encodedQuery&p=$page&n=$limit"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            val playlists = mutableListOf<SaavnPlaylistItem>()
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val playlist = parsePlaylistObject(obj)
                if (playlist.title.isNotBlank()) {
                    playlists.add(playlist)
                }
            }
            playlists
        } catch (e: Exception) {
            Log.e(TAG, "Error searching playlists for query $query", e)
            emptyList()
        }
    }

    /**
     * Get Album Details & Tracklist
     */
    suspend fun getAlbumDetails(albumId: String): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        val cleanId = albumId.trim()
        if (cleanId.isEmpty()) return@withContext emptyList()
        val callQuery = "__call=content.getAlbumDetails&albumid=${URLEncoder.encode(cleanId, "UTF-8")}"
        parseTracklistBody(executeWithFailover(callQuery))
    }

    /**
     * Get Playlist Details & Tracklist
     */
    suspend fun getPlaylistDetails(listId: String, page: Int = 1, limit: Int = 50): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        val cleanId = listId.trim()
        if (cleanId.isEmpty()) return@withContext emptyList()
        val callQuery = "__call=playlist.getDetails&listid=${URLEncoder.encode(cleanId, "UTF-8")}&p=$page&n=$limit"
        parseTracklistBody(executeWithFailover(callQuery))
    }

    private fun parseTracklistBody(body: String?): List<SaavnSongItem> {
        if (body.isNullOrBlank()) return emptyList()
        return try {
            val root = JSONObject(body)
            val songsArray = root.optJSONArray("songs") ?: root.optJSONArray("list") ?: return emptyList()
            val songs = mutableListOf<SaavnSongItem>()
            for (i in 0 until songsArray.length()) {
                val obj = songsArray.optJSONObject(i) ?: continue
                val song = parseSongObject(obj)
                if (!isJunkSampleTrack(song) &&
                    (song.directStreamUrl.isNotBlank() || song.encryptedMediaUrl.isNotBlank())
                ) {
                    songs.add(song)
                }
            }
            songs
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseWebRadioSongsBody(body: String?): List<SaavnSongItem> {
        if (body.isNullOrBlank()) return emptyList()
        return try {
            val trimmed = body.trim()
            val out = mutableListOf<SaavnSongItem>()

            fun tryAddRaw(raw: Any?) {
                if (raw !is JSONObject) return
                val nested = raw.optJSONObject("song") ?: raw
                val song = parseSongObject(nested)
                if (!isJunkSampleTrack(song) &&
                    (song.directStreamUrl.isNotBlank() || song.encryptedMediaUrl.isNotBlank())
                ) {
                    out.add(song)
                }
            }

            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) tryAddRaw(arr.opt(i))
                return out
            }
            if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                val directList = root.optJSONArray("songs") ?: root.optJSONArray("list")
                if (directList != null) {
                    for (i in 0 until directList.length()) tryAddRaw(directList.opt(i))
                    if (out.isNotEmpty()) return out
                }
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "stationid" || key == "error") continue
                    tryAddRaw(root.opt(key))
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseRadioOrNestedTracks(root: JSONObject): List<SaavnSongItem> {
        for (key in listOf("songs", "topSongs", "top_songs", "list")) {
            val rawVal = root.opt(key)
            val arr: JSONArray? = when (rawVal) {
                is JSONArray -> rawVal
                is JSONObject -> rawVal.optJSONArray("songs") ?: rawVal.optJSONArray("list")
                else -> null
            }
            if (arr != null) {
                val out = mutableListOf<SaavnSongItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val song = parseSongObject(obj)
                    if (!isJunkSampleTrack(song) &&
                        (song.directStreamUrl.isNotBlank() || song.encryptedMediaUrl.isNotBlank())
                    ) {
                        out.add(song)
                    }
                }
                if (out.isNotEmpty()) return out
            }
        }
        return emptyList()
    }

    suspend fun getRadioStationTracks(item: MediaItem, k: Int = 25): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        val lang = item.language.trim().ifBlank { "hindi" }.lowercase()
        val nameCandidates = listOfNotNull(
            item.stationQuery.trim().takeIf { it.isNotEmpty() },
            item.title.trim().takeIf { it.isNotEmpty() }
        )
        var stationId = ""
        for (name in nameCandidates) {
            val qName = URLEncoder.encode(name, "UTF-8")
            val qLang = URLEncoder.encode(lang, "UTF-8")
            val createBody = executeWithFailover(
                "__call=webradio.createFeaturedStation&language=$qLang&name=$qName&pid=&query=$qName&mode=&artistid="
            )
            if (!createBody.isNullOrBlank()) {
                try {
                    val sid = JSONObject(createBody).optString("stationid", "").trim()
                    if (sid.isNotEmpty()) {
                        stationId = sid
                        break
                    }
                } catch (_: Exception) {}
            }
        }
        if (stationId.isEmpty() && item.id.trim().isNotEmpty() && !item.id.startsWith("http")) {
            val entityBody = executeWithFailover(
                "__call=webradio.createEntityStation&entity_id=${URLEncoder.encode(item.id.trim(), "UTF-8")}&entity_type=queue&language=${URLEncoder.encode(lang, "UTF-8")}"
            )
            if (!entityBody.isNullOrBlank()) {
                try {
                    val sid = JSONObject(entityBody).optString("stationid", "").trim()
                    if (sid.isNotEmpty()) stationId = sid
                } catch (_: Exception) {}
            }
        }
        if (stationId.isEmpty()) return@withContext emptyList()
        val songsBody = executeWithFailover(
            "__call=webradio.getSong&stationid=${URLEncoder.encode(stationId, "UTF-8")}&k=$k&next=1"
        )
        parseWebRadioSongsBody(songsBody)
    }

    suspend fun getDetailsFromPermaUrl(permaUrl: String): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        val raw = permaUrl.trim()
        if (raw.isEmpty() || !raw.contains("http")) return@withContext emptyList()
        val uri = try { android.net.Uri.parse(raw) } catch (_: Exception) { null } ?: return@withContext emptyList()
        val segments = uri.pathSegments?.filter { it.isNotBlank() }.orEmpty()
        if (segments.isEmpty()) return@withContext emptyList()
        val token = segments.last().trim()
        if (token.isEmpty()) return@withContext emptyList()

        val lowerPath = (uri.path ?: "").lowercase()
        val candidateTypes = buildList {
            if (lowerPath.contains("/album/")) add("album")
            if (lowerPath.contains("/playlist/") || lowerPath.contains("/featured/")) add("playlist")
            if (lowerPath.contains("/mix/")) add("mix")
            if (lowerPath.contains("/channel/")) add("channel")
            if (lowerPath.contains("/artist/")) add("artist")
            if (lowerPath.contains("/song/")) add("song")
        }.ifEmpty { listOf("playlist", "album", "mix", "channel") }

        for (t in candidateTypes) {
            val body = executeWithFailover(
                "__call=webapi.get&token=${URLEncoder.encode(token, "UTF-8")}&type=$t&includeMetaTags=0&n=40&p=1"
            )
            if (body.isNullOrBlank()) continue
            val directTracks = parseTracklistBody(body)
            if (directTracks.isNotEmpty()) return@withContext directTracks

            try {
                val root = JSONObject(body)
                val nested = parseRadioOrNestedTracks(root)
                if (nested.isNotEmpty()) return@withContext nested

                val nestedId = root.optString("listid").ifBlank {
                    root.optString("albumid").ifBlank { root.optString("id") }
                }.trim()
                if (nestedId.isNotEmpty() && !nestedId.startsWith("http")) {
                    val sub = if (t == "album") getAlbumDetails(nestedId) else getPlaylistDetails(nestedId)
                    if (sub.isNotEmpty()) return@withContext sub
                }

                val rawList = root.optJSONArray("list")
                    ?: root.optJSONArray("data")
                    ?: root.optJSONArray("playlists")
                if (rawList != null) {
                    for (i in 0 until rawList.length()) {
                        val entry = rawList.optJSONObject(i) ?: continue
                        val subId = entry.optString("id").ifBlank { entry.optString("listid") }.trim()
                        if (subId.isNotEmpty() && !subId.startsWith("http")) {
                            val subTracks = getPlaylistDetails(subId, limit = 25)
                            if (subTracks.isNotEmpty()) return@withContext subTracks
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        emptyList()
    }

    suspend fun getChannelDetails(channelId: String): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        val cleanId = channelId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("http")) return@withContext emptyList()
        val body = executeWithFailover(
            "__call=channel.getDetails&channel_id=${URLEncoder.encode(cleanId, "UTF-8")}"
        )
        if (body.isNullOrBlank()) return@withContext emptyList()
        val direct = parseTracklistBody(body)
        if (direct.isNotEmpty()) return@withContext direct
        try {
            val root = JSONObject(body)
            val nested = parseRadioOrNestedTracks(root)
            if (nested.isNotEmpty()) return@withContext nested
            val pls = root.optJSONArray("playlists")
                ?: root.optJSONArray("data")
                ?: root.optJSONArray("top_playlists")
            if (pls != null) {
                for (i in 0 until pls.length()) {
                    val entry = pls.optJSONObject(i) ?: continue
                    val pid = entry.optString("id").ifBlank { entry.optString("listid") }.trim()
                    if (pid.isNotEmpty()) {
                        val sub = getPlaylistDetails(pid, limit = 25)
                        if (sub.isNotEmpty()) return@withContext sub
                    }
                }
            }
        } catch (_: Exception) {}
        emptyList()
    }

    suspend fun resolveTracksForMediaItem(item: MediaItem): List<SaavnSongItem> = withContext(Dispatchers.IO) {
        if (item.encryptedMediaUrl.isNotBlank()) {
            val direct = item.toSaavnSongItem()
            if (!isJunkSampleTrack(direct)) return@withContext listOf(direct)
        }

        if (item.isRadioOrStation) {
            val radioTracks = getRadioStationTracks(item)
            if (radioTracks.isNotEmpty()) return@withContext radioTracks
            if (item.permaUrl.isNotBlank()) {
                val viaPerma = getDetailsFromPermaUrl(item.permaUrl)
                if (viaPerma.isNotEmpty()) return@withContext viaPerma
            }
        }

        if (item.rawType == "channel") {
            val chTracks = getChannelDetails(item.id)
            if (chTracks.isNotEmpty()) return@withContext chTracks
        }

        when (item.type) {
            MediaType.ALBUM -> {
                val tracks = getAlbumDetails(item.id)
                if (tracks.isNotEmpty()) return@withContext tracks
            }
            MediaType.PLAYLIST -> {
                val tracks = getPlaylistDetails(item.id)
                if (tracks.isNotEmpty()) return@withContext tracks
            }
            MediaType.ARTIST -> {
                val tracks = getArtistPageDetails(item.id)?.topSongs.orEmpty()
                if (tracks.isNotEmpty()) return@withContext tracks
            }
            MediaType.SONG -> Unit
        }

        if (item.permaUrl.isNotBlank()) {
            val viaPerma = getDetailsFromPermaUrl(item.permaUrl)
            if (viaPerma.isNotEmpty()) return@withContext viaPerma
        }

        if (item.type == MediaType.SONG) {
            val single = getSongDetails(item.id)
            if (single != null && !isJunkSampleTrack(single)) return@withContext listOf(single)
        }

        val fallbackAlbum = getAlbumDetails(item.id)
        if (fallbackAlbum.isNotEmpty()) return@withContext fallbackAlbum
        val fallbackPlaylist = getPlaylistDetails(item.id)
        if (fallbackPlaylist.isNotEmpty()) return@withContext fallbackPlaylist
        val fallbackArtist = getArtistPageDetails(item.id)?.topSongs.orEmpty()
        if (fallbackArtist.isNotEmpty()) return@withContext fallbackArtist

        if (item.type != MediaType.SONG) {
            val matchedPlaylists = searchPlaylists(item.title, limit = 4)
            for (pl in matchedPlaylists) {
                val plTracks = getPlaylistDetails(pl.id, limit = 25)
                if (plTracks.isNotEmpty()) return@withContext plTracks
            }
            if (item.type == MediaType.ALBUM) {
                val matchedAlbums = searchAlbums(item.title, limit = 3)
                for (alb in matchedAlbums) {
                    val albTracks = getAlbumDetails(alb.id)
                    if (albTracks.isNotEmpty()) return@withContext albTracks
                }
            }
        }

        val directSongs = searchSongs(item.title, limit = 20)
        if (directSongs.isNotEmpty()) return@withContext directSongs

        if (item.language.trim().isNotEmpty()) {
            val langSongs = searchSongs("${item.title} ${item.language.trim()}", limit = 20)
            if (langSongs.isNotEmpty()) return@withContext langSongs
        }

        val words = item.title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size > 1) {
            return@withContext searchSongs(words.take(2).joinToString(" "), limit = 20)
        }
        emptyList()
    }

    suspend fun fetchSectionPage(
        sectionTitle: String,
        page: Int,
        limit: Int = 20
    ): List<com.example.data.model.MovieItem> = withContext(Dispatchers.IO) {
        val lower = sectionTitle.lowercase()
        when {
            lower.contains("new & trending albums") || lower == "new & trending albums" -> {
                val arr = fetchJsonArray(
                    "__call=content.getAlbums&_format=json&_marker=0&ctx=web6dot0&api_version=4&n=$limit&p=$page"
                )
                val out = mutableListOf<MediaItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val parsed = parseMediaItem(obj, defaultType = MediaType.ALBUM)
                        if (!isJunkMediaTitle(parsed.title)) out.add(parsed)
                    }
                }
                if (out.isNotEmpty()) {
                    out.map { it.toSaavnMovieItem() }
                } else {
                    searchAlbums("Trending Hindi", page = page, limit = limit)
                        .map { it.toHomeMediaItem().toSaavnMovieItem() }
                }
            }
            lower.contains("pop hindi albums") ->
                searchAlbums("Pop Hindi", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("new releases") ->
                searchSongs("Pop Hindi", page = page, limit = limit)
                    .map { it.toSaavnMovieItem() }
            lower.contains("trending now") ->
                searchSongs("Trending Hindi", page = page, limit = limit)
                    .map { it.toSaavnMovieItem() }
            lower.contains("editorial") ->
                searchPlaylists("Bollywood", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("top charts") ->
                searchPlaylists("Top Charts", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("genre") || lower.contains("mood") ->
                searchPlaylists("Mood", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("artist") ->
                searchArtists("Hindi", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("free hits") ->
                searchPlaylists("Hindi Hits", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            lower.contains("90s") ->
                searchPlaylists("90s Hindi", page = page, limit = limit)
                    .map { it.toHomeMediaItem().toSaavnMovieItem() }
            else ->
                searchSongs(sectionTitle, page = page, limit = limit)
                    .map { it.toSaavnMovieItem() }
        }
    }

    /**
     * Get Song Details by ID (if needed)
     */
    suspend fun getSongDetails(songId: String): SaavnSongItem? = withContext(Dispatchers.IO) {
        val cleanId = songId.trim()
        if (cleanId.isEmpty()) return@withContext null
        val callQuery = "__call=song.getDetails&pids=${URLEncoder.encode(cleanId, "UTF-8")}&cc=in"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext null
            val root = JSONObject(body)
            val songObj = root.optJSONObject(cleanId) ?: root.optJSONArray("songs")?.optJSONObject(0) ?: return@withContext null
            val song = parseSongObject(songObj)
            if (isJunkSampleTrack(song)) null else song
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching song details $cleanId", e)
            null
        }
    }

    /**
     * Formats lyrics with proper linebreaks and cleans HTML/JSON artifacts.
     */
    fun formatLyrics(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val unescaped = raw
            .replace("<br\\s*/?>".toRegex(RegexOption.IGNORE_CASE), "\n")
            .replace("</p>".toRegex(RegexOption.IGNORE_CASE), "\n\n")
            .replace("<p>".toRegex(RegexOption.IGNORE_CASE), "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("<.*?>"), "") // Strip HTML tags
            .replace(Regex("""\{.*?\}"""), "") // Strip JSON artifacts
            .replace("\r", "")

        return unescaped.lines()
            .map { it.trim() }
            .joinToString("\n")
            .trim()
    }

    private fun cleanTitleForLyrics(title: String): String {
        return title
            .replace(Regex("""\((?:from|feat|ft|with|audio|video|official|remix|version|original|soundtrack|hindi|tamil|telugu|punjabi).*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[(?:from|feat|ft|with|audio|video|official|remix|version|original|soundtrack|hindi|tamil|telugu|punjabi).*?\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\{.*?\}"""), "")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun cleanArtistForLyrics(artist: String): String {
        val first = artist.split(",", ";", "&", "feat.", "ft.", "/").firstOrNull() ?: artist
        return cleanText(first).trim()
    }

    /**
     * Get Lyrics for a song using multi-source fallbacks:
     * 1. Official JioSaavn web6dot0 lyrics endpoint
     * 2. JioSaavn public mirrors (saavn.dev / saavn.me)
     * 3. LRCLIB global free lyrics database
     * 4. Lyrics.ovh open fallback
     */
    suspend fun getLyrics(
        songId: String,
        lyricsId: String = "",
        title: String = "",
        artist: String = ""
    ): String? = withContext(Dispatchers.IO) {
        // Source 1: Direct JioSaavn official API call with explicit lyrics_id or songId
        val candidates = listOfNotNull(
            lyricsId.takeIf { it.isNotBlank() },
            songId.takeIf { it.isNotBlank() }
        ).distinct()

        for (candId in candidates) {
            try {
                val officialUrl = "https://www.jiosaavn.com/api.php?__call=lyrics.getLyrics&lyrics_id=$candId&ctx=web6dot0&_format=json&_marker=0&api_version=4"
                val response = httpClient.newCall(buildRequest(officialUrl)).execute()
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    val root = JSONObject(body)
                    val rawLyrics = root.optString("lyrics", "")
                    if (rawLyrics.isNotBlank() && !rawLyrics.equals("null", ignoreCase = true)) {
                        val formatted = formatLyrics(rawLyrics)
                        if (formatted.isNotBlank()) return@withContext formatted
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Official lyrics endpoint failed for $candId: ${e.message}")
            }
        }

        // Source 1b: Fetch song details from JioSaavn to get accurate lyrics_id or lyrics snippet
        if (songId.isNotBlank()) {
            try {
                val detailsUrl = "https://www.jiosaavn.com/api.php?__call=song.getDetails&pids=$songId&ctx=web6dot0&_format=json"
                val response = httpClient.newCall(buildRequest(detailsUrl)).execute()
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    val root = JSONObject(body)
                    val songObj = root.optJSONObject(songId)
                    val moreInfo = songObj?.optJSONObject("more_info")
                    val fetchedLyricsId = moreInfo?.optString("lyrics_id", "") ?: ""
                    val snippet = moreInfo?.optString("lyrics_snippet", "") ?: ""
                    if (fetchedLyricsId.isNotBlank() && fetchedLyricsId != songId) {
                        val lyrUrl = "https://www.jiosaavn.com/api.php?__call=lyrics.getLyrics&lyrics_id=$fetchedLyricsId&ctx=web6dot0&_format=json&_marker=0&api_version=4"
                        val lyrResp = httpClient.newCall(buildRequest(lyrUrl)).execute()
                        val lyrBody = lyrResp.body?.string()
                        if (lyrResp.isSuccessful && !lyrBody.isNullOrBlank()) {
                            val lyrRoot = JSONObject(lyrBody)
                            val rawLyrics = lyrRoot.optString("lyrics", "")
                            if (rawLyrics.isNotBlank() && !rawLyrics.equals("null", ignoreCase = true)) {
                                val formatted = formatLyrics(rawLyrics)
                                if (formatted.isNotBlank()) return@withContext formatted
                            }
                        }
                    }
                    if (snippet.isNotBlank()) {
                        val formatted = formatLyrics(snippet)
                        if (formatted.isNotBlank()) return@withContext formatted
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "song.getDetails failed for $songId: ${e.message}")
            }
        }

        // Source 2: JioSaavn Mirror endpoints
        val mirrorEndpoints = listOf(
            "https://saavn.dev/api/songs/$songId/lyrics",
            "https://saavn.dev/api/lyrics?id=$songId",
            "https://saavn.me/lyrics?id=$songId"
        )
        for (mirror in mirrorEndpoints) {
            try {
                val response = httpClient.newCall(buildRequest(mirror)).execute()
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    val root = JSONObject(body)
                    val rawLyrics = root.optJSONObject("data")?.optString("lyrics")
                        ?: root.optString("lyrics", "")
                    if (!rawLyrics.isNullOrBlank() && !rawLyrics.equals("null", ignoreCase = true)) {
                        val formatted = formatLyrics(rawLyrics)
                        if (formatted.isNotBlank()) return@withContext formatted
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mirror $mirror failed for $songId: ${e.message}")
            }
        }

        // Clean query terms for external global databases
        val cleanTitle = cleanTitleForLyrics(title)
        val cleanArt = cleanArtistForLyrics(artist)

        if (cleanTitle.isNotBlank()) {
            // Source 3: LRCLIB (Free, open global lyrics database)
            try {
                val encodedTrack = URLEncoder.encode(cleanTitle, "UTF-8")
                val encodedArtist = URLEncoder.encode(cleanArt, "UTF-8")
                val lrclibUrl = if (cleanArt.isNotBlank()) {
                    "https://lrclib.net/api/get?track_name=$encodedTrack&artist_name=$encodedArtist"
                } else {
                    "https://lrclib.net/api/search?q=$encodedTrack"
                }
                val req = Request.Builder()
                    .url(lrclibUrl)
                    .header("User-Agent", "MovieBoxSaavnMusicApp/1.0")
                    .build()
                val response = httpClient.newCall(req).execute()
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    if (body.trim().startsWith("[")) {
                        val arr = JSONArray(body)
                        if (arr.length() > 0) {
                            val first = arr.getJSONObject(0)
                            val plain = first.optString("plainLyrics", "")
                            if (plain.isNotBlank()) {
                                return@withContext formatLyrics(plain)
                            }
                            val synced = first.optString("syncedLyrics", "")
                            if (synced.isNotBlank()) {
                                val stripTimestamps = synced.replace(Regex("""\[\d+:\d+(?:\.\d+)?\]\s*"""), "")
                                return@withContext formatLyrics(stripTimestamps)
                            }
                        }
                    } else if (body.trim().startsWith("{")) {
                        val obj = JSONObject(body)
                        val plain = obj.optString("plainLyrics", "")
                        if (plain.isNotBlank()) {
                            return@withContext formatLyrics(plain)
                        }
                        val synced = obj.optString("syncedLyrics", "")
                        if (synced.isNotBlank()) {
                            val stripTimestamps = synced.replace(Regex("""\[\d+:\d+(?:\.\d+)?\]\s*"""), "")
                            return@withContext formatLyrics(stripTimestamps)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LRCLIB failed for $cleanTitle: ${e.message}")
            }

            // Source 4: Lyrics.ovh fallback
            if (cleanArt.isNotBlank()) {
                try {
                    val encArt = URLEncoder.encode(cleanArt, "UTF-8")
                    val encTitle = URLEncoder.encode(cleanTitle, "UTF-8")
                    val ovhUrl = "https://api.lyrics.ovh/v1/$encArt/$encTitle"
                    val req = Request.Builder().url(ovhUrl).build()
                    val response = httpClient.newCall(req).execute()
                    val body = response.body?.string()
                    if (response.isSuccessful && !body.isNullOrBlank() && body.trim().startsWith("{")) {
                        val obj = JSONObject(body)
                        val lyrics = obj.optString("lyrics", "")
                        if (lyrics.isNotBlank()) {
                            return@withContext formatLyrics(lyrics)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Lyrics.ovh failed for $cleanTitle: ${e.message}")
                }
            }
        }

        null
    }

    /**
     * Search artists with query
     */
    suspend fun searchArtists(query: String, page: Int = 1, limit: Int = 40): List<com.example.data.model.SaavnArtistItem> = withContext(Dispatchers.IO) {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val callQuery = "__call=search.getArtistResults&q=$encodedQuery&p=$page&n=$limit"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            val artists = mutableListOf<com.example.data.model.SaavnArtistItem>()
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val id = obj.optString("id", obj.optString("artistid", ""))
                val name = cleanText(obj.optString("name", obj.optString("title", "")))
                val rawImage = obj.optString("image", "")
                val image = getHighQualityImage(rawImage)
                val role = cleanText(obj.optString("role", ""))
                if (id.isNotBlank() && name.isNotBlank() && !name.startsWith("{")) {
                    artists.add(com.example.data.model.SaavnArtistItem(id = id, name = name, image = image, role = role))
                }
            }
            artists
        } catch (e: Exception) {
            Log.e(TAG, "Error searching artists for query $query", e)
            emptyList()
        }
    }

    /**
     * Get Top Artists list for Home Screen Carousel
     */
    suspend fun getTopArtists(page: Int = 1, limit: Int = 50): List<com.example.data.model.SaavnArtistItem> = withContext(Dispatchers.IO) {
        val callQuery = "__call=social.getTopArtists&_format=json&_marker=0&api_version=4&ctx=web6dot0&p=$page&n=$limit"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val topArtistsArray = root.optJSONArray("top_artists") ?: root.optJSONArray("artists") ?: return@withContext emptyList()
            val artists = mutableListOf<com.example.data.model.SaavnArtistItem>()
            for (i in 0 until topArtistsArray.length()) {
                val obj = topArtistsArray.optJSONObject(i) ?: continue
                val id = obj.optString("artistid", obj.optString("id", ""))
                val name = cleanText(obj.optString("name", obj.optString("title", "")))
                val rawImage = obj.optString("image", "")
                val image = rawImage
                    .replace("150x150", "500x500")
                    .replace("50x50", "500x500")
                    .replace("http://", "https://")
                val rawFollowers = obj.optString("follower_count", obj.optString("fan_count", ""))
                val followerCountFormatted = formatFollowers(rawFollowers)
                val role = cleanText(obj.optString("role", "Artist"))
                if (id.isNotBlank() && name.isNotBlank()) {
                    artists.add(
                        com.example.data.model.SaavnArtistItem(
                            id = id,
                            name = name,
                            image = image,
                            role = role,
                            followerCount = followerCountFormatted,
                            isVerified = true
                        )
                    )
                }
            }
            artists
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching top artists", e)
            emptyList()
        }
    }

    /**
     * Get Complete Artist Page Details: Discography, Top Albums, Top Songs (PART 4 Critical Rules)
     */
    suspend fun getArtistPageDetails(artistId: String): com.example.data.model.ArtistDiscography? = withContext(Dispatchers.IO) {
        val callQuery = "__call=artist.getArtistPageDetails&_format=json&_marker=0&artistId=$artistId&n_song=50&n_album=50"
        try {
            val body = executeWithFailover(callQuery) ?: return@withContext null
            val root = JSONObject(body)
            val name = cleanText(root.optString("name", root.optString("artistName", "")))
            val rawImage = root.optString("image", "")
            val image = rawImage
                .replace("150x150", "500x500")
                .replace("50x50", "500x500")
                .replace("http://", "https://")
            val subtitle = cleanText(root.optString("subtitle", root.optString("role", "Playback Singer, Music Director")))
            val rawFollowers = root.optString("follower_count", root.optString("fan_count", ""))
            val followerCountFormatted = formatFollowers(rawFollowers)
            val isVerified = root.optBoolean("isVerified", true)

            // Top Songs
            val songs = mutableListOf<SaavnSongItem>()
            val topSongsObj = root.optJSONObject("topSongs")
            val songsArray = topSongsObj?.optJSONArray("songs") ?: root.optJSONArray("topSongs") ?: root.optJSONArray("songs")
            if (songsArray != null) {
                for (i in 0 until songsArray.length()) {
                    val sObj = songsArray.optJSONObject(i) ?: continue
                    val song = parseSongObject(sObj)
                    if (song.title.isNotBlank()) songs.add(song)
                }
            }

            // Top Albums (Discography) with 4 Critical Parsing Rules
            val albums = mutableListOf<SaavnAlbumItem>()
            val topAlbumsObj = root.optJSONObject("topAlbums")
            val albumsArray = topAlbumsObj?.optJSONArray("albums") ?: root.optJSONArray("topAlbums") ?: root.optJSONArray("albums")
            if (albumsArray != null) {
                for (i in 0 until albumsArray.length()) {
                    val aObj = albumsArray.optJSONObject(i) ?: continue
                    val moreInfo = aObj.optJSONObject("more_info")

                    // 1. Album Title Parsing
                    val rawTitle = aObj.optString("album").ifEmpty {
                        aObj.optString("title").ifEmpty {
                            aObj.optString("name").ifEmpty {
                                moreInfo?.optString("album") ?: "Unknown Album"
                            }
                        }
                    }
                    val albumTitle = cleanText(rawTitle)

                    // 2. Album Image URL Parsing (500x500 HD)
                    val rawImg = aObj.optString("imageUrl").ifEmpty {
                        aObj.optString("image").ifEmpty {
                            moreInfo?.optString("image") ?: ""
                        }
                    }
                    val hdImageUrl = rawImg
                        .replace("150x150", "500x500")
                        .replace("50x50", "500x500")
                        .replace("http://", "https://")

                    // 3. Album Subtitle & Artists
                    val rawSubtitle = aObj.optString("primaryArtists").ifEmpty {
                        aObj.optString("singers").ifEmpty {
                            aObj.optString("subtitle").ifEmpty {
                                moreInfo?.optString("singers") ?: "Album"
                            }
                        }
                    }
                    val albumSubtitle = cleanText(rawSubtitle)

                    // 4. Album ID & Song Count
                    val albumId = aObj.optString("albumid").ifEmpty {
                        aObj.optString("id").ifEmpty {
                            aObj.optString("album_id") ?: ""
                        }
                    }
                    val songCount = aObj.optInt("numSongs", 0).takeIf { it > 0 }
                        ?: aObj.optInt("song_pids", 0)
                    val year = aObj.optString("year", "")
                    val language = cleanText(aObj.optString("language", ""))

                    if (albumId.isNotBlank() && albumTitle.isNotBlank()) {
                        albums.add(
                            SaavnAlbumItem(
                                id = albumId,
                                title = albumTitle,
                                subtitle = albumSubtitle,
                                image = hdImageUrl,
                                artist = albumSubtitle,
                                year = year,
                                language = language,
                                songCount = songCount
                            )
                        )
                    }
                }
            }

            com.example.data.model.ArtistDiscography(
                artistId = artistId,
                artistName = name,
                subtitle = subtitle,
                artistImage = image,
                followerCount = followerCountFormatted,
                isVerified = isVerified,
                topSongs = songs,
                topAlbums = albums
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching artist page details for $artistId", e)
            null
        }
    }
}
