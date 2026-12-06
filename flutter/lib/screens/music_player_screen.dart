import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_player_overlays.dart';
import '../widgets/clay_widgets.dart';

class MusicPlayerScreen extends StatefulWidget {
  const MusicPlayerScreen({
    super.key,
    this.mediaItem,
    this.initialTracks,
    this.initialIndex = 0,
    this.autoStart = true,
  });

  final SaavnMediaItem? mediaItem;
  final List<SaavnSongTrack>? initialTracks;
  final int initialIndex;
  final bool autoStart;

  @override
  State<MusicPlayerScreen> createState() => _MusicPlayerScreenState();
}

class _MusicPlayerScreenState extends State<MusicPlayerScreen> {
  List<SaavnSongTrack> _tracks = [];
  int _currentIndex = 0;
  bool _isLoadingTracks = true;
  bool _isLoadingAudio = false;
  bool _isFavorite = false;
  bool _shuffle = false;
  bool _repeatOne = false;
  String? _errorMsg;
  VideoPlayerController? _audioController;
  bool _advancedOnComplete = false;

  @override
  void initState() {
    super.initState();
    if (widget.autoStart) {
      _initQueue();
    } else {
      _tracks = widget.initialTracks != null
          ? List<SaavnSongTrack>.of(widget.initialTracks!)
          : [];
      _currentIndex = _tracks.isNotEmpty
          ? widget.initialIndex.clamp(0, _tracks.length - 1)
          : 0;
      _isLoadingTracks = false;
    }
  }

  @override
  void dispose() {
    final c = _audioController;
    _audioController = null;
    c?.removeListener(_onAudioTick);
    c?.dispose();
    super.dispose();
  }

  Future<void> _initQueue() async {
    if (widget.initialTracks != null && widget.initialTracks!.isNotEmpty) {
      setState(() {
        _tracks = List<SaavnSongTrack>.of(widget.initialTracks!);
        _currentIndex = widget.initialIndex.clamp(0, _tracks.length - 1);
        _isLoadingTracks = false;
      });
      await _playTrackAt(_currentIndex);
      return;
    }

    if (widget.mediaItem == null) {
      setState(() {
        _isLoadingTracks = false;
        _errorMsg = 'No track selected';
      });
      return;
    }

    final resolved =
        await JioSaavnApiService.resolveTracksForMediaItem(widget.mediaItem!);
    if (!mounted) return;
    if (resolved.isEmpty) {
      setState(() {
        _isLoadingTracks = false;
        _errorMsg = 'Could not load audio tracks';
      });
      return;
    }

    setState(() {
      _tracks = resolved;
      _currentIndex = 0;
      _isLoadingTracks = false;
    });
    await _playTrackAt(0);
  }

  void _onAudioTick() {
    if (!mounted) return;
    final c = _audioController;
    if (c == null) return;
    final v = c.value;
    if (v.isInitialized &&
        v.duration > Duration.zero &&
        v.position >= v.duration - const Duration(milliseconds: 300) &&
        !_advancedOnComplete) {
      _advancedOnComplete = true;
      if (_repeatOne) {
        c.seekTo(Duration.zero);
        c.play();
        _advancedOnComplete = false;
      } else {
        _playNextTrack();
      }
    }
    setState(() {});
  }

  void _playNextTrack() {
    if (_tracks.isEmpty) return;
    if (_shuffle && _tracks.length > 1) {
      final next = (_currentIndex + 3) % _tracks.length;
      _playTrackAt(next == _currentIndex ? (_currentIndex + 1) % _tracks.length : next);
      return;
    }
    if (_currentIndex + 1 < _tracks.length) {
      _playTrackAt(_currentIndex + 1);
    }
  }

  void _playPrevTrack() {
    if (_tracks.isEmpty) return;
    if (_currentIndex > 0) {
      _playTrackAt(_currentIndex - 1);
    }
  }

