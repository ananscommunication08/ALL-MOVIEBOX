package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.FreeReelsApiClient
import com.example.data.api.LookrApiClient
import com.example.data.api.MovieBoxApiClient
import com.example.data.api.StoryTvApiClient
import com.example.data.api.VskitShortsApiClient
import com.example.data.download.EpisodeDownloadRequest
import com.example.data.download.MovieDownloadManager
import com.example.data.model.DubLanguage
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.SeasonInfo
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayPastelPill
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

private data class PickerProbeInfo(
    val isLoading: Boolean = false,
    val url: String = "",
    val sizeBytes: Long = 0L,
    val isAvailable: Boolean = true
)

@Composable
fun DownloadPickerScreen(
    movie: MovieItem,
    dubs: List<DubLanguage>,
    seasons: List<SeasonInfo>,
    initialSeason: Int,
    initialEpisodes: List<Int>,
    initialDub: DubLanguage?,
    isShorts: Boolean,
    onBackClick: () -> Unit,
    onDownloadsStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = ClayTheme.colors
    val downloadManager = remember { MovieDownloadManager.getInstance(context) }
    val coroutineScope = rememberCoroutineScope()

    val isFreeReels = movie.id.startsWith("freereels_") || movie.source.equals("freereels", ignoreCase = true)
    val isVskit = movie.id.startsWith("vskit_") || movie.source.equals("vskit", ignoreCase = true)
    val isStoryTv = movie.id.startsWith("storytv_") || movie.id.startsWith("story_") || movie.source.equals("storytv", ignoreCase = true)
    val isKukuTv = movie.isKukuTvServer || movie.id.startsWith("kukutv_") || movie.source.equals("kukutv", ignoreCase = true)
    val isLookr = movie.id.startsWith("lookr_") || movie.source.equals("lookr", ignoreCase = true)

    val sourceName = when {
        isFreeReels -> "freereels"
        isVskit -> "vskit"
        isStoryTv -> "storytv"
        isKukuTv -> "kukutv"
        isLookr -> "lookr"
        else -> movie.source.ifBlank { "moviebox" }
    }

    var activeDub by remember(dubs, initialDub) {
        mutableStateOf(initialDub ?: dubs.firstOrNull())
    }
    var activeSeasons by remember(seasons) {
        mutableStateOf(seasons)
    }
    var selectedSeason by remember(initialSeason, seasons) {
        mutableIntStateOf(
            initialSeason.takeIf { it > 0 }
                ?: seasons.firstOrNull()?.seasonNumber
                ?: 1
        )
    }

    val isSeries = remember(movie, activeSeasons, initialEpisodes, isShorts) {
        movie.isSeries || isShorts || activeSeasons.isNotEmpty() || initialEpisodes.size > 1 ||
            (movie.subjectType != 1 && movie.subjectType != 6)
    }

    val episodeNumbers = remember(isSeries, activeSeasons, selectedSeason, initialEpisodes, initialSeason, movie.totalEpisodes) {
        if (!isSeries) {
            emptyList()
        } else {
            val seasonObj = activeSeasons.firstOrNull { it.seasonNumber == selectedSeason }
            val explicitSeasonEps = seasonObj?.episodeNumbers?.filter { it > 0 }?.distinct()?.sorted().orEmpty()
            when {
                explicitSeasonEps.isNotEmpty() -> explicitSeasonEps
                initialEpisodes.isNotEmpty() && (activeSeasons.isEmpty() || selectedSeason == initialSeason) ->
                    initialEpisodes.filter { it > 0 }.distinct().sorted()
                seasonObj != null && seasonObj.resolvedEpisodeNumbers.isNotEmpty() ->
                    seasonObj.resolvedEpisodeNumbers
                else -> {
                    if (movie.totalEpisodes > 0) {
                        (1..movie.totalEpisodes).toList()
                    } else {
                        emptyList()
                    }
                }
            }
        }
    }

    val activeSubjectId = activeDub?.subjectId?.ifBlank { null } ?: movie.id
    val activeDetailPath = activeDub?.detailPath?.ifBlank { null } ?: movie.detailPath

    var availableQualities by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedQuality by remember { mutableStateOf("") }
    var selectedMovieIncluded by remember { mutableStateOf(true) }
    var selectedEpisodes by remember(selectedSeason, episodeNumbers) {
        mutableStateOf(
            if (isSeries && episodeNumbers.isNotEmpty()) setOf(episodeNumbers.first()) else emptySet()
        )
    }
    var showRangeDialog by remember { mutableStateOf(false) }

    val probeMap = remember { mutableStateMapOf<String, PickerProbeInfo>() }
    val streamUrlMap = remember { mutableStateMapOf<String, String>() }
    val episodeStreamsMap = remember { mutableStateMapOf<String, List<MovieStream>>() }
    var probeGeneration by remember { mutableIntStateOf(0) }

    suspend fun fetchStreamsForTarget(
        subjectId: String,
        detailPath: String,
        season: Int,
        ep: Int
    ): List<MovieStream> {
        return try {
            when {
                isFreeReels -> {
                    val cleanId = subjectId.removePrefix("freereels_")
                    val eps = FreeReelsApiClient.fetchEpisodes(cleanId)
                    val target = eps.find { it.index == ep } ?: eps.getOrNull((ep - 1).coerceAtLeast(0)) ?: eps.firstOrNull()
                    val url = target?.playableUrl.orEmpty()
                    if (url.isNotBlank()) listOf(MovieStream("fr_$ep", "720p", "HLS", url)) else emptyList()
                }
                isVskit -> {
                    val cleanId = subjectId.removePrefix("vskit_")
                    val eps = VskitShortsApiClient.fetchShortsEpisodes(cleanId)
                    val target = eps.find { it.ep == ep } ?: eps.firstOrNull()
                    val streams = target?.streams.orEmpty().filter { it.url.isNotBlank() }
                    if (streams.isNotEmpty()) streams
                    else if (!target?.videoUrl.isNullOrBlank()) listOf(MovieStream("vk_$ep", "${target?.resolution ?: "720"}p", "MP4", target!!.videoUrl))
                    else emptyList()
                }
                isStoryTv -> {
                    val cleanId = subjectId.removePrefix("storytv_").removePrefix("story_")
                    val url = StoryTvApiClient.fetchEpisodeStream(cleanId, ep).orEmpty()
                    if (url.isNotBlank()) {
                        if (url.contains(".m3u8", ignoreCase = true)) {
                            StoryTvApiClient.fetchHlsStreamQualities(url).ifEmpty {
                                listOf(MovieStream("st_$ep", "720p", "HLS", url))
                            }
                        } else {
                            listOf(MovieStream("st_$ep", "720p", "MP4", url))
                        }
                    } else emptyList()
                }
                isKukuTv -> {
                    val slug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                        detailPath.ifBlank { subjectId }
                    )
                    val url = com.example.data.api.KukuTvApiClient.fetchEpisodeStream(slug, ep).orEmpty()
                    if (url.isNotBlank()) {
                        if (url.contains(".m3u8", ignoreCase = true)) {
                            com.example.data.api.KukuTvApiClient.fetchHlsStreamQualities(url).ifEmpty {
                                listOf(MovieStream("kt_$ep", "720p", "HLS", url))
                            }
                        } else {
                            listOf(MovieStream("kt_$ep", "720p", "MP4", url))
                        }
                    } else emptyList()
                }
                isLookr -> {
                    val cleanId = subjectId.removePrefix("lookr_")
                    LookrApiClient.fetchStreams(
                        subjectId = cleanId,
                        detailPath = detailPath,
                        se = if (isSeries) season else 0,
                        ep = if (isSeries) ep else 0
                    )
                }
                else -> {
                    MovieBoxApiClient.fetchPlayStreams(
                        context = context,
                        subjectId = subjectId,
                        detailPath = detailPath,
                        isShort = isShorts,
                        season = if (isSeries) season else 0,
                        episode = if (isSeries) ep else 0
                    ).streams
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun extractQualityNumber(raw: String): Int {
        val firstPart = raw.split(",").firstOrNull().orEmpty().trim()
        val dimMatch = Regex("""(\d+)\s*[xX×*]\s*(\d+)""").find(firstPart)
        if (dimMatch != null) {
            val w = dimMatch.groupValues[1].toIntOrNull() ?: 0
            val h = dimMatch.groupValues[2].toIntOrNull() ?: 0
            val minDim = minOf(w, h)
            if (minDim > 0) return minDim
        }
        val num = Regex("""\d+""").find(firstPart)?.value?.toIntOrNull()
        return if (num != null && num > 0) num else 720
    }

    fun normalizeQualityLabel(raw: String): String {
        return "${extractQualityNumber(raw)}p"
    }

    fun qualityInt(q: String): Int = extractQualityNumber(q)

    fun formatDubChipLabel(dub: DubLanguage): String {
        val dubName = dub.lanName.ifBlank { dub.lanCode.uppercase() }.trim()
        return if (dub.original) {
            when {
                dubName.isBlank() -> "Original Audio"
                dubName.equals("Original Audio", ignoreCase = true) ||
                    dubName.equals("Original", ignoreCase = true) ||
                    dubName.startsWith("Original Audio", ignoreCase = true) -> dubName
                else -> "Original Audio • $dubName"
            }
        } else {
            when {
                dubName.isBlank() -> "Dub"
                dubName.contains("dub", ignoreCase = true) -> dubName
                else -> "$dubName dub"
            }
        }
    }

    // Reload dub detail if user switches dub
    LaunchedEffect(activeDub?.subjectId) {
        val dubId = activeDub?.subjectId?.ifBlank { null } ?: return@LaunchedEffect
        if (dubId != movie.id && isSeries && !isFreeReels && !isVskit && !isStoryTv && !isKukuTv) {
            val detail = if (isLookr) {
                LookrApiClient.fetchSubjectDetail(
                    detailPath = activeDetailPath,
                    subjectId = dubId.removePrefix("lookr_")
                )
            } else {
                MovieBoxApiClient.fetchSubjectDetail(
                    context = context,
                    detailPath = activeDetailPath,
                    fallbackSubjectId = dubId
                )
            }
            if (detail != null && detail.seasons.isNotEmpty()) {
                activeSeasons = detail.seasons
                if (detail.seasons.none { it.seasonNumber == selectedSeason }) {
                    selectedSeason = detail.seasons.first().seasonNumber
                }
            }
        }
    }

    // Batch-5 stream & byte size probe matching Flutter DownloadPickerScreen
    LaunchedEffect(activeSubjectId, selectedSeason, selectedQuality, episodeNumbers, isSeries) {
        val gen = probeGeneration + 1
        probeGeneration = gen

        if (!isSeries) {
            val probeKey = "${activeSubjectId}_movie_$selectedQuality"
            if (probeMap[probeKey]?.isLoading == true) return@LaunchedEffect
            probeMap[probeKey] = PickerProbeInfo(isLoading = true)
            val streams = fetchStreamsForTarget(activeSubjectId, activeDetailPath, 0, 0)
            if (probeGeneration != gen) return@LaunchedEffect

            val distinctQualities = streams
                .map { normalizeQualityLabel(it.resolution) }
                .distinct()
                .sortedByDescending { qualityInt(it) }
            if (distinctQualities.isNotEmpty()) {
                availableQualities = distinctQualities
                if (!distinctQualities.contains(selectedQuality)) {
                    selectedQuality = distinctQualities.firstOrNull { it == "720p" } ?: distinctQualities.first()
                }
            }

            val targetNum = qualityInt(selectedQuality)
            val chosen = streams.firstOrNull { normalizeQualityLabel(it.resolution) == selectedQuality }
                ?: streams.firstOrNull { extractQualityNumber(it.resolution) == targetNum }
                ?: streams.firstOrNull()

            if (chosen == null || chosen.url.isBlank()) {
                probeMap[probeKey] = PickerProbeInfo(isLoading = false, url = "", sizeBytes = 0L, isAvailable = false)
            } else {
                streamUrlMap["0_0_$selectedQuality"] = chosen.url
                val size = if (chosen.size >= 65536L) {
                    chosen.size
                } else {
                    downloadManager.probeStreamByteSize(
                        url = chosen.url,
                        resolution = qualityInt(selectedQuality),
                        durationSec = chosen.duration,
                        headers = movie.customHeaders + chosen.headers
                    )
                }
                if (probeGeneration == gen) {
                    probeMap[probeKey] = PickerProbeInfo(
                        isLoading = false,
                        url = chosen.url,
                        sizeBytes = size,
                        isAvailable = true
                    )
                }
            }
            return@LaunchedEffect
        }

        // Series / Shorts batch-8 probing with immediate per-episode UI updates
        var didSyncQualities = false
        val batches = episodeNumbers.chunked(8)
        for (batch in batches) {
            if (probeGeneration != gen) break
            batch.forEach { ep ->
                val k = "${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"
                if (probeMap[k] == null) {
                    probeMap[k] = PickerProbeInfo(isLoading = true)
                }
            }

            batch.map { ep ->
                coroutineScope.async {
                    val k = "${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"
                    val existing = probeMap[k]
                    if (existing != null && !existing.isLoading && existing.url.isNotBlank()) {
                        return@async
                    }
                    val epCacheKey = "${activeSubjectId}_s${selectedSeason}_e${ep}"
                    val streams = episodeStreamsMap[epCacheKey] ?: fetchStreamsForTarget(
                        activeSubjectId,
                        activeDetailPath,
                        selectedSeason,
                        ep
                    ).also { fetched ->
                        if (fetched.isNotEmpty()) {
                            episodeStreamsMap[epCacheKey] = fetched
                        }
                    }
                    if (probeGeneration != gen) return@async
                    if (!didSyncQualities && streams.isNotEmpty()) {
                        val quals = streams
                            .map { normalizeQualityLabel(it.resolution) }
                            .distinct()
                            .sortedByDescending { qualityInt(it) }
                        if (quals.isNotEmpty()) {
                            didSyncQualities = true
                            availableQualities = quals
                            if (!quals.contains(selectedQuality)) {
                                selectedQuality = quals.firstOrNull { it == "720p" } ?: quals.first()
                            }
                        }
                    }

                    val targetNum = qualityInt(selectedQuality)
                    val chosen = streams.firstOrNull { normalizeQualityLabel(it.resolution) == selectedQuality }
                        ?: streams.firstOrNull { extractQualityNumber(it.resolution) == targetNum }
                        ?: streams.firstOrNull()

                    if (chosen == null || chosen.url.isBlank()) {
                        probeMap[k] = PickerProbeInfo(isLoading = false, url = "", sizeBytes = 0L, isAvailable = false)
                    } else {
                        streamUrlMap["${selectedSeason}_${ep}_$selectedQuality"] = chosen.url
                        if (chosen.size >= 65536L) {
                            probeMap[k] = PickerProbeInfo(isLoading = false, url = chosen.url, sizeBytes = chosen.size, isAvailable = true)
                        } else {
                            // Publish availability right away, then fill in probed byte size immediately when returned.
                            probeMap[k] = PickerProbeInfo(isLoading = false, url = chosen.url, sizeBytes = 0L, isAvailable = true)
                            val bytes = downloadManager.probeStreamByteSize(
                                url = chosen.url,
                                resolution = qualityInt(selectedQuality),
                                durationSec = chosen.duration,
                                headers = movie.customHeaders + chosen.headers
                            )
                            if (probeGeneration == gen && bytes >= 65536L) {
                                probeMap[k] = PickerProbeInfo(isLoading = false, url = chosen.url, sizeBytes = bytes, isAvailable = true)
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }

    BackHandler(onBack = onBackClick)

    val availableEpisodeNumbers = remember(episodeNumbers, probeMap.toMap(), activeSubjectId, selectedSeason, selectedQuality) {
        episodeNumbers.filter { ep ->
            val info = probeMap["${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"]
            info == null || info.isLoading || info.isAvailable
        }
    }

    val selectedCount = if (isSeries) selectedEpisodes.size else if (selectedMovieIncluded) 1 else 0
    val selectedTotalBytes = remember(isSeries, selectedEpisodes, selectedMovieIncluded, probeMap.toMap(), activeSubjectId, selectedSeason, selectedQuality) {
        if (!isSeries) {
            if (selectedMovieIncluded) probeMap["${activeSubjectId}_movie_$selectedQuality"]?.sizeBytes ?: 0L else 0L
        } else {
            selectedEpisodes.sumOf { ep ->
                probeMap["${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"]?.sizeBytes ?: 0L
            }
        }
    }

    fun startSelectedDownloads() {
        if (selectedCount <= 0) return
        val langName = activeDub?.lanName?.ifBlank { activeDub?.lanCode?.uppercase() }.orEmpty()
        val targetMovie = movie.copy(
            id = activeSubjectId,
            detailPath = activeDetailPath
        )

        if (!isSeries) {
            val probeKey = "${activeSubjectId}_movie_$selectedQuality"
            val probe = probeMap[probeKey]
            val url = streamUrlMap["0_0_$selectedQuality"] ?: probe?.url.orEmpty()
            val groupId = "${activeSubjectId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}_${selectedQuality}_${langName.ifBlank { "orig" }}"
            downloadManager.startBatchGroupedDownload(
                movie = targetMovie,
                quality = selectedQuality,
                dubLabel = langName,
                source = sourceName,
                detailPath = activeDetailPath,
                subjectType = movie.subjectType,
                isShort = isShorts,
                isSeries = false,
                displayTitle = movie.title,
                groupId = groupId,
                episodes = listOf(
                    EpisodeDownloadRequest(
                        seasonNumber = 0,
                        episodeNumber = 0,
                        url = url,
                        expectedBytes = probe?.sizeBytes ?: 0L
                    )
                )
            )
        } else {
            val sortedEps = selectedEpisodes.sorted()
            val reqs = sortedEps.map { ep ->
                val k = "${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"
                val probe = probeMap[k]
                val url = streamUrlMap["${selectedSeason}_${ep}_$selectedQuality"] ?: probe?.url.orEmpty()
                EpisodeDownloadRequest(
                    seasonNumber = selectedSeason,
                    episodeNumber = ep,
                    url = url,
                    expectedBytes = probe?.sizeBytes ?: 0L
                )
            }
            val displayTitle = if (sortedEps.size == 1) {
                "${movie.title} • S$selectedSeason E${sortedEps.first()}"
            } else {
                "${movie.title} (${sortedEps.size} Episodes)"
            }
            val groupId = "${activeSubjectId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}_s${selectedSeason}_${selectedQuality}_${System.currentTimeMillis()}"
            downloadManager.startBatchGroupedDownload(
                movie = targetMovie,
                quality = selectedQuality,
                dubLabel = langName,
                source = sourceName,
                detailPath = activeDetailPath,
                subjectType = movie.subjectType,
                isShort = isShorts,
                isSeries = true,
                displayTitle = displayTitle,
                groupId = groupId,
                episodes = reqs
            )
        }
        onDownloadsStarted()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("download_picker_screen")
    ) {
        // Top bar matching Flutter DownloadPickerScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, end = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClayIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
                modifier = Modifier.testTag("download_picker_back")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Download",
                color = clay.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            // Audio / Dub Row
            if (dubs.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(dubs, key = { "${it.subjectId}_${it.lanCode}_${it.lanName}" }) { dub ->
                        val isSelected = activeDub == dub || (
                            activeDub?.subjectId == dub.subjectId &&
                                activeDub?.lanCode == dub.lanCode &&
                                activeDub?.lanName == dub.lanName
                            )
                        ClayPillChip(
                            label = formatDubChipLabel(dub),
                            selected = isSelected,
                            accentColor = ClayPalette.Purple,
                            borderRadius = 8.dp,
                            onClick = {
                                if (!isSelected) {
                                    activeDub = dub
                                    probeMap.clear()
                                    streamUrlMap.clear()
                                    probeGeneration++
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Seasons Row
            if (isSeries && activeSeasons.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(activeSeasons, key = { it.seasonNumber }) { season ->
                        val isSelected = season.seasonNumber == selectedSeason
                        ClayPillChip(
                            label = "Season ${season.seasonNumber}",
                            selected = isSelected,
                            accentColor = ClayPalette.CoralPinkDark,
                            borderRadius = 8.dp,
                            onClick = {
                                if (!isSelected) {
                                    selectedSeason = season.seasonNumber
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Quality Selector Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                availableQualities.forEach { q ->
                    ClayPillChip(
                        label = q,
                        selected = selectedQuality == q,
                        accentColor = ClayPalette.Purple,
                        borderRadius = 8.dp,
                        onClick = { selectedQuality = q }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isSeries) {
                // Single Movie Download Card
                val probeKey = "${activeSubjectId}_movie_$selectedQuality"
                val probe = probeMap[probeKey]
                val langName = activeDub?.lanName?.ifBlank { activeDub?.lanCode?.uppercase() }.orEmpty()
                val langTag = if (langName.isNotBlank()) " • $langName" else ""
                val subtitleText = when {
                    probe == null || probe.isLoading -> "Calculating size..."
                    !probe.isAvailable -> "Unavailable in $selectedQuality"
                    probe.sizeBytes >= 65536L -> MovieDownloadManager.formatBytes(probe.sizeBytes)
                    else -> "MP4 Ready"
                }

                ClayContainer(
                    radius = 8.dp,
                    depth = 0.78f,
                    color = if (selectedMovieIncluded) {
                        lerp(clay.surfaceElevated, ClayPalette.Purple, if (clay.isDark) 0.28f else 0.12f)
                    } else {
                        clay.surfaceElevated
                    },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (selectedMovieIncluded) {
                                Modifier.border(1.5.dp, ClayPalette.Purple, RoundedCornerShape(8.dp))
                            } else Modifier
                        )
                        .clickable {
                            selectedMovieIncluded = !selectedMovieIncluded
                        }
                        .testTag("download_picker_movie_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = ClayPalette.CoralPinkDark,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${movie.title}$langTag • ${selectedQuality.lowercase()}",
                                color = clay.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = subtitleText,
                                color = if (probe?.isAvailable == false) ClayPalette.MovieBoxRed else clay.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (probe?.isLoading == true) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ClayPalette.Purple,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (selectedMovieIncluded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                contentDescription = "Select for download",
                                tint = ClayPalette.Purple,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            } else {
                // Series / Shorts 5-column Episode Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Select Episodes",
                        color = clay.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${selectedEpisodes.size} / ${episodeNumbers.size}",
                        color = clay.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (episodeNumbers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No episodes available",
                            color = clay.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(episodeNumbers, key = { "${selectedSeason}_$it" }) { ep ->
                        val probe = probeMap["${activeSubjectId}_s${selectedSeason}_e${ep}_$selectedQuality"]
                        val isUnavailable = probe != null && !probe.isLoading && !probe.isAvailable
                        val isSelected = selectedEpisodes.contains(ep) && !isUnavailable

                        val tileColor = when {
                            isSelected -> lerp(clay.surfaceElevated, ClayPalette.Purple, if (clay.isDark) 0.34f else 0.14f)
                            else -> clay.surfaceElevated
                        }

                        val sizeLabel = when {
                            probe == null || probe.isLoading -> "..."
                            isUnavailable -> "Unavailable"
                            probe.sizeBytes >= 65536L -> MovieDownloadManager.formatBytes(probe.sizeBytes)
                            else -> "MP4"
                        }

                        ClayContainer(
                            radius = 8.dp,
                            depth = if (isSelected) 0.85f else 0.55f,
                            color = tileColor,
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.96f)
                                .then(if (isUnavailable) Modifier.alpha(0.42f) else Modifier)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(1.5.dp, ClayPalette.Purple, RoundedCornerShape(8.dp))
                                    } else Modifier
                                )
                                .clickable(enabled = !isUnavailable) {
                                    selectedEpisodes = if (selectedEpisodes.contains(ep)) {
                                        selectedEpisodes - ep
                                    } else {
                                        selectedEpisodes + ep
                                    }
                                }
                                .testTag("download_ep_tile_$ep")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = ep.toString().padStart(3, '0'),
                                    color = if (isSelected) ClayPalette.Purple else clay.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = sizeLabel,
                                    color = if (isUnavailable) ClayPalette.MovieBoxRed else clay.textSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        // Bottom Bar matching Flutter DownloadPickerScreen
        ClayContainer(
            radius = 0.dp,
            depth = 0.85f,
            color = clay.surfaceElevated,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isSeries) {
                    val allSelected = availableEpisodeNumbers.isNotEmpty() &&
                        availableEpisodeNumbers.all { selectedEpisodes.contains(it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (allSelected) "Clear All" else "Select All",
                            color = ClayPalette.Purple,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clickable {
                                    selectedEpisodes = if (allSelected) emptySet() else availableEpisodeNumbers.toSet()
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                        )
                        Text(
                            text = "$selectedCount selected",
                            color = ClayPalette.Purple,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Custom Range",
                            color = clay.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { showRangeDialog = true }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                val ctaLabel = if (selectedTotalBytes > 0L) {
                    "Download (${MovieDownloadManager.formatBytes(selectedTotalBytes)})"
                } else {
                    "Download"
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .then(if (selectedCount <= 0) Modifier.alpha(0.45f) else Modifier)
                        .clayPastelPill(clay = clay, pastelColor = ClayPalette.Purple, radius = 8.dp, depth = 0.85f)
                        .clickable(enabled = selectedCount > 0) { startSelectedDownloads() }
                        .testTag("download_picker_submit"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = ctaLabel,
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    if (showRangeDialog && isSeries) {
        val minEp = episodeNumbers.minOrNull() ?: 1
        val maxEp = episodeNumbers.maxOrNull() ?: minEp
        var fromText by remember(minEp) { mutableStateOf(minEp.toString()) }
        var toText by remember(maxEp) { mutableStateOf(maxEp.toString()) }
        var rangeError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            containerColor = clay.surfaceElevated,
            titleContentColor = clay.textPrimary,
            textContentColor = clay.textSecondary,
            title = {
                Text(
                    text = "Custom Episode Range",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter episode numbers between $minEp and $maxEp:",
                        fontSize = 13.sp,
                        color = clay.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fromText,
                            onValueChange = {
                                fromText = it.filter { ch -> ch.isDigit() }
                                rangeError = null
                            },
                            label = { Text("From") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toText,
                            onValueChange = {
                                toText = it.filter { ch -> ch.isDigit() }
                                rangeError = null
                            },
                            label = { Text("To") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!rangeError.isNullOrBlank()) {
                        Text(
                            text = rangeError!!,
                            color = ClayPalette.MovieBoxRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val f = fromText.toIntOrNull()
                        val t = toText.toIntOrNull()
                        if (f == null || t == null || f < minEp || t > maxEp || f > t) {
                            rangeError = "Enter a valid range from $minEp to $maxEp."
                        } else {
                            val filtered = episodeNumbers.filter { it in f..t && availableEpisodeNumbers.contains(it) }.toSet()
                            selectedEpisodes = filtered
                            showRangeDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ClayPalette.Purple)
                ) {
                    Text("Apply", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRangeDialog = false }) {
                    Text("Cancel", color = clay.textSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
