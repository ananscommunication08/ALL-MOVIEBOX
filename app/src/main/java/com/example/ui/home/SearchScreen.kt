package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.AppServer
import com.example.data.model.MovieBoxSearchTab
import com.example.data.model.MovieItem
import com.example.ui.home.components.MovieCard
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayShimmerBox
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCrimsonOrb
import com.example.ui.theme.clayInset
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    searchQuery: String,
    committedSearchQuery: String,
    searchSuggestions: List<String>,
    searchResults: List<MovieItem>,
    isSearchingSuggestions: Boolean,
    isSearchingMovies: Boolean,
    isMovieBoxSearchAutoLoading: Boolean = false,
    onQueryChanged: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onClearSearch: () -> Unit,
    onBackClick: () -> Unit,
    onMovieClick: (MovieItem) -> Unit,
    onLoadMore: () -> Unit = {},
    recentSearches: List<String> = emptyList(),
    onSelectRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    isMovieBoxServer: Boolean = false,
    selectedMovieBoxSearchTab: MovieBoxSearchTab = MovieBoxSearchTab.ALL,
    onSelectMovieBoxSearchTab: (MovieBoxSearchTab) -> Unit = {},
    isKukuTvServer: Boolean = false,
    kukuTvLanguages: List<com.example.data.api.KukuTvSearchLanguage> = emptyList(),
    selectedKukuTvLanguageId: String = "",
    onSelectKukuTvLanguage: (String) -> Unit = {},
    serverTitle: String = "",
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val clay = ClayTheme.colors
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    var showClearRecentDialog by remember { mutableStateOf(false) }

    val filteredResults = searchResults

    LaunchedEffect(gridState, filteredResults.size) {
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 6
        }.collect { isNearBottom ->
            if (isNearBottom) {
                onLoadMore()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (committedSearchQuery.isBlank() && searchQuery.isBlank()) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("search_page_screen")
    ) {
        // Clay Search Header matching Flutter _buildSearchHeader
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, end = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClayIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = {
                    focusManager.clearFocus()
                    onBackClick()
                },
                modifier = Modifier.testTag("search_back_button")
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Inset Clay TextField Pill
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clayInset(clay = clay, radius = 18.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = com.example.ui.theme.NunitoFontFamily,
                        color = clay.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    cursorBrush = SolidColor(ClayPalette.MovieBoxRed),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        onSubmitSearch(null)
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("search_input_field"),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (serverTitle.isNotBlank()) "Search $serverTitle..." else "Search movies, series, anime...",
                                color = clay.textMuted,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        innerTextField()
                    }
                )

                if (isSearchingSuggestions) {
                    CircularProgressIndicator(
                        color = ClayPalette.MovieBoxRed,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp)
                    )
                }

                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            onClearSearch()
                            try {
                                focusRequester.requestFocus()
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = clay.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Crimson Orb "Go" Button matching Flutter
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clayCrimsonOrb(radius = 15.dp)
                    .clickable {
                        focusManager.clearFocus()
                        onSubmitSearch(null)
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Go",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // KukuTV Colorful Language Filter Cards (every language always colored!)
        if (isKukuTvServer && kukuTvLanguages.isNotEmpty() && searchSuggestions.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kukutv_search_languages_row")
            ) {
                items(kukuTvLanguages.size, key = { idx -> "${kukuTvLanguages[idx].id}_$idx" }) { idx ->
                    val lang = kukuTvLanguages[idx]
                    val isSelected = selectedKukuTvLanguageId == lang.id
                    val langColor = Color(lang.colorHex)
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) langColor else langColor.copy(alpha = 0.22f)
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color.White.copy(alpha = 0.65f) else langColor.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectKukuTvLanguage(lang.id) }
                            .padding(horizontal = 14.dp)
                            .testTag("kukutv_lang_${lang.slug}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.title,
                            color = if (isSelected) Color.White else langColor,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
                        )
                    }
                }
            }
        }

        // MovieBox Search Filter Tabs
        if (isMovieBoxServer && committedSearchQuery.isNotBlank() && searchSuggestions.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("moviebox_search_tabs_row")
            ) {
                items(MovieBoxSearchTab.entries, key = { it.apiTabId }) { tab ->
                    ClayPillChip(
                        label = tab.label,
                        selected = selectedMovieBoxSearchTab == tab,
                        accentColor = ClayPalette.MovieBoxRed,
                        borderRadius = 8.dp,
                        onClick = { onSelectMovieBoxSearchTab(tab) },
                        modifier = Modifier
                            .focusable()
                            .testTag("search_tab_${tab.apiTabId.lowercase()}")
                    )
                }
            }
        }

        // Main Content Body
        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            when {
                // Live Suggestions Chip Wrap matching Flutter
                searchSuggestions.isNotEmpty() && searchQuery.isNotBlank() && !isSearchingMovies -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 24.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            searchSuggestions.forEachIndexed { index, suggestion ->
                                ClayPillChip(
                                    label = suggestion,
                                    selected = false,
                                    borderRadius = 8.dp,
                                    accentColor = ClayPalette.MovieBoxRed,
                                    onClick = {
                                        focusManager.clearFocus()
                                        onSubmitSearch(suggestion)
                                    },
                                    modifier = Modifier.testTag("suggestion_item_$index")
                                )
                            }
                        }
                    }
                }

                // Shimmer Grid Loading State matching Flutter
                isSearchingMovies -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(9) {
                            ClayShimmerBox(
                                radius = 8.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.56f)
                            )
                        }
                    }
                }

                // Search Results
                committedSearchQuery.isNotBlank() -> {
                    if (filteredResults.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ClayContainer(
                                radius = 14.dp,
                                depth = 0.8f,
                                color = clay.surfaceElevated,
                                contentPadding = PaddingValues(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.SearchOff,
                                        contentDescription = null,
                                        tint = ClayPalette.MovieBoxRed,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No results found for \"$committedSearchQuery\"",
                                        color = clay.textPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Try another tab, shorter keyword, or a different title.",
                                        color = clay.textSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            state = gridState,
                            contentPadding = PaddingValues(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 32.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                filteredResults,
                                key = { index, item ->
                                    if (item.id.isNotBlank()) "${item.id}_${item.source}_$index" else "${item.title}_$index"
                                }
                            ) { _, movie ->
                                MovieCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) },
                                    modifier = Modifier.fillMaxWidth(),
                                    useFixedDimension = false
                                )
                            }

                            if (isMovieBoxSearchAutoLoading) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    ClayGridLoadMoreFooter(
                                        isLoadingMore = true,
                                        hasMore = false,
                                        onLoadMore = null,
                                        accentColor = ClayPalette.MovieBoxRed
                                    )
                                }
                            }
                        }
                    }
                }

                // Recent Searches View matching Flutter
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 32.dp)
                    ) {
                        ClaySectionHeader(
                            title = "Recent Searches",
                            actionLabel = "Clear All",
                            onViewMoreClick = if (recentSearches.isNotEmpty()) {
                                { showClearRecentDialog = true }
                            } else {
                                null
                            },
                            padding = PaddingValues(bottom = 10.dp)
                        )

                        if (recentSearches.isEmpty()) {
                            Text(
                                text = "No recent searches yet.",
                                color = clay.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.forEach { query ->
                                    ClayPillChip(
                                        label = query,
                                        selected = false,
                                        borderRadius = 8.dp,
                                        accentColor = ClayPalette.MovieBoxRed,
                                        onClick = {
                                            focusManager.clearFocus()
                                            onSelectRecentSearch(query)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clay Clear Recent Dialog
        if (showClearRecentDialog) {
            Dialog(onDismissRequest = { showClearRecentDialog = false }) {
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
                            text = "Clear Recent Searches",
                            color = clay.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Do you want to clear all recent searches?",
                            color = clay.textSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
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
                                onClick = { showClearRecentDialog = false },
                                modifier = Modifier.weight(1f)
                            )
                            ClayPillChip(
                                label = "Yes",
                                selected = true,
                                accentColor = ClayPalette.MovieBoxRed,
                                borderRadius = 10.dp,
                                expand = true,
                                onClick = {
                                    showClearRecentDialog = false
                                    onClearRecentSearches()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
