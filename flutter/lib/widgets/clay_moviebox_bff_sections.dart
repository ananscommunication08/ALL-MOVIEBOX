import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import '../theme/clay_theme.dart';
import 'clay_movie_row.dart';
import 'clay_widgets.dart';

class ClayMobileTabSwitcher extends StatelessWidget {
  const ClayMobileTabSwitcher({
    super.key,
    required this.activeTab,
    required this.onSelectTab,
  });

  final MovieBoxBffTab activeTab;
  final ValueChanged<MovieBoxBffTab> onSelectTab;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 50,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.fromLTRB(16, 6, 16, 8),
        itemCount: MovieBoxBffTab.values.length,
        separatorBuilder: (_, __) => const SizedBox(width: 8),
        itemBuilder: (context, idx) {
          final tab = MovieBoxBffTab.values[idx];
          return ClayPillChip(
            label: tab.label,
            selected: tab == activeTab,
            accentColor: ClayPalette.movieBoxRed,
            borderRadius: 6,
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 7),
            onTap: () => onSelectTab(tab),
          );
        },
      ),
    );
  }
}

class ClayMultiTabRankingSection extends StatelessWidget {
  const ClayMultiTabRankingSection({
    super.key,
    required this.ranking,
    required this.activeCategoryId,
    required this.items,
    required this.isLoadingSubTab,
    required this.onSelectSubTab,
    required this.onAllTap,
    required this.onMovieTap,
  });

  final MultiTabRankingBlock ranking;
  final String activeCategoryId;
  final List<MovieItem> items;
  final bool isLoadingSubTab;
  final ValueChanged<MultiTabRankingSubTab> onSelectSubTab;
  final VoidCallback onAllTap;
  final ValueChanged<MovieItem> onMovieTap;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final hasAnyTitle = items.any((m) => m.title.trim().isNotEmpty);

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (ranking.title.trim().isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              child: Row(
                children: [
                  Container(
                    width: 5,
                    height: 20,
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(99),
                      color: ClayPalette.gold,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      ranking.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 16.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  if (ranking.hasAllDestination)
                    ClayTapScale(
                      onTap: onAllTap,
                      child: const Padding(
                        padding: EdgeInsets.symmetric(horizontal: 6, vertical: 8),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              'All',
                              style: TextStyle(
                                color: ClayPalette.movieBoxRed,
                                fontSize: 13,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            SizedBox(width: 2),
                            Icon(
                              Icons.chevron_right_rounded,
                              color: ClayPalette.movieBoxRed,
                              size: 17,
                            ),
                          ],
                        ),
                      ),
                    ),
                ],
              ),
            ),
          if (ranking.tabs.length > 1)
            SizedBox(
              height: 44,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                itemCount: ranking.tabs.length,
                separatorBuilder: (_, __) => const SizedBox(width: 8),
                itemBuilder: (context, idx) {
                  final subTab = ranking.tabs[idx];
                  final selected = subTab.categoryId == activeCategoryId;
                  return ClayPillChip(
                    label: subTab.title,
                    selected: selected,
                    accentColor: ClayPalette.movieBoxRed,
                    borderRadius: 6,
                    padding:
                        const EdgeInsets.symmetric(horizontal: 13, vertical: 6),
                    onTap: () => onSelectSubTab(subTab),
                  );
                },
              ),
            ),
          if (isLoadingSubTab)
            const SizedBox(
              height: 208,
              child: Center(
                child: CircularProgressIndicator(
                  color: ClayPalette.movieBoxRed,
                  strokeWidth: 2.5,
                ),
              ),
            )
          else if (items.isNotEmpty)
            SizedBox(
              height: hasAnyTitle ? 232 : 208,
              child: ListView.separated(
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                scrollDirection: Axis.horizontal,
                cacheExtent: 220,
                itemCount: items.length,
                separatorBuilder: (_, __) => const SizedBox(width: 12),
                itemBuilder: (context, idx) {
                  final movie = items[idx];
                  final isUntitledViewMoreCard =
                      movie.title.trim().isEmpty && idx == items.length - 1;
                  return ClayPortraitMovieCard(
                    movie: movie,
                    isCollectionTile: isUntitledViewMoreCard,
                    onTap: isUntitledViewMoreCard
                        ? onAllTap
                        : () => onMovieTap(movie),
                  );
                },
              ),
            ),
        ],
      ),
    );
  }
}

