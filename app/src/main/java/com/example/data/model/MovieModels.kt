package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
enum class AppServer(
    val id: String,
    val title: String,
    val badge: String,
    val description: String,
    val logoUrl: String = "",
    val clayLogoUrl: String = "",
    val clayAccentHex: Long = 0xFFE50914L
) {
    SERVER_1(
        id = "server_1",
        title = "MovieBox",
        badge = "MovieBox",
        description = "Movies, Series & Anime",
        logoUrl = "",
        clayLogoUrl = "https://h5-static.aoneroom.com/ssrStatic/mbOfficial/public/_nuxt/qr-logo.C4FQ4H7K.png",
        clayAccentHex = 0xFFE50914L
    ),
    SERVER_2(
        id = "server_2",
        title = "VSKit",
        badge = "VSKit",
        description = "VSKit Short Dramas",
        logoUrl = "https://vskit.online/logo.svg",
        clayLogoUrl = "https://vskit.online/logo.svg",
        clayAccentHex = 0xFFFF4757L
    ),
    SERVER_3(
        id = "server_3",
        title = "Lookr",
        badge = "Lookr",
        description = "Lookr Movies & Series",
        logoUrl = "https://videodownloader.site/assets/brand/omnisave-icon-hd.png?x-oss-process=image/resize%2Cw_600",
        clayLogoUrl = "https://videodownloader.site/assets/brand/omnisave-icon-hd.png?x-oss-process=image/resize%2Cw_600",
        clayAccentHex = 0xFF06B6D4L
    ),
    SERVER_4(
        id = "server_4",
        title = "Story TV",
        badge = "Shorts",
        description = "Story TV Short Dramas",
        logoUrl = "https://cdn.storytv.asia/wa/prod/splash_logo.svg",
        clayLogoUrl = "https://th.bing.com/th/id/OIP.377J0ugZWaO9W5fXv5A7pAHaHa?w=108&h=108&c=1&bgcl=bde66a&r=0&o=7&dpr=2&pid=ImgRC&rm=3",
        clayAccentHex = 0xFFFF4757L
    ),
    SERVER_5(
        id = "server_5",
        title = "FreeReels",
        badge = "Shorts",
        description = "FreeReels Short Dramas",
        logoUrl = "https://play-lh.googleusercontent.com/4UD1HiZkmoTR3nzr5Z8qPvKzi7K1JptSmHPZtJ7MN7hi5WE8fNxHumvhRFHZS0r1SQ",
        clayLogoUrl = "https://play-lh.googleusercontent.com/4UD1HiZkmoTR3nzr5Z8qPvKzi7K1JptSmHPZtJ7MN7hi5WE8fNxHumvhRFHZS0r1SQ",
        clayAccentHex = 0xFF7C3AEDL
    ),
    SERVER_6(
        id = "server_6",
        title = "JioSaavn",
        badge = "Music",
        description = "JioSaavn Music & Charts",
        logoUrl = "https://play-lh.googleusercontent.com/kl-7LqnjbT0onFUgWNrcz06oRXovfvO_GVYZoLW1jNwl8NlpFx8NCwKgXuvp1hbWdZI",
        clayLogoUrl = "https://play-lh.googleusercontent.com/kl-7LqnjbT0onFUgWNrcz06oRXovfvO_GVYZoLW1jNwl8NlpFx8NCwKgXuvp1hbWdZI",
        clayAccentHex = 0xFF10B981L
    ),
    SERVER_7(
        id = "server_7",
        title = "KukuTV",
        badge = "Shorts",
        description = "KukuTV Short Dramas",
        logoUrl = "https://play-lh.googleusercontent.com/dWUBy6t6HcyHv3ThwCMVWvj80HG_lndyVHQf66Q34IPDN27QFB-sAKBTXT_5WV7Atrmlynpj5oc9syOycSZ6dA",
        clayLogoUrl = "https://play-lh.googleusercontent.com/dWUBy6t6HcyHv3ThwCMVWvj80HG_lndyVHQf66Q34IPDN27QFB-sAKBTXT_5WV7Atrmlynpj5oc9syOycSZ6dA",
        clayAccentHex = 0xFFFF5722L
    );

    companion object {
        val clayServers: List<AppServer>
            get() = listOf(SERVER_1, SERVER_3, SERVER_4, SERVER_5, SERVER_6, SERVER_7)
    }
}

