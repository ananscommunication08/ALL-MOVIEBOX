import 'dart:async';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/freereels_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_widgets.dart';

class PlayerDetailScreen extends StatefulWidget {
  const PlayerDetailScreen({
    super.key,
    required this.movie,
    required this.server,
  });

  final MovieItem movie;
  final AppServer server;

  @override
  State<PlayerDetailScreen> createState() => _PlayerDetailScreenState();
}

class _PlayerDetailScreenState extends State<PlayerDetailScreen> {
  VideoPlayerController? _controller;
  Timer? _hideControlsTimer;

  bool _isFullscreen = false;
  bool _showControls = true;
  bool _isLoadingDetail = true;
  bool _isLoadingStream = true;
  String? _streamError;
  bool _didAutoAdvance = false;

  late String _activeSubjectId;
  late String _activeDetailPath;
  late String _activeTitle;
  String _activeDescription = '';
  String _activeBackdrop = '';
  String _activeGenre = '';
  String _activeYear = '';
  String _activeRating = '';

  bool _isSeries = false;
  List<SeasonInfo> _seasons = [];
  List<DubLanguage> _dubs = [];
  List<CastActor> _cast = [];
  List<DramaEpisodeItem> _dramaEpisodes = [];

  int _selectedSeason = 1;
  int _selectedEpisode = 1;
  int _selectedDubIndex = 0;

  List<MovieStream> _streams = [];
  MovieStream? _selectedStream;

  @override
  void initState() {
    super.initState();
    _activeSubjectId = widget.movie.id;
    _activeDetailPath = widget.movie.detailPath;
    _activeTitle = widget.movie.title;
    _activeDescription = widget.movie.description;
    _activeBackdrop = widget.movie.backdropUrl.isNotEmpty
        ? widget.movie.backdropUrl
        : widget.movie.coverUrl;
    _activeGenre = widget.movie.genre;
    _activeYear = widget.movie.releaseYear;
    _activeRating = widget.movie.rating;
    _isSeries = widget.movie.isSeries || widget.movie.isShortsContent;
    _dubs = widget.movie.dubs;

    _loadDetailAndInitialStream();
  }

  @override
  void dispose() {
    _hideControlsTimer?.cancel();
    _restoreOrientationAndUi();
    final c = _controller;
    _controller = null;
    c?.removeListener(_onVideoTick);
    c?.dispose();
    super.dispose();
  }

  void _restoreOrientationAndUi() {
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    SystemChrome.setPreferredOrientations(const [
      DeviceOrientation.portraitUp,
      DeviceOrientation.portraitDown,
      DeviceOrientation.landscapeLeft,
      DeviceOrientation.landscapeRight,
    ]);
  }

  Future<void> _toggleFullscreen() async {
    final next = !_isFullscreen;
    setState(() {
      _isFullscreen = next;
      _showControls = true;
    });
    if (next) {
      await SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      await SystemChrome.setPreferredOrientations(const [
        DeviceOrientation.landscapeLeft,
        DeviceOrientation.landscapeRight,
      ]);
      _scheduleHideControls();
    } else {
      _restoreOrientationAndUi();
    }
  }

  bool get _isLookr =>
      widget.movie.isLookrServer || widget.server == AppServer.server3;

  bool get _isStoryTv =>
      widget.movie.isStoryTvServer || widget.server == AppServer.server4;

  bool get _isFreeReels =>
      widget.movie.isFreeReelsServer || widget.server == AppServer.server5;

  Map<String, String> get _playbackHeaders {
    if (_isLookr) return LookrApiService.videoHeaders;
    if (!_isStoryTv && !_isFreeReels) {
      return MovieBoxApiService.streamPlaybackHeaders;
    }
    return const {};
  }

