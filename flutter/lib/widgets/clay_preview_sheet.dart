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
    useSafeArea: true,
    builder: (ctx) {
      final clay = ctx.clay;
      final info = movie.subjectTypeInfo;
      return Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: ClayContainer(
          radius: 30,
          depth: 1.2,
          color: clay.surfaceElevated,
          padding: const EdgeInsets.all(18),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Center(
                  child: Container(
                    width: 46,
                    height: 5,
                    decoration: ClayDecorations.inset(
                      clay,
                      color: clay.canvasDeep,
                      radius: 99,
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
                      radius: 18,
                      depth: 0.85,
                      color: clay.surface,
                      padding: const EdgeInsets.all(4),
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(14),
                        child: CachedNetworkImage(
                          imageUrl: movie.coverUrl.isNotEmpty
                              ? movie.coverUrl
                              : movie.backdropUrl,
                          memCacheWidth: 300,
                          fadeInDuration: const Duration(milliseconds: 140),
                          fit: BoxFit.cover,
                          placeholder: (_, __) =>
                              Container(color: clay.canvasDeep),
                          errorWidget: (_, __, ___) =>
                              Container(color: clay.canvasDeep),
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
                            style: TextStyle(
                              color: clay.textPrimary,
                              fontSize: 17,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(height: 8),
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
                              style: TextStyle(
                                color: clay.textSecondary,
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
                    style: TextStyle(
                      color: clay.textSecondary,
                      fontSize: 13,
                      height: 1.4,
                    ),
                  ),
                ],
                const SizedBox(height: 14),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(12),
                  decoration: ClayDecorations.inset(clay, radius: 14),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.auto_awesome_rounded,
                        size: 16,
                        color: ClayPalette.amber,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Claymorphism Homepage Preview — Full detail & player screens will connect next.',
                          style: TextStyle(
                            color: clay.textSecondary,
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
    isScrollControlled: true,
    useSafeArea: true,
    builder: (ctx) {
      final clay = ctx.clay;
      return Padding(
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 18),
        child: ClayContainer(
          radius: 28,
          depth: 1.15,
          color: clay.surfaceElevated,
          padding: const EdgeInsets.all(20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 54,
                height: 54,
                decoration: ClayDecorations.puffy(
                  clay,
                  color: Color.lerp(
                    clay.surface,
                    accentColor,
                    clay.isDark ? 0.28 : 0.16,
                  )!,
                  radius: 18,
                  depth: 0.8,
                ),
                child: Icon(icon, color: accentColor, size: 26),
              ),
              const SizedBox(height: 14),
              Text(
                title,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 17,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                message,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textSecondary,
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
    final clay = context.clay;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: ClayDecorations.puffy(
        clay,
        color: clay.surface,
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
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 11,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
