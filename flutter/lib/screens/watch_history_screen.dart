import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../services/app_storage_service.dart';
import '../services/kukutv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_widgets.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';

class WatchHistoryScreen extends StatefulWidget {
  const WatchHistoryScreen({super.key});

  @override
  State<WatchHistoryScreen> createState() => _WatchHistoryScreenState();
}

class _WatchHistoryScreenState extends State<WatchHistoryScreen> {
  @override
  void initState() {
    super.initState();
    AppStorageService.instance.ensureLoaded();
  }

  void _openEntry(WatchHistoryEntry entry) {
    if (entry.isAudio) {
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => MusicPlayerScreen(
            initialTracks: [entry.toSaavnTrack()],
            initialIndex: 0,
          ),
        ),
      );
      return;
    }

    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => PlayerDetailScreen(
          movie: entry.toMovieItem(),
          server: entry.server,
          initialSeason: entry.seasonNumber,
          initialEpisode: entry.episodeNumber,
        ),
      ),
    );
  }

  Future<void> _confirmClearAll(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) {
        final clay = ctx.clay;
        return AlertDialog(
          backgroundColor: clay.surfaceElevated,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          title: Text(
            'Clear Watch History',
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          content: Text(
            'Do you want to clear all watch history?',
            style: TextStyle(
              color: clay.textSecondary,
              fontSize: 13.5,
              fontWeight: FontWeight.w600,
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: const Text('No'),
            ),
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(true),
              child: const Text(
                'Yes',
                style: TextStyle(
                  color: ClayPalette.movieBoxRed,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
    if (confirmed == true) {
      await AppStorageService.instance.clearWatchHistory();
    }
  }

  Future<void> _confirmRemoveEntry(
    BuildContext context,
    WatchHistoryEntry entry,
  ) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) {
        final clay = ctx.clay;
        return AlertDialog(
          backgroundColor: clay.surfaceElevated,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          title: Text(
            'Remove from Watch History',
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          content: Text(
            'Remove "${entry.title}" from your watch history?',
            style: TextStyle(
              color: clay.textSecondary,
              fontSize: 13.5,
              fontWeight: FontWeight.w600,
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: const Text('No'),
            ),
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(true),
              child: const Text(
                'Remove',
                style: TextStyle(
                  color: ClayPalette.movieBoxRed,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
    if (confirmed == true) {
      await AppStorageService.instance.removeHistoryEntry(entry);
    }
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: ListenableBuilder(
          listenable: AppStorageService.instance,
          builder: (context, _) {
            final entries = AppStorageService.instance.watchHistory;

            return Column(
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(10, 10, 14, 10),
                  child: Row(
                    children: [
                      ClayIconButton(
                        icon: Icons.arrow_back_rounded,
                        tooltip: 'Back',
                        onTap: () => Navigator.of(context).pop(),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Watch History',
                          style: TextStyle(
                            color: clay.textPrimary,
                            fontSize: 21,
                            fontWeight: FontWeight.w800,
                            letterSpacing: -0.3,
                          ),
                        ),
                      ),
                      if (entries.isNotEmpty)
                        ClayTapScale(
                          onTap: () => _confirmClearAll(context),
                          child: const Padding(
                            padding: EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 10,
                            ),
                            child: Text(
                              'Clear All',
                              style: TextStyle(
                                color: ClayPalette.movieBoxRed,
                                fontSize: 13.5,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                Expanded(
                  child: entries.isEmpty
                      ? Center(
                          child: Padding(
                            padding: const EdgeInsets.all(24),
                            child: ClayContainer(
                              radius: 10,
                              padding: const EdgeInsets.all(24),
                              child: Column(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Icon(
                                    Icons.history_rounded,
                                    size: 44,
                                    color: clay.textMuted,
                                  ),
                                  const SizedBox(height: 12),
                                  Text(
                                    'No watch history yet',
                                    style: TextStyle(
                                      color: clay.textPrimary,
                                      fontSize: 16,
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                  const SizedBox(height: 6),
                                  Text(
                                    'Movies, series, dramas, and songs you play will show up here.',
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                      color: clay.textSecondary,
                                      fontSize: 12.5,
                                      fontWeight: FontWeight.w600,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        )
                      : LayoutBuilder(
                          builder: (context, constraints) {
                            final w = constraints.maxWidth;
                            final columns = w >= 820 ? 5 : (w >= 560 ? 4 : 3);
                            return GridView.builder(
                              padding:
                                  const EdgeInsets.fromLTRB(14, 6, 14, 24),
                              itemCount: entries.length,
                              gridDelegate:
                                  SliverGridDelegateWithFixedCrossAxisCount(
                                crossAxisCount: columns,
                                mainAxisSpacing: 12,
                                crossAxisSpacing: 10,
                                childAspectRatio: 0.56,
                              ),
                              itemBuilder: (context, index) {
                                final entry = entries[index];
                                return _HistoryGridCard(
                                  entry: entry,
                                  onTap: () => _openEntry(entry),
                                  onLongPress: () =>
                                      _confirmRemoveEntry(context, entry),
                                );
                              },
                            );
                          },
                        ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}

class _HistoryGridCard extends StatelessWidget {
  const _HistoryGridCard({
    required this.entry,
    required this.onTap,
    required this.onLongPress,
  });

  final WatchHistoryEntry entry;
  final VoidCallback onTap;
  final VoidCallback onLongPress;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        onLongPress: onLongPress,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            AspectRatio(
              aspectRatio: 0.68,
              child: ClayContainer(
                radius: 6,
                depth: 0.75,
                color: clay.surface,
                padding: EdgeInsets.zero,
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(5.5),
                  child: entry.coverUrl.isNotEmpty
                      ? CachedNetworkImage(
                          imageUrl: entry.coverUrl,
                          httpHeaders: KukuTvApiService.imageHeadersForUrl(
                            entry.coverUrl,
                          ),
                          memCacheWidth: 360,
                          fit: BoxFit.fill,
                          placeholder: (_, __) =>
                              Container(color: clay.canvasDeep),
                          errorWidget: (_, __, ___) => Container(
                            color: clay.surfaceElevated,
                            child: Icon(
                              entry.isAudio
                                  ? Icons.music_note_rounded
                                  : Icons.movie_creation_outlined,
                              color: clay.textMuted,
                            ),
                          ),
                        )
                      : Container(
                          color: clay.surfaceElevated,
                          child: Icon(
                            entry.isAudio
                                ? Icons.music_note_rounded
                                : Icons.movie_creation_outlined,
                            color: clay.textMuted,
                          ),
                        ),
                ),
              ),
            ),
            const SizedBox(height: 6),
            Text(
              entry.title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              textAlign: TextAlign.center,
              style: TextStyle(
                color: clay.textPrimary,
                fontSize: 12.5,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
