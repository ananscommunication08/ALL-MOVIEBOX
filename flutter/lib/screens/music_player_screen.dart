import 'dart:async';
import 'dart:ui' as ui;
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/download_manager.dart';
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

  final ValueNotifier<int> _queueVersion = ValueNotifier<int>(0);
  bool _isExpandingQueue = false;
  String? _currentLyrics;
  String _lyricsTrackId = '';
  double _lyricsDragAccum = 0.0;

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
    _queueVersion.dispose();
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
      _queueVersion.value++;
      unawaited(_autoExpandQueue());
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
    _queueVersion.value++;
    unawaited(_autoExpandQueue());
    await _playTrackAt(0);
  }

  Future<void> _autoExpandQueue() async {
    if (_isExpandingQueue || !mounted || !widget.autoStart) return;
    _isExpandingQueue = true;
    try {
      final item = widget.mediaItem;
      final existingIds = _tracks.map((t) => t.id).where((id) => id.isNotEmpty).toSet();

      if (item != null &&
          (item.type == SaavnMediaType.playlist ||
              item.type == SaavnMediaType.artist)) {
        for (var page = 2; page <= 6; page++) {
          if (!mounted) return;
          final more = await JioSaavnApiService.fetchCollectionTracksPage(
            item,
            page: page,
          );
          if (!mounted) return;
          if (more.isEmpty) break;
          final fresh = more.where((t) => t.id.isEmpty || existingIds.add(t.id)).toList();
          if (fresh.isEmpty) break;
          setState(() => _tracks = [..._tracks, ...fresh]);
          _queueVersion.value++;
          if (more.length < 15) break;
        }
      } else if (_tracks.length <= 1 && _tracks.isNotEmpty) {
        final seed = _tracks.first;
        final related = await JioSaavnApiService.fetchRelatedTracks(seed);
        if (!mounted || related.isEmpty) return;
        final fresh = related.where((t) => t.id.isEmpty || existingIds.add(t.id)).toList();
        if (fresh.isNotEmpty) {
          setState(() => _tracks = [..._tracks, ...fresh]);
          _queueVersion.value++;
        }
      }
    } finally {
      _isExpandingQueue = false;
    }
  }

  Future<void> _loadLyricsForTrack(String trackId) async {
    final cleanId = trackId.trim();
    if (cleanId.isEmpty) {
      if (mounted) {
        setState(() {
          _lyricsTrackId = '';
          _currentLyrics = null;
        });
      }
      return;
    }
    if (cleanId == _lyricsTrackId) return;
    _lyricsTrackId = cleanId;
    if (mounted) {
      setState(() => _currentLyrics = null);
    }
    final lyrics = await JioSaavnApiService.fetchLyrics(cleanId);
    if (!mounted || _lyricsTrackId != cleanId) return;
    setState(() {
      _currentLyrics = lyrics;
    });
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
    _queueVersion.value++;

    final old = _audioController;
    _audioController = null;
    if (old != null) {
      old.removeListener(_onAudioTick);
      await old.dispose();
    }

    var track = _tracks[index];
    unawaited(_loadLyricsForTrack(track.id));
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
        _queueVersion.value++;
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

  void _downloadCurrentTrack() {
    if (_tracks.isEmpty) return;
    final currentTrack = _tracks[_currentIndex];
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
    final track = _tracks.isNotEmpty ? _tracks[_currentIndex] : null;

    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) {
        final clay = context.clay;
        final sheetBg =
            clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
        return SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
            child: Container(
              height: MediaQuery.sizeOf(ctx).height * 0.68,
              decoration: BoxDecoration(
                color: sheetBg,
                borderRadius: BorderRadius.circular(18),
              ),
              padding: const EdgeInsets.fromLTRB(18, 12, 18, 18),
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
                    track?.title ?? 'Lyrics',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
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
                ],
              ),
            ),
          ),
        );
      },
    );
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
        final sheetBg =
            clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
        final sheetWidth = MediaQuery.sizeOf(ctx).width;
        final crossAxisCount = sheetWidth >= 600 ? 6 : 4;
        return SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
            child: Container(
              height: MediaQuery.sizeOf(ctx).height * 0.60,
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
                      valueListenable: _queueVersion,
                      builder: (_, __, ___) {
                        return GridView.builder(
                          cacheExtent: 2400,
                          itemCount: _tracks.length,
                          gridDelegate:
                              SliverGridDelegateWithFixedCrossAxisCount(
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
                                          borderRadius:
                                              BorderRadius.circular(6),
                                          child: t.imageUrl.isNotEmpty
                                              ? CachedNetworkImage(
                                                  imageUrl: t.imageUrl,
                                                  memCacheWidth: 200,
                                                  fit: BoxFit.cover,
                                                  placeholder: (_, __) =>
                                                      Container(
                                                    color: clay.canvasDeep,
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
                                  const SizedBox(height: 5),
                                  Text(
                                    t.title,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                      color: active
                                          ? ClayPalette.coralPinkDark
                                          : clay.textPrimary,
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

  Widget _queueArtFallback(ClayThemeColors clay) {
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
    final hasLyrics =
        _currentLyrics != null && _currentLyrics!.trim().isNotEmpty;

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
            // 95% visible playing artwork image with light 5% blur
            if (artworkUrl.isNotEmpty)
              Positioned.fill(
                child: ImageFiltered(
                  imageFilter: ui.ImageFilter.blur(sigmaX: 3.5, sigmaY: 3.5),
                  child: CachedNetworkImage(
                    imageUrl: artworkUrl,
                    memCacheWidth: 600,
                    fit: BoxFit.cover,
                    placeholder: (_, __) => Container(color: clay.canvas),
                    errorWidget: (_, __, ___) => Container(color: clay.canvas),
                  ),
                ),
              )
            else
              Positioned.fill(child: Container(color: clay.canvas)),
            // Light translucent veil for legible white text & clay buttons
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
                        // Minimal Top Header: Only 'Playing' (No back button or 3-dots)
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
                        // Center Circular Artwork with Thumbnail-Driven Glow ONLY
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
                        // Claymorphism Shuffle & Repeat Centered Above Primary Playback Row
                        Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            ClayPlayerCircleButton(
                              icon: Icons.shuffle_rounded,
                              tooltip: 'Shuffle',
                              size: 46,
                              iconSize: 21,
                              isActive: _shuffle,
                              onTap: () => setState(() => _shuffle = !_shuffle),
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
                              onTap: () =>
                                  setState(() => _repeatOne = !_repeatOne),
                            ),
                          ],
                        ),
                        SizedBox(height: compact ? 12 : 16),
                        // Claymorphism 5-Button Row: Download, Previous, Play/Pause Orb, Next, Queue (No glow)
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                          children: [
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
                              child: Tooltip(
                                message: (val?.isPlaying ?? false)
                                    ? 'Pause'
                                    : 'Play',
                                child: Container(
                                  width: 68,
                                  height: 68,
                                  decoration: ClayDecorations.coralOrb(
                                    radius: 999,
                                    depth: 1.15,
                                  ),
                                  alignment: Alignment.center,
                                  child: _isLoadingAudio
                                      ? const Padding(
                                          padding: EdgeInsets.all(20),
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
                              onTap: _playNextTrack,
                            ),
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
                        // Claymorphism Pill Waveform Seekbar (No glow) + Timestamps
                        _ClayWaveformSeekBar(
                          position: pos,
                          duration: dur,
                          activeColor: ClayPalette.coralPink,
                          unplayedColor: Colors.white.withValues(alpha: 0.45),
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
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 12,
                                fontWeight: FontWeight.w700,
                                shadows: [
                                  Shadow(color: Colors.black54, blurRadius: 5),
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
                                  Shadow(color: Colors.black54, blurRadius: 5),
                                ],
                              ),
                            ),
                          ],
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
