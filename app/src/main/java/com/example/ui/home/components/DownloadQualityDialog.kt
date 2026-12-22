package com.example.ui.home.components

import android.content.res.Configuration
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.download.MovieDownloadManager
import com.example.data.model.MovieStream
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCoralOrb
import com.example.ui.theme.clayPlayerWhiteTile
import com.example.ui.theme.clayPuffy

data class DownloadQualityOption(
    val qualityLabel: String,
    val resolution: String,
    val description: String,
    val estimatedSize: String,
    val stream: MovieStream?
)

/**
 * Claymorphism Quality & Episode Selection Dialog for downloading movies, TV series, or short reels.
 */
@Composable
fun DownloadQualityDialog(
    show: Boolean,
    movieTitle: String,
    currentDubLabel: String,
    availableStreams: List<MovieStream>,
    onDismissRequest: () -> Unit,
    onDownloadConfirmed: (quality: String, downloadUrl: String) -> Unit,
    modifier: Modifier = Modifier,
    isSeriesOrShorts: Boolean = false,
    availableSeasons: List<Int> = emptyList(),
    seasonEpisodesMap: Map<Int, List<Int>> = emptyMap(),
    currentSeason: Int = 1,
    currentEpisode: Int = 1,
    isShortsPlayer: Boolean = false,
    onBatchDownloadConfirmed: ((quality: String, downloadUrl: String, selectedEpisodes: List<Pair<Int, Int>>) -> Unit)? = null
) {
    if (!show) return

    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    val fgColor = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
    val secondaryColor = if (clay.isDark) clay.textSecondary else Color(0xFF564B7A)

    val qualityOptions = remember(availableStreams) {
        val list = mutableListOf<DownloadQualityOption>()
        if (availableStreams.isNotEmpty()) {
            availableStreams.forEach { stream ->
                val digits = stream.resolution.split(",").firstOrNull()?.filter { it.isDigit() }?.ifBlank { "720" } ?: "720"
                val (label, desc, defaultEst) = when {
                    digits.contains("2160") || digits.contains("4k") -> Triple("2160p", "4K Ultra HD (Highest Quality)", "1.8 GB")
                    digits.contains("1440") || digits.contains("2k") -> Triple("1440p", "2K Quad HD", "1.1 GB")
                    digits.contains("1080") -> Triple("1080p", "Full HD (High Quality)", "650 MB")
                    digits.contains("720") -> Triple("720p", "HD (Standard Recommended)", "380 MB")
                    digits.contains("480") -> Triple("480p", "SD (Data Saver)", "210 MB")
                    digits.contains("360") -> Triple("360p", "Low (Fast Download)", "120 MB")
                    else -> Triple("${digits}p", "Standard", "300 MB")
                }

                val sizeText = if (stream.size > 0) {
                    MovieDownloadManager.formatBytes(stream.size)
                } else {
                    "~$defaultEst"
                }

                if (list.none { it.qualityLabel == label }) {
                    list.add(
                        DownloadQualityOption(
                            qualityLabel = label,
                            resolution = stream.resolution,
                            description = desc,
                            estimatedSize = sizeText,
                            stream = stream
                        )
                    )
                }
            }
        }

        if (list.isEmpty()) {
            list.add(DownloadQualityOption("2160p", "2160", "4K Ultra HD (Highest Quality)", "~1.8 GB", null))
            list.add(DownloadQualityOption("1080p", "1080", "Full HD (High Quality)", "~650 MB", null))
            list.add(DownloadQualityOption("720p", "720", "HD (Standard Recommended)", "~380 MB", null))
            list.add(DownloadQualityOption("480p", "480", "SD (Data Saver)", "~210 MB", null))
        }
        list.sortedByDescending { opt ->
            opt.qualityLabel.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    var selectedOption by remember(qualityOptions) {
        mutableStateOf(qualityOptions.first())
    }

    var isGridMode by remember(isSeriesOrShorts) {
        mutableStateOf(isSeriesOrShorts)
    }

    val safeSeasons = remember(availableSeasons, seasonEpisodesMap, currentSeason) {
        val list = when {
            availableSeasons.isNotEmpty() -> availableSeasons.filter { it > 0 }
            seasonEpisodesMap.isNotEmpty() -> seasonEpisodesMap.keys.filter { it > 0 }.sorted()
            else -> listOf(currentSeason.coerceAtLeast(1))
        }
        if (list.isEmpty()) listOf(1) else list
    }

    var currentTabSeason by remember(safeSeasons, currentSeason) {
        mutableIntStateOf(
            if (safeSeasons.contains(currentSeason)) currentSeason else safeSeasons.first()
        )
    }

    val currentSeasonEpisodes = remember(currentTabSeason, seasonEpisodesMap) {
        seasonEpisodesMap[currentTabSeason].orEmpty()
    }

    var selectedEpisodes by remember(currentSeason, currentEpisode) {
        val defaultEp = if (currentEpisode > 0) currentEpisode else 1
        val defaultSeason = if (currentSeason > 0) currentSeason else 1
        mutableStateOf(setOf(Pair(defaultSeason, defaultEp)))
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenHeight = configuration.screenHeightDp.dp
    val screenWidth = configuration.screenWidthDp.dp
    val maxDialogHeight = (screenHeight - if (isLandscape) 20.dp else 48.dp).coerceAtLeast(260.dp)
    val maxDialogWidth = if (isLandscape) {
        minOf(580.dp, screenWidth - 32.dp)
    } else {
        if (isGridMode) 440.dp else 380.dp
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = sheetBg,
            shadowElevation = 18.dp,
            modifier = modifier
                .fillMaxWidth(if (isLandscape) 0.88f else 0.95f)
                .widthIn(max = maxDialogWidth)
                .heightIn(max = maxDialogHeight)
                .padding(horizontal = 6.dp)
                .testTag("download_quality_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = if (isLandscape) 10.dp else 16.dp,
                        bottom = if (isLandscape) 10.dp else 14.dp,
                        start = if (isLandscape) 14.dp else 16.dp,
                        end = if (isLandscape) 14.dp else 16.dp
                    )
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clayCoralOrb(radius = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = null,
                            tint = ClayPalette.PlayerPlum,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isGridMode) "Download Episodes" else "Download Quality",
                            color = fgColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentDubLabel.isNotBlank()) {
                                Text(
                                    text = "Audio: $currentDubLabel",
                                    color = ClayPalette.CoralPinkDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            if (isSeriesOrShorts && isGridMode) {
                                Text(
                                    text = "Batch Select",
                                    color = secondaryColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (isSeriesOrShorts) {
                        IconButton(
                            onClick = { isGridMode = !isGridMode },
                            modifier = Modifier
                                .size(38.dp)
                                .then(
                                    if (isGridMode) Modifier.clayCoralOrb(radius = 12.dp)
                                    else if (clay.isDark) Modifier.clayPuffy(clay, clay.surface, radius = 12.dp, depth = 0.65f)
                                    else Modifier.clayPlayerWhiteTile(radius = 12.dp)
                                )
                                .testTag("download_dialog_grid_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = "Toggle batch episode grid",
                                tint = if (isGridMode) ClayPalette.PlayerPlum else fgColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!isGridMode) {
                    // Single-item quality selector inside inset well
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(10.dp))
                            .background(wellBg)
                            .padding(8.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        qualityOptions.forEach { option ->
                            val isSelected = (selectedOption.qualityLabel == option.qualityLabel)
                            val tileModifier = if (isSelected) {
                                Modifier.clayCoralOrb(radius = 8.dp)
                            } else if (clay.isDark) {
                                Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.6f)
                            } else {
                                Modifier.clayPlayerWhiteTile(radius = 8.dp)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(tileModifier)
                                    .clickable { selectedOption = option }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = option.qualityLabel,
                                            color = if (isSelected) ClayPalette.PlayerPlum else fgColor,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = option.estimatedSize,
                                            color = if (isSelected) ClayPalette.PlayerPlum.copy(alpha = 0.85f) else ClayPalette.CoralPinkDark,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = option.description,
                                        color = if (isSelected) ClayPalette.PlayerPlum.copy(alpha = 0.78f) else secondaryColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 1. Quality Chips Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quality:",
                            color = secondaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(qualityOptions) { opt ->
                                val isOptSelected = opt.qualityLabel == selectedOption.qualityLabel
                                val chipMod = if (isOptSelected) {
                                    Modifier.clayCoralOrb(radius = 8.dp)
                                } else if (clay.isDark) {
                                    Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.6f)
                                } else {
                                    Modifier.clayPlayerWhiteTile(radius = 8.dp)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = chipMod
                                        .clickable { selectedOption = opt }
                                        .padding(horizontal = 10.dp, vertical = if (isLandscape) 4.dp else 6.dp)
                                ) {
                                    Text(
                                        text = opt.qualityLabel,
                                        color = if (isOptSelected) ClayPalette.PlayerPlum else fgColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = opt.estimatedSize,
                                        color = if (isOptSelected) ClayPalette.PlayerPlum.copy(alpha = 0.8f) else secondaryColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 8.dp))

                    // 2. Season Tabs Row (S01, S02...)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(safeSeasons) { sNum ->
                            val sLabel = "S" + sNum.toString().padStart(2, '0')
                            val isTabSelected = currentTabSeason == sNum
                            val tabMod = if (isTabSelected) {
                                Modifier.clayCoralOrb(radius = 6.dp)
                            } else if (clay.isDark) {
                                Modifier.clayPuffy(clay, clay.surface, radius = 6.dp, depth = 0.55f)
                            } else {
                                Modifier.clayPlayerWhiteTile(radius = 6.dp)
                            }
                            Box(
                                modifier = tabMod
                                    .clickable { currentTabSeason = sNum }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sLabel,
                                    fontSize = if (isLandscape) 12.5.sp else 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isTabSelected) ClayPalette.PlayerPlum else fgColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 8.dp))

                    // 3. Toolbar: Selection summary + Select All
                    val allCurrentSeasonSelected = currentSeasonEpisodes.isNotEmpty() && currentSeasonEpisodes.all { ep ->
                        selectedEpisodes.contains(currentTabSeason to ep)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (isLandscape) 2.dp else 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Selected: ${selectedEpisodes.size} ep",
                            color = secondaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        val selectAllMod = if (allCurrentSeasonSelected) {
                            Modifier.clayCoralOrb(radius = 10.dp)
                        } else if (clay.isDark) {
                            Modifier.clayPuffy(clay, clay.surface, radius = 10.dp, depth = 0.55f)
                        } else {
                            Modifier.clayPlayerWhiteTile(radius = 10.dp)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = selectAllMod
                                .clickable(enabled = currentSeasonEpisodes.isNotEmpty()) {
                                    val newSet = selectedEpisodes.toMutableSet()
                                    if (allCurrentSeasonSelected) {
                                        currentSeasonEpisodes.forEach { ep -> newSet.remove(currentTabSeason to ep) }
                                    } else {
                                        currentSeasonEpisodes.forEach { ep -> newSet.add(currentTabSeason to ep) }
                                    }
                                    selectedEpisodes = newSet
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("download_dialog_select_all")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                tint = if (allCurrentSeasonSelected) ClayPalette.PlayerPlum else fgColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (allCurrentSeasonSelected) "Deselect All" else "Select All",
                                color = if (allCurrentSeasonSelected) ClayPalette.PlayerPlum else fgColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // 4. Episode Grid inside Inset Well
                    if (currentSeasonEpisodes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(wellBg)
                                .testTag("download_episode_grid_empty"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No episodes available",
                                color = secondaryColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isLandscape) 8 else 6),
                        contentPadding = PaddingValues(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .background(wellBg)
                            .testTag("download_episode_grid")
                    ) {
                        items(currentSeasonEpisodes) { ep ->
                            val isEpSelected = selectedEpisodes.contains(currentTabSeason to ep)
                            val tileMod = if (isEpSelected) {
                                Modifier.clayCoralOrb(radius = 8.dp)
                            } else if (clay.isDark) {
                                Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.6f)
                            } else {
                                Modifier.clayPlayerWhiteTile(radius = 8.dp)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = tileMod
                                    .height(if (isLandscape) 38.dp else 44.dp)
                                    .clickable {
                                        val newSet = selectedEpisodes.toMutableSet()
                                        val key = currentTabSeason to ep
                                        if (newSet.contains(key)) {
                                            newSet.remove(key)
                                        } else {
                                            newSet.add(key)
                                        }
                                        selectedEpisodes = newSet
                                    }
                                    .testTag("episode_grid_item_${currentTabSeason}_$ep")
                            ) {
                                Text(
                                    text = ep.toString(),
                                    color = if (isEpSelected) ClayPalette.PlayerPlum else fgColor,
                                    fontSize = if (isLandscape) 13.sp else 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))

                // Bottom Buttons: CANCEL & OK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .then(
                                if (clay.isDark) Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.6f)
                                else Modifier.clayPlayerWhiteTile(radius = 8.dp)
                            )
                            .clickable(onClick = onDismissRequest)
                            .testTag("download_dialog_cancel"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCEL",
                            color = fgColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clayCoralOrb(radius = 8.dp)
                            .clickable {
                                val streamUrl = selectedOption.stream?.url
                                    ?: availableStreams.firstOrNull()?.url
                                    ?: ""
                                if (isGridMode) {
                                    val listToDownload = if (selectedEpisodes.isNotEmpty()) {
                                        selectedEpisodes.sortedWith(compareBy({ it.first }, { it.second }))
                                    } else {
                                        listOf(Pair(currentSeason, currentEpisode))
                                    }
                                    if (onBatchDownloadConfirmed != null) {
                                        onBatchDownloadConfirmed(selectedOption.qualityLabel, streamUrl, listToDownload)
                                    } else {
                                        onDownloadConfirmed(selectedOption.qualityLabel, streamUrl)
                                    }
                                } else {
                                    onDownloadConfirmed(selectedOption.qualityLabel, streamUrl)
                                }
                                onDismissRequest()
                            }
                            .testTag("download_dialog_ok"),
                        contentAlignment = Alignment.Center
                    ) {
                        val okText = when {
                            isGridMode && selectedEpisodes.size > 1 -> "OK (${selectedEpisodes.size})"
                            else -> "OK"
                        }
                        Text(
                            text = okText,
                            color = ClayPalette.PlayerPlum,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}
