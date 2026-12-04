import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/jiosaavn_api_service.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

void showClayMusicPlayerSheet(
  BuildContext context, {
  SaavnMediaItem? mediaItem,
  List<SaavnSongTrack>? initialTracks,
  int initialIndex = 0,
}) {
  showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    useSafeArea: true,
    builder: (_) => _ClayMusicPlayerSheet(
      mediaItem: mediaItem,
      initialTracks: initialTracks,
      initialIndex: initialIndex,
    ),
  );
}

class _ClayMusicPlayerSheet extends StatefulWidget {
  const _ClayMusicPlayerSheet({
    this.mediaItem,
    this.initialTracks,
    this.initialIndex = 0,
  });

  final SaavnMediaItem? mediaItem;
  final List<SaavnSongTrack>? initialTracks;
  final int initialIndex;

  @override
  State<_ClayMusicPlayerSheet> createState() => _ClayMusicPlayerSheetState();
}

class _ClayMusicPlayerSheetState extends State<_ClayMusicPlayerSheet> {
  List<SaavnSongTrack> _tracks = [];
  int _currentIndex = 0;
  bool _isLoadingTracks = true;
  bool _isLoadingAudio = false;
  String? _errorMsg;
  VideoPlayerController? _audioController;
  bool _advancedOnComplete = false;

  @override
  void initState() {
    super.initState();
    _initQueue();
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
      if (_currentIndex + 1 < _tracks.length) {
        _playTrackAt(_currentIndex + 1);
      }
    }
    setState(() {});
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