  Future<void> _loadDetailAndInitialStream() async {
    setState(() {
      _isLoadingDetail = true;
      _isLoadingStream = true;
      _streamError = null;
    });

    if (_isStoryTv) {
      await _loadStoryTvDetailAndPlay();
      return;
    }
    if (_isFreeReels) {
      await _loadFreeReelsDetailAndPlay();
      return;
    }

    final detail = _isLookr
        ? await LookrApiService.fetchSubjectDetail(
            detailPath: _activeDetailPath,
            subjectId: _activeSubjectId,
          )
        : await MovieBoxApiService.fetchSubjectDetail(
            detailPath: _activeDetailPath,
            fallbackSubjectId: _activeSubjectId,
          );

    if (!mounted) return;
    if (detail != null) {
      _activeSubjectId =
          detail.subjectId.isNotEmpty ? detail.subjectId : _activeSubjectId;
      _activeDetailPath =
          detail.detailPath.isNotEmpty ? detail.detailPath : _activeDetailPath;
      if (detail.title.isNotEmpty) _activeTitle = detail.title;
      if (detail.description.isNotEmpty) {
        _activeDescription = detail.description;
      }
      if (detail.backdropUrl.isNotEmpty) _activeBackdrop = detail.backdropUrl;
      if (detail.genre.isNotEmpty) _activeGenre = detail.genre;
      if (detail.releaseYear.isNotEmpty) _activeYear = detail.releaseYear;
      if (detail.rating.isNotEmpty) _activeRating = detail.rating;
      _isSeries = detail.isSeries;
      _seasons = detail.seasons;
      _cast = detail.cast;
      if (detail.dubs.isNotEmpty) {
        _dubs = detail.dubs;
        final origIdx = _dubs.indexWhere(
          (d) =>
              d.subjectId == _activeSubjectId ||
              (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath),
        );
        if (origIdx >= 0) _selectedDubIndex = origIdx;
      }
      if (_seasons.isNotEmpty) {
        _selectedSeason = _seasons.first.seasonNumber;
        _selectedEpisode = 1;
      }
    }

    setState(() => _isLoadingDetail = false);
    await _loadVideoStreamsForCurrentSelection();
  }

  Future<void> _loadStoryTvDetailAndPlay() async {
    final showId = _activeSubjectId.isNotEmpty
        ? _activeSubjectId
        : _activeDetailPath;
    final (epCount, list) = await StoryTvApiService.fetchEpisodeList(showId);
    if (!mounted) return;

    final effectiveCount = epCount > 0
        ? epCount
        : (widget.movie.totalEpisodes > 0 ? widget.movie.totalEpisodes : 1);
    final episodes = list.isNotEmpty
        ? list
        : List.generate(
            effectiveCount,
            (i) => DramaEpisodeItem(index: i + 1, title: 'Episode ${i + 1}'),
          );

    setState(() {
      _isSeries = true;
      _dramaEpisodes = episodes;
      _selectedEpisode = episodes.first.index;
      _isLoadingDetail = false;
    });

    await _loadDramaEpisodeStream(_selectedEpisode);
  }

  Future<void> _loadFreeReelsDetailAndPlay() async {
    final seriesId =
        _activeSubjectId.isNotEmpty ? _activeSubjectId : _activeDetailPath;
    final list = await FreeReelsApiService.fetchEpisodes(seriesId);
    if (!mounted) return;

    if (list.isEmpty && widget.movie.directUrl.isNotEmpty) {
      final fallbackEp = DramaEpisodeItem(
        index: 1,
        title: 'Episode 1',
        url: widget.movie.directUrl,
        qualities: [
          MovieStream(
            id: 'fr_direct',
            resolution: '720',
            format: 'MP4',
            url: widget.movie.directUrl,
          ),
        ],
      );
      setState(() {
        _isSeries = true;
        _dramaEpisodes = [fallbackEp];
        _selectedEpisode = 1;
        _isLoadingDetail = false;
      });
      await _applyStreamsAndPlay(fallbackEp.qualities);
      return;
    }

    setState(() {
      _isSeries = true;
      _dramaEpisodes = list;
      _selectedEpisode = list.isNotEmpty ? list.first.index : 1;
      _isLoadingDetail = false;
    });

    if (list.isNotEmpty) {
      await _loadDramaEpisodeStream(list.first.index);
    } else {
      setState(() {
        _isLoadingStream = false;
        _streamError = 'No episodes available for this drama';
      });
    }
  }

