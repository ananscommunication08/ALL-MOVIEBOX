package com.aistudio.moviebox.rust.data

data class MovieItem(
    val id: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String,
    val rating: String,
    val year: String,
    val genre: String,
    val country: String,
    val cornerBadge: String,
    val description: String,
    val detailPath: String,
    val isSeries: Boolean,
    val isShort: Boolean,
    val durationSeconds: Long,
    val rank: Int,
    val subjectType: Int
)

data class HomeSection(
    val id: String,
    val title: String,
    val tagName: String,
    val subTag: String,
    val opId: String,
    val showRank: Boolean,
    val subTabs: List<String>,
    val items: List<MovieItem>
)

data class HomeFeed(
    val tab: String,
    val banners: List<MovieItem>,
    val sections: List<HomeSection>
)

data class CastActor(
    val staffId: String,
    val name: String,
    val character: String,
    val role: String,
    val avatarUrl: String
)

data class DubLanguage(
    val subjectId: String,
    val language: String,
    val detailPath: String
)

data class SeasonInfo(
    val seasonNumber: Int,
    val maxEpisode: Int,
    val resolutions: List<String>
)

data class SubjectDetail(
    val subjectId: String,
    val title: String,
    val description: String,
    val posterUrl: String,
    val backdropUrl: String,
    val rating: String,
    val year: String,
    val country: String,
    val genre: String,
    val uploadedBy: String,
    val durationSeconds: Long,
    val isSeries: Boolean,
    val detailPath: String,
    val seasons: List<SeasonInfo>,
    val dubs: List<DubLanguage>,
    val cast: List<CastActor>
)

data class StreamItem(
    val id: String,
    val resolution: String,
    val resolutionValue: Int,
    val format: String,
    val url: String,
    val sizeBytes: Long,
    val durationSeconds: Long,
    val codecName: String,
    val isPremiumQuality: Boolean,
    val headers: Map<String, String>
)

data class SubtitleItem(
    val id: String,
    val lan: String,
    val lanName: String,
    val url: String
)

data class PlayResult(
    val streams: List<StreamItem>,
    val subtitles: List<SubtitleItem>,
    val hasResource: Boolean
)

data class ActorProfile(
    val staffId: String,
    val name: String,
    val role: String,
    val avatarUrl: String,
    val bio: String,
    val filmography: List<MovieItem>
)

data class SavedDownload(
    val id: String,
    val subjectId: String,
    val title: String,
    val posterUrl: String,
    val resolution: String,
    val format: String,
    val url: String,
    val headers: Map<String, String>,
    val filePath: String,
    val state: String, // "downloading" | "paused" | "completed" | "failed"
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long = 0L,
    val error: String = ""
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