  Future<void> _playTrackAt(int index) async {
    if (index < 0 || index >= _tracks.length) return;
    setState(() {
      _currentIndex = index;
      _isLoadingAudio = true;
      _errorMsg = null;
      _advancedOnComplete = false;
    });

    final old = _audioController;
    _audioController = null;
    if (old != null) {
      old.removeListener(_onAudioTick);
      await old.dispose();
    }

    var track = _tracks[index];
    if (widget.autoStart) {
      AppStorageService.instance.recordAudioHistory(track);
    }
    var streamUrl = track.streamUrl;
    if (streamUrl.isEmpty && track.encryptedMediaUrl.isNotEmpty) {
      streamUrl =
          JioSaavnApiService.decryptMediaUrl(track.encryptedMediaUrl) ?? '';
    }
    if (streamUrl.isEmpty && track.id.isNotEmpty) {
      final fetched = await JioSaavnApiService.getSongDetails(track.id);
      if (fetched != null && fetched.streamUrl.isNotEmpty) {
        track = fetched;
        streamUrl = fetched.streamUrl;
        _tracks[index] = fetched;
      }
    }

    if (!mounted) return;
    if (streamUrl.isEmpty) {
      setState(() {
        _isLoadingAudio = false;
        _errorMsg = 'Stream unavailable for this song';
      });
      return;
    }

    try {
      final controller = VideoPlayerController.networkUrl(
        Uri.parse(streamUrl),
      );
      await controller.initialize();
      if (!mounted) {
        await controller.dispose();
        return;
      }
      controller.addListener(_onAudioTick);
      await controller.play();
      setState(() {
        _audioController = controller;
        _isLoadingAudio = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _isLoadingAudio = false;
        _errorMsg = 'Could not play audio stream';
      });
    }
  }

