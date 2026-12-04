import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

void showClayMoviePreviewSheet(BuildContext context, MovieItem movie) {
  showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    builder: (ctx) {
      final info = movie.subjectTypeInfo;
      return Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: ClayContainer(
          radius: 28,
          depth: 1.2,
          color: ClayPalette.claySurfaceElevated,
          padding: const EdgeInsets.all(18),
          child: SafeArea(
            top: false,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Center(
                  child: Container(
                    width: 44,
                    height: 5,
                    decoration: BoxDecoration(
                      color: ClayPalette.textMuted.withValues(alpha: 0.5),
                      borderRadius: BorderRadius.circular(99),
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    ClayContainer(
                      width: 96,
                      height: 138,
                      radius: 16,
                      depth: 0.85,
                      padding: const EdgeInsets.all(3),
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(13),
                        child: CachedNetworkImage(
                          imageUrl: movie.coverUrl.isNotEmpty
                              ? movie.coverUrl
                              : movie.backdropUrl,
                          fit: BoxFit.cover,
                          errorWidget: (_, __, ___) => Container(
                            color: ClayPalette.canvasDeep,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          ClaySubjectBadge(info: info),
                          const SizedBox(height: 8),
                          Text(
                            movie.title,
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              color: ClayPalette.textPrimary,
                              fontSize: 17,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Wrap(
                            spacing: 6,
                            runSpacing: 6,
                            children: [
                              if (movie.rating.isNotEmpty &&
                                  movie.rating != '0')
                                _MetaClayTag(
                                  icon: Icons.star_rounded,
                                  color: ClayPalette.gold,
                                  label: movie.rating,
                                ),
                              if (movie.releaseYear.isNotEmpty)
                                _MetaClayTag(
                                  icon: Icons.calendar_today_rounded,
                                  color: ClayPalette.cyan,
                                  label: movie.releaseYear,
                                ),
                              if (movie.totalEpisodes > 0)
                                _MetaClayTag(
                                  icon: Icons.layers_rounded,
                                  color: ClayPalette.purple,
                                  label: '${movie.totalEpisodes} Eps',
                                ),
                            ],
                          ),
                          if (movie.genre.isNotEmpty) ...[
                            const SizedBox(height: 8),
                            Text(
                              movie.genre,
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(
                                color: ClayPalette.textSecondary,
                                fontSize: 12,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ],
                ),
                if (movie.description.isNotEmpty) ...[
                  const SizedBox(height: 14),
                  Text(
                    movie.description,
                    maxLines: 4,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: ClayPalette.textSecondary,
                      fontSize: 13,
                      height: 1.4,
                    ),
                  ),
                ],
                const SizedBox(height: 14),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(12),
                  decoration: ClayDecorations.inset(radius: 14),
                  child: const Row(
                    children: [
                      Icon(Icons.auto_awesome_rounded,
                          size: 16, color: ClayPalette.amber),
                      SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Claymorphism Homepage Preview — Full detail & player screens will connect next.',
                          style: TextStyle(
                            color: ClayPalette.textSecondary,
                            fontSize: 12,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                SizedBox(
                  width: double.infinity,
                  child: ClayTapScale(
                    onTap: () => Navigator.of(ctx).pop(),
                    child: Container(
                      height: 48,
                      alignment: Alignment.center,
                      decoration: ClayDecorations.crimsonOrb(radius: 16),
                      child: const Text(
                        'Close Preview',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 14,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      );
    },
  );
}

void showClayHomepageNoticeSheet(
  BuildContext context, {
  required String title,
  required String message,
  required IconData icon,
  Color accentColor = ClayPalette.movieBoxRed,
}) {
  showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    builder: (ctx) {
      return Padding(
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 18),
        child: ClayContainer(
          radius: 26,
          depth: 1.15,
          color: ClayPalette.claySurfaceElevated,
          padding: const EdgeInsets.all(20),
          child: SafeArea(
            top: false,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Container(
                  width: 52,
                  height: 52,
                  decoration: ClayDecorations.puffy(
                    color: Color.lerp(
                        ClayPalette.claySurface, accentColor, 0.25)!,
                    radius: 16,
                    depth: 0.8,
                  ),
                  child: Icon(icon, color: accentColor, size: 26),
                ),
                const SizedBox(height: 14),
                Text(
                  title,
                  style: const TextStyle(
                    color: ClayPalette.textPrimary,
                    fontSize: 17,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  message,
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    color: ClayPalette.textSecondary,
                    fontSize: 13.5,
                    height: 1.4,
                  ),
                ),
                const SizedBox(height: 18),
                SizedBox(
                  width: double.infinity,
                  child: ClayTapScale(
                    onTap: () => Navigator.of(ctx).pop(),
                    child: Container(
                      height: 46,
                      alignment: Alignment.center,
                      decoration: ClayDecorations.crimsonOrb(radius: 15),
                      child: const Text(
                        'Got It',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 14,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      );
    },
  );
}

class _MetaClayTag extends StatelessWidget {
  const _MetaClayTag({
    required this.icon,
    required this.color,
    required this.label,
  });

  final IconData icon;
  final Color color;
  final String label;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: ClayDecorations.puffy(
        color: ClayPalette.claySurface,
        radius: 10,
        depth: 0.45,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 12, color: color),
          const SizedBox(width: 4),
          Text(
            label,
            style: const TextStyle(
              color: ClayPalette.textPrimary,
              fontSize: 11,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
