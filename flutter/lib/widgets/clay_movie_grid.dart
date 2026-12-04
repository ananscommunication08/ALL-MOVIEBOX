import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_movie_row.dart';
import 'clay_widgets.dart';

class ClayMovieGridSection extends StatelessWidget {
  const ClayMovieGridSection({
    super.key,
    required this.title,
    required this.items,
    required this.onMovieTap,
    this.hasMore = false,
    this.isLoadingMore = false,
    this.onLoadMore,
    this.subtitleBadge,
  });

  final String title;
  final List<MovieItem> items;
  final ValueChanged<MovieItem> onMovieTap;
  final bool hasMore;
  final bool isLoadingMore;
  final VoidCallback? onLoadMore;
  final String? subtitleBadge;

  @override
  Widget build(BuildContext context) {
    final screenWidth = MediaQuery.sizeOf(context).width;
    final columns = screenWidth >= 820 ? 5 : (screenWidth >= 560 ? 4 : 3);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 10),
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
                  style: const TextStyle(
                    color: ClayPalette.textPrimary,
                    fontSize: 16.5,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              ClayContainer(
                radius: 999,
                depth: 0.5,
                color: ClayPalette.claySurface,
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                child: Text(
                  subtitleBadge ?? '${items.length} loaded',
                  style: const TextStyle(
                    color: ClayPalette.textSecondary,
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ),
        GridView.builder(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: columns,
            mainAxisSpacing: 14,
            crossAxisSpacing: 12,
            childAspectRatio: 0.50,
          ),
          itemCount: items.length,
          itemBuilder: (context, index) {
            final movie = items[index];
            return ClayPortraitMovieCard(
              movie: movie,
              width: null,
              posterHeight: null,
              onTap: () => onMovieTap(movie),
            );
          },
        ),
        if (isLoadingMore)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 20),
            child: Center(
              child: CircularProgressIndicator(
                color: ClayPalette.movieBoxRed,
                strokeWidth: 3,
              ),
            ),
          )
        else if (hasMore && onLoadMore != null)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 16),
            child: Center(
              child: ClayPillChip(
                label: 'Load More Titles',
                icon: Icons.refresh_rounded,
                selected: true,
                onTap: onLoadMore!,
              ),
            ),
          ),
      ],
    );
  }
}
