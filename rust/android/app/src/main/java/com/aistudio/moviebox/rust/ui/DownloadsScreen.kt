package com.aistudio.moviebox.rust.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.moviebox.rust.data.DownloadStore
import com.aistudio.moviebox.rust.data.SavedDownload
import com.aistudio.moviebox.rust.data.formatBytes

@Composable
fun DownloadsScreen(
    onPlayOffline: (SavedDownload) -> Unit
) {
    val items by DownloadStore.items.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Text(
            text = "Downloads",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No downloads yet", color = TextSecondary, fontSize = 15.sp)
                    Text("Lossless Rust downloads play smoothly offline in Media3.", color = TextMuted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { item ->
                    val progress = if (item.totalBytes > 0L) {
                        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else if (item.state == "completed") 1f else 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .clickable(enabled = item.state == "completed") { onPlayOffline(item) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(64.dp)
                                .height(86.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianSurfaceHigh)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            val statusText = when (item.state) {
                                "completed" -> "Ready to play offline • ${item.resolution}"
                                "paused" -> "Paused • ${(progress * 100).toInt()}%"
                                "failed" -> item.error.ifBlank { "Download failed" }
                                else -> "Downloading • ${formatBytes(item.speedBytesPerSec)}/s"
                            }
                            Text(
                                text = statusText,
                                color = when (item.state) {
                                    "completed" -> EmeraldAccent
                                    "failed" -> GoldAccent
                                    else -> TextSecondary
                                },
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                color = EmeraldAccent,
                                trackColor = ObsidianBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        if (item.state == "completed") {
                            IconButton(onClick = { onPlayOffline(item) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = EmeraldAccent)
                            }
                        } else if (item.state == "downloading") {
                            IconButton(onClick = { DownloadStore.pause(item.id) }) {
                                Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = TextPrimary)
                            }
                        } else {
                            IconButton(onClick = { DownloadStore.resume(item) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = EmeraldAccent)
                            }
                        }
                        IconButton(onClick = { DownloadStore.delete(item.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
