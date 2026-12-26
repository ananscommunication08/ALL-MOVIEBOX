package com.example.ui.home.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.rounded.Crop169
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DubLanguage
import com.example.data.model.MovieStream
import com.example.data.model.SeasonInfo
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.clayCoralOrb
import com.example.ui.theme.clayPlayerWhiteTile
import com.example.ui.theme.clayPuffy
import kotlin.math.min
import kotlin.math.roundToLong

enum class VideoAspectMode(val label: String, val icon: ImageVector) {
    FIT("Fit", Icons.Rounded.FitScreen),
    FILL("Fill", Icons.Rounded.OpenInFull),
    STRETCH("Stretch", Icons.Rounded.SwapHoriz),
    ZOOM("Zoom", Icons.Rounded.ZoomIn),
    RATIO_16_9("16:9", Icons.Rounded.Crop169),
    RATIO_4_3("4:3", Icons.Rounded.CropLandscape)
}

fun MovieStream.clayDisplayLabel(): String {
    val clean = resolution.trim()
    val dimMatch = Regex("""(\d+)\s*[xX×]\s*(\d+)""").find(clean)
    val n = if (dimMatch != null) {
        val w = dimMatch.groupValues[1].toIntOrNull() ?: 0
        val h = dimMatch.groupValues[2].toIntOrNull() ?: 0
        if (w > 0 && h > 0) min(w, h) else maxOf(w, h)
    } else {
        Regex("""\d+""").find(clean)?.value?.toIntOrNull() ?: 0
    }
    if (n > 0) return "${n}p"
    if (clean.isEmpty() || clean.equals("auto", ignoreCase = true)) return "Auto"
    return clean
}

fun DubLanguage.clayDisplayName(): String {
    val clean = lanName.trim()
    if (clean.isNotEmpty() && !clean.equals("null", ignoreCase = true)) return clean
    val code = lanCode.trim().uppercase()
    if (code.isNotEmpty()) return code
    return if (original) "Original" else "Audio"
}

/**
 * Thin video seekbar matching Flutter ClayThinSeekBar:
 * - compact = true: mini-player seam bar (height 14.dp, track 3.5.dp, CoralPink active & thumb)
 * - compact = false: fullscreen & shorts bar (height 24.dp, track 2.5.dp, CoralPink track & crisp white thumb)
 */
@Composable
fun ClayThinSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekingChange: ((Boolean, Long) -> Unit)? = null,
    compact: Boolean = false,
    showThumb: Boolean = true,
    activeColor: Color = ClayPalette.CoralPink,
    inactiveColor: Color? = null,
    thumbColor: Color = if (compact) ClayPalette.CoralPink else Color.White,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val clampedPos = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else 0L
    val liveFraction = if (durationMs > 0L) (clampedPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val displayFraction = if (isDragging) dragFraction else liveFraction

    val trackHeight = if (compact) 3.5.dp else 2.5.dp
    val barHeight = if (compact) 14.dp else 24.dp
    val thumbRadius = if (showThumb) 5.5.dp else 0.dp
    val resolvedInactive = inactiveColor ?: if (compact) {
        if (clay.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.35f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .semantics { contentDescription = "Playback progress" }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs <= 0L || size.width <= 0) return@detectTapGestures
                    val pct = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val targetMs = (durationMs.toDouble() * pct).roundToLong().coerceIn(0L, durationMs)
                    onSeek(targetMs)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0L && size.width > 0) {
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val targetMs = (durationMs.toDouble() * dragFraction).roundToLong().coerceIn(0L, durationMs)
                            onSeekingChange?.invoke(true, targetMs)
                        }
                    },
                    onDragEnd = {
                        if (isDragging && durationMs > 0L) {
                            val targetMs = (durationMs.toDouble() * dragFraction).roundToLong().coerceIn(0L, durationMs)
                            onSeek(targetMs)
                        }
                        isDragging = false
                        onSeekingChange?.invoke(false, 0L)
                    },
                    onDragCancel = {
                        isDragging = false
                        onSeekingChange?.invoke(false, 0L)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (durationMs > 0L && size.width > 0) {
                            val pct = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            dragFraction = pct
                            val targetMs = (durationMs.toDouble() * pct).roundToLong().coerceIn(0L, durationMs)
                            onSeekingChange?.invoke(true, targetMs)
                        }
                    }
                )
            }
            .testTag(if (compact) "clay_thin_seekbar_compact" else "clay_thin_seekbar")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val centerY = size.height / 2f
            val rPx = thumbRadius.toPx()
            val usableStart = if (showThumb) rPx else 0f
            val usableEnd = (size.width - if (showThumb) rPx else 0f).coerceAtLeast(usableStart)
            val progressX = usableStart + ((usableEnd - usableStart) * displayFraction)
            val strokePx = trackHeight.toPx()

            drawLine(
                color = resolvedInactive,
                start = Offset(usableStart, centerY),
                end = Offset(usableEnd, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )

            if (progressX > usableStart) {
                drawLine(
                    color = activeColor,
                    start = Offset(usableStart, centerY),
                    end = Offset(progressX, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }

            if (showThumb) {
                if (!compact) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.24f),
                        radius = rPx + 1.dp.toPx(),
                        center = Offset(progressX, centerY + 0.5.dp.toPx())
                    )
                }
                drawCircle(
                    color = thumbColor,
                    radius = rPx,
                    center = Offset(progressX, centerY)
                )
            }
        }
    }
}

