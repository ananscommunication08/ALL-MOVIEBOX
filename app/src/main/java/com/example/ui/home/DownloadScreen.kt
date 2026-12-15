package com.example.ui.home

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.DownloadStatus
import com.example.data.download.DownloadTaskMediaType
import com.example.data.download.DownloadTaskUi
import com.example.data.download.MovieDownloadManager
import com.example.data.model.SaavnSongItem
import com.example.data.music.MusicPlayerManager
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer

@Composable
fun DownloadScreen(
    onBackClick: () -> Unit,
    onOpenOfflineTask: (DownloadTaskUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = ClayTheme.colors
    val downloadManager = remember { MovieDownloadManager.getInstance(context) }
    val musicPlayerManager = remember { MusicPlayerManager.getInstance(context) }

    val tasks by downloadManager.groupedTasks.collectAsState()

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("download_screen")
    ) {
        // Unified Top Bar matching Flutter DownloadsScreen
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
                modifier = Modifier.testTag("downloads_back_button")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Downloads",
                color = clay.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp
            )
        }

        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ClayContainer(
                    radius = 12.dp,
                    depth = 0.78f,
                    color = clay.surfaceElevated,
                    contentPadding = PaddingValues(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadForOffline,
                            contentDescription = null,
                            tint = clay.textMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No downloads yet",
                            color = clay.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap Download on any movie, series, or song to save it here for offline playback.",
                            color = clay.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 28.dp)
            ) {
                items(tasks, key = { it.groupId }) { task ->
                    DownloadTaskTile(
                        task = task,
                        onClick = {
                            if (task.status == DownloadStatus.COMPLETED) {
                                val song = task.musicSong
                                if (task.mediaType == DownloadTaskMediaType.MUSIC && song != null) {
                                    val saavnSong = SaavnSongItem(
                                        id = song.id,
                                        title = song.title,
                                        artist = song.artist,
                                        album = song.album,
                                        image = song.coverUrl,
                                        durationSec = song.durationSec,
                                        isDownloaded = true,
                                        localFilePath = song.localFilePath
                                    )
                                    musicPlayerManager.playSong(saavnSong, listOf(saavnSong))
                                    musicPlayerManager.openPlayer()
                                } else if (task.mediaType != DownloadTaskMediaType.MUSIC) {
                                    onOpenOfflineTask(task)
                                }
                            }
                        },
                        onPause = { downloadManager.pauseGroup(task.groupId) },
                        onResume = { downloadManager.resumeGroup(task.groupId) },
                        onDelete = { downloadManager.deleteGroup(task.groupId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskTile(
    task: DownloadTaskUi,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val clay = ClayTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    val (leadingIcon, leadingTint) = when (task.mediaType) {
        DownloadTaskMediaType.MUSIC -> Icons.Rounded.MusicNote to ClayPalette.Emerald
        DownloadTaskMediaType.SHORTS -> Icons.Rounded.AutoAwesomeMotion to ClayPalette.CoralPinkDark
        DownloadTaskMediaType.MOVIE, DownloadTaskMediaType.EPISODES -> Icons.Rounded.Movie to ClayPalette.MovieBoxRed
    }

    val statusText = when (task.status) {
        DownloadStatus.PENDING -> "Queued"
        DownloadStatus.DOWNLOADING -> if (task.totalCount > 1) {
            "Downloaded ${task.completedCount}/${task.totalCount} episodes"
        } else {
            "Downloading"
        }
        DownloadStatus.PAUSED -> "Paused"
        DownloadStatus.FAILED -> task.errorMessage?.ifBlank { "Failed" } ?: "Failed"
        DownloadStatus.COMPLETED -> if (task.totalCount > 1) {
            "Downloaded ${task.totalCount}/${task.totalCount} episodes"
        } else {
            "Downloaded"
        }
    }

    val statusColor = when (task.status) {
        DownloadStatus.PENDING -> clay.textSecondary
        DownloadStatus.DOWNLOADING -> ClayPalette.Purple
        DownloadStatus.PAUSED -> ClayPalette.Gold
        DownloadStatus.FAILED -> ClayPalette.MovieBoxRed
        DownloadStatus.COMPLETED -> ClayPalette.Emerald
    }

    val progressColor = when (task.status) {
        DownloadStatus.COMPLETED -> ClayPalette.Emerald
        DownloadStatus.FAILED -> ClayPalette.MovieBoxRed
        else -> ClayPalette.Purple
    }

    val leftStat = if (task.status == DownloadStatus.COMPLETED) {
        val finalSize = maxOf(task.downloadedBytes, task.totalBytes)
        if (finalSize > 0L) MovieDownloadManager.formatBytes(finalSize) else task.quality
    } else {
        val dl = MovieDownloadManager.formatBytes(task.downloadedBytes)
        val tot = if (task.totalBytes > 0L) MovieDownloadManager.formatBytes(task.totalBytes) else "..."
        "$dl / $tot"
    }

    val pctText = "${(task.progress.coerceIn(0f, 1f) * 100).toInt()}%"
    val rightStat = if (task.status == DownloadStatus.DOWNLOADING && task.speedFormatted.isNotBlank() && task.speedFormatted != pctText) {
        "${task.speedFormatted} • $pctText"
    } else {
        pctText
    }

    ClayContainer(
        radius = 10.dp,
        depth = 0.72f,
        color = clay.surfaceElevated,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = task.status == DownloadStatus.COMPLETED, onClick = onClick)
            .testTag("download_task_${task.groupId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = task.mediaType.name,
                tint = leadingTint,
                modifier = Modifier.size(28.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    color = clay.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(7.dp))

                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = progressColor,
                    trackColor = clay.canvasDeep
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = leftStat,
                        color = clay.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = rightStat,
                        color = clay.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("download_task_more_${task.groupId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Download options",
                        tint = clay.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(clay.surfaceElevated)
                ) {
                    if (task.mediaType != DownloadTaskMediaType.MUSIC) {
                        if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PENDING) {
                            DropdownMenuItem(
                                text = {
                                    Text("Pause", color = clay.textPrimary, fontWeight = FontWeight.Bold)
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Pause, contentDescription = null, tint = ClayPalette.Gold)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onPause()
                                }
                            )
                        } else if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                            DropdownMenuItem(
                                text = {
                                    Text("Resume", color = clay.textPrimary, fontWeight = FontWeight.Bold)
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ClayPalette.Emerald)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onResume()
                                }
                            )
                        }
                    }

                    DropdownMenuItem(
                        text = {
                            Text("Delete", color = ClayPalette.MovieBoxRed, fontWeight = FontWeight.Bold)
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ClayPalette.MovieBoxRed)
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}
