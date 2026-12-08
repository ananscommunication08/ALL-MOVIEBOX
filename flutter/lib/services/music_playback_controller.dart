import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import '../models/movie_models.dart';
import 'app_storage_service.dart';
import 'jiosaavn_api_service.dart';

class MusicProgressState {
  const MusicProgressState({
    this.position = Duration.zero,
    this.duration = Duration.zero,
  });

  final Duration position;
  final Duration duration;
}

class MusicPlaybackController extends ChangeNotifier {
  MusicPlaybackController._() {
    _channel.setMethodCallHandler(_handleNativeCall);
  }

  static final MusicPlaybackController instance = MusicPlaybackController._();
  static const MethodChannel _channel =
      MethodChannel('com.aistudio.moviebox.clay/music_service');

  final ValueNotifier<MusicProgressState> progressNotifier =
      ValueNotifier<MusicProgressState>(const MusicProgressState());
  final ValueNotifier<int> queueVersion = ValueNotifier<int>(0);
  final ValueNotifier<int> suppressMiniPlayerCount = ValueNotifier<int>(0);

  List<SaavnSongTrack> _tracks = [];
  int _currentIndex = 0;
  bool _isActive = false;
  bool _isPlaying = false;
  bool _isBuffering = false;
  bool _shuffle = false;
  bool _repeatOne = false;
  String? _errorMessage;
  String? _currentLyrics;
  String _lyricsTrackKey = '';
  bool _isExpandingQueue = false;
  bool _isOffline = false;
  SaavnMediaItem? _activeMediaItem;

  List<SaavnSongTrack> get tracks => List.unmodifiable(_tracks);
  int get currentIndex => _currentIndex;
  bool get isActive => _isActive && _tracks.isNotEmpty;
  bool get isPlaying => _isPlaying;
  bool get isBuffering => _isBuffering;
  bool get shuffle => _shuffle;
  bool get repeatOne => _repeatOne;
  String? get errorMessage => _errorMessage;
  String? get currentLyrics => _currentLyrics;
  bool get isOffline => _isOffline;
  SaavnMediaItem? get activeMediaItem => _activeMediaItem;
  bool get isMiniPlayerSuppressed => suppressMiniPlayerCount.value > 0;

  SaavnSongTrack? get currentTrack {
    if (_tracks.isEmpty) return null;
    final idx = _currentIndex.clamp(0, _tracks.length - 1);
    return _tracks[idx];
  }

  void beginSuppressMiniPlayer() {
    suppressMiniPlayerCount.value++;
  }

  void endSuppressMiniPlayer() {
    if (suppressMiniPlayerCount.value > 0) {
      suppressMiniPlayerCount.value--;
    }
  }

  @visibleForTesting
  void setStateForTest({
    List<SaavnSongTrack> tracks = const [],
    int currentIndex = 0,
    bool isActive = true,
    bool isPlaying = true,
    bool isBuffering = false,
    bool shuffle = false,
    bool repeatOne = false,
    String? errorMessage,
    String? lyrics,
    Duration position = Duration.zero,
    Duration duration = const Duration(minutes: 3),
  }) {
    _tracks = List<SaavnSongTrack>.of(tracks);
    _currentIndex =
        _tracks.isNotEmpty ? currentIndex.clamp(0, _tracks.length - 1) : 0;
    _isActive = isActive && _tracks.isNotEmpty;
    _isPlaying = isPlaying;
    _isBuffering = isBuffering;
    _shuffle = shuffle;
    _repeatOne = repeatOne;
    _errorMessage = errorMessage;
    _currentLyrics = lyrics;
    progressNotifier.value = MusicProgressState(
      position: position,
      duration: duration,
    );
    queueVersion.value++;
    notifyListeners();
  }

  @visibleForTesting
  void resetForTest() {
    _tracks = [];
    _currentIndex = 0;
    _isActive = false;
    _isPlaying = false;
    _isBuffering = false;
    _shuffle = false;
    _repeatOne = false;
    _errorMessage = null;
    _currentLyrics = null;
    _lyricsTrackKey = '';
    _isOffline = false;
    _activeMediaItem = null;
    suppressMiniPlayerCount.value = 0;
    progressNotifier.value = const MusicProgressState();
    queueVersion.value++;
    notifyListeners();
  }

