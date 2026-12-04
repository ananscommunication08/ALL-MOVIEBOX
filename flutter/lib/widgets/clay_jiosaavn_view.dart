import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayJioSaavnView extends StatelessWidget {
  const ClayJioSaavnView({
    super.key,
    required this.data,
    required this.isLoading,
    required this.onItemTap,
    required this.onRefresh,
  });

  final SaavnHomeData data;
  final bool isLoading;
  final ValueChanged<SaavnMediaItem> onItemTap;
  final Future<void> Function() onRefresh;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    if (isLoading && data.isEmpty) {
      return const Center(
        child: CircularProgressIndicator(color: ClayPalette.emerald),
      );
    }

    if (data.isEmpty) {
      return Center(
        child: ClayContainer(
          padding: const EdgeInsets.all(24),
          radius: 24,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.music_off_rounded,
                size: 40,
                color: ClayPalette.emerald,
              ),
              const SizedBox(height: 12),
              Text(
                'Could not reach JioSaavn right now',
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 14),
              ClayPillChip(
                label: 'Retry',
                icon: Icons.refresh_rounded,
                selected: true,
                accentColor: ClayPalette.emerald,
                onTap: onRefresh,
              ),
            ],
          ),
        ),
      );
    }

    return RefreshIndicator(
      color: ClayPalette.emerald,
      backgroundColor: clay.surfaceElevated,
      onRefresh: onRefresh,
      child: ListView(
        cacheExtent: 600,
        padding: const EdgeInsets.only(top: 10, bottom: 96),
        children: [
          if (data.trendingNow.isNotEmpty)
            _SaavnSectionRow(
              title: 'Trending Now',
              accentColor: ClayPalette.emerald,
              items: data.trendingNow,
              onItemTap: onItemTap,
            ),
          if (data.editorialPicks.isNotEmpty)
            _SaavnSectionRow(
              title: 'Editorial Picks',
              accentColor: ClayPalette.cyan,
              items: data.editorialPicks,
              onItemTap: onItemTap,
            ),
          if (data.newTrendingAlbums.isNotEmpty)
            _SaavnSectionRow(
              title: 'New & Trending Albums',
              accentColor: ClayPalette.purple,
              items: data.newTrendingAlbums,
              onItemTap: onItemTap,
            ),
          if (data.topCharts.isNotEmpty)
            _SaavnSectionRow(
              title: 'Top Charts',
              accentColor: ClayPalette.amber,
              items: data.topCharts,
              onItemTap: onItemTap,
            ),
          if (data.genresAndMoods.isNotEmpty)
            _SaavnSectionRow(
              title: 'Genres & Moods',
              accentColor: ClayPalette.movieBoxRed,
              items: data.genresAndMoods,
              onItemTap: onItemTap,
            ),
        ],
      ),
    );
  }
}

class _SaavnSectionRow extends StatelessWidget {
  const _SaavnSectionRow({
    required this.title,
    required this.accentColor,
    required this.items,
    required this.onItemTap,
  });

  final String title;
  final Color accentColor;
  final List<SaavnMediaItem> items;
  final ValueChanged<SaavnMediaItem> onItemTap;

  @override
  Widget build(BuildContext context) {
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
                  decoration: BoxDecoration(
                    color: accentColor,
                    borderRadius: BorderRadius.circular(99),
                    boxShadow: [
                      BoxShadow(
                        color: accentColor.withValues(alpha: 0.5),
                        blurRadius: 8,
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 10),
                Text(
                  title,
                  style: TextStyle(
                    color: clay.textPrimary,
                    fontSize: 16.5,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ],
            ),
          ),
          SizedBox(
            height: 204,
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              scrollDirection: Axis.horizontal,
              cacheExtent: 550,
              itemCount: items.length,
              separatorBuilder: (_, __) => const SizedBox(width: 14),
              itemBuilder: (context, index) {
                final item = items[index];
                return RepaintBoundary(
                  child: ClayTapScale(
                    onTap: () => onItemTap(item),
                    child: SizedBox(
                      width: 138,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          SizedBox(
                            width: 138,
                            height: 138,
                            child: ClayContainer(
                              radius: 20,
                              depth: 0.85,
                              color: clay.surface,
                              padding: const EdgeInsets.all(4),
                              child: ClipRRect(
                                borderRadius: BorderRadius.circular(16),
                                child: Stack(
                                  fit: StackFit.expand,
                                  children: [
                                    CachedNetworkImage(
                                      imageUrl: item.imageUrl,
                                      memCacheWidth: 340,
                                      fadeInDuration:
                                          const Duration(milliseconds: 140),
                                      fit: BoxFit.cover,
                                      placeholder: (_, __) =>
                                          Container(color: clay.canvasDeep),
                                      errorWidget: (_, __, ___) => Container(
                                        color: clay.surfaceElevated,
                                        child: const Icon(
                                          Icons.music_note_rounded,
                                          color: ClayPalette.emerald,
                                          size: 32,
                                        ),
                                      ),
                                    ),
                                    if (item.badge.isNotEmpty)
                                      Positioned(
                                        top: 6,
                                        left: 6,
                                        child: Container(
                                          padding: const EdgeInsets.symmetric(
                                            horizontal: 6,
                                            vertical: 2,
                                          ),
                                          decoration: BoxDecoration(
                                            color: clay.badgeFill,
                                            borderRadius:
                                                BorderRadius.circular(8),
                                            border: Border.all(
                                              color: accentColor.withValues(
                                                alpha: 0.6,
                                              ),
                                            ),
                                          ),
                                          child: Text(
                                            item.badge,
                                            style: TextStyle(
                                              color: clay.badgeText,
                                              fontSize: 8.5,
                                              fontWeight: FontWeight.w800,
                                            ),
                                          ),
                                        ),
                                      ),
                                    Positioned(
                                      right: 6,
                                      bottom: 6,
                                      child: Container(
                                        width: 28,
                                        height: 28,
                                        decoration: BoxDecoration(
                                          color: ClayPalette.emerald,
                                          shape: BoxShape.circle,
                                          boxShadow: [
                                            BoxShadow(
                                              color: Colors.black
                                                  .withValues(alpha: 0.35),
                                              blurRadius: 6,
                                            ),
                                          ],
                                        ),
                                        child: const Icon(
                                          Icons.play_arrow_rounded,
                                          color: Colors.white,
                                          size: 18,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            item.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: clay.textPrimary,
                              fontSize: 12.5,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            item.subtitle.isNotEmpty
                                ? item.subtitle
                                : item.type.name.toUpperCase(),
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
              },
            ),
          ),
        ],
      ),
    );
  }
}
