package com.example.ui.music.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme

// Shared music accent tokens
val SaavnTeal = ClayPalette.Emerald
val DarkBackground = Color(0xFF0F172A)
val CardBackground = Color(0xFF1E293B)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

@Composable
fun MediaItemCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(120),
        label = "saavn_card_scale"
    )

    val (typeLabel, badgeColor, badgeIcon) = when (item.type) {
        MediaType.ALBUM -> Triple("Album", ClayPalette.Purple, Icons.Rounded.Album)
        MediaType.PLAYLIST -> Triple("Playlist", ClayPalette.Emerald, Icons.Rounded.QueueMusic)
        MediaType.ARTIST -> Triple("Artist", ClayPalette.CoralPinkDark, Icons.Rounded.Person)
        MediaType.SONG -> Triple("Song", ClayPalette.Blue, Icons.Rounded.MusicNote)
    }

    val imageUrl = item.getHighQualityImage()
    val request = remember(imageUrl, context) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(280, 280)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    val placeholderPainter = remember(clay.canvasDeep) { ColorPainter(clay.canvasDeep) }
    var isImageLoaded by remember(imageUrl) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(136.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (!isImageLoaded) Modifier.background(clay.surfaceElevated) else Modifier
                )
                .then(
                    if (isFocused) {
                        Modifier.border(2.5.dp, ClayPalette.Emerald, RoundedCornerShape(8.dp))
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = item.title,
                    contentScale = ContentScale.FillBounds,
                    placeholder = if (!isImageLoaded) placeholderPainter else null,
                    onSuccess = { isImageLoaded = true },
                    modifier = Modifier.fillMaxSize()
                )

                if (item.badge.isNotBlank()) {
                    val badgeBg = when (item.badge) {
                        "FREE HITS" -> ClayPalette.Emerald
                        "BHAKTI" -> ClayPalette.Gold
                        "90s RETRO" -> ClayPalette.CoralPinkDark
                        "POP HIT" -> ClayPalette.Cyan
                        "POP ALBUM", "ALBUM" -> ClayPalette.Purple
                        else -> badgeColor
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(badgeBg.copy(alpha = 0.92f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = item.badge,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.90f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = typeLabel,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        val cleanTitle = item.title.replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim()
        val rawSub = item.subtitle.replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim()
        val cleanSub = when {
            rawSub.isBlank() || rawSub == "{}" || rawSub.equals(cleanTitle, ignoreCase = true) -> typeLabel
            else -> rawSub
        }

        Text(
            text = cleanTitle.ifBlank { "Untitled" },
            color = if (isFocused) ClayPalette.Emerald else clay.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = cleanSub,
            color = clay.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
