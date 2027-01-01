package com.example.ui.music

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.api.JioSaavnApiClient
import com.example.data.model.ArtistDiscography
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.MovieItem
import com.example.data.model.SaavnAlbumItem
import com.example.data.model.SaavnArtistItem
import com.example.data.model.SaavnHomeData
import com.example.data.model.SaavnSongItem
import com.example.data.model.toSaavnMovieItem
import com.example.data.music.MusicDownloadManager
import com.example.data.music.MusicPlayerManager
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayGridSkeleton
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
import kotlinx.coroutines.launch

@androidx.compose.runtime.Immutable
private data class SaavnFeedSectionUi(
    val title: String,
    val mediaItems: List<MediaItem>
) {
    val movieItems: List<MovieItem> by lazy { mediaItems.map { it.toSaavnMovieItem() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioSaavnServerView(
    onOpenSearchWithQuery: ((String) -> Unit)? = null,
    onOpenCollection: ((MediaItem) -> Unit)? = null,
    onOpenViewMore: ((String, List<MovieItem>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val clay = ClayTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val playerManager = remember(appContext) { MusicPlayerManager.getInstance(appContext) }
    val downloadManager = remember(appContext) { MusicDownloadManager.getInstance(appContext) }

    var homeData by remember { mutableStateOf<SaavnHomeData?>(null) }
    var isLoadingFeed by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }

    var activeSearchQuery by remember { mutableStateOf<String?>(null) }

    // TV / standalone modal fallback state (used only when onOpenCollection == null)
    var selectedArtist by remember { mutableStateOf<SaavnArtistItem?>(null) }
    var artistDiscography by remember { mutableStateOf<ArtistDiscography?>(null) }
    var isArtistLoading by remember { mutableStateOf(false) }
    var selectedMediaItem by remember { mutableStateOf<MediaItem?>(null) }
    var tracklistSongs by remember { mutableStateOf<List<SaavnSongItem>>(emptyList()) }
    var isTracklistLoading by remember { mutableStateOf(false) }
    var selectedSongOptions by remember { mutableStateOf<SaavnSongItem?>(null) }

    fun loadHome(refresh: Boolean = false) {
        coroutineScope.launch {
            if (refresh) isRefreshing = true else isLoadingFeed = true
            homeData = JioSaavnApiClient.fetchHomeFeed(forceRefresh = refresh)
            isLoadingFeed = false
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        loadHome(refresh = false)
    }

    fun onSectionMediaItemClick(item: MediaItem, sectionItems: List<MediaItem>) {
        if (item.type == MediaType.SONG) {
            val sectionSongs = sectionItems
                .filter { it.type == MediaType.SONG }
                .map { it.toSaavnSongItem() }
            val clickedIdx = sectionSongs.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            val queue = if (sectionSongs.isNotEmpty()) sectionSongs else listOf(item.toSaavnSongItem())
            val startSong = queue.getOrNull(clickedIdx) ?: item.toSaavnSongItem()
            playerManager.playSong(startSong, queue)
            playerManager.openPlayer()
            return
        }

        if (onOpenCollection != null) {
            onOpenCollection(item)
            return
        }

        when (item.type) {
            MediaType.ALBUM, MediaType.PLAYLIST -> {
                selectedMediaItem = item
                isTracklistLoading = true
                coroutineScope.launch {
                    tracklistSongs = JioSaavnApiClient.resolveTracksForMediaItem(item)
                    isTracklistLoading = false
                }
            }
            MediaType.ARTIST -> {
                selectedMediaItem = null
                selectedArtist = SaavnArtistItem(id = item.id, name = item.title, image = item.imageUrl)
                isArtistLoading = true
                coroutineScope.launch {
                    artistDiscography = JioSaavnApiClient.getArtistPageDetails(item.id)
                    isArtistLoading = false
                }
            }
            MediaType.SONG -> Unit
        }
    }

    val sections = remember(homeData) {
        val data = homeData ?: return@remember emptyList()
        buildList {
            val trending = data.trendingNow.ifEmpty { data.trendingItems }
            if (trending.isNotEmpty()) add(SaavnFeedSectionUi("Trending Now", trending))
            val editorial = data.editorialPicks.ifEmpty { data.featuredPlaylists }
            if (editorial.isNotEmpty()) add(SaavnFeedSectionUi("Editorial Picks", editorial))
            val popReleases = data.newReleasesPopHindi.ifEmpty { data.popHindiItems }
            if (popReleases.isNotEmpty()) add(SaavnFeedSectionUi("New Releases: Pop Hindi", popReleases))
            val newAlbums = data.newTrendingAlbums.ifEmpty { data.newReleases }
            if (newAlbums.isNotEmpty()) add(SaavnFeedSectionUi("New & Trending Albums", newAlbums))
            if (data.popHindiAlbums.isNotEmpty()) add(SaavnFeedSectionUi("Pop Hindi Albums", data.popHindiAlbums))
            if (data.topCharts.isNotEmpty()) add(SaavnFeedSectionUi("Top Charts", data.topCharts))
            if (data.genresAndMoods.isNotEmpty()) add(SaavnFeedSectionUi("Genres & Moods", data.genresAndMoods))
            val artists = data.topArtistItems.ifEmpty {
                data.topArtists.map { artist ->
                    MediaItem(
                        id = artist.id,
                        title = artist.name,
                        subtitle = artist.role.ifBlank { "Artist" },
                        imageUrl = artist.image,
                        type = MediaType.ARTIST,
                        extraInfo = artist.followerCount
                    )
                }
            }
            if (artists.isNotEmpty()) add(SaavnFeedSectionUi("Top Artists", artists))
            if (data.freeHits.isNotEmpty()) add(SaavnFeedSectionUi("Free Hits", data.freeHits))
            if (data.bestOf90s.isNotEmpty()) add(SaavnFeedSectionUi("Best of 90s", data.bestOf90s))
        }
    }

    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .testTag("jiosaavn_server_view")
    ) {
        when {
            activeSearchQuery != null -> {
                JioSaavnSearchScreen(
                    initialQuery = activeSearchQuery,
                    onBackClick = { activeSearchQuery = null },
                    onOpenCollection = onOpenCollection,
                    modifier = Modifier.fillMaxSize()
                )
            }
            selectedArtist != null -> {
                TopArtistDetailView(
                    artist = selectedArtist!!,
                    artistDiscography = artistDiscography,
                    isLoading = isArtistLoading,
                    onBackClick = {
                        selectedArtist = null
                        selectedMediaItem = null
                    },
                    onPlaySong = { song, queue ->
                        playerManager.playSong(song, queue)
                        playerManager.openPlayer()
                    },
                    onAlbumClick = { album ->
                        onSectionMediaItemClick(
                            MediaItem(
                                id = album.id,
                                title = album.title,
                                subtitle = album.subtitle,
                                imageUrl = album.image,
                                type = MediaType.ALBUM
                            ),
                            emptyList()
                        )
                    },
                    onSongOptions = { selectedSongOptions = it },
                    downloadManager = downloadManager,
                    modifier = Modifier.fillMaxSize()
                )
            }
            isLoadingFeed && sections.isEmpty() -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ClayGridSkeleton(modifier = Modifier.weight(1f))
                }
            }
            sections.isEmpty() -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { loadHome(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    ClayServerEmptyRetryCard(
                        icon = Icons.Rounded.MusicOff,
                        accentColor = ClayPalette.Emerald,
                        title = "Could not reach JioSaavn right now",
                        onRetry = { loadHome(refresh = false) },
                        modifier = Modifier.padding(bottom = 90.dp)
                    )
                }
            }
            else -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { loadHome(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val gridColumns = when {
                            maxWidth >= 820.dp -> 5
                            maxWidth >= 560.dp -> 4
                            else -> 3
                        }

                        val chunkedSections = remember(sections, gridColumns) {
                            sections.map { section ->
                                section to section.mediaItems.zip(section.movieItems).chunked(gridColumns)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 108.dp)
                        ) {
                            chunkedSections.forEachIndexed { secIdx, (section, chunks) ->
                                item(key = "saavn_hdr_$secIdx", contentType = "header") {
                                    ClaySectionHeader(
                                        title = section.title,
                                        padding = if (secIdx == 0) {
                                            PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 10.dp)
                                        } else {
                                            PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 10.dp)
                                        },
                                        onViewMoreClick = if (onOpenViewMore != null) {
                                            { onOpenViewMore(section.title, section.movieItems) }
                                        } else {
                                            null
                                        }
                                    )
                                }

                                itemsIndexed(
                                    items = chunks,
                                    key = { rowIdx, _ -> "saavn_sec_${secIdx}_row_$rowIdx" },
                                    contentType = { _, _ -> "grid_row" }
                                ) { _, rowPairs ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPairs.forEach { (mediaItem, movieItem) ->
                                            val cardClick = remember(mediaItem, section.mediaItems) {
                                                { onSectionMediaItemClick(mediaItem, section.mediaItems) }
                                            }
                                            ClayPortraitMovieCard(
                                                movie = movieItem,
                                                onClick = cardClick,
                                                useFixedDimension = false,
                                                isCollectionTile = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat((gridColumns - rowPairs.size).coerceAtLeast(0)) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // TV / Standalone modal fallbacks (when onOpenCollection == null)
        if (selectedSongOptions != null) {
            val song = selectedSongOptions!!
            val downloadedSongs by downloadManager.downloadedSongs.collectAsState()
            val isSongDownloaded = downloadedSongs.any { it.id == song.id }

            ModalBottomSheet(
                onDismissRequest = { selectedSongOptions = null },
                containerColor = Color.Transparent,
                dragHandle = null,
                tonalElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
                ) {
                    ClayContainer(
                        radius = 18.dp,
                        depth = 1.15f,
                        color = sheetBg,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .size(width = 44.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(clay.textMuted.copy(alpha = 0.4f))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = song.image,
                                    contentDescription = song.title,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        color = clay.textPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.artist.ifBlank { song.subtitle },
                                        color = clay.textSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            SheetActionRow(
                                icon = Icons.Rounded.PlayArrow,
                                label = "Play Now",
                                tint = clay.textPrimary,
                                onClick = {
                                    selectedSongOptions = null
                                    playerManager.playSong(song, listOf(song))
                                    playerManager.openPlayer()
                                }
                            )
                            SheetActionRow(
                                icon = if (isSongDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                label = if (isSongDownloaded) "Already Downloaded (Offline)" else "Download in 320 kbps HQ",
                                tint = if (isSongDownloaded) ClayPalette.Emerald else clay.textPrimary,
                                onClick = {
                                    selectedSongOptions = null
                                    if (!isSongDownloaded) {
                                        downloadManager.downloadSong(song) { success ->
                                            if (success) Toast.makeText(context, "Downloaded ${song.title}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            SheetActionRow(
                                icon = Icons.Rounded.QueueMusic,
                                label = "Add to Queue",
                                tint = clay.textPrimary,
                                onClick = {
                                    selectedSongOptions = null
                                    playerManager.addToQueue(song)
                                    Toast.makeText(context, "Added to Queue", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        }

        if (selectedMediaItem != null) {
            val item = selectedMediaItem!!
            ModalBottomSheet(
                onDismissRequest = {
                    selectedMediaItem = null
                    tracklistSongs = emptyList()
                },
                containerColor = Color.Transparent,
                dragHandle = null,
                tonalElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
                ) {
                    ClayContainer(
                        radius = 18.dp,
                        depth = 1.15f,
                        color = sheetBg,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.84f)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .size(width = 44.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(clay.textMuted.copy(alpha = 0.4f))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ClayContainer(
                                radius = 14.dp,
                                depth = 0.72f,
                                color = clay.surfaceElevated,
                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = item.getHighQualityImage(),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = clay.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.subtitle.ifBlank { item.type.name }} • ${tracklistSongs.size} tracks",
                                            color = clay.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (tracklistSongs.isNotEmpty()) {
                                        ClayPillChip(
                                            label = "Play All",
                                            icon = Icons.Rounded.PlayArrow,
                                            selected = true,
                                            accentColor = ClayPalette.Emerald,
                                            borderRadius = 10.dp,
                                            onClick = {
                                                selectedMediaItem = null
                                                playerManager.playSong(tracklistSongs.first(), tracklistSongs)
                                                playerManager.openPlayer()
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            when {
                                isTracklistLoading -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = ClayPalette.Emerald)
                                    }
                                }
                                tracklistSongs.isEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No tracks found",
                                            color = clay.textSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                else -> {
                                    val currentSong by playerManager.currentSong.collectAsState()
                                    val isPlaying by playerManager.isPlaying.collectAsState()
                                    val downloadedSongs by downloadManager.downloadedSongs.collectAsState()
                                    val activeDownloads by downloadManager.activeDownloads.collectAsState()
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentPadding = PaddingValues(bottom = 20.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(tracklistSongs) { idx, song ->
                                            val isCurrent = (currentSong?.id == song.id && isPlaying)
                                            val isSongDownloaded = downloadedSongs.any { it.id == song.id }
                                            val songDownloadProgress = activeDownloads[song.id]
                                            ClayContainer(
                                                radius = 10.dp,
                                                depth = 0.6f,
                                                color = clay.surfaceElevated,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedMediaItem = null
                                                        playerManager.playSong(song, tracklistSongs)
                                                        playerManager.openPlayer()
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "%02d".format(idx + 1),
                                                        color = if (isCurrent) ClayPalette.CoralPinkDark else clay.textSecondary,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.width(28.dp)
                                                    )
                                                    AsyncImage(
                                                        model = song.image,
                                                        contentDescription = song.title,
                                                        contentScale = ContentScale.FillBounds,
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = song.title,
                                                            color = if (isCurrent) ClayPalette.CoralPinkDark else clay.textPrimary,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = song.artist.ifBlank { song.subtitle },
                                                            color = clay.textSecondary,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (songDownloadProgress != null) {
                                                        CircularProgressIndicator(
                                                            progress = { songDownloadProgress / 100f },
                                                            color = ClayPalette.Emerald,
                                                            modifier = Modifier.size(20.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else if (isSongDownloaded) {
                                                        IconButton(
                                                            onClick = { Toast.makeText(context, "Downloaded", Toast.LENGTH_SHORT).show() },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.CheckCircle,
                                                                contentDescription = "Downloaded",
                                                                tint = ClayPalette.Emerald,
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    } else {
                                                        IconButton(
                                                            onClick = {
                                                                Toast.makeText(context, "Downloading ${song.title}...", Toast.LENGTH_SHORT).show()
                                                                downloadManager.downloadSong(song)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Download,
                                                                contentDescription = "Download Song",
                                                                tint = clay.textSecondary,
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TopArtistDetailView(
    artist: SaavnArtistItem,
    artistDiscography: ArtistDiscography?,
    isLoading: Boolean,
    onBackClick: () -> Unit,
    onPlaySong: (SaavnSongItem, List<SaavnSongItem>) -> Unit,
    onAlbumClick: (SaavnAlbumItem) -> Unit,
    onSongOptions: (SaavnSongItem) -> Unit,
    downloadManager: MusicDownloadManager,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val clay = ClayTheme.colors
    val downloadedSongs by downloadManager.downloadedSongs.collectAsState()
    val activeDownloads by downloadManager.activeDownloads.collectAsState()
    val hdArtistImage = artist.image.replace("150x150", "500x500")

    val topSongs = artistDiscography?.topSongs.orEmpty()
    val albums = artistDiscography?.topAlbums.orEmpty()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
            ) {
                AsyncImage(
                    model = hdArtistImage,
                    contentDescription = artist.name,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    clay.canvas.copy(alpha = 0.72f),
                                    clay.canvas
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .statusBarPaddingIfNoMiniPlayer()
                        .padding(start = 12.dp, top = 8.dp)
                ) {
                    ClayIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBackClick
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = artist.name,
                            color = clay.textPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (artist.isVerified) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Verified",
                                tint = ClayPalette.Emerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    val subtitleText = artistDiscography?.subtitle?.ifBlank {
                        if (artist.followerCount.isNotBlank()) artist.followerCount else "Artist"
                    } ?: artist.followerCount
                    if (subtitleText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            color = clay.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (topSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ClayPillChip(
                                label = "Play All",
                                icon = Icons.Rounded.PlayArrow,
                                selected = true,
                                accentColor = ClayPalette.Emerald,
                                borderRadius = 12.dp,
                                onClick = { onPlaySong(topSongs.first(), topSongs) }
                            )
                            ClayPillChip(
                                label = "Shuffle",
                                icon = Icons.Rounded.Shuffle,
                                selected = false,
                                borderRadius = 12.dp,
                                onClick = {
                                    val shuffled = topSongs.shuffled()
                                    onPlaySong(shuffled.first(), shuffled)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ClayPalette.Emerald)
                }
            }
        } else {
            if (topSongs.isNotEmpty()) {
                item {
                    ClaySectionHeader(title = "Top Songs", accentBarColor = ClayPalette.Emerald)
                }
                itemsIndexed(topSongs) { idx, song ->
                    val isDownloaded = downloadedSongs.any { it.id == song.id }
                    val downloadProgress = activeDownloads[song.id]
                    ClayContainer(
                        radius = 10.dp,
                        depth = 0.6f,
                        color = clay.surfaceElevated,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clickable { onPlaySong(song, topSongs) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%02d".format(idx + 1),
                                color = clay.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.width(28.dp)
                            )
                            AsyncImage(
                                model = song.image,
                                contentDescription = song.title,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    color = clay.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.subtitle.ifBlank { song.album },
                                    color = clay.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (downloadProgress != null) {
                                CircularProgressIndicator(
                                    progress = { downloadProgress / 100f },
                                    color = ClayPalette.Emerald,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (isDownloaded) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Downloaded",
                                    tint = ClayPalette.Emerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                IconButton(
                                    onClick = { downloadManager.downloadSong(song) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Download Song",
                                        tint = clay.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onSongOptions(song) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Options",
                                    tint = clay.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (albums.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    ClaySectionHeader(
                        title = "Discography & Albums (${albums.size})",
                        accentBarColor = ClayPalette.Emerald
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(albums, key = { it.id }) { album ->
                            val hdAlbumImage = remember(album.image) {
                                album.image
                                    .replace("150x150", "500x500")
                                    .replace("50x50", "500x500")
                            }
                            Column(
                                modifier = Modifier
                                    .width(132.dp)
                                    .clickable { onAlbumClick(album) }
                                    .padding(3.dp)
                            ) {
                                val albumContext = LocalContext.current
                                val albumRequest = remember(hdAlbumImage, albumContext) {
                                    if (hdAlbumImage.isBlank()) {
                                        null
                                    } else {
                                        ImageRequest.Builder(albumContext)
                                            .data(hdAlbumImage)
                                            .size(300, 300)
                                            .scale(Scale.FILL)
                                            .precision(Precision.INEXACT)
                                            .allowRgb565(true)
                                            .allowHardware(true)
                                            .crossfade(false)
                                            .build()
                                    }
                                }
                                var albumError by remember(hdAlbumImage) { mutableStateOf(false) }
                                val albumPainter = if (albumRequest != null && !albumError) {
                                    rememberAsyncImagePainter(
                                        model = albumRequest,
                                        contentScale = ContentScale.FillBounds,
                                        onError = { albumError = true }
                                    )
                                } else {
                                    null
                                }
                                val albumBg = clay.surfaceElevated
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .drawBehind {
                                            if (albumPainter == null || albumPainter.state !is AsyncImagePainter.State.Success) {
                                                drawRect(albumBg)
                                            }
                                        }
                                ) {
                                    if (albumPainter != null) {
                                        Image(
                                            painter = albumPainter,
                                            contentDescription = album.title,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = album.title,
                                    color = clay.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(
                                    album.year.takeIf { it.isNotBlank() },
                                    if (album.songCount > 0) "${album.songCount} Songs" else null
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        color = clay.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
