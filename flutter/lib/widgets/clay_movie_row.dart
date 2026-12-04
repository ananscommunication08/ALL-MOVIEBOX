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
    final isShortSection = section.isHotShortTvSection;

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
            height: isLandscape ? 190 : (isShortSection ? 270 : 254),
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
                    forceShortsTag: isShortSection,
                    onTap: () => onMovieTap(movie),
                  );
                }
                return ClayPortraitMovieCard(
                  movie: movie,
                  forceShortsTag: isShortSection,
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
    this.posterHeight = 194,
    this.forceShortsTag = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? posterHeight;
  final bool forceShortsTag;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final effectiveInfo = forceShortsTag
        ? SubjectTypeInfo.from(code: 7)
        : movie.subjectTypeInfo;
    final primaryGenre = movie.genre
        .split(',')
        .firstWhere((e) => e.trim().isNotEmpty, orElse: () => '')
        .trim();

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
                  child: _buildPosterFrame(context, clay, effectiveInfo),
                )
              else
                AspectRatio(
                  aspectRatio: 0.68,
                  child: _buildPosterFrame(context, clay, effectiveInfo),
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
              const SizedBox(height: 2),
              Row(
                children: [
                  Icon(
                    effectiveInfo.icon,
                    size: 11.5,
                    color: effectiveInfo.primaryColor,
                  ),
                  const SizedBox(width: 4),
                  if (movie.releaseYear.isNotEmpty)
                    Text(
                      movie.releaseYear,
                      style: TextStyle(
                        color: clay.textMuted,
                        fontSize: 10.5,
                      ),
                    ),
                  if (movie.releaseYear.isNotEmpty && primaryGenre.isNotEmpty)
                    Text(
                      ' • ',
                      style: TextStyle(color: clay.textMuted, fontSize: 10),
                    ),
                  if (primaryGenre.isNotEmpty)
                    Expanded(
                      child: Text(
                        primaryGenre,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: clay.textSecondary,
                          fontSize: 10.5,
                        ),
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPosterFrame(
    BuildContext context,
    ClayColors clay,
    SubjectTypeInfo info,
  ) {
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
            CachedNetworkImage(
              imageUrl:
                  movie.coverUrl.isNotEmpty ? movie.coverUrl : movie.backdropUrl,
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
            ),
            if (movie.corner.isNotEmpty)
              Positioned(
                top: 5,
                left: 5,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                      horizontal: 6, vertical: 2.5),
                  decoration: ClayDecorations.crimsonOrb(radius: 8, depth: 0.4),
                  child: Text(
                    movie.corner.length > 9
                        ? movie.corner.substring(0, 9).toUpperCase()
                        : movie.corner.toUpperCase(),
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 8.5,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
              ),
            if (movie.rating.isNotEmpty && movie.rating != '0')
              Positioned(
                top: 5,
                right: 5,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                      horizontal: 5.5, vertical: 2.5),
                  decoration: BoxDecoration(
                    color: clay.badgeFill,
                    borderRadius: BorderRadius.circular(8),
                    border: Border.all(
                      color: ClayPalette.gold.withValues(alpha: 0.48),
                      width: 0.8,
                    ),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const Icon(
                        Icons.star_rounded,
                        size: 11,
                        color: ClayPalette.gold,
                      ),
                      const SizedBox(width: 2),
                      Text(
                        movie.rating,
                        style: TextStyle(
                          color: clay.badgeText,
                          fontSize: 9.5,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            Positioned(
              bottom: 5,
              left: 5,
              child: ClaySubjectBadge(info: info),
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
    this.forceShortsTag = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? frameHeight;
  final bool forceShortsTag;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final effectiveInfo = forceShortsTag
        ? SubjectTypeInfo.from(code: 7)
        : movie.subjectTypeInfo;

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
                  child: _buildLandscapeFrame(clay, effectiveInfo),
                )
              else
                AspectRatio(
                  aspectRatio: 16 / 9.5,
                  child: _buildLandscapeFrame(clay, effectiveInfo),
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
              const SizedBox(height: 2),
              Text(
                movie.genre.isNotEmpty ? movie.genre : effectiveInfo.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: clay.textSecondary,
                  fontSize: 10.5,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildLandscapeFrame(ClayColors clay, SubjectTypeInfo effectiveInfo) {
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
            ),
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
            Positioned(
              bottom: 5,
              left: 5,
              child: ClaySubjectBadge(info: effectiveInfo),
            ),
            if (movie.duration.isNotEmpty)
              Positioned(
                bottom: 5,
                right: 5,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                      horizontal: 5.5, vertical: 2),
                  decoration: BoxDecoration(
                    color: clay.badgeFill,
                    borderRadius: BorderRadius.circular(7),
                  ),
                  child: Text(
                    movie.duration,
                    style: TextStyle(
                      color: clay.badgeText,
                      fontSize: 9.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
