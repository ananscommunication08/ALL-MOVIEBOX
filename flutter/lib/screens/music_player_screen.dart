import 'dart:ui' as ui;
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../theme/clay_theme.dart';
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
  static const Color _defaultGlowPrimary = Color(0xFFFF2E93);
  static const Color _defaultGlowSecondary = Color(0xFF00D2FF);

  List<SaavnSongTrack> _tracks = [];
  int _currentIndex = 0;
  bool _isLoadingTracks = true;
  bool _isLoadingAudio = false;
  bool _shuffle = false;
  bool _repeatOne = false;
  String? _errorMsg;
  VideoPlayerController? _audioController;
  bool _advancedOnComplete = false;

  Color _glowPrimary = _defaultGlowPrimary;
  Color _glowSecondary = _defaultGlowSecondary;
  String _lastPaletteUrl = '';
  int _paletteGen = 0;
  ImageStream? _paletteStream;
  ImageStreamListener? _paletteListener;

  @override
  void initState() {
    super.initState();
    SystemChrome.setSystemUIOverlayStyle(
      const SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: Brightness.light,
        statusBarBrightness: Brightness.dark,
      ),
    );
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
      final url = _currentArtworkUrl();
      if (url.isNotEmpty) {
        _extractGlowColors(url);
      }
    }
  }

  @override
  void dispose() {
    _clearPaletteListener();
    final c = _audioController;
    _audioController = null;
    c?.removeListener(_onAudioTick);
    c?.dispose();
    super.dispose();
  }

  String _currentArtworkUrl() {
    final currentTrack = _tracks.isNotEmpty ? _tracks[_currentIndex] : null;
    return currentTrack?.imageUrl ?? widget.mediaItem?.imageUrl ?? '';
  }

  void _clearPaletteListener() {
    if (_paletteStream != null && _paletteListener != null) {
      _paletteStream!.removeListener(_paletteListener!);
    }
    _paletteStream = null;
    _paletteListener = null;
  }

  void _extractGlowColors(String url) {
    if (url.isEmpty || url == _lastPaletteUrl) return;
    _lastPaletteUrl = url;
    final gen = ++_paletteGen;
    _clearPaletteListener();

    final provider = CachedNetworkImageProvider(url);
    final stream = provider.resolve(ImageConfiguration.empty);
    late final ImageStreamListener listener;
    listener = ImageStreamListener(
      (ImageInfo info, bool _) async {
        _clearPaletteListener();
        try {
          final byteData = await info.image.toByteData(
            format: ui.ImageByteFormat.rawRgba,
          );
          if (!mounted || gen != _paletteGen || byteData == null) return;
          final (c1, c2) = _pickGlowColorsFromRgba(
            byteData,
            info.image.width,
            info.image.height,
          );
          if (!mounted || gen != _paletteGen) return;
          setState(() {
            _glowPrimary = c1;
            _glowSecondary = c2;
          });
        } catch (_) {
          // Keep current glow palette gracefully on decode errors
        }
      },
      onError: (_, __) => _clearPaletteListener(),
    );
    _paletteStream = stream;
    _paletteListener = listener;
    stream.addListener(listener);
  }

  (Color, Color) _pickGlowColorsFromRgba(
    ByteData rgba,
    int width,
    int height,
  ) {
    if (width <= 0 || height <= 0) {
      return (_defaultGlowPrimary, _defaultGlowSecondary);
    }
    const bins = 12;
    final binWeight = List<double>.filled(bins, 0.0);
    final binR = List<double>.filled(bins, 0.0);
    final binG = List<double>.filled(bins, 0.0);
    final binB = List<double>.filled(bins, 0.0);

    final stepX = (width / 16).floor().clamp(1, width);
    final stepY = (height / 16).floor().clamp(1, height);
    final totalBytes = rgba.lengthInBytes;

    for (var y = 0; y < height; y += stepY) {
      for (var x = 0; x < width; x += stepX) {
        final offset = (y * width + x) * 4;
        if (offset + 3 >= totalBytes) continue;
        final r = rgba.getUint8(offset);
        final g = rgba.getUint8(offset + 1);
        final b = rgba.getUint8(offset + 2);
        final a = rgba.getUint8(offset + 3);
        if (a < 140) continue;

        final hsv = HSVColor.fromColor(Color.fromARGB(255, r, g, b));
        if (hsv.value < 0.14 || hsv.saturation < 0.16) continue;

        final w = (hsv.saturation * hsv.saturation) * (0.35 + 0.65 * hsv.value);
        final binIdx = ((hsv.hue % 360.0) / 30.0).floor().clamp(0, bins - 1);
        binWeight[binIdx] += w;
        binR[binIdx] += r * w;
        binG[binIdx] += g * w;
        binB[binIdx] += b * w;
      }
    }

    var bestBin = -1;
    var bestWeight = 0.0;
    for (var i = 0; i < bins; i++) {
      if (binWeight[i] > bestWeight) {
        bestWeight = binWeight[i];
        bestBin = i;
      }
    }

    if (bestBin < 0 || bestWeight <= 0) {
      return (_defaultGlowPrimary, _defaultGlowSecondary);
    }

    Color boostVibrant(int bin) {
      final w = binWeight[bin];
      final raw = Color.fromARGB(
        255,
        (binR[bin] / w).round().clamp(0, 255),
        (binG[bin] / w).round().clamp(0, 255),
        (binB[bin] / w).round().clamp(0, 255),
      );
      final hsl = HSLColor.fromColor(raw);
      return hsl
          .withSaturation(hsl.saturation.clamp(0.72, 1.0))
          .withLightness(hsl.lightness.clamp(0.48, 0.64))
          .toColor();
    }

    final primary = boostVibrant(bestBin);

    var secondBin = -1;
    var secondWeight = 0.0;
    for (var i = 0; i < bins; i++) {
      final diff = (i - bestBin).abs();
      final cyclicDist = diff > bins / 2 ? bins - diff : diff;
      if (cyclicDist < 2) continue;
      if (binWeight[i] > secondWeight) {
        secondWeight = binWeight[i];
        secondBin = i;
      }
    }

    final secondary = secondBin >= 0 && secondWeight > bestWeight * 0.18
        ? boostVibrant(secondBin)
        : HSLColor.fromColor(primary)
            .withHue((HSLColor.fromColor(primary).hue + 78.0) % 360.0)
            .withSaturation(0.92)
            .withLightness(0.58)
            .toColor();

    return (primary, secondary);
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

  void _seekRelative(int seconds) {
    final c = _audioController;
    if (c == null || !c.value.isInitialized) return;
    final target = c.value.position + Duration(seconds: seconds);
    final clamped = target < Duration.zero
        ? Duration.zero
        : (target > c.value.duration ? c.value.duration : target);
    c.seekTo(clamped);
  }

  void _playNextTrack() {
    if (_tracks.isEmpty) return;
    if (_shuffle && _tracks.length > 1) {
      final next = (_currentIndex + 3) % _tracks.length;
      _playTrackAt(
        next == _currentIndex ? (_currentIndex + 1) % _tracks.length : next,
      );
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
    final art = track.imageUrl.isNotEmpty
        ? track.imageUrl
        : (widget.mediaItem?.imageUrl ?? '');
    if (art.isNotEmpty) {
      _extractGlowColors(art);
    }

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
        if (fetched.imageUrl.isNotEmpty) {
          _extractGlowColors(fetched.imageUrl);
        }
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
                color: const Color(0xFF171324).withValues(alpha: 0.96),
                borderRadius: BorderRadius.circular(14),
                border: Border.all(
                  color: _glowPrimary.withValues(alpha: 0.25),
                ),
              ),
              padding: const EdgeInsets.fromLTRB(14, 12, 14, 14),
              child: Column(
                children: [
                  Container(
                    width: 44,
                    height: 5,
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.26),
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                  const SizedBox(height: 12),
                  const Text(
                    'Up Next Queue',
                    style: TextStyle(
                      color: Colors.white,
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
                                                color: clay.canvasDeep,
                                              ),
                                              errorWidget: (_, __, ___) =>
                                                  _queueArtFallback(),
                                            )
                                          : _queueArtFallback(),
                                    ),
                                    if (active)
                                      Container(
                                        decoration: BoxDecoration(
                                          color: _glowPrimary.withValues(
                                            alpha: 0.34,
                                          ),
                                          borderRadius:
                                              BorderRadius.circular(6),
                                        ),
                                        alignment: Alignment.center,
                                        child: Container(
                                          width: 30,
                                          height: 30,
                                          decoration: BoxDecoration(
                                            gradient: LinearGradient(
                                              colors: [
                                                _glowPrimary,
                                                _glowSecondary,
                                              ],
                                            ),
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
                                      ? _glowSecondary
                                      : Colors.white.withValues(alpha: 0.88),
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

  Widget _queueArtFallback() {
    return Container(
      color: const Color(0xFF231E34),
      alignment: Alignment.center,
      child: Icon(
        Icons.music_note_rounded,
        color: _glowSecondary,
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
    final currentTrack = _tracks.isNotEmpty ? _tracks[_currentIndex] : null;
    final artworkUrl =
        currentTrack?.imageUrl ?? widget.mediaItem?.imageUrl ?? '';
    final titleText =
        currentTrack?.title ?? widget.mediaItem?.title ?? 'Playing';
    final artistText = (currentTrack?.artist ?? '').isNotEmpty
        ? currentTrack!.artist
        : (widget.mediaItem?.subtitle ?? '');

    final val = _audioController?.value;
    final initialized = val != null && val.isInitialized;
    final pos = initialized ? val.position : Duration.zero;
    final dur = initialized
        ? val.duration
        : Duration(seconds: currentTrack?.durationSec ?? 0);

    return Scaffold(
      backgroundColor: const Color(0xFF0A0912),
      body: Stack(
        fit: StackFit.expand,
        children: [
          // Blurred Currently Playing Song Image Backdrop (~35% blur, no static gradient)
          if (artworkUrl.isNotEmpty)
            Positioned.fill(
              child: ImageFiltered(
                imageFilter: ui.ImageFilter.blur(sigmaX: 28, sigmaY: 28),
                child: CachedNetworkImage(
                  imageUrl: artworkUrl,
                  memCacheWidth: 400,
                  fit: BoxFit.cover,
                  placeholder: (_, __) =>
                      const ColoredBox(color: Color(0xFF100E1B)),
                  errorWidget: (_, __, ___) =>
                      const ColoredBox(color: Color(0xFF100E1B)),
                ),
              ),
            )
          else
            const Positioned.fill(
              child: ColoredBox(color: Color(0xFF100E1B)),
            ),
          // Dark Translucent Contrast Veil over Blurred Artwork
          Positioned.fill(
            child: IgnorePointer(
              child: ColoredBox(
                color: Colors.black.withValues(alpha: 0.52),
              ),
            ),
          ),
          // Foreground Interactive Player Layout
          SafeArea(
            child: LayoutBuilder(
              builder: (context, constraints) {
                final discSize =
                    (constraints.maxHeight * 0.34).clamp(164.0, 256.0);
                final compact = constraints.maxHeight < 620;

                return Padding(
                  padding: const EdgeInsets.fromLTRB(22, 10, 22, 16),
                  child: Column(
                    children: [
                      // Top Bar: Back Button + 'Playing' + Queue Menu Button
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          _NeonGlassCircleButton(
                            icon: Icons.arrow_back_rounded,
                            tooltip: 'Close Player',
                            borderColor: _glowPrimary.withValues(alpha: 0.48),
                            size: 48,
                            iconSize: 22,
                            onTap: () => Navigator.of(context).pop(),
                          ),
                          const Text(
                            'Playing',
                            style: TextStyle(
                              color: Colors.white,
                              fontSize: 17,
                              fontWeight: FontWeight.w700,
                              letterSpacing: 0.2,
                            ),
                          ),
                          _NeonGlassCircleButton(
                            icon: Icons.more_vert_rounded,
                            tooltip: 'Queue',
                            borderColor: _glowSecondary.withValues(alpha: 0.44),
                            size: 48,
                            iconSize: 22,
                            onTap: _openQueueSheet,
                          ),
                        ],
                      ),
                      const Spacer(flex: 2),
                      // Center Circular Artwork with Dynamic Thumbnail-Driven Glow & Neon Ring
                      if (_isLoadingTracks)
                        SizedBox(
                          height: discSize,
                          child: Center(
                            child: CircularProgressIndicator(
                              color: _glowSecondary,
                            ),
                          ),
                        )
                      else
                        AnimatedContainer(
                          duration: const Duration(milliseconds: 450),
                          width: discSize,
                          height: discSize,
                          padding: const EdgeInsets.all(3.0),
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            gradient: SweepGradient(
                              colors: [
                                _glowPrimary,
                                _glowSecondary,
                                _glowPrimary,
                              ],
                            ),
                            boxShadow: [
                              BoxShadow(
                                color: _glowPrimary.withValues(alpha: 0.50),
                                blurRadius: 42,
                                spreadRadius: 2,
                                offset: const Offset(-10, -6),
                              ),
                              BoxShadow(
                                color: _glowSecondary.withValues(alpha: 0.44),
                                blurRadius: 42,
                                spreadRadius: 2,
                                offset: const Offset(10, 10),
                              ),
                            ],
                          ),
                          child: ClipOval(
                            child: artworkUrl.isNotEmpty
                                ? CachedNetworkImage(
                                    imageUrl: artworkUrl,
                                    memCacheWidth: 500,
                                    fit: BoxFit.cover,
                                    placeholder: (_, __) => Container(
                                      color: const Color(0xFF1A1628),
                                    ),
                                    errorWidget: (_, __, ___) =>
                                        _centerArtFallback(discSize),
                                  )
                                : _centerArtFallback(discSize),
                          ),
                        ),
                      SizedBox(height: compact ? 18 : 26),
                      // Centered Song Title & Optional Artist Subtitle
                      Text(
                        titleText,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 23,
                          fontWeight: FontWeight.w800,
                          letterSpacing: -0.2,
                          height: 1.2,
                        ),
                      ),
                      if (artistText.isNotEmpty) ...[
                        const SizedBox(height: 5),
                        Text(
                          artistText,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: Colors.white.withValues(alpha: 0.72),
                            fontSize: 13.5,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                      if (_errorMsg != null) ...[
                        const SizedBox(height: 8),
                        Text(
                          _errorMsg!,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: _glowPrimary,
                            fontSize: 12.5,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                      const Spacer(flex: 2),
                      // Shuffle & Repeat Centered Above Primary Playback Controls
                      Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Tooltip(
                            message: 'Shuffle',
                            child: InkWell(
                              onTap: () => setState(() => _shuffle = !_shuffle),
                              borderRadius: BorderRadius.circular(999),
                              child: Padding(
                                padding: const EdgeInsets.all(10),
                                child: Icon(
                                  Icons.shuffle_rounded,
                                  size: 22,
                                  color: _shuffle
                                      ? _glowSecondary
                                      : Colors.white.withValues(alpha: 0.85),
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(width: 72),
                          Tooltip(
                            message: 'Repeat',
                            child: InkWell(
                              onTap: () =>
                                  setState(() => _repeatOne = !_repeatOne),
                              borderRadius: BorderRadius.circular(999),
                              child: Padding(
                                padding: const EdgeInsets.all(10),
                                child: Icon(
                                  _repeatOne
                                      ? Icons.repeat_one_rounded
                                      : Icons.repeat_rounded,
                                  size: 22,
                                  color: _repeatOne
                                      ? _glowPrimary
                                      : Colors.white.withValues(alpha: 0.85),
                                ),
                              ),
                            ),
                          ),
                        ],
                      ),
                      SizedBox(height: compact ? 10 : 16),
                      // 5 Main Playback Controls: Prev, -10s, Glowing Gradient Play/Pause, +10s, Next
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                        children: [
                          _PlainWhiteIconButton(
                            icon: Icons.skip_previous_rounded,
                            tooltip: 'Previous',
                            size: 28,
                            onTap: _playPrevTrack,
                          ),
                          _PlainWhiteIconButton(
                            icon: Icons.replay_10_rounded,
                            tooltip: 'Replay 10s',
                            size: 28,
                            onTap: () => _seekRelative(-10),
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
                            child: Tooltip(
                              message:
                                  (val?.isPlaying ?? false) ? 'Pause' : 'Play',
                              child: AnimatedContainer(
                                duration: const Duration(milliseconds: 400),
                                width: 70,
                                height: 70,
                                decoration: BoxDecoration(
                                  shape: BoxShape.circle,
                                  gradient: LinearGradient(
                                    begin: Alignment.bottomLeft,
                                    end: Alignment.topRight,
                                    colors: [_glowPrimary, _glowSecondary],
                                  ),
                                  boxShadow: [
                                    BoxShadow(
                                      color:
                                          _glowPrimary.withValues(alpha: 0.42),
                                      blurRadius: 22,
                                      offset: const Offset(-4, 4),
                                    ),
                                    BoxShadow(
                                      color: _glowSecondary.withValues(
                                        alpha: 0.36,
                                      ),
                                      blurRadius: 22,
                                      offset: const Offset(4, -2),
                                    ),
                                  ],
                                ),
                                child: _isLoadingAudio
                                    ? const Padding(
                                        padding: EdgeInsets.all(22),
                                        child: CircularProgressIndicator(
                                          color: Colors.white,
                                          strokeWidth: 2.8,
                                        ),
                                      )
                                    : Icon(
                                        (val?.isPlaying ?? false)
                                            ? Icons.pause_rounded
                                            : Icons.play_arrow_rounded,
                                        color: Colors.white,
                                        size: 36,
                                      ),
                              ),
                            ),
                          ),
                          _PlainWhiteIconButton(
                            icon: Icons.forward_10_rounded,
                            tooltip: 'Forward 10s',
                            size: 28,
                            onTap: () => _seekRelative(10),
                          ),
                          _PlainWhiteIconButton(
                            icon: Icons.skip_next_rounded,
                            tooltip: 'Next',
                            size: 28,
                            onTap: _playNextTrack,
                          ),
                        ],
                      ),
                      const Spacer(),
                      // Bottom Neon Gradient Waveform Seekbar + Timestamps
                      _GradientWaveformSeekBar(
                        position: pos,
                        duration: dur,
                        startColor: _glowPrimary,
                        endColor: _glowSecondary,
                        unplayedColor: Colors.white.withValues(alpha: 0.24),
                        onSeek: (target) {
                          if (initialized) {
                            _audioController!.seekTo(target);
                          }
                        },
                      ),
                      const SizedBox(height: 6),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Text(
                            _formatDuration(pos),
                            style: TextStyle(
                              color: Colors.white.withValues(alpha: 0.72),
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            _formatDuration(dur),
                            style: TextStyle(
                              color: Colors.white.withValues(alpha: 0.72),
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }

  Widget _centerArtFallback(double discSize) {
    return Container(
      color: const Color(0xFF1A1628),
      alignment: Alignment.center,
      child: Icon(
        Icons.music_note_rounded,
        size: discSize * 0.28,
        color: _glowSecondary,
      ),
    );
  }
}

class _NeonGlassCircleButton extends StatelessWidget {
  const _NeonGlassCircleButton({
    required this.icon,
    required this.tooltip,
    required this.borderColor,
    required this.onTap,
    this.size = 48,
    this.iconSize = 22,
  });

  final IconData icon;
  final String tooltip;
  final Color borderColor;
  final VoidCallback onTap;
  final double size;
  final double iconSize;

  @override
  Widget build(BuildContext context) {
    return ClayTapScale(
      onTap: onTap,
      child: Tooltip(
        message: tooltip,
        child: Container(
          width: size,
          height: size,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: Colors.white.withValues(alpha: 0.08),
            border: Border.all(color: borderColor, width: 1.2),
          ),
          alignment: Alignment.center,
          child: Icon(icon, color: Colors.white, size: iconSize),
        ),
      ),
    );
  }
}

class _PlainWhiteIconButton extends StatelessWidget {
  const _PlainWhiteIconButton({
    required this.icon,
    required this.tooltip,
    required this.onTap,
    this.size = 28,
  });

  final IconData icon;
  final String tooltip;
  final VoidCallback onTap;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(999),
        child: SizedBox(
          width: 48,
          height: 48,
          child: Icon(
            icon,
            color: Colors.white.withValues(alpha: 0.92),
            size: size,
          ),
        ),
      ),
    );
  }
}

class _GradientWaveformSeekBar extends StatelessWidget {
  const _GradientWaveformSeekBar({
    required this.position,
    required this.duration,
    required this.startColor,
    required this.endColor,
    required this.unplayedColor,
    required this.onSeek,
  });

  final Duration position;
  final Duration duration;
  final Color startColor;
  final Color endColor;
  final Color unplayedColor;
  final ValueChanged<Duration> onSeek;

  static const List<double> _barHeights = [
    0.22, 0.34, 0.60, 0.42, 0.78, 0.50, 0.88, 0.48, 0.66, 0.94,
    0.58, 0.82, 0.44, 0.72, 0.56, 0.36, 0.64, 0.85, 0.48, 0.76,
    0.52, 0.90, 0.62, 0.42, 0.78, 0.55, 0.84, 0.46, 0.70, 0.92,
    0.58, 0.74, 0.44, 0.66, 0.50, 0.82, 0.38, 0.60, 0.46, 0.28,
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
            height: 46,
            child: CustomPaint(
              size: Size(maxWidth, 46),
              painter: _WaveformBarsPainter(
                barHeights: _barHeights,
                fraction: fraction,
                startColor: startColor,
                endColor: endColor,
                unplayedColor: unplayedColor,
              ),
            ),
          ),
        );
      },
    );
  }
}

class _WaveformBarsPainter extends CustomPainter {
  const _WaveformBarsPainter({
    required this.barHeights,
    required this.fraction,
    required this.startColor,
    required this.endColor,
    required this.unplayedColor,
  });

  final List<double> barHeights;
  final double fraction;
  final Color startColor;
  final Color endColor;
  final Color unplayedColor;

  @override
  void paint(Canvas canvas, Size size) {
    if (barHeights.isEmpty || size.width <= 0 || size.height <= 0) return;

    final activeShader = LinearGradient(
      colors: [startColor, endColor],
    ).createShader(Rect.fromLTWH(0, 0, size.width, size.height));

    final activePaint = Paint()
      ..shader = activeShader
      ..style = PaintingStyle.fill;
    final unplayedPaint = Paint()
      ..color = unplayedColor
      ..style = PaintingStyle.fill;

    final count = barHeights.length;
    const barWidth = 3.4;
    final step = count > 1 ? (size.width - barWidth) / (count - 1) : 0.0;
    final centerY = size.height / 2;

    for (var i = 0; i < count; i++) {
      final t = count > 1 ? i / (count - 1) : 0.0;
      final isPlayed = fraction > 0 && t <= fraction;
      final h = (size.height * 0.88) * barHeights[i];
      final x = i * step;
      final rrect = RRect.fromRectAndRadius(
        Rect.fromLTWH(x, centerY - h / 2, barWidth, h),
        const Radius.circular(999),
      );
      canvas.drawRRect(rrect, isPlayed ? activePaint : unplayedPaint);
    }
  }

  @override
  bool shouldRepaint(covariant _WaveformBarsPainter oldDelegate) {
    return oldDelegate.fraction != fraction ||
        oldDelegate.startColor != startColor ||
        oldDelegate.endColor != endColor ||
        oldDelegate.unplayedColor != unplayedColor;
  }
}
