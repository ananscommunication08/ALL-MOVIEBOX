package com.aistudio.moviebox.rust.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.moviebox.rust.data.MovieItem

val ObsidianBg = Color(0xFF0B0D10)
val ObsidianSurface = Color(0xFF15181E)
val ObsidianSurfaceHigh = Color(0xFF1C2027)
val ObsidianBorder = Color(0xFF232730)
val EmeraldAccent = Color(0xFF2EE6A6)
val CyanAccent = Color(0xFF22D3EE)
val GoldAccent = Color(0xFFF5C451)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF9CA3AF)
val TextMuted = Color(0xFF6B7280)

val BrandGradient = Brush.horizontalGradient(listOf(CyanAccent, EmeraldAccent))

private val MovieBoxColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF052016),
    secondary = CyanAccent,
    onSecondary = Color(0xFF061E24),
    tertiary = GoldAccent,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder
)

@Composable
fun MovieBoxRustTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MovieBoxColorScheme,
        content = content
    )
}

@Composable
fun PosterCard(
    item: MovieItem,
    showRank: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .width(114.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.69f)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurface)
        ) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.cornerBadge.isNotBlank()) {
                Text(
                    text = item.cornerBadge,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            if (showRank && item.rank in 1..10) {
                Text(
                    text = item.rank.toString(),
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp)
                        .offset(y = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
