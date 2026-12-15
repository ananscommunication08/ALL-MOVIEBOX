package com.example.data.model

import androidx.compose.runtime.Immutable
import java.io.Serializable

enum class MediaType {
    SONG, ALBUM, PLAYLIST, ARTIST
}

@Immutable
data class MediaItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String = "",
    val type: MediaType = MediaType.SONG,
    val explicitContent: Boolean = false,
    val extraInfo: String = "",
    val language: String = "",
    val followerCount: Long = 0,
    val songCount: Int = 0,
    val encryptedMediaUrl: String = "",
    val badge: String = "",
    val durationSec: Int = 0,
    val permaUrl: String = "",
    val rawType: String = "",
    val stationQuery: String = ""
) : Serializable {
    val isRadioOrStation: Boolean
        get() {
            val rt = rawType.lowercase()
            val sub = subtitle.lowercase()
            val url = permaUrl.lowercase()
            return rt.contains("radio") ||
                rt == "featured" ||
                rt == "station" ||
                sub.contains("radio") ||
                url.contains("/featured/") ||
                url.contains("/radio/")
        }

    fun getHighQualityImage(): String {
        return imageUrl
            .replace("150x150.jpg", "500x500.jpg")
            .replace("50x50.jpg", "500x500.jpg")
            .replace("150x150.png", "500x500.png")
            .replace("50x50.png", "500x500.png")
            .replace("150x150.webp", "500x500.webp")
            .replace("50x50.webp", "500x500.webp")
            .replace("150x150", "500x500")
            .replace("50x50", "500x500")
            .replace("http://", "https://")
    }

    fun toSaavnSongItem(): SaavnSongItem {
        return SaavnSongItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = subtitle,
            durationSec = durationSec,
            image = getHighQualityImage(),
            encryptedMediaUrl = encryptedMediaUrl,
            language = language
        )
    }
}

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}

@Immutable
data class SaavnSongItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artist: String = "",
    val album: String = "",
    val albumId: String = "",
    val durationSec: Int = 0,
    val image: String = "",
    val encryptedMediaUrl: String = "",
    val hasLyrics: Boolean = false,
    val lyricsId: String = "",
    val copyright: String = "",
    val releaseDate: String = "",
    val year: String = "",
    val language: String = "",
    val playCount: Long = 0,
    val directStreamUrl: String = "",
    val isDownloaded: Boolean = false,
    val localFilePath: String = ""
) : Serializable {
    val durationFormatted: String
        get() {
            if (durationSec <= 0) return "0:00"
            val minutes = durationSec / 60
            val seconds = durationSec % 60
            return "%d:%02d".format(minutes, seconds)
        }
}

@Immutable
data class SaavnAlbumItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val image: String = "",
    val artist: String = "",
    val year: String = "",
    val language: String = "",
    val songCount: Int = 0
) : Serializable

@Immutable
data class SaavnPlaylistItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val image: String = "",
    val songCount: Int = 0,
    val followerCount: Long = 0
) : Serializable

@Immutable
data class SaavnArtistItem(
    val id: String,
    val name: String,
    val image: String = "",
    val role: String = "",
    val followerCount: String = "",
    val isVerified: Boolean = true
) : Serializable

@Immutable
data class ArtistDiscography(
    val artistId: String = "",
    val artistName: String = "",
    val subtitle: String = "",
    val artistImage: String = "",
    val followerCount: String = "",
    val isVerified: Boolean = true,
    val topSongs: List<SaavnSongItem> = emptyList(),
    val topAlbums: List<SaavnAlbumItem> = emptyList()
) : Serializable

@Immutable
data class SaavnHomeData(
    val trendingNow: List<MediaItem> = emptyList(),
    val editorialPicks: List<MediaItem> = emptyList(),
    val newReleasesPopHindi: List<MediaItem> = emptyList(),
    val newTrendingAlbums: List<MediaItem> = emptyList(),
    val popHindiAlbums: List<MediaItem> = emptyList(),
    val topCharts: List<MediaItem> = emptyList(),
    val genresAndMoods: List<MediaItem> = emptyList(),
    val topArtistItems: List<MediaItem> = emptyList(),
    val freeHits: List<MediaItem> = emptyList(),
    val bestOf90s: List<MediaItem> = emptyList(),

    // Backward-compatible fields
    val popHindiItems: List<MediaItem> = emptyList(),
    val topArtists: List<SaavnArtistItem> = emptyList(),
    val devotional: List<MediaItem> = emptyList(),
    val trendingItems: List<MediaItem> = emptyList(),
    val featuredPlaylists: List<MediaItem> = emptyList(),
    val newReleases: List<MediaItem> = emptyList(),
    val chartToppers: List<SaavnSongItem> = emptyList(),
    val trendingSongs: List<SaavnSongItem> = emptyList(),
    val topPlaylists: List<SaavnPlaylistItem> = emptyList(),
    val newAlbums: List<SaavnAlbumItem> = emptyList(),
    val charts: List<SaavnPlaylistItem> = emptyList()
)

