package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.WatchHistoryItem
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer

@Composable
fun WatchHistoryScreen(
    historyItems: List<WatchHistoryItem>,
    onBackClick: () -> Unit,
    onPlayItem: (WatchHistoryItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val clay = ClayTheme.colors
    var showClearAllDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<WatchHistoryItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("watch_history_screen")
    ) {
        // Clay Top Bar matching Flutter WatchHistoryScreen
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
                modifier = Modifier.testTag("history_back_button")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Watch History",
                color = clay.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.weight(1f)
            )
            if (historyItems.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showClearAllDialog = true }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("history_clear_all_button")
                ) {
                    Text(
                        text = "Clear All",
                        color = ClayPalette.MovieBoxRed,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        if (historyItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ClayContainer(
                    radius = 10.dp,
                    depth = 0.78f,
                    color = clay.surfaceElevated,
                    contentPadding = PaddingValues(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = clay.textMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No watch history yet",
                            color = clay.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Movies, series, dramas, and songs you play will show up here.",
                            color = clay.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = when {
                    maxWidth >= 820.dp -> 5
                    maxWidth >= 560.dp -> 4
                    else -> 3
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 14.dp, top = 6.dp, end = 14.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = historyItems,
                        key = { index, item -> "${item.id}_$index" }
                    ) { _, item ->
                        HistoryClayGridCard(
                            item = item,
                            onClick = { onPlayItem(item) },
                            onLongClick = { itemToDelete = item }
                        )
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        ClayConfirmDialog(
            title = "Clear Watch History",
            message = "Do you want to clear all watch history?",
            confirmLabel = "Yes",
            onDismiss = { showClearAllDialog = false },
            onConfirm = {
                showClearAllDialog = false
                onClearAll()
            }
        )
    }

    itemToDelete?.let { item ->
        ClayConfirmDialog(
            title = "Remove from Watch History",
            message = "Remove \"${item.title}\" from your watch history?",
            confirmLabel = "Remove",
            onDismiss = { itemToDelete = null },
            onConfirm = {
                onDeleteItem(item.id)
                itemToDelete = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryClayGridCard(
    item: WatchHistoryItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val context = LocalContext.current
    val imageUrl = item.coverUrl.ifBlank { item.backdropUrl }.trim()
    val isAudio = item.source.equals("jiosaavn", ignoreCase = true) ||
        item.source.startsWith("saavn", ignoreCase = true) ||
        item.subjectType == 6
    val request = remember(imageUrl, context) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(360, 520)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    val placeholderPainter = remember(clay.canvasDeep) { ColorPainter(clay.canvasDeep) }
    var isImageLoaded by remember(imageUrl) { mutableStateOf(false) }
    var hasImageError by remember(imageUrl) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("history_card_${item.movieId}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(6.dp))
                .then(
                    when {
                        isImageLoaded -> Modifier
                        imageUrl.isBlank() || hasImageError -> Modifier.background(clay.surfaceElevated)
                        else -> Modifier.background(clay.surface)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (imageUrl.isNotBlank() && !hasImageError) {
                AsyncImage(
                    model = request,
                    contentDescription = item.title,
                    contentScale = ContentScale.FillBounds,
                    placeholder = if (!isImageLoaded) placeholderPainter else null,
                    onSuccess = { isImageLoaded = true },
                    onError = { hasImageError = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(5.5.dp))
                )
            } else {
                Icon(
                    imageVector = if (isAudio) Icons.Rounded.MusicNote else Icons.Rounded.MovieCreation,
                    contentDescription = item.title,
                    tint = clay.textMuted,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            color = clay.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ClayConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val clay = ClayTheme.colors
    Dialog(onDismissRequest = onDismiss) {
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
                    text = title,
                    color = clay.textPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = message,
                    color = clay.textSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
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
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    ClayPillChip(
                        label = confirmLabel,
                        selected = true,
                        accentColor = ClayPalette.MovieBoxRed,
                        borderRadius = 10.dp,
                        expand = true,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
