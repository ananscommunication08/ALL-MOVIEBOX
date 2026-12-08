import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/movie_models.dart';
import '../services/download_manager.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/music_playback_controller.dart';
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
    this.attachToController = false,
    this.isOffline = false,
  });

  final SaavnMediaItem? mediaItem;
  final List<SaavnSongTrack>? initialTracks;
  final int initialIndex;
  final bool autoStart;
  final bool attachToController;
  final bool isOffline;

  @override
  State<MusicPlayerScreen> createState() => _MusicPlayerScreenState();
}

class _MusicPlayerScreenState extends State<MusicPlayerScreen> {
  static const Color _defaultGlowPrimary = Color(0xFFFF2E93);
  static const Color _defaultGlowSecondary = Color(0xFF00D2FF);

  final MusicPlaybackController _controller = MusicPlaybackController.instance;

  List<SaavnSongTrack> _localTracks = [];
  int _localIndex = 0;
  bool _isLoadingTracks = true;
  bool _localShuffle = false;
  bool _localRepeatOne = false;
  String? _localErrorMsg;

  final ValueNotifier<int> _localQueueVersion = ValueNotifier<int>(0);
  final ValueNotifier<MusicProgressState> _localProgress =
      ValueNotifier<MusicProgressState>(const MusicProgressState());
  double _lyricsDragAccum = 0.0;

  Color _glowPrimary = _defaultGlowPrimary;
  Color _glowSecondary = _defaultGlowSecondary;
  String _lastPaletteUrl = '';
  int _paletteGen = 0;
  ImageStream? _paletteStream;
  ImageStreamListener? _paletteListener;

  bool get _useGlobalController =>
      widget.autoStart || widget.attachToController;

  bool _isLocalFileTrack(SaavnSongTrack track) {
    final url = track.streamUrl.trim();
    return url.isNotEmpty &&
        !url.startsWith('http://') &&
        !url.startsWith('https://');
  }

  bool get _isOfflinePlayback {
    if (widget.isOffline) return true;
    if (_useGlobalController && _controller.isOffline) return true;
    if (_tracks.isNotEmpty && _tracks.every(_isLocalFileTrack)) return true;
    return false;
  }

  @override
  void initState() {
    super.initState();
    _controller.beginSuppressMiniPlayer();
    SystemChrome.setSystemUIOverlayStyle(
      const SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: Brightness.light,
        statusBarBrightness: Brightness.dark,
      ),
    );
    if (_useGlobalController) {
      _controller.addListener(_onControllerUpdated);
      if (widget.attachToController) {
        _isLoadingTracks = false;
        final url = _currentArtworkUrl();
        if (url.isNotEmpty) _extractGlowColors(url);
      } else {
        unawaited(_startQueueViaController());
      }
    } else {
      _localTracks = widget.initialTracks != null
          ? List<SaavnSongTrack>.of(widget.initialTracks!)
          : [];
      _localIndex = _localTracks.isNotEmpty
          ? widget.initialIndex.clamp(0, _localTracks.length - 1)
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
    _controller.endSuppressMiniPlayer();
    if (_useGlobalController) {
      _controller.removeListener(_onControllerUpdated);
    }
    _clearPaletteListener();
    _localQueueVersion.dispose();
    _localProgress.dispose();
    super.dispose();
  }

  void _onControllerUpdated() {
    if (!mounted) return;
    final art = _currentArtworkUrl();
    if (art.isNotEmpty && art != _lastPaletteUrl) {
      _extractGlowColors(art);
    }
    setState(() {});
  }

  Future<void> _startQueueViaController() async {
    if (widget.initialTracks != null && widget.initialTracks!.isNotEmpty) {
      setState(() => _isLoadingTracks = false);
      await _controller.playQueue(
        widget.initialTracks!,
        initialIndex: widget.initialIndex,
        mediaItem: widget.mediaItem,
        isOffline: widget.isOffline,
      );
      final url = _currentArtworkUrl();
      if (url.isNotEmpty) _extractGlowColors(url);
      return;
    }

    if (widget.mediaItem == null) {
      setState(() {
        _isLoadingTracks = false;
        _localErrorMsg = 'No track selected';
      });
      return;
    }

    final resolved =
        await JioSaavnApiService.resolveTracksForMediaItem(widget.mediaItem!);
    if (!mounted) return;
    if (resolved.isEmpty) {
      setState(() {
        _isLoadingTracks = false;
        _localErrorMsg = 'Could not load audio tracks';
      });
      return;
    }

    setState(() => _isLoadingTracks = false);
    await _controller.playQueue(
      resolved,
      initialIndex: 0,
      mediaItem: widget.mediaItem,
    );
    final url = _currentArtworkUrl();
    if (url.isNotEmpty) _extractGlowColors(url);
  }

