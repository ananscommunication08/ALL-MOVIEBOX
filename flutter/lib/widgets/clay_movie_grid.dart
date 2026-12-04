import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_movie_row.dart';
import 'clay_widgets.dart';

class ClaySectionHeader extends StatelessWidget {
  const ClaySectionHeader({
    super.key,
    required this.title,
    this.padding = const EdgeInsets.fromLTRB(16, 14, 16, 10),
    this.onViewMoreTap,
    this.actionLabel = 'View More',
  });

  final String title;
  final EdgeInsetsGeometry padding;
  final VoidCallback? onViewMoreTap;
  final String actionLabel;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Padding(
      padding: padding,
      child: Row(
        children: [
          Container(
            width: 5,
            height: 20,
            decoration: ClayDecorations.crimsonOrb(radius: 99, depth: 0.4),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: clay.textPrimary,
                fontSize: 16.5,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
          if (onViewMoreTap != null) ...[
            const SizedBox(width: 8),
            ClayTapScale(
              onTap: onViewMoreTap,
              child: ClayContainer(
                radius: 999,
                depth: 0.55,
                color: clay.surfaceElevated,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 6,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      actionLabel,
                      style: const TextStyle(
                        color: ClayPalette.movieBoxRed,
                        fontSize: 11.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(width: 4),
                    const Icon(
                      Icons.arrow_forward_rounded,
                      size: 13,
                      color: ClayPalette.movieBoxRed,
                    ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class ClayMovieSliverGrid extends StatelessWidget {
  const ClayMovieSliverGrid({
    super.key,
    required this.items,
    required this.onMovieTap,
    this.isLandscape = false,
  });

  final List<MovieItem> items;
  final ValueChanged<MovieItem> onMovieTap;
  final bool isLandscape;

  @override
  Widget build(BuildContext context) {
    final screenWidth = MediaQuery.sizeOf(context).width;
    final int columns;
    final double childAspectRatio;

    if (isLandscape) {
      columns = screenWidth >= 820 ? 3 : 2;
      childAspectRatio = 1.30;
    } else {
      columns = screenWidth >= 820 ? 5 : (screenWidth >= 560 ? 4 : 3);
      childAspectRatio = 0.56;
    }

    return SliverPadding(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      sliver: SliverGrid(
        gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: columns,
          mainAxisSpacing: 12,
          crossAxisSpacing: 10,
          childAspectRatio: childAspectRatio,
        ),
        delegate: SliverChildBuilderDelegate(
          (context, index) {
            final movie = items[index];
            if (isLandscape) {
              return ClayLandscapeMovieCard(
                movie: movie,
                width: null,
                frameHeight: null,
                onTap: () => onMovieTap(movie),
              );
            }
            return ClayPortraitMovieCard(
              movie: movie,
              width: null,
              posterHeight: null,
              onTap: () => onMovieTap(movie),
            );
          },
          childCount: items.length,
        ),
      ),
    );
  }
}

class ClayGridLoadMoreSliver extends StatelessWidget {
  const ClayGridLoadMoreSliver({
    super.key,
    required this.isLoadingMore,
    required this.hasMore,
    this.onLoadMore,
    this.accentColor = ClayPalette.movieBoxRed,
  });

  final bool isLoadingMore;
  final bool hasMore;
  final VoidCallback? onLoadMore;
  final Color accentColor;

  @override
  Widget build(BuildContext context) {
    if (isLoadingMore) {
      return SliverToBoxAdapter(
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 22),
          child: Center(
            child: ClayContainer(
              width: 48,
              height: 48,
              radius: 999,
              depth: 0.75,
              padding: const EdgeInsets.all(11),
              child: CircularProgressIndicator(
                color: accentColor,
                strokeWidth: 2.8,
              ),
            ),
          ),
        ),
      );
    }

    if (hasMore && onLoadMore != null) {
      return SliverToBoxAdapter(
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 18),
          child: Center(
            child: ClayPillChip(
              label: 'Load More Titles',
              icon: Icons.refresh_rounded,
              selected: true,
              accentColor: accentColor,
              onTap: onLoadMore!,
            ),
          ),
        ),
      );
    }

    return const SliverToBoxAdapter(child: SizedBox(height: 28));
  }
}
