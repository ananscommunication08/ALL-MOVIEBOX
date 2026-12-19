import 'dart:io';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/download_manager.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_widgets.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';

class DownloadsScreen extends StatelessWidget {
  const DownloadsScreen({super.key});

  String _cleanBaseTitle(DownloadTask task) {
    final idx = task.title.lastIndexOf(' • ');
    if (idx > 0) {
      return task.title.substring(0, idx).trim();
    }
    return task.title.trim();
  }

  String _sourceNameForServer(AppServer server) {
    switch (server) {
      case AppServer.server1:
        return '';
      case AppServer.server3:
        return 'lookr';
      case AppServer.server4:
        return 'storytv';
      case AppServer.server5:
        return 'freereels';
      case AppServer.server6:
        return 'jiosaavn';
      case AppServer.server7:
        return 'kukutv';
    }
  }

  void _openCompletedTask(BuildContext context, DownloadTask task) {
    if (task.status != DownloadTaskStatus.completed) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Download not finished (${task.statusHeadline})'),
          duration: const Duration(seconds: 2),
        ),
      );
      return;
    }

    final existingPaths = <String>[];
    final alignedEpisodes = <DownloadEpisodeTarget>[];
    for (var i = 0; i < task.savedFilePaths.length; i++) {
      final p = task.savedFilePaths[i];
      if (p.trim().isNotEmpty && File(p).existsSync()) {
        existingPaths.add(p);
        if (i < task.episodes.length) {
          alignedEpisodes.add(task.episodes[i]);
        } else if (task.episodes.isNotEmpty) {
          alignedEpisodes.add(
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: i + 1),
          );
        }
      }
    }
    if (existingPaths.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Downloaded file not found on device'),
          duration: Duration(seconds: 2),
        ),
      );
      return;
    }

    final baseTitle = _cleanBaseTitle(task);
    if (task.server == AppServer.server6) {
      var songTitle = baseTitle;
      var songArtist = '';
      final dashIdx = baseTitle.lastIndexOf(' - ');
      if (dashIdx > 0) {
        songTitle = baseTitle.substring(0, dashIdx).trim();
        songArtist = baseTitle.substring(dashIdx + 3).trim();
      }
      final track = SaavnSongTrack(
        id: task.subjectId,
        title: songTitle,
        artist: songArtist,
        imageUrl: task.posterUrl,
        streamUrl: existingPaths.first,
      );
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => MusicPlayerScreen(
            initialTracks: [track],
            initialIndex: 0,
            isOffline: true,
          ),
        ),
      );
      return;
    }

    final isShortTask = task.isShort ||
        task.server == AppServer.server4 ||
        task.server == AppServer.server5 ||
        task.server == AppServer.server7;
    final isSeries =
        task.isSeries || alignedEpisodes.isNotEmpty || isShortTask;
    final movie = MovieItem(
      id: task.subjectId,
      title: baseTitle,
      coverUrl: task.posterUrl,
      backdropUrl: task.posterUrl,
      detailPath: task.detailPath,
      isSeries: isSeries,
      isShort: isShortTask,
      isStoryTvServer: task.server == AppServer.server4,
      isFreeReelsServer: task.server == AppServer.server5,
      isKukuTvServer: task.server == AppServer.server7,
      source: _sourceNameForServer(task.server),
      subjectType: isShortTask ? 7 : (isSeries ? 2 : 1),
      totalEpisodes: alignedEpisodes.length,
    );
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => PlayerDetailScreen(
          movie: movie,
          server: task.server,
          startFullscreen: !isShortTask,
          localFilePaths: existingPaths,
          initialDownloadEpisodes: alignedEpisodes,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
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
                      'Downloads',
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 21,
                        fontWeight: FontWeight.w800,
                        letterSpacing: -0.3,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: ListenableBuilder(
                listenable: DownloadManager.instance,
                builder: (context, _) {
                  final tasks = DownloadManager.instance.tasks;
                  if (tasks.isEmpty) {
                    return Center(
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: ClayContainer(
                          radius: 10,
                          padding: const EdgeInsets.all(24),
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.download_for_offline_outlined,
                                size: 44,
                                color: clay.textMuted,
                              ),
                              const SizedBox(height: 12),
                              Text(
                                'No downloads yet',
                                style: TextStyle(
                                  color: clay.textPrimary,
                                  fontSize: 16,
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                'Tap Download on any movie or series to save it here.',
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
                    );
                  }

                  return ListView.separated(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                    itemCount: tasks.length,
                    separatorBuilder: (_, __) => const SizedBox(height: 14),
                    itemBuilder: (context, index) {
                      final task = tasks[index];
                      return _DownloadTaskTile(
                        task: task,
                        onTap: () => _openCompletedTask(context, task),
                      );
                    },
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DownloadTaskTile extends StatelessWidget {
  const _DownloadTaskTile({
    required this.task,
    required this.onTap,
  });

  final DownloadTask task;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final progressValue = task.progress.clamp(0.0, 1.0);

    return ClayTapScale(
      onTap: onTap,
      child: ClayContainer(
        radius: 10,
        depth: 0.72,
        color: clay.surfaceElevated,
        padding: const EdgeInsets.fromLTRB(12, 12, 6, 12),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            _buildLeadingStatusIcon(clay),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    task.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    task.statusHeadline,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: task.status == DownloadTaskStatus.failed
                          ? ClayPalette.movieBoxRed
                          : clay.textSecondary,
                      fontSize: 12.5,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 6),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(99),
                    child: LinearProgressIndicator(
                      value: progressValue,
                      minHeight: 4.5,
                      backgroundColor: clay.canvasDeep,
                      valueColor: AlwaysStoppedAnimation<Color>(
                        task.status == DownloadTaskStatus.completed
                            ? ClayPalette.emerald
                            : task.status == DownloadTaskStatus.failed
                                ? ClayPalette.movieBoxRed
                                : ClayPalette.playerPlum,
                      ),
                    ),
                  ),
                  const SizedBox(height: 5),
                  Text(
                    task.subStatsText,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: clay.textSecondary,
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
            PopupMenuButton<String>(
              tooltip: 'More options',
              icon: Icon(
                Icons.more_vert_rounded,
                color: clay.textPrimary,
                size: 20,
              ),
              color: clay.surfaceElevated,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
              ),
              onSelected: (action) {
                if (action == 'pause') {
                  DownloadManager.instance.pauseTask(task.id);
                } else if (action == 'resume' || action == 'retry') {
                  DownloadManager.instance.resumeTask(task.id);
                } else if (action == 'delete') {
                  DownloadManager.instance.removeTask(task.id);
                }
              },
              itemBuilder: (_) => [
                if (task.status == DownloadTaskStatus.downloading)
                  const PopupMenuItem(
                    value: 'pause',
                    child: Text('Pause'),
                  ),
                if (task.status == DownloadTaskStatus.paused ||
                    task.status == DownloadTaskStatus.failed)
                  const PopupMenuItem(
                    value: 'resume',
                    child: Text('Resume'),
                  ),
                const PopupMenuItem(
                  value: 'delete',
                  child: Text('Delete'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildLeadingStatusIcon(ClayColors clay) {
    final IconData icon;
    final Color color;
    switch (task.status) {
      case DownloadTaskStatus.completed:
        icon = Icons.check_circle_outline_rounded;
        color = ClayPalette.emerald;
      case DownloadTaskStatus.paused:
        icon = Icons.pause_circle_outline_rounded;
        color = clay.textSecondary;
      case DownloadTaskStatus.failed:
        icon = Icons.error_outline_rounded;
        color = ClayPalette.movieBoxRed;
      case DownloadTaskStatus.queued:
      case DownloadTaskStatus.downloading:
        icon = Icons.downloading_rounded;
        color = clay.textPrimary;
    }
    return Icon(icon, size: 28, color: color);
  }
}
