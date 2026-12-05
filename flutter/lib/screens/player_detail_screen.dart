import 'dart:async';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/freereels_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_player_overlays.dart';
import '../widgets/clay_widgets.dart';
import 'download_picker_screen.dart';

enum _LandscapePanel { none, settings, aspect, episodes }

class PlayerDetailScreen extends StatefulWidget {
  const PlayerDetailScreen({
    super.key,
    required this.movie,
    required this.server,
    this.playlist = const [],
    this.initialPlaylistIndex = 0,
    this.autoLoad = true,
    this.initialSeasons = const [],
    this.initialCast = const [],
    this.initialSeason = 1,
    this.initialEpisode = 1,
  });

  final MovieItem movie;
  final AppServer server;
  final List<MovieItem> playlist;
  final int initialPlaylistIndex;
  final bool autoLoad;
  final List<SeasonInfo> initialSeasons;
  final List<CastActor> initialCast;
  final int initialSeason;
  final int initialEpisode;

  @override
  State<PlayerDetailScreen> createState() => _PlayerDetailScreenState();
}

class _PlayerDetailScreenState extends State<PlayerDetailScreen> {
  VideoPlayerController? _controller;
  PageController? _reelPageController;
  Timer? _hideControlsTimer;

  bool _showControls = true;
  bool _isLocked = false;
  bool _isSaved = false;
  bool _isFullscreen = false;
  bool _isLoadingStream = true;
  String? _streamError;
  bool _didAutoAdvance = false;

  _LandscapePanel _activePanel = _LandscapePanel.none;
  late VideoAspectMode _aspectMode =
      widget.movie.isShortsContent ? VideoAspectMode.fill : VideoAspectMode.fit;

  late MovieItem _currentMovie = widget.movie;
  late int _playlistIndex = widget.playlist.isNotEmpty
      ? widget.initialPlaylistIndex.clamp(0, widget.playlist.length - 1)
      : 0;
  late String _activeSubjectId;
  late String _activeDetailPath;
  late String _activeTitle;
  late String _activeDescription;
  late String _activeCoverUrl;
  late String _activeBackdrop;
  String _activeRating = '';
  String _activeYear = '';
  String _activeGenre = '';
  String _activeCountry = '';
  String _activeDuration = '';
  late List<CastActor> _activeCast = widget.initialCast;

  late bool _isShortsMode = widget.movie.isShortsContent ||
      widget.server == AppServer.server4 ||
      widget.server == AppServer.server5;
  bool _isSeries = false;
  late List<SeasonInfo> _seasons = widget.initialSeasons;
  List<DubLanguage> _dubs = [];
  List<DramaEpisodeItem> _dramaEpisodes = [];

  late int _selectedSeason = widget.initialSeason;
  late int _selectedEpisode = widget.initialEpisode;
  int _selectedDubIndex = 0;

  List<MovieStream> _streams = [];
  MovieStream? _selectedStream;