  String _formatDuration(Duration d) {
    final totalSec = d.inSeconds;
    final mins = (totalSec ~/ 60).toString().padLeft(2, '0');
    final secs = (totalSec % 60).toString().padLeft(2, '0');
    return '$mins:$secs';
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final currentTrack =
        _tracks.isNotEmpty ? _tracks[_currentIndex] : null;
    final val = _audioController?.value;
    final initialized = val != null && val.isInitialized;
    final pos = initialized ? val.position : Duration.zero;
    final dur = initialized
        ? val.duration
        : Duration(seconds: currentTrack?.durationSec ?? 0);
    final maxMs = dur.inMilliseconds > 0 ? dur.inMilliseconds.toDouble() : 1.0;
    final curMs =
        pos.inMilliseconds.clamp(0, maxMs.toInt()).toDouble();

    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
      child: ClayContainer(
        radius: 30,
        depth: 1.2,
        color: clay.surfaceElevated,
        padding: const EdgeInsets.fromLTRB(18, 12, 18, 18),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 46,
              height: 5,
              decoration: ClayDecorations.inset(
                clay,
                color: clay.canvasDeep,
                radius: 99,
              ),
            ),
            const SizedBox(height: 14),
            if (_isLoadingTracks)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 42),
                child: CircularProgressIndicator(color: ClayPalette.emerald),
              )
            else ...[
              Row(
                children: [
                  ClayContainer(
                    width: 68,
                    height: 68,
                    radius: 18,
                    depth: 0.8,
                    color: clay.surface,
                    padding: const EdgeInsets.all(3),
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(15),
                      child: CachedNetworkImage(
                        imageUrl: currentTrack?.imageUrl ??
                            widget.mediaItem?.imageUrl ??
                            '',
                        memCacheWidth: 200,
                        fit: BoxFit.cover,
                        errorWidget: (_, __, ___) => Container(
                          color: clay.canvasDeep,
                          child: const Icon(
                            Icons.music_note_rounded,
                            color: ClayPalette.emerald,
                          ),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          currentTrack?.title ??
                              widget.mediaItem?.title ??
                              'Music Player',
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: clay.textPrimary,
                            fontSize: 16,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        if ((currentTrack?.artist ?? '').isNotEmpty) ...[
                          const SizedBox(height: 3),
                          Text(
                            currentTrack!.artist,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: clay.textSecondary,
                              fontSize: 12.5,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                  ClayIconButton(
                    icon: Icons.close_rounded,
                    tooltip: 'Close Player',
                    onTap: () => Navigator.of(context).pop(),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (_errorMsg != null)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 6),
                  child: Text(
                    _errorMsg!,
                    style: const TextStyle(
                      color: ClayPalette.rose,
                      fontSize: 12.5,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              SliderTheme(
                data: SliderTheme.of(context).copyWith(
                  activeTrackColor: ClayPalette.emerald,
                  inactiveTrackColor: clay.canvasDeep,
                  thumbColor: ClayPalette.emerald,
                  trackHeight: 4,
                  thumbShape:
                      const RoundSliderThumbShape(enabledThumbRadius: 7),
                ),
                child: Slider(
                  value: curMs,
                  min: 0,
                  max: maxMs,
                  onChanged: initialized
                      ? (v) => _audioController!
                          .seekTo(Duration(milliseconds: v.toInt()))
                      : null,
                ),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Text(
                      _formatDuration(pos),
                      style: TextStyle(
                        color: clay.textMuted,
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      _formatDuration(dur),
                      style: TextStyle(
                        color: clay.textMuted,
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  ClayIconButton(
                    icon: Icons.skip_previous_rounded,
                    tooltip: 'Previous',
                    onTap: _currentIndex > 0
                        ? () => _playTrackAt(_currentIndex - 1)
                        : () {},
                  ),
                  const SizedBox(width: 18),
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
                      width: 58,
                      height: 58,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        gradient: const LinearGradient(
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight,
                          colors: [
                            Color(0xFF34D399),
                            ClayPalette.emerald,
                            Color(0xFF047857),
                          ],
                        ),
                        boxShadow: [
                          BoxShadow(
                            color: ClayPalette.emerald.withValues(alpha: 0.42),
                            offset: const Offset(3, 5),
                            blurRadius: 12,
                          ),
                        ],
                      ),
                      child: _isLoadingAudio
                          ? const Padding(
                              padding: EdgeInsets.all(16),
                              child: CircularProgressIndicator(
                                color: Colors.white,
                                strokeWidth: 2.5,
                              ),
                            )
                          : Icon(
                              (val?.isPlaying ?? false)
                                  ? Icons.pause_rounded
                                  : Icons.play_arrow_rounded,
                              color: Colors.white,
                              size: 32,
                            ),
                    ),
                  ),
                  const SizedBox(width: 18),
                  ClayIconButton(
                    icon: Icons.skip_next_rounded,
                    tooltip: 'Next',
                    onTap: _currentIndex + 1 < _tracks.length
                        ? () => _playTrackAt(_currentIndex + 1)
                        : () {},
                  ),
                ],
              ),
              if (_tracks.length > 1) ...[
                const SizedBox(height: 14),
                ConstrainedBox(
                  constraints: const BoxConstraints(maxHeight: 200),
                  child: ListView.separated(
                    shrinkWrap: true,
                    itemCount: _tracks.length,
                    separatorBuilder: (_, __) => const SizedBox(height: 8),
                    itemBuilder: (context, idx) {
                      final t = _tracks[idx];
                      final active = idx == _currentIndex;
                      return ClayTapScale(
                        onTap: () => _playTrackAt(idx),
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 9,
                          ),
                          decoration: active
                              ? ClayDecorations.puffy(
                                  clay,
                                  color: Color.lerp(
                                    clay.surface,
                                    ClayPalette.emerald,
                                    clay.isDark ? 0.25 : 0.14,
                                  ),
                                  radius: 14,
                                  depth: 0.55,
                                  borderColor: ClayPalette.emerald
                                      .withValues(alpha: 0.6),
                                )
                              : ClayDecorations.inset(clay, radius: 14),
                          child: Row(
                            children: [
                              Icon(
                                active
                                    ? Icons.graphic_eq_rounded
                                    : Icons.music_note_rounded,
                                size: 17,
                                color: active
                                    ? ClayPalette.emerald
                                    : clay.textMuted,
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Text(
                                  t.title,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: clay.textPrimary,
                                    fontSize: 13,
                                    fontWeight: active
                                        ? FontWeight.w800
                                        : FontWeight.w600,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
                ),
              ],
            ],
          ],
        ),
      ),
    );
  }
}