  Future<void> syncFromNative() async {
    try {
      final raw = await _channel.invokeMapMethod<String, dynamic>('getState');
      if (raw != null && raw.isNotEmpty) {
        _applyNativeSnapshot(raw);
      }
    } on MissingPluginException {
      // Safe no-op in unit tests
    } catch (_) {}
  }

  Future<dynamic> _handleNativeCall(MethodCall call) async {
    if (call.method == 'onPlaybackStateChanged' && call.arguments is Map) {
      final map = Map<String, dynamic>.from(call.arguments as Map);
      _applyNativeSnapshot(map);
    }
    return null;
  }

  void _applyNativeSnapshot(Map<String, dynamic> snap) {
    final active = snap['isActive'] == true;
    final rawTracks = snap['tracks'];
    final nextTracks = <SaavnSongTrack>[];
    if (rawTracks is List) {
      for (final item in rawTracks) {
        if (item is Map) {
          final m = Map<String, dynamic>.from(item);
          nextTracks.add(
            SaavnSongTrack(
              id: (m['id'] ?? '').toString(),
              title: (m['title'] ?? '').toString(),
              artist: (m['artist'] ?? '').toString(),
              album: (m['album'] ?? '').toString(),
              durationSec: (m['durationSec'] as num?)?.toInt() ?? 0,
              imageUrl: (m['imageUrl'] ?? '').toString(),
              encryptedMediaUrl: (m['encryptedMediaUrl'] ?? '').toString(),
              streamUrl: (m['streamUrl'] ?? '').toString(),
              language: (m['language'] ?? 'hindi').toString(),
            ),
          );
        }
      }
    }

    final prevTrackId = currentTrack?.id ?? '';
    final prevTitle = currentTrack?.title ?? '';

    _isActive = active && nextTracks.isNotEmpty;
    if (!active) {
      _tracks = [];
      _currentIndex = 0;
      _isPlaying = false;
      _isBuffering = false;
      _errorMessage = null;
      _currentLyrics = null;
      _lyricsTrackKey = '';
      _isOffline = false;
      progressNotifier.value = const MusicProgressState();
      queueVersion.value++;
      notifyListeners();
      return;
    }

    final tracksChanged = nextTracks.length != _tracks.length ||
        (nextTracks.isNotEmpty &&
            (_tracks.isEmpty || nextTracks.first.id != _tracks.first.id));
    if (tracksChanged) {
      _tracks = nextTracks;
      queueVersion.value++;
    } else {
      _tracks = nextTracks;
    }

    final nextIndex =
        ((snap['currentIndex'] as num?)?.toInt() ?? 0).clamp(0, _tracks.length - 1);
    final nextPlaying = snap['isPlaying'] == true;
    final nextBuffering = snap['isBuffering'] == true;
    final nextShuffle = snap['shuffle'] == true;
    final nextRepeat = snap['repeatOne'] == true;
    final nextError = snap['errorMessage']?.toString();

    final posMs = (snap['positionMs'] as num?)?.toInt() ?? 0;
    final durMs = (snap['durationMs'] as num?)?.toInt() ??
        ((_tracks[nextIndex].durationSec) * 1000);
    progressNotifier.value = MusicProgressState(
      position: Duration(milliseconds: posMs.clamp(0, 86400000)),
      duration: Duration(milliseconds: durMs.clamp(0, 86400000)),
    );

    final structuralChange = tracksChanged ||
        nextIndex != _currentIndex ||
        nextPlaying != _isPlaying ||
        nextBuffering != _isBuffering ||
        nextShuffle != _shuffle ||
        nextRepeat != _repeatOne ||
        nextError != _errorMessage;

    _currentIndex = nextIndex;
    _isPlaying = nextPlaying;
    _isBuffering = nextBuffering;
    _shuffle = nextShuffle;
    _repeatOne = nextRepeat;
    _errorMessage = (nextError != null && nextError.isNotEmpty) ? nextError : null;

    final track = currentTrack;
    if (track != null &&
        (track.id != prevTrackId || track.title != prevTitle)) {
      AppStorageService.instance.recordAudioHistory(track);
      unawaited(_loadLyricsForTrack(track));
    }

    if (structuralChange) {
      notifyListeners();
    }
  }

