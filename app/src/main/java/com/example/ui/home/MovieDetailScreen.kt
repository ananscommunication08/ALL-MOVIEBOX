package com.example.ui.home

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.api.MovieBoxApiClient
import com.example.data.download.DownloadItem
import com.example.data.model.DubLanguage
import com.example.data.model.MovieItem
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamPlayResult
import com.example.data.model.SubjectDetailResult
import com.example.data.model.SubjectTypeInfo
import com.example.data.music.MusicPlayerManager
import kotlinx.coroutines.launch
import com.example.ui.home.components.ClayEpisodesPickerContent
import com.example.ui.home.components.ClayThinSeekBar
import com.example.ui.home.components.DetailVideoPlayer
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayPastelPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieDetailScreen(
    movie: MovieItem,
    playlist: List<MovieItem> = emptyList(),
    isFromShortsPage: Boolean = false,
    isDownloaded: Boolean = false,
    downloadedSeason: Int = 0,
    downloadedEpisode: Int = 0,
    downloadedEpisodes: List<DownloadItem> = emptyList(),
    initialSeekMs: Long = 0L,
    isInWatchlist: Boolean = false,
    onBackClick: () -> Unit,
    onToggleWatchlist: ((String) -> Unit)? = null,
    onActorClick: ((com.example.data.model.CastActor) -> Unit)? = null,
    onOpenDownloadPicker: ((MovieItem, List<SeasonInfo>, List<Int>, Int, DubLanguage?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = remember { com.example.util.DeviceUtils.isAndroidTv(context) }
    var activeMovie by remember(movie) { mutableStateOf(movie) }
    var isFullscreen by remember { mutableStateOf(false) }
    val clay = ClayTheme.colors
    var downloadTriggerCount by remember { mutableIntStateOf(0) }
    val detailScrollState = rememberScrollState()

    val activity = remember {
        var ctx = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) return@remember ctx
            ctx = ctx.baseContext
        }
        null
    }

    // Ensure portrait orientation & mini-player visibility are restored when leaving detail screen or exiting fullscreen
    val musicPlayerManager = remember { MusicPlayerManager.getInstance(context) }
    DisposableEffect(Unit) {
        onDispose {
            musicPlayerManager.setMiniPlayerSuppressed(false)
            if (!isTv) {
                activity?.runOnUiThread {
                    try {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } catch (_: Exception) {}
                    com.example.ui.theme.showSystemUI(activity)
                }
            }
        }
    }

    LaunchedEffect(isFullscreen, isTv) {
        musicPlayerManager.setMiniPlayerSuppressed(isFullscreen)
        if (!isTv && !isFullscreen) {
            activity?.runOnUiThread {
                try {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } catch (_: Exception) {}
                com.example.ui.theme.showSystemUI(activity)
            }
        }
    }

    // Intercept back key: if fullscreen exit fullscreen back to detail screen, else exit detail screen to caller
    BackHandler(enabled = true) {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onBackClick()
        }
    }
    val coroutineScope = rememberCoroutineScope()

    // Quality state managed inside player
    var selectedQuality by remember { mutableStateOf("1080p") }

    // Currently playing or selected dub language
    var currentSelectedDub by remember(movie.id) { mutableStateOf<DubLanguage?>(null) }

    // Dynamic detail fetch state from MovieBox API
    var detailedInfo by remember(activeMovie.id, activeMovie.detailPath) { mutableStateOf<SubjectDetailResult?>(null) }
    var detailLoadCompleted by remember(activeMovie.id, activeMovie.detailPath) { mutableStateOf(false) }
    var streamFetchResult by remember(movie.id, activeMovie.id) { mutableStateOf<StreamPlayResult?>(null) }

    var activeInitialSeekMs by remember(movie.id) { mutableStateOf(initialSeekMs) }
    var hasAppliedInitialSeason by remember(movie.id, downloadedSeason) { mutableStateOf(false) }
    var hasAppliedInitialEpisode by remember(movie.id, downloadedEpisode) { mutableStateOf(false) }

    fun switchDubLanguage(dub: DubLanguage) {
        currentSelectedDub = dub
        streamFetchResult = null
        detailLoadCompleted = false
        val targetSubjId = dub.subjectId.ifBlank {
            if (dub.original) movie.id else ""
        }
        val targetPath = dub.detailPath
        coroutineScope.launch {
            try {
                val newDetail = if (activeMovie.source.equals("lookr", ignoreCase = true)) {
                    com.example.data.api.LookrApiClient.fetchSubjectDetail(
                        detailPath = targetPath,
                        subjectId = targetSubjId
                    )
                } else {
                    MovieBoxApiClient.fetchSubjectDetail(
                        context = context,
                        detailPath = targetPath,
                        fallbackSubjectId = targetSubjId
                    )
                }
                if (newDetail != null) {
                    detailedInfo = newDetail
                    activeMovie = activeMovie.copy(
                        id = newDetail.subjectId.ifBlank { activeMovie.id },
                        title = newDetail.title.ifBlank { activeMovie.title },
                        description = newDetail.description.ifBlank { activeMovie.description },
                        coverUrl = newDetail.coverUrl.ifBlank { activeMovie.coverUrl },
                        backdropUrl = newDetail.backdropUrl.ifBlank { activeMovie.backdropUrl },
                        rating = newDetail.rating.ifBlank { activeMovie.rating },
                        ratingCount = if (newDetail.ratingCount > 0) newDetail.ratingCount else activeMovie.ratingCount,
                        releaseDate = newDetail.releaseDate.ifBlank { activeMovie.releaseDate },
                        releaseYear = newDetail.releaseYear.ifBlank { activeMovie.releaseYear },
                        genre = newDetail.genre.ifBlank { activeMovie.genre },
                        country = newDetail.country.ifBlank { activeMovie.country },
                        duration = newDetail.durationFormatted.ifBlank { activeMovie.duration },
                        detailPath = newDetail.detailPath.ifBlank { activeMovie.detailPath },
                        corner = newDetail.corner.ifBlank { activeMovie.corner },
                        dubs = if (newDetail.dubs.isNotEmpty()) newDetail.dubs else activeMovie.dubs
                    )
                }
            } finally {
                detailLoadCompleted = true
            }
        }
    }

    LaunchedEffect(activeMovie.detailPath, activeMovie.id, isDownloaded) {
        if (!isDownloaded && (activeMovie.detailPath.isNotBlank() || activeMovie.id.isNotBlank())) {
            try {
                val res = if (activeMovie.source.equals("lookr", ignoreCase = true)) {
                    com.example.data.api.LookrApiClient.fetchSubjectDetail(
                        detailPath = activeMovie.detailPath,
                        subjectId = activeMovie.id
                    )
                } else {
                    MovieBoxApiClient.fetchSubjectDetail(
                        context = context,
                        detailPath = activeMovie.detailPath,
                        fallbackSubjectId = activeMovie.id
                    )
                }
                if (res != null) {
                    detailedInfo = res
                }
            } finally {
                detailLoadCompleted = true
            }
        } else {
            detailLoadCompleted = true
        }
    }

    // Determine if content is shorts: Strictly ONLY if launched from the Shorts page or Home 1st row!
    val isShortsContent = remember(isFromShortsPage) {
        isFromShortsPage
    }

    val shortsPlaylist = remember(playlist, activeMovie) {
        if (playlist.isNotEmpty()) playlist else listOf(activeMovie)
    }

    // Compute Subject Type Info for icons and behavior
    val currentSubjectTypeInfo = remember(activeMovie, detailedInfo) {
        val typeCode = detailedInfo?.subjectType?.takeIf { it > 0 } ?: activeMovie.subjectType
        SubjectTypeInfo.from(
            code = typeCode,
            isSeriesFallback = detailedInfo?.isSeries ?: activeMovie.isSeries,
            isShortsFallback = activeMovie.isShortsContent,
            genreOrTag = (detailedInfo?.genre ?: activeMovie.genre).ifBlank { detailedInfo?.corner ?: activeMovie.corner }
        )
    }

    // Determine if content is a series or a movie
    val isSeries = remember(activeMovie, detailedInfo, currentSubjectTypeInfo) {
        if (!currentSubjectTypeInfo.hasEpisodesAndSeasons) {
            false // subjectType 6 (Music Video Song { no episode and season }) or Movie
        } else if (detailedInfo != null) {
            detailedInfo!!.isSeries
        } else {
            val genre = activeMovie.genre
            val corner = activeMovie.corner
            val title = activeMovie.title
            when {
                activeMovie.isSeries -> true
                activeMovie.subjectType == 7 -> true
                activeMovie.totalEpisodes > 1 -> true
                Regex("""\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b""").containsMatchIn(corner) -> true
                corner.contains("Season", ignoreCase = true) || corner.contains("Series", ignoreCase = true) -> true
                title.contains("Season ", ignoreCase = true) || title.contains("Episode ", ignoreCase = true) -> true
                genre.contains("TV Series", ignoreCase = true) ||
                    genre.contains("TV Show", ignoreCase = true) ||
                    genre.contains("Drama Series", ignoreCase = true) ||
                    genre.contains("Anime Series", ignoreCase = true) ||
                    genre.equals("Series", ignoreCase = true) -> true
                genre.contains("Movie", ignoreCase = true) -> false
                activeMovie.duration.isNotBlank() && (activeMovie.duration.contains("h") || activeMovie.duration.contains("m")) -> false
                else -> false
            }
        }
    }

    // Season list
    val availableSeasons: List<Int> = remember(detailedInfo, isSeries, isDownloaded, downloadedEpisodes) {
        if (isDownloaded && downloadedEpisodes.isNotEmpty()) {
            if (!isSeries && downloadedEpisodes.size <= 1 && (downloadedEpisodes.firstOrNull()?.seasonNumber ?: 0) <= 0) {
                listOf(0)
            } else {
                downloadedEpisodes.map { it.seasonNumber.coerceAtLeast(1) }.distinct().sorted().ifEmpty { listOf(1) }
            }
        } else if (!isSeries) {
            listOf(0)
        } else if (detailedInfo != null && detailedInfo!!.seasons.isNotEmpty()) {
            val sList = detailedInfo!!.seasons.map { it.seasonNumber }.filter { it > 0 }.distinct().sorted()
            if (sList.isNotEmpty()) sList else listOf(1)
        } else {
            listOf(1)
        }
    }

    var selectedSeason by remember(movie.id, downloadedSeason, availableSeasons) {
        mutableIntStateOf(
            if (downloadedSeason > 0) downloadedSeason
            else if (isSeries) (availableSeasons.firstOrNull() ?: 1) else 0
        )
    }
    var showSeasonDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(availableSeasons, isSeries, downloadedSeason) {
        if (isSeries) {
            if (downloadedSeason > 0 && !hasAppliedInitialSeason) {
                selectedSeason = downloadedSeason
                hasAppliedInitialSeason = true
            } else if (selectedSeason <= 0) {
                selectedSeason = if (downloadedSeason > 0) downloadedSeason else (availableSeasons.firstOrNull() ?: 1)
            } else if (availableSeasons.isNotEmpty() && !availableSeasons.contains(selectedSeason) && hasAppliedInitialSeason) {
                selectedSeason = availableSeasons.first()
            }
        } else {
            selectedSeason = 0
        }
    }

    // Episode list
    val episodes = remember(selectedSeason, isSeries, detailedInfo, activeMovie, downloadedEpisode, isDownloaded, downloadedEpisodes) {
        if (isDownloaded && downloadedEpisodes.isNotEmpty()) {
            val forSeason = downloadedEpisodes.filter { it.seasonNumber.coerceAtLeast(1) == selectedSeason.coerceAtLeast(1) }
            val sourceEps = if (forSeason.isNotEmpty()) forSeason else downloadedEpisodes
            sourceEps.map { it.episodeNumber.coerceAtLeast(1) }
                .distinct()
                .sorted()
                .map { String.format("%02d", it) }
        } else if (!isSeries) {
            emptyList()
        } else {
            val seasonMatch = detailedInfo?.seasons?.find { it.seasonNumber == selectedSeason }
                ?: detailedInfo?.seasons?.firstOrNull { it.seasonNumber > 0 }
            val explicitEps = seasonMatch?.episodeNumbers?.filter { it > 0 }?.distinct()?.sorted().orEmpty()
            if (explicitEps.isNotEmpty()) {
                val merged = if (downloadedEpisode > 0 && !explicitEps.contains(downloadedEpisode)) {
                    (explicitEps + downloadedEpisode).sorted()
                } else {
                    explicitEps
                }
                merged.map { String.format("%02d", it) }
            } else {
                val cornerStr = detailedInfo?.corner?.ifBlank { null } ?: activeMovie.corner
                val cornerEp: Int? = Regex("""(\d+)\s*(?:EP|ep|Episodes|Ep)""").find(cornerStr)?.groupValues?.get(1)?.toIntOrNull()
                val totalEp: Int? = detailedInfo?.totalEpisodes?.takeIf { it > 1 } ?: activeMovie.totalEpisodes.takeIf { it > 1 }
                val candidateMax: Int = seasonMatch?.maxEp?.takeIf { it > 0 } ?: 0

                val effectiveMaxEp: Int = when {
                    candidateMax > 1 -> candidateMax
                    cornerEp != null && cornerEp > 1 -> cornerEp
                    totalEp != null && totalEp > 1 -> totalEp
                    candidateMax == 1 -> 1
                    else -> 0
                }
                val finalMaxEp = maxOf(effectiveMaxEp, downloadedEpisode)
                if (finalMaxEp > 0) {
                    (1..finalMaxEp).map { String.format("%02d", it) }
                } else {
                    emptyList()
                }
            }
        }
    }
    var selectedEpisode by remember(movie.id, downloadedEpisode) {
        mutableStateOf(
            if (downloadedEpisode > 0) String.format("%02d", downloadedEpisode)
            else if (isSeries) episodes.firstOrNull() ?: "01" else "00"
        )
    }

    var showAllEpisodesSheet by remember { mutableStateOf(false) }
    val chunkSize = 50
    val episodeChunks = remember(episodes) { episodes.chunked(chunkSize) }
    val hasMultipleChunks = episodeChunks.size > 1
    var selectedChunkIndex by remember(episodes) { mutableIntStateOf(0) }

    // Intercept back button when All Episodes container is open
    BackHandler(enabled = showAllEpisodesSheet) {
        showAllEpisodesSheet = false
    }

    val initialTargetSeason = remember(movie.id, downloadedSeason) {
        if (downloadedSeason > 0) downloadedSeason else if (isSeries) 1 else 0
    }
    val initialTargetEpisode = remember(movie.id, downloadedEpisode) {
        if (downloadedEpisode > 0) downloadedEpisode else if (isSeries) 1 else 0
    }

    LaunchedEffect(selectedSeason, selectedEpisode) {
        val currentEpNum = selectedEpisode.toIntOrNull() ?: 0
        if (selectedSeason != initialTargetSeason || currentEpNum != initialTargetEpisode) {
            activeInitialSeekMs = 0L
        }
    }

    LaunchedEffect(episodes, isSeries, downloadedEpisode) {
        if (isSeries) {
            if (downloadedEpisode > 0 && !hasAppliedInitialEpisode) {
                selectedEpisode = String.format("%02d", downloadedEpisode)
                hasAppliedInitialEpisode = true
            } else if (selectedEpisode == "00" || selectedEpisode.isBlank()) {
                selectedEpisode = if (downloadedEpisode > 0) String.format("%02d", downloadedEpisode) else episodes.firstOrNull() ?: "01"
            } else if (episodes.isNotEmpty() && !episodes.contains(selectedEpisode)) {
                selectedEpisode = episodes.first()
            }
        } else {
            selectedEpisode = "00"
        }
    }

    // Effective MovieItem combining initial item + detailed metadata
    val effectiveMovie = remember(activeMovie, detailedInfo) {
        if (detailedInfo != null) {
            activeMovie.copy(
                id = detailedInfo!!.subjectId.ifBlank { activeMovie.id },
                title = detailedInfo!!.title.ifBlank { activeMovie.title },
                description = detailedInfo!!.description.ifBlank { activeMovie.description },
                coverUrl = detailedInfo!!.coverUrl.ifBlank { activeMovie.coverUrl },
                backdropUrl = detailedInfo!!.backdropUrl.ifBlank { activeMovie.backdropUrl },
                rating = detailedInfo!!.rating.ifBlank { activeMovie.rating },
                ratingCount = if (detailedInfo!!.ratingCount > 0) detailedInfo!!.ratingCount else activeMovie.ratingCount,
                releaseDate = detailedInfo!!.releaseDate.ifBlank { activeMovie.releaseDate },
                releaseYear = detailedInfo!!.releaseYear.ifBlank { activeMovie.releaseYear },
                genre = detailedInfo!!.genre.ifBlank { activeMovie.genre },
                country = detailedInfo!!.country.ifBlank { activeMovie.country },
                duration = detailedInfo!!.durationFormatted.ifBlank { activeMovie.duration },
                detailPath = detailedInfo!!.detailPath.ifBlank { activeMovie.detailPath },
                corner = detailedInfo!!.corner.ifBlank { activeMovie.corner },
                dubs = if (detailedInfo!!.dubs.isNotEmpty()) detailedInfo!!.dubs else activeMovie.dubs
            )
        } else {
            activeMovie
        }
    }

    // Derived metadata fields (no fake fallback values)
    val displayTitle = detailedInfo?.title?.ifBlank { activeMovie.title } ?: activeMovie.title
    val displayDescription = detailedInfo?.description?.ifBlank { activeMovie.description } ?: activeMovie.description
    val displayRating = detailedInfo?.rating?.ifBlank { activeMovie.rating } ?: activeMovie.rating
    val displayYear = detailedInfo?.releaseYear?.ifBlank {
        activeMovie.releaseYear.ifBlank { activeMovie.releaseDate.take(4) }
    } ?: activeMovie.releaseYear.ifBlank { activeMovie.releaseDate.take(4) }
    val displayCountry = detailedInfo?.country?.ifBlank { activeMovie.country } ?: activeMovie.country

    var miniPlayerPosMs by remember(movie.id, selectedSeason, selectedEpisode) { mutableLongStateOf(0L) }
    var miniPlayerDurMs by remember(movie.id, selectedSeason, selectedEpisode) { mutableLongStateOf(0L) }
    var miniPlayerSeekTrigger by remember { mutableStateOf<Pair<Int, Long>?>(null) }

    // Main View
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else clay.canvas)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isFullscreen) Modifier.statusBarsPadding() else Modifier)
        ) {
            val playerHeight = maxWidth * 9f / 16f

            val streamHasPlayable = remember(streamFetchResult) {
                streamFetchResult?.let { it.hasResource || it.streams.isNotEmpty() }
            }
            val detailHasResource = detailedInfo?.hasResource
            val isStreamUnavailable = remember(
                isDownloaded,
                streamHasPlayable,
                detailHasResource,
                detailLoadCompleted,
                effectiveMovie.isComingSoon
            ) {
                !isDownloaded && when {
                    streamHasPlayable == true -> false
                    streamHasPlayable == false -> true
                    detailHasResource == true -> false
                    detailHasResource == false -> true
                    detailLoadCompleted && effectiveMovie.isComingSoon -> true
                    else -> false
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("movie_detail_page_screen")
            ) {
            val isLastEpisodeOfLastSeason = remember(isSeries, selectedSeason, selectedEpisode, episodes, availableSeasons) {
                if (!isSeries) true
                else if (episodes.isEmpty()) false
                else {
                    val currentEpNum = selectedEpisode.toIntOrNull() ?: 1
                    val currentIndex = episodes.indexOfFirst { (it.toIntOrNull() ?: 0) == currentEpNum }
                    val isLastEpInSeason = if (currentIndex != -1) {
                        currentIndex + 1 >= episodes.size
                    } else {
                        val maxEpInList = episodes.mapNotNull { it.toIntOrNull() }.maxOrNull() ?: 1
                        currentEpNum >= maxEpInList
                    }
                    val currentSeasonIndex = availableSeasons.indexOf(selectedSeason)
                    val isLastSeason = if (currentSeasonIndex != -1) {
                        currentSeasonIndex + 1 >= availableSeasons.size
                    } else {
                        val maxSeason = availableSeasons.maxOrNull() ?: selectedSeason
                        selectedSeason >= maxSeason
                    }
                    isLastEpInSeason && isLastSeason
                }
            }

            val hasPrevEpisode = remember(isSeries, selectedSeason, selectedEpisode, episodes, availableSeasons) {
                if (!isSeries) false
                else {
                    val epNum = selectedEpisode.toIntOrNull() ?: 0
                    val epIdx = episodes.indexOfFirst { (it.toIntOrNull() ?: 0) == epNum }
                    val sIdx = availableSeasons.indexOf(selectedSeason)
                    epIdx > 0 || sIdx > 0
                }
            }

            val playNextEpisode = remember(isSeries, episodes, selectedEpisode, availableSeasons, selectedSeason, detailedInfo) {
                {
                    if (isSeries) {
                        hasAppliedInitialSeason = true
                        hasAppliedInitialEpisode = true
                        activeInitialSeekMs = 0L
                        val currentEpNum = selectedEpisode.toIntOrNull() ?: 0
                        val currentIndex = episodes.indexOfFirst { (it.toIntOrNull() ?: 0) == currentEpNum }
                        if (currentIndex != -1 && currentIndex + 1 < episodes.size) {
                            selectedEpisode = episodes[currentIndex + 1]
                        } else {
                            val nextFromList = episodes.firstOrNull { (it.toIntOrNull() ?: 0) > currentEpNum }
                            if (nextFromList != null) {
                                selectedEpisode = nextFromList
                            } else {
                                val currentSeasonIndex = availableSeasons.indexOf(selectedSeason)
                                val nextSeason = if (currentSeasonIndex != -1 && currentSeasonIndex + 1 < availableSeasons.size) {
                                    availableSeasons[currentSeasonIndex + 1]
                                } else {
                                    availableSeasons.firstOrNull { it > selectedSeason }
                                }
                                if (nextSeason != null) {
                                    selectedSeason = nextSeason
                                    val nextFirst = detailedInfo?.seasons?.find { it.seasonNumber == nextSeason }?.startEp?.takeIf { it > 0 } ?: 1
                                    selectedEpisode = String.format("%02d", nextFirst)
                                }
                            }
                        }
                    }
                }
            }

            val playPrevEpisode = remember(isSeries, episodes, selectedEpisode, availableSeasons, selectedSeason, detailedInfo) {
                {
                    if (isSeries) {
                        hasAppliedInitialSeason = true
                        hasAppliedInitialEpisode = true
                        activeInitialSeekMs = 0L
                        val currentEpNum = selectedEpisode.toIntOrNull() ?: 0
                        val currentIndex = episodes.indexOfFirst { (it.toIntOrNull() ?: 0) == currentEpNum }
                        if (currentIndex > 0) {
                            selectedEpisode = episodes[currentIndex - 1]
                        } else {
                            val currentSeasonIndex = availableSeasons.indexOf(selectedSeason)
                            if (currentSeasonIndex > 0) {
                                val prevSeason = availableSeasons[currentSeasonIndex - 1]
                                selectedSeason = prevSeason
                                val prevLast = detailedInfo?.seasons?.find { it.seasonNumber == prevSeason }?.endEp?.takeIf { it > 0 } ?: 1
                                selectedEpisode = String.format("%02d", prevLast)
                            }
                        }
                    }
                }
            }

            val activeDownloadedEp = remember(isDownloaded, downloadedEpisodes, selectedSeason, selectedEpisode) {
                if (!isDownloaded || downloadedEpisodes.isEmpty()) null
                else {
                    val epNum = selectedEpisode.toIntOrNull() ?: 1
                    downloadedEpisodes.firstOrNull {
                        it.seasonNumber.coerceAtLeast(1) == selectedSeason.coerceAtLeast(1) &&
                            it.episodeNumber.coerceAtLeast(1) == epNum
                    } ?: downloadedEpisodes.firstOrNull()
                }
            }
            val effectiveMovieForPlayer = remember(effectiveMovie, activeDownloadedEp) {
                val localPath = activeDownloadedEp?.localFilePath.orEmpty()
                if (localPath.isNotBlank()) effectiveMovie.copy(directUrl = localPath) else effectiveMovie
            }

            LaunchedEffect(isStreamUnavailable) {
                if (isStreamUnavailable && isFullscreen) {
                    isFullscreen = false
                }
            }

            if (isStreamUnavailable) {
                ComingSoonDetailBanner(
                    imageUrl = effectiveMovie.backdropUrl.ifBlank { effectiveMovie.coverUrl },
                    title = displayTitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            } else {
                DetailVideoPlayer(
                    movie = effectiveMovieForPlayer,
                    onBackClick = onBackClick,
                    isSeries = isSeries,
                    selectedSeason = if (isSeries) selectedSeason else 0,
                    selectedEpisode = if (isSeries) (selectedEpisode.toIntOrNull() ?: 1) else 0,
                    selectedQuality = selectedQuality,
                    dubs = detailedInfo?.dubs?.takeIf { it.isNotEmpty() } ?: effectiveMovie.dubs,
                    selectedDub = currentSelectedDub,
                    onDubSelected = { dub -> currentSelectedDub = dub },
                    onDubsListUpdated = { newDubs ->
                        if (detailedInfo != null) {
                            detailedInfo = detailedInfo?.copy(dubs = newDubs)
                        }
                    },
                    onQualitySelected = { q -> selectedQuality = q },
                    isFullscreen = isFullscreen,
                    onFullscreenChanged = { fs -> isFullscreen = fs },
                    isFromShortsPage = isShortsContent,
                    isDownloaded = isDownloaded,
                    isLastEpisodeOfLastSeason = isLastEpisodeOfLastSeason,
                    onPlayNext = playNextEpisode,
                    hasPrevEpisode = hasPrevEpisode,
                    onPlayPrev = playPrevEpisode,
                    externalOpenDownloadTrigger = downloadTriggerCount,
                    externalOpenEpisodesClick = if (isSeries && (!isDownloaded || episodes.size > 1)) ({
                        val currentIdx = episodes.indexOf(selectedEpisode).coerceAtLeast(0)
                        selectedChunkIndex = (currentIdx / chunkSize).coerceIn(0, (episodeChunks.size - 1).coerceAtLeast(0))
                        showAllEpisodesSheet = true
                    }) else null,
                    onOpenDownloadPicker = onOpenDownloadPicker,
                    onPlaybackEnded = playNextEpisode,
                    availableSeasons = availableSeasons,
                    seasonsInfo = detailedInfo?.seasons ?: emptyList(),
                    initialSeekMs = activeInitialSeekMs,
                    onProgressUpdate = { pos, dur ->
                        miniPlayerPosMs = pos
                        miniPlayerDurMs = dur
                    },
                    onStreamResultFetched = { result ->
                        streamFetchResult = result
                    },
                    externalSeekTrigger = miniPlayerSeekTrigger,
                    onSeasonEpisodeSelected = { se, ep ->
                        hasAppliedInitialSeason = true
                        hasAppliedInitialEpisode = true
                        activeInitialSeekMs = 0L
                        streamFetchResult = null
                        selectedSeason = se
                        selectedEpisode = String.format("%02d", ep)
                    },
                    onSubjectDetailUpdated = { newDetail ->
                        detailedInfo = newDetail
                        activeMovie = activeMovie.copy(
                            id = newDetail.subjectId.ifBlank { activeMovie.id },
                            title = newDetail.title.ifBlank { activeMovie.title },
                            description = newDetail.description.ifBlank { activeMovie.description },
                            coverUrl = newDetail.coverUrl.ifBlank { activeMovie.coverUrl },
                            backdropUrl = newDetail.backdropUrl.ifBlank { activeMovie.backdropUrl },
                            rating = newDetail.rating.ifBlank { activeMovie.rating },
                            ratingCount = if (newDetail.ratingCount > 0) newDetail.ratingCount else activeMovie.ratingCount,
                            releaseDate = newDetail.releaseDate.ifBlank { activeMovie.releaseDate },
                            releaseYear = newDetail.releaseYear.ifBlank { activeMovie.releaseYear },
                            genre = newDetail.genre.ifBlank { activeMovie.genre },
                            country = newDetail.country.ifBlank { activeMovie.country },
                            duration = newDetail.durationFormatted.ifBlank { activeMovie.duration },
                            detailPath = newDetail.detailPath.ifBlank { activeMovie.detailPath },
                            corner = newDetail.corner.ifBlank { activeMovie.corner },
                            dubs = if (newDetail.dubs.isNotEmpty()) newDetail.dubs else activeMovie.dubs
                        )
                    },
                    modifier = if (isFullscreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                )
            }

            // 2. DETAIL SECTION (BELOW PLAYER) - Matches Flutter's _buildPortraitDetailScaffold
            if (!isFullscreen) {
                val posterUrl = effectiveMovie.coverUrl.ifBlank { effectiveMovie.backdropUrl }
                val genreTags = remember(effectiveMovie.genre, detailedInfo?.genre) {
                    (detailedInfo?.genre?.ifBlank { null } ?: effectiveMovie.genre)
                        .split(Regex("[,/|•]+"))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                }
                val metaParts = remember(displayRating, displayYear, effectiveMovie.duration, displayCountry, isSeries, selectedSeason, selectedEpisode) {
                    buildList {
                        if (displayRating.isNotBlank() && displayRating != "0") add("★ $displayRating")
                        if (displayYear.isNotBlank()) add(displayYear)
                        if (effectiveMovie.duration.isNotBlank()) add(effectiveMovie.duration)
                        if (displayCountry.isNotBlank()) add(displayCountry)
                        if (isSeries) add("S$selectedSeason • Ep ${selectedEpisode.toIntOrNull() ?: selectedEpisode}")
                    }
                }
                val isStoryTv = effectiveMovie.isStoryTvServer || effectiveMovie.source.equals("storytv", ignoreCase = true) || effectiveMovie.isKukuTvServer || effectiveMovie.source.equals("kukutv", ignoreCase = true)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(detailScrollState)
                        .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp)
                ) {
                    // Top Row: Left Poster + Right Title, Meta, Pastel Genre Pills, Episodes & Download Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        var posterLoaded by remember(posterUrl) { mutableStateOf(false) }
                        var posterFailed by remember(posterUrl) { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .width(102.dp)
                                .height(148.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (!posterLoaded || posterUrl.isBlank() || posterFailed) Modifier.background(clay.surfaceElevated)
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (posterUrl.isNotBlank() && !posterFailed) {
                                AsyncImage(
                                    model = posterUrl,
                                    contentDescription = displayTitle,
                                    placeholder = if (!posterLoaded) ColorPainter(clay.canvasDeep) else null,
                                    onSuccess = { posterLoaded = true },
                                    onError = { posterFailed = true },
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MovieCreation,
                                    contentDescription = null,
                                    tint = clay.textMuted,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                color = clay.textPrimary,
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 21.sp,
                                modifier = Modifier.testTag("detail_title_text")
                            )

                            if (metaParts.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = metaParts.joinToString(" • "),
                                    color = clay.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (genreTags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val pastelPalette = listOf(
                                    ClayPalette.PastelPink,
                                    ClayPalette.PastelBlue,
                                    ClayPalette.PastelYellow,
                                    ClayPalette.PastelMint
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    genreTags.forEachIndexed { idx, tag ->
                                        val pillColor = pastelPalette[idx % pastelPalette.size]
                                        Box(
                                            modifier = Modifier
                                                .clayPastelPill(
                                                    clay = clay,
                                                    pastelColor = pillColor,
                                                    radius = 6.dp,
                                                    depth = 0.65f
                                                )
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = tag,
                                                color = if (clay.isDark) Color.White else ClayPalette.PlayerPlum,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }

                            if (!isDownloaded || (isSeries && episodes.size > 1)) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isSeries && (!isDownloaded || episodes.size > 1)) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 40.dp)
                                                .clayPastelPill(
                                                    clay = clay,
                                                    pastelColor = clay.surfaceElevated,
                                                    radius = 8.dp,
                                                    depth = 0.7f
                                                )
                                                .clickable {
                                                    val currentIdx = episodes.indexOf(selectedEpisode).coerceAtLeast(0)
                                                    selectedChunkIndex = (currentIdx / chunkSize).coerceIn(0, (episodeChunks.size - 1).coerceAtLeast(0))
                                                    showAllEpisodesSheet = true
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                                .testTag("detail_episodes_button"),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                                contentDescription = null,
                                                tint = clay.textPrimary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Episodes",
                                                color = clay.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (!isDownloaded && !isStoryTv) {
                                        val dlFg = if (clay.isDark) Color.White else ClayPalette.PlayerPlum
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 40.dp)
                                                .clayPastelPill(
                                                    clay = clay,
                                                    pastelColor = ClayPalette.CoralPink,
                                                    radius = 8.dp,
                                                    depth = 0.7f
                                                )
                                                .clickable {
                                                    if (!isTv && onOpenDownloadPicker != null) {
                                                        val epNums = episodes.mapNotNull { it.toIntOrNull() }
                                                        val pickerSeasons = if (!isSeries) {
                                                            emptyList()
                                                        } else {
                                                            availableSeasons.map { sNum ->
                                                                detailedInfo?.seasons?.find { it.seasonNumber == sNum }
                                                                    ?: SeasonInfo(
                                                                        seasonNumber = sNum,
                                                                        maxEp = epNums.maxOrNull() ?: episodes.size,
                                                                        episodeNumbers = if (sNum == selectedSeason) epNums else emptyList()
                                                                    )
                                                            }
                                                        }
                                                        onOpenDownloadPicker(
                                                            effectiveMovie,
                                                            pickerSeasons,
                                                            epNums,
                                                            selectedSeason,
                                                            currentSelectedDub
                                                        )
                                                    } else {
                                                        downloadTriggerCount++
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                                .testTag("detail_download_button"),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = null,
                                                tint = dlFg,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Download",
                                                color = dlFg,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (!isSeries && !isDownloaded && !isStoryTv) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Audio / Dub Languages
                    val availableDubs = remember(detailedInfo?.dubs, effectiveMovie.dubs) {
                        val raw = detailedInfo?.dubs?.takeIf { it.isNotEmpty() } ?: effectiveMovie.dubs
                        raw.filter { it.lanName.isNotBlank() || it.lanCode.isNotBlank() }
                    }

                    if (availableDubs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "Languages",
                            color = clay.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val selectedDubIndex = remember(
                            availableDubs,
                            currentSelectedDub,
                            effectiveMovie.detailPath,
                            effectiveMovie.id,
                            movie.detailPath
                        ) {
                            val resolvedIdx = if (currentSelectedDub != null) {
                                availableDubs.indexOfFirst { dub ->
                                    (dub.subjectId.isNotBlank() && dub.subjectId == currentSelectedDub?.subjectId) ||
                                        (dub.detailPath.isNotBlank() && dub.detailPath == currentSelectedDub?.detailPath) ||
                                        (dub.lanCode.isNotBlank() && dub.lanCode.equals(currentSelectedDub?.lanCode, ignoreCase = true) && dub.original == currentSelectedDub?.original) ||
                                        (dub.lanName.isNotBlank() && dub.lanName.equals(currentSelectedDub?.lanName, ignoreCase = true))
                                }
                            } else {
                                val byPath = availableDubs.indexOfFirst { it.detailPath.isNotBlank() && it.detailPath == effectiveMovie.detailPath }
                                if (byPath >= 0) byPath
                                else {
                                    val byId = availableDubs.indexOfFirst { it.subjectId.isNotBlank() && it.subjectId == effectiveMovie.id }
                                    if (byId >= 0) byId
                                    else availableDubs.indexOfFirst { it.original }
                                }
                            }
                            if (resolvedIdx >= 0) resolvedIdx else 0
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            availableDubs.forEachIndexed { idx, dub ->
                                val isCurrentDub = idx == selectedDubIndex
                                ClayPillChip(
                                    label = dub.lanName.ifBlank { dub.lanCode.uppercase() },
                                    selected = isCurrentDub,
                                    accentColor = ClayPalette.CoralPinkDark,
                                    borderRadius = 8.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    onClick = {
                                        if (!isCurrentDub) {
                                            currentSelectedDub = dub
                                            switchDubLanguage(dub)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Overview / Synopsis Clay Container
                    if (displayDescription.isNotBlank()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        ClayContainer(
                            radius = 16.dp,
                            depth = 0.7f,
                            color = clay.surfaceElevated,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "Overview",
                                    color = clay.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = displayDescription,
                                    color = clay.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }

                    // Coming Soon Resource Request Card (ONLY when stream is actually unavailable)
                    if (isStreamUnavailable) {
                        Spacer(modifier = Modifier.height(18.dp))
                        ComingSoonResourceCard(
                            subjectId = effectiveMovie.id.ifBlank { detailedInfo?.subjectId.orEmpty() },
                            bookedCount = maxOf(
                                detailedInfo?.bookedCount ?: 0L,
                                effectiveMovie.bookedCount
                            ),
                            appointmentDate = detailedInfo?.appointmentDate
                                ?.ifBlank { effectiveMovie.appointmentDate }
                                ?: effectiveMovie.appointmentDate
                        )
                    }

                    // Cast Grid (4 cols mobile / 6 cols tablet, matching Flutter)
                    val castList = detailedInfo?.cast.orEmpty()
                    if (!isDownloaded && castList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "Cast",
                            color = clay.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val cols = if (maxWidth >= 600.dp) 6 else 4
                            val rows = remember(castList, cols) { castList.chunked(cols) }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEach { rowActors ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowActors.forEach { actor ->
                                            val canOpenStar = actor.staffId.isNotBlank() && onActorClick != null
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .then(
                                                        if (canOpenStar) {
                                                            Modifier
                                                                .clickable { onActorClick?.invoke(actor) }
                                                                .testTag("cast_actor_${actor.staffId}")
                                                        } else {
                                                            Modifier
                                                        }
                                                    ),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                var actorLoaded by remember(actor.avatarUrl) { mutableStateOf(false) }
                                                var actorPhotoFailed by remember(actor.avatarUrl) { mutableStateOf(false) }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(0.76f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .then(
                                                            if (!actorLoaded || actor.avatarUrl.isBlank() || actorPhotoFailed) Modifier.background(clay.surfaceElevated)
                                                            else Modifier
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (actor.avatarUrl.isNotBlank() && !actorPhotoFailed) {
                                                        AsyncImage(
                                                            model = actor.avatarUrl,
                                                            contentDescription = actor.name,
                                                            placeholder = if (!actorLoaded) ColorPainter(clay.canvasDeep) else null,
                                                            onSuccess = { actorLoaded = true },
                                                            onError = { actorPhotoFailed = true },
                                                            contentScale = ContentScale.FillBounds,
                                                            alignment = Alignment.TopCenter,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Person,
                                                            contentDescription = null,
                                                            tint = clay.textMuted,
                                                            modifier = Modifier.size(26.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = actor.name,
                                                    color = clay.textPrimary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    lineHeight = 12.sp,
                                                    textAlign = TextAlign.Center,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.height(28.dp)
                                                )
                                            }
                                        }
                                        val rem = cols - rowActors.size
                                        repeat(rem) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.navigationBarsPadding().height(14.dp))
                }
            }
        }

            // Thin seam seekbar straddling bottom edge of 16:9 mini-player (hidden when no stream is available)
            if (!isFullscreen && !isStreamUnavailable) {
                ClayThinSeekBar(
                    positionMs = miniPlayerPosMs,
                    durationMs = miniPlayerDurMs,
                    compact = true,
                    onSeek = { target ->
                        val nextId = (miniPlayerSeekTrigger?.first ?: 0) + 1
                        miniPlayerSeekTrigger = nextId to target
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = playerHeight - 7.dp)
                )
            }
        }

        // All Episodes Floating Lavender Sheet (matching Flutter ClayEpisodesPickerContent)
        AnimatedVisibility(
            visible = showAllEpisodesSheet,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showAllEpisodesSheet = false }
            )
        }

        AnimatedVisibility(
            visible = showAllEpisodesSheet,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(200)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
            ) + fadeOut(animationSpec = tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
            val handleColor = if (clay.isDark) clay.textMuted.copy(alpha = 0.45f) else Color(0xFFB7AEDF)
            val episodeNumbers = remember(episodes) {
                episodes.mapNotNull { it.toIntOrNull() }
            }
            val pickerSeasons = remember(availableSeasons, detailedInfo, isSeries, episodeNumbers, selectedSeason) {
                if (!isSeries) emptyList()
                else availableSeasons.map { sNum ->
                    detailedInfo?.seasons?.find { it.seasonNumber == sNum }
                        ?: SeasonInfo(
                            seasonNumber = sNum,
                            maxEp = episodeNumbers.maxOrNull() ?: episodeNumbers.size,
                            episodeNumbers = if (sNum == selectedSeason) episodeNumbers else emptyList()
                        )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                shape = RoundedCornerShape(10.dp),
                color = sheetBg,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .clickable(enabled = false) {}
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(handleColor)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ClayEpisodesPickerContent(
                        seasons = pickerSeasons,
                        selectedSeason = selectedSeason,
                        onSelectSeason = { sNum ->
                            if (selectedSeason != sNum) {
                                hasAppliedInitialSeason = true
                                hasAppliedInitialEpisode = true
                                activeInitialSeekMs = 0L
                                selectedSeason = sNum
                                val firstEp = pickerSeasons.find { it.seasonNumber == sNum }?.startEp?.takeIf { it > 0 } ?: 1
                                selectedEpisode = String.format("%02d", firstEp)
                            }
                        },
                        episodeNumbers = episodeNumbers,
                        selectedEpisode = selectedEpisode.toIntOrNull() ?: 1,
                        onSelectEpisode = { epNum ->
                            val formatted = String.format("%02d", epNum)
                            if (selectedEpisode != formatted) {
                                hasAppliedInitialEpisode = true
                                activeInitialSeekMs = 0L
                                selectedEpisode = formatted
                            }
                            showAllEpisodesSheet = false
                        },
                        crossAxisCount = 5,
                        pageSize = 25
                    )
                }
            }
        }
    }
}

@Composable
private fun ComingSoonDetailBanner(
    imageUrl: String,
    title: String,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    Box(
        modifier = modifier.background(Color(0xFF14171D))
    ) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MovieCreation,
                    contentDescription = title,
                    tint = clay.textMuted,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Gentle bottom edge blend into canvas (keeps banner artwork bright & clean)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to clay.canvas
                    )
                )
        )
    }
}

@Composable
private fun ComingSoonResourceCard(
    subjectId: String,
    bookedCount: Long,
    appointmentDate: String
) {
    val clay = ClayTheme.colors
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("coming_soon_requests", Context.MODE_PRIVATE)
    }
    val prefKey = remember(subjectId) { "requested_${subjectId.ifBlank { "default" }}" }
    var isRequested by remember(prefKey) {
        mutableStateOf(prefs.getBoolean(prefKey, false))
    }
    var showHelpTip by remember { mutableStateOf(false) }

    val cardBg = if (clay.isDark) Color(0xFF1A1C20) else clay.surfaceElevated
    val innerBoxBg = if (clay.isDark) Color(0xFF3A3D42) else clay.canvasDeep

    Column(modifier = Modifier.fillMaxWidth()) {
        // Header: Resource (?)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Text(
                text = "Resource",
                color = clay.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(interactionSource = null, indication = null) {
                        showHelpTip = !showHelpTip
                    }
                    .testTag("coming_soon_help_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = "About Resource",
                    tint = clay.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showHelpTip) {
            Text(
                text = "Tap Give Me It to get notified as soon as this title becomes available.",
                color = clay.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Main dark card container
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(cardBg)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Coming soon",
                color = if (clay.isDark) Color(0xFFE6E8EC) else clay.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            if (appointmentDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Release: $appointmentDate",
                    color = ClayPalette.BrandEmerald,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Inner status message box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(innerBoxBg)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "We got your request! We are on it. Once available, we'll notify you.",
                    color = if (clay.isDark) Color(0xFFBFC4CC) else clay.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // White "Give Me It" button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
                    .clickable(interactionSource = null, indication = null) {
                        val next = !isRequested
                        isRequested = next
                        prefs.edit().putBoolean(prefKey, next).apply()
                    }
                    .testTag("coming_soon_give_me_it_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isRequested) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = if (isRequested) Color(0xFF16A34A) else Color(0xFFFFB300),
                    modifier = Modifier.size(21.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRequested) "Requested" else "Give Me It",
                    color = Color(0xFF16181D),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