  @override
  void initState() {
    super.initState();
    _syncFieldsFromMovie(_currentMovie);
    if (_seasons.isNotEmpty &&
        !_seasons.any((s) => s.seasonNumber == _selectedSeason)) {
      _selectedSeason = _seasons.first.seasonNumber;
    }
    if (_isShortsMode) {
      _reelPageController = PageController(
        initialPage: widget.playlist.length > 1 ? _playlistIndex : 0,
      );
    }

    _applyOrientationForCurrentMode();
    if (widget.autoLoad) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _recordWatchHistory();
      });
      _loadDetailAndInitialStream();
    } else {
      _isLoadingStream = false;
    }
  }

  void _recordWatchHistory() {
    if (!widget.autoLoad) return;
    final snapshot = MovieItem(
      id: _activeSubjectId,
      title: _activeTitle,
      description: _activeDescription,
      coverUrl: _activeCoverUrl,
      backdropUrl: _activeBackdrop,
      rating: _activeRating,
      releaseYear: _activeYear,
      genre: _activeGenre,
      country: _activeCountry,
      detailPath: _activeDetailPath,
      directUrl: _currentMovie.directUrl,
      subjectType: _currentMovie.subjectType,
      isSeries: _isSeries,
      isShort: _isShortsMode,
      isStoryTvServer: _isStoryTv,
      isFreeReelsServer: _isFreeReels,
      source: _currentMovie.source,
    );
    AppStorageService.instance.recordVideoHistory(
      snapshot,
      widget.server,
      season: _selectedSeason,
      episode: _selectedEpisode,
    );
  }

  void _syncFieldsFromMovie(MovieItem movie) {
    _activeSubjectId = movie.id;
    _activeDetailPath = movie.detailPath;
    _activeTitle = movie.title;
    _activeDescription = movie.description;
    _activeCoverUrl =
        movie.coverUrl.isNotEmpty ? movie.coverUrl : movie.backdropUrl;
    _activeBackdrop = movie.backdropUrl.isNotEmpty
        ? movie.backdropUrl
        : movie.coverUrl;
    _activeRating = movie.rating;
    _activeYear = movie.releaseYear;
    _activeGenre = movie.genre;
    _activeCountry = movie.country;
    _activeDuration = movie.duration;
    _isSeries = movie.isSeries || _isShortsMode || _seasons.isNotEmpty;
    _dubs = movie.dubs;
    if (_dubs.isNotEmpty) {
      var idx = _dubs.indexWhere(
        (d) =>
            (d.subjectId.isNotEmpty && d.subjectId == _activeSubjectId) ||
            (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath),
      );
      if (idx < 0) {
        idx = _dubs.indexWhere((d) => d.original);
      }
      if (idx < 0) {
        final badge = movie.movieLanguageBadge?.toLowerCase() ?? '';
        if (badge.isNotEmpty) {
          idx = _dubs.indexWhere(
            (d) => d.displayName.toLowerCase().contains(badge),
          );
        }
      }
      _selectedDubIndex = idx >= 0 ? idx : 0;
    } else {
      _selectedDubIndex = 0;
    }
  }

  @override
  void dispose() {
    _hideControlsTimer?.cancel();
    _reelPageController?.dispose();
    _restoreSystemUi();
    final c = _controller;
    _controller = null;
    c?.removeListener(_onVideoTick);
    c?.dispose();
    super.dispose();
  }

  void _applyOrientationForCurrentMode() {
    if (_isShortsMode) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      SystemChrome.setPreferredOrientations(const [
        DeviceOrientation.portraitUp,
      ]);
    } else if (_isFullscreen) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      SystemChrome.setPreferredOrientations(const [
        DeviceOrientation.landscapeLeft,
        DeviceOrientation.landscapeRight,
      ]);
    } else {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
      SystemChrome.setPreferredOrientations(const [
        DeviceOrientation.portraitUp,
      ]);
    }
  }

  void _enterFullscreen() {
    setState(() {
      _isFullscreen = true;
      _showControls = true;
      _activePanel = _LandscapePanel.none;
    });
    _applyOrientationForCurrentMode();
    _scheduleHideControls();
  }

  void _exitFullscreen() {
    _hideControlsTimer?.cancel();
    setState(() {
      _isFullscreen = false;
      _isLocked = false;
      _showControls = true;
      _activePanel = _LandscapePanel.none;
    });
    _applyOrientationForCurrentMode();
  }

  void _restoreSystemUi() {
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    SystemChrome.setPreferredOrientations(const [
      DeviceOrientation.portraitUp,
      DeviceOrientation.portraitDown,
      DeviceOrientation.landscapeLeft,
      DeviceOrientation.landscapeRight,
    ]);
  }

  bool get _isLookr =>
      _currentMovie.isLookrServer || widget.server == AppServer.server3;

  bool get _isStoryTv =>
      _currentMovie.isStoryTvServer || widget.server == AppServer.server4;

  bool get _isFreeReels =>
      _currentMovie.isFreeReelsServer || widget.server == AppServer.server5;

  bool get _usePlaylistForReels =>
      _isShortsMode && _totalEpisodesCount <= 1 && widget.playlist.length > 1;

  int get _reelItemCount {
    if (_usePlaylistForReels) return widget.playlist.length;
    final eps = _totalEpisodesCount;
    return eps > 1 ? eps : 1;
  }

  int get _currentReelIndex {
    if (_usePlaylistForReels) {
      return _playlistIndex.clamp(0, widget.playlist.length - 1);
    }
    if (_isStoryTv || _isFreeReels) {
      if (_dramaEpisodes.isEmpty) return 0;
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx >= 0 ? idx : 0;
    }
    final eps = _totalEpisodesCount;
    if (eps <= 1) return 0;
    return (_selectedEpisode - 1).clamp(0, eps - 1);
  }

  String _reelCoverForIndex(int index) {
    if (_usePlaylistForReels && index >= 0 && index < widget.playlist.length) {
      final item = widget.playlist[index];
      return item.coverUrl.isNotEmpty ? item.coverUrl : item.backdropUrl;
    }
    if ((_isStoryTv || _isFreeReels) &&
        index >= 0 &&
        index < _dramaEpisodes.length) {
      final thumb = _dramaEpisodes[index].thumb;
      if (thumb.isNotEmpty) return thumb;
    }
    return _activeBackdrop;
  }

  Future<void> _onReelPageChanged(int index) async {
    if (!_isShortsMode) return;
    if (_usePlaylistForReels) {
      if (index < 0 ||
          index >= widget.playlist.length ||
          index == _playlistIndex) {
        return;
      }
      final nextMovie = widget.playlist[index];
      setState(() {
        _playlistIndex = index;
        _currentMovie = nextMovie;
        _syncFieldsFromMovie(nextMovie);
        _seasons = [];
        _dramaEpisodes = [];
        _selectedSeason = 1;
        _selectedEpisode = 1;
        _streams = [];
        _selectedStream = null;
      });
      await _loadDetailAndInitialStream();
      return;
    }

    if (_isStoryTv || _isFreeReels) {
      if (index < 0 || index >= _dramaEpisodes.length) return;
      final epNum = _dramaEpisodes[index].index;
      if (epNum == _selectedEpisode) return;
      await _loadDramaEpisodeStream(epNum);
      return;
    }

    final targetEp = index + 1;
    if (targetEp == _selectedEpisode) return;
    setState(() => _selectedEpisode = targetEp);
    await _loadVideoStreamsForCurrentSelection();
  }

  Map<String, String> get _playbackHeaders {
    if (_isLookr) return LookrApiService.videoHeaders;
    if (!_isStoryTv && !_isFreeReels) {
      return MovieBoxApiService.streamPlaybackHeaders;
    }
    return const {};
  }

  Future<void> _loadDetailAndInitialStream() async {
    setState(() {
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
      _applySubjectDetail(
        detail,
        resetSeasonSelection: widget.initialEpisode == 1 && widget.initialSeason == 1,
      );
      _recordWatchHistory();
      if (mounted) setState(() {});
    }

    await _loadVideoStreamsForCurrentSelection();
  }

  void _applySubjectDetail(
    SubjectDetailResult detail, {
    bool resetSeasonSelection = false,
    int? preserveSelectedDubIndex,
  }) {
    _activeSubjectId =
        detail.subjectId.isNotEmpty ? detail.subjectId : _activeSubjectId;
    _activeDetailPath =
        detail.detailPath.isNotEmpty ? detail.detailPath : _activeDetailPath;
    if (detail.title.isNotEmpty) _activeTitle = detail.title;
    if (detail.description.isNotEmpty) {
      _activeDescription = detail.description;
    }
    if (detail.coverUrl.isNotEmpty) _activeCoverUrl = detail.coverUrl;
    if (detail.backdropUrl.isNotEmpty) _activeBackdrop = detail.backdropUrl;
    if (detail.rating.isNotEmpty) _activeRating = detail.rating;
    if (detail.releaseYear.isNotEmpty) _activeYear = detail.releaseYear;
    if (detail.genre.isNotEmpty) _activeGenre = detail.genre;
    if (detail.country.isNotEmpty) _activeCountry = detail.country;
    if (detail.durationFormatted.isNotEmpty) {
      _activeDuration = detail.durationFormatted;
    }
    if (detail.cast.isNotEmpty) _activeCast = detail.cast;
    _isSeries = detail.isSeries || detail.subjectType == 7;
    if (detail.subjectType == 7 && !_isShortsMode) {
      _isShortsMode = true;
      _isFullscreen = false;
      _aspectMode = VideoAspectMode.fill;
      _reelPageController ??= PageController(initialPage: 0);
      _applyOrientationForCurrentMode();
    }
    _seasons = detail.seasons;
    if (detail.dubs.isNotEmpty) {
      _dubs = detail.dubs;
      var origIdx = _dubs.indexWhere(
        (d) =>
            (d.subjectId.isNotEmpty && d.subjectId == _activeSubjectId) ||
            (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath),
      );
      if (origIdx < 0 && preserveSelectedDubIndex != null) {
        origIdx = preserveSelectedDubIndex.clamp(0, _dubs.length - 1);
      }
      if (origIdx < 0) {
        origIdx = _dubs.indexWhere((d) => d.original);
      }
      if (origIdx < 0) {
        final badge = _currentMovie.movieLanguageBadge?.toLowerCase() ?? '';
        if (badge.isNotEmpty) {
          origIdx = _dubs.indexWhere(
            (d) => d.displayName.toLowerCase().contains(badge),
          );
        }
      }
      _selectedDubIndex = origIdx >= 0 ? origIdx : 0;
    } else if (_dubs.isNotEmpty) {
      if (preserveSelectedDubIndex != null) {
        _selectedDubIndex = preserveSelectedDubIndex.clamp(0, _dubs.length - 1);
      } else {
        final origIdx = _dubs.indexWhere(
          (d) =>
              (d.subjectId.isNotEmpty && d.subjectId == _activeSubjectId) ||
              (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath) ||
              d.original,
        );
        if (origIdx >= 0) _selectedDubIndex = origIdx;
      }
    }
    if (_seasons.isNotEmpty) {
      if (resetSeasonSelection ||
          !_seasons.any((s) => s.seasonNumber == _selectedSeason)) {
        _selectedSeason = _seasons.first.seasonNumber;
        _selectedEpisode = 1;
      } else {
        final maxEp = _seasons
            .firstWhere((s) => s.seasonNumber == _selectedSeason)
            .maxEp;
        if (maxEp > 0 && _selectedEpisode > maxEp) {
          _selectedEpisode = 1;
        }
      }
    }
  }

  Future<void> _loadStoryTvDetailAndPlay() async {
    final showId = _activeSubjectId.isNotEmpty
        ? _activeSubjectId
        : _activeDetailPath;
    final (epCount, list) = await StoryTvApiService.fetchEpisodeList(showId);
    if (!mounted) return;

    final effectiveCount = epCount > 0
        ? epCount
        : (_currentMovie.totalEpisodes > 0 ? _currentMovie.totalEpisodes : 1);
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
    });
    if (_reelPageController != null &&
        _reelPageController!.hasClients &&
        _reelPageController!.page?.round() != 0) {
      _reelPageController!.jumpToPage(0);
    }

    await _loadDramaEpisodeStream(_selectedEpisode);
  }

  Future<void> _loadFreeReelsDetailAndPlay() async {
    final seriesId =
        _activeSubjectId.isNotEmpty ? _activeSubjectId : _activeDetailPath;
    final list = await FreeReelsApiService.fetchEpisodes(seriesId);
    if (!mounted) return;

    if (list.isEmpty && _currentMovie.directUrl.isNotEmpty) {
      final fallbackEp = DramaEpisodeItem(
        index: 1,
        title: 'Episode 1',
        url: _currentMovie.directUrl,
        qualities: [
          MovieStream(
            id: 'fr_direct',
            resolution: '720',
            format: 'MP4',
            url: _currentMovie.directUrl,
          ),
        ],
      );
      setState(() {
        _isSeries = true;
        _dramaEpisodes = [fallbackEp];
        _selectedEpisode = 1;
      });
      await _applyStreamsAndPlay(fallbackEp.qualities);
      return;
    }

    setState(() {
      _isSeries = true;
      _dramaEpisodes = list;
      _selectedEpisode = list.isNotEmpty ? list.first.index : 1;
    });
    if (_reelPageController != null &&
        _reelPageController!.hasClients &&
        _reelPageController!.page?.round() != 0) {
      _reelPageController!.jumpToPage(0);
    }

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
    String? url = (epIndex == 1 && _currentMovie.directUrl.isNotEmpty)
        ? _currentMovie.directUrl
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
          resolution: '720',
          format: url.contains('.m3u8') ? 'HLS' : 'MP4',
          url: url,
        ),
      ];
    }
    if (!mounted) return;
    await _applyStreamsAndPlay(qualities);
  }

  Future<void> _loadVideoStreamsForCurrentSelection({
    Duration seekTo = Duration.zero,
  }) async {
    setState(() {
      _isLoadingStream = true;
      _streamError = null;
    });

    _recordWatchHistory();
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
    await _applyStreamsAndPlay(fetched, seekTo: seekTo);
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

    // Sort highest numeric resolution first (NO Auto fallback; max quality default selected)
    final sorted = List<MovieStream>.of(candidates)
      ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));

    MovieStream chosen = sorted.first;
    if (_selectedStream != null) {
      final sameRes = sorted
          .where((s) => s.resolution == _selectedStream!.resolution)
          .firstOrNull;
      if (sameRes != null) chosen = sameRes;
    }

    setState(() {
      _streams = sorted;
      _selectedStream = chosen;
    });

    await _startStreamUrl(chosen.url, seekTo: seekTo, fallbackQueue: sorted);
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
      if (_isShortsMode &&
          _reelPageController != null &&
          _reelPageController!.hasClients &&
          _currentReelIndex + 1 < _reelItemCount) {
        _reelPageController!.nextPage(
          duration: const Duration(milliseconds: 300),
          curve: Curves.easeOutCubic,
        );
      } else if (_hasNextEpisode) {
        _goToNextEpisode();
      }
    }
    setState(() {});
  }

  int get _totalEpisodesCount {
    if (_isStoryTv || _isFreeReels) return _dramaEpisodes.length;
    final activeSeasonObj = _seasons
        .where((s) => s.seasonNumber == _selectedSeason)
        .firstOrNull;
    return activeSeasonObj?.maxEp ?? 0;
  }

  bool get _hasPrevEpisode {
    if (!_isSeries) return false;
    if (_isStoryTv || _isFreeReels) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx > 0;
    }
    if (_selectedEpisode > 1) return true;
    final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
    return sIdx > 0;
  }

  bool get _hasNextEpisode {
    if (!_isSeries) return false;
    if (_isStoryTv || _isFreeReels) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx >= 0 && idx + 1 < _dramaEpisodes.length;
    }
    final maxEp = _totalEpisodesCount;
    if (_selectedEpisode < maxEp) return true;
    final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
    return sIdx >= 0 && sIdx + 1 < _seasons.length;
  }

  void _goToPrevEpisode() {
    if (_isStoryTv || _isFreeReels) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      if (idx > 0) {
        _loadDramaEpisodeStream(_dramaEpisodes[idx - 1].index);
      }
      return;
    }
    if (_selectedEpisode > 1) {
      setState(() => _selectedEpisode--);
      _loadVideoStreamsForCurrentSelection();
    } else {
      final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
      if (sIdx > 0) {
        final prevSeason = _seasons[sIdx - 1];
        setState(() {
          _selectedSeason = prevSeason.seasonNumber;
          _selectedEpisode = prevSeason.maxEp > 0 ? prevSeason.maxEp : 1;
        });
        _loadVideoStreamsForCurrentSelection();
      }
    }
  }

  void _goToNextEpisode() {
    if (_isStoryTv || _isFreeReels) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      if (idx >= 0 && idx + 1 < _dramaEpisodes.length) {
        _loadDramaEpisodeStream(_dramaEpisodes[idx + 1].index);
      }
      return;
    }
    final maxEp = _totalEpisodesCount;
    if (_selectedEpisode < maxEp) {
      setState(() => _selectedEpisode++);
      _loadVideoStreamsForCurrentSelection();
    } else {
      final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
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
          _activePanel == _LandscapePanel.none &&
          (_controller?.value.isPlaying ?? false)) {
        setState(() => _showControls = false);
      }
    });
  }

  void _toggleControls() {
    if (_activePanel != _LandscapePanel.none) {
      setState(() => _activePanel = _LandscapePanel.none);
      _scheduleHideControls();
      return;
    }
    setState(() => _showControls = !_showControls);
    if (_showControls) _scheduleHideControls();
  }

  void _togglePlayPause() {
    final ctrl = _controller;
    if (ctrl == null || !ctrl.value.isInitialized) return;
    if (ctrl.value.isPlaying) {
      ctrl.pause();
      _hideControlsTimer?.cancel();
    } else {
      ctrl.play();
      _scheduleHideControls();
    }
    setState(() {});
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
    final pos = _controller?.value.position ?? Duration.zero;
    setState(() {
      _selectedDubIndex = idx;
      if (dub.subjectId.isNotEmpty && dub.subjectId != _activeSubjectId) {
        _activeSubjectId = dub.subjectId;
        _activeDetailPath =
            dub.detailPath.isNotEmpty ? dub.detailPath : '';
      } else if (dub.detailPath.isNotEmpty &&
          dub.detailPath != _activeDetailPath) {
        _activeDetailPath = dub.detailPath;
        _activeSubjectId = dub.subjectId.isNotEmpty ? dub.subjectId : '';
      }
      if (widget.autoLoad) {
        _isLoadingStream = true;
        _streamError = null;
      }
    });
    if (!widget.autoLoad) return;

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
      _applySubjectDetail(detail, preserveSelectedDubIndex: idx);
      _recordWatchHistory();
      setState(() {});
    }
    await _loadVideoStreamsForCurrentSelection(seekTo: pos);
  }

  void _openShortsAspectSheet() {
    _hideControlsTimer?.cancel();
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => ClayShortsAspectSheet(
        activeMode: _aspectMode,
        onSelectMode: (mode) {
          setState(() => _aspectMode = mode);
          _scheduleHideControls();
        },
      ),
    );
  }

  void _openShortsSettingsSheet() {
    _hideControlsTimer?.cancel();
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => ClayShortsSettingsSheet(
        streams: _streams,
        selectedStream: _selectedStream,
        onSelectStream: (s) async {
          final pos = _controller?.value.position ?? Duration.zero;
          setState(() => _selectedStream = s);
          await _startStreamUrl(s.url, seekTo: pos);
        },
        dubs: _dubs,
        selectedDubIndex: _selectedDubIndex,
        onSelectDub: _switchDub,
      ),
    );
  }

  void _openShortsEpisodesSheet() {
    _hideControlsTimer?.cancel();
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setSheetState) {
          final epNums = _dramaEpisodes.isNotEmpty
              ? _dramaEpisodes.map((e) => e.index).toList()
              : List.generate(
                  _totalEpisodesCount > 0 ? _totalEpisodesCount : 1,
                  (i) => i + 1,
                );
          return SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
              child: ConstrainedBox(
                constraints: BoxConstraints(
                  maxHeight: MediaQuery.sizeOf(ctx).height * 0.78,
                ),
                child: Container(
                  decoration: BoxDecoration(
                    color: ClayPalette.playerLavender,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  padding: const EdgeInsets.fromLTRB(14, 10, 14, 14),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Container(
                        width: 44,
                        height: 5,
                        decoration: BoxDecoration(
                          color: const Color(0xFFB7AEDF),
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                      const SizedBox(height: 10),
                      Flexible(
                        child: ClayEpisodesPickerContent(
                          seasons: _seasons,
                          selectedSeason: _selectedSeason,
                          onSelectSeason: (se) {
                            setState(() {
                              _selectedSeason = se;
                              _selectedEpisode = 1;
                            });
                            setSheetState(() {});
                            if (_isShortsMode &&
                                _reelPageController != null &&
                                _reelPageController!.hasClients) {
                              _reelPageController!.jumpToPage(0);
                            }
                            if (widget.autoLoad) {
                              _loadVideoStreamsForCurrentSelection();
                            }
                          },
                          episodeNumbers: epNums,
                          selectedEpisode: _selectedEpisode,
                          crossAxisCount: 5,
                          onSelectEpisode: (ep) {
                            Navigator.of(ctx).pop();
                            if (_isShortsMode &&
                                _reelPageController != null &&
                                _reelPageController!.hasClients &&
                                !_usePlaylistForReels) {
                              final targetPage = (_isStoryTv || _isFreeReels)
                                  ? _dramaEpisodes
                                      .indexWhere((e) => e.index == ep)
                                      .clamp(0, _reelItemCount - 1)
                                  : (ep - 1).clamp(0, _reelItemCount - 1);
                              if (targetPage != _currentReelIndex) {
                                _reelPageController!.jumpToPage(targetPage);
                                return;
                              }
                            }
                            if (_isStoryTv || _isFreeReels) {
                              _loadDramaEpisodeStream(ep);
                            } else {
                              setState(() => _selectedEpisode = ep);
                              if (widget.autoLoad) {
                                _loadVideoStreamsForCurrentSelection();
                              }
                            }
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
      ),
    );
  }

  void _openDownloadSheet() {
    _hideControlsTimer?.cancel();
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => DownloadPickerScreen(
          title: _activeTitle,
          server: widget.server,
          subjectId: _activeSubjectId,
          detailPath: _activeDetailPath,
          posterUrl: _activeCoverUrl,
          isSeries:
              _isSeries || _seasons.isNotEmpty || _totalEpisodesCount > 0,
          seasons: _seasons,
          initialSeason: _selectedSeason,
          totalEpisodes: _totalEpisodesCount,
          dramaEpisodes: _dramaEpisodes,
          dubs: _dubs,
          initialDubIndex: _selectedDubIndex,
          initialStreams: _streams,
          headers: _playbackHeaders,
        ),
      ),
    );
  }

  String _formatDuration(Duration d) {
    final h = d.inHours;
    final m = (d.inMinutes % 60).toString().padLeft(2, '0');
    final s = (d.inSeconds % 60).toString().padLeft(2, '0');
    return h > 0 ? '$h:$m:$s' : '$m:$s';
  }

  @override
  Widget build(BuildContext context) {
    final ctrl = _controller;
    final initialized = ctrl != null && ctrl.value.isInitialized;
    final pos = initialized ? ctrl.value.position : Duration.zero;
    final dur = initialized ? ctrl.value.duration : Duration.zero;

    if (!_isShortsMode && !_isFullscreen) {
      return _buildPortraitDetailScaffold(
        context,
        ctrl: ctrl,
        initialized: initialized,
        isPlaying: ctrl?.value.isPlaying ?? false,
        pos: pos,
        dur: dur,
      );
    }

    return PopScope(
      canPop: _isShortsMode
          ? (_activePanel == _LandscapePanel.none && !_isLocked)
          : false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          if (_activePanel != _LandscapePanel.none) {
            setState(() => _activePanel = _LandscapePanel.none);
          } else if (_isLocked) {
            setState(() {
              _isLocked = false;
              _showControls = true;
            });
            _scheduleHideControls();
          } else if (!_isShortsMode && _isFullscreen) {
            _exitFullscreen();
          }
        }
      },
      child: Scaffold(
        backgroundColor: Colors.black,
        body: Stack(
          fit: StackFit.expand,
          children: [
            if (_isShortsMode && _reelPageController != null)
              PageView.builder(
                controller: _reelPageController,
                scrollDirection: Axis.vertical,
                physics: _isLocked
                    ? const NeverScrollableScrollPhysics()
                    : const PageScrollPhysics(),
                itemCount: _reelItemCount,
                onPageChanged: _onReelPageChanged,
                itemBuilder: (context, index) {
                  final isActivePage = index == _currentReelIndex;
                  final pageCover = _reelCoverForIndex(index);
                  return Stack(
                    fit: StackFit.expand,
                    children: [
                      if (pageCover.isNotEmpty)
                        Opacity(
                          opacity: isActivePage && initialized ? 0.0 : 0.45,
                          child: CachedNetworkImage(
                            imageUrl: pageCover,
                            fit: BoxFit.cover,
                            errorWidget: (_, __, ___) =>
                                const SizedBox.shrink(),
                          ),
                        ),
                      if (isActivePage && initialized)
                        _buildAspectAwareVideo(ctrl),
                    ],
                  );
                },
              )
            else if (initialized)
              _buildAspectAwareVideo(ctrl)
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
                  color: ClayPalette.coralPink,
                  strokeWidth: 3.4,
                ),
              ),
            if (_streamError != null && !_isLoadingStream)
              _buildErrorOverlay(),
            if (_isLocked)
              _buildLockedOverlay()
            else if (_isShortsMode)
              _buildShortsPlayerOverlay(
                initialized: initialized,
                isPlaying: ctrl?.value.isPlaying ?? false,
                pos: pos,
                dur: dur,
              )
            else
              _buildLandscapePlayerOverlay(
                initialized: initialized,
                isPlaying: ctrl?.value.isPlaying ?? false,
                pos: pos,
                dur: dur,
              ),
            if (!_isShortsMode && _activePanel != _LandscapePanel.none)
              _buildLandscapeRightPanel(),
          ],
        ),
      ),
    );
  }

  Widget _buildPortraitDetailScaffold(
    BuildContext context, {
    required VideoPlayerController? ctrl,
    required bool initialized,
    required bool isPlaying,
    required Duration pos,
    required Duration dur,
  }) {
    final clay = context.clay;
    final metaParts = <String>[
      if (_activeRating.isNotEmpty && _activeRating != '0') '★ $_activeRating',
      if (_activeYear.isNotEmpty) _activeYear,
      if (_activeDuration.isNotEmpty) _activeDuration,
      if (_activeCountry.isNotEmpty) _activeCountry,
      if (_isSeries) 'S$_selectedSeason • Ep $_selectedEpisode',
    ];
    final genreTags = _activeGenre
        .split(RegExp(r'[,/|•]+'))
        .map((g) => g.trim())
        .where((g) => g.isNotEmpty)
        .toList();
    final hasEpisodes =
        _isSeries || _seasons.isNotEmpty || _totalEpisodesCount > 0;
    final posterUrl =
        _activeCoverUrl.isNotEmpty ? _activeCoverUrl : _activeBackdrop;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            // Full-width edge-to-edge Mini-Player without rounded container
            SizedBox(
              width: double.infinity,
              child: AspectRatio(
                aspectRatio: 16 / 9,
                child: Container(
                  color: const Color(0xFF194B5A),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      if (initialized)
                        _buildAspectAwareVideo(ctrl!)
                      else if (_activeBackdrop.isNotEmpty)
                        CachedNetworkImage(
                          imageUrl: _activeBackdrop,
                          fit: BoxFit.fill,
                          errorWidget: (_, __, ___) => const SizedBox.shrink(),
                        ),
                      GestureDetector(
                        behavior: HitTestBehavior.translucent,
                        onTap: _toggleControls,
                        child: const SizedBox.expand(),
                      ),
                      if (_showControls)
                        IgnorePointer(
                          child: DecoratedBox(
                            decoration: BoxDecoration(
                              gradient: LinearGradient(
                                begin: Alignment.topCenter,
                                end: Alignment.bottomCenter,
                                colors: [
                                  Colors.black.withValues(alpha: 0.28),
                                  Colors.black.withValues(alpha: 0.14),
                                  Colors.black.withValues(alpha: 0.40),
                                ],
                              ),
                            ),
                          ),
                        ),
                      if (_isLoadingStream ||
                          (initialized && ctrl!.value.isBuffering))
                        const Center(
                          child: CircularProgressIndicator(
                            color: ClayPalette.coralPink,
                            strokeWidth: 3.2,
                          ),
                        ),
                      if (_streamError != null && !_isLoadingStream)
                        Center(
                          child: ClayTapScale(
                            onTap: _loadVideoStreamsForCurrentSelection,
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 8,
                              ),
                              decoration: ClayDecorations.coralOrb(
                                radius: 14,
                                depth: 0.7,
                              ),
                              child: const Text(
                                'Retry Stream',
                                style: TextStyle(
                                  color: ClayPalette.playerPlum,
                                  fontSize: 12.5,
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                            ),
                          ),
                        ),
                      if (_showControls) ...[
                        Positioned(
                          top: 8,
                          left: 8,
                          child: ClayPlayerCircleButton(
                            icon: Icons.arrow_back_ios_new_rounded,
                            tooltip: 'Back',
                            size: 38,
                            iconSize: 17,
                            onTap: () => Navigator.of(context).pop(),
                          ),
                        ),
                        Positioned(
                          top: 8,
                          right: 8,
                          child: ClayPlayerCircleButton(
                            icon: Icons.fullscreen_rounded,
                            tooltip: 'Fullscreen',
                            size: 38,
                            iconSize: 20,
                            onTap: _enterFullscreen,
                          ),
                        ),
                        if (!_isLoadingStream)
                          Center(
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Opacity(
                                  opacity: (!_isSeries || _hasPrevEpisode)
                                      ? 1.0
                                      : 0.45,
                                  child: ClayPlayerCircleButton(
                                    icon: _isSeries
                                        ? Icons.skip_previous_rounded
                                        : Icons.replay_10_rounded,
                                    tooltip: _isSeries
                                        ? 'Previous Episode'
                                        : 'Replay 10s',
                                    size: 40,
                                    iconSize: 20,
                                    onTap: _isSeries
                                        ? (_hasPrevEpisode
                                            ? _goToPrevEpisode
                                            : () {})
                                        : () => _seekRelative(-10),
                                  ),
                                ),
                                const SizedBox(width: 14),
                                ClayPlayPauseSquircle(
                                  isPlaying: isPlaying,
                                  onTap: _togglePlayPause,
                                  size: 56,
                                  radius: 20,
                                ),
                                const SizedBox(width: 14),
                                Opacity(
                                  opacity: (!_isSeries || _hasNextEpisode)
                                      ? 1.0
                                      : 0.45,
                                  child: ClayPlayerCircleButton(
                                    icon: _isSeries
                                        ? Icons.skip_next_rounded
                                        : Icons.forward_10_rounded,
                                    tooltip: _isSeries
                                        ? 'Next Episode'
                                        : 'Forward 10s',
                                    size: 40,
                                    iconSize: 20,
                                    onTap: _isSeries
                                        ? (_hasNextEpisode
                                            ? _goToNextEpisode
                                            : () {})
                                        : () => _seekRelative(10),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        Positioned(
                          left: 14,
                          right: 14,
                          bottom: 4,
                          child: ClayPlayerProgressBar(
                            position: pos,
                            duration: dur,
                            height: 8,
                            onSeek: (target) {
                              _controller?.seekTo(target);
                              _scheduleHideControls();
                            },
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
            // Scrollable Detail Content Below Mini-Player
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(14, 14, 14, 28),
                children: [
                  // Left Thumbnail + Right Title, Meta, Separate Genre Tags & Action Buttons
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      ClipRRect(
                        borderRadius: BorderRadius.circular(6),
                        child: Container(
                          width: 102,
                          height: 148,
                          color: clay.surfaceElevated,
                          child: posterUrl.isNotEmpty
                              ? CachedNetworkImage(
                                  imageUrl: posterUrl,
                                  memCacheWidth: 320,
                                  fit: BoxFit.fill,
                                  placeholder: (_, __) =>
                                      Container(color: clay.canvasDeep),
                                  errorWidget: (_, __, ___) => Icon(
                                    Icons.movie_creation_rounded,
                                    color: clay.textMuted,
                                    size: 32,
                                  ),
                                )
                              : Icon(
                                  Icons.movie_creation_rounded,
                                  color: clay.textMuted,
                                  size: 32,
                                ),
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Expanded(
                                  child: Text(
                                    _activeTitle,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: TextStyle(
                                      color: clay.textPrimary,
                                      fontSize: 17.5,
                                      fontWeight: FontWeight.w900,
                                      height: 1.2,
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 6),
                                ClayIconButton(
                                  icon: _isSaved
                                      ? Icons.bookmark_rounded
                                      : Icons.bookmark_outline_rounded,
                                  tooltip: 'Save',
                                  size: 36,
                                  iconColor: _isSaved
                                      ? ClayPalette.coralPinkDark
                                      : clay.textPrimary,
                                  onTap: () =>
                                      setState(() => _isSaved = !_isSaved),
                                ),
                              ],
                            ),
                            if (metaParts.isNotEmpty) ...[
                              const SizedBox(height: 4),
                              Text(
                                metaParts.join(' • '),
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: clay.textSecondary,
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ],
                            if (genreTags.isNotEmpty) ...[
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: List.generate(genreTags.length, (i) {
                                  const pillColors = [
                                    ClayPalette.pastelPink,
                                    ClayPalette.pastelBlue,
                                    ClayPalette.pastelYellow,
                                    ClayPalette.pastelMint,
                                  ];
                                  final pillColor =
                                      pillColors[i % pillColors.length];
                                  return Container(
                                    decoration: ClayDecorations.pastelPill(
                                      clay,
                                      pillColor,
                                      radius: 6,
                                      depth: 0.65,
                                    ),
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 9,
                                      vertical: 4,
                                    ),
                                    child: Text(
                                      genreTags[i],
                                      style: TextStyle(
                                        color: clay.isDark
                                            ? Colors.white
                                            : ClayPalette.playerPlum,
                                        fontSize: 11,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  );
                                }),
                              ),
                            ],
                            const SizedBox(height: 12),
                            Row(
                              children: [
                                if (hasEpisodes) ...[
                                  Expanded(
                                    child: _DetailActionButton(
                                      icon: Icons.format_list_bulleted_rounded,
                                      label: 'Episodes',
                                      backgroundColor: clay.surfaceElevated,
                                      foregroundColor: clay.textPrimary,
                                      onTap: _openShortsEpisodesSheet,
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                ],
                                Expanded(
                                  child: _DetailActionButton(
                                    icon: Icons.download_rounded,
                                    label: 'Download',
                                    backgroundColor: ClayPalette.coralPink,
                                    foregroundColor: clay.isDark
                                        ? Colors.white
                                        : ClayPalette.playerPlum,
                                    onTap: _openDownloadSheet,
                                  ),
                                ),
                                if (!hasEpisodes) ...[
                                  const SizedBox(width: 8),
                                  const Expanded(child: SizedBox.shrink()),
                                ],
                              ],
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  if (_dubs.isNotEmpty) ...[
                    const SizedBox(height: 18),
                    Text(
                      'Languages',
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 15,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: List.generate(_dubs.length, (i) {
                        return ClayPillChip(
                          label: _dubs[i].displayName,
                          selected: i == _selectedDubIndex,
                          accentColor: ClayPalette.coralPinkDark,
                          borderRadius: 8,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 7,
                          ),
                          onTap: () => _switchDub(i),
                        );
                      }),
                    ),
                  ],
                  if (_activeDescription.isNotEmpty) ...[
                    const SizedBox(height: 18),
                    ClayContainer(
                      radius: 16,
                      depth: 0.7,
                      color: clay.surfaceElevated,
                      padding: const EdgeInsets.all(14),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Overview',
                            style: TextStyle(
                              color: clay.textPrimary,
                              fontSize: 14.5,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            _activeDescription,
                            style: TextStyle(
                              color: clay.textSecondary,
                              fontSize: 13,
                              height: 1.45,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                  if (_activeCast.isNotEmpty) ...[
                    const SizedBox(height: 18),
                    Text(
                      'Cast',
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 15,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 10),
                    GridView.builder(
                      shrinkWrap: true,
                      physics: const NeverScrollableScrollPhysics(),
                      itemCount: _activeCast.length,
                      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                        crossAxisCount:
                            MediaQuery.sizeOf(context).width >= 600 ? 6 : 4,
                        mainAxisSpacing: 8,
                        crossAxisSpacing: 8,
                        childAspectRatio: 0.60,
                      ),
                      itemBuilder: (_, idx) {
                        final actor = _activeCast[idx];
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Expanded(
                              child: ClipRRect(
                                borderRadius: BorderRadius.circular(6),
                                child: Container(
                                  color: clay.surfaceElevated,
                                  child: actor.avatarUrl.isNotEmpty
                                      ? CachedNetworkImage(
                                          imageUrl: actor.avatarUrl,
                                          memCacheWidth: 200,
                                          fit: BoxFit.fill,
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
                            ),
                            const SizedBox(height: 4),
                            SizedBox(
                              height: 28,
                              child: Align(
                                alignment: Alignment.topCenter,
                                child: Text(
                                  actor.name,
                                  maxLines: 2,
                                  textAlign: TextAlign.center,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: clay.textPrimary,
                                    fontSize: 10.5,
                                    fontWeight: FontWeight.w700,
                                    height: 1.15,
                                  ),
                                ),
                              ),
                            ),
                          ],
                        );
                      },
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildAspectAwareVideo(VideoPlayerController ctrl) {
    final w = ctrl.value.size.width > 0 ? ctrl.value.size.width : 1280.0;
    final h = ctrl.value.size.height > 0 ? ctrl.value.size.height : 720.0;
    final ar = ctrl.value.aspectRatio > 0 ? ctrl.value.aspectRatio : (w / h);

    switch (_aspectMode) {
      case VideoAspectMode.fit:
        return Center(
          child: AspectRatio(
            aspectRatio: ar,
            child: VideoPlayer(ctrl),
          ),
        );
      case VideoAspectMode.fill:
        return SizedBox.expand(
          child: ClipRect(
            child: FittedBox(
              fit: BoxFit.cover,
              child: SizedBox(width: w, height: h, child: VideoPlayer(ctrl)),
            ),
          ),
        );
      case VideoAspectMode.stretch:
        return SizedBox.expand(
          child: FittedBox(
            fit: BoxFit.fill,
            child: SizedBox(width: w, height: h, child: VideoPlayer(ctrl)),
          ),
        );
      case VideoAspectMode.zoom:
        return SizedBox.expand(
          child: ClipRect(
            child: Transform.scale(
              scale: 1.24,
              child: FittedBox(
                fit: BoxFit.cover,
                child: SizedBox(width: w, height: h, child: VideoPlayer(ctrl)),
              ),
            ),
          ),
        );
      case VideoAspectMode.ratio16x9:
        return Center(
          child: AspectRatio(
            aspectRatio: 16 / 9,
            child: FittedBox(
              fit: BoxFit.fill,
              child: SizedBox(width: w, height: h, child: VideoPlayer(ctrl)),
            ),
          ),
        );
      case VideoAspectMode.ratio4x3:
        return Center(
          child: AspectRatio(
            aspectRatio: 4 / 3,
            child: FittedBox(
              fit: BoxFit.fill,
              child: SizedBox(width: w, height: h, child: VideoPlayer(ctrl)),
            ),
          ),
        );
    }
  }

  Widget _buildErrorOverlay() {
    return Center(
      child: Container(
        margin: const EdgeInsets.symmetric(horizontal: 28),
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          color: ClayPalette.playerLavender,
          borderRadius: BorderRadius.circular(10),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withValues(alpha: 0.35),
              blurRadius: 16,
            ),
          ],
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(
              Icons.error_outline_rounded,
              color: ClayPalette.coralPinkDark,
              size: 34,
            ),
            const SizedBox(height: 8),
            Text(
              _streamError!,
              textAlign: TextAlign.center,
              style: const TextStyle(
                color: ClayPalette.playerPlum,
                fontSize: 13,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 12),
            ClayTapScale(
              onTap: () {
                if (_isStoryTv || _isFreeReels) {
                  _loadDramaEpisodeStream(_selectedEpisode);
                } else {
                  _loadVideoStreamsForCurrentSelection();
                }
              },
              child: Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 18, vertical: 10),
                decoration: ClayDecorations.coralOrb(radius: 16, depth: 0.7),
                child: const Text(
                  'Retry Stream',
                  style: TextStyle(
                    color: ClayPalette.playerPlum,
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildLockedOverlay() {
    if (!_showControls) return const SizedBox.shrink();
    return SafeArea(
      child: Align(
        alignment: Alignment.topRight,
        child: Padding(
          padding: const EdgeInsets.all(18),
          child: ClayPlayerCircleButton(
            icon: Icons.lock_open_rounded,
            tooltip: 'Unlock Controls',
            isActive: true,
            onTap: () {
              setState(() {
                _isLocked = false;
                _showControls = true;
              });
              _scheduleHideControls();
            },
          ),
        ),
      ),
    );
  }

  /// Vertical Shorts Full-Screen Player Overlay
  Widget _buildShortsPlayerOverlay({
    required bool initialized,
    required bool isPlaying,
    required Duration pos,
    required Duration dur,
  }) {
    if (!_showControls) return const SizedBox.shrink();
    final totalEps = _totalEpisodesCount;
    final epSubtitle = totalEps > 0
        ? 'Episode $_selectedEpisode of $totalEps'
        : 'Episode $_selectedEpisode';

    return SafeArea(
      child: Stack(
        fit: StackFit.expand,
        children: [
          IgnorePointer(
            child: DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [
                    Colors.black.withValues(alpha: 0.25),
                    Colors.transparent,
                    Colors.black.withValues(alpha: 0.58),
                  ],
                  stops: const [0.0, 0.45, 1.0],
                ),
              ),
            ),
          ),
          // Normal Center Play/Pause Icon (no clay box)
          if (!_isLoadingStream)
            Center(
              child: Tooltip(
                message: isPlaying ? 'Pause' : 'Play',
                child: InkWell(
                  onTap: initialized ? _togglePlayPause : null,
                  borderRadius: BorderRadius.circular(999),
                  child: Padding(
                    padding: const EdgeInsets.all(10),
                    child: Icon(
                      isPlaying
                          ? Icons.pause_rounded
                          : Icons.play_arrow_rounded,
                      color: Colors.white,
                      size: 56,
                      shadows: const [
                        Shadow(color: Colors.black54, blurRadius: 10),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          // Vertically Centered Right Action Rail (Save, Episodes, Download, Aspect, Settings as normal icons)
          Positioned(
            right: 10,
            top: 0,
            bottom: 0,
            child: Center(
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    ClayShortsActionButton(
                      icon: _isSaved
                          ? Icons.bookmark_rounded
                          : Icons.bookmark_outline_rounded,
                      label: 'Save',
                      isActive: _isSaved,
                      onTap: () => setState(() => _isSaved = !_isSaved),
                    ),
                    const SizedBox(height: 10),
                    ClayShortsActionButton(
                      icon: Icons.format_list_bulleted_rounded,
                      label: 'Episodes',
                      onTap: _openShortsEpisodesSheet,
                    ),
                    const SizedBox(height: 10),
                    ClayShortsActionButton(
                      icon: Icons.download_rounded,
                      label: 'Download',
                      onTap: _openDownloadSheet,
                    ),
                    const SizedBox(height: 10),
                    ClayShortsActionButton(
                      icon: Icons.aspect_ratio_rounded,
                      label: 'Aspect',
                      onTap: _openShortsAspectSheet,
                    ),
                    const SizedBox(height: 10),
                    ClayShortsActionButton(
                      icon: Icons.settings_outlined,
                      label: 'Settings',
                      onTap: _openShortsSettingsSheet,
                    ),
                  ],
                ),
              ),
            ),
          ),
          // Bottom Info + Normal Thin Seekbar + Time Labels
          Positioned(
            left: 16,
            right: 16,
            bottom: 8,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Padding(
                  padding: const EdgeInsets.only(right: 68, bottom: 4),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        _activeTitle,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 17,
                          fontWeight: FontWeight.w800,
                          shadows: [
                            Shadow(color: Colors.black54, blurRadius: 6),
                          ],
                        ),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        epSubtitle,
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.9),
                          fontSize: 13,
                          fontWeight: FontWeight.w600,
                          shadows: const [
                            Shadow(color: Colors.black54, blurRadius: 4),
                          ],
                        ),
                      ),
                      if (_activeDescription.isNotEmpty) ...[
                        const SizedBox(height: 4),
                        Text(
                          _activeDescription,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: Colors.white.withValues(alpha: 0.82),
                            fontSize: 12,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                ClayThinSeekBar(
                  position: pos,
                  duration: dur,
                  onSeek: (target) {
                    _controller?.seekTo(target);
                    _scheduleHideControls();
                  },
                ),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 6),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(
                        _formatDuration(pos),
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 11.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        _formatDuration(dur),
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 11.5,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  /// Full-Screen Landscape Movie & Series Player Overlay (Screenshot 6)
  Widget _buildLandscapePlayerOverlay({
    required bool initialized,
    required bool isPlaying,
    required Duration pos,
    required Duration dur,
  }) {
    if (!_showControls) return const SizedBox.shrink();

    final subtitle = _isSeries
        ? 'S$_selectedSeason • Ep $_selectedEpisode'
        : 'Movie';

    return SafeArea(
      child: Stack(
        fit: StackFit.expand,
        children: [
          IgnorePointer(
            child: DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [
                    Colors.black.withValues(alpha: 0.45),
                    Colors.transparent,
                    Colors.black.withValues(alpha: 0.55),
                  ],
                  stops: const [0.0, 0.45, 1.0],
                ),
              ),
            ),
          ),
          // Top Bar: Back + Title/Sub on left, Action Circles on right
          Positioned(
            top: 12,
            left: 16,
            right: 16,
            child: Row(
              children: [
                ClayPlayerCircleButton(
                  icon: Icons.arrow_back_ios_new_rounded,
                  tooltip: 'Exit Fullscreen',
                  iconSize: 19,
                  onTap: _exitFullscreen,
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        _activeTitle,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 16,
                          fontWeight: FontWeight.w800,
                          shadows: [
                            Shadow(color: Colors.black54, blurRadius: 5),
                          ],
                        ),
                      ),
                      Text(
                        subtitle,
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.85),
                          fontSize: 12.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ),
                if (_isSeries) ...[
                  ClayPlayerCircleButton(
                    icon: Icons.format_list_bulleted_rounded,
                    tooltip: 'Episodes',
                    isActive: _activePanel == _LandscapePanel.episodes,
                    onTap: () {
                      _hideControlsTimer?.cancel();
                      setState(() {
                        _activePanel =
                            _activePanel == _LandscapePanel.episodes
                                ? _LandscapePanel.none
                                : _LandscapePanel.episodes;
                      });
                    },
                  ),
                  const SizedBox(width: 6),
                ],
                ClayPlayerCircleButton(
                  icon: Icons.lock_outline_rounded,
                  tooltip: 'Lock Controls',
                  onTap: () {
                    setState(() {
                      _isLocked = true;
                      _activePanel = _LandscapePanel.none;
                      _showControls = true;
                    });
                    _scheduleHideControls();
                  },
                ),
                const SizedBox(width: 6),
                ClayPlayerCircleButton(
                  icon: Icons.aspect_ratio_rounded,
                  tooltip: 'Aspect Ratio',
                  isActive: _activePanel == _LandscapePanel.aspect,
                  onTap: () {
                    _hideControlsTimer?.cancel();
                    setState(() {
                      _activePanel = _activePanel == _LandscapePanel.aspect
                          ? _LandscapePanel.none
                          : _LandscapePanel.aspect;
                    });
                  },
                ),
                const SizedBox(width: 6),
                ClayPlayerCircleButton(
                  icon: Icons.settings_outlined,
                  tooltip: 'Settings',
                  isActive: _activePanel == _LandscapePanel.settings,
                  onTap: () {
                    _hideControlsTimer?.cancel();
                    setState(() {
                      _activePanel = _activePanel == _LandscapePanel.settings
                          ? _LandscapePanel.none
                          : _LandscapePanel.settings;
                    });
                  },
                ),
                const SizedBox(width: 6),
                ClayPlayerCircleButton(
                  icon: Icons.fullscreen_exit_rounded,
                  tooltip: 'Exit Fullscreen',
                  onTap: _exitFullscreen,
                ),
              ],
            ),
          ),
          // Center Controls: 5 buttons for Series, 3 buttons for Movies
          if (initialized && !_isLoadingStream && _activePanel == _LandscapePanel.none)
            Center(
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (_isSeries) ...[
                    Opacity(
                      opacity: _hasPrevEpisode ? 1.0 : 0.45,
                      child: ClayPlayerCircleButton(
                        icon: Icons.skip_previous_rounded,
                        tooltip: 'Previous Episode',
                        size: 46,
                        iconSize: 24,
                        onTap: _hasPrevEpisode ? _goToPrevEpisode : () {},
                      ),
                    ),
                    const SizedBox(width: 14),
                  ],
                  ClayPlayerCircleButton(
                    icon: Icons.replay_10_rounded,
                    tooltip: 'Replay 10s',
                    size: 46,
                    iconSize: 24,
                    onTap: () => _seekRelative(-10),
                  ),
                  const SizedBox(width: 18),
                  ClayPlayPauseSquircle(
                    isPlaying: isPlaying,
                    onTap: _togglePlayPause,
                    size: 68,
                    radius: 22,
                  ),
                  const SizedBox(width: 18),
                  ClayPlayerCircleButton(
                    icon: Icons.forward_10_rounded,
                    tooltip: 'Forward 10s',
                    size: 46,
                    iconSize: 24,
                    onTap: () => _seekRelative(10),
                  ),
                  if (_isSeries) ...[
                    const SizedBox(width: 14),
                    Opacity(
                      opacity: _hasNextEpisode ? 1.0 : 0.45,
                      child: ClayPlayerCircleButton(
                        icon: Icons.skip_next_rounded,
                        tooltip: 'Next Episode',
                        size: 46,
                        iconSize: 24,
                        onTap: _hasNextEpisode ? _goToNextEpisode : () {},
                      ),
                    ),
                  ],
                ],
              ),
            ),
          // Bottom Single-Row Progress Bar with Time on Both Sides
          Positioned(
            left: 18,
            right: 18,
            bottom: 12,
            child: Row(
              children: [
                Text(
                  _formatDuration(pos),
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: ClayPlayerProgressBar(
                    position: pos,
                    duration: dur,
                    height: 9,
                    onSeek: (target) {
                      _controller?.seekTo(target);
                      _scheduleHideControls();
                    },
                  ),
                ),
                const SizedBox(width: 12),
                Text(
                  _formatDuration(dur),
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildLandscapeRightPanel() {
    final epNums = _dramaEpisodes.isNotEmpty
        ? _dramaEpisodes.map((e) => e.index).toList()
        : List.generate(_totalEpisodesCount > 0 ? _totalEpisodesCount : 1,
            (i) => i + 1);

    return SafeArea(
      child: Stack(
        children: [
          Positioned.fill(
            child: GestureDetector(
              behavior: HitTestBehavior.translucent,
              onTap: () {
                setState(() => _activePanel = _LandscapePanel.none);
                _scheduleHideControls();
              },
              child: const SizedBox.expand(),
            ),
          ),
          Align(
            alignment: Alignment.centerRight,
            child: switch (_activePanel) {
              _LandscapePanel.settings => ClayLandscapeSettingsPanel(
                  streams: _streams,
                  selectedStream: _selectedStream,
                  onSelectStream: (s) async {
                    final pos = _controller?.value.position ?? Duration.zero;
                    setState(() {
                      _selectedStream = s;
                      _activePanel = _LandscapePanel.none;
                    });
                    await _startStreamUrl(s.url, seekTo: pos);
                  },
                  dubs: _dubs,
                  selectedDubIndex: _selectedDubIndex,
                  onSelectDub: (idx) {
                    setState(() => _activePanel = _LandscapePanel.none);
                    _switchDub(idx);
                  },
                ),
              _LandscapePanel.aspect => ClayLandscapeAspectPanel(
                  activeMode: _aspectMode,
                  onSelectMode: (mode) {
                    setState(() {
                      _aspectMode = mode;
                      _activePanel = _LandscapePanel.none;
                    });
                    _scheduleHideControls();
                  },
                ),
                _LandscapePanel.episodes => Container(
                  width: 288,
                  margin: const EdgeInsets.fromLTRB(0, 12, 12, 12),
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: ClayPalette.playerLavender,
                    borderRadius: BorderRadius.circular(10),
                    boxShadow: [
                      BoxShadow(
                        color: Colors.black.withValues(alpha: 0.32),
                        offset: const Offset(-4, 6),
                        blurRadius: 20,
                      ),
                    ],
                  ),
                  child: ClayEpisodesPickerContent(
                    seasons: _seasons,
                    selectedSeason: _selectedSeason,
                    onSelectSeason: (se) {
                      setState(() {
                        _selectedSeason = se;
                        _selectedEpisode = 1;
                      });
                      _loadVideoStreamsForCurrentSelection();
                    },
                    episodeNumbers: epNums,
                    selectedEpisode: _selectedEpisode,
                    crossAxisCount: 4,
                    onSelectEpisode: (ep) {
                      setState(() => _activePanel = _LandscapePanel.none);
                      if (_isStoryTv || _isFreeReels) {
                        _loadDramaEpisodeStream(ep);
                      } else {
                        setState(() => _selectedEpisode = ep);
                        _loadVideoStreamsForCurrentSelection();
                      }
                    },
                  ),
                ),
              _LandscapePanel.none => const SizedBox.shrink(),
            },
          ),
        ],
      ),
    );
  }
}

class _DetailActionButton extends StatelessWidget {
  const _DetailActionButton({
    required this.icon,
    required this.label,
    required this.backgroundColor,
    required this.foregroundColor,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final Color backgroundColor;
  final Color foregroundColor;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return ClayTapScale(
      onTap: onTap,
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 38),
        child: Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
          decoration: ClayDecorations.pastelPill(
            clay,
            backgroundColor,
            radius: 8,
            depth: 0.7,
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            mainAxisSize: MainAxisSize.max,
            children: [
              Icon(icon, size: 15, color: foregroundColor),
              const SizedBox(width: 5),
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: foregroundColor,
                    fontSize: 12,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
