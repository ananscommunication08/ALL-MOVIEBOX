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
    this.onViewMoreTap,
    this.isLandscape = false,
  });

  final CategorySection section;
  final ValueChanged<MovieItem> onMovieTap;
  final ValueChanged<CategorySection>? onViewMoreTap;
  final bool isLandscape;

  @override
  Widget build(BuildContext context) {
    if (section.items.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;
    final hasAnyTitle = section.items.any((m) => m.title.trim().isNotEmpty);
    final rowHeight = isLandscape
        ? (hasAnyTitle ? 156.0 : 134.0)
        : (hasAnyTitle ? 232.0 : 208.0);

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (section.title.trim().isNotEmpty)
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
                  if (onViewMoreTap != null)
                    ClayTapScale(
                      onTap: () => onViewMoreTap!(section),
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
              itemCount: section.items.length,
              separatorBuilder: (_, __) => const SizedBox(width: 12),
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

class _TransparentPosterFrame extends StatelessWidget {
  const _TransparentPosterFrame({
    required this.imageUrl,
    required this.memCacheWidth,
    required this.maxWidthDiskCache,
    required this.radius,
    required this.overlay,
    required this.fallbackIcon,
  });

  final String imageUrl;
  final int memCacheWidth;
  final int maxWidthDiskCache;
  final double radius;
  final Widget overlay;
  final Widget fallbackIcon;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final cleanUrl = imageUrl.trim();
    final hasImage = cleanUrl.isNotEmpty;

    return Container(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(radius),
        color: Colors.transparent,
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(radius),
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (hasImage)
              CachedNetworkImage(
                imageUrl: cleanUrl,
                memCacheWidth: memCacheWidth,
                maxWidthDiskCache: maxWidthDiskCache,
                fadeInDuration: Duration.zero,
                fadeOutDuration: Duration.zero,
                placeholderFadeInDuration: Duration.zero,
                filterQuality: FilterQuality.low,
                fit: BoxFit.cover,
                width: double.infinity,
                height: double.infinity,
                placeholder: (_, __) => ColoredBox(color: clay.canvasDeep),
                errorWidget: (_, __, ___) => Container(
                  color: clay.surfaceElevated,
                  child: fallbackIcon,
                ),
              )
            else
              Container(
                color: clay.surfaceElevated,
                child: fallbackIcon,
              ),
            overlay,
          ],
        ),
      ),
    );
  }
}

class ClayPortraitMovieCard extends StatelessWidget {
  const ClayPortraitMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 128,
    this.posterHeight = 192,
    this.rank,
    this.isCollectionTile = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? posterHeight;
  final int? rank;
  final bool isCollectionTile;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final hasTitle = movie.title.trim().isNotEmpty;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              if (posterHeight != null)
                SizedBox(
                  height: posterHeight,
                  width: double.infinity,
                  child: _buildPosterFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 2 / 3,
                  child: _buildPosterFrame(clay),
                ),
              if (hasTitle) ...[
                const SizedBox(height: 6),
                SizedBox(
                  width: double.infinity,
                  child: Text(
                    movie.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 12.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPosterFrame(ClayColors clay) {
    final languageBadge = isCollectionTile ? null : movie.movieLanguageBadge;
    final imageUrl =
        movie.coverUrl.isNotEmpty ? movie.coverUrl : movie.backdropUrl;

    return _TransparentPosterFrame(
      imageUrl: imageUrl,
      memCacheWidth: 260,
      maxWidthDiskCache: 280,
      radius: 6,
      fallbackIcon: Icon(
        Icons.movie_creation_outlined,
        color: clay.textMuted,
      ),
      overlay: Stack(
        fit: StackFit.expand,
        children: [
          if (rank != null)
            Positioned(
              top: 0,
              left: 0,
              child: _RankBadge(rank: rank!),
            ),
          if (languageBadge != null && languageBadge.isNotEmpty)
            Positioned(
              top: rank != null ? 24 : 6,
              left: 6,
              child: _MovieLanguageTag(language: languageBadge),
            ),
        ],
      ),
    );
  }
}

class ClayLandscapeMovieCard extends StatelessWidget {
  const ClayLandscapeMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 210,
    this.frameHeight = 118,
    this.isCollectionTile = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? frameHeight;
  final bool isCollectionTile;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final hasTitle = movie.title.trim().isNotEmpty;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              if (frameHeight != null)
                SizedBox(
                  height: frameHeight,
                  width: width ?? double.infinity,
                  child: _buildLandscapeFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 16 / 9,
                  child: _buildLandscapeFrame(clay),
                ),
              if (hasTitle) ...[
                const SizedBox(height: 6),
                SizedBox(
                  width: double.infinity,
                  child: Text(
                    movie.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 12.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildLandscapeFrame(ClayColors clay) {
    final languageBadge = isCollectionTile ? null : movie.movieLanguageBadge;
    final imageUrl =
        movie.backdropUrl.isNotEmpty ? movie.backdropUrl : movie.coverUrl;

    return _TransparentPosterFrame(
      imageUrl: imageUrl,
      memCacheWidth: 420,
      maxWidthDiskCache: 440,
      radius: 6,
      fallbackIcon: const SizedBox.shrink(),
      overlay: (languageBadge != null && languageBadge.isNotEmpty)
          ? Stack(
              fit: StackFit.expand,
              children: [
                Positioned(
                  top: 6,
                  left: 6,
                  child: _MovieLanguageTag(language: languageBadge),
                ),
              ],
            )
          : const SizedBox.shrink(),
    );
  }
}

class _RankBadge extends StatelessWidget {
  const _RankBadge({required this.rank});

  final int rank;

  @override
  Widget build(BuildContext context) {
    final Color bg;
    switch (rank) {
      case 1:
        bg = const Color(0xFFF59E0B);
      case 2:
        bg = const Color(0xFF94A3B8);
      case 3:
        bg = const Color(0xFFD97706);
      default:
        bg = const Color(0xCC18181B);
    }

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: const BorderRadius.only(bottomRight: Radius.circular(8)),
      ),
      child: Text(
        '#$rank',
        style: TextStyle(
          color: rank <= 2 ? Colors.black : Colors.white,
          fontSize: 10.5,
          fontWeight: FontWeight.w900,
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
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(5),
      ),
      child: Text(
        language,
        style: const TextStyle(
          color: ClayPalette.movieBoxRed,
          fontSize: 9.5,
          fontWeight: FontWeight.w800,
          shadows: [
            Shadow(color: Colors.black54, blurRadius: 3),
          ],
        ),
      ),
    );
  }
}