data class DownloadedSongItem(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val durationSec: Int,
    val bitrateKbps: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
) : Serializable

fun MediaItem.toSaavnMovieItem(): MovieItem {
    val img = getHighQualityImage()
    fun safeField(v: String) = v.replace("|", "%7C")
    return MovieItem(
        id = id,
        title = title,
        description = encryptedMediaUrl,
        coverUrl = img,
        backdropUrl = img,
        genre = subtitle,
        duration = durationSec.toString(),
        corner = badge,
        detailPath = listOf(
            type.name,
            safeField(language),
            songCount.toString(),
            followerCount.toString(),
            safeField(extraInfo),
            safeField(permaUrl),
            safeField(rawType),
            safeField(stationQuery)
        ).joinToString("|"),
        directUrl = encryptedMediaUrl,
        source = "saavn_${type.name.lowercase()}",
        subjectType = 6,
        language = language
    )
}

fun SaavnSongItem.toSaavnMovieItem(): MovieItem {
    val highRes = image
        .replace("150x150", "500x500")
        .replace("50x50", "500x500")
        .replace("http://", "https://")
    return MovieItem(
        id = id,
        title = title,
        description = encryptedMediaUrl,
        coverUrl = highRes,
        backdropUrl = highRes,
        genre = artist.ifBlank { subtitle },
        duration = durationSec.toString(),
        detailPath = listOf(albumId, album, artist, language, hasLyrics.toString()).joinToString("|"),
        directUrl = directStreamUrl.ifBlank { encryptedMediaUrl },
        source = "saavn_song",
        subjectType = 6,
        language = language
    )
}

fun MovieItem.toMediaItemOrNull(): MediaItem? {
    if (!source.startsWith("saavn_", ignoreCase = true) && subjectType != 6) return null
    val parts = detailPath.split("|")
    fun decodeField(idx: Int) = parts.getOrNull(idx).orEmpty().replace("%7C", "|")
    val parsedType = parts.getOrNull(0)?.let { raw ->
        MediaType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: when {
        source.equals("saavn_album", ignoreCase = true) -> MediaType.ALBUM
        source.equals("saavn_playlist", ignoreCase = true) -> MediaType.PLAYLIST
        source.equals("saavn_artist", ignoreCase = true) -> MediaType.ARTIST
        else -> MediaType.SONG
    }
    return MediaItem(
        id = id,
        title = title,
        subtitle = genre,
        imageUrl = coverUrl.ifBlank { backdropUrl },
        type = parsedType,
        extraInfo = decodeField(4),
        language = decodeField(1).ifBlank { language },
        songCount = parts.getOrNull(2)?.toIntOrNull() ?: 0,
        followerCount = parts.getOrNull(3)?.toLongOrNull() ?: 0L,
        encryptedMediaUrl = description.ifBlank { directUrl },
        badge = corner,
        durationSec = duration.toIntOrNull() ?: 0,
        permaUrl = decodeField(5),
        rawType = decodeField(6),
        stationQuery = decodeField(7)
    )
}

fun MovieItem.toSaavnSongOrNull(): SaavnSongItem? {
    if (!source.equals("saavn_song", ignoreCase = true) &&
        !(source.startsWith("saavn_", ignoreCase = true) && toMediaItemOrNull()?.type == MediaType.SONG)
    ) {
        return null
    }
    if (source.equals("saavn_song", ignoreCase = true)) {
        val parts = detailPath.split("|")
        val resolvedArtist = parts.getOrNull(2)?.ifBlank { genre } ?: genre
        val isHttp = directUrl.startsWith("http", ignoreCase = true)
        return SaavnSongItem(
            id = id,
            title = title,
            subtitle = genre,
            artist = resolvedArtist,
            album = parts.getOrNull(1).orEmpty(),
            albumId = parts.getOrNull(0).orEmpty(),
            durationSec = duration.toIntOrNull() ?: 0,
            image = coverUrl.ifBlank { backdropUrl },
            encryptedMediaUrl = description.ifBlank { if (!isHttp) directUrl else "" },
            hasLyrics = parts.getOrNull(4)?.toBooleanStrictOrNull() ?: false,
            language = parts.getOrNull(3)?.ifBlank { language } ?: language,
            directStreamUrl = if (isHttp) directUrl else ""
        )
    }
    return toMediaItemOrNull()?.toSaavnSongItem()
}
