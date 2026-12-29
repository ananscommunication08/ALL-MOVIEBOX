package com.aistudio.moviebox.rust.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.moviebox.rust.RustBridge
import com.aistudio.moviebox.rust.data.CastActor
import com.aistudio.moviebox.rust.data.DownloadStore
import com.aistudio.moviebox.rust.data.DubLanguage
import com.aistudio.moviebox.rust.data.MovieItem
import com.aistudio.moviebox.rust.data.StreamItem
import com.aistudio.moviebox.rust.data.SubjectDetail
import com.aistudio.moviebox.rust.data.SubtitleItem
import com.aistudio.moviebox.rust.data.formatBytes
import com.aistudio.moviebox.rust.data.formatDuration
import com.aistudio.moviebox.rust.player.NativeExoPlayerView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailPlayerScreen(
    movie: MovieItem,
    localFilePath: String? = null,
    onBack: () -> Unit,
    onOpenMovie: (MovieItem) -> Unit,
    onOpenActor: (CastActor) -> Unit,
    onDownloadStarted: () -> Unit
) {
    var activeSubjectId by remember(movie.id) { mutableStateOf(movie.id) }
    var detail by remember(movie.id) { mutableStateOf<SubjectDetail?>(null) }
    var streams by remember(movie.id) { mutableStateOf<List<StreamItem>>(emptyList()) }
    var activeStream by remember(movie.id) { mutableStateOf<StreamItem?>(null) }
    var subtitles by remember(movie.id) { mutableStateOf<List<SubtitleItem>>(emptyList()) }
    var related by remember(movie.id) { mutableStateOf<List<MovieItem>>(emptyList()) }
    var selectedSeason by remember(movie.id) { mutableIntStateOf(1) }
    var selectedEpisode by remember(movie.id) { mutableIntStateOf(1) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showDubMenu by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = For you, 1 = Comments
    var streamLoading by remember { mutableStateOf(true) }

    val isOffline = !localFilePath.isNullOrBlank()

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    LaunchedEffect(activeSubjectId, localFilePath) {
        if (isOffline) {
            activeStream = StreamItem(
                id = "offline",
                resolution = "LOCAL",
                resolutionValue = 0,
                format = if (localFilePath!!.endsWith(".mkv", true)) "MKV" else "MP4",
                url = localFilePath,
                sizeBytes = 0L,
                durationSeconds = 0L,
                codecName = "",
                isPremiumQuality = false,
                headers = emptyMap()
            )
            streamLoading = false
            return@LaunchedEffect
        }
        streamLoading = true
        RustBridge.fetchDetail(activeSubjectId).onSuccess { d ->
            detail = d
            if (d.seasons.isNotEmpty() && selectedSeason > d.seasons.maxOf { it.seasonNumber }) {
                selectedSeason = d.seasons.first().seasonNumber
                selectedEpisode = 1
            }
            val seParam = if (d.isSeries) selectedSeason else 0
            val epParam = if (d.isSeries) selectedEpisode else 0
            RustBridge.fetchStreams(activeSubjectId, seParam, epParam).onSuccess { play ->
                streams = play.streams
                subtitles = play.subtitles
                activeStream = play.streams.firstOrNull()
            }
            val kw = d.title.split("[", "(").first().trim().take(24)
            if (kw.isNotBlank()) {
                RustBridge.search(kw, 1).onSuccess { list ->
                    related = list.filterNot { it.id == activeSubjectId }.take(12)
                }
            }
        }
        streamLoading = false
    }

    LaunchedEffect(selectedSeason, selectedEpisode) {
        val d = detail ?: return@LaunchedEffect
        if (!d.isSeries || isOffline) return@LaunchedEffect
        streamLoading = true
        RustBridge.fetchStreams(activeSubjectId, selectedSeason, selectedEpisode).onSuccess { play ->
            streams = play.streams
            subtitles = play.subtitles
            activeStream = play.streams.firstOrNull()
        }
        streamLoading = false
    }

    val title = detail?.title ?: movie.title
    val posterUrl = detail?.posterUrl ?: movie.posterUrl
    val rating = detail?.rating ?: movie.rating
    val year = detail?.year ?: movie.year
    val country = detail?.country ?: movie.country
    val genre = detail?.genre ?: movie.genre
    val dubs = detail?.dubs.orEmpty()
    val currentDubLabel = dubs.firstOrNull { it.subjectId == activeSubjectId }?.language ?: "Original Audio"
    val seasons = detail?.seasons.orEmpty()
    val activeSeasonObj = seasons.firstOrNull { it.seasonNumber == selectedSeason }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // FULL NATIVE Google Media3 ExoPlayer 1.11.2 (ALL qualities including 1080P/1440P/2160P 4K)
            NativeExoPlayerView(
                title = title,
                activeStream = activeStream,
                availableStreams = streams,
                dubs = dubs,
                activeDubId = activeSubjectId,
                subtitles = subtitles,
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onSelectStream = { activeStream = it },
                onSelectDub = { dub -> activeSubjectId = dub.subjectId },
                onBack = { if (isFullscreen) isFullscreen = false else onBack() },
                modifier = if (isFullscreen) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                }
            )

            if (!isFullscreen) {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = title,
                                    color = TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Info", color = TextSecondary, fontSize = 12.sp)
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (rating.isNotBlank()) {
                                    Icon(Icons.Rounded.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                                    Text(rating, color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                listOf(year, country, genre).filter { it.isNotBlank() }.forEach { token ->
                                    Text("• $token", color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (streamLoading) {
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(color = EmeraldAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Loading HD / 4K streams via Rust engine...", color = TextSecondary, fontSize = 12.sp)
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            // Action pills (matching Raksha Bandhan screenshot)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ActionPill(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to list", Color.White, ObsidianSurfaceHigh) {}
                                ActionPill(Icons.Rounded.Share, "Share", Color.White, ObsidianSurfaceHigh) {}
                                if (!isOffline) {
                                    ActionPill(
                                        Icons.Rounded.WorkspacePremium,
                                        "Download",
                                        GoldAccent,
                                        Color(0xFF2B2415)
                                    ) { showDownloadSheet = true }
                                }
                            }

                            // Resources & Dub selector
                            if (!isOffline) {
                                Spacer(Modifier.height(18.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Resources", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    if (!detail?.uploadedBy.isNullOrBlank()) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Uploaded by ${detail!!.uploadedBy}",
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ObsidianSurfaceHigh)
                                            .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                                            .clickable { if (dubs.isNotEmpty()) showDubMenu = true }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(currentDubLabel, color = TextPrimary, fontSize = 13.sp)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(
                                        expanded = showDubMenu,
                                        onDismissRequest = { showDubMenu = false },
                                        containerColor = ObsidianSurfaceHigh
                                    ) {
                                        dubs.forEach { d ->
                                            DropdownMenuItem(
                                                text = { Text(d.language, color = if (d.subjectId == activeSubjectId) EmeraldAccent else TextPrimary) },
                                                onClick = {
                                                    activeSubjectId = d.subjectId
                                                    showDubMenu = false
                                                }
                                            )
                                        }
                                    }
                                }

                                // Episode Picker (if Series)
                                if (activeSeasonObj != null) {
                                    Spacer(Modifier.height(12.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items((1..activeSeasonObj.maxEpisode).toList()) { ep ->
                                            val sel = ep == selectedEpisode
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (sel) Color(0xFF15382B) else ObsidianSurfaceHigh)
                                                    .border(1.dp, if (sel) EmeraldAccent else Color.Transparent, RoundedCornerShape(8.dp))
                                                    .clickable { selectedEpisode = ep }
                                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = "E%02d".format(ep),
                                                    color = if (sel) EmeraldAccent else TextPrimary,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.height(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF2B2415))
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(title, color = GoldAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            // Cast Strip (tappable to open Actor Profile matching SRK / Allu Arjun screenshot!)
                            val castList = detail?.cast.orEmpty()
                            if (castList.isNotEmpty()) {
                                Spacer(Modifier.height(18.dp))
                                Text("Cast", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(10.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(castList.take(12)) { actor ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(68.dp)
                                                .clickable { onOpenActor(actor) }
                                        ) {
                                            AsyncImage(
                                                model = actor.avatarUrl,
                                                contentDescription = actor.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape)
                                                    .background(ObsidianSurfaceHigh)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = actor.name,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // For You / Comments tabs
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                Column(modifier = Modifier.clickable { selectedTab = 0 }) {
                                    Text(
                                        text = "For you",
                                        color = if (selectedTab == 0) TextPrimary else TextSecondary,
                                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 15.sp
                                    )
                                    if (selectedTab == 0) {
                                        Spacer(Modifier.height(4.dp))
                                        Box(Modifier.width(28.dp).height(2.dp).background(TextPrimary))
                                    }
                                }
                                Text(
                                    text = "Description",
                                    color = if (selectedTab == 1) TextPrimary else TextSecondary,
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    modifier = Modifier.clickable { selectedTab = 1 }
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            if (selectedTab == 1) {
                                Text(
                                    text = detail?.description?.ifBlank { movie.description } ?: "No description available.",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    related.chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { rel ->
                                                PosterCard(
                                                    item = rel,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { onOpenMovie(rel) }
                                                )
                                            }
                                            repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                                Spacer(Modifier.weight(1f))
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

        // Floating gold Download pill (matches Raksha Bandhan screenshot)
        if (!isFullscreen && !isOffline && streams.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFFFDE68A))
                    .clickable { showDownloadSheet = true }
                    .padding(horizontal = 24.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Download", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Download Quality Picker Bottom Sheet (exact match to user's Download screenshots!)
    if (showDownloadSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var selectedStreamId by remember(streams) { mutableStateOf(streams.firstOrNull()?.id.orEmpty()) }
        ModalBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF121418)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Download", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { showDownloadSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                streams.distinctBy { it.resolutionValue }.forEach { st ->
                    val chosen = st.id == selectedStreamId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedStreamId = st.id }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (chosen) EmeraldAccent else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${st.resolution.ifBlank { st.format }} $title",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (st.resolutionValue >= 1080) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (st.resolutionValue >= 2160) "4K" else "FHD",
                                        color = Color.Black,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(GoldAccent)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            val infoLine = listOfNotNull(
                                st.sizeBytes.takeIf { it > 0L }?.let { formatBytes(it) },
                                st.durationSeconds.takeIf { it > 0L }?.let { formatDuration(it) },
                                st.format
                            ).joinToString(" | ")
                            Text(infoLine, color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrandGradient)
                        .clickable {
                            val chosen = streams.firstOrNull { it.id == selectedStreamId } ?: streams.firstOrNull()
                            if (chosen != null) {
                                DownloadStore.enqueue(activeSubjectId, title, posterUrl, chosen)
                                showDownloadSheet = false
                                onDownloadStarted()
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
