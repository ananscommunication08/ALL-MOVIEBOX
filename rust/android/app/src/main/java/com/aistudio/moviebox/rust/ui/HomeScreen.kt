package com.aistudio.moviebox.rust.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.moviebox.rust.R
import com.aistudio.moviebox.rust.RustBridge
import com.aistudio.moviebox.rust.data.HomeFeed
import com.aistudio.moviebox.rust.data.HomeSection
import com.aistudio.moviebox.rust.data.MovieItem

@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onOpenMovie: (MovieItem) -> Unit,
    onOpenCollection: (HomeSection) -> Unit
) {
    val topTabs = listOf("Trending", "Movie", "Series", "Anime")
    var selectedTab by remember { mutableStateOf("Trending") }
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf("") }
    var retryTick by remember { mutableStateOf(0) }

    LaunchedEffect(selectedTab, retryTick) {
        loading = true
        errorMsg = ""
        val res = RustBridge.fetchHome(selectedTab)
        res.onSuccess {
            feed = it
            loading = false
        }.onFailure {
            errorMsg = it.message ?: "Unable to load feed"
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Top logo + search pill matching user screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.splash_logo),
                contentDescription = "MovieBox",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurfaceHigh)
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Search movies, series, anime...",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Search",
                    color = EmeraldAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Top Category Tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            items(topTabs) { tab ->
                val active = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { selectedTab = tab }
                ) {
                    Text(
                        text = tab,
                        color = if (active) TextPrimary else TextSecondary,
                        fontSize = if (active) 17.sp else 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                    if (active) {
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(BrandGradient)
                        )
                    }
                }
            }
        }

        when {
            loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EmeraldAccent)
                }
            }
            errorMsg.isNotEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(errorMsg, color = TextSecondary, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { retryTick++ },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.Black)
                    ) {
                        Text("Retry", fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                val activeFeed = feed
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 90.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Hero Banner Carousel
                    if (activeFeed != null && activeFeed.banners.isNotEmpty()) {
                        item {
                            HeroCarousel(
                                banners = activeFeed.banners,
                                onPlay = onOpenMovie
                            )
                        }
                    }

                    // Sections
                    items(activeFeed?.sections.orEmpty(), key = { it.id }) { section ->
                        SectionBlock(
                            section = section,
                            onMovieClick = onOpenMovie,
                            onAllClick = { onOpenCollection(section) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCarousel(
    banners: List<MovieItem>,
    onPlay: (MovieItem) -> Unit
) {
    val hero = banners.first()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onPlay(hero) }
    ) {
        AsyncImage(
            model = hero.backdropUrl.ifBlank { hero.posterUrl },
            contentDescription = hero.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        1f to ObsidianBg.copy(alpha = 0.95f)
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = hero.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(46.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hero.title,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val meta = listOfNotNull(
                    hero.year.takeIf { it.isNotBlank() },
                    hero.genre.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                ).joinToString(" | ")
                Text(
                    text = meta.ifBlank { "HD • 4K Ready" },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BrandGradient)
                    .clickable { onPlay(hero) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.Black, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun SectionBlock(
    section: HomeSection,
    onMovieClick: (MovieItem) -> Unit,
    onAllClick: () -> Unit
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = section.title,
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.clickable(onClick = onAllClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("All", color = TextSecondary, fontSize = 13.sp)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }

        if (section.subTabs.size > 1) {
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(section.subTabs.indices.toList()) { idx ->
                    val label = section.subTabs[idx]
                    val active = idx == 0
                    Text(
                        text = label,
                        color = if (active) TextPrimary else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) ObsidianSurfaceHigh else ObsidianSurface)
                            .clickable(onClick = onAllClick)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(section.items, key = { "${section.id}_${it.id}" }) { item ->
                PosterCard(
                    item = item,
                    showRank = section.showRank,
                    onClick = { onMovieClick(item) }
                )
            }
        }
    }
}
