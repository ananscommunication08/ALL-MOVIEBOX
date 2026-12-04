import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayMovieRow extends StatelessWidget {
  const ClayMovieRow({
    super.key,
    required this.section,
    required this.onMovieTap,
    required this.onViewMoreTap,
    this.isLandscape = false,
  });

  final CategorySection section;
  final ValueChanged<MovieItem> onMovieTap;
  final ValueChanged<CategorySection> onViewMoreTap;
  final bool isLandscape;

  @override
  Widget build(BuildContext context) {
    if (section.items.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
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
                    section.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 16.5,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                ClayTapScale(
                  onTap: () => onViewMoreTap(section),
                  child: ClayContainer(
                    radius: 999,
                    depth: 0.55,
                    color: clay.surfaceElevated,
                    padding: const EdgeInsets.symmetric(
                        horizontal: 12, vertical: 6),
                    child: const Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          'View More',
                          style: TextStyle(
                            color: ClayPalette.movieBoxRed,
                            fontSize: 11.5,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        SizedBox(width: 4),
                        Icon(
                          Icons.arrow_forward_rounded,
                          size: 13,
                          color: ClayPalette.movieBoxRed,
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
          SizedBox(
            height: isLandscape ? 168 : 236,
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              scrollDirection: Axis.horizontal,
              cacheExtent: 550,
              itemCount: section.items.length,
              separatorBuilder: (_, __) => const SizedBox(width: 14),
              itemBuilder: (context, index) {
                final movie = section.items[index];
                if (isLandscape) {
                  return ClayLandscapeMovieCard(
                    movie: movie,
                    onTap: () => onMovieTap(movie),
                  );
                }
                return ClayPortraitMovieCard(
                  movie: movie,
                  onTap: () => onMovieTap(movie),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

class ClayPortraitMovieCard extends StatelessWidget {
  const ClayPortraitMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 134,
    this.posterHeight = 192,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? posterHeight;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (posterHeight != null)
                SizedBox(
                  height: posterHeight,
                  width: double.infinity,
                  child: _buildPosterFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 0.68,
                  child: _buildPosterFrame(clay),
                ),
              const SizedBox(height: 7),
              Text(
                movie.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 12.5,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPosterFrame(ClayColors clay) {
    final languageBadge = movie.movieLanguageBadge;
    return ClayContainer(
      radius: 18,
      depth: 0.85,
      color: clay.surface,
      padding: const EdgeInsets.all(4),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(14),
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty)
              CachedNetworkImage(
                imageUrl: movie.coverUrl.isNotEmpty
                    ? movie.coverUrl
                    : movie.backdropUrl,
                memCacheWidth: 360,
                fadeInDuration: const Duration(milliseconds: 140),
                fit: BoxFit.cover,
                placeholder: (_, __) => Container(color: clay.canvasDeep),
                errorWidget: (_, __, ___) => Container(
                  color: clay.surfaceElevated,
                  child: Icon(
                    Icons.movie_creation_outlined,
                    color: clay.textMuted,
                  ),
                ),
              )
            else
              Container(
                color: clay.surfaceElevated,
                child: Icon(
                  Icons.movie_creation_outlined,
                  color: clay.textMuted,
                ),
              ),
            if (languageBadge != null && languageBadge.isNotEmpty)
              Positioned(
                top: 6,
                left: 6,
                child: _MovieLanguageTag(language: languageBadge),
              ),
          ],
        ),
      ),
    );
  }
}

class ClayLandscapeMovieCard extends StatelessWidget {
  const ClayLandscapeMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 214,
    this.frameHeight = 122,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? frameHeight;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (frameHeight != null)
                SizedBox(
                  height: frameHeight,
                  width: width ?? double.infinity,
                  child: _buildLandscapeFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 16 / 9.5,
                  child: _buildLandscapeFrame(clay),
                ),
              const SizedBox(height: 7),
              Text(
                movie.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 12.5,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildLandscapeFrame(ClayColors clay) {
    final languageBadge = movie.movieLanguageBadge;
    return ClayContainer(
      radius: 18,
      depth: 0.85,
      color: clay.surface,
      padding: const EdgeInsets.all(4),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(14),
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (movie.backdropUrl.isNotEmpty || movie.coverUrl.isNotEmpty)
              CachedNetworkImage(
                imageUrl: movie.backdropUrl.isNotEmpty
                    ? movie.backdropUrl
                    : movie.coverUrl,
                memCacheWidth: 520,
                fadeInDuration: const Duration(milliseconds: 140),
                fit: BoxFit.cover,
                placeholder: (_, __) => Container(color: clay.canvasDeep),
                errorWidget: (_, __, ___) =>
                    Container(color: clay.surfaceElevated),
              )
            else
              Container(color: clay.surfaceElevated),
            Center(
              child: Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: Colors.black.withValues(alpha: 0.62),
                  border: Border.all(
                    color: Colors.white.withValues(alpha: 0.32),
                  ),
                ),
                child: const Icon(
                  Icons.play_arrow_rounded,
                  color: Colors.white,
                  size: 22,
                ),
              ),
            ),
            if (languageBadge != null && languageBadge.isNotEmpty)
              Positioned(
                top: 6,
                left: 6,
                child: _MovieLanguageTag(language: languageBadge),
              ),
          ],
        ),
      ),
    );
  }
}

class _MovieLanguageTag extends StatelessWidget {
  const _MovieLanguageTag({required this.language});

  final String language;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
      decoration: BoxDecoration(
        color: clay.badgeFill,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(
          color: ClayPalette.movieBoxRed.withValues(alpha: 0.45),
          width: 0.9,
        ),
        boxShadow: [
          BoxShadow(
            color: clay.deepShadow,
            offset: const Offset(1.5, 2),
            blurRadius: 4,
          ),
        ],
      ),
      child: Text(
        language,
        style: TextStyle(
          color: clay.badgeText,
          fontSize: 9.5,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }
}