  List<SaavnSongTrack> get _tracks =>
      _useGlobalController ? _controller.tracks : _localTracks;

  int get _currentIndex =>
      _useGlobalController ? _controller.currentIndex : _localIndex;

  bool get _shuffle =>
      _useGlobalController ? _controller.shuffle : _localShuffle;

  bool get _repeatOne =>
      _useGlobalController ? _controller.repeatOne : _localRepeatOne;

  bool get _isPlaying => _useGlobalController ? _controller.isPlaying : false;

  bool get _isBuffering =>
      _useGlobalController ? _controller.isBuffering : false;

  String? get _errorMsg =>
      _localErrorMsg ?? (_useGlobalController ? _controller.errorMessage : null);

  String? get _currentLyrics =>
      _useGlobalController ? _controller.currentLyrics : null;

  String _currentArtworkUrl() {
    final track = _tracks.isNotEmpty
        ? _tracks[_currentIndex.clamp(0, _tracks.length - 1)]
        : null;
    return track?.imageUrl ??
        widget.mediaItem?.imageUrl ??
        _controller.activeMediaItem?.imageUrl ??
        '';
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

    final ImageProvider provider = (!url.startsWith('http') && File(url).existsSync())
        ? FileImage(File(url))
        : CachedNetworkImageProvider(url);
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
        } catch (_) {}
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