  Future<void> _loadDramaEpisodeStream(int epIndex) async {
    setState(() {
      _selectedEpisode = epIndex;
      _isLoadingStream = true;
      _streamError = null;
      _streams = [];
      _selectedStream = null;
    });

    if (_isFreeReels) {
      final ep = _dramaEpisodes.where((e) => e.index == epIndex).firstOrNull;
      if (ep == null) {
        setState(() {
          _isLoadingStream = false;
          _streamError = 'Episode stream unavailable';
        });
        return;
      }
      final candidates = ep.qualities.isNotEmpty
          ? ep.qualities
          : (ep.url.isNotEmpty
              ? [
                  MovieStream(
                    id: 'fr_$epIndex',
                    resolution: '720',
                    format: 'MP4',
                    url: ep.url,
                  ),
                ]
              : <MovieStream>[]);
      await _applyStreamsAndPlay(candidates);
      return;
    }

    final showId = _activeSubjectId.isNotEmpty
        ? _activeSubjectId
        : _activeDetailPath;
    String? url = (epIndex == 1 && widget.movie.directUrl.isNotEmpty)
        ? widget.movie.directUrl
        : await StoryTvApiService.fetchEpisodeStream(showId, epIndex);
    url ??= await StoryTvApiService.fetchEpisodeStream(
      showId,
      epIndex,
      forceRefresh: true,
    );
    if (!mounted) return;
    if (url == null || url.isEmpty) {
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Could not resolve episode stream URL';
      });
      return;
    }

    var qualities = await StoryTvApiService.fetchHlsStreamQualities(url);
    if (qualities.isEmpty) {
      qualities = [
        MovieStream(
          id: 'storytv_$epIndex',
          resolution: 'Auto',
          format: url.contains('.m3u8') ? 'HLS' : 'MP4',
          url: url,
        ),
      ];
    }
    if (!mounted) return;
    await _applyStreamsAndPlay(qualities);
  }

  Future<void> _loadVideoStreamsForCurrentSelection() async {
    setState(() {
      _isLoadingStream = true;
      _streamError = null;
    });

    final se = _isSeries ? _selectedSeason : 0;
    final ep = _isSeries ? _selectedEpisode : 0;

    List<MovieStream> fetched;
    if (_isLookr) {
      fetched = await LookrApiService.fetchStreams(
        subjectId: _activeSubjectId,
        detailPath: _activeDetailPath,
        se: se,
        ep: ep,
      );
    } else {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: _activeSubjectId,
        detailPath: _activeDetailPath,
        isShort: _isSeries,
        season: se,
        episode: ep,
      );
      fetched = res.streams;
    }

    if (!mounted) return;
    await _applyStreamsAndPlay(fetched);
  }

  Future<void> _applyStreamsAndPlay(
    List<MovieStream> candidates, {
    Duration seekTo = Duration.zero,
  }) async {
    if (candidates.isEmpty) {
      setState(() {
        _streams = [];
        _selectedStream = null;
        _isLoadingStream = false;
        _streamError = 'No playable stream found for this title';
      });
      return;
    }

    MovieStream chosen = candidates.first;
    if (_selectedStream != null) {
      final sameRes = candidates
          .where((s) => s.resolution == _selectedStream!.resolution)
          .firstOrNull;
      if (sameRes != null) chosen = sameRes;
    }

    setState(() {
      _streams = candidates;
      _selectedStream = chosen;
    });

    await _startStreamUrl(chosen.url, seekTo: seekTo, fallbackQueue: candidates);
  }

  Future<void> _startStreamUrl(
    String url, {
    Duration seekTo = Duration.zero,
    List<MovieStream> fallbackQueue = const [],
  }) async {
    setState(() {
      _isLoadingStream = true;
      _streamError = null;
      _didAutoAdvance = false;
    });

    final old = _controller;
    _controller = null;
    if (old != null) {
      old.removeListener(_onVideoTick);
      await old.dispose();
    }

    try {
      final ctrl = VideoPlayerController.networkUrl(
        Uri.parse(url),
        httpHeaders: _playbackHeaders,
      );
      await ctrl.initialize();
      if (!mounted) {
        await ctrl.dispose();
        return;
      }
      if (seekTo > Duration.zero && seekTo < ctrl.value.duration) {
        await ctrl.seekTo(seekTo);
      }
      ctrl.addListener(_onVideoTick);
      await ctrl.play();
      setState(() {
        _controller = ctrl;
        _isLoadingStream = false;
      });
      _scheduleHideControls();
    } catch (_) {
      final alt = fallbackQueue.where((s) => s.url != url).firstOrNull;
      if (alt != null && mounted) {
        setState(() => _selectedStream = alt);
        await _startStreamUrl(alt.url, seekTo: seekTo);
        return;
      }
      if (!mounted) return;
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Unable to play this video source. Tap retry.';
      });
    }
  }

  void _onVideoTick() {
    if (!mounted) return;
    final ctrl = _controller;
    if (ctrl == null) return;
    final v = ctrl.value;

    if (v.isInitialized &&
        v.duration > Duration.zero &&
        v.position >= v.duration - const Duration(milliseconds: 350) &&
        !_didAutoAdvance) {
      _didAutoAdvance = true;
      _tryAutoPlayNextEpisode();
    }
    setState(() {});
  }

  void _tryAutoPlayNextEpisode() {
    if (_isStoryTv || _isFreeReels) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      if (idx >= 0 && idx + 1 < _dramaEpisodes.length) {
        _loadDramaEpisodeStream(_dramaEpisodes[idx + 1].index);
      }
      return;
    }
    if (!_isSeries || _seasons.isEmpty) return;
    final currentSeasonObj = _seasons
        .where((s) => s.seasonNumber == _selectedSeason)
        .firstOrNull;
    final maxEp = currentSeasonObj?.maxEp ?? 0;
    if (_selectedEpisode < maxEp) {
      setState(() => _selectedEpisode++);
      _loadVideoStreamsForCurrentSelection();
    } else {
      final sIdx =
          _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
      if (sIdx >= 0 && sIdx + 1 < _seasons.length) {
        setState(() {
          _selectedSeason = _seasons[sIdx + 1].seasonNumber;
          _selectedEpisode = 1;
        });
        _loadVideoStreamsForCurrentSelection();
      }
    }
  }

  void _scheduleHideControls() {
    _hideControlsTimer?.cancel();
    _hideControlsTimer = Timer(const Duration(seconds: 4), () {
      if (mounted &&
          _showControls &&
          (_controller?.value.isPlaying ?? false)) {
        setState(() => _showControls = false);
      }
    });
  }

  void _toggleControls() {
    setState(() => _showControls = !_showControls);
    if (_showControls) _scheduleHideControls();
  }

  void _seekRelative(int seconds) {
    final ctrl = _controller;
    if (ctrl == null || !ctrl.value.isInitialized) return;
    final target = ctrl.value.position + Duration(seconds: seconds);
    final clamped = target < Duration.zero
        ? Duration.zero
        : (target > ctrl.value.duration ? ctrl.value.duration : target);
    ctrl.seekTo(clamped);
    _scheduleHideControls();
  }

  Future<void> _switchDub(int idx) async {
    if (idx < 0 || idx >= _dubs.length) return;
    final dub = _dubs[idx];
    setState(() {
      _selectedDubIndex = idx;
      if (dub.subjectId.isNotEmpty) _activeSubjectId = dub.subjectId;
      if (dub.detailPath.isNotEmpty) _activeDetailPath = dub.detailPath;
    });
    await _loadVideoStreamsForCurrentSelection();
  }

  String _formatDuration(Duration d) {
    final h = d.inHours;
    final m = (d.inMinutes % 60).toString().padLeft(2, '0');
    final s = (d.inSeconds % 60).toString().padLeft(2, '0');
    return h > 0 ? '$h:$m:$s' : '$m:$s';
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return PopScope(
      canPop: !_isFullscreen,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _isFullscreen) {
          _toggleFullscreen();
        }
      },
      child: Scaffold(
        backgroundColor: _isFullscreen ? Colors.black : clay.canvas,
        body: _isFullscreen
            ? SafeArea(
                top: false,
                bottom: false,
                child: _buildPlayerBox(clay, fullscreen: true),
              )
            : Column(
                children: [
                  SafeArea(
                    bottom: false,
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
                      child: _buildPlayerBox(clay, fullscreen: false),
                    ),
                  ),
                  Expanded(
                    child: _buildDetailBody(clay),
                  ),
                ],
              ),
      ),
    );
  }

  Widget _buildPlayerBox(ClayColors clay, {required bool fullscreen}) {
    final ctrl = _controller;
    final initialized = ctrl != null && ctrl.value.isInitialized;
    final pos = initialized ? ctrl.value.position : Duration.zero;
    final dur = initialized ? ctrl.value.duration : Duration.zero;
    final maxMs = dur.inMilliseconds > 0 ? dur.inMilliseconds.toDouble() : 1.0;
    final curMs = pos.inMilliseconds.clamp(0, maxMs.toInt()).toDouble();

    final playerContent = ClipRRect(
      borderRadius: BorderRadius.circular(fullscreen ? 0 : 18),
      child: Container(
        color: Colors.black,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (initialized)
              Center(
                child: AspectRatio(
                  aspectRatio: ctrl.value.aspectRatio > 0
                      ? ctrl.value.aspectRatio
                      : 16 / 9,
                  child: VideoPlayer(ctrl),
                ),
              )
            else if (_activeBackdrop.isNotEmpty)
              Opacity(
                opacity: 0.45,
                child: CachedNetworkImage(
                  imageUrl: _activeBackdrop,
                  fit: BoxFit.cover,
                  errorWidget: (_, __, ___) => const SizedBox.shrink(),
                ),
              ),
            GestureDetector(
              behavior: HitTestBehavior.translucent,
              onTap: _toggleControls,
              child: const SizedBox.expand(),
            ),
            if (_isLoadingStream || (initialized && ctrl.value.isBuffering))
              const Center(
                child: CircularProgressIndicator(
                  color: ClayPalette.movieBoxRed,
                  strokeWidth: 3.2,
                ),
              ),
            if (_streamError != null && !_isLoadingStream)
              Center(
                child: Container(
                  margin: const EdgeInsets.symmetric(horizontal: 24),
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.78),
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(
                      color: Colors.white.withValues(alpha: 0.2),
                    ),
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const Icon(
                        Icons.error_outline_rounded,
                        color: ClayPalette.rose,
                        size: 32,
                      ),
                      const SizedBox(height: 8),
                      Text(
                        _streamError!,
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 12.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 10),
                      ClayPillChip(
                        label: 'Retry Stream',
                        icon: Icons.refresh_rounded,
                        selected: true,
                        onTap: () {
                          if (_isStoryTv || _isFreeReels) {
                            _loadDramaEpisodeStream(_selectedEpisode);
                          } else {
                            _loadVideoStreamsForCurrentSelection();
                          }
                        },
                      ),
                    ],
                  ),
                ),
              ),
            if (_showControls)
              Positioned.fill(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        Colors.black.withValues(alpha: 0.65),
                        Colors.transparent,
                        Colors.black.withValues(alpha: 0.72),
                      ],
                    ),
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Padding(
                        padding: const EdgeInsets.fromLTRB(8, 8, 8, 0),
                        child: Row(
                          children: [
                            IconButton(
                              onPressed: () {
                                if (_isFullscreen) {
                                  _toggleFullscreen();
                                } else {
                                  Navigator.of(context).pop();
                                }
                              },
                              icon: const Icon(
                                Icons.arrow_back_rounded,
                                color: Colors.white,
                              ),
                              tooltip: 'Back',
                            ),
                            Expanded(
                              child: Text(
                                _isSeries
                                    ? '$_activeTitle • Ep $_selectedEpisode'
                                    : _activeTitle,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontSize: 13.5,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                            if (_selectedStream != null)
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 8,
                                  vertical: 4,
                                ),
                                decoration: BoxDecoration(
                                  color: Colors.white.withValues(alpha: 0.16),
                                  borderRadius: BorderRadius.circular(8),
                                ),
                                child: Text(
                                  _selectedStream!.displayLabel,
                                  style: const TextStyle(
                                    color: Colors.white,
                                    fontSize: 11,
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                              ),
                            IconButton(
                              onPressed: _toggleFullscreen,
                              icon: Icon(
                                _isFullscreen
                                    ? Icons.fullscreen_exit_rounded
                                    : Icons.fullscreen_rounded,
                                color: Colors.white,
                              ),
                              tooltip: 'Fullscreen',
                            ),
                          ],
                        ),
                      ),
                      if (initialized && !_isLoadingStream)
                        Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            IconButton(
                              onPressed: () => _seekRelative(-10),
                              icon: const Icon(
                                Icons.replay_10_rounded,
                                color: Colors.white,
                                size: 30,
                              ),
                            ),
                            const SizedBox(width: 18),
                            GestureDetector(
                              onTap: () {
                                if (ctrl.value.isPlaying) {
                                  ctrl.pause();
                                } else {
                                  ctrl.play();
                                  _scheduleHideControls();
                                }
                                setState(() {});
                              },
                              child: Container(
                                width: 52,
                                height: 52,
                                decoration: ClayDecorations.crimsonOrb(
                                  radius: 999,
                                  depth: 0.7,
                                ),
                                child: Icon(
                                  ctrl.value.isPlaying
                                      ? Icons.pause_rounded
                                      : Icons.play_arrow_rounded,
                                  color: Colors.white,
                                  size: 32,
                                ),
                              ),
                            ),
                            const SizedBox(width: 18),
                            IconButton(
                              onPressed: () => _seekRelative(10),
                              icon: const Icon(
                                Icons.forward_10_rounded,
                                color: Colors.white,
                                size: 30,
                              ),
                            ),
                          ],
                        )
                      else
                        const SizedBox.shrink(),
                      Padding(
                        padding: const EdgeInsets.fromLTRB(12, 0, 12, 6),
                        child: Row(
                          children: [
                            Text(
                              _formatDuration(pos),
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            Expanded(
                              child: SliderTheme(
                                data: SliderTheme.of(context).copyWith(
                                  activeTrackColor: ClayPalette.movieBoxRed,
                                  inactiveTrackColor:
                                      Colors.white.withValues(alpha: 0.28),
                                  thumbColor: Colors.white,
                                  trackHeight: 3,
                                  thumbShape: const RoundSliderThumbShape(
                                    enabledThumbRadius: 6,
                                  ),
                                ),
                                child: Slider(
                                  value: curMs,
                                  min: 0,
                                  max: maxMs,
                                  onChanged: initialized
                                      ? (v) => ctrl.seekTo(
                                          Duration(milliseconds: v.toInt()))
                                      : null,
                                ),
                              ),
                            ),
                            Text(
                              _formatDuration(dur),
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
      ),
    );

    if (fullscreen) return playerContent;

    return AspectRatio(
      aspectRatio: 16 / 9,
      child: ClayContainer(
        radius: 22,
        depth: 0.95,
        color: clay.surfaceElevated,
        padding: const EdgeInsets.all(4),
        child: playerContent,
      ),
    );
  }

  Widget _buildDetailBody(ClayColors clay) {
    final activeSeasonObj = _seasons
        .where((s) => s.seasonNumber == _selectedSeason)
        .firstOrNull;
    final episodeCount = activeSeasonObj?.maxEp ?? 0;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 36),
      children: [
        ClayContainer(
          radius: 22,
          depth: 0.85,
          color: clay.surfaceElevated,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                _activeTitle,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 19,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.3,
                ),
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  _DetailInfoPill(
                    icon: Icons.dns_rounded,
                    label: widget.server.title,
                    accent: widget.server.accentColor,
                  ),
                  if (_activeYear.isNotEmpty)
                    _DetailInfoPill(
                      icon: Icons.calendar_today_rounded,
                      label: _activeYear,
                      accent: ClayPalette.cyan,
                    ),
                  if (_activeRating.isNotEmpty && _activeRating != '0')
                    _DetailInfoPill(
                      icon: Icons.star_rounded,
                      label: _activeRating,
                      accent: ClayPalette.gold,
                    ),
                ],
              ),
              if (_activeGenre.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(
                  _activeGenre,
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
        if (_streams.length > 1) ...[
          const ClaySectionHeader(
            title: 'Video Quality',
            padding: EdgeInsets.fromLTRB(0, 16, 0, 8),
          ),
          SizedBox(
            height: 44,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _streams.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, idx) {
                final s = _streams[idx];
                final active = _selectedStream?.url == s.url;
                return ClayPillChip(
                  label: '${s.displayLabel} ${s.format}',
                  selected: active,
                  accentColor: widget.server.accentColor,
                  onTap: () async {
                    final pos = _controller?.value.position ?? Duration.zero;
                    setState(() => _selectedStream = s);
                    await _startStreamUrl(s.url, seekTo: pos);
                  },
                );
              },
            ),
          ),
        ],
        if (_dubs.length > 1) ...[
          const ClaySectionHeader(
            title: 'Audio Language',
            padding: EdgeInsets.fromLTRB(0, 16, 0, 8),
          ),
          SizedBox(
            height: 44,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _dubs.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, idx) {
                final dub = _dubs[idx];
                return ClayPillChip(
                  label: dub.displayName,
                  selected: idx == _selectedDubIndex,
                  accentColor: ClayPalette.purple,
                  onTap: () => _switchDub(idx),
                );
              },
            ),
          ),
        ],
        if (_isLoadingDetail)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 20),
            child: Center(
              child: CircularProgressIndicator(color: ClayPalette.movieBoxRed),
            ),
          ),
        if (_isSeries && (_seasons.isNotEmpty || _dramaEpisodes.isNotEmpty)) ...[
          if (_seasons.length > 1) ...[
            const ClaySectionHeader(
              title: 'Seasons',
              padding: EdgeInsets.fromLTRB(0, 16, 0, 8),
            ),
            SizedBox(
              height: 44,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: _seasons.length,
                separatorBuilder: (_, __) => const SizedBox(width: 8),
                itemBuilder: (context, idx) {
                  final s = _seasons[idx];
                  return ClayPillChip(
                    label: 'Season ${s.seasonNumber}',
                    selected: s.seasonNumber == _selectedSeason,
                    accentColor: widget.server.accentColor,
                    onTap: () {
                      setState(() {
                        _selectedSeason = s.seasonNumber;
                        _selectedEpisode = 1;
                      });
                      _loadVideoStreamsForCurrentSelection();
                    },
                  );
                },
              ),
            ),
          ],
          const ClaySectionHeader(
            title: 'Episodes',
            padding: EdgeInsets.fromLTRB(0, 16, 0, 10),
          ),
          if (_dramaEpisodes.isNotEmpty)
            Wrap(
              spacing: 10,
              runSpacing: 10,
              children: _dramaEpisodes
                  .map(
                    (ep) => ClayPillChip(
                      label: 'Ep ${ep.index}',
                      selected: ep.index == _selectedEpisode,
                      accentColor: widget.server.accentColor,
                      onTap: () => _loadDramaEpisodeStream(ep.index),
                    ),
                  )
                  .toList(),
            )
          else if (episodeCount > 0)
            Wrap(
              spacing: 10,
              runSpacing: 10,
              children: List.generate(episodeCount, (i) {
                final epNum = i + 1;
                return ClayPillChip(
                  label: 'Ep $epNum',
                  selected: epNum == _selectedEpisode,
                  accentColor: widget.server.accentColor,
                  onTap: () {
                    setState(() => _selectedEpisode = epNum);
                    _loadVideoStreamsForCurrentSelection();
                  },
                );
              }),
            ),
        ],
        if (_activeDescription.isNotEmpty) ...[
          const ClaySectionHeader(
            title: 'Overview',
            padding: EdgeInsets.fromLTRB(0, 18, 0, 8),
          ),
          ClayContainer(
            radius: 20,
            depth: 0.7,
            color: clay.surface,
            padding: const EdgeInsets.all(14),
            child: Text(
              _activeDescription,
              style: TextStyle(
                color: clay.textSecondary,
                fontSize: 13.5,
                height: 1.45,
              ),
            ),
          ),
        ],
        if (_cast.isNotEmpty) ...[
          const ClaySectionHeader(
            title: 'Cast',
            padding: EdgeInsets.fromLTRB(0, 18, 0, 8),
          ),
          SizedBox(
            height: 102,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _cast.length,
              separatorBuilder: (_, __) => const SizedBox(width: 12),
              itemBuilder: (context, idx) {
                final actor = _cast[idx];
                return SizedBox(
                  width: 72,
                  child: Column(
                    children: [
                      ClayContainer(
                        width: 58,
                        height: 58,
                        radius: 99,
                        depth: 0.6,
                        padding: const EdgeInsets.all(2),
                        child: ClipOval(
                          child: actor.avatarUrl.isNotEmpty
                              ? CachedNetworkImage(
                                  imageUrl: actor.avatarUrl,
                                  memCacheWidth: 140,
                                  fit: BoxFit.cover,
                                  errorWidget: (_, __, ___) => Icon(
                                    Icons.person_rounded,
                                    color: clay.textMuted,
                                  ),
                                )
                              : Icon(
                                  Icons.person_rounded,
                                  color: clay.textMuted,
                                ),
                        ),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        actor.name,
                        maxLines: 2,
                        textAlign: TextAlign.center,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: clay.textPrimary,
                          fontSize: 10.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                );
              },
            ),
          ),
        ],
      ],
    );
  }
}

class _DetailInfoPill extends StatelessWidget {
  const _DetailInfoPill({
    required this.icon,
    required this.label,
    required this.accent,
  });

  final IconData icon;
  final String label;
  final Color accent;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: ClayDecorations.puffy(
        clay,
        color: clay.surface,
        radius: 12,
        depth: 0.5,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 13, color: accent),
          const SizedBox(width: 5),
          Text(
            label,
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 11.5,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
