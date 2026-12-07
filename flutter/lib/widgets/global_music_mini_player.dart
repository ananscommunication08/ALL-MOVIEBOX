import 'dart:io';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../screens/music_player_screen.dart';
import '../services/music_playback_controller.dart';
import '../theme/clay_theme.dart';
import 'clay_player_overlays.dart';
import 'clay_widgets.dart';

class GlobalMusicMiniPlayer extends StatefulWidget {
  const GlobalMusicMiniPlayer({
    super.key,
    required this.navigatorKey,
  });

  final GlobalKey<NavigatorState> navigatorKey;

  @override
  State<GlobalMusicMiniPlayer> createState() => _GlobalMusicMiniPlayerState();
}

class _GlobalMusicMiniPlayerState extends State<GlobalMusicMiniPlayer>
    with SingleTickerProviderStateMixin {
  late final AnimationController _spinController = AnimationController(
    vsync: this,
    duration: const Duration(seconds: 10),
  );

  @override
  void initState() {
    super.initState();
    final ctrl = MusicPlaybackController.instance;
    ctrl.addListener(_syncRotation);
    ctrl.suppressMiniPlayerCount.addListener(_syncRotation);
    _syncRotation();
  }

  @override
  void dispose() {
    final ctrl = MusicPlaybackController.instance;
    ctrl.removeListener(_syncRotation);
    ctrl.suppressMiniPlayerCount.removeListener(_syncRotation);
    _spinController.dispose();
    super.dispose();
  }

  void _syncRotation() {
    if (!mounted) return;
    final ctrl = MusicPlaybackController.instance;
    final shouldSpin = ctrl.isActive &&
        !ctrl.isMiniPlayerSuppressed &&
        ctrl.isPlaying &&
        !ctrl.isBuffering;
    if (shouldSpin) {
      if (!_spinController.isAnimating) {
        _spinController.repeat();
      }
    } else if (_spinController.isAnimating) {
      _spinController.stop(canceled: false);
    }
  }

  void _openFullPlayer() {
    final nav = widget.navigatorKey.currentState;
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
              padding: const EdgeInsets.fromLTRB(12, 4, 12, 4),
              child: ClayContainer(
                radius: 26,
                depth: 0.78,
                color: clay.surfaceElevated,
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    // Left: Circular rotating artwork disc (spins when playing, pauses cleanly)
                    GestureDetector(
                      onTap: _openFullPlayer,
                      child: Container(
                        width: 48,
                        height: 48,
                        padding: const EdgeInsets.all(1.5),
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          border: Border.all(
                            color: ClayPalette.coralPink.withValues(alpha: 0.68),
                            width: 1.5,
                          ),
                        ),
                        child: RotationTransition(
                          turns: _spinController,
                          child: ClipOval(
                            child: _buildArtwork(art, clay),
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    // Middle: Track title, artist subtitle & thumb-free coral seekbar
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          GestureDetector(
                            behavior: HitTestBehavior.opaque,
                            onTap: _openFullPlayer,
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Text(
                                  track.title,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: clay.textPrimary,
                                    fontSize: 13.5,
                                    fontWeight: FontWeight.w800,
                                    height: 1.15,
                                  ),
                                ),
                                const SizedBox(height: 1.5),
                                Text(
                                  subtitleText,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: clay.textSecondary,
                                    fontSize: 11.5,
                                    fontWeight: FontWeight.w600,
                                    height: 1.15,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(height: 4),
                          ValueListenableBuilder<MusicProgressState>(
                            valueListenable: ctrl.progressNotifier,
                            builder: (_, prog, __) {
                              return ClayThinSeekBar(
                                position: prog.position,
                                duration: prog.duration,
                                compact: true,
                                showThumb: false,
                                activeColor: ClayPalette.coralPinkDark,
                                inactiveColor: clay.isDark
                                    ? Colors.white.withValues(alpha: 0.20)
                                    : Colors.black.withValues(alpha: 0.12),
                                onSeek: ctrl.seekTo,
                              );
                            },
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 8),
                    // Right: Claymorphic Play/Pause, Next & Close controls
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Semantics(
                          button: true,
                          label: ctrl.isPlaying ? 'Pause' : 'Play',
                          child: ClayTapScale(
                            onTap: ctrl.togglePlayPause,
                            child: Container(
                              width: 34,
                              height: 34,
                              decoration: ClayDecorations.coralOrb(
                                radius: 999,
                                depth: 0.65,
                              ),
                              alignment: Alignment.center,
                              child: ctrl.isBuffering
                                  ? const SizedBox(
                                      width: 15,
                                      height: 15,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                        color: ClayPalette.playerPlum,
                                      ),
                                    )
                                  : Icon(
                                      ctrl.isPlaying
                                          ? Icons.pause_rounded
                                          : Icons.play_arrow_rounded,
                                      size: 20,
                                      color: ClayPalette.playerPlum,
                                    ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 6),
                        Semantics(
                          button: true,
                          label: 'Next',
                          child: ClayTapScale(
                            onTap: ctrl.playNext,
                            child: ClayContainer(
                              width: 32,
                              height: 32,
                              radius: 999,
                              depth: 0.55,
                              color: clay.surface,
                              padding: EdgeInsets.zero,
                              child: Center(
                                child: Icon(
                                  Icons.skip_next_rounded,
                                  size: 19,
                                  color: clay.textPrimary,
                                ),
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 6),
                        Semantics(
                          button: true,
                          label: 'Close Mini Player',
                          child: ClayTapScale(
                            onTap: ctrl.stopAndDismiss,
                            child: ClayContainer(
                              width: 32,
                              height: 32,
                              radius: 999,
                              depth: 0.55,
                              color: clay.surface,
                              padding: EdgeInsets.zero,
                              child: Center(
                                child: Icon(
                                  Icons.close_rounded,
                                  size: 17,
                                  color: clay.textSecondary,
                                ),
                              ),
                            ),
                          ),
                        ),
                      ],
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
          fit: BoxFit.cover,
          errorBuilder: (_, __, ___) => _artFallback(clay),
        );
      }
      return CachedNetworkImage(
        imageUrl: art,
        memCacheWidth: 200,
        fit: BoxFit.cover,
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
        size: 22,
      ),
    );
  }
}
