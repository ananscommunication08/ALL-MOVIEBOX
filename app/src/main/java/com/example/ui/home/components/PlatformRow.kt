package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PlatformItem
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayPastelPill
import com.example.ui.theme.clayPuffy

@Composable
fun PlatformRow(
    platforms: List<PlatformItem>,
    selectedPlatform: String?,
    onPlatformSelected: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (platforms.isEmpty()) return
    val clay = ClayTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Streaming Hubs",
                color = clay.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.weight(1f))
            if (selectedPlatform != null) {
                Text(
                    text = "Clear",
                    color = ClayPalette.MovieBoxRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onPlatformSelected(null) }
                        .padding(4.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(platforms, key = { it.name }) { platform ->
                val isSelected = selectedPlatform == platform.name
                PlatformPill(
                    platform = platform,
                    isSelected = isSelected,
                    onClick = { onPlatformSelected(platform.name) }
                )
            }
        }
    }
}

@Composable
fun PlatformPill(
    platform: PlatformItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val clay = ClayTheme.colors
    val brandColor = getPlatformColor(platform.name)
    val pillModifier = if (isSelected) {
        Modifier.clayPastelPill(clay = clay, pastelColor = brandColor, radius = 12.dp, depth = 0.85f)
    } else {
        Modifier.clayPuffy(clay = clay, color = clay.surface, radius = 12.dp, depth = 0.75f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = pillModifier
            .height(38.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag("platform_pill_${platform.name}")
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isSelected) Color.White else brandColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = platform.name,
            color = if (isSelected) Color.White else clay.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun getPlatformColor(name: String): Color {
    return when (name.lowercase()) {
        "netflix" -> Color(0xFFE50914)
        "primevideo" -> Color(0xFF00A8E1)
        "disney" -> Color(0xFF113CCF)
        "appletv" -> Color(0xFF7D8285)
        "hulu" -> Color(0xFF14B866)
        "viu" -> Color(0xFFCC9900)
        "zee5" -> Color(0xFF8230C6)
        "vivamax" -> Color(0xFFFF5722)
        "hoichoi" -> Color(0xFFFF1744)
        "showmax" -> Color(0xFF00B0FF)
        else -> Color(0xFF6366F1)
    }
}