data class FreeReelsEpisodeItem(
    val id: String,
    val name: String,
    val index: Int,
    val duration: Int = 0,
    val videoUrl: String = "",
    val externalAudioH264M3u8: String = "",
    val m3u8Url: String = "",
    val externalAudioH265M3u8: String = "",
    val unlock: Boolean = true
) {
    val playableUrl: String
        get() = videoUrl.ifBlank {
            externalAudioH264M3u8.ifBlank {
                m3u8Url.ifBlank {
                    externalAudioH265M3u8
                }
            }
        }
}

@Immutable
data class VskitEpisodeItem(
    val ep: Int,
    val miniId: String,
    val videoUrl: String,
    val coverUrl: String,
    val durationSec: Int = 0,
    val resolution: String = "480",
    val title: String = "",
    val streams: List<MovieStream> = emptyList()
)

@Immutable
data class MovieItem(
    val id: String,
    val title: String,
    val description: String = "",
    val coverUrl: String = "",
    val backdropUrl: String = "",
    val rating: String = "",
    val ratingCount: Int = 0,
    val releaseDate: String = "",
    val releaseYear: String = "",
    val genre: String = "",
    val country: String = "",
    val corner: String = "",
    val duration: String = "",
    val isShort: Boolean = false,
    val detailPath: String = "",
    val directUrl: String = "",
    val source: String = "",
    val uploadBy: String = "",
    val customHeaders: Map<String, String> = emptyMap(),
    val dubs: List<DubLanguage> = emptyList(),
    val coverWidth: Int = 0,
    val coverHeight: Int = 0,
    val totalEpisodes: Int = 0,
    val isSeries: Boolean = false,
    val isVskitServer: Boolean = false,
    val isStoryTvServer: Boolean = false,
    val isFreeReelsServer: Boolean = false,
    val isKukuTvServer: Boolean = false,
    val subjectType: Int = 1,
    val deepLink: String = "",
    val appointmentDate: String = "",
    val bookedCount: Long = 0L,
    val isComingSoon: Boolean = false,
    val isLive: Boolean = false,
    val language: String = "",
    val titleImageUrl: String = ""
) {
    val subjectTypeInfo: SubjectTypeInfo
        get() = SubjectTypeInfo.from(
            code = subjectType,
            isSeriesFallback = isSeries,
            isShortsFallback = isShortsContent,
            genreOrTag = genre.ifBlank { corner }
        )

    val isLandscapeCover: Boolean
        get() = coverWidth > 0 && coverHeight > 0 && coverWidth > coverHeight

    val isShortsContent: Boolean
        get() = isStoryTvServer ||
                isFreeReelsServer ||
                isKukuTvServer ||
                isVskitServer ||
                subjectType == 7

    val isMovieContent: Boolean
        get() = !isStoryTvServer &&
                !isFreeReelsServer &&
                !isKukuTvServer &&
                !isVskitServer &&
                !isSeries &&
                !isShortsContent &&
                subjectType == 1

    val comingSoonBadgeParts: Pair<String, String>
        get() {
            val raw = appointmentDate.trim().ifBlank { releaseDate.trim() }
            if (raw.isBlank()) return "Soon" to ""
            val isoMatch = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""").find(raw)
            if (isoMatch != null) {
                val monthIdx = isoMatch.groupValues[2].toIntOrNull()?.minus(1) ?: -1
                val day = isoMatch.groupValues[3].padStart(2, '0')
                val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val m = if (monthIdx in months.indices) months[monthIdx] else ""
                if (m.isNotBlank()) return m to day
            }
            val textMonthMatch = Regex("""([A-Za-z]{3,})\s+(\d{1,2})""").find(raw)
            if (textMonthMatch != null) {
                val m = textMonthMatch.groupValues[1].take(3).replaceFirstChar { it.uppercaseChar() }
                val day = textMonthMatch.groupValues[2]
                return m to day
            }
            val dayMonthMatch = Regex("""(\d{1,2})\s+([A-Za-z]{3,})""").find(raw)
            if (dayMonthMatch != null) {
                val day = dayMonthMatch.groupValues[1]
                val m = dayMonthMatch.groupValues[2].take(3).replaceFirstChar { it.uppercaseChar() }
                return m to day
            }
            return "Soon" to ""
        }

    val movieLanguageBadge: String?
        get() {
            if (isComingSoon ||
                isStoryTvServer ||
                isFreeReelsServer ||
                isKukuTvServer ||
                isVskitServer ||
                source.equals("jiosaavn", ignoreCase = true) ||
                subjectType == 6
            ) {
                return null
            }

            if (corner.isNotBlank()) {
                return extractLanguageFromText(corner)
                    ?: normalizeLanguage(corner)
                    ?: languageFromCode(corner)
            }
            return null
        }

    val resolvedHintLanguage: String?
        get() {
            val badge = movieLanguageBadge
            if (!badge.isNullOrBlank()) return badge

            if (language.isNotBlank()) {
                val norm = normalizeLanguage(language) ?: languageFromCode(language)
                if (norm != null) return norm
            }

            if (dubs.isNotEmpty()) {
                for (d in dubs) {
                    if (!d.original) {
                        val norm = normalizeLanguage(d.lanName) ?: languageFromCode(d.lanCode)
                        if (norm != null) return norm
                    }
                }
            }

            val fromText = extractLanguageFromText("$corner $title $genre")
            if (fromText != null) return fromText

            return languageFromCountry(country)
        }

    companion object {
        private val GENERIC_CORNER_WORDS = Regex(
            """\b(ep|eps|episode|episodes|season|sub|only|full|best|hd|fhd|uhd|sd|cam|ts|new|hot|top|vip|free|dub|dubbed|series|movie|movies|short|shorts|drama|anime|trailer|lookr)\b"""
        )

        private val LANGUAGE_CANDIDATES = listOf(
            "dual audio" to "Dual Audio",
            "hindi" to "Hindi",
            "english" to "English",
            "tamil" to "Tamil",
            "telugu" to "Telugu",
            "malayalam" to "Malayalam",
            "kannada" to "Kannada",
            "punjabi" to "Punjabi",
            "bengali" to "Bengali",
            "bangla" to "Bengali",
            "marathi" to "Marathi",
            "bhojpuri" to "Bhojpuri",
            "gujarati" to "Gujarati",
            "nepali" to "Nepali",
            "korean" to "Korean",
            "japanese" to "Japanese",
            "chinese" to "Chinese",
            "mandarin" to "Chinese",
            "spanish" to "Spanish",
            "french" to "French",
            "german" to "German",
            "italian" to "Italian",
            "portuguese" to "Portuguese",
            "russian" to "Russian",
            "turkish" to "Turkish",
            "thai" to "Thai",
            "indonesian" to "Indonesian",
            "urdu" to "Urdu",
            "arabic" to "Arabic"
        )

        fun languageFromCode(code: String): String? = when (code.trim().lowercase()) {
            "hi", "hin" -> "Hindi"
            "en", "eng" -> "English"
            "ta", "tam" -> "Tamil"
            "te", "tel" -> "Telugu"
            "ml", "mal" -> "Malayalam"
            "kn", "kan" -> "Kannada"
            "pa", "pan" -> "Punjabi"
            "bn", "ben" -> "Bengali"
            "mr", "mar" -> "Marathi"
            "gu", "guj" -> "Gujarati"
            "ne", "nep" -> "Nepali"
            "ko", "kor" -> "Korean"
            "ja", "jpn" -> "Japanese"
            "zh", "chi", "zho" -> "Chinese"
            "es", "spa" -> "Spanish"
            "fr", "fre", "fra" -> "French"
            "de", "ger", "deu" -> "German"
            "it", "ita" -> "Italian"
            "pt", "por" -> "Portuguese"
            "ru", "rus" -> "Russian"
            "tr", "tur" -> "Turkish"
            "th", "tha" -> "Thai"
            "id", "ind" -> "Indonesian"
            "ur", "urd" -> "Urdu"
            "ar", "ara" -> "Arabic"
            else -> null
        }

        fun normalizeLanguage(raw: String): String? {
            val trimmed = raw.trim()
            val lower = trimmed.lowercase()
            if (lower.isEmpty() ||
                lower == "null" ||
                lower == "original" ||
                lower == "hd" ||
                lower == "fhd" ||
                lower == "uhd" ||
                lower == "sd" ||
                lower == "new" ||
                lower == "hot" ||
                lower == "top" ||
                lower == "vip" ||
                lower == "free" ||
                lower == "4k" ||
                lower == "cam" ||
                lower == "ts" ||
                lower == "series" ||
                lower == "movie" ||
                lower == "movies" ||
                lower == "short" ||
                lower == "shorts" ||
                lower == "short tv" ||
                lower == "drama" ||
                lower == "anime" ||
                lower == "trailer" ||
                lower == "dubbed" ||
                lower == "lookr" ||
                lower.contains("coming soon")
            ) {
                return null
            }
            return when {
                lower.contains("dual") -> "Dual Audio"
                lower.contains("hindi") -> "Hindi"
                lower.contains("english") -> "English"
                lower.contains("tamil") -> "Tamil"
                lower.contains("telugu") -> "Telugu"
                lower.contains("malayalam") -> "Malayalam"
                lower.contains("kannada") -> "Kannada"
                lower.contains("punjabi") -> "Punjabi"
                lower.contains("bengali") || lower.contains("bangla") -> "Bengali"
                lower.contains("marathi") -> "Marathi"
                lower.contains("bhojpuri") -> "Bhojpuri"
                lower.contains("gujarati") -> "Gujarati"
                lower.contains("nepali") -> "Nepali"
                lower.contains("korean") -> "Korean"
                lower.contains("japanese") -> "Japanese"
                lower.contains("chinese") || lower.contains("mandarin") -> "Chinese"
                lower.contains("spanish") -> "Spanish"
                lower.contains("french") -> "French"
                lower.contains("german") -> "German"
                lower.contains("italian") -> "Italian"
                lower.contains("portuguese") -> "Portuguese"
                lower.contains("russian") -> "Russian"
                lower.contains("turkish") -> "Turkish"
                lower.contains("thai") -> "Thai"
                lower.contains("indonesian") || lower.contains("bahasa") -> "Indonesian"
                lower.contains("urdu") -> "Urdu"
                lower.contains("arabic") -> "Arabic"
                trimmed.length in 3..14 &&
                    !trimmed.any { it.isDigit() } &&
                    !GENERIC_CORNER_WORDS.containsMatchIn(lower) -> trimmed
                else -> null
            }
        }

        fun extractLanguageFromText(text: String): String? {
            val lower = text.lowercase()
            for ((key, value) in LANGUAGE_CANDIDATES) {
                if (Regex("""\b$key\b""").containsMatchIn(lower)) {
                    return value
                }
            }
            return null
        }

        fun languageFromCountry(rawCountry: String): String? {
            val c = rawCountry.trim().lowercase()
            if (c.isEmpty()) return null
            return when {
                c.contains("india") -> "Hindi"
                c.contains("united states") || c == "usa" || c == "us" ||
                    c.contains("united kingdom") || c == "uk" ||
                    c.contains("canada") || c.contains("australia") ||
                    c.contains("new zealand") || c.contains("ireland") ||
                    c.contains("nigeria") -> "English"
                c.contains("korea") -> "Korean"
                c.contains("japan") -> "Japanese"
                c.contains("china") || c.contains("hong kong") || c.contains("taiwan") -> "Chinese"
                c.contains("spain") || c.contains("mexico") || c.contains("argentina") || c.contains("colombia") -> "Spanish"
                c.contains("france") -> "French"
                c.contains("germany") -> "German"
                c.contains("italy") -> "Italian"
                c.contains("turkey") -> "Turkish"
                c.contains("thailand") -> "Thai"
                c.contains("indonesia") -> "Indonesian"
                c.contains("russia") -> "Russian"
                c.contains("brazil") || c.contains("portugal") -> "Portuguese"
                c.contains("pakistan") -> "Urdu"
                else -> null
            }
        }
    }
}

@Immutable
enum class HeroBannerContentType {
    MOVIE,
    SERIES,
    MUSIC,
    SHORTS,
    CATEGORY_GRID,
    RANKING_LIST,
    STAR_PROFILE,
    SUBJECT_LIST,
    UNKNOWN
}

@Immutable
data class HeroBanner(
    val id: String,
    val title: String,
    val description: String = "",
    val backdropUrl: String = "",
    val posterUrl: String = "",
    val subjectId: String = "",
    val rating: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val releaseYear: String = "",
    val country: String = "",
    val corner: String = "",
    val detailPath: String = "",
    val isSeries: Boolean = false,
    val subjectType: Int = 1,
    val deepLink: String = "",
    val contentType: HeroBannerContentType = HeroBannerContentType.UNKNOWN,
    val contentBadge: String = "",
    val categoryType: String = "",
    val rankingListId: String = "",
    val staffId: String = "",
    val tabId: String = "",
    val embeddedSubjects: List<MovieItem> = emptyList()
) {
    val isCollectionOrGridSlide: Boolean
        get() = contentType == HeroBannerContentType.CATEGORY_GRID ||
            contentType == HeroBannerContentType.RANKING_LIST ||
            contentType == HeroBannerContentType.STAR_PROFILE ||
            contentType == HeroBannerContentType.SUBJECT_LIST ||
            (contentType == HeroBannerContentType.UNKNOWN && subjectId.isBlank() && detailPath.isBlank())
}

fun HeroBanner.toMovieItem(): MovieItem {
    val realId = subjectId.takeIf { it.isNotBlank() && it != "0" }
        ?: id.takeIf { it.isNotBlank() && it != "0" }
        ?: ""
    val effectiveSubjType = when {
        contentType == HeroBannerContentType.SHORTS -> 7
        contentType == HeroBannerContentType.MUSIC -> 6
        contentType == HeroBannerContentType.SERIES -> 2
        subjectType > 0 -> subjectType
        isSeries -> 2
        else -> 1
    }
    return MovieItem(
        id = realId,
        title = title,
        description = description,
        coverUrl = posterUrl.ifBlank { backdropUrl },
        backdropUrl = backdropUrl.ifBlank { posterUrl },
        rating = rating,
        genre = genre,
        releaseDate = releaseDate,
        releaseYear = releaseYear,
        country = country,
        corner = corner,
        detailPath = detailPath,
        isSeries = isSeries || effectiveSubjType == 2 || effectiveSubjType == 7,
        subjectType = effectiveSubjType,
        isShort = effectiveSubjType == 7,
        deepLink = deepLink
    )
}

@Immutable
data class MovieStream(
    val id: String,
    val resolution: String,
    val format: String,
    val url: String,
    val size: Long = 0L,
    val duration: Long = 0L,
    val codecName: String = "",
    val headers: Map<String, String> = emptyMap()
)

data class StreamPlayResult(
    val streams: List<MovieStream> = emptyList(),
    val hasResource: Boolean = false,
    val defaultStream: MovieStream? = null,
    val rawJson: String = "",
    val requestUrl: String = "",
    val httpCode: Int = 200,
    val errorMessage: String = ""
)

@Immutable
data class PlatformItem(
    val name: String,
    val uploadBy: String = ""
)

@Immutable
data class CategorySection(
    val id: String,
    val title: String,
    val type: String,
    val items: List<MovieItem>,
    val genreTopId: String = "",
    val detailPath: String = "",
    val opId: String = "",
    val isVskitSection: Boolean = false,
    val deepLink: String = "",
    val rankingListId: String = ""
) {
    val isLandscapeDetected: Boolean
        get() {
            val itemsWithDims = items.filter { it.coverWidth > 0 && it.coverHeight > 0 }
            return if (itemsWithDims.isNotEmpty()) {
                val landscapeCount = itemsWithDims.count { it.coverWidth > it.coverHeight }
                landscapeCount * 2 >= itemsWithDims.size
            } else {
                false
            }
        }

    val isHotShortTvSection: Boolean
        get() {
            val normalized = title.replace("🔥", "").replace(" ", "").lowercase()
            return normalized.contains("hotshorttv") || title.contains("Hot Short TV", ignoreCase = true)
        }

    val isShortsSection: Boolean
        get() = isHotShortTvSection || isVskitSection

    val hasViewMoreDestination: Boolean
        get() = deepLink.isNotBlank() || genreTopId.isNotBlank() || rankingListId.isNotBlank()
}

@Immutable
data class HomeFeedData(
    val heroBanners: List<HeroBanner> = emptyList(),
    val platforms: List<PlatformItem> = emptyList(),
    val sections: List<CategorySection> = emptyList()
)

@Immutable
data class SeasonInfo(
    val seasonNumber: Int,
    val maxEp: Int,
    val resolutions: List<Int> = emptyList(),
    val episodeNumbers: List<Int> = emptyList()
) {
    val resolvedEpisodeNumbers: List<Int>
        get() = if (episodeNumbers.isNotEmpty()) {
            episodeNumbers.filter { it > 0 }.distinct().sorted()
        } else if (maxEp > 0) {
            (1..maxEp).toList()
        } else {
            emptyList()
        }

    val startEp: Int
        get() = resolvedEpisodeNumbers.firstOrNull() ?: 0

    val endEp: Int
        get() = resolvedEpisodeNumbers.lastOrNull() ?: maxEp

    val episodeCount: Int
        get() = resolvedEpisodeNumbers.size

    val isCustomRange: Boolean
        get() {
            val eps = resolvedEpisodeNumbers
            return eps.isNotEmpty() && (eps.first() != 1 || eps.last() != eps.size)
        }

    val episodeRangeLabel: String
        get() {
            val eps = resolvedEpisodeNumbers
            if (eps.isEmpty()) return ""
            return if (eps.first() == eps.last()) "${eps.first()}" else "${eps.first()}-${eps.last()}"
        }

    companion object {
        private const val MAX_EXPANDED_RANGE = 2000

        /**
         * Parses episode specs such as "18,19,20,21", "18-21", "15–25", "1, 2, 5-8",
         * or space/semicolon-separated numbers into a sorted distinct positive list.
         */
        fun parseEpisodeNumbersSpec(raw: String): List<Int> {
            val cleaned = raw
                .trim()
                .replace(Regex("""[–—]"""), "-")
                .replace(Regex("""(?i)\b(?:eps?|episodes?)\b"""), " ")
            if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return emptyList()

            val result = mutableSetOf<Int>()
            val tokens = cleaned.split(Regex("""[,;|/\s]+"""))
            for (token in tokens) {
                val t = token.trim()
                if (t.isEmpty()) continue
                val rangeMatch = Regex("""^(\d+)-(\d+)$""").matchEntire(t)
                if (rangeMatch != null) {
                    val start = rangeMatch.groupValues[1].toIntOrNull() ?: continue
                    val end = rangeMatch.groupValues[2].toIntOrNull() ?: continue
                    if (start > 0 && end >= start && (end - start) <= MAX_EXPANDED_RANGE) {
                        for (n in start..end) result.add(n)
                    } else if (start > 0 && end > 0 && start > end && (start - end) <= MAX_EXPANDED_RANGE) {
                        for (n in end..start) result.add(n)
                    }
                    continue
                }
                val single = Regex("""^\d+$""").matchEntire(t)?.value?.toIntOrNull()
                if (single != null && single > 0) {
                    result.add(single)
                }
            }
            return result.sorted()
        }
    }
}

@Immutable
data class CastActor(
    val staffId: String = "",
    val name: String = "",
    val character: String = "",
    val avatarUrl: String = ""
)

@Immutable
data class DubLanguage(
    val subjectId: String = "",
    val lanName: String = "",
    val lanCode: String = "",
    val original: Boolean = false,
    val type: Int = 0,
    val detailPath: String = ""
)

data class SubjectDetailResult(
    val subjectId: String = "",
    val subjectType: Int = 1, // 1 = Movie, 2 = TV Series
    val title: String = "",
    val description: String = "",
    val coverUrl: String = "",
    val backdropUrl: String = "",
    val releaseDate: String = "",
    val releaseYear: String = "",
    val genre: String = "",
    val country: String = "",
    val rating: String = "",
    val ratingCount: Int = 0,
    val durationFormatted: String = "",
    val corner: String = "",
    val subtitles: String = "",
    val isSeries: Boolean = false,
    val totalEpisodes: Int = 0,
    val seasons: List<SeasonInfo> = emptyList(),
    val cast: List<CastActor> = emptyList(),
    val detailPath: String = "",
    val hasResource: Boolean = true,
    val appointmentDate: String = "",
    val bookedCount: Long = 0L,
    val trailerUrl: String = "",
    val source: String = "",
    val uploadBy: String = "",
    val dubs: List<DubLanguage> = emptyList(),
    val rawJson: String = ""
) {
    val isShortsFromSource: Boolean
        get() = subjectType == 7

    val subjectTypeInfo: SubjectTypeInfo
        get() = SubjectTypeInfo.from(
            code = subjectType,
            isSeriesFallback = isSeries,
            isShortsFallback = isShortsFromSource,
            genreOrTag = genre.ifBlank { corner }
        )
}