  void _openQueueSheet() {
    if (_tracks.isEmpty) return;
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) {
        final clay = context.clay;
        final sheetWidth = MediaQuery.sizeOf(ctx).width;
        final crossAxisCount = sheetWidth >= 600 ? 6 : 4;
        return SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
            child: Container(
              height: MediaQuery.sizeOf(ctx).height * 0.58,
              decoration: BoxDecoration(
                color: clay.isDark
                    ? clay.surfaceElevated
                    : ClayPalette.playerLavender,
                borderRadius: BorderRadius.circular(10),
              ),
              padding: const EdgeInsets.fromLTRB(14, 12, 14, 14),
              child: Column(
                children: [
                  Container(
                    width: 44,
                    height: 5,
                    decoration: BoxDecoration(
                      color: const Color(0xFFB7AEDF),
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Up Next Queue',
                    style: TextStyle(
                      color: clay.isDark
                          ? clay.textPrimary
                          : ClayPalette.playerPlum,
                      fontSize: 16,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: GridView.builder(
                      itemCount: _tracks.length,
                      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                        crossAxisCount: crossAxisCount,
                        mainAxisSpacing: 12,
                        crossAxisSpacing: 8,
                        childAspectRatio: 0.60,
                      ),
                      itemBuilder: (_, idx) {
                        final t = _tracks[idx];
                        final active = idx == _currentIndex;
                        return ClayTapScale(
                          onTap: () {
                            Navigator.of(ctx).pop();
                            _playTrackAt(idx);
                          },
                          child: Column(
                            children: [
                              Expanded(
                                child: Stack(
                                  fit: StackFit.expand,
                                  children: [
                                    ClipRRect(
                                      borderRadius: BorderRadius.circular(6),
                                      child: t.imageUrl.isNotEmpty
                                          ? CachedNetworkImage(
                                              imageUrl: t.imageUrl,
                                              memCacheWidth: 200,
                                              fit: BoxFit.cover,
                                              placeholder: (_, __) => Container(
                                                color: clay.surfacePressed,
                                              ),
                                              errorWidget: (_, __, ___) =>
                                                  _queueArtFallback(clay),
                                            )
                                          : _queueArtFallback(clay),
                                    ),
                                    if (active)
                                      Container(
                                        decoration: BoxDecoration(
                                          color: ClayPalette.coralPink
                                              .withValues(alpha: 0.34),
                                          borderRadius:
                                              BorderRadius.circular(6),
                                        ),
                                        alignment: Alignment.center,
                                        child: Container(
                                          width: 30,
                                          height: 30,
                                          decoration: const BoxDecoration(
                                            color: ClayPalette.coralPink,
                                            shape: BoxShape.circle,
                                          ),
                                          child: const Icon(
                                            Icons.graphic_eq_rounded,
                                            size: 18,
                                            color: Colors.white,
                                          ),
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                              const SizedBox(height: 5),
                              Text(
                                t.title,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  color: active
                                      ? ClayPalette.coralPinkDark
                                      : (clay.isDark
                                          ? clay.textPrimary
                                          : ClayPalette.playerPlum),
                                  fontSize: 11,
                                  fontWeight: active
                                      ? FontWeight.w800
                                      : FontWeight.w700,
                                  height: 1.15,
                                ),
                              ),
                            ],
                          ),
                        );
                      },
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

  Widget _queueArtFallback(ClayColors clay) {
    return Container(
      color: clay.surfacePressed,
      alignment: Alignment.center,
      child: const Icon(
        Icons.music_note_rounded,
        color: ClayPalette.emerald,
        size: 24,
      ),
    );
  }

  String _formatDuration(Duration d) {
    final totalSec = d.inSeconds;
    final mins = (totalSec ~/ 60).toString();
    final secs = (totalSec % 60).toString().padLeft(2, '0');
    return '$mins:$secs';
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final bgColor = clay.isDark ? clay.canvas : ClayPalette.playerLavender;
    final primaryText =
        clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;
    final secondaryText = clay.isDark
        ? clay.textSecondary
        : ClayPalette.playerPlum.withValues(alpha: 0.68);

    final currentTrack = _tracks.isNotEmpty ? _tracks[_currentIndex] : null;
    final artworkUrl =
        currentTrack?.imageUrl ?? widget.mediaItem?.imageUrl ?? '';
    final titleText =
        currentTrack?.title ?? widget.mediaItem?.title ?? 'Now Playing';
    final artistText = (currentTrack?.artist ?? '').isNotEmpty
        ? currentTrack!.artist
        : (widget.mediaItem?.subtitle ?? 'JioSaavn');

    final val = _audioController?.value;
    final initialized = val != null && val.isInitialized;
    final pos = initialized ? val.position : Duration.zero;
    final dur = initialized
        ? val.duration
        : Duration(seconds: currentTrack?.durationSec ?? 0);

    return Scaffold(
      backgroundColor: bgColor,
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) {
            final discSize =
                (constraints.maxHeight * 0.34).clamp(144.0, 244.0);
            final discPad = (discSize * 0.088).clamp(12.0, 22.0);
            final vGap = constraints.maxHeight < 620 ? 14.0 : 22.0;

            return Padding(
              padding: const EdgeInsets.fromLTRB(22, 12, 22, 18),
              child: Column(
                children: [
                  // Top Bar: Down button, "Now playing", More/Queue button
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      ClayPlayerCircleButton(
                        icon: Icons.keyboard_arrow_down_rounded,
                        tooltip: 'Close Player',
                        size: 46,
                        iconSize: 26,
                        onTap: () => Navigator.of(context).pop(),
                      ),
                      Text(
                        'Now playing',
                        style: TextStyle(
                          color: secondaryText,
                          fontSize: 15,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      ClayPlayerCircleButton(
                        icon: Icons.more_horiz_rounded,
                        tooltip: 'Queue',
                        size: 46,
                        iconSize: 23,
                        onTap: _openQueueSheet,
                      ),
                    ],
                  ),
                  const Spacer(),
                  // Clean Circular Clay Thumbnail (no surrounding wave rings)
                  if (_isLoadingTracks)
                    SizedBox(
                      height: discSize,
                      child: const Center(
                        child: CircularProgressIndicator(
                          color: ClayPalette.coralPink,
                        ),
                      ),
                    )
                  else
                    Container(
                      width: discSize,
                      height: discSize,
                      padding: EdgeInsets.all(discPad),
                      decoration: ClayDecorations.playerWhiteTile(
                        radius: 999,
                        depth: 1.4,
                      ),
                      child: ClipOval(
                        child: artworkUrl.isNotEmpty
                            ? CachedNetworkImage(
                                imageUrl: artworkUrl,
                                memCacheWidth: 500,
                                fit: BoxFit.cover,
                                placeholder: (_, __) => Container(
                                  color: ClayPalette.playerLavenderDeep,
                                ),
                                errorWidget: (_, __, ___) => Container(
                                  color: ClayPalette.playerLavenderDeep,
                                  child: Icon(
                                    Icons.music_note_rounded,
                                    size: discSize * 0.26,
                                    color: ClayPalette.coralPink,
                                  ),
                                ),
                              )
                            : Container(
                                color: ClayPalette.playerLavenderDeep,
                                child: Icon(
                                  Icons.music_note_rounded,
                                  size: discSize * 0.26,
                                  color: ClayPalette.coralPink,
                                ),
                              ),
                      ),
                    ),
                  const Spacer(),
                  // Song Title + Artist on left, Clay Heart button on right
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.center,
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              titleText,
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: primaryText,
                                fontSize: 22,
                                fontWeight: FontWeight.w800,
                                letterSpacing: -0.3,
                              ),
                            ),
                            if (artistText.isNotEmpty) ...[
                              const SizedBox(height: 4),
                              Text(
                                artistText,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: secondaryText,
                                  fontSize: 13.5,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ],
                          ],
                        ),
                      ),
                      const SizedBox(width: 12),
                      ClayPlayerCircleButton(
                        icon: _isFavorite
                            ? Icons.favorite_rounded
                            : Icons.favorite_border_rounded,
                        tooltip: 'Favorite',
                        size: 48,
                        iconSize: 22,
                        isActive: _isFavorite,
                        onTap: () => setState(() => _isFavorite = !_isFavorite),
                      ),
                    ],
                  ),
                  if (_errorMsg != null) ...[
                    const SizedBox(height: 8),
                    Text(
                      _errorMsg!,
                      style: const TextStyle(
                        color: ClayPalette.coralPinkDark,
                        fontSize: 12.5,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                  SizedBox(height: vGap),
                  // Waveform Progress Bar
                  _ClayWaveformSeekBar(
                    position: pos,
                    duration: dur,
                    unplayedColor: clay.isDark
                        ? clay.textMuted.withValues(alpha: 0.5)
                        : const Color(0xFFB1A8DC),
                    onSeek: (target) {
                      if (initialized) {
                        _audioController!.seekTo(target);
                      }
                    },
                  ),
                  const SizedBox(height: 8),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(
                        _formatDuration(pos),
                        style: TextStyle(
                          color: secondaryText,
                          fontSize: 12.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        _formatDuration(dur),
                        style: TextStyle(
                          color: secondaryText,
                          fontSize: 12.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
                  ),
                  SizedBox(height: vGap),
                  // 5 Bottom Playback Buttons
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      ClayPlayerCircleButton(
                        icon: Icons.shuffle_rounded,
                        tooltip: 'Shuffle',
                        size: 46,
                        iconSize: 21,
                        isActive: _shuffle,
                        onTap: () => setState(() => _shuffle = !_shuffle),
                      ),
                      ClayPlayerCircleButton(
                        icon: Icons.skip_previous_rounded,
                        tooltip: 'Previous',
                        size: 48,
                        iconSize: 24,
                        onTap: _playPrevTrack,
                      ),
                      ClayTapScale(
                        onTap: () {
                          final c = _audioController;
                          if (_isLoadingAudio) return;
                          if (c == null || !c.value.isInitialized) {
                            _playTrackAt(_currentIndex);
                            return;
                          }
                          if (c.value.isPlaying) {
                            c.pause();
                          } else {
                            c.play();
                          }
                          setState(() {});
                        },
                        child: Container(
                          width: 72,
                          height: 72,
                          decoration: ClayDecorations.coralOrb(
                            radius: 999,
                            depth: 1.15,
                          ),
                          child: _isLoadingAudio
                              ? const Padding(
                                  padding: EdgeInsets.all(22),
                                  child: CircularProgressIndicator(
                                    color: ClayPalette.playerPlum,
                                    strokeWidth: 2.8,
                                  ),
                                )
                              : Icon(
                                  (val?.isPlaying ?? false)
                                      ? Icons.pause_rounded
                                      : Icons.play_arrow_rounded,
                                  color: ClayPalette.playerPlum,
                                  size: 36,
                                ),
                        ),
                      ),
                      ClayPlayerCircleButton(
                        icon: Icons.skip_next_rounded,
                        tooltip: 'Next',
                        size: 48,
                        iconSize: 24,
                        onTap: _playNextTrack,
                      ),
                      ClayPlayerCircleButton(
                        icon: _repeatOne
                            ? Icons.repeat_one_rounded
                            : Icons.repeat_rounded,
                        tooltip: 'Repeat',
                        size: 46,
                        iconSize: 21,
                        isActive: _repeatOne,
                        onTap: () => setState(() => _repeatOne = !_repeatOne),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                ],
              ),
            );
          },
        ),
      ),
    );
  }
}

class _ClayWaveformSeekBar extends StatelessWidget {
  const _ClayWaveformSeekBar({
    required this.position,
    required this.duration,
    required this.unplayedColor,
    required this.onSeek,
  });

  final Duration position;
  final Duration duration;
  final Color unplayedColor;
  final ValueChanged<Duration> onSeek;

  static const List<double> _barHeights = [
    0.22, 0.35, 0.62, 0.42, 0.78, 0.52, 0.88, 0.48, 0.68, 0.94,
    0.58, 0.82, 0.44, 0.72, 0.56, 0.36, 0.64, 0.85, 0.48, 0.76,
    0.52, 0.90, 0.62, 0.42, 0.78, 0.55, 0.84, 0.46, 0.70, 0.92,
    0.58, 0.74, 0.44, 0.66, 0.50, 0.82, 0.38, 0.60, 0.46, 0.30,
  ];

  @override
  Widget build(BuildContext context) {
    final totalMs = duration.inMilliseconds;
    final fraction = totalMs > 0
        ? (position.inMilliseconds / totalMs).clamp(0.0, 1.0)
        : 0.0;

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxWidth = constraints.maxWidth > 0 ? constraints.maxWidth : 1.0;

        void seekAt(Offset localPos) {
          if (totalMs <= 0) return;
          final pct = (localPos.dx / maxWidth).clamp(0.0, 1.0);
          onSeek(Duration(milliseconds: (totalMs * pct).round()));
        }

        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTapDown: (d) => seekAt(d.localPosition),
          onHorizontalDragUpdate: (d) => seekAt(d.localPosition),
          child: SizedBox(
            height: 44,
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              crossAxisAlignment: CrossAxisAlignment.center,
              children: List.generate(_barHeights.length, (i) {
                final barFraction = i / (_barHeights.length - 1);
                final active = barFraction <= fraction;
                return Container(
                  width: 3.4,
                  height: 40 * _barHeights[i],
                  decoration: BoxDecoration(
                    color: active ? ClayPalette.coralPink : unplayedColor,
                    borderRadius: BorderRadius.circular(999),
                  ),
                );
              }),
            ),
          ),
        );
      },
    );
  }
}