class ClayCustomCollectionRow extends StatelessWidget {
  const ClayCustomCollectionRow({
    super.key,
    required this.block,
    required this.onItemTap,
    this.onViewMoreTap,
  });

  final CustomGridBlock block;
  final ValueChanged<CustomCollectionItem> onItemTap;
  final VoidCallback? onViewMoreTap;

  @override
  Widget build(BuildContext context) {
    final visibleItems =
        block.items.where((it) => it.imageUrl.trim().isNotEmpty).toList();
    if (visibleItems.isEmpty) return const SizedBox.shrink();

    final clay = context.clay;
    final withDims =
        visibleItems.where((it) => it.imageWidth > 0 && it.imageHeight > 0).toList();
    final isLandscape = withDims.isNotEmpty &&
        withDims.where((it) => it.imageWidth > it.imageHeight).length * 2 >=
            withDims.length;
    final hasAnyTitle = visibleItems.any((it) => it.title.trim().isNotEmpty);
    final rowHeight = isLandscape
        ? (hasAnyTitle ? 156.0 : 134.0)
        : (hasAnyTitle ? 232.0 : 208.0);

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (block.title.trim().isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              child: Row(
                children: [
                  Container(
                    width: 5,
                    height: 20,
                    decoration: ClayDecorations.crimsonOrb(
                      radius: 99,
                      depth: 0.4,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      block.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 16.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  if (onViewMoreTap != null)
                    ClayTapScale(
                      onTap: onViewMoreTap,
                      child: const Padding(
                        padding:
                            EdgeInsets.symmetric(horizontal: 6, vertical: 10),
                        child: Text(
                          'View More',
                          style: TextStyle(
                            color: ClayPalette.movieBoxRed,
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          SizedBox(
            height: rowHeight,
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              scrollDirection: Axis.horizontal,
              cacheExtent: 220,
              itemCount: visibleItems.length,
              separatorBuilder: (_, __) => const SizedBox(width: 12),
              itemBuilder: (context, idx) {
                final item = visibleItems[idx];
                final isArtworkTile =
                    item.subject == null || item.title.trim().isEmpty;
                final cardMovie = item.subject != null
                    ? MovieItem(
                        id: item.subject!.id,
                        title: item.title,
                        description: item.subject!.description,
                        coverUrl: item.imageUrl.isNotEmpty
                            ? item.imageUrl
                            : item.subject!.coverUrl,
                        backdropUrl: item.imageUrl.isNotEmpty
                            ? item.imageUrl
                            : item.subject!.backdropUrl,
                        rating: item.subject!.rating,
                        releaseDate: item.subject!.releaseDate,
                        releaseYear: item.subject!.releaseYear,
                        genre: item.subject!.genre,
                        country: item.subject!.country,
                        corner: item.subject!.corner,
                        duration: item.subject!.duration,
                        isShort: item.subject!.isShort,
                        detailPath: item.subject!.detailPath,
                        directUrl: item.subject!.directUrl,
                        source: item.subject!.source,
                        uploadBy: item.subject!.uploadBy,
                        coverWidth: item.subject!.coverWidth > 0
                            ? item.subject!.coverWidth
                            : item.imageWidth,
                        coverHeight: item.subject!.coverHeight > 0
                            ? item.subject!.coverHeight
                            : item.imageHeight,
                        totalEpisodes: item.subject!.totalEpisodes,
                        isSeries: item.subject!.isSeries,
                        subjectType: item.subject!.subjectType,
                        dubs: item.subject!.dubs,
                        language: item.subject!.language,
                        deepLink: item.deepLink.isNotEmpty
                            ? item.deepLink
                            : item.subject!.deepLink,
                      )
                    : MovieItem(
                        id: item.id,
                        title: item.title,
                        coverUrl: item.imageUrl,
                        backdropUrl: item.imageUrl,
                        deepLink: item.deepLink,
                        coverWidth: item.imageWidth,
                        coverHeight: item.imageHeight,
                      );

                if (isLandscape) {
                  return ClayLandscapeMovieCard(
                    movie: cardMovie,
                    isCollectionTile: isArtworkTile,
                    onTap: () => onItemTap(item),
                  );
                }
                return ClayPortraitMovieCard(
                  movie: cardMovie,
                  isCollectionTile: isArtworkTile,
                  onTap: () => onItemTap(item),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
