import 'dart:async';
import 'dart:io';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:clay_video_player/clay_video_player.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/device_controls_bridge.dart';
import '../services/download_manager.dart';
import '../services/freereels_api_service.dart';
import '../services/kukutv_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/music_playback_controller.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_player_overlays.dart';
import '../widgets/clay_widgets.dart';
import 'download_picker_screen.dart';
import 'mobile_bff_pages.dart';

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
    this.startFullscreen = false,
    this.localFilePaths = const [],
    this.initialDownloadEpisodes = const [],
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
  final bool startFullscreen;
  final List<String> localFilePaths;
  final List<DownloadEpisodeTarget> initialDownloadEpisodes;

  @override
  State<PlayerDetailScreen> createState() => _PlayerDetailScreenState();
}

class _PlayerDetailScreenState extends State<PlayerDetailScreen> {
  ClayVideoController? _controller;
  PageController? _reelPageController;
  Timer? _hideControlsTimer;
  Timer? _initTimeoutTimer;
  Completer<void>? _activeInitCompleter;

  bool _showControls = true;
  bool _isLocked = false;
  late bool _isFullscreen = widget.startFullscreen && _allowShortsFromProps;
  bool get _allowShortsFromProps {
    final wantsShorts = widget.movie.isShortsContent ||
        widget.server == AppServer.server4 ||
        widget.server == AppServer.server5 ||
        widget.server == AppServer.server7;
    return !(wantsShorts && !widget.startFullscreen);
  }

  bool _isLoadingStream = true;
  String? _streamError;
  bool _didAutoAdvance = false;
  bool _suppressReelPageChange = false;
  double _verticalDragAccum = 0.0;
  int _streamLoadGeneration = 0;
  String _activeStreamUrl = '';
  String _activeStreamFormat = '';
  int _activeStreamResolution = 0;
  List<MovieStream> _activeFallbackQueue = const [];
  String _lastSyncedTrackKey = '';

  bool get _isOfflineMode => widget.localFilePaths.isNotEmpty;
  int _offlineCurrentIndex = 0;
  int? _offlineBrowseSeason;
  bool _miniPlayerSuppressed = false;
  bool _lastTickIsPlaying = false;
  bool _lastTickIsBuffering = false;

  _LandscapePanel _activePanel = _LandscapePanel.none;
  late VideoAspectMode _aspectMode = (!widget.startFullscreen &&
          (widget.movie.isShortsContent ||
              widget.server == AppServer.server4 ||
              widget.server == AppServer.server5 ||
              widget.server == AppServer.server7))
      ? VideoAspectMode.fit
      : VideoAspectMode.stretch;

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

  late bool _isShortsMode = !widget.startFullscreen &&
      (widget.movie.isShortsContent ||
          widget.server == AppServer.server4 ||
          widget.server == AppServer.server5 ||
          widget.server == AppServer.server7);
  bool _isSeries = false;
  late List<SeasonInfo> _seasons = widget.initialSeasons;
  List<DubLanguage> _dubs = [];
  List<DramaEpisodeItem> _dramaEpisodes = [];

  late int _selectedSeason = widget.initialSeason;
  late int _selectedEpisode = widget.initialEpisode;
  int _selectedDubIndex = 0;

  List<MovieStream> _streams = [];
  MovieStream? _selectedStream;

  final ValueNotifier<int> _liveMetaRevision = ValueNotifier<int>(0);
  bool _handledHardwareLag = false;
  late final ValueNotifier<PlayerDownloadSnapshot> _downloadSnapshotNotifier =
      ValueNotifier<PlayerDownloadSnapshot>(_buildDownloadSnapshot());
  final ValueNotifier<({Duration pos, Duration dur, bool buffering})>
      _videoProgressNotifier = ValueNotifier(
    (pos: Duration.zero, dur: Duration.zero, buffering: false),
  );

  double _brightness = 0.65;
  double _volume = 0.70;
  bool _isFastSpeed = false;
  Timer? _pendingSingleTapTimer;
  int? _pendingTapSide;
  int _tapSeekSide = 0;
  int _tapSeekSeconds = 0;
  double _gestureStartXFrac = 0.5;
  double _gestureStartH = 1.0;
  double _horizontalSeekAccumDx = 0.0;
  Duration _horizontalSeekStartPos = Duration.zero;
  Duration? _horizontalSeekPreviewPos;
  int _horizontalSeekDeltaSec = 0;

  IconData? _hudIcon;
  String? _hudLabel;
  double? _hudProgress;
  Alignment _hudAlignment = Alignment.center;
  Timer? _hudTimer;

