import 'dart:io';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../screens/music_player_screen.dart';
import '../services/music_playback_controller.dart';
import '../theme/clay_theme.dart';
import 'clay_player_overlays.dart';
import 'clay_widgets.dart';

class GlobalMusicMiniPlayer extends StatelessWidget {
  const GlobalMusicMiniPlayer({
    super.key,
    required this.navigatorKey,
  });

  final GlobalKey<NavigatorState> navigatorKey;

  void _openFullPlayer() {
    final nav = navigatorKey.currentState;
    if (nav == null) return;
    nav.push(
      MaterialPageRoute<void>(
        builder: (_) => const MusicPlayerScreen(attachToController: true),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final ctrl = MusicPlaybackController.instance;
    return ListenableBuilder(
      listenable: Listenable.merge([ctrl, ctrl.suppressMiniPlayerCount]),
      builder: (context, _) {
        if (!ctrl.isActive || ctrl.isMiniPlayerSuppressed) {
          return const SizedBox.shrink();
        }
        final track = ctrl.currentTrack;
        if (track == null) return const SizedBox.shrink();

        final clay = context.clay;
        final art = track.imageUrl.trim();
        final subtitleText = track.artist.isNotEmpty
            ? track.artist
            : (track.album.isNotEmpty ? track.album : 'JioSaavn');

        return Material(
          color: clay.canvas,
          child: SafeArea(
            bottom: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(12, 8, 12, 6),
              child: ClayContainer(
                radius: 12,
                depth: 0.78,
                color: clay.surfaceElevated,
                padding: const EdgeInsets.fromLTRB(10, 10, 10, 4),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        // Left: Detail-page style poster thumbnail
                        GestureDetector(
                          onTap: _openFullPlayer,
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(6),
                            child: SizedBox(
                              width: 54,
                              height: 72,
                              child: _buildArtwork(art, clay),
                            ),
                          ),
                        ),
                        const SizedBox(width: 10),
                        // Right: Song Detail + Corner Close + Prev/Play/Next controls
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Expanded(
                                    child: GestureDetector(
                                      behavior: HitTestBehavior.opaque,
                                      onTap: _openFullPlayer,
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            track.title,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                            style: TextStyle(
                                              color: clay.textPrimary,
                                              fontSize: 13.5,
                                              fontWeight: FontWeight.w800,
                                              height: 1.2,
                                            ),
                                          ),
                                          const SizedBox(height: 2),
                                          Text(
                                            subtitleText,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                            style: TextStyle(
                                              color: clay.textSecondary,
                                              fontSize: 11.5,
                                              fontWeight: FontWeight.w600,
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                  Semantics(
                                    button: true,
                                    label: 'Close Mini Player',
                                    child: InkWell(
                                      onTap: ctrl.stopAndDismiss,
                                      borderRadius: BorderRadius.circular(999),
                                      child: Padding(
                                        padding: const EdgeInsets.all(4),
                                        child: Icon(
                                          Icons.close_rounded,
                                          size: 18,
                                          color: clay.textSecondary,
                                        ),
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 6),
                              Row(
                                mainAxisAlignment: MainAxisAlignment.start,
                                children: [
                                  Semantics(
                                    button: true,
                                    label: 'Previous',
                                    child: InkWell(
                                      onTap: ctrl.playPrevious,
                                      borderRadius: BorderRadius.circular(999),
                                      child: Padding(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 8,
                                          vertical: 4,
                                        ),
                                        child: Icon(
                                          Icons.skip_previous_rounded,
                                          size: 24,
                                          color: clay.textPrimary,
                                        ),
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Semantics(
                                    button: true,
                                    label: ctrl.isPlaying ? 'Pause' : 'Play',
                                    child: InkWell(
                                      onTap: ctrl.togglePlayPause,
                                      borderRadius: BorderRadius.circular(999),
                                      child: Container(
                                        width: 34,
                                        height: 34,
                                        decoration: ClayDecorations.coralOrb(
                                          radius: 999,
                                          depth: 0.6,
                                        ),
                                        alignment: Alignment.center,
                                        child: ctrl.isBuffering
                                            ? const SizedBox(
                                                width: 16,
                                                height: 16,
                                                child:
                                                    CircularProgressIndicator(
                                                  strokeWidth: 2,
                                                  color: ClayPalette.playerPlum,
                                                ),
                                              )
                                            : Icon(
                                                ctrl.isPlaying
                                                    ? Icons.pause_rounded
                                                    : Icons.play_arrow_rounded,
                                                size: 21,
                                                color: ClayPalette.playerPlum,
                                              ),
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Semantics(
                                    button: true,
                                    label: 'Next',
                                    child: InkWell(
                                      onTap: ctrl.playNext,
                                      borderRadius: BorderRadius.circular(999),
                                      child: Padding(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 8,
                                          vertical: 4,
                                        ),
                                        child: Icon(
                                          Icons.skip_next_rounded,
                                          size: 24,
                                          color: clay.textPrimary,
                                        ),
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                    // Bottom: Normal thin seekbar across the card
                    ValueListenableBuilder<MusicProgressState>(
                      valueListenable: ctrl.progressNotifier,
                      builder: (_, prog, __) {
                        return ClayThinSeekBar(
                          position: prog.position,
                          duration: prog.duration,
                          compact: true,
                          onSeek: ctrl.seekTo,
                        );
                      },
                    ),
                  ],
                ),
              ),
            ),
          ),
        );
      },
    );
  }

  Widget _buildArtwork(String art, ClayColors clay) {
    if (art.isNotEmpty) {
      if (!art.startsWith('http') && File(art).existsSync()) {
        return Image.file(
          File(art),
          fit: BoxFit.fill,
          errorBuilder: (_, __, ___) => _artFallback(clay),
        );
      }
      return CachedNetworkImage(
        imageUrl: art,
        memCacheWidth: 200,
        fit: BoxFit.fill,
        placeholder: (_, __) => Container(color: clay.canvasDeep),
        errorWidget: (_, __, ___) => _artFallback(clay),
      );
    }
    return _artFallback(clay);
  }

  Widget _artFallback(ClayColors clay) {
    return Container(
      color: clay.canvasDeep,
      alignment: Alignment.center,
      child: Icon(
        Icons.music_note_rounded,
        color: clay.textMuted,
        size: 24,
      ),
    );
  }
}