  String _serializeTracks(List<SaavnSongTrack> list) {
    final encoded = list
        .map(
          (t) => {
            'id': t.id,
            'title': t.title,
            'artist': t.artist,
            'album': t.album,
            'durationSec': t.durationSec,
            'imageUrl': t.imageUrl,
            'encryptedMediaUrl': t.encryptedMediaUrl,
            'streamUrl': t.streamUrl.isNotEmpty
                ? t.streamUrl
                : (t.encryptedMediaUrl.isNotEmpty
                    ? (JioSaavnApiService.decryptMediaUrl(
                            t.encryptedMediaUrl) ??
                        '')
                    : ''),
            'language': t.language,
          },
        )
        .toList();
    return jsonEncode(encoded);
  }

  Future<void> playQueue(
    List<SaavnSongTrack> tracks, {
    int initialIndex = 0,
    SaavnMediaItem? mediaItem,
    bool isOffline = false,
  }) async {
    if (tracks.isEmpty) return;
    final allLocal = tracks.every((t) {
      final u = t.streamUrl.trim();
      return u.isNotEmpty &&
          !u.startsWith('http://') &&
          !u.startsWith('https://');
    });
    _tracks = List<SaavnSongTrack>.of(tracks);
    _currentIndex = initialIndex.clamp(0, _tracks.length - 1);
    _activeMediaItem = mediaItem;
    _isOffline = isOffline || allLocal;
    _isActive = true;
    _isBuffering = true;
    _errorMessage = null;
    queueVersion.value++;
    notifyListeners();

    final cur = currentTrack;
    if (cur != null) {
      unawaited(AppStorageService.instance.recordAudioHistory(cur));
      unawaited(_loadLyricsForTrack(cur));
    }

    try {
      await _channel.invokeMethod<bool>('playQueue', {
        'tracksJson': _serializeTracks(_tracks),
        'index': _currentIndex,
      });
    } on MissingPluginException {
      _isBuffering = false;
      _isPlaying = true;
      notifyListeners();
    } catch (_) {}

    if (!_isOffline) {
      unawaited(expandQueueIfNeeded(mediaItem));
    }
  }

  Future<void> expandQueueIfNeeded(SaavnMediaItem? item) async {
    if (_isExpandingQueue || _tracks.isEmpty) return;
    _isExpandingQueue = true;
    try {
      final seenIds =
          _tracks.map((t) => t.id).where((id) => id.isNotEmpty).toSet();
      final seenTitles =
          _tracks.map((t) => t.title.toLowerCase()).toSet();

      if (item != null &&
          (item.type == SaavnMediaType.playlist ||
              item.type == SaavnMediaType.artist)) {
        // Load ALL available pages so "Up Next Queue" gets every song automatically
        for (var page = 2; page <= 25; page++) {
          if (!_isActive) return;
          final more = await JioSaavnApiService.fetchCollectionTracksPage(
            item,
            page: page,
            limit: item.type == SaavnMediaType.playlist ? 50 : 40,
          );
          if (more.isEmpty) break;
          final fresh = more.where((t) {
            if (t.id.isNotEmpty) return seenIds.add(t.id);
            return seenTitles.add(t.title.toLowerCase());
          }).toList();
          if (fresh.isEmpty) break;
          await _appendMoreTracks(fresh);
        }
      }

      if (_tracks.length <= 5 && _tracks.isNotEmpty && _isActive) {
        final seed = _tracks.first;
        final related = await JioSaavnApiService.fetchRelatedTracks(seed);
        if (related.isNotEmpty && _isActive) {
          final fresh = related.where((t) {
            if (t.id.isNotEmpty) return seenIds.add(t.id);
            return seenTitles.add(t.title.toLowerCase());
          }).toList();
          if (fresh.isNotEmpty) {
            await _appendMoreTracks(fresh);
          }
        }
      }
    } finally {
      _isExpandingQueue = false;
    }
  }