  void _downloadCurrentTrack() {
    if (_tracks.isEmpty) return;
    final currentTrack = _tracks[_currentIndex.clamp(0, _tracks.length - 1)];
    unawaited(DownloadManager.instance.enqueueAudioDownload(currentTrack));
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text('Downloading ${currentTrack.title}'),
        duration: const Duration(seconds: 2),
      ),
    );
  }

  void _openLyricsSheet() {
    final lyrics = _currentLyrics;
    if (lyrics == null || lyrics.trim().isEmpty) return;
    final track = _tracks.isNotEmpty
        ? _tracks[_currentIndex.clamp(0, _tracks.length - 1)]
        : null;

    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) {
        final clay = context.clay;
        final sheetBg =
            clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
        final screenSize = MediaQuery.sizeOf(ctx);
        final fixedWidth = (screenSize.width - 24).clamp(260.0, 600.0);
        return SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
            child: SizedBox(
              width: fixedWidth,
              height: screenSize.height * 0.68,
              child: Container(
                width: double.infinity,
                decoration: BoxDecoration(
                  color: sheetBg,
                  borderRadius: BorderRadius.circular(18),
                ),
                padding: const EdgeInsets.fromLTRB(18, 12, 18, 18),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Center(
                      child: Container(
                        width: 44,
                        height: 5,
                        decoration: BoxDecoration(
                          color: clay.textMuted.withValues(alpha: 0.4),
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Text(
                      track?.title ?? 'Lyrics',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 17,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    if ((track?.artist ?? '').isNotEmpty) ...[
                      const SizedBox(height: 2),
                      Text(
                        track!.artist,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: clay.textSecondary,
                          fontSize: 12.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
                    const SizedBox(height: 14),
                    Expanded(
                      child: SingleChildScrollView(
                        child: SizedBox(
                          width: double.infinity,
                          child: Text(
                            lyrics,
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              color: clay.textPrimary,
                              fontSize: 15,
                              fontWeight: FontWeight.w700,
                              height: 1.65,
                            ),
                          ),
                        ),
                      ),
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

  void _openQueueSheet() {
    if (_tracks.isEmpty) return;
    final queueNotifier = _useGlobalController
        ? _controller.queueVersion
        : _localQueueVersion;

    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) {
        final clay = context.clay;
        final sheetBg =
            clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
        final sheetWidth = MediaQuery.sizeOf(ctx).width;
        final crossAxisCount = sheetWidth >= 600 ? 6 : 4;
        final fixedWidth = (sheetWidth - 24).clamp(260.0, 600.0);
        return SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
            child: SizedBox(
              width: fixedWidth,
              height: MediaQuery.sizeOf(ctx).height * 0.62,
              child: Container(
                width: double.infinity,
                decoration: BoxDecoration(
                  color: sheetBg,
                  borderRadius: BorderRadius.circular(18),
                ),
                padding: const EdgeInsets.fromLTRB(14, 12, 14, 14),
              child: Column(
                children: [
                  Container(
                    width: 44,
                    height: 5,
                    decoration: BoxDecoration(
                      color: clay.textMuted.withValues(alpha: 0.4),
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Up Next Queue',
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 16.5,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: ValueListenableBuilder<int>(
                      valueListenable: queueNotifier,
                      builder: (_, __, ___) {
                        final list = _tracks;
                        final curIdx = _currentIndex;
                        return GridView.builder(
                          cacheExtent: 2400,
                          itemCount: list.length,
                          gridDelegate:
                              SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount: crossAxisCount,
                            mainAxisSpacing: 10,
                            crossAxisSpacing: 8,
                            childAspectRatio: 0.60,
                          ),
                          itemBuilder: (_, idx) {
                            final t = list[idx];
                            final active = idx == curIdx;
                            return ClayTapScale(
                              onTap: () {
                                Navigator.of(ctx).pop();
                                if (_useGlobalController) {
                                  _controller.playTrackAt(idx);
                                } else {
                                  setState(() => _localIndex = idx);
                                }
                              },
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.stretch,
                                children: [
                                  Expanded(
                                    child: Stack(
                                      fit: StackFit.expand,
                                      children: [
                                        ClipRRect(
                                          borderRadius:
                                              BorderRadius.circular(6),
                                          child: Container(
                                            color: clay.surfaceElevated,
                                            child: t.imageUrl.isNotEmpty
                                                ? _buildQueueThumb(
                                                    t.imageUrl,
                                                    clay,
                                                  )
                                                : _queueArtFallback(clay),
                                          ),
                                        ),
                                        if (active)
                                          Container(
                                            decoration: BoxDecoration(
                                              color: ClayPalette.coralPink
                                                  .withValues(alpha: 0.35),
                                              borderRadius:
                                                  BorderRadius.circular(6),
                                            ),
                                            alignment: Alignment.center,
                                            child: Container(
                                              width: 30,
                                              height: 30,
                                              decoration:
                                                  ClayDecorations.coralOrb(
                                                radius: 999,
                                                depth: 0.8,
                                              ),
                                              child: const Icon(
                                                Icons.graphic_eq_rounded,
                                                size: 18,
                                                color: ClayPalette.playerPlum,
                                              ),
                                            ),
                                          ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(height: 4),
                                  SizedBox(
                                    height: 28,
                                    child: Align(
                                      alignment: Alignment.topCenter,
                                      child: Text(
                                        t.title,
                                        maxLines: 2,
                                        overflow: TextOverflow.ellipsis,
                                        textAlign: TextAlign.center,
                                        style: TextStyle(
                                          color: active
                                              ? ClayPalette.coralPinkDark
                                              : clay.textPrimary,
                                          fontSize: 10.5,
                                          fontWeight: active
                                              ? FontWeight.w800
                                              : FontWeight.w700,
                                          height: 1.15,
                                        ),
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            );
                          },
                        );
                      },
                    ),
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

  Widget _buildQueueThumb(String imageUrl, ClayColors clay) {
    if (!imageUrl.startsWith('http') && File(imageUrl).existsSync()) {
      return Image.file(
        File(imageUrl),
        fit: BoxFit.fill,
        errorBuilder: (_, __, ___) => _queueArtFallback(clay),
      );
    }
    return CachedNetworkImage(
      imageUrl: imageUrl,
      memCacheWidth: 200,
      fit: BoxFit.fill,
      placeholder: (_, __) => Container(color: clay.canvasDeep),
      errorWidget: (_, __, ___) => _queueArtFallback(clay),
    );
  }

  Widget _queueArtFallback(ClayColors clay) {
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

  String _formatDuration(Duration d) {
    final totalSec = d.inSeconds;
    final mins = (totalSec ~/ 60).toString();
    final secs = (totalSec % 60).toString().padLeft(2, '0');
    return '$mins:$secs';
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final currentTrack = _tracks.isNotEmpty
        ? _tracks[_currentIndex.clamp(0, _tracks.length - 1)]
        : null;
    final artworkUrl = _currentArtworkUrl();
    final titleText = currentTrack?.title ??
        widget.mediaItem?.title ??
        _controller.activeMediaItem?.title ??
        'Playing';
    final artistText = (currentTrack?.artist ?? '').isNotEmpty
        ? currentTrack!.artist
        : (widget.mediaItem?.subtitle ??
            _controller.activeMediaItem?.subtitle ??
            '');
    final hasLyrics =
        _currentLyrics != null && _currentLyrics!.trim().isNotEmpty;
    final progressSource =
        _useGlobalController ? _controller.progressNotifier : _localProgress;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: GestureDetector(
        behavior: HitTestBehavior.translucent,
        onVerticalDragStart: hasLyrics ? (_) => _lyricsDragAccum = 0.0 : null,
        onVerticalDragUpdate:
            hasLyrics ? (d) => _lyricsDragAccum += d.delta.dy : null,
        onVerticalDragEnd: hasLyrics
            ? (d) {
                final vy = d.primaryVelocity ?? 0.0;
                if (_lyricsDragAccum < -32 || vy < -300) {
                  _openLyricsSheet();
                }
              }
            : null,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (artworkUrl.isNotEmpty)
              Positioned.fill(
                child: ImageFiltered(
                  imageFilter: ui.ImageFilter.blur(sigmaX: 3.5, sigmaY: 3.5),
                  child: (!artworkUrl.startsWith('http') &&
                          File(artworkUrl).existsSync())
                      ? Image.file(
                          File(artworkUrl),
                          fit: BoxFit.cover,
                          errorBuilder: (_, __, ___) =>
                              Container(color: clay.canvas),
                        )
                      : CachedNetworkImage(
                          imageUrl: artworkUrl,
                          memCacheWidth: 600,
                          fit: BoxFit.cover,
                          placeholder: (_, __) => Container(color: clay.canvas),
                          errorWidget: (_, __, ___) =>
                              Container(color: clay.canvas),
                        ),
                ),
              )
            else
              Positioned.fill(child: Container(color: clay.canvas)),
            Positioned.fill(
              child: IgnorePointer(
                child: ColoredBox(
                  color: Colors.black.withValues(alpha: 0.22),
                ),
              ),
            ),
            SafeArea(
              child: LayoutBuilder(
                builder: (context, constraints) {
                  final discSize =
                      (constraints.maxHeight * 0.33).clamp(164.0, 250.0);
                  final compact = constraints.maxHeight < 620;

                  return Padding(
                    padding: const EdgeInsets.fromLTRB(20, 12, 20, 16),
                    child: Column(
                      children: [
                        const Center(
                          child: Text(
                            'Playing',
                            style: TextStyle(
                              color: Colors.white,
                              fontSize: 18,
                              fontWeight: FontWeight.w800,
                              letterSpacing: 0.2,
                              shadows: [
                                Shadow(color: Colors.black54, blurRadius: 8),
                              ],
                            ),
                          ),
                        ),
                        const Spacer(flex: 2),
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
                                  color: _glowPrimary.withValues(alpha: 0.52),
                                  blurRadius: 42,
                                  spreadRadius: 2,
                                  offset: const Offset(-10, -6),
                                ),
                                BoxShadow(
                                  color: _glowSecondary.withValues(alpha: 0.46),
                                  blurRadius: 42,
                                  spreadRadius: 2,
                                  offset: const Offset(10, 10),
                                ),
                              ],
                            ),
                            child: ClipOval(
                              child: artworkUrl.isNotEmpty
                                  ? ((!artworkUrl.startsWith('http') &&
                                          File(artworkUrl).existsSync())
                                      ? Image.file(
                                          File(artworkUrl),
                                          fit: BoxFit.cover,
                                          errorBuilder: (_, __, ___) =>
                                              _centerArtFallback(discSize),
                                        )
                                      : CachedNetworkImage(
                                          imageUrl: artworkUrl,
                                          memCacheWidth: 500,
                                          fit: BoxFit.cover,
                                          placeholder: (_, __) => Container(
                                            color: const Color(0xFF1A1628),
                                          ),
                                          errorWidget: (_, __, ___) =>
                                              _centerArtFallback(discSize),
                                        ))
                                  : _centerArtFallback(discSize),
                            ),
                          ),
                        SizedBox(height: compact ? 18 : 24),
                        Text(
                          titleText,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          textAlign: TextAlign.center,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 22.5,
                            fontWeight: FontWeight.w800,
                            letterSpacing: -0.2,
                            height: 1.2,
                            shadows: [
                              Shadow(color: Colors.black54, blurRadius: 8),
                            ],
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
                              color: Colors.white.withValues(alpha: 0.88),
                              fontSize: 13.5,
                              fontWeight: FontWeight.w700,
                              shadows: const [
                                Shadow(color: Colors.black54, blurRadius: 6),
                              ],
                            ),
                          ),
                        ],
                        if (_errorMsg != null) ...[
                          const SizedBox(height: 8),
                          Text(
                            _errorMsg!,
                            textAlign: TextAlign.center,
                            style: const TextStyle(
                              color: ClayPalette.coralPink,
                              fontSize: 12.5,
                              fontWeight: FontWeight.w800,
                              shadows: [
                                Shadow(color: Colors.black54, blurRadius: 6),
                              ],
                            ),
                          ),
                        ],
                        const Spacer(flex: 2),
                        Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            ClayPlayerCircleButton(
                              icon: Icons.shuffle_rounded,
                              tooltip: 'Shuffle',
                              size: 46,
                              iconSize: 21,
                              isActive: _shuffle,
                              onTap: () {
                                if (_useGlobalController) {
                                  _controller.toggleShuffle();
                                } else {
                                  setState(
                                    () => _localShuffle = !_localShuffle,
                                  );
                                }
                              },
                            ),
                            const SizedBox(width: 44),
                            ClayPlayerCircleButton(
                              icon: _repeatOne
                                  ? Icons.repeat_one_rounded
                                  : Icons.repeat_rounded,
                              tooltip: 'Repeat',
                              size: 46,
                              iconSize: 21,
                              isActive: _repeatOne,
                              onTap: () {
                                if (_useGlobalController) {
                                  _controller.toggleRepeatOne();
                                } else {
                                  setState(
                                    () => _localRepeatOne = !_localRepeatOne,
                                  );
                                }
                              },
                            ),
                          ],
                        ),
                        SizedBox(height: compact ? 12 : 16),
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                          children: [
                            if (!_isOfflinePlayback)
                              ClayPlayerCircleButton(
                                icon: Icons.download_rounded,
                                tooltip: 'Download',
                                size: 46,
                                iconSize: 21,
                                onTap: _downloadCurrentTrack,
                              ),
                            ClayPlayerCircleButton(
                              icon: Icons.skip_previous_rounded,
                              tooltip: 'Previous',
                              size: 48,
                              iconSize: 25,
                              onTap: () {
                                if (_useGlobalController) {
                                  _controller.playPrevious();
                                } else if (_localIndex > 0) {
                                  setState(() => _localIndex--);
                                }
                              },
                            ),
                            ClayTapScale(
                              onTap: () {
                                if (_isBuffering) return;
                                if (_useGlobalController) {
                                  _controller.togglePlayPause();
                                }
                              },
                              child: Tooltip(
                                message: _isPlaying ? 'Pause' : 'Play',
                                child: Container(
                                  width: 68,
                                  height: 68,
                                  decoration: ClayDecorations.coralOrb(
                                    radius: 999,
                                    depth: 1.15,
                                  ),
                                  alignment: Alignment.center,
                                  child: _isBuffering
                                      ? const Padding(
                                          padding: EdgeInsets.all(20),
                                          child: CircularProgressIndicator(
                                            color: ClayPalette.playerPlum,
                                            strokeWidth: 2.8,
                                          ),
                                        )
                                      : Icon(
                                          _isPlaying
                                              ? Icons.pause_rounded
                                              : Icons.play_arrow_rounded,
                                          color: ClayPalette.playerPlum,
                                          size: 34,
                                        ),
                                ),
                              ),
                            ),
                            ClayPlayerCircleButton(
                              icon: Icons.skip_next_rounded,
                              tooltip: 'Next',
                              size: 48,
                              iconSize: 25,
                              onTap: () {
                                if (_useGlobalController) {
                                  _controller.playNext();
                                } else if (_localIndex + 1 <
                                    _localTracks.length) {
                                  setState(() => _localIndex++);
                                }
                              },
                            ),
                            if (!_isOfflinePlayback)
                              ClayPlayerCircleButton(
                                icon: Icons.queue_music_rounded,
                                tooltip: 'Queue',
                                size: 46,
                                iconSize: 21,
                                onTap: _openQueueSheet,
                              ),
                          ],
                        ),
                        const Spacer(),
                        // Scoped ValueListenableBuilder avoids rebuilding background blur/artwork per tick
                        ValueListenableBuilder<MusicProgressState>(
                          valueListenable: progressSource,
                          builder: (_, prog, __) {
                            final dur = prog.duration > Duration.zero
                                ? prog.duration
                                : Duration(
                                    seconds: currentTrack?.durationSec ?? 0,
                                  );
                            return Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                _ClayWaveformSeekBar(
                                  position: prog.position,
                                  duration: dur,
                                  activeColor: ClayPalette.coralPink,
                                  unplayedColor:
                                      Colors.white.withValues(alpha: 0.45),
                                  onSeek: (target) {
                                    if (_useGlobalController) {
                                      _controller.seekTo(target);
                                    }
                                  },
                                ),
                                const SizedBox(height: 6),
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    Text(
                                      _formatDuration(prog.position),
                                      style: const TextStyle(
                                        color: Colors.white,
                                        fontSize: 12,
                                        fontWeight: FontWeight.w700,
                                        shadows: [
                                          Shadow(
                                            color: Colors.black54,
                                            blurRadius: 5,
                                          ),
                                        ],
                                      ),
                                    ),
                                    Text(
                                      _formatDuration(dur),
                                      style: const TextStyle(
                                        color: Colors.white,
                                        fontSize: 12,
                                        fontWeight: FontWeight.w700,
                                        shadows: [
                                          Shadow(
                                            color: Colors.black54,
                                            blurRadius: 5,
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                              ],
                            );
                          },
                        ),
                        if (hasLyrics) ...[
                          const SizedBox(height: 10),
                          ClayTapScale(
                            onTap: _openLyricsSheet,
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 6,
                              ),
                              decoration: BoxDecoration(
                                color: Colors.black.withValues(alpha: 0.42),
                                borderRadius: BorderRadius.circular(999),
                              ),
                              child: const Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Icon(
                                    Icons.keyboard_arrow_up_rounded,
                                    color: Colors.white,
                                    size: 16,
                                  ),
                                  SizedBox(width: 4),
                                  Text(
                                    'Swipe up for lyrics',
                                    style: TextStyle(
                                      color: Colors.white,
                                      fontSize: 11.5,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                  );
                },
              ),
            ),
          ],
        ),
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

class _ClayWaveformSeekBar extends StatelessWidget {
  const _ClayWaveformSeekBar({
    required this.position,
    required this.duration,
    required this.activeColor,
    required this.unplayedColor,
    required this.onSeek,
  });

  final Duration position;
  final Duration duration;
  final Color activeColor;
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
            height: 44,
            child: CustomPaint(
              size: Size(maxWidth, 44),
              painter: _ClayWaveformBarsPainter(
                barHeights: _barHeights,
                fraction: fraction,
                activeColor: activeColor,
                unplayedColor: unplayedColor,
              ),
            ),
          ),
        );
      },
    );
  }
}

class _ClayWaveformBarsPainter extends CustomPainter {
  const _ClayWaveformBarsPainter({
    required this.barHeights,
    required this.fraction,
    required this.activeColor,
    required this.unplayedColor,
  });

  final List<double> barHeights;
  final double fraction;
  final Color activeColor;
  final Color unplayedColor;

  @override
  void paint(Canvas canvas, Size size) {
    if (barHeights.isEmpty || size.width <= 0 || size.height <= 0) return;

    final activePaint = Paint()
      ..color = activeColor
      ..style = PaintingStyle.fill;
    final unplayedPaint = Paint()
      ..color = unplayedColor
      ..style = PaintingStyle.fill;

    final count = barHeights.length;
    const barWidth = 3.6;
    final step = count > 1 ? (size.width - barWidth) / (count - 1) : 0.0;
    final centerY = size.height / 2;

    for (var i = 0; i < count; i++) {
      final t = count > 1 ? i / (count - 1) : 0.0;
      final isPlayed = fraction > 0 && t <= fraction;
      final h = (size.height * 0.86) * barHeights[i];
      final x = i * step;
      final rrect = RRect.fromRectAndRadius(
        Rect.fromLTWH(x, centerY - h / 2, barWidth, h),
        const Radius.circular(999),
      );
      canvas.drawRRect(rrect, isPlayed ? activePaint : unplayedPaint);
    }
  }

  @override
  bool shouldRepaint(covariant _ClayWaveformBarsPainter oldDelegate) {
    return oldDelegate.fraction != fraction ||
        oldDelegate.activeColor != activeColor ||
        oldDelegate.unplayedColor != unplayedColor;
  }
}
