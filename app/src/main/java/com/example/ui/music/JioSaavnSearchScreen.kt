package com.example.ui.music

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.api.JioSaavnApiClient
import com.example.data.model.AppServer
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.MovieItem
import com.example.data.model.SaavnAlbumItem
import com.example.data.model.SaavnArtistItem
import com.example.data.model.SaavnPlaylistItem
import com.example.data.model.SaavnSongItem
import com.example.data.model.toSaavnMovieItem
import com.example.data.music.MusicDownloadManager
import com.example.data.music.MusicPlayerManager
import com.example.data.repository.RecentSearchesManager
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayShimmerBox
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCrimsonOrb
import com.example.ui.theme.clayInset
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val SAAVN_FILTER_LABELS = listOf("Music", "Album", "Playlist", "Artist")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JioSaavnSearchScreen(
    initialQuery: String? = null,
    onBackClick: () -> Unit,
    onOpenCollection: ((MediaItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = ClayTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val playerManager = remember { MusicPlayerManager.getInstance(context) }
    val downloadManager = remember { MusicDownloadManager.getInstance(context) }

    val downloadedSongs by downloadManager.downloadedSongs.collectAsState()
    val activeDownloads by downloadManager.activeDownloads.collectAsState()
    val recentSearches by remember {
        RecentSearchesManager.getRecentSearchesFlow(AppServer.SERVER_6)
    }.collectAsState()

    var searchQuery by remember { mutableStateOf(initialQuery ?: "") }
    var activeQuery by remember { mutableStateOf("") }
    var selectedFilterIndex by remember { mutableIntStateOf(0) }
    var hasSearched by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(1) }
    var searchGeneration by remember { mutableIntStateOf(0) }
    var showClearRecentDialog by remember { mutableStateOf(false) }

    var searchSongResults by remember { mutableStateOf<List<SaavnSongItem>>(emptyList()) }
    var searchAlbumResults by remember { mutableStateOf<List<SaavnAlbumItem>>(emptyList()) }
    var searchPlaylistResults by remember { mutableStateOf<List<SaavnPlaylistItem>>(emptyList()) }
    var searchArtistResults by remember { mutableStateOf<List<SaavnArtistItem>>(emptyList()) }
    var currentSearchJob by remember { mutableStateOf<Job?>(null) }

    // Fallback modal state (only if onOpenCollection == null)
    var modalMediaItem by remember { mutableStateOf<MediaItem?>(null) }
    var modalSongs by remember { mutableStateOf<List<SaavnSongItem>>(emptyList()) }
    var modalLoading by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()
    val saavnAccent = Color(AppServer.SERVER_6.clayAccentHex)

    BackHandler(onBack = onBackClick)

    fun runSearchPage(query: String, filterIndex: Int, page: Int, gen: Int) {
        currentSearchJob?.cancel()
        currentSearchJob = coroutineScope.launch {
            if (page == 1) {
                isSearching = true
                isLoadingMore = false
                hasMore = false
                currentPage = 1
                searchSongResults = emptyList()
                searchAlbumResults = emptyList()
                searchPlaylistResults = emptyList()
                searchArtistResults = emptyList()
            } else {
                isLoadingMore = true
            }

            when (filterIndex) {
                0 -> {
                    val songs = JioSaavnApiClient.searchSongs(query, page = page, limit = 20)
                    if (gen != searchGeneration) return@launch
                    val added = if (page == 1) {
                        searchSongResults = songs
                        songs.size
                    } else {
                        val existing = searchSongResults.map { it.id }.toSet()
                        val fresh = songs.filter { it.id !in existing }
                        searchSongResults = searchSongResults + fresh
                        fresh.size
                    }
                    currentPage = page
                    hasMore = added > 0
                }
                1 -> {
                    val albums = JioSaavnApiClient.searchAlbums(query, page = page, limit = 20)
                    if (gen != searchGeneration) return@launch
                    val added = if (page == 1) {
                        searchAlbumResults = albums
                        albums.size
                    } else {
                        val existing = searchAlbumResults.map { it.id }.toSet()
                        val fresh = albums.filter { it.id !in existing }
                        searchAlbumResults = searchAlbumResults + fresh
                        fresh.size
                    }
                    currentPage = page
                    hasMore = added > 0
                }
                2 -> {
                    val playlists = JioSaavnApiClient.searchPlaylists(query, page = page, limit = 20)
                    if (gen != searchGeneration) return@launch
                    val added = if (page == 1) {
                        searchPlaylistResults = playlists
                        playlists.size
                    } else {
                        val existing = searchPlaylistResults.map { it.id }.toSet()
                        val fresh = playlists.filter { it.id !in existing }
                        searchPlaylistResults = searchPlaylistResults + fresh
                        fresh.size
                    }
                    currentPage = page
                    hasMore = added > 0
                }
                3 -> {
                    val artists = JioSaavnApiClient.searchArtists(query, page = page, limit = 20)
                    if (gen != searchGeneration) return@launch
                    val added = if (page == 1) {
                        searchArtistResults = artists
                        artists.size
                    } else {
                        val existing = searchArtistResults.map { it.id }.toSet()
                        val fresh = artists.filter { it.id !in existing }
                        searchArtistResults = searchArtistResults + fresh
                        fresh.size
                    }
                    currentPage = page
                    hasMore = added > 0
                }
            }
            isSearching = false
            isLoadingMore = false
        }
    }

    fun executeSearch(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        focusManager.clearFocus()
        searchQuery = trimmed
        activeQuery = trimmed
        hasSearched = true
        val gen = ++searchGeneration
        RecentSearchesManager.addSearchQuery(AppServer.SERVER_6, trimmed)
        runSearchPage(trimmed, selectedFilterIndex, page = 1, gen = gen)
    }

    fun loadMore() {
        if (isLoadingMore || isSearching || !hasMore || activeQuery.isBlank()) return
        runSearchPage(activeQuery, selectedFilterIndex, page = currentPage + 1, gen = searchGeneration)
    }

    LaunchedEffect(gridState, hasMore, isSearching, isLoadingMore) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom) loadMore()
            }
    }

    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            executeSearch(initialQuery)
        } else {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val gridItems: List<MovieItem> = remember(
        selectedFilterIndex,
        searchSongResults,
        searchAlbumResults,
        searchPlaylistResults,
        searchArtistResults
    ) {
        when (selectedFilterIndex) {
            0 -> searchSongResults.map { it.toSaavnMovieItem() }
            1 -> searchAlbumResults.map { album ->
                MediaItem(
                    id = album.id,
                    title = album.title,
                    subtitle = album.artist.ifBlank { album.subtitle }.ifBlank { album.year },
                    imageUrl = album.image,
                    type = MediaType.ALBUM,
                    language = album.language,
                    songCount = album.songCount
                ).toSaavnMovieItem()
            }
            2 -> searchPlaylistResults.map { pl ->
                MediaItem(
                    id = pl.id,
                    title = pl.title,
                    subtitle = pl.subtitle.ifBlank { if (pl.songCount > 0) "${pl.songCount} songs" else "Playlist" },
                    imageUrl = pl.image,
                    type = MediaType.PLAYLIST,
                    songCount = pl.songCount,
                    followerCount = pl.followerCount
                ).toSaavnMovieItem()
            }
            3 -> searchArtistResults.map { artist ->
                MediaItem(
                    id = artist.id,
                    title = artist.name,
                    subtitle = "Artist",
                    imageUrl = artist.image,
                    type = MediaType.ARTIST,
                    extraInfo = artist.followerCount
                ).toSaavnMovieItem()
            }
            else -> emptyList()
        }
    }

    fun handleMediaTap(media: MediaItem) {
        if (onOpenCollection != null) {
            onOpenCollection(media)
            return
        }
        modalMediaItem = media
        modalLoading = true
        coroutineScope.launch {
            modalSongs = when (media.type) {
                MediaType.ALBUM -> JioSaavnApiClient.getAlbumDetails(media.id)
                MediaType.PLAYLIST -> JioSaavnApiClient.getPlaylistDetails(media.id)
                MediaType.ARTIST -> JioSaavnApiClient.getArtistPageDetails(media.id)?.topSongs.orEmpty()
                MediaType.SONG -> listOf(media.toSaavnSongItem())
            }
            modalLoading = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("saavn_search_screen")
    ) {
        // 1. Clay Search Header matching Flutter _buildSearchHeader
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, end = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClayIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = {
                    focusManager.clearFocus()
                    onBackClick()
                },
                modifier = Modifier.testTag("saavn_search_back_button")
            )
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clayInset(clay = clay, radius = 18.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    textStyle = TextStyle(
                        fontFamily = com.example.ui.theme.NunitoFontFamily,
                        color = clay.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(ClayPalette.MovieBoxRed),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { executeSearch(searchQuery) }),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search ${AppServer.SERVER_6.title}...",
                                color = clay.textMuted,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("saavn_search_input")
                )
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            currentSearchJob?.cancel()
                            searchQuery = ""
                            activeQuery = ""
                            hasSearched = false
                            isSearching = false
                            hasMore = false
                            searchSongResults = emptyList()
                            searchAlbumResults = emptyList()
                            searchPlaylistResults = emptyList()
                            searchArtistResults = emptyList()
                            try {
                                focusRequester.requestFocus()
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = clay.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clayCrimsonOrb(radius = 15.dp)
                    .clickable { executeSearch(searchQuery) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Go",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // 2. 4 Equal-Width Filter Chips matching Flutter _buildFilterTabs for server6
        if (hasSearched) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SAAVN_FILTER_LABELS.forEachIndexed { idx, label ->
                    ClayPillChip(
                        label = label,
                        selected = selectedFilterIndex == idx,
                        accentColor = saavnAccent,
                        borderRadius = 8.dp,
                        expand = true,
                        onClick = {
                            if (selectedFilterIndex != idx) {
                                selectedFilterIndex = idx
                                if (activeQuery.isNotBlank()) {
                                    val gen = ++searchGeneration
                                    runSearchPage(activeQuery, idx, page = 1, gen = gen)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saavn_filter_$label")
                    )
                }
            }
        }

        // 3. Body matching Flutter _buildBody
        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            when {
                isSearching -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(9) {
                            ClayShimmerBox(
                                radius = 8.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.56f)
                            )
                        }
                    }
                }

                !hasSearched -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 32.dp)
                    ) {
                        ClaySectionHeader(
                            title = "Recent Searches",
                            actionLabel = "Clear All",
                            onViewMoreClick = if (recentSearches.isNotEmpty()) {
                                { showClearRecentDialog = true }
                            } else {
                                null
                            },
                            padding = PaddingValues(bottom = 10.dp)
                        )
                        if (recentSearches.isEmpty()) {
                            Text(
                                text = "No recent searches yet.",
                                color = clay.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.forEach { query ->
                                    ClayPillChip(
                                        label = query,
                                        selected = false,
                                        borderRadius = 8.dp,
                                        accentColor = saavnAccent,
                                        onClick = { executeSearch(query) }
                                    )
                                }
                            }
                        }
                    }
                }

                gridItems.isEmpty() -> {
                    SaavnNoResultsClayCard()
                }

                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = when {
                            maxWidth >= 820.dp -> 5
                            maxWidth >= 560.dp -> 4
                            else -> 3
                        }
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 32.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = gridItems,
                                key = { index, item -> "${item.id.ifBlank { item.title }}_${item.source}_$index" }
                            ) { idx, itemMovie ->
                                ClayPortraitMovieCard(
                                    movie = itemMovie,
                                    useFixedDimension = false,
                                    isCollectionTile = true,
                                    onClick = {
                                        if (selectedFilterIndex == 0 && searchSongResults.isNotEmpty()) {
                                            val songIdx = searchSongResults.indexOfFirst { it.id == itemMovie.id }
                                                .let { if (it >= 0) it else idx.coerceIn(0, searchSongResults.lastIndex) }
                                            playerManager.playSong(searchSongResults[songIdx], searchSongResults)
                                            playerManager.openPlayer()
                                        } else {
                                            val media = when (selectedFilterIndex) {
                                                1 -> searchAlbumResults.getOrNull(idx)?.let { album ->
                                                    MediaItem(
                                                        id = album.id,
                                                        title = album.title,
                                                        subtitle = album.artist.ifBlank { album.subtitle },
                                                        imageUrl = album.image,
                                                        type = MediaType.ALBUM,
                                                        language = album.language,
                                                        songCount = album.songCount
                                                    )
                                                }
                                                2 -> searchPlaylistResults.getOrNull(idx)?.let { pl ->
                                                    MediaItem(
                                                        id = pl.id,
                                                        title = pl.title,
                                                        subtitle = pl.subtitle,
                                                        imageUrl = pl.image,
                                                        type = MediaType.PLAYLIST,
                                                        songCount = pl.songCount,
                                                        followerCount = pl.followerCount
                                                    )
                                                }
                                                3 -> searchArtistResults.getOrNull(idx)?.let { artist ->
                                                    MediaItem(
                                                        id = artist.id,
                                                        title = artist.name,
                                                        subtitle = "Artist",
                                                        imageUrl = artist.image,
                                                        type = MediaType.ARTIST,
                                                        extraInfo = artist.followerCount
                                                    )
                                                }
                                                else -> null
                                            }
                                            if (media != null) {
                                                handleMediaTap(media)
                                            }
                                        }
                                    }
                                )
                            }

                            if (isLoadingMore || hasMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    ClayGridLoadMoreFooter(
                                        isLoadingMore = isLoadingMore,
                                        hasMore = hasMore,
                                        accentColor = saavnAccent,
                                        onLoadMore = { loadMore() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearRecentDialog) {
        Dialog(onDismissRequest = { showClearRecentDialog = false }) {
            ClayContainer(
                radius = 16.dp,
                depth = 1.1f,
                color = clay.surfaceElevated,
                contentPadding = PaddingValues(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Clear Recent Searches",
                        color = clay.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Do you want to clear all recent searches?",
                        color = clay.textSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ClayPillChip(
                            label = "No",
                            selected = false,
                            borderRadius = 10.dp,
                            expand = true,
                            onClick = { showClearRecentDialog = false },
                            modifier = Modifier.weight(1f)
                        )
                        ClayPillChip(
                            label = "Yes",
                            selected = true,
                            accentColor = ClayPalette.MovieBoxRed,
                            borderRadius = 10.dp,
                            expand = true,
                            onClick = {
                                showClearRecentDialog = false
                                RecentSearchesManager.clearRecentSearches(AppServer.SERVER_6)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Standalone modal fallback when onOpenCollection == null
    if (modalMediaItem != null) {
        val item = modalMediaItem!!
        val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
        ModalBottomSheet(
            onDismissRequest = {
                modalMediaItem = null
                modalSongs = emptyList()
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = item.getHighQualityImage(),
                                contentDescription = item.title,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = clay.textPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.subtitle.ifBlank { item.type.name },
                                    color = clay.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            if (modalSongs.isNotEmpty()) {
                                ClayPillChip(
                                    label = "Play All",
                                    icon = Icons.Rounded.PlayArrow,
                                    selected = true,
                                    accentColor = ClayPalette.Emerald,
                                    borderRadius = 10.dp,
                                    onClick = {
                                        modalMediaItem = null
                                        playerManager.playSong(modalSongs.first(), modalSongs)
                                        playerManager.openPlayer()
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (modalLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = ClayPalette.Emerald)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(bottom = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(modalSongs) { idx, song ->
                                    val isDl = downloadedSongs.any { it.id == song.id }
                                    val prog = activeDownloads[song.id]
                                    ClayContainer(
                                        radius = 10.dp,
                                        depth = 0.6f,
                                        color = clay.surfaceElevated,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                modalMediaItem = null
                                                playerManager.playSong(song, modalSongs)
                                                playerManager.openPlayer()
                                            }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "%02d".format(idx + 1),
                                                color = clay.textSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.width(26.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    color = clay.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = song.artist.ifBlank { song.subtitle },
                                                    color = clay.textSecondary,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (prog != null) {
                                                CircularProgressIndicator(
                                                    progress = { prog / 100f },
                                                    color = ClayPalette.Emerald,
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else if (isDl) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Downloaded",
                                                    tint = ClayPalette.Emerald,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                IconButton(
                                                    onClick = {
                                                        Toast.makeText(context, "Downloading ${song.title}...", Toast.LENGTH_SHORT).show()
                                                        downloadManager.downloadSong(song)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Download,
                                                        contentDescription = "Download",
                                                        tint = clay.textSecondary,
                                                        modifier = Modifier.size(18.dp)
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

@Composable
private fun SaavnNoResultsClayCard() {
    val clay = ClayTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        ClayContainer(
            radius = 14.dp,
            depth = 0.8f,
            color = clay.surfaceElevated,
            contentPadding = PaddingValues(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = Color(AppServer.SERVER_6.clayAccentHex),
                    modifier = Modifier.size(42.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No results found on ${AppServer.SERVER_6.title}",
                    color = clay.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Try another tab, shorter keyword, or another server.",
                    color = clay.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