  Future<void> _appendMoreTracks(List<SaavnSongTrack> fresh) async {
    if (fresh.isEmpty || !_isActive) return;
    _tracks = [..._tracks, ...fresh];
    queueVersion.value++;
    notifyListeners();
    try {
      await _channel.invokeMethod<bool>('appendQueue', {
        'tracksJson': _serializeTracks(fresh),
      });
    } catch (_) {}
  }

  Future<void> playTrackAt(int index) async {
    if (index < 0 || index >= _tracks.length) return;
    _currentIndex = index;
    _isBuffering = true;
    _errorMessage = null;
    queueVersion.value++;
    notifyListeners();
    final cur = currentTrack;
    if (cur != null) {
      unawaited(AppStorageService.instance.recordAudioHistory(cur));
      unawaited(_loadLyricsForTrack(cur));
    }
    try {
      await _channel.invokeMethod<bool>('playTrackAt', {'index': index});
    } on MissingPluginException {
      _isBuffering = false;
      _isPlaying = true;
      notifyListeners();
    } catch (_) {}
  }

  Future<void> togglePlayPause() async {
    if (!isActive) return;
    try {
      await _channel.invokeMethod<bool>('togglePlayPause');
    } on MissingPluginException {
      _isPlaying = !_isPlaying;
      notifyListeners();
    } catch (_) {}
  }

  Future<void> playNext() async {
    if (!isActive) return;
    try {
      await _channel.invokeMethod<bool>('playNext');
    } on MissingPluginException {
      if (_tracks.isNotEmpty) {
        _currentIndex = (_currentIndex + 1) % _tracks.length;
        notifyListeners();
      }
    } catch (_) {}
  }

  Future<void> playPrevious() async {
    if (!isActive) return;
    try {
      await _channel.invokeMethod<bool>('playPrevious');
    } on MissingPluginException {
      if (_currentIndex > 0) {
        _currentIndex--;
        notifyListeners();
      }
    } catch (_) {}
  }

  Future<void> seekTo(Duration target) async {
    if (!isActive) return;
    progressNotifier.value = MusicProgressState(
      position: target,
      duration: progressNotifier.value.duration,
    );
    try {
      await _channel.invokeMethod<bool>('seekTo', {
        'positionMs': target.inMilliseconds,
      });
    } catch (_) {}
  }

  Future<void> toggleShuffle() async {
    _shuffle = !_shuffle;
    notifyListeners();
    try {
      await _channel.invokeMethod<bool>('setShuffle', {'value': _shuffle});
    } catch (_) {}
  }

  Future<void> toggleRepeatOne() async {
    _repeatOne = !_repeatOne;
    notifyListeners();
    try {
      await _channel.invokeMethod<bool>('setRepeatOne', {'value': _repeatOne});
    } catch (_) {}
  }

  Future<void> stopAndDismiss() async {
    if (!_isActive && _tracks.isEmpty) return;
    _isActive = false;
    _isPlaying = false;
    _isBuffering = false;
    _errorMessage = null;
    _currentLyrics = null;
    _lyricsTrackKey = '';
    _tracks = [];
    _currentIndex = 0;
    _isOffline = false;
    _activeMediaItem = null;
    progressNotifier.value = const MusicProgressState();
    queueVersion.value++;
    notifyListeners();
    try {
      await _channel.invokeMethod<bool>('stopAndDismiss');
    } catch (_) {}
  }

  Future<void> _loadLyricsForTrack(SaavnSongTrack track) async {
    final u = track.streamUrl.trim();
    final isLocalTrack = u.isNotEmpty &&
        !u.startsWith('http://') &&
        !u.startsWith('https://');
    if (_isOffline || isLocalTrack) {
      _lyricsTrackKey = '';
      if (_currentLyrics != null) {
        _currentLyrics = null;
        notifyListeners();
      }
      return;
    }
    final key = '${track.id}:${track.title}';
    if (key == _lyricsTrackKey) return;
    _lyricsTrackKey = key;
    if (_currentLyrics != null) {
      _currentLyrics = null;
      notifyListeners();
    }
    final resolved = await JioSaavnApiService.fetchLyrics(
      track.id,
      title: track.title,
      artist: track.artist,
      album: track.album,
      durationSec: track.durationSec,
    );
    if (_lyricsTrackKey != key) return;
    _currentLyrics = resolved;
    notifyListeners();
  }
}