/**
 * Clay Episodes Picker matching Flutter ClayEpisodesPickerContent:
 * - Centered "Episodes" title (no X close icon, no count badge)
 * - Season tabs row if >1 season
 * - Zero-padded range tabs row (01-25, 26-50, ...) if episodes.size > pageSize
 * - Episode grid: crossAxisCount = 5 (42.dp height, 18.sp Black, 6.dp spacing/radius)
 *   or crossAxisCount = 25 in landscape (33.dp height, 12.sp Black, 4.dp spacing/radius)
 */
@Composable
fun ClayEpisodesPickerContent(
    seasons: List<SeasonInfo>,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    episodeNumbers: List<Int>,
    selectedEpisode: Int,
    onSelectEpisode: (Int) -> Unit,
    crossAxisCount: Int = 5,
    pageSize: Int = 25,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val titleColor = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
    var selectedRangeIndex by remember(selectedSeason, episodeNumbers.size, pageSize) {
        val idx = episodeNumbers.indexOf(selectedEpisode)
        mutableIntStateOf(if (episodeNumbers.size > pageSize && idx >= 0) idx / pageSize else 0)
    }

    LaunchedEffect(selectedEpisode, selectedSeason, episodeNumbers, pageSize) {
        if (episodeNumbers.size <= pageSize) {
            selectedRangeIndex = 0
        } else {
            val idx = episodeNumbers.indexOf(selectedEpisode)
            if (idx >= 0) {
                selectedRangeIndex = idx / pageSize
            }
        }
    }

    val total = episodeNumbers.size
    val showRangeTabs = total > pageSize
    val totalChunks = if (showRangeTabs) ((total + pageSize - 1) / pageSize).coerceAtLeast(1) else 1
    val safeChunk = selectedRangeIndex.coerceIn(0, (totalChunks - 1).coerceAtLeast(0))

    val visibleEpisodes = remember(episodeNumbers, showRangeTabs, safeChunk, pageSize) {
        if (showRangeTabs) {
            val start = safeChunk * pageSize
            val end = min(start + pageSize, total)
            if (start < end) episodeNumbers.subList(start, end) else emptyList()
        } else {
            episodeNumbers
        }
    }

    val isDenseRow = crossAxisCount >= 20
    val spacing = if (isDenseRow) 4.dp else 6.dp
    val tileRadius = if (isDenseRow) 4.dp else 6.dp
    val tileHeight = if (isDenseRow) 34.dp else 43.dp
    val tileFontSize = if (isDenseRow) 12.sp else 18.sp
    val rows = remember(visibleEpisodes, crossAxisCount) {
        if (visibleEpisodes.isEmpty()) emptyList() else visibleEpisodes.chunked(crossAxisCount)
    }

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Episodes",
                fontFamily = NunitoFontFamily,
                color = titleColor,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (seasons.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                items(seasons, key = { it.seasonNumber }) { season ->
                    val active = season.seasonNumber == selectedSeason
                    val fg = if (active) ClayPalette.PlayerPlum else titleColor
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .then(
                                when {
                                    active -> Modifier.clayCoralOrb(radius = 6.dp)
                                    clay.isDark -> Modifier.clayPuffy(clay, clay.surface, radius = 6.dp, depth = 0.6f)
                                    else -> Modifier.clayPlayerWhiteTile(radius = 6.dp)
                                }
                            )
                            .clickable(role = Role.Tab) { onSelectSeason(season.seasonNumber) }
                            .padding(horizontal = 14.dp)
                            .testTag("picker_season_${season.seasonNumber}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Season ${season.seasonNumber}",
                            fontFamily = NunitoFontFamily,
                            color = fg,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (showRangeTabs) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                items(totalChunks) { chunkIdx ->
                    val start = chunkIdx * pageSize
                    val end = min(start + pageSize, total)
                    val firstEp = episodeNumbers.getOrElse(start) { start + 1 }.toString().padStart(2, '0')
                    val lastEp = episodeNumbers.getOrElse(end - 1) { end }.toString().padStart(2, '0')
                    val label = "$firstEp-$lastEp"
                    val active = chunkIdx == safeChunk
                    val fg = if (active) ClayPalette.PlayerPlum else titleColor
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .then(
                                when {
                                    active -> Modifier.clayCoralOrb(radius = 6.dp)
                                    clay.isDark -> Modifier.clayPuffy(clay, clay.surface, radius = 6.dp, depth = 0.6f)
                                    else -> Modifier.clayPlayerWhiteTile(radius = 6.dp)
                                }
                            )
                            .clickable(role = Role.Tab) { selectedRangeIndex = chunkIdx }
                            .padding(horizontal = 12.dp)
                            .testTag("picker_range_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = NunitoFontFamily,
                            color = fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No episodes available",
                    fontFamily = NunitoFontFamily,
                    color = titleColor.copy(alpha = 0.72f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (isDenseRow) 120.dp else 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing)
            ) {
            rows.forEach { rowEps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    rowEps.forEach { ep ->
                        val active = ep == selectedEpisode
                        val fg = if (active) ClayPalette.PlayerPlum else titleColor
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(tileHeight)
                                .then(
                                    when {
                                        active -> Modifier.clayCoralOrb(radius = tileRadius)
                                        clay.isDark -> Modifier.clayPuffy(clay, clay.surface, radius = tileRadius, depth = 0.65f)
                                        else -> Modifier.clayPlayerWhiteTile(radius = tileRadius)
                                    }
                                )
                                .clickable { onSelectEpisode(ep) }
                                .testTag("episode_picker_item_$ep"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$ep",
                                fontFamily = NunitoFontFamily,
                                color = fg,
                                fontSize = tileFontSize,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                        }
                    }
                    val missing = crossAxisCount - rowEps.size
                    if (missing > 0) {
                        repeat(missing) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ClayInsetTabPair(
    leftLabel: String,
    rightLabel: String,
    activeIndex: Int,
    onChanged: (Int) -> Unit,
    leftIcon: ImageVector? = null,
    rightIcon: ImageVector? = null
) {
    val clay = ClayTheme.colors
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(wellBg)
            .padding(5.dp)
    ) {
        ClayTabPill(
            label = leftLabel,
            icon = leftIcon,
            active = activeIndex == 0,
            onClick = { onChanged(0) },
            modifier = Modifier.weight(1f)
        )
        ClayTabPill(
            label = rightLabel,
            icon = rightIcon,
            active = activeIndex == 1,
            onClick = { onChanged(1) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ClayTabPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val fg by animateColorAsState(
        targetValue = if (active) ClayPalette.PlayerPlum else if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum,
        label = "tab_fg"
    )
    Box(
        modifier = modifier
            .height(40.dp)
            .then(if (active) Modifier.clayCoralOrb(radius = 6.dp) else Modifier.clip(RoundedCornerShape(6.dp)))
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag("settings_tab_$label"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                fontFamily = NunitoFontFamily,
                color = fg,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ClayMultiRowEqualGrid(
    labels: List<String>,
    selectedIndex: Int,
    onTapIndex: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    val clay = ClayTheme.colors
    val perRow = if (labels.size <= 4) {
        labels.size
    } else {
        ((labels.size + 1) / 2).coerceIn(3, 5)
    }
    val rows = remember(labels, perRow) {
        labels.indices.chunked(perRow)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { rowIndices ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowIndices.forEach { idx ->
                    val active = idx == selectedIndex
                    val fg = if (active) ClayPalette.PlayerPlum else if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .then(if (active) Modifier.clayCoralOrb(radius = 6.dp) else Modifier.clip(RoundedCornerShape(6.dp)))
                            .clickable { onTapIndex(idx) }
                            .padding(horizontal = 4.dp)
                            .testTag("audio_option_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labels[idx],
                            fontFamily = NunitoFontFamily,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Inline Bottom Clay Settings Panel for Landscape Movie & Series Fullscreen Player.
 */
@Composable
fun ClayLandscapeSettingsPanel(
    qualityLabels: List<String>,
    selectedQualityIndex: Int,
    onSelectQualityIndex: (Int) -> Unit,
    dubLabels: List<String>,
    selectedDubIndex: Int,
    onSelectDubIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    var tabIndex by remember { mutableIntStateOf(0) }
    val safeQualities = qualityLabels.filter { it.isNotBlank() }
    val safeDubs = dubLabels.ifEmpty { listOf("Original") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .shadow(16.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(sheetBg)
            .clickable(enabled = false) {}
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("landscape_settings_panel")
    ) {
        ClayInsetTabPair(
            leftLabel = "Quality",
            leftIcon = Icons.Outlined.Hd,
            rightLabel = "Audio",
            rightIcon = Icons.AutoMirrored.Rounded.VolumeUp,
            activeIndex = tabIndex,
            onChanged = { tabIndex = it }
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(wellBg)
                .padding(5.dp)
        ) {
            if (tabIndex == 0) {
                if (safeQualities.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val emptyFg = if (clay.isDark) clay.textSecondary else ClayPalette.PlayerPlum.copy(alpha = 0.7f)
                        Text(
                            text = "No qualities available",
                            fontFamily = NunitoFontFamily,
                            color = emptyFg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    val scrollState = rememberScrollState()
                    val useScroll = safeQualities.size > 5
                    Row(
                        modifier = if (useScroll) Modifier.fillMaxWidth().horizontalScroll(scrollState) else Modifier.fillMaxWidth()
                    ) {
                        safeQualities.forEachIndexed { idx, label ->
                            val active = idx == selectedQualityIndex.coerceIn(0, safeQualities.lastIndex)
                            val fg = if (active) ClayPalette.PlayerPlum else if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
                            Box(
                                modifier = (if (useScroll) Modifier.width(84.dp) else Modifier.weight(1f))
                                    .height(42.dp)
                                    .then(if (active) Modifier.clayCoralOrb(radius = 6.dp) else Modifier.clip(RoundedCornerShape(6.dp)))
                                    .clickable { onSelectQualityIndex(idx) }
                                    .padding(horizontal = 4.dp)
                                    .testTag("quality_option_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = NunitoFontFamily,
                                    color = fg,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                ClayMultiRowEqualGrid(
                    labels = safeDubs,
                    selectedIndex = selectedDubIndex.coerceIn(0, safeDubs.lastIndex),
                    onTapIndex = onSelectDubIndex
                )
            }
        }
    }
}

/**
 * Inline Bottom Clay Aspect Ratio Panel for Landscape Movie & Series Fullscreen Player.
 */
@Composable
fun ClayLandscapeAspectPanel(
    activeMode: VideoAspectMode,
    onSelectMode: (VideoAspectMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    val titleColor = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .shadow(16.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(sheetBg)
            .clickable(enabled = false) {}
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("landscape_aspect_panel"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Aspect ratio",
            fontFamily = NunitoFontFamily,
            color = titleColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(wellBg)
                .padding(5.dp)
        ) {
            VideoAspectMode.entries.forEach { mode ->
                val selected = mode == activeMode
                val fg = if (selected) ClayPalette.PlayerPlum else titleColor
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .then(if (selected) Modifier.clayCoralOrb(radius = 6.dp) else Modifier.clip(RoundedCornerShape(6.dp)))
                        .clickable { onSelectMode(mode) }
                        .testTag("aspect_option_${mode.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        fontFamily = NunitoFontFamily,
                        color = fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Floating Bottom Clay Settings Sheet for Portrait Shorts Player.
 */
@Composable
fun ClayShortsSettingsSheet(
    qualityLabels: List<String>,
    selectedQualityIndex: Int,
    onSelectQualityIndex: (Int) -> Unit,
    dubLabels: List<String>,
    selectedDubIndex: Int,
    onSelectDubIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    val handleColor = if (clay.isDark) clay.textMuted.copy(alpha = 0.45f) else Color(0xFFB7AEDF)
    var tabIndex by remember { mutableIntStateOf(0) }
    val safeQualities = qualityLabels.filter { it.isNotBlank() }
    val safeDubs = dubLabels.ifEmpty { listOf("Original") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
            .shadow(24.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(sheetBg)
            .clickable(enabled = false) {}
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp)
            .testTag("shorts_settings_sheet"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(handleColor)
        )
        Spacer(modifier = Modifier.height(16.dp))
        ClayInsetTabPair(
            leftLabel = "Quality",
            leftIcon = Icons.Outlined.Hd,
            rightLabel = "Audio",
            rightIcon = Icons.AutoMirrored.Rounded.VolumeUp,
            activeIndex = tabIndex,
            onChanged = { tabIndex = it }
        )
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(wellBg)
                .padding(6.dp)
        ) {
            if (tabIndex == 0) {
                if (safeQualities.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val emptyFg = if (clay.isDark) clay.textSecondary else ClayPalette.PlayerPlum.copy(alpha = 0.7f)
                        Text(
                            text = "No qualities available",
                            fontFamily = NunitoFontFamily,
                            color = emptyFg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    ClayMultiRowEqualGrid(
                        labels = safeQualities,
                        selectedIndex = selectedQualityIndex.coerceIn(0, safeQualities.lastIndex),
                        onTapIndex = { idx ->
                            onSelectQualityIndex(idx)
                            onDismiss()
                        }
                    )
                }
            } else {
                ClayMultiRowEqualGrid(
                    labels = safeDubs,
                    selectedIndex = selectedDubIndex.coerceIn(0, safeDubs.lastIndex),
                    onTapIndex = { idx ->
                        onSelectDubIndex(idx)
                        onDismiss()
                    }
                )
            }
        }
    }
}

/**
 * Floating Bottom Aspect Ratio Sheet (3x2 grid with icons) for Portrait Shorts Player.
 */
@Composable
fun ClayShortsAspectSheet(
    activeMode: VideoAspectMode,
    onSelectMode: (VideoAspectMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val handleColor = if (clay.isDark) clay.textMuted.copy(alpha = 0.45f) else Color(0xFFB7AEDF)
    val titleColor = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
    val rows = remember { VideoAspectMode.entries.chunked(3) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
            .shadow(20.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(sheetBg)
            .clickable(enabled = false) {}
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp)
            .testTag("shorts_aspect_sheet"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(handleColor)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Aspect ratio",
            fontFamily = NunitoFontFamily,
            color = titleColor,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowModes.forEach { mode ->
                        val selected = mode == activeMode
                        val fg = if (selected) ClayPalette.PlayerPlum else titleColor
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.15f)
                                .then(
                                    when {
                                        selected -> Modifier.clayCoralOrb(radius = 8.dp)
                                        clay.isDark -> Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.75f)
                                        else -> Modifier.clayPlayerWhiteTile(radius = 8.dp)
                                    }
                                )
                                .clickable {
                                    onSelectMode(mode)
                                    onDismiss()
                                }
                                .testTag("shorts_aspect_${mode.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = mode.icon,
                                    contentDescription = mode.label,
                                    tint = fg,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = mode.label,
                                    fontFamily = NunitoFontFamily,
                                    color = fg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