  @override
  void initState() {
    super.initState();
    _syncFieldsFromMovie(_currentMovie);
    if (_isOfflineMode) {
      _isSeries = widget.localFilePaths.length > 1 || widget.movie.isSeries;
      if (widget.initialDownloadEpisodes.isNotEmpty) {
        final firstEp = widget.initialDownloadEpisodes.first;
        _selectedSeason = firstEp.seasonNumber;
        _selectedEpisode = firstEp.episodeNumber;
      }
    }
    if (_seasons.isNotEmpty &&
        !_seasons.any((s) => s.seasonNumber == _selectedSeason)) {
      _selectedSeason = _seasons.first.seasonNumber;
    }
    if (_isShortsMode) {
      final isEpisodicShort = _isOfflineMode ||
          _currentMovie.isStoryTvServer ||
          _currentMovie.isFreeReelsServer ||
          _currentMovie.isKukuTvServer ||
          _currentMovie.totalEpisodes > 1 ||
          _currentMovie.isSeries ||
          _seasons.isNotEmpty;
      _reelPageController = PageController(
        initialPage:
            (!isEpisodicShort && widget.playlist.length > 1) ? _playlistIndex : 0,
      );
    }

    _syncMiniPlayerSuppression();
    DeviceControlsBridge.instance.addVolumeListener(_onHardwareVolumeChanged);
    _applyOrientationForCurrentMode();
    if (widget.autoLoad) {
      if (!_isOfflineMode) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (mounted) _recordWatchHistory();
        });
      }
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
      isKukuTvServer: _isKukuTv,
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
      final hint = (movie.resolvedHintLanguage ?? '').trim().toLowerCase();
      var idx = _dubs.indexWhere(
        (d) =>
            (d.subjectId.isNotEmpty && d.subjectId == _activeSubjectId) ||
            (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath),
      );
      if (hint.isNotEmpty && (idx < 0 || _dubs[idx].isOriginalLabel)) {
        final byHint = _dubs.indexWhere(
          (d) =>
              !d.isOriginalLabel &&
              d.displayName.toLowerCase().contains(hint),
        );
        if (byHint >= 0) {
          idx = byHint;
        }
      }
      if (idx < 0) {
        idx = _dubs.indexWhere((d) => d.original);
      }
      if (idx < 0 && hint.isNotEmpty) {
        idx = _dubs.indexWhere(
          (d) => d.displayName.toLowerCase().contains(hint),
        );
      }
      _selectedDubIndex = idx >= 0 ? idx : 0;
    } else {
      _selectedDubIndex = 0;
    }
  }

  PlayerDownloadSnapshot _buildDownloadSnapshot() {
    return PlayerDownloadSnapshot(
      title: _activeTitle,
      subjectId: _activeSubjectId,
      detailPath: _activeDetailPath,
      posterUrl: _activeCoverUrl,
      isSeries: _isSeries || _seasons.isNotEmpty || _totalEpisodesCount > 0,
      isShort: _isShortsMode || _currentMovie.isShortsContent,
      seasons: List<SeasonInfo>.of(_seasons),
      totalEpisodes: _totalEpisodesCount,
      dramaEpisodes: List<DramaEpisodeItem>.of(_dramaEpisodes),
      dubs: List<DubLanguage>.of(_dubs),
      selectedDubIndex: _selectedDubIndex,
      streams: List<MovieStream>.of(_streams),
      headers: Map<String, String>.of(_playbackHeaders),
    );
  }

  void _notifyLiveMetadata() {
    _liveMetaRevision.value++;
    _downloadSnapshotNotifier.value = _buildDownloadSnapshot();
  }

  void _syncMiniPlayerSuppression() {
    final shouldSuppress = _isFullscreen || _isShortsMode;
    if (shouldSuppress && !_miniPlayerSuppressed) {
      _miniPlayerSuppressed = true;
      MusicPlaybackController.instance.beginSuppressMiniPlayer();
    } else if (!shouldSuppress && _miniPlayerSuppressed) {
      _miniPlayerSuppressed = false;
      MusicPlaybackController.instance.endSuppressMiniPlayer();
    }
  }

  void _onHardwareVolumeChanged(double value) {
    if (!mounted) return;
    final clamped = value.clamp(0.0, 1.0);
    _volume = clamped;
    if (!_isShortsMode && _isFullscreen) {
      final pct = (clamped * 100).round().clamp(0, 100);
      _showGestureHud(
        icon: clamped <= 0.01
            ? Icons.volume_off_rounded
            : Icons.volume_up_rounded,
        label: 'Volume $pct%',
        progress: clamped,
        alignment: Alignment.centerRight,
      );
    }
  }

  Future<void> _syncDeviceLevels() async {
    final b = await DeviceControlsBridge.instance.getBrightness();
    final v = await DeviceControlsBridge.instance.getVolume();
    if (!mounted) return;
    if (b != null) _brightness = b.clamp(0.02, 1.0);
    if (v != null) _volume = v.clamp(0.0, 1.0);
  }

  void _setDeviceBrightness(double value) {
    _brightness = value.clamp(0.02, 1.0);
    unawaited(DeviceControlsBridge.instance.setBrightness(_brightness));
  }

  void _setDeviceVolume(double value) {
    _volume = value.clamp(0.0, 1.0);
    unawaited(DeviceControlsBridge.instance.setVolume(_volume));
  }

  void _showGestureHud({
    required IconData icon,
    required String label,
    double? progress,
    Alignment alignment = Alignment.center,
    Duration duration = const Duration(milliseconds: 950),
    bool autoHide = true,
  }) {
    _hudTimer?.cancel();
    setState(() {
      _hudIcon = icon;
      _hudLabel = label;
      _hudProgress = progress;
      _hudAlignment = alignment;
    });
    if (autoHide) {
      _hudTimer = Timer(duration, () {
        if (!mounted) return;
        setState(() {
          _hudIcon = null;
          _hudLabel = null;
          _hudProgress = null;
          _tapSeekSide = 0;
          _tapSeekSeconds = 0;
        });
      });
    }
  }

  void _clearGestureHud() {
    _hudTimer?.cancel();
    _tapSeekSide = 0;
    _tapSeekSeconds = 0;
    if (!mounted) return;
    setState(() {
      _hudIcon = null;
      _hudLabel = null;
      _hudProgress = null;
    });
  }

  void _applyProgressiveTapSeek(int side) {
    final step = side < 0 ? -10 : 10;
    if (_tapSeekSide != side) {
      _tapSeekSide = side;
      _tapSeekSeconds = step;
    } else {
      _tapSeekSeconds += step;
    }
    _seekRelative(step);
    final label = _tapSeekSeconds > 0
        ? '+${_tapSeekSeconds}s'
        : '${_tapSeekSeconds}s';
    _showGestureHud(
      icon: side > 0 ? Icons.fast_forward_rounded : Icons.fast_rewind_rounded,
      label: label,
      alignment: side > 0 ? Alignment.centerRight : Alignment.centerLeft,
      duration: const Duration(milliseconds: 950),
    );
  }

  void _handlePlayerTapUp(double width, Offset localPos) {
    final w = width > 0 ? width : 1.0;
    final normX = (localPos.dx / w).clamp(0.0, 1.0);
    final zoneSide = normX < 0.34 ? -1 : (normX > 0.66 ? 1 : 0);

    if (_isLocked) {
      _pendingSingleTapTimer?.cancel();
      _pendingTapSide = null;
      _tapSeekSide = 0;
      _tapSeekSeconds = 0;
      _toggleControls();
      return;
    }

    // Active YouTube-style multi-tap window on the same side adds +10s/-10s immediately.
    if (_tapSeekSide != 0 &&
        (_hudTimer?.isActive ?? false) &&
        zoneSide == _tapSeekSide &&
        zoneSide != 0) {
      _pendingSingleTapTimer?.cancel();
      _pendingTapSide = null;
      _applyProgressiveTapSeek(zoneSide);
      return;
    }

    // Second tap of a double-tap in the same zone.
    if ((_pendingSingleTapTimer?.isActive ?? false) &&
        _pendingTapSide == zoneSide) {
      _pendingSingleTapTimer?.cancel();
      _pendingTapSide = null;
      _handleZoneDoubleTap(w, localPos);
      return;
    }

    // First tap: wait briefly for potential double-tap, otherwise toggle controls.
    _pendingSingleTapTimer?.cancel();
    _pendingTapSide = zoneSide;
    _tapSeekSide = 0;
    _tapSeekSeconds = 0;
    _pendingSingleTapTimer = Timer(const Duration(milliseconds: 260), () {
      _pendingTapSide = null;
      if (mounted) {
        _toggleControls();
      }
    });
  }

  void _handleZoneDoubleTap(double width, Offset localPos) {
    final w = width > 0 ? width : 1.0;
    final normX = (localPos.dx / w).clamp(0.0, 1.0);
    if (normX < 0.34) {
      _tapSeekSide = 0;
      _tapSeekSeconds = 0;
      _applyProgressiveTapSeek(-1);
    } else if (normX > 0.66) {
      _tapSeekSide = 0;
      _tapSeekSeconds = 0;
      _applyProgressiveTapSeek(1);
    } else {
      _tapSeekSide = 0;
      _tapSeekSeconds = 0;
      _togglePlayPause();
      final playing = _controller?.value.isPlaying ?? false;
      _showGestureHud(
        icon: playing ? Icons.play_arrow_rounded : Icons.pause_rounded,
        label: playing ? 'Playing' : 'Paused',
        alignment: Alignment.center,
      );
    }
  }

  void _startFastSpeed() {
    if (_isLocked) return;
    _tapSeekSide = 0;
    _tapSeekSeconds = 0;
    setState(() => _isFastSpeed = true);
    final ctrl = _controller;
    if (ctrl != null && ctrl.value.isInitialized) {
      unawaited(ctrl.setPlaybackSpeed(2.0));
    }
    _showGestureHud(
      icon: Icons.fast_forward_rounded,
      label: '2x Speed',
      alignment: Alignment.topCenter,
      autoHide: false,
    );
  }

  void _stopFastSpeed() {
    if (!_isFastSpeed) return;
    setState(() => _isFastSpeed = false);
    final ctrl = _controller;
    if (ctrl != null && ctrl.value.isInitialized) {
      unawaited(ctrl.setPlaybackSpeed(1.0));
    }
    _clearGestureHud();
  }

  @override
  void dispose() {
    DeviceControlsBridge.instance.removeVolumeListener(_onHardwareVolumeChanged);
    if (_miniPlayerSuppressed) {
      _miniPlayerSuppressed = false;
      MusicPlaybackController.instance.endSuppressMiniPlayer();
    }
    _cancelPendingVideoInit();
    _hideControlsTimer?.cancel();
    _pendingSingleTapTimer?.cancel();
    _hudTimer?.cancel();
    _liveMetaRevision.dispose();
    _downloadSnapshotNotifier.dispose();
    _videoProgressNotifier.dispose();
    _reelPageController?.dispose();
    _restoreSystemUi();
    final c = _controller;
    _controller = null;
    if (c != null) {
      c.removeListener(_onVideoTick);
      unawaited(c.dispose());
    }
    super.dispose();
  }

  bool get _isNonShortsMovieBoxOrLookr =>
      !_isShortsMode && !_isDramaServer;

  bool get _isPortraitVideoDimensions {
    if (!_isNonShortsMovieBoxOrLookr) return false;
    final ctrl = _controller;
    if (ctrl == null || !ctrl.value.isInitialized) return false;
    final sz = ctrl.value.size;
    return sz.height > sz.width && sz.width > 0;
  }

  void _applyOrientationForCurrentMode() {
    if (_isShortsMode) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      SystemChrome.setSystemUIOverlayStyle(
        const SystemUiOverlayStyle(
          statusBarColor: Colors.transparent,
          systemNavigationBarColor: Colors.transparent,
          statusBarIconBrightness: Brightness.light,
          systemNavigationBarIconBrightness: Brightness.light,
        ),
      );
      SystemChrome.setPreferredOrientations(const [
        DeviceOrientation.portraitUp,
      ]);
    } else if (_isFullscreen) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      SystemChrome.setSystemUIOverlayStyle(
        const SystemUiOverlayStyle(
          statusBarColor: Colors.transparent,
          systemNavigationBarColor: Colors.transparent,
          statusBarIconBrightness: Brightness.light,
          systemNavigationBarIconBrightness: Brightness.light,
        ),
      );
      if (_isPortraitVideoDimensions) {
        SystemChrome.setPreferredOrientations(const [
          DeviceOrientation.portraitUp,
        ]);
      } else {
        SystemChrome.setPreferredOrientations(const [
          DeviceOrientation.landscapeLeft,
          DeviceOrientation.landscapeRight,
        ]);
      }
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
    _syncMiniPlayerSuppression();
    _applyOrientationForCurrentMode();
    _scheduleHideControls();
  }

  void _exitFullscreen() {
    _hideControlsTimer?.cancel();
    _stopFastSpeed();
    _clearGestureHud();
    if (widget.startFullscreen) {
      _restoreSystemUi();
      Navigator.of(context).pop();
      return;
    }
    setState(() {
      _isFullscreen = false;
      _isLocked = false;
      _showControls = true;
      _activePanel = _LandscapePanel.none;
    });
    _syncMiniPlayerSuppression();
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

  bool get _isKukuTv =>
      _currentMovie.isKukuTvServer || widget.server == AppServer.server7;

  bool get _isDramaServer => _isStoryTv || _isFreeReels || _isKukuTv;

  bool get _usePlaylistForReels =>
      !_isOfflineMode &&
      _isShortsMode &&
      _totalEpisodesCount <= 1 &&
      widget.playlist.length > 1;

  int get _reelItemCount {
    if (_isOfflineMode) {
      return widget.localFilePaths.isNotEmpty ? widget.localFilePaths.length : 1;
    }
    if (_usePlaylistForReels) return widget.playlist.length;
    final eps = _totalEpisodesCount;
    return eps > 1 ? eps : 1;
  }

  int get _currentReelIndex {
    if (_isOfflineMode) {
      return widget.localFilePaths.isEmpty
          ? 0
          : _offlineCurrentIndex.clamp(0, widget.localFilePaths.length - 1);
    }
    if (_usePlaylistForReels) {
      return _playlistIndex.clamp(0, widget.playlist.length - 1);
    }
    if (_isDramaServer) {
      if (_dramaEpisodes.isEmpty) return 0;
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx >= 0 ? idx : 0;
    }
    final eps = _currentEpisodeNumbers;
    if (eps.length <= 1) return 0;
    final idx = eps.indexOf(_selectedEpisode);
    return idx >= 0 ? idx : 0;
  }

  void _cancelPendingVideoInit() {
    _initTimeoutTimer?.cancel();
    _initTimeoutTimer = null;
    final completer = _activeInitCompleter;
    _activeInitCompleter = null;
    if (completer != null && !completer.isCompleted) {
      completer.complete();
    }
  }

  Future<void> _initializeControllerWithTimeout(
    ClayVideoController ctrl, {
    Duration timeout = const Duration(seconds: 25),
  }) {
    _cancelPendingVideoInit();
    final completer = Completer<void>();
    _activeInitCompleter = completer;
    _initTimeoutTimer = Timer(timeout, () {
      if (identical(_activeInitCompleter, completer)) {
        _initTimeoutTimer = null;
        _activeInitCompleter = null;
      }
      if (!completer.isCompleted) {
        completer.completeError(
          TimeoutException('Video initialization timed out', timeout),
        );
      }
    });
    ctrl.initialize().then(
      (_) {
        if (identical(_activeInitCompleter, completer)) {
          _initTimeoutTimer?.cancel();
          _initTimeoutTimer = null;
          _activeInitCompleter = null;
        }
        if (!completer.isCompleted) {
          completer.complete();
        }
      },
      onError: (Object error, StackTrace stackTrace) {
        if (identical(_activeInitCompleter, completer)) {
          _initTimeoutTimer?.cancel();
          _initTimeoutTimer = null;
          _activeInitCompleter = null;
        }
        if (!completer.isCompleted) {
          completer.completeError(error, stackTrace);
        }
      },
    );
    return completer.future;
  }

  void _stopCurrentVideoImmediately() {
    _cancelPendingVideoInit();
    final old = _controller;
    _controller = null;
    _activeStreamUrl = '';
    _lastTickIsPlaying = false;
    _lastTickIsBuffering = false;
    _videoProgressNotifier.value = (
      pos: Duration.zero,
      dur: Duration.zero,
      buffering: false,
    );
    if (old != null) {
      old.removeListener(_onVideoTick);
      unawaited(old.pause());
      unawaited(old.dispose());
    }
  }

  void _syncReelPageToSelection() {
    final pc = _reelPageController;
    if (!_isShortsMode || pc == null || !pc.hasClients) return;
    final maxPage = (_reelItemCount - 1).clamp(0, 10000);
    final target = _currentReelIndex.clamp(0, maxPage);
    if (pc.page?.round() != target) {
      _suppressReelPageChange = true;
      pc.jumpToPage(target);
      _suppressReelPageChange = false;
    }
  }

  Future<void> _onReelPageChanged(int index) async {
    if (!_isShortsMode || _suppressReelPageChange) return;
    final activeGen = ++_streamLoadGeneration;
    _stopCurrentVideoImmediately();
    if (_isOfflineMode) {
      if (index < 0 ||
          index >= widget.localFilePaths.length ||
          index == _offlineCurrentIndex) {
        return;
      }
      await _playOfflineAt(index, generation: activeGen);
      return;
    }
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
        _isLoadingStream = true;
        _streamError = null;
      });
      _notifyLiveMetadata();
      await _loadDetailAndInitialStream();
      return;
    }

    if (_isDramaServer) {
      if (index < 0 || index >= _dramaEpisodes.length) return;
      final epNum = _dramaEpisodes[index].index;
      await _loadDramaEpisodeStream(epNum, generation: activeGen);
      return;
    }

    final eps = _currentEpisodeNumbers;
    final targetEp =
        (index >= 0 && index < eps.length) ? eps[index] : (index + 1);
    setState(() {
      _selectedEpisode = targetEp;
      _isLoadingStream = true;
      _streamError = null;
    });
    await _loadVideoStreamsForCurrentSelection(generation: activeGen);
  }

  Map<String, String> get _playbackHeaders {
    if (_isLookr) return LookrApiService.videoHeaders;
    if (_isStoryTv) return StoryTvApiService.playbackHeaders;
    if (_isKukuTv) return KukuTvApiService.streamHeaders;
    if (!_isFreeReels) {
      return MovieBoxApiService.streamPlaybackHeaders;
    }
    return const {};
  }

  int _resolveLookrPreferredDubIndex(SubjectDetailResult detail) {
    if (detail.dubs.isEmpty) return -1;
    final byId = detail.dubs.indexWhere(
      (d) =>
          (d.subjectId.isNotEmpty && d.subjectId == _currentMovie.id) ||
          (d.detailPath.isNotEmpty &&
              _currentMovie.detailPath.isNotEmpty &&
              d.detailPath == _currentMovie.detailPath),
    );
    if (byId >= 0 && !detail.dubs[byId].isOriginalLabel) {
      return byId;
    }

    final hintLang =
        (_currentMovie.resolvedHintLanguage ?? '').trim().toLowerCase();
    if (hintLang.isNotEmpty) {
      final nonOrigByLang = detail.dubs.indexWhere(
        (d) =>
            !d.isOriginalLabel &&
            d.displayName.toLowerCase().contains(hintLang),
      );
      if (nonOrigByLang >= 0) return nonOrigByLang;
      final anyByLang = detail.dubs.indexWhere(
        (d) => d.displayName.toLowerCase().contains(hintLang),
      );
      if (anyByLang >= 0) return anyByLang;
    }

    if (byId >= 0) return byId;
    final orig = detail.dubs.indexWhere((d) => d.isOriginalLabel);
    return orig >= 0 ? orig : 0;
  }

  ({int season, int episode, String path}) _offlineTargetAt(int index) {
    final clamped = index.clamp(0, widget.localFilePaths.length - 1);
    if (clamped < widget.initialDownloadEpisodes.length) {
      final ep = widget.initialDownloadEpisodes[clamped];
      return (
        season: ep.seasonNumber,
        episode: ep.episodeNumber,
        path: widget.localFilePaths[clamped],
      );
    }
    return (
      season: 1,
      episode: clamped + 1,
      path: widget.localFilePaths[clamped],
    );
  }

  List<({int index, int season, int episode})> get _offlineEntries {
    return List.generate(widget.localFilePaths.length, (i) {
      final t = _offlineTargetAt(i);
      return (index: i, season: t.season, episode: t.episode);
    });
  }

  List<SeasonInfo> get _offlineSeasons {
    if (!_isOfflineMode || widget.localFilePaths.isEmpty) return const [];
    final countsBySeason = <int, int>{};
    for (final entry in _offlineEntries) {
      countsBySeason[entry.season] = (countsBySeason[entry.season] ?? 0) + 1;
    }
    final sortedSeasons = countsBySeason.keys.toList()..sort();
    return sortedSeasons
        .map((s) => SeasonInfo(seasonNumber: s, maxEp: countsBySeason[s] ?? 0))
        .toList();
  }

  List<({int index, int episode})> _offlineEpisodesForSeason(int season) {
    final list = _offlineEntries
        .where((e) => e.season == season)
        .map((e) => (index: e.index, episode: e.episode))
        .toList()
      ..sort((a, b) => a.episode.compareTo(b.episode));
    return list;
  }

  Future<void> _playOfflineAt(
    int index, {
    Duration seekTo = Duration.zero,
    int? generation,
    bool? forcePlatformView,
    bool preferSoftwareDecoder = false,
  }) async {
    final activeGen = generation ?? ++_streamLoadGeneration;
    _stopCurrentVideoImmediately();
    if (widget.localFilePaths.isEmpty) {
      if (mounted) {
        setState(() {
          _isLoadingStream = false;
          _streamError = 'Downloaded file not found on device';
        });
      }
      return;
    }
    final target = _offlineTargetAt(index);
    setState(() {
      _offlineCurrentIndex = index.clamp(0, widget.localFilePaths.length - 1);
      _selectedSeason = target.season;
      _selectedEpisode = target.episode;
      _offlineBrowseSeason = null;
      _isSeries = widget.localFilePaths.length > 1 || widget.movie.isSeries;
      _streams = [];
      _selectedStream = null;
      _isLoadingStream = true;
      _streamError = null;
      _didAutoAdvance = false;
    });
    _notifyLiveMetadata();

    final usePlatformView = forcePlatformView ?? (!_isShortsMode);
    ClayVideoController? pendingCtrl;
    try {
      final file = File(target.path);
      if (!file.existsSync()) {
        if (!mounted || activeGen != _streamLoadGeneration) return;
        setState(() {
          _isLoadingStream = false;
          _streamError = 'Downloaded file not found on device';
        });
        return;
      }
      final ctrl = ClayVideoController.file(
        file,
        usePlatformView: usePlatformView,
        preferSoftwareDecoder: preferSoftwareDecoder,
      );
      pendingCtrl = ctrl;
      await _initializeControllerWithTimeout(ctrl);
      if (!mounted || activeGen != _streamLoadGeneration) {
        await ctrl.dispose();
        return;
      }
      // Only retry with software decoding when video track is truly missing
      // or texture mode failed to decode a frame. On PlatformView (SurfaceView),
      // size is often 0x0 until the view mounts right after initialization.
      final needsFallbackCheck = !ctrl.value.hasVideoTrack ||
          (!usePlatformView && ctrl.value.size == Size.zero);
      if (needsFallbackCheck) {
        await Future<void>.delayed(const Duration(milliseconds: 220));
        if (!mounted || activeGen != _streamLoadGeneration) {
          await ctrl.dispose();
          return;
        }
        final stillMissing = !ctrl.value.hasVideoTrack ||
            (!usePlatformView && ctrl.value.size == Size.zero);
        if (stillMissing) {
          await ctrl.dispose();
          pendingCtrl = null;
          if (!preferSoftwareDecoder) {
            await _playOfflineAt(
              index,
              seekTo: seekTo,
              generation: activeGen,
              forcePlatformView: true,
              preferSoftwareDecoder: true,
            );
            return;
          }
        }
      }
      if (seekTo > Duration.zero && seekTo < ctrl.value.duration) {
        await ctrl.seekTo(seekTo);
      }
      await ctrl.setVolume(1.0);
      if (!mounted || activeGen != _streamLoadGeneration) {
        await ctrl.dispose();
        return;
      }
      _lastTickIsPlaying = true;
      _lastTickIsBuffering = false;
      _videoProgressNotifier.value = (
        pos: ctrl.value.position,
        dur: ctrl.value.duration,
        buffering: ctrl.value.isBuffering,
      );
      ctrl.addListener(_onVideoTick);
      await ctrl.play();
      if (!mounted || activeGen != _streamLoadGeneration) {
        ctrl.removeListener(_onVideoTick);
        await ctrl.dispose();
        return;
      }
      pendingCtrl = null;
      setState(() {
        _controller = ctrl;
        _isLoadingStream = false;
      });
      if (_isFullscreen) {
        _applyOrientationForCurrentMode();
      }
      _scheduleHideControls();
    } on MissingPluginException {
      unawaited(pendingCtrl?.dispose());
      if (!mounted || activeGen != _streamLoadGeneration) return;
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Unable to play downloaded video file.';
      });
    } catch (_) {
      unawaited(pendingCtrl?.dispose());
      if (!mounted || activeGen != _streamLoadGeneration) return;
      if (!preferSoftwareDecoder) {
        await _playOfflineAt(
          index,
          seekTo: seekTo,
          generation: activeGen,
          forcePlatformView: true,
          preferSoftwareDecoder: true,
        );
        return;
      }
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Unable to play downloaded video file.';
      });
    }
  }

  Future<void> _loadDetailAndInitialStream() async {
    final gen = ++_streamLoadGeneration;
    _stopCurrentVideoImmediately();
    setState(() {
      _isLoadingStream = true;
      _streamError = null;
    });

    if (_isOfflineMode) {
      await _playOfflineAt(_offlineCurrentIndex, generation: gen);
      return;
    }

    if (_isStoryTv) {
      await _loadStoryTvDetailAndPlay(gen: gen);
      return;
    }
    if (_isFreeReels) {
      await _loadFreeReelsDetailAndPlay(gen: gen);
      return;
    }
    if (_isKukuTv) {
      await _loadKukuTvDetailAndPlay(gen: gen);
      return;
    }

    final initialIsSeries = _isSeries || _isShortsMode;
    final initialSe = initialIsSeries ? _selectedSeason : 0;
    final initialEp = initialIsSeries ? _selectedEpisode : 0;

    final detailFuture = _isLookr
        ? LookrApiService.fetchSubjectDetail(
            detailPath: _activeDetailPath,
            subjectId: _activeSubjectId,
          )
        : MovieBoxApiService.fetchSubjectDetail(
            detailPath: _activeDetailPath,
            fallbackSubjectId: _activeSubjectId,
          );

    final streamsFuture = _isLookr
        ? LookrApiService.fetchStreams(
            subjectId: _activeSubjectId,
            detailPath: _activeDetailPath,
            se: initialSe,
            ep: initialEp,
          )
        : MovieBoxApiService.fetchPlayStreams(
            subjectId: _activeSubjectId,
            detailPath: _activeDetailPath,
            isShort: initialIsSeries,
            season: initialSe,
            episode: initialEp,
          ).then((r) => r.streams);

    final results = await Future.wait<dynamic>([detailFuture, streamsFuture]);
    if (!mounted || gen != _streamLoadGeneration) return;

    final detail = results[0] as SubjectDetailResult?;
    var prefetchedStreams = results[1] as List<MovieStream>;

    var needReloadStreams = false;
    if (detail != null) {
      final initialSid = _activeSubjectId;
      final initialPath = _activeDetailPath;
      _applySubjectDetail(
        detail,
        resetSeasonSelection:
            widget.initialEpisode == 1 && widget.initialSeason == 1,
      );
      if (_isLookr && detail.dubs.isNotEmpty) {
        final activeDub = detail.dubs[_selectedDubIndex];
        final dubSid = activeDub.subjectId.isNotEmpty
            ? activeDub.subjectId
            : _activeSubjectId;
        final dubPath = activeDub.detailPath.isNotEmpty
            ? activeDub.detailPath
            : _activeDetailPath;
        if (dubSid != initialSid ||
            (dubPath.isNotEmpty && dubPath != initialPath)) {
          final preserveIdx = _selectedDubIndex;
          _activeSubjectId = dubSid;
          _activeDetailPath = dubPath;
          final dubDetail = await LookrApiService.fetchSubjectDetail(
            detailPath: _activeDetailPath,
            subjectId: _activeSubjectId,
          );
          if (!mounted || gen != _streamLoadGeneration) return;
          if (dubDetail != null) {
            _applySubjectDetail(
              dubDetail,
              preserveSelectedDubIndex: preserveIdx,
            );
          }
          needReloadStreams = true;
        }
      }
      final postIsSeries = _isSeries || _isShortsMode;
      if (postIsSeries != initialIsSeries ||
          (postIsSeries &&
              (_selectedSeason != initialSe || _selectedEpisode != initialEp))) {
        needReloadStreams = true;
      }
      _recordWatchHistory();
      _notifyLiveMetadata();
      if (mounted) setState(() {});
    }

    if (!needReloadStreams && prefetchedStreams.isNotEmpty) {
      await _applyStreamsAndPlay(prefetchedStreams, generation: gen);
      _prefetchNextEpisodeIfShorts();
    } else {
      await _loadVideoStreamsForCurrentSelection(generation: gen);
    }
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
    if (detail.subjectType == 7 && !_isShortsMode && !_isOfflineMode) {
      _isShortsMode = true;
      _isFullscreen = false;
      _aspectMode = VideoAspectMode.fit;
      _reelPageController ??= PageController(initialPage: 0);
      _syncMiniPlayerSuppression();
      _applyOrientationForCurrentMode();
    }
    _seasons = detail.seasons;
    if (detail.dubs.isNotEmpty) {
      _dubs = detail.dubs;
      var origIdx = -1;
      if (_isLookr && preserveSelectedDubIndex == null) {
        origIdx = _resolveLookrPreferredDubIndex(detail);
      } else {
        origIdx = _dubs.indexWhere(
          (d) =>
              (d.subjectId.isNotEmpty && d.subjectId == _activeSubjectId) ||
              (d.detailPath.isNotEmpty && d.detailPath == _activeDetailPath),
        );
      }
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
        final firstSeason = _seasons.first;
        _selectedSeason = firstSeason.seasonNumber;
        final firstEps = firstSeason.resolvedEpisodeNumbers;
        _selectedEpisode = firstEps.isNotEmpty ? firstEps.first : 1;
      } else {
        final activeEps = _seasons
            .firstWhere((s) => s.seasonNumber == _selectedSeason)
            .resolvedEpisodeNumbers;
        if (activeEps.isNotEmpty && !activeEps.contains(_selectedEpisode)) {
          _selectedEpisode = activeEps.first;
        }
      }
    }
  }

  Future<void> _loadStoryTvDetailAndPlay({int? generation, int? gen}) async {
    final activeGen = gen ?? generation ?? ++_streamLoadGeneration;
    final showId = _activeSubjectId.isNotEmpty
        ? _activeSubjectId
        : _activeDetailPath;
    final listFuture = StoryTvApiService.fetchEpisodeList(showId);
    // Always fetch a brand new StoryTV episode URL live per play (never reuse cached/directUrl)
    final epFuture = StoryTvApiService.fetchEpisodeStream(
      showId,
      _selectedEpisode,
      forceRefresh: true,
    );

    final results = await Future.wait<dynamic>([listFuture, epFuture]);
    if (!mounted || activeGen != _streamLoadGeneration) return;

    final (epCount, list) = results[0] as (int, List<DramaEpisodeItem>);
    final freshEpUrl = results[1] as String?;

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
      if (!_dramaEpisodes.any((e) => e.index == _selectedEpisode)) {
        _selectedEpisode = episodes.first.index;
      }
    });
    _notifyLiveMetadata();
    _syncReelPageToSelection();

    await _loadDramaEpisodeStream(
      _selectedEpisode,
      generation: activeGen,
      prefetchedUrl: freshEpUrl,
    );
  }

  Future<void> _loadFreeReelsDetailAndPlay({int? generation, int? gen}) async {
    final activeGen = gen ?? generation ?? ++_streamLoadGeneration;
    final seriesId =
        _activeSubjectId.isNotEmpty ? _activeSubjectId : _activeDetailPath;
    final list = await FreeReelsApiService.fetchEpisodes(seriesId);
    if (!mounted || activeGen != _streamLoadGeneration) return;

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
      _notifyLiveMetadata();
      _syncReelPageToSelection();
      await _applyStreamsAndPlay(fallbackEp.qualities, generation: activeGen);
      return;
    }

    final targetEp = list.any((e) => e.index == _selectedEpisode)
        ? _selectedEpisode
        : (list.isNotEmpty ? list.first.index : 1);

    setState(() {
      _isSeries = true;
      _dramaEpisodes = list;
      _selectedEpisode = targetEp;
    });
    _notifyLiveMetadata();
    _syncReelPageToSelection();

    if (list.isNotEmpty) {
      final prefetched = list.where((e) => e.index == targetEp).firstOrNull;
      await _loadDramaEpisodeStream(
        targetEp,
        generation: activeGen,
        prefetchedFreeReelsEp: prefetched,
      );
    } else {
      setState(() {
        _isLoadingStream = false;
        _streamError = 'No episodes available for this drama';
      });
    }
  }

  Future<void> _loadKukuTvDetailAndPlay({int? generation, int? gen}) async {
    final activeGen = gen ?? generation ?? ++_streamLoadGeneration;
    final slug =
        _activeDetailPath.isNotEmpty ? _activeDetailPath : _activeSubjectId;
    final epsFuture = KukuTvApiService.fetchEpisodes(slug, maxInitialPages: 3);
    final detailFuture = KukuTvApiService.fetchShowDetail(slug);

    final epsRes = await epsFuture;
    if (!mounted || activeGen != _streamLoadGeneration) return;

    final byIdx = <int, DramaEpisodeItem>{};
    for (final ep in epsRes.episodes) {
      byIdx[ep.index] = ep;
    }
    var effectiveTotal = epsRes.totalEpisodes > epsRes.episodes.length
        ? epsRes.totalEpisodes
        : (_currentMovie.totalEpisodes > epsRes.episodes.length
            ? _currentMovie.totalEpisodes
            : epsRes.episodes.length);
    final fullList = <DramaEpisodeItem>[];
    if (effectiveTotal > 0) {
      for (var i = 1; i <= effectiveTotal; i++) {
        fullList.add(
          byIdx[i] ?? DramaEpisodeItem(index: i, title: 'Episode $i'),
        );
      }
    } else {
      fullList.addAll(epsRes.episodes);
    }

    final targetEp = fullList.any((e) => e.index == _selectedEpisode)
        ? _selectedEpisode
        : (fullList.isNotEmpty ? fullList.first.index : 1);

    setState(() {
      _isSeries = true;
      _dramaEpisodes = fullList;
      _selectedEpisode = targetEp;
    });
    _notifyLiveMetadata();
    _syncReelPageToSelection();

    unawaited(
      detailFuture.then((detail) {
        if (!mounted || activeGen != _streamLoadGeneration || detail == null) {
          return;
        }
        setState(() {
          if (detail.title.isNotEmpty) _activeTitle = detail.title;
          if (detail.description.isNotEmpty) {
            _activeDescription = detail.description;
          }
          if (detail.coverUrl.isNotEmpty) _activeCoverUrl = detail.coverUrl;
          if (detail.backdropUrl.isNotEmpty) {
            _activeBackdrop = detail.backdropUrl;
          }
          if (detail.genre.isNotEmpty) _activeGenre = detail.genre;
          if (detail.country.isNotEmpty) _activeCountry = detail.country;
          if (detail.totalEpisodes > _dramaEpisodes.length) {
            final map = {for (final e in _dramaEpisodes) e.index: e};
            _dramaEpisodes = [
              for (var i = 1; i <= detail.totalEpisodes; i++)
                map[i] ?? DramaEpisodeItem(index: i, title: 'Episode $i'),
            ];
          }
        });
        _notifyLiveMetadata();
      }),
    );

    if (fullList.isNotEmpty) {
      final prefetched =
          fullList.where((e) => e.index == targetEp && e.url.isNotEmpty).firstOrNull;
      await _loadDramaEpisodeStream(
        targetEp,
        generation: activeGen,
        prefetchedUrl: prefetched?.url,
      );
    } else {
      setState(() {
        _isLoadingStream = false;
        _streamError = 'No episodes available for this drama';
      });
    }
  }

  Future<void> _loadDramaEpisodeStream(
    int epIndex, {
    int? generation,
    String? prefetchedUrl,
    DramaEpisodeItem? prefetchedFreeReelsEp,
  }) async {
    final activeGen = generation ?? ++_streamLoadGeneration;
    _stopCurrentVideoImmediately();
    setState(() {
      _selectedEpisode = epIndex;
      _didAutoAdvance = false;
      _isLoadingStream = true;
      _streamError = null;
      _streams = [];
      _selectedStream = null;
    });
    _notifyLiveMetadata();
    _syncReelPageToSelection();

    if (_isFreeReels) {
      final seriesId =
          _activeSubjectId.isNotEmpty ? _activeSubjectId : _activeDetailPath;
      // Fetch fresh live FreeReels episode URL on every play / episode switch
      final freshEp = prefetchedFreeReelsEp ??
          await FreeReelsApiService.fetchFreshEpisode(seriesId, epIndex);
      if (!mounted || activeGen != _streamLoadGeneration) return;
      final cachedEp = _dramaEpisodes.where((e) => e.index == epIndex).firstOrNull;
      final targetEp = freshEp ?? cachedEp;
      if (targetEp == null) {
        setState(() {
          _isLoadingStream = false;
          _streamError = 'Episode stream unavailable';
        });
        return;
      }
      if (freshEp != null) {
        final idx = _dramaEpisodes.indexWhere((e) => e.index == freshEp.index);
        if (idx >= 0) {
          _dramaEpisodes[idx] = freshEp;
        }
      }
      final candidates = await FreeReelsApiService.expandEpisodeQualities(targetEp);
      if (!mounted || activeGen != _streamLoadGeneration) return;
      await _applyStreamsAndPlay(candidates, generation: activeGen);
      return;
    }

    if (_isKukuTv) {
      final slug =
          _activeDetailPath.isNotEmpty ? _activeDetailPath : _activeSubjectId;
      final cachedEp =
          _dramaEpisodes.where((e) => e.index == epIndex).firstOrNull;
      final String? url = (prefetchedUrl != null && prefetchedUrl.isNotEmpty)
          ? prefetchedUrl
          : ((cachedEp != null && cachedEp.url.isNotEmpty)
              ? cachedEp.url
              : await KukuTvApiService.fetchEpisodeStream(slug, epIndex));
      if (!mounted || activeGen != _streamLoadGeneration) return;
      if (url == null || url.isEmpty) {
        setState(() {
          _isLoadingStream = false;
          _streamError = 'Could not resolve episode stream URL';
        });
        return;
      }
      var qualities = await KukuTvApiService.fetchHlsStreamQualities(url);
      if (!mounted || activeGen != _streamLoadGeneration) return;
      if (qualities.isEmpty) {
        qualities = [
          MovieStream(
            id: 'kukutv_$epIndex',
            resolution: '720',
            format: url.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
            url: url,
            downloadUrl: url,
          ),
        ];
      }
      await _applyStreamsAndPlay(qualities, generation: activeGen);
      _prefetchNextEpisodeIfShorts();
      return;
    }

    final showId = _activeSubjectId.isNotEmpty
        ? _activeSubjectId
        : _activeDetailPath;
    // StoryTV always fetches a brand new URL live for each episode play
    final String? url = (prefetchedUrl != null && prefetchedUrl.isNotEmpty)
        ? prefetchedUrl
        : await StoryTvApiService.fetchEpisodeStream(
            showId,
            epIndex,
            forceRefresh: true,
          );
    if (!mounted || activeGen != _streamLoadGeneration) return;
    if (url == null || url.isEmpty) {
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Could not resolve episode stream URL';
      });
      return;
    }

    var qualities = await StoryTvApiService.fetchHlsStreamQualities(url);
    if (!mounted || activeGen != _streamLoadGeneration) return;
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
    await _applyStreamsAndPlay(qualities, generation: activeGen);
  }

  Future<void> _loadVideoStreamsForCurrentSelection({
    Duration seekTo = Duration.zero,
    int? generation,
  }) async {
    final activeGen = generation ?? ++_streamLoadGeneration;
    _stopCurrentVideoImmediately();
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

    if (!mounted || activeGen != _streamLoadGeneration) return;
    await _applyStreamsAndPlay(
      fetched,
      seekTo: seekTo,
      generation: activeGen,
    );
    _prefetchNextEpisodeIfShorts();
  }

  void _prefetchNextEpisodeIfShorts() {
    if (!_isShortsMode || _usePlaylistForReels) return;
    final nextEp = _selectedEpisode + 1;
    final total = _totalEpisodesCount;
    if (total > 0 && nextEp > total) return;
    if (_isLookr) {
      LookrApiService.prefetchStreams(
        subjectId: _activeSubjectId,
        detailPath: _activeDetailPath,
        se: _selectedSeason,
        ep: nextEp,
      );
    } else if (_isKukuTv) {
      final slug =
          _activeDetailPath.isNotEmpty ? _activeDetailPath : _activeSubjectId;
      unawaited(
        KukuTvApiService.prefetchEpisodePage(slug, episodeIndex: nextEp),
      );
    } else if (!_isStoryTv && !_isFreeReels) {
      MovieBoxApiService.prefetchPlayStreams(
        subjectId: _activeSubjectId,
        detailPath: _activeDetailPath,
        isShort: true,
        season: _selectedSeason,
        episode: nextEp,
      );
    }
  }

  Future<void> _applyStreamsAndPlay(
    List<MovieStream> candidates, {
    Duration seekTo = Duration.zero,
    int? generation,
  }) async {
    final activeGen = generation ?? _streamLoadGeneration;
    if (!mounted || activeGen != _streamLoadGeneration) return;

    final cappedCandidates =
        candidates.where((s) => s.numericResolution <= 1080).toList();
    if (cappedCandidates.isEmpty) {
      setState(() {
        _streams = [];
        _selectedStream = null;
        _isLoadingStream = false;
        _streamError = 'No playable stream found for this title';
      });
      return;
    }

    final sorted = cappedCandidates
      ..sort((a, b) {
        final resCmp = b.numericResolution.compareTo(a.numericResolution);
        if (resCmp != 0) return resCmp;
        final aDash = a.format.toUpperCase() == 'DASH' ? 1 : 0;
        final bDash = b.format.toUpperCase() == 'DASH' ? 1 : 0;
        if (aDash != bDash) return aDash.compareTo(bDash);
        final aMp4 = a.format.toUpperCase() == 'MP4' ? 0 : 1;
        final bMp4 = b.format.toUpperCase() == 'MP4' ? 0 : 1;
        if (aMp4 != bMp4) return aMp4.compareTo(bMp4);
        int codecRank(String c) {
          final lower = c.toLowerCase();
          if (lower.contains('avc') || lower.contains('264')) return 0;
          if (lower.contains('hevc') || lower.contains('265') || lower.contains('hvc')) return 2;
          if (lower.contains('vp9') || lower.contains('av1') || lower.contains('av01')) return 3;
          return 1;
        }
        return codecRank(a.codecName).compareTo(codecRank(b.codecName));
      });

    MovieStream chosen =
        sorted.where((s) => s.format.toUpperCase() != 'DASH').firstOrNull ??
            sorted.first;
    if (_selectedStream != null) {
      final prevRes = _selectedStream!.numericResolution;
      final sameRes = sorted
          .where((s) => prevRes > 0
              ? s.numericResolution == prevRes
              : s.resolution == _selectedStream!.resolution)
          .firstOrNull;
      if (sameRes != null) chosen = sameRes;
    }

    final fallbackQueue = <MovieStream>[
      chosen,
      ...sorted.where((s) => s.url != chosen.url && s.format.toUpperCase() != 'DASH'),
      ...sorted.where((s) => s.url != chosen.url && s.format.toUpperCase() == 'DASH'),
    ];

    setState(() {
      _streams = sorted;
      _selectedStream = chosen;
    });
    _notifyLiveMetadata();

    await _startStreamUrl(
      chosen.url,
      formatHint: chosen.format,
      resolutionHint: chosen.numericResolution,
      seekTo: seekTo,
      fallbackQueue: fallbackQueue,
      generation: activeGen,
    );
  }

  Future<void> _startStreamUrl(
    String url, {
    String formatHint = '',
    int resolutionHint = 0,
    Duration seekTo = Duration.zero,
    List<MovieStream> fallbackQueue = const [],
    int? generation,
    bool? forcePlatformView,
    bool preferSoftwareDecoder = false,
    int? forceAdaptiveCapHeight,
  }) async {
    final activeGen = generation ?? _streamLoadGeneration;
    _stopCurrentVideoImmediately();

    MovieStream? matchedStream;
    for (final s in fallbackQueue) {
      if (s.url == url) {
        matchedStream = s;
        break;
      }
    }
    if (matchedStream == null) {
      for (final s in _streams) {
        if (s.url == url) {
          matchedStream = s;
          break;
        }
      }
    }

    final effectiveFormat = formatHint.isNotEmpty
        ? formatHint
        : (matchedStream?.format ?? '');
    final effectiveRes = resolutionHint > 0
        ? resolutionHint
        : (matchedStream?.numericResolution ?? 0);
    // Use zero-copy SurfaceProducer (Texture) with capped buffer size for ALL
    // resolutions including >1080p to avoid Android Hybrid Composition
    // (initExpensiveAndroidView) UI/raster thread-sync lag.
    final usePlatformView = forcePlatformView ?? false;

    _activeStreamUrl = url;
    _activeStreamFormat = effectiveFormat;
    _activeStreamResolution = effectiveRes;
    _activeFallbackQueue = fallbackQueue;
    _lastSyncedTrackKey = '';
    _handledHardwareLag = false;

    setState(() {
      _isLoadingStream = true;
      _streamError = null;
      _didAutoAdvance = false;
    });

    final isAdaptive = effectiveFormat.toUpperCase() == 'DASH' ||
        effectiveFormat.toUpperCase() == 'HLS' ||
        url.toLowerCase().contains('.mpd') ||
        url.toLowerCase().contains('.m3u8');
    final rawCapHeight = forceAdaptiveCapHeight ??
        (isAdaptive && effectiveRes > 0 ? effectiveRes : 0);
    final preferredMaxHeight = isAdaptive
        ? ((rawCapHeight > 0 && rawCapHeight <= 1080) ? rawCapHeight : 1080)
        : rawCapHeight;

    ClayVideoController? pendingCtrl;
    try {
      final ctrl = ClayVideoController.networkUrl(
        Uri.parse(url),
        httpHeaders: MovieBoxApiService.sanitizePlaybackHeaders(
          url,
          _playbackHeaders,
          streamHeaders: matchedStream?.headers ?? const {},
        ),
        formatHint: effectiveFormat,
        usePlatformView: usePlatformView,
        preferSoftwareDecoder: preferSoftwareDecoder,
        preferredMaxHeight: preferredMaxHeight,
      );
      pendingCtrl = ctrl;
      await _initializeControllerWithTimeout(ctrl);
      if (!mounted || activeGen != _streamLoadGeneration) {
        await ctrl.dispose();
        return;
      }

      // Guard against genuinely audio-only / failed-decode streams WITHOUT
      // falsely switching >1080p hardware PlatformView playback to slow CPU
      // software decoding (SurfaceView isn't mounted yet until setState below).
      final needsPreMountCheck = !ctrl.value.hasVideoTrack ||
          (!usePlatformView &&
              (!ctrl.value.hasSelectedVideoTrack ||
                  ctrl.value.size == Size.zero));
      if (needsPreMountCheck) {
        await Future<void>.delayed(const Duration(milliseconds: 220));
        if (!mounted || activeGen != _streamLoadGeneration) {
          await ctrl.dispose();
          return;
        }
        final stillFailed = !ctrl.value.hasVideoTrack ||
            (!usePlatformView &&
                (!ctrl.value.hasSelectedVideoTrack ||
                    ctrl.value.size == Size.zero));
        if (stillFailed) {
          await ctrl.dispose();
          pendingCtrl = null;
          if (await _recoverOrAdvanceStream(
            url: url,
            formatHint: effectiveFormat,
            resolutionHint: effectiveRes,
            seekTo: seekTo,
            fallbackQueue: fallbackQueue,
            generation: activeGen,
            usedPlatformView: usePlatformView,
            usedSoftwareDecoder: preferSoftwareDecoder,
            isDecoderError: true,
          )) {
            return;
          }
          setState(() {
            _isLoadingStream = false;
            _streamError = 'Unable to play this video source. Tap retry.';
          });
          return;
        }
      }

      if (seekTo > Duration.zero && seekTo < ctrl.value.duration) {
        await ctrl.seekTo(seekTo);
      }
      await ctrl.setVolume(1.0);
      if (!mounted || activeGen != _streamLoadGeneration) {
        await ctrl.dispose();
        return;
      }
      _lastTickIsPlaying = true;
      _lastTickIsBuffering = false;
      _videoProgressNotifier.value = (
        pos: ctrl.value.position,
        dur: ctrl.value.duration,
        buffering: ctrl.value.isBuffering,
      );
      ctrl.addListener(_onVideoTick);
      await ctrl.play();
      if (!mounted || activeGen != _streamLoadGeneration) {
        ctrl.removeListener(_onVideoTick);
        await ctrl.dispose();
        return;
      }
      pendingCtrl = null;
      setState(() {
        _controller = ctrl;
        _isLoadingStream = false;
      });
      if (_isFullscreen) {
        _applyOrientationForCurrentMode();
      }
      _scheduleHideControls();
    } on MissingPluginException {
      unawaited(pendingCtrl?.dispose());
      if (!mounted || activeGen != _streamLoadGeneration) return;
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Unable to play this video source. Tap retry.';
      });
    } catch (err) {
      unawaited(pendingCtrl?.dispose());
      if (!mounted || activeGen != _streamLoadGeneration) return;
      final isDecoderErr = err is ClayPlaybackException && err.isDecoderError;
      if (await _recoverOrAdvanceStream(
        url: url,
        formatHint: effectiveFormat,
        resolutionHint: effectiveRes,
        seekTo: seekTo,
        fallbackQueue: fallbackQueue,
        generation: activeGen,
        usedPlatformView: usePlatformView,
        usedSoftwareDecoder: preferSoftwareDecoder,
        isDecoderError: isDecoderErr,
      )) {
        return;
      }
      setState(() {
        _isLoadingStream = false;
        _streamError = 'Unable to play this video source. Tap retry.';
      });
    }
  }

  Future<bool> _recoverOrAdvanceStream({
    required String url,
    required String formatHint,
    required int resolutionHint,
    required Duration seekTo,
    required List<MovieStream> fallbackQueue,
    required int generation,
    required bool usedPlatformView,
    required bool usedSoftwareDecoder,
    bool isDecoderError = false,
  }) async {
    if (!mounted || generation != _streamLoadGeneration) return false;
    final remaining = fallbackQueue.where((s) => s.url != url).toList();
    // For >1080p streams that hit a real hardware codec failure, prefer switching
    // to another hardware-playable stream first (smooth playback) instead of
    // forcing CPU software decoding that lags badly at 2K/4K/8K.
    if (isDecoderError && resolutionHint > 1080 && remaining.isNotEmpty) {
      final next = remaining.first;
      setState(() => _selectedStream = next);
      await _startStreamUrl(
        next.url,
        formatHint: next.format,
        resolutionHint: next.numericResolution,
        seekTo: seekTo,
        fallbackQueue: remaining,
        generation: generation,
      );
      return true;
    }
    if (isDecoderError && !usedSoftwareDecoder) {
      await _startStreamUrl(
        url,
        formatHint: formatHint,
        resolutionHint: resolutionHint,
        seekTo: seekTo,
        fallbackQueue: fallbackQueue,
        generation: generation,
        forcePlatformView: true,
        preferSoftwareDecoder: true,
      );
      return true;
    }
    if (usedPlatformView && isDecoderError) {
      await _startStreamUrl(
        url,
        formatHint: formatHint,
        resolutionHint: resolutionHint,
        seekTo: seekTo,
        fallbackQueue: fallbackQueue,
        generation: generation,
        forcePlatformView: false,
        preferSoftwareDecoder: usedSoftwareDecoder,
      );
      return true;
    }
    if (remaining.isNotEmpty) {
      final next = remaining.first;
      setState(() => _selectedStream = next);
      await _startStreamUrl(
        next.url,
        formatHint: next.format,
        resolutionHint: next.numericResolution,
        seekTo: seekTo,
        fallbackQueue: remaining,
        generation: generation,
      );
      return true;
    }
    return false;
  }

  void _syncAdaptiveManifestQualities(List<int> heights) {
    if (heights.isEmpty || _activeStreamUrl.isEmpty || _isOfflineMode) return;
    final lowerFmt = _activeStreamFormat.toUpperCase();
    final lowerUrl = _activeStreamUrl.toLowerCase();
    final isAdaptive = lowerFmt == 'DASH' ||
        lowerFmt == 'HLS' ||
        lowerUrl.contains('.mpd') ||
        lowerUrl.contains('.m3u8');
    if (!isAdaptive) return;

    final trackKey = '$_activeStreamUrl|${heights.join(',')}';
    if (trackKey == _lastSyncedTrackKey) return;
    _lastSyncedTrackKey = trackKey;

    final baseStream = _streams
        .where((s) => s.url == _activeStreamUrl)
        .firstOrNull;
    final baseHeaders = baseStream?.headers ?? const <String, String>{};
    final baseFmt = lowerFmt.isNotEmpty
        ? lowerFmt
        : (lowerUrl.contains('.m3u8') ? 'HLS' : 'DASH');

    // Keep exact non-adaptive streams (e.g. direct MP4s from API) plus every
    // real resolution advertised by the active adaptive API manifest.
    final otherStreams = _streams.where((s) => s.url != _activeStreamUrl).toList();
    final manifestStreams = heights
        .where((h) => h >= 144 && h <= 1080)
        .map(
          (h) => MovieStream(
            id: 'manifest_${h}p',
            resolution: '$h',
            format: baseFmt,
            url: _activeStreamUrl,
            headers: baseHeaders,
          ),
        )
        .toList();

    final merged = MovieStream.normalizeTopQualities([
      ...otherStreams,
      ...manifestStreams,
    ]);
    if (merged.isEmpty) return;

    final selectedRes = _selectedStream?.numericResolution ?? _activeStreamResolution;
    final nextSelected = (selectedRes > 0
            ? merged.where((s) => s.numericResolution == selectedRes).firstOrNull
            : null) ??
        merged.where((s) => s.url == _activeStreamUrl).firstOrNull ??
        merged.first;

    setState(() {
      _streams = merged;
      _selectedStream = nextSelected;
    });
    _notifyLiveMetadata();
  }

  void _onVideoTick() {
    if (!mounted) return;
    final ctrl = _controller;
    if (ctrl == null) return;
    final v = ctrl.value;

    if (v.hasError && _activeStreamUrl.isNotEmpty) {
      final pos = v.position;
      final usedPlatformView = ctrl.usePlatformView;
      final usedSoftware = ctrl.preferSoftwareDecoder;
      final activeUrl = _activeStreamUrl;
      final activeFormat = _activeStreamFormat;
      final activeRes = _activeStreamResolution;
      final queue = _activeFallbackQueue;
      final nextGen = ++_streamLoadGeneration;
      final isDecoderErr = v.isDecoderError;
      _stopCurrentVideoImmediately();
      unawaited(
        _recoverOrAdvanceStream(
          url: activeUrl,
          formatHint: activeFormat,
          resolutionHint: activeRes,
          seekTo: pos,
          fallbackQueue: queue,
          generation: nextGen,
          usedPlatformView: usedPlatformView,
          usedSoftwareDecoder: usedSoftware,
          isDecoderError: isDecoderErr,
        ).then((recovered) {
          if (!recovered && mounted && nextGen == _streamLoadGeneration) {
            setState(() {
              _isLoadingStream = false;
              _streamError = 'Unable to play this video source. Tap retry.';
            });
          }
        }),
      );
      return;
    }

    // If native ExoPlayer reports software decoding, slow decoder offset, or dropped frames on
    // a >1080p stream, automatically switch to a smooth alternate stream or cap adaptive streams at 1080p.
    if (v.hardwareLagReason != null &&
        !_handledHardwareLag &&
        _activeStreamResolution > 1080 &&
        _activeStreamUrl.isNotEmpty) {
      _handledHardwareLag = true;
      final remaining = _activeFallbackQueue
          .where((s) => s.url.isNotEmpty && s.url != _activeStreamUrl)
          .toList();
      final activeUpperFmt = _activeStreamFormat.toUpperCase();
      final activeLowerUrl = _activeStreamUrl.toLowerCase();
      final activeIsAdaptive = activeUpperFmt == 'DASH' ||
          activeUpperFmt == 'HLS' ||
          activeLowerUrl.contains('.mpd') ||
          activeLowerUrl.contains('.m3u8');

      if (remaining.isEmpty) {
        if (activeIsAdaptive) {
          final pos = v.position;
          final activeUrl = _activeStreamUrl;
          final activeFormat = _activeStreamFormat;
          final nextGen = ++_streamLoadGeneration;
          final capMatch = _streams
              .where((s) => s.numericResolution > 0 && s.numericResolution <= 1080)
              .firstOrNull;
          _stopCurrentVideoImmediately();
          if (mounted) {
            if (capMatch != null) {
              setState(() => _selectedStream = capMatch);
            }
            ScaffoldMessenger.maybeOf(context)?.showSnackBar(
              const SnackBar(
                content: Text('Switched to smooth 1080p playback'),
                duration: Duration(seconds: 2),
                behavior: SnackBarBehavior.floating,
              ),
            );
          }
          unawaited(
            _startStreamUrl(
              activeUrl,
              formatHint: activeFormat,
              resolutionHint: 1080,
              seekTo: pos,
              fallbackQueue: _activeFallbackQueue,
              generation: nextGen,
              forceAdaptiveCapHeight: 1080,
            ),
          );
          return;
        }
      } else {
        final pos = v.position;
        final nextGen = ++_streamLoadGeneration;
        // Only retry same resolution if explicitly H.264/AVC; otherwise jump to smooth <=1080p
        // or cap adaptive DASH/HLS playback at 1080p so it can never bounce back to lagging 4K.
        final sameResAvcAlt = remaining.where((s) {
          if (s.numericResolution != _activeStreamResolution) return false;
          final c = s.codecName.toLowerCase();
          return c.contains('avc') || c.contains('264');
        }).firstOrNull;
        final smoothLowerAlt = remaining
            .where((s) => s.numericResolution > 0 && s.numericResolution <= 1080)
            .firstOrNull;
        final adaptiveAlt = remaining.where((s) {
          final f = s.format.toUpperCase();
          final u = s.url.toLowerCase();
          return f == 'DASH' || f == 'HLS' || u.contains('.mpd') || u.contains('.m3u8');
        }).firstOrNull;
        final next = sameResAvcAlt ?? smoothLowerAlt ?? adaptiveAlt ?? remaining.first;
        final nextIsAdaptive = next.format.toUpperCase() == 'DASH' ||
            next.format.toUpperCase() == 'HLS' ||
            next.url.toLowerCase().contains('.mpd') ||
            next.url.toLowerCase().contains('.m3u8');
        final capHeight =
            (sameResAvcAlt == null && nextIsAdaptive) ? 1080 : null;
        _stopCurrentVideoImmediately();
        if (mounted) {
          setState(() => _selectedStream = next);
          ScaffoldMessenger.maybeOf(context)?.showSnackBar(
            const SnackBar(
              content: Text('Switched to smooth hardware playback'),
              duration: Duration(seconds: 2),
              behavior: SnackBarBehavior.floating,
            ),
          );
        }
        unawaited(
          _startStreamUrl(
            next.url,
            formatHint: next.format,
            resolutionHint: capHeight ?? next.numericResolution,
            seekTo: pos,
            fallbackQueue: remaining,
            generation: nextGen,
            forceAdaptiveCapHeight: capHeight,
          ),
        );
        return;
      }
    }

    if (v.isInitialized &&
        (v.hasEnded ||
            (v.duration > Duration.zero &&
                v.position >= v.duration - const Duration(milliseconds: 350))) &&
        !_didAutoAdvance) {
      _didAutoAdvance = true;
      _stopCurrentVideoImmediately();
      if (_isShortsMode &&
          _reelPageController != null &&
          _reelPageController!.hasClients &&
          _currentReelIndex + 1 < _reelItemCount) {
        _reelPageController!.animateToPage(
          _currentReelIndex + 1,
          duration: const Duration(milliseconds: 280),
          curve: Curves.easeOutCubic,
        );
      } else if (_hasNextEpisode) {
        _goToNextEpisode();
      }
      return;
    }

    _videoProgressNotifier.value = (
      pos: v.position,
      dur: v.duration,
      buffering: v.isBuffering,
    );
    if (v.availableVideoHeights.isNotEmpty) {
      _syncAdaptiveManifestQualities(v.availableVideoHeights);
    }
    if (v.isPlaying != _lastTickIsPlaying ||
        v.isBuffering != _lastTickIsBuffering) {
      _lastTickIsPlaying = v.isPlaying;
      _lastTickIsBuffering = v.isBuffering;
      setState(() {});
    }
  }

  List<int> _episodeNumbersForSeason(int season) {
    if (_isDramaServer) {
      return _dramaEpisodes.map((e) => e.index).toList();
    }
    final activeSeasonObj =
        _seasons.where((s) => s.seasonNumber == season).firstOrNull;
    if (activeSeasonObj != null) {
      return activeSeasonObj.resolvedEpisodeNumbers;
    }
    return const [];
  }

  List<int> get _currentEpisodeNumbers {
    if (_isOfflineMode) return const [];
    return _episodeNumbersForSeason(_selectedSeason);
  }

  int get _totalEpisodesCount {
    if (_isOfflineMode) return widget.localFilePaths.length;
    if (_isDramaServer) return _dramaEpisodes.length;
    return _currentEpisodeNumbers.length;
  }

  bool get _hasPrevEpisode {
    if (!_isSeries) return false;
    if (_isOfflineMode) return _offlineCurrentIndex > 0;
    if (_isDramaServer) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx > 0;
    }
    final eps = _currentEpisodeNumbers;
    final epIdx = eps.indexOf(_selectedEpisode);
    if (epIdx > 0) return true;
    final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
    return sIdx > 0;
  }

  bool get _hasNextEpisode {
    if (!_isSeries) return false;
    if (_isOfflineMode) {
      return _offlineCurrentIndex + 1 < widget.localFilePaths.length;
    }
    if (_isDramaServer) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      return idx >= 0 && idx + 1 < _dramaEpisodes.length;
    }
    final eps = _currentEpisodeNumbers;
    final epIdx = eps.indexOf(_selectedEpisode);
    if (epIdx >= 0 && epIdx + 1 < eps.length) return true;
    if (epIdx < 0 && eps.isNotEmpty && _selectedEpisode < eps.last) return true;
    final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
    return sIdx >= 0 && sIdx + 1 < _seasons.length;
  }

  void _goToPrevEpisode() {
    if (_isOfflineMode) {
      if (_offlineCurrentIndex > 0) {
        unawaited(_playOfflineAt(_offlineCurrentIndex - 1));
      }
      return;
    }
    if (_isDramaServer) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      if (idx > 0) {
        _loadDramaEpisodeStream(_dramaEpisodes[idx - 1].index);
      }
      return;
    }
    final eps = _currentEpisodeNumbers;
    final epIdx = eps.indexOf(_selectedEpisode);
    if (epIdx > 0) {
      setState(() => _selectedEpisode = eps[epIdx - 1]);
      _syncReelPageToSelection();
      _loadVideoStreamsForCurrentSelection();
    } else {
      final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
      if (sIdx > 0) {
        final prevSeason = _seasons[sIdx - 1];
        setState(() {
          _selectedSeason = prevSeason.seasonNumber;
          _selectedEpisode = prevSeason.endEp > 0 ? prevSeason.endEp : 1;
        });
        _syncReelPageToSelection();
        _loadVideoStreamsForCurrentSelection();
      }
    }
  }

  void _goToNextEpisode() {
    if (_isOfflineMode) {
      if (_offlineCurrentIndex + 1 < widget.localFilePaths.length) {
        unawaited(_playOfflineAt(_offlineCurrentIndex + 1));
      }
      return;
    }
    if (_isDramaServer) {
      final idx = _dramaEpisodes.indexWhere((e) => e.index == _selectedEpisode);
      if (idx >= 0 && idx + 1 < _dramaEpisodes.length) {
        _loadDramaEpisodeStream(_dramaEpisodes[idx + 1].index);
      }
      return;
    }
    final eps = _currentEpisodeNumbers;
    final epIdx = eps.indexOf(_selectedEpisode);
    if (epIdx >= 0 && epIdx + 1 < eps.length) {
      setState(() => _selectedEpisode = eps[epIdx + 1]);
      _syncReelPageToSelection();
      _loadVideoStreamsForCurrentSelection();
    } else if (epIdx < 0 && eps.isNotEmpty) {
      final next = eps.where((e) => e > _selectedEpisode).firstOrNull;
      if (next != null) {
        setState(() => _selectedEpisode = next);
        _syncReelPageToSelection();
        _loadVideoStreamsForCurrentSelection();
      }
    } else {
      final sIdx = _seasons.indexWhere((s) => s.seasonNumber == _selectedSeason);
      if (sIdx >= 0 && sIdx + 1 < _seasons.length) {
        final nextSeason = _seasons[sIdx + 1];
        setState(() {
          _selectedSeason = nextSeason.seasonNumber;
          _selectedEpisode = nextSeason.startEp > 0 ? nextSeason.startEp : 1;
        });
        _syncReelPageToSelection();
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
      builder: (_) => ValueListenableBuilder<int>(
        valueListenable: _liveMetaRevision,
        builder: (ctx, _, __) => ClayShortsSettingsSheet(
          streams: _streams,
          selectedStream: _selectedStream,
          onSelectStream: (s) async {
            final ctrl = _controller;
            final isAdaptive = s.format.toUpperCase() == 'DASH' ||
                s.format.toUpperCase() == 'HLS' ||
                s.url.toLowerCase().contains('.mpd') ||
                s.url.toLowerCase().contains('.m3u8');
            if (isAdaptive &&
                ctrl != null &&
                ctrl.value.isInitialized &&
                s.url == _activeStreamUrl) {
              setState(() => _selectedStream = s);
              _activeStreamResolution = s.numericResolution;
              _notifyLiveMetadata();
              await ctrl.setMaxVideoHeight(s.numericResolution);
              return;
            }
            final pos = ctrl?.value.position ?? Duration.zero;
            final nextGen = ++_streamLoadGeneration;
            setState(() => _selectedStream = s);
            _notifyLiveMetadata();
            final sameResQueue = _streams
                .where((x) => x.url == s.url || x.numericResolution == s.numericResolution)
                .toList();
            await _startStreamUrl(
              s.url,
              formatHint: s.format,
              resolutionHint: s.numericResolution,
              seekTo: pos,
              fallbackQueue: sameResQueue.isNotEmpty ? sameResQueue : [s],
              generation: nextGen,
            );
          },
          dubs: _dubs,
          selectedDubIndex: _selectedDubIndex,
          onSelectDub: _switchDub,
        ),
      ),
    );
  }

  void _openShortsEpisodesSheet() {
    _hideControlsTimer?.cancel();
    var sheetBrowseSeason = _selectedSeason;
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) => ValueListenableBuilder<int>(
        valueListenable: _liveMetaRevision,
        builder: (ctx, _, __) => StatefulBuilder(
          builder: (ctx, setSheetState) {
            final offlineSeasons = _isOfflineMode ? _offlineSeasons : _seasons;
            final activeSeason = _isOfflineMode
                ? (offlineSeasons.any((s) => s.seasonNumber == sheetBrowseSeason)
                    ? sheetBrowseSeason
                    : _selectedSeason)
                : _selectedSeason;
            final offlineSeasonEntries = _isOfflineMode
                ? _offlineEpisodesForSeason(activeSeason)
                : const <({int index, int episode})>[];
            final epNums = _isOfflineMode
                ? offlineSeasonEntries.map((e) => e.episode).toList()
                : (_dramaEpisodes.isNotEmpty
                    ? _dramaEpisodes.map((e) => e.index).toList()
                    : _currentEpisodeNumbers);
            final clay = ctx.clay;
            final sheetBg = clay.isDark
                ? clay.surfaceElevated
                : ClayPalette.playerLavender;
            final handleColor = clay.isDark
                ? clay.textMuted.withValues(alpha: 0.45)
                : const Color(0xFFB7AEDF);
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
                      color: sheetBg,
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
                            color: handleColor,
                            borderRadius: BorderRadius.circular(999),
                          ),
                        ),
                        const SizedBox(height: 10),
                        Flexible(
                          child: ClayEpisodesPickerContent(
                            seasons: offlineSeasons,
                            selectedSeason: activeSeason,
                            onSelectSeason: (se) {
                              if (_isOfflineMode) {
                                setSheetState(() => sheetBrowseSeason = se);
                                return;
                              }
                              final nextEps = _episodeNumbersForSeason(se);
                              setState(() {
                                _selectedSeason = se;
                                _selectedEpisode =
                                    nextEps.isNotEmpty ? nextEps.first : 1;
                              });
                              _notifyLiveMetadata();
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
                            selectedEpisode:
                                (_isOfflineMode && activeSeason != _selectedSeason)
                                    ? -1
                                    : _selectedEpisode,
                            crossAxisCount: 5,
                            onSelectEpisode: (ep) {
                              Navigator.of(ctx).pop();
                              if (_isOfflineMode) {
                                final match = offlineSeasonEntries
                                    .where((e) => e.episode == ep)
                                    .firstOrNull;
                                if (match == null) return;
                                final targetIdx =
                                    match.index.clamp(0, _reelItemCount - 1);
                                _playOfflineAt(targetIdx);
                                if (_reelPageController != null &&
                                    _reelPageController!.hasClients &&
                                    _reelPageController!.page?.round() !=
                                        targetIdx) {
                                  _suppressReelPageChange = true;
                                  _reelPageController!.jumpToPage(targetIdx);
                                  _suppressReelPageChange = false;
                                }
                                return;
                              }
                              if (_isDramaServer) {
                                _loadDramaEpisodeStream(ep);
                              } else {
                                setState(() => _selectedEpisode = ep);
                                _notifyLiveMetadata();
                                _syncReelPageToSelection();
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
      ),
    );
  }

  void _openDownloadSheet() {
    _hideControlsTimer?.cancel();
    _downloadSnapshotNotifier.value = _buildDownloadSnapshot();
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
          isShort: _isShortsMode || _currentMovie.isShortsContent,
          seasons: _seasons,
          initialSeason: _selectedSeason,
          initialEpisode: _selectedEpisode,
          totalEpisodes: _totalEpisodesCount,
          dramaEpisodes: _dramaEpisodes,
          dubs: _dubs,
          initialDubIndex: _selectedDubIndex,
          initialStreams: _streams,
          headers: _playbackHeaders,
          liveSnapshotListenable: _downloadSnapshotNotifier,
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

    if (!_isShortsMode && !_isFullscreen) {
      return _buildPortraitDetailScaffold(
        context,
        ctrl: ctrl,
        initialized: initialized,
        isPlaying: ctrl?.value.isPlaying ?? false,
      );
    }

    return PopScope(
      canPop: _isShortsMode
          ? (_activePanel == _LandscapePanel.none && !_isLocked)
          : (widget.startFullscreen &&
              _activePanel == _LandscapePanel.none &&
              !_isLocked),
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
      child: AnnotatedRegion<SystemUiOverlayStyle>(
        value: const SystemUiOverlayStyle(
          statusBarColor: Colors.transparent,
          systemNavigationBarColor: Colors.transparent,
          statusBarIconBrightness: Brightness.light,
          systemNavigationBarIconBrightness: Brightness.light,
        ),
        child: Scaffold(
          backgroundColor: Colors.black,
          resizeToAvoidBottomInset: false,
          body: SizedBox.expand(
            child: Stack(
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
                  return Stack(
                    fit: StackFit.expand,
                    children: [
                      const ColoredBox(color: Colors.black),
                      if (isActivePage && initialized)
                        _buildAspectAwareVideo(ctrl),
                    ],
                  );
                },
              )
            else if (initialized)
              _buildAspectAwareVideo(ctrl)
            else if (_activeBackdrop.isNotEmpty && !_isOfflineMode)
              Opacity(
                opacity: 0.45,
                child: CachedNetworkImage(
                  imageUrl: _activeBackdrop,
                  httpHeaders: KukuTvApiService.imageHeadersForUrl(
                    _activeBackdrop,
                    customHeaders: widget.movie.customHeaders,
                  ),
                  fit: BoxFit.fill,
                  errorWidget: (_, __, ___) => const SizedBox.shrink(),
                ),
              ),
            if (_isShortsMode)
              GestureDetector(
                behavior: HitTestBehavior.translucent,
                onTap: _toggleControls,
                child: const SizedBox.expand(),
              )
            else
              LayoutBuilder(
                builder: (ctx, box) {
                  return GestureDetector(
                    behavior: HitTestBehavior.translucent,
                    onTapUp: (d) =>
                        _handlePlayerTapUp(box.maxWidth, d.localPosition),
                    onLongPressStart:
                        _isLocked ? null : (_) => _startFastSpeed(),
                    onLongPressEnd: _isLocked ? null : (_) => _stopFastSpeed(),
                    onLongPressCancel: _isLocked ? null : _stopFastSpeed,
                    onHorizontalDragStart: _isLocked
                        ? null
                        : (_) {
                            _pendingSingleTapTimer?.cancel();
                            _tapSeekSide = 0;
                            _tapSeekSeconds = 0;
                            _horizontalSeekAccumDx = 0.0;
                            _horizontalSeekDeltaSec = 0;
                            _horizontalSeekStartPos =
                                _controller?.value.position ?? Duration.zero;
                            _horizontalSeekPreviewPos = _horizontalSeekStartPos;
                          },
                    onHorizontalDragUpdate: _isLocked
                        ? null
                        : (d) {
                            final c = _controller;
                            final totalDur = (c != null && c.value.isInitialized)
                                ? c.value.duration
                                : Duration.zero;
                            _horizontalSeekAccumDx += d.delta.dx;
                            final w =
                                box.maxWidth > 0 ? box.maxWidth : 1.0;
                            final deltaSec =
                                ((_horizontalSeekAccumDx / w) * 90).round();
                            _horizontalSeekDeltaSec = deltaSec;
                            final sign = deltaSec >= 0 ? '+' : '';
                            if (totalDur > Duration.zero) {
                              final rawTarget = _horizontalSeekStartPos +
                                  Duration(seconds: deltaSec);
                              final clamped = rawTarget < Duration.zero
                                  ? Duration.zero
                                  : (rawTarget > totalDur
                                      ? totalDur
                                      : rawTarget);
                              _horizontalSeekPreviewPos = clamped;
                              _showGestureHud(
                                icon: deltaSec >= 0
                                    ? Icons.fast_forward_rounded
                                    : Icons.fast_rewind_rounded,
                                label:
                                    '$sign${deltaSec}s • ${_formatDuration(clamped)}',
                                alignment: Alignment.center,
                                autoHide: false,
                              );
                            } else {
                              _showGestureHud(
                                icon: deltaSec >= 0
                                    ? Icons.fast_forward_rounded
                                    : Icons.fast_rewind_rounded,
                                label: '$sign${deltaSec}s',
                                alignment: Alignment.center,
                                autoHide: false,
                              );
                            }
                          },
                    onHorizontalDragEnd: _isLocked
                        ? null
                        : (_) {
                            final c = _controller;
                            final preview = _horizontalSeekPreviewPos;
                            if (c != null &&
                                c.value.isInitialized &&
                                preview != null) {
                              c.seekTo(preview);
                              _scheduleHideControls();
                            } else if (_horizontalSeekDeltaSec != 0) {
                              _seekRelative(_horizontalSeekDeltaSec);
                            }
                            _horizontalSeekPreviewPos = null;
                            _clearGestureHud();
                          },
                    onVerticalDragStart: _isLocked
                        ? null
                        : (d) {
                            _verticalDragAccum = 0.0;
                            _gestureStartH =
                                box.maxHeight > 0 ? box.maxHeight : 320.0;
                            final w =
                                box.maxWidth > 0 ? box.maxWidth : 1.0;
                            _gestureStartXFrac =
                                (d.localPosition.dx / w).clamp(0.0, 1.0);
                            unawaited(_syncDeviceLevels());
                          },
                    onVerticalDragUpdate: _isLocked
                        ? null
                        : (d) {
                            final dy = d.delta.dy;
                            _verticalDragAccum += dy;
                            final deltaFrac = -dy / (_gestureStartH * 0.72);
                            if (_gestureStartXFrac < 0.36) {
                              _setDeviceBrightness(_brightness + deltaFrac);
                              final pct =
                                  (_brightness * 100).round().clamp(1, 100);
                              _showGestureHud(
                                icon: Icons.brightness_6_rounded,
                                label: 'Brightness $pct%',
                                progress: _brightness,
                                alignment: Alignment.centerLeft,
                                autoHide: false,
                              );
                            } else if (_gestureStartXFrac > 0.64) {
                              _setDeviceVolume(_volume + deltaFrac);
                              final pct =
                                  (_volume * 100).round().clamp(0, 100);
                              _showGestureHud(
                                icon: _volume <= 0.01
                                    ? Icons.volume_off_rounded
                                    : Icons.volume_up_rounded,
                                label: 'Volume $pct%',
                                progress: _volume,
                                alignment: Alignment.centerRight,
                                autoHide: false,
                              );
                            }
                          },
                    onVerticalDragEnd: _isLocked
                        ? null
                        : (d) {
                            final vy = d.primaryVelocity ?? 0.0;
                            if (_gestureStartXFrac >= 0.36 &&
                                _gestureStartXFrac <= 0.64 &&
                                (_verticalDragAccum > 44 || vy > 360)) {
                              _clearGestureHud();
                              _exitFullscreen();
                            } else if (_gestureStartXFrac < 0.36 ||
                                _gestureStartXFrac > 0.64) {
                              _hudTimer?.cancel();
                              _hudTimer = Timer(
                                const Duration(milliseconds: 650),
                                _clearGestureHud,
                              );
                            }
                          },
                    child: const SizedBox.expand(),
                  );
                },
              ),
            if (!_isShortsMode) _buildGestureHudOverlay(),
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
              )
            else
              _buildLandscapePlayerOverlay(
                initialized: initialized,
                isPlaying: ctrl?.value.isPlaying ?? false,
              ),
              if (!_isShortsMode && _activePanel != _LandscapePanel.none)
                _buildLandscapeBottomPanel(),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildPortraitDetailScaffold(
    BuildContext context, {
    required ClayVideoController? ctrl,
    required bool initialized,
    required bool isPlaying,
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
        child: LayoutBuilder(
          builder: (context, constraints) {
            final playerHeight = constraints.maxWidth * 9 / 16;
            return Stack(
              children: [
                Column(
                  children: [
                    // Full-width edge-to-edge Mini-Player without rounded container or fullscreen icon
                    GestureDetector(
                      behavior: HitTestBehavior.translucent,
                      onVerticalDragStart: (_) => _verticalDragAccum = 0.0,
                      onVerticalDragUpdate: (d) =>
                          _verticalDragAccum += d.delta.dy,
                      onVerticalDragEnd: (d) {
                        final vy = d.primaryVelocity ?? 0.0;
                        if (_verticalDragAccum < -34 || vy < -320) {
                          _enterFullscreen();
                        }
                      },
                      child: SizedBox(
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
                                    httpHeaders:
                                        KukuTvApiService.imageHeadersForUrl(
                                      _activeBackdrop,
                                      customHeaders: widget.movie.customHeaders,
                                    ),
                                    fit: BoxFit.fill,
                                    errorWidget: (_, __, ___) =>
                                        const SizedBox.shrink(),
                                  ),
                                LayoutBuilder(
                                  builder: (ctx, box) {
                                    return GestureDetector(
                                      behavior: HitTestBehavior.translucent,
                                      onTapUp: (d) => _handlePlayerTapUp(
                                        box.maxWidth,
                                        d.localPosition,
                                      ),
                                      onLongPressStart: (_) =>
                                          _startFastSpeed(),
                                      onLongPressEnd: (_) => _stopFastSpeed(),
                                      onLongPressCancel: _stopFastSpeed,
                                      child: const SizedBox.expand(),
                                    );
                                  },
                                ),
                                _buildGestureHudOverlay(),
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
                                      onTap: _retryCurrentStream,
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
                                if (_showControls && !_isLoadingStream)
                                  Center(
                                    child: Row(
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        if (_isSeries) ...[
                                          Opacity(
                                            opacity: _hasPrevEpisode ? 1.0 : 0.45,
                                            child: ClayCleanPlayerIconButton(
                                              icon: Icons.skip_previous_rounded,
                                              tooltip: 'Previous Episode',
                                              iconSize: 34,
                                              onTap: _hasPrevEpisode
                                                  ? _goToPrevEpisode
                                                  : () {},
                                            ),
                                          ),
                                          const SizedBox(width: 14),
                                        ],
                                        ClayCleanPlayerIconButton(
                                          icon: isPlaying
                                              ? Icons.pause_rounded
                                              : Icons.play_arrow_rounded,
                                          tooltip: isPlaying ? 'Pause' : 'Play',
                                          iconSize: 34,
                                          onTap: _togglePlayPause,
                                        ),
                                        if (_isSeries) ...[
                                          const SizedBox(width: 14),
                                          Opacity(
                                            opacity: _hasNextEpisode ? 1.0 : 0.45,
                                            child: ClayCleanPlayerIconButton(
                                              icon: Icons.skip_next_rounded,
                                              tooltip: 'Next Episode',
                                              iconSize: 34,
                                              onTap: _hasNextEpisode
                                                  ? _goToNextEpisode
                                                  : () {},
                                            ),
                                          ),
                                        ],
                                      ],
                                    ),
                                  ),
                              ],
                            ),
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
                                  httpHeaders:
                                      KukuTvApiService.imageHeadersForUrl(
                                    posterUrl,
                                    customHeaders: widget.movie.customHeaders,
                                  ),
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
                            Text(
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
                        return GestureDetector(
                          onTap: actor.staffId.isEmpty
                              ? null
                              : () {
                                  Navigator.of(context).push(
                                    MaterialPageRoute<void>(
                                      builder: (_) => MobileStaffProfileScreen(
                                        staffId: actor.staffId,
                                        initialName: actor.name,
                                        initialAvatarUrl: actor.avatarUrl,
                                      ),
                                    ),
                                  );
                                },
                          child: Column(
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
                                            fit: BoxFit.cover,
                                            alignment: Alignment.topCenter,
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
                          ),
                        );
                      },
                    ),
                  ],
                        ],
                      ),
                    ),
                  ],
                ),
                Positioned(
                  left: 0,
                  right: 0,
                  top: playerHeight - 8,
                  child: ValueListenableBuilder<
                      ({Duration pos, Duration dur, bool buffering})>(
                    valueListenable: _videoProgressNotifier,
                    builder: (_, prog, __) => ClayThinSeekBar(
                      position: prog.pos,
                      duration: prog.dur,
                      compact: true,
                      onSeek: (target) {
                        _controller?.seekTo(target);
                        _scheduleHideControls();
                      },
                    ),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }

  Widget _buildAspectAwareVideo(ClayVideoController ctrl) {
    final w = ctrl.value.size.width > 0 ? ctrl.value.size.width : 1280.0;
    final h = ctrl.value.size.height > 0 ? ctrl.value.size.height : 720.0;
    final ar = ctrl.value.aspectRatio > 0 ? ctrl.value.aspectRatio : (w / h);
    final videoWidget = RepaintBoundary(
      child: ClayVideoView(
        ctrl,
        key: ValueKey('${ctrl.playerId}_${ctrl.usePlatformView}'),
      ),
    );

    if (ctrl.usePlatformView) {
      return LayoutBuilder(
        builder: (context, constraints) {
          final maxW = constraints.maxWidth.isFinite && constraints.maxWidth > 0
              ? constraints.maxWidth
              : 360.0;
          final maxH =
              constraints.maxHeight.isFinite && constraints.maxHeight > 0
                  ? constraints.maxHeight
                  : 202.5;
          final maxSize = Size(maxW, maxH);
          final videoSize = Size(w, h);

          switch (_aspectMode) {
            case VideoAspectMode.fit:
              final fitted = applyBoxFit(BoxFit.contain, videoSize, maxSize);
              return Center(
                child: SizedBox(
                  width: fitted.destination.width,
                  height: fitted.destination.height,
                  child: videoWidget,
                ),
              );
            case VideoAspectMode.fill:
              final fitted = applyBoxFit(BoxFit.cover, videoSize, maxSize);
              return ClipRect(
                child: OverflowBox(
                  maxWidth: fitted.destination.width,
                  maxHeight: fitted.destination.height,
                  child: SizedBox(
                    width: fitted.destination.width,
                    height: fitted.destination.height,
                    child: videoWidget,
                  ),
                ),
              );
            case VideoAspectMode.stretch:
              return SizedBox(
                width: maxW,
                height: maxH,
                child: videoWidget,
              );
            case VideoAspectMode.zoom:
              final fitted = applyBoxFit(BoxFit.cover, videoSize, maxSize);
              final zw = fitted.destination.width * 1.24;
              final zh = fitted.destination.height * 1.24;
              return ClipRect(
                child: OverflowBox(
                  maxWidth: zw,
                  maxHeight: zh,
                  child: SizedBox(
                    width: zw,
                    height: zh,
                    child: videoWidget,
                  ),
                ),
              );
            case VideoAspectMode.ratio16x9:
              final fitted =
                  applyBoxFit(BoxFit.contain, const Size(16, 9), maxSize);
              return Center(
                child: SizedBox(
                  width: fitted.destination.width,
                  height: fitted.destination.height,
                  child: videoWidget,
                ),
              );
            case VideoAspectMode.ratio4x3:
              final fitted =
                  applyBoxFit(BoxFit.contain, const Size(4, 3), maxSize);
              return Center(
                child: SizedBox(
                  width: fitted.destination.width,
                  height: fitted.destination.height,
                  child: videoWidget,
                ),
              );
          }
        },
      );
    }

    switch (_aspectMode) {
      case VideoAspectMode.fit:
        return Center(
          child: AspectRatio(
            aspectRatio: ar,
            child: videoWidget,
          ),
        );
      case VideoAspectMode.fill:
        return SizedBox.expand(
          child: ClipRect(
            child: FittedBox(
              fit: BoxFit.cover,
              child: SizedBox(width: w, height: h, child: videoWidget),
            ),
          ),
        );
      case VideoAspectMode.stretch:
        return SizedBox.expand(
          child: FittedBox(
            fit: BoxFit.fill,
            child: SizedBox(width: w, height: h, child: videoWidget),
          ),
        );
      case VideoAspectMode.zoom:
        return SizedBox.expand(
          child: ClipRect(
            child: Transform.scale(
              scale: 1.24,
              child: FittedBox(
                fit: BoxFit.cover,
                child: SizedBox(width: w, height: h, child: videoWidget),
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
              child: SizedBox(width: w, height: h, child: videoWidget),
            ),
          ),
        );
      case VideoAspectMode.ratio4x3:
        return Center(
          child: AspectRatio(
            aspectRatio: 4 / 3,
            child: FittedBox(
              fit: BoxFit.fill,
              child: SizedBox(width: w, height: h, child: videoWidget),
            ),
          ),
        );
    }
  }

  void _retryCurrentStream() {
    if (_isOfflineMode) {
      unawaited(_playOfflineAt(_offlineCurrentIndex));
    } else if (_isDramaServer) {
      _loadDramaEpisodeStream(_selectedEpisode);
    } else {
      _loadVideoStreamsForCurrentSelection();
    }
  }

  Widget _buildErrorOverlay() {
    final clay = context.clay;
    final cardBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final textColor = clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;
    return Center(
      child: Container(
        margin: const EdgeInsets.symmetric(horizontal: 28),
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          color: cardBg,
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
              style: TextStyle(
                color: textColor,
                fontSize: 13,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 12),
            ClayTapScale(
              onTap: _retryCurrentStream,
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
          padding: const EdgeInsets.all(14),
          child: ClayCleanPlayerIconButton(
            icon: Icons.lock_open_rounded,
            tooltip: 'Unlock Controls',
            isActive: true,
            iconSize: 24,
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
  }) {
    if (!_showControls) return const SizedBox.shrink();
    final totalEps = _totalEpisodesCount;
    final offlineTag = _isOfflineMode ? ' • Offline' : '';
    final epSubtitle = (_isOfflineMode && _offlineSeasons.length > 1)
        ? 'S$_selectedSeason • Ep $_selectedEpisode$offlineTag'
        : (totalEps > 0
            ? 'Episode $_selectedEpisode of $totalEps$offlineTag'
            : 'Episode $_selectedEpisode$offlineTag');

    // 100% full-height overlay (covers punch-hole cutout area, no SafeArea clipping or dark gradient filter)
    return SizedBox.expand(
      child: Stack(
        fit: StackFit.expand,
        children: [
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
          // Vertically Centered Right Action Rail
          Positioned(
            right: 10,
            top: 0,
            bottom: 0,
            child: Center(
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (!_isOfflineMode) ...[
                      ClayShortsActionButton(
                        icon: Icons.settings_outlined,
                        label: 'Settings',
                        onTap: _openShortsSettingsSheet,
                      ),
                      const SizedBox(height: 10),
                    ],
                    if (!_isOfflineMode) ...[
                      ClayShortsActionButton(
                        icon: Icons.download_rounded,
                        label: 'Download',
                        onTap: _openDownloadSheet,
                      ),
                      const SizedBox(height: 10),
                    ],
                    ClayShortsActionButton(
                      icon: Icons.aspect_ratio_rounded,
                      label: 'Aspect',
                      onTap: _openShortsAspectSheet,
                    ),
                    const SizedBox(height: 10),
                    ClayShortsActionButton(
                      icon: Icons.format_list_bulleted_rounded,
                      label: 'Episodes',
                      onTap: _openShortsEpisodesSheet,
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
            bottom: 10,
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
                            color: Colors.white.withValues(alpha: 0.88),
                            fontSize: 12,
                            fontWeight: FontWeight.w500,
                            shadows: const [
                              Shadow(color: Colors.black54, blurRadius: 4),
                            ],
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                ValueListenableBuilder<
                    ({Duration pos, Duration dur, bool buffering})>(
                  valueListenable: _videoProgressNotifier,
                  builder: (_, prog, __) => Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      ClayThinSeekBar(
                        position: prog.pos,
                        duration: prog.dur,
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
                              _formatDuration(prog.pos),
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 11.5,
                                fontWeight: FontWeight.w700,
                                shadows: [
                                  Shadow(color: Colors.black54, blurRadius: 4),
                                ],
                              ),
                            ),
                            Text(
                              _formatDuration(prog.dur),
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 11.5,
                                fontWeight: FontWeight.w700,
                                shadows: [
                                  Shadow(color: Colors.black54, blurRadius: 4),
                                ],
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
          ),
        ],
      ),
    );
  }

  /// Full-Screen Landscape Movie & Series Player Overlay (Screenshot 6)
  Widget _buildLandscapePlayerOverlay({
    required bool initialized,
    required bool isPlaying,
  }) {
    if (!_showControls) return const SizedBox.shrink();

    final subtitle = _isSeries
        ? (_isOfflineMode
            ? 'S$_selectedSeason • Ep $_selectedEpisode • Offline'
            : 'S$_selectedSeason • Ep $_selectedEpisode')
        : (_isOfflineMode ? 'Movie • Offline' : 'Movie');

    final isPortraitFs = _isFullscreen &&
        (_isPortraitVideoDimensions ||
            MediaQuery.sizeOf(context).width <
                MediaQuery.sizeOf(context).height);
    final safePad = MediaQuery.paddingOf(context);

    return Stack(
      fit: StackFit.expand,
      children: [
        // Top Bar: full width across notch/cutout, clearing status bar when in portrait fullscreen
        Positioned(
          top: isPortraitFs ? (safePad.top + 8) : 12,
          left: 16,
          right: 16,
          child: Row(
              children: [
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
                if (_isSeries)
                  ClayCleanPlayerIconButton(
                    icon: Icons.format_list_bulleted_rounded,
                    tooltip: 'Episodes',
                    iconSize: 24,
                    isActive: _activePanel == _LandscapePanel.episodes,
                    onTap: () {
                      _hideControlsTimer?.cancel();
                      setState(() {
                        _offlineBrowseSeason = null;
                        _activePanel =
                            _activePanel == _LandscapePanel.episodes
                                ? _LandscapePanel.none
                                : _LandscapePanel.episodes;
                      });
                    },
                  ),
                ClayCleanPlayerIconButton(
                  icon: Icons.lock_outline_rounded,
                  tooltip: 'Lock Controls',
                  iconSize: 22,
                  onTap: () {
                    setState(() {
                      _isLocked = true;
                      _activePanel = _LandscapePanel.none;
                      _showControls = true;
                    });
                    _scheduleHideControls();
                  },
                ),
                ClayCleanPlayerIconButton(
                  icon: Icons.aspect_ratio_rounded,
                  tooltip: 'Aspect Ratio',
                  iconSize: 22,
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
                if (!_isOfflineMode)
                  ClayCleanPlayerIconButton(
                    icon: Icons.settings_outlined,
                    tooltip: 'Settings',
                    iconSize: 22,
                    isActive: _activePanel == _LandscapePanel.settings,
                    onTap: () {
                      _hideControlsTimer?.cancel();
                      setState(() {
                        _activePanel =
                            _activePanel == _LandscapePanel.settings
                                ? _LandscapePanel.none
                                : _LandscapePanel.settings;
                      });
                    },
                  ),
                ClayCleanPlayerIconButton(
                  icon: Icons.fullscreen_exit_rounded,
                  tooltip: 'Exit Fullscreen',
                  iconSize: 24,
                  onTap: _exitFullscreen,
                ),
              ],
            ),
          ),
          // Center Controls: Uniform equal-size buttons (36px) without FF/RW buttons
          if (!_isLoadingStream && _activePanel == _LandscapePanel.none)
            Center(
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (_isSeries) ...[
                    Opacity(
                      opacity: _hasPrevEpisode ? 1.0 : 0.45,
                      child: ClayCleanPlayerIconButton(
                        icon: Icons.skip_previous_rounded,
                        tooltip: 'Previous Episode',
                        iconSize: 36,
                        onTap: _hasPrevEpisode ? _goToPrevEpisode : () {},
                      ),
                    ),
                    const SizedBox(width: 24),
                  ],
                  ClayCleanPlayerIconButton(
                    icon: isPlaying
                        ? Icons.pause_rounded
                        : Icons.play_arrow_rounded,
                    tooltip: isPlaying ? 'Pause' : 'Play',
                    iconSize: 36,
                    onTap: _togglePlayPause,
                  ),
                  if (_isSeries) ...[
                    const SizedBox(width: 24),
                    Opacity(
                      opacity: _hasNextEpisode ? 1.0 : 0.45,
                      child: ClayCleanPlayerIconButton(
                        icon: Icons.skip_next_rounded,
                        tooltip: 'Next Episode',
                        iconSize: 36,
                        onTap: _hasNextEpisode ? _goToNextEpisode : () {},
                      ),
                    ),
                  ],
                ],
              ),
            ),
          // Bottom Single-Row Thin Progress Bar with Time on Both Sides
          Positioned(
            left: 16,
            right: 16,
            bottom: isPortraitFs ? (safePad.bottom + 12) : 12,
            child: ValueListenableBuilder<
                ({Duration pos, Duration dur, bool buffering})>(
              valueListenable: _videoProgressNotifier,
              builder: (_, prog, __) => Row(
                children: [
                  Text(
                    _formatDuration(prog.pos),
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      shadows: [
                        Shadow(color: Colors.black54, blurRadius: 4),
                      ],
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: ClayThinSeekBar(
                      position: prog.pos,
                      duration: prog.dur,
                      onSeek: (target) {
                        _controller?.seekTo(target);
                        _scheduleHideControls();
                      },
                    ),
                  ),
                  const SizedBox(width: 10),
                  Text(
                    _formatDuration(prog.dur),
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      shadows: [
                        Shadow(color: Colors.black54, blurRadius: 4),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      );
  }

  Widget _buildLandscapeBottomPanel() {
    final offlineSeasons = _isOfflineMode ? _offlineSeasons : _seasons;
    final activeOfflineSeason = _isOfflineMode
        ? ((_offlineBrowseSeason != null &&
                offlineSeasons.any((s) => s.seasonNumber == _offlineBrowseSeason))
            ? _offlineBrowseSeason!
            : _selectedSeason)
        : _selectedSeason;
    final offlineSeasonEntries = _isOfflineMode
        ? _offlineEpisodesForSeason(activeOfflineSeason)
        : const <({int index, int episode})>[];

    final List<int> epNums;
    if (_isOfflineMode) {
      epNums = offlineSeasonEntries.map((e) => e.episode).toList();
    } else if (_dramaEpisodes.isNotEmpty) {
      epNums = _dramaEpisodes.map((e) => e.index).toList();
    } else {
      epNums = _currentEpisodeNumbers;
    }

    final clay = context.clay;
    final sheetBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final isPortraitFullscreen = _isFullscreen &&
        (_isPortraitVideoDimensions ||
            MediaQuery.sizeOf(context).width <
                MediaQuery.sizeOf(context).height);

    return SafeArea(
      top: false,
      left: false,
      right: false,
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
            alignment: Alignment.bottomCenter,
            child: switch (_activePanel) {
              _LandscapePanel.settings => ClayLandscapeSettingsPanel(
                  streams: _streams,
                  selectedStream: _selectedStream,
                  onSelectStream: (s) async {
                    final ctrl = _controller;
                    final isAdaptive = s.format.toUpperCase() == 'DASH' ||
                        s.format.toUpperCase() == 'HLS' ||
                        s.url.toLowerCase().contains('.mpd') ||
                        s.url.toLowerCase().contains('.m3u8');
                    if (isAdaptive &&
                        ctrl != null &&
                        ctrl.value.isInitialized &&
                        s.url == _activeStreamUrl) {
                      setState(() {
                        _selectedStream = s;
                        _activePanel = _LandscapePanel.none;
                      });
                      _activeStreamResolution = s.numericResolution;
                      _notifyLiveMetadata();
                      await ctrl.setMaxVideoHeight(s.numericResolution);
                      _scheduleHideControls();
                      return;
                    }
                    final pos = ctrl?.value.position ?? Duration.zero;
                    final nextGen = ++_streamLoadGeneration;
                    setState(() {
                      _selectedStream = s;
                      _activePanel = _LandscapePanel.none;
                    });
                    final sameResQueue = _streams
                        .where((x) =>
                            x.url == s.url ||
                            x.numericResolution == s.numericResolution)
                        .toList();
                    await _startStreamUrl(
                      s.url,
                      formatHint: s.format,
                      resolutionHint: s.numericResolution,
                      seekTo: pos,
                      fallbackQueue:
                          sameResQueue.isNotEmpty ? sameResQueue : [s],
                      generation: nextGen,
                    );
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
                  width: double.infinity,
                  margin: const EdgeInsets.fromLTRB(12, 0, 12, 10),
                  padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
                  decoration: BoxDecoration(
                    color: sheetBg,
                    borderRadius: BorderRadius.circular(10),
                    boxShadow: [
                      BoxShadow(
                        color: Colors.black.withValues(alpha: 0.34),
                        offset: const Offset(0, -4),
                        blurRadius: 18,
                      ),
                    ],
                  ),
                  child: ClayEpisodesPickerContent(
                    seasons: offlineSeasons,
                    selectedSeason: activeOfflineSeason,
                    onSelectSeason: (se) {
                      if (_isOfflineMode) {
                        setState(() => _offlineBrowseSeason = se);
                        return;
                      }
                      final nextEps = _episodeNumbersForSeason(se);
                      setState(() {
                        _selectedSeason = se;
                        _selectedEpisode =
                            nextEps.isNotEmpty ? nextEps.first : 1;
                      });
                      _loadVideoStreamsForCurrentSelection();
                    },
                    episodeNumbers: epNums,
                    selectedEpisode:
                        (_isOfflineMode && activeOfflineSeason != _selectedSeason)
                            ? -1
                            : _selectedEpisode,
                    pageSize: isPortraitFullscreen ? 25 : 50,
                    crossAxisCount: isPortraitFullscreen ? 5 : 25,
                    onSelectEpisode: (ep) {
                      setState(() {
                        _activePanel = _LandscapePanel.none;
                        _offlineBrowseSeason = null;
                      });
                      if (_isOfflineMode) {
                        final match = offlineSeasonEntries
                            .where((e) => e.episode == ep)
                            .firstOrNull;
                        if (match != null) {
                          unawaited(_playOfflineAt(match.index));
                        }
                      } else if (_isDramaServer) {
                        _loadDramaEpisodeStream(ep);
                      } else {
                        setState(() => _selectedEpisode = ep);
                        _syncReelPageToSelection();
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

  Widget _buildGestureHudOverlay() {
    if (_hudIcon == null && _hudLabel == null) {
      return const SizedBox.shrink();
    }
    final clay = context.clay;
    final hudBg = clay.isDark
        ? clay.surfaceElevated.withValues(alpha: 0.94)
        : ClayPalette.playerLavender.withValues(alpha: 0.94);
    final hudFg = clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;
    final margin = switch (_hudAlignment) {
      Alignment.centerLeft => const EdgeInsets.only(left: 24),
      Alignment.centerRight => const EdgeInsets.only(right: 24),
      Alignment.topCenter => const EdgeInsets.only(top: 16),
      _ => EdgeInsets.zero,
    };
    return IgnorePointer(
      child: Align(
        alignment: _hudAlignment,
        child: Container(
          margin: margin,
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            color: hudBg,
            borderRadius: BorderRadius.circular(14),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withValues(alpha: 0.28),
                blurRadius: 12,
                offset: const Offset(0, 4),
              ),
            ],
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (_hudIcon != null) ...[
                    Icon(_hudIcon, color: hudFg, size: 22),
                    const SizedBox(width: 7),
                  ],
                  if (_hudLabel != null)
                    Text(
                      _hudLabel!,
                      style: TextStyle(
                        color: hudFg,
                        fontSize: 13.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                ],
              ),
              if (_hudProgress != null) ...[
                const SizedBox(height: 8),
                SizedBox(
                  width: 112,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(999),
                    child: LinearProgressIndicator(
                      value: _hudProgress!.clamp(0.0, 1.0),
                      minHeight: 5,
                      backgroundColor: hudFg.withValues(alpha: 0.22),
                      valueColor: AlwaysStoppedAnimation<Color>(
                        clay.isDark
                            ? ClayPalette.coralPink
                            : ClayPalette.coralPinkDark,
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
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
