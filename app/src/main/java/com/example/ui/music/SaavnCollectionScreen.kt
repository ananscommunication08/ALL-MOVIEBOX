package com.example.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.api.JioSaavnApiClient
import com.example.data.model.ArtistDiscography
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.SaavnSongItem
import com.example.data.music.MusicDownloadManager
import com.example.data.music.MusicPlayerManager
import com.example.ui.music.components.MediaItemCard
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayPastelPill
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer

@Composable
fun SaavnCollectionScreen(
    mediaItem: MediaItem,
    onBackClick: () -> Unit,
    onOpenCollection: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = ClayTheme.colors
    val playerManager = remember { MusicPlayerManager.getInstance(context) }
    val downloadManager = remember { MusicDownloadManager.getInstance(context) }

    val activeDownloads by downloadManager.activeDownloads.collectAsState()
    val downloadedSongs by downloadManager.downloadedSongs.collectAsState()
    val currentSong by playerManager.currentSong.collectAsState()

    var isLoading by remember(mediaItem.id, mediaItem.type) { mutableStateOf(true) }
    var songs by remember(mediaItem.id, mediaItem.type) { mutableStateOf<List<SaavnSongItem>>(emptyList()) }
    var discography by remember(mediaItem.id, mediaItem.type) { mutableStateOf<ArtistDiscography?>(null) }

    LaunchedEffect(mediaItem.id, mediaItem.type, mediaItem.permaUrl) {
        isLoading = true
        when (mediaItem.type) {
            MediaType.ARTIST -> {
                val res = JioSaavnApiClient.getArtistPageDetails(mediaItem.id)
                discography = res
                val top = res?.topSongs.orEmpty()
                songs = if (top.isNotEmpty()) top else JioSaavnApiClient.resolveTracksForMediaItem(mediaItem)
            }
            else -> {
                discography = null
                songs = JioSaavnApiClient.resolveTracksForMediaItem(mediaItem)
            }
        }
        isLoading = false
    }

    BackHandler(onBack = onBackClick)

    val displayTitle = mediaItem.title.ifBlank { discography?.artistName.orEmpty() }.ifBlank { "Collection" }
    val displayImage = mediaItem.getHighQualityImage().ifBlank { discography?.artistImage.orEmpty() }
    val displaySubtitle = when (mediaItem.type) {
        MediaType.ARTIST -> discography?.followerCount?.takeIf { it.isNotBlank() } ?: discography?.subtitle ?: "Artist"
        else -> mediaItem.subtitle.ifBlank { "${songs.size} tracks" }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("saavn_collection_screen")
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, end = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClayIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
                modifier = Modifier.testTag("saavn_collection_back")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayTitle,
                color = clay.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Hero Header Card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val coverPlaceholder = remember(clay.surfaceElevated) { ColorPainter(clay.surfaceElevated) }
                    var isHeroLoaded by remember(displayImage) { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (!isHeroLoaded || displayImage.isBlank()) {
                                    Modifier.background(clay.surfaceElevated)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (displayImage.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(displayImage).crossfade(false).build(),
                                contentDescription = displayTitle,
                                contentScale = ContentScale.FillBounds,
                                placeholder = if (!isHeroLoaded) coverPlaceholder else null,
                                onSuccess = { isHeroLoaded = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = clay.textMuted,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            color = clay.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (displaySubtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = displaySubtitle,
                                color = clay.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (songs.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .clayPastelPill(clay = clay, pastelColor = ClayPalette.Emerald, radius = 999.dp, depth = 0.8f)
                                    .clickable {
                                        playerManager.playSong(songs.first(), songs)
                                        playerManager.openPlayer()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Play All",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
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
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ClayPalette.Emerald)
                    }
                }
            } else {
                if (songs.isNotEmpty()) {
                    item {
                        ClaySectionHeader(
                            title = if (mediaItem.type == MediaType.ARTIST) "Top Songs" else "Tracks",
                            accentBarColor = ClayPalette.MovieBoxRed
                        )
                    }

                    itemsIndexed(songs, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
                        val isPlayingThis = currentSong?.id == song.id
                        val isDownloaded = downloadedSongs.any { it.id == song.id }
                        val downloadPct = activeDownloads[song.id]
                        val placeholder = remember(clay.surfaceElevated) { ColorPainter(clay.surfaceElevated) }
                        var isThumbLoaded by remember(song.image) { mutableStateOf(false) }

                        ClayContainer(
                            radius = 8.dp,
                            depth = 0.58f,
                            color = clay.surfaceElevated,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable {
                                    playerManager.playSong(song, songs)
                                    playerManager.openPlayer()
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = if (isPlayingThis) ClayPalette.Emerald else clay.textMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.width(24.dp)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (!isThumbLoaded || song.image.isBlank()) {
                                                Modifier.background(clay.canvasDeep)
                                            } else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (song.image.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(song.image).crossfade(false).build(),
                                            contentDescription = song.title,
                                            contentScale = ContentScale.FillBounds,
                                            placeholder = if (!isThumbLoaded) placeholder else null,
                                            onSuccess = { isThumbLoaded = true },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = clay.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        color = if (isPlayingThis) ClayPalette.Emerald else clay.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val sub = listOfNotNull(
                                        song.artist.ifBlank { song.subtitle }.takeIf { it.isNotBlank() },
                                        song.durationFormatted.takeIf { it != "0:00" }
                                    ).joinToString(" • ")
                                    Text(
                                        text = sub.ifBlank { "JioSaavn" },
                                        color = clay.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (!isDownloaded && downloadPct == null) {
                                            downloadManager.downloadSong(song)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    when {
                                        downloadPct != null -> {
                                            CircularProgressIndicator(
                                                progress = { (downloadPct / 100f).coerceIn(0f, 1f) },
                                                strokeWidth = 2.dp,
                                                color = ClayPalette.Emerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        isDownloaded -> {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Downloaded",
                                                tint = ClayPalette.Emerald,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download song",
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

                val albums = discography?.topAlbums.orEmpty()
                if (albums.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        ClaySectionHeader(
                            title = "Albums",
                            accentBarColor = ClayPalette.MovieBoxRed
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(albums, key = { it.id }) { album ->
                                val albumMedia = MediaItem(
                                    id = album.id,
                                    title = album.title,
                                    subtitle = album.subtitle.ifBlank { album.artist },
                                    imageUrl = album.image,
                                    type = MediaType.ALBUM,
                                    language = album.language,
                                    songCount = album.songCount
                                )
                                MediaItemCard(
                                    item = albumMedia,
                                    onClick = { onOpenCollection(albumMedia) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
