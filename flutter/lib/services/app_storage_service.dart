import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart' show ThemeMode;
import 'package:flutter/scheduler.dart';
import 'package:path_provider/path_provider.dart';
import '../models/movie_models.dart';

class WatchHistoryEntry {
  const WatchHistoryEntry({
    required this.id,
    required this.title,
    required this.serverId,
    this.coverUrl = '',
    this.backdropUrl = '',
    this.detailPath = '',
    this.directUrl = '',
    this.description = '',
    this.genre = '',
    this.country = '',
    this.rating = '',
    this.releaseYear = '',
    this.subjectType = 1,
    this.isSeries = false,
    this.isShort = false,
    this.seasonNumber = 1,
    this.episodeNumber = 1,
    this.isAudio = false,
    this.subtitle = '',
    this.saavnType = 'song',
    this.encryptedMediaUrl = '',
    this.streamUrl = '',
    this.durationSec = 0,
    required this.watchedAtMs,
  });

  final String id;
  final String title;
  final String serverId;
  final String coverUrl;
  final String backdropUrl;
  final String detailPath;
  final String directUrl;
  final String description;
  final String genre;
  final String country;
  final String rating;
  final String releaseYear;
  final int subjectType;
  final bool isSeries;
  final bool isShort;
  final int seasonNumber;
  final int episodeNumber;
  final bool isAudio;
  final String subtitle;
  final String saavnType;
  final String encryptedMediaUrl;
  final String streamUrl;
  final int durationSec;
  final int watchedAtMs;

  AppServer get server => AppServer.values.firstWhere(
        (s) => s.id == serverId,
        orElse: () => AppServer.server1,
      );

  MovieItem toMovieItem() {
    final s = server;
    return MovieItem(
      id: id,
      title: title,
      description: description,
      coverUrl: coverUrl,
      backdropUrl: backdropUrl.isNotEmpty ? backdropUrl : coverUrl,
      detailPath: detailPath,
      directUrl: directUrl,
      genre: genre,
      country: country,
      rating: rating,
      releaseYear: releaseYear,
      subjectType: subjectType,
      isSeries: isSeries,
      isShort: isShort,
      isStoryTvServer: s == AppServer.server4,
      isFreeReelsServer: s == AppServer.server5,
      isKukuTvServer: s == AppServer.server7,
      source: s == AppServer.server3
          ? 'lookr'
          : (s == AppServer.server4
              ? 'storytv'
              : (s == AppServer.server5
                  ? 'freereels'
                  : (s == AppServer.server6
                      ? 'jiosaavn'
                      : (s == AppServer.server7 ? 'kukutv' : '')))),
    );
  }

  SaavnSongTrack toSaavnTrack() {
    return SaavnSongTrack(
      id: id,
      title: title,
      artist: subtitle,
      imageUrl: coverUrl,
      encryptedMediaUrl: encryptedMediaUrl,
      streamUrl: streamUrl,
      durationSec: durationSec,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'serverId': serverId,
        'coverUrl': coverUrl,
        'backdropUrl': backdropUrl,
        'detailPath': detailPath,
        'directUrl': directUrl,
        'description': description,
        'genre': genre,
        'country': country,
        'rating': rating,
        'releaseYear': releaseYear,
        'subjectType': subjectType,
        'isSeries': isSeries,
        'isShort': isShort,
        'seasonNumber': seasonNumber,
        'episodeNumber': episodeNumber,
        'isAudio': isAudio,
        'subtitle': subtitle,
        'saavnType': saavnType,
        'encryptedMediaUrl': encryptedMediaUrl,
        'streamUrl': streamUrl,
        'durationSec': durationSec,
        'watchedAtMs': watchedAtMs,
      };

  factory WatchHistoryEntry.fromJson(Map<String, dynamic> json) {
    return WatchHistoryEntry(
      id: (json['id'] ?? '').toString(),
      title: (json['title'] ?? '').toString(),
      serverId: (json['serverId'] ?? AppServer.server1.id).toString(),
      coverUrl: (json['coverUrl'] ?? '').toString(),
      backdropUrl: (json['backdropUrl'] ?? '').toString(),
      detailPath: (json['detailPath'] ?? '').toString(),
      directUrl: (json['directUrl'] ?? '').toString(),
      description: (json['description'] ?? '').toString(),
      genre: (json['genre'] ?? '').toString(),
      country: (json['country'] ?? '').toString(),
      rating: (json['rating'] ?? '').toString(),
      releaseYear: (json['releaseYear'] ?? '').toString(),
      subjectType: json['subjectType'] is int ? json['subjectType'] as int : 1,
      isSeries: json['isSeries'] == true,
      isShort: json['isShort'] == true,
      seasonNumber:
          json['seasonNumber'] is int ? json['seasonNumber'] as int : 1,
      episodeNumber:
          json['episodeNumber'] is int ? json['episodeNumber'] as int : 1,
      isAudio: json['isAudio'] == true,
      subtitle: (json['subtitle'] ?? '').toString(),
      saavnType: (json['saavnType'] ?? 'song').toString(),
      encryptedMediaUrl: (json['encryptedMediaUrl'] ?? '').toString(),
      streamUrl: (json['streamUrl'] ?? '').toString(),
      durationSec: json['durationSec'] is int ? json['durationSec'] as int : 0,
      watchedAtMs: json['watchedAtMs'] is int ? json['watchedAtMs'] as int : 0,
    );
  }
}

class AppStorageService extends ChangeNotifier {
  AppStorageService._();

  static final AppStorageService instance = AppStorageService._();

  static const String _fileName = 'moviebox_app_state.json';

  final Map<String, List<String>> _recentByServer = {};
  final List<WatchHistoryEntry> _history = [];
  final Set<String> _favoriteStaffIds = {};
  ThemeMode _themeMode = ThemeMode.light;

  bool _loaded = false;
  bool _themeSetBeforeLoad = false;
  bool _clearedHistoryBeforeLoad = false;
  final Set<String> _clearedServersBeforeLoad = {};
  Future<void>? _loadFuture;
  Directory? _overrideDir;

  ThemeMode get themeMode => _themeMode;

  Future<void> init() => ensureLoaded();

  Future<void> ensureLoaded() {
    if (_loaded) return Future.value();
    return _loadFuture ??= _readFromDisk();
  }

  void _safeNotify() {
    try {
      final phase = SchedulerBinding.instance.schedulerPhase;
      if (phase == SchedulerPhase.persistentCallbacks ||
          phase == SchedulerPhase.midFrameMicrotasks) {
        SchedulerBinding.instance.addPostFrameCallback((_) {
          notifyListeners();
        });
        return;
      }
    } catch (_) {}
    notifyListeners();
  }

  @visibleForTesting
  void configureForTest(Directory? tempDir) {
    _overrideDir = tempDir;
    _loaded = false;
    _themeSetBeforeLoad = false;
    _themeMode = ThemeMode.light;
    _clearedHistoryBeforeLoad = false;
    _clearedServersBeforeLoad.clear();
    _loadFuture = null;
    _recentByServer.clear();
    _history.clear();
    _favoriteStaffIds.clear();
    _safeNotify();
  }

  Future<void> reloadFromDiskForTest() async {
    _loaded = false;
    _themeSetBeforeLoad = false;
    _themeMode = ThemeMode.light;
    _clearedHistoryBeforeLoad = false;
    _clearedServersBeforeLoad.clear();
    _loadFuture = null;
    _recentByServer.clear();
    _history.clear();
    _favoriteStaffIds.clear();
    await ensureLoaded();
  }

  Future<Directory> _resolveDir() async {
    if (_overrideDir != null) return _overrideDir!;
    try {
      return await getApplicationDocumentsDirectory();
    } catch (_) {
      return Directory.systemTemp;
    }
  }

  Future<File> _stateFile() async {
    final dir = await _resolveDir();
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return File('${dir.path}/$_fileName');
  }

  Future<void> _readFromDisk() async {
    try {
      final file = await _stateFile();
      if (await file.exists()) {
        final raw = await file.readAsString();
        if (raw.trim().isNotEmpty) {
          final decoded = jsonDecode(raw);
          if (decoded is Map<String, dynamic>) {
            final recentRaw = decoded['recentByServer'];
            if (recentRaw is Map) {
              recentRaw.forEach((key, value) {
                final serverId = key.toString();
                if (_clearedServersBeforeLoad.contains(serverId)) return;
                if (value is List) {
                  final fromDisk = value
                      .map((e) => e.toString())
                      .where((e) => e.trim().isNotEmpty)
                      .toList();
                  final existing = List<String>.of(
                    _recentByServer[serverId] ?? const [],
                  );
                  for (final item in fromDisk) {
                    if (!existing.any(
                      (e) => e.toLowerCase() == item.toLowerCase(),
                    )) {
                      existing.add(item);
                    }
                  }
                  if (existing.length > 15) {
                    existing.removeRange(15, existing.length);
                  }
                  if (existing.isNotEmpty) {
                    _recentByServer[serverId] = existing;
                  }
                }
              });
            }
            final histRaw = decoded['watchHistory'];
            if (histRaw is List && !_clearedHistoryBeforeLoad) {
              for (final item in histRaw) {
                if (item is Map<String, dynamic>) {
                  final parsed = WatchHistoryEntry.fromJson(item);
                  if (parsed.title.isNotEmpty &&
                      !_history.any(
                        (h) =>
                            h.id == parsed.id &&
                            h.serverId == parsed.serverId &&
                            h.isAudio == parsed.isAudio,
                      )) {
                    _history.add(parsed);
                  }
                }
              }
              if (_history.length > 100) {
                _history.removeRange(100, _history.length);
              }
            }
            final favStaffRaw = decoded['favoriteStaffIds'];
            if (favStaffRaw is List) {
              for (final id in favStaffRaw) {
                final s = id.toString().trim();
                if (s.isNotEmpty) _favoriteStaffIds.add(s);
              }
            }
            if (!_themeSetBeforeLoad) {
              final rawTheme =
                  (decoded['themeMode'] ?? '').toString().trim().toLowerCase();
              if (rawTheme == 'dark') {
                _themeMode = ThemeMode.dark;
              } else if (rawTheme == 'light') {
                _themeMode = ThemeMode.light;
              }
            }
          }
        }
      }
    } catch (_) {}
    _loaded = true;
    _safeNotify();
  }

  Future<void> _writeToDisk() async {
    try {
      final file = await _stateFile();
      final payload = jsonEncode({
        'themeMode': _themeMode == ThemeMode.dark ? 'dark' : 'light',
        'recentByServer': _recentByServer,
        'watchHistory': _history.map((e) => e.toJson()).toList(),
        'favoriteStaffIds': _favoriteStaffIds.toList(),
      });
      await file.writeAsString(payload, flush: true);
    } catch (_) {}
  }

  Future<void> setThemeMode(ThemeMode mode) async {
    if (!_loaded) {
      _themeSetBeforeLoad = true;
    }
    _themeMode = mode == ThemeMode.dark ? ThemeMode.dark : ThemeMode.light;
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  List<String> recentSearchesFor(AppServer server) {
    return List.unmodifiable(_recentByServer[server.id] ?? const []);
  }

  Future<void> addRecentSearch(AppServer server, String query) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return;

    _clearedServersBeforeLoad.remove(server.id);
    final list = List<String>.of(_recentByServer[server.id] ?? const []);
    list.removeWhere((e) => e.toLowerCase() == trimmed.toLowerCase());
    list.insert(0, trimmed);
    if (list.length > 15) {
      list.removeRange(15, list.length);
    }
    _recentByServer[server.id] = list;
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  Future<void> clearRecentSearches(AppServer server) async {
    if (!_loaded) {
      _clearedServersBeforeLoad.add(server.id);
    }
    _recentByServer.remove(server.id);
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  List<WatchHistoryEntry> get watchHistory => List.unmodifiable(_history);

  Future<void> recordVideoHistory(
    MovieItem movie,
    AppServer server, {
    int season = 1,
    int episode = 1,
  }) async {
    if (movie.title.trim().isEmpty) return;
    final keyId = movie.id.isNotEmpty ? movie.id : movie.detailPath;
    if (keyId.isEmpty) return;

    _clearedHistoryBeforeLoad = false;
    final entry = WatchHistoryEntry(
      id: keyId,
      title: movie.title,
      serverId: server.id,
      coverUrl:
          movie.coverUrl.isNotEmpty ? movie.coverUrl : movie.backdropUrl,
      backdropUrl:
          movie.backdropUrl.isNotEmpty ? movie.backdropUrl : movie.coverUrl,
      detailPath: movie.detailPath,
      directUrl: movie.directUrl,
      description: movie.description,
      genre: movie.genre,
      country: movie.country,
      rating: movie.rating,
      releaseYear: movie.releaseYear,
      subjectType: movie.subjectType,
      isSeries: movie.isSeries,
      isShort: movie.isShortsContent,
      seasonNumber: season,
      episodeNumber: episode,
      isAudio: false,
      watchedAtMs: DateTime.now().millisecondsSinceEpoch,
    );

    _history.removeWhere(
      (h) => !h.isAudio && h.id == keyId && h.serverId == server.id,
    );
    _history.insert(0, entry);
    if (_history.length > 100) {
      _history.removeRange(100, _history.length);
    }
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  Future<void> recordAudioHistory(SaavnSongTrack track) async {
    if (track.title.trim().isEmpty) return;
    final keyId = track.id.isNotEmpty ? track.id : track.title;

    _clearedHistoryBeforeLoad = false;
    final entry = WatchHistoryEntry(
      id: keyId,
      title: track.title,
      serverId: AppServer.server6.id,
      coverUrl: track.imageUrl,
      backdropUrl: track.imageUrl,
      isAudio: true,
      subtitle: track.artist,
      encryptedMediaUrl: track.encryptedMediaUrl,
      streamUrl: track.streamUrl,
      durationSec: track.durationSec,
      watchedAtMs: DateTime.now().millisecondsSinceEpoch,
    );

    _history.removeWhere((h) => h.isAudio && h.id == keyId);
    _history.insert(0, entry);
    if (_history.length > 100) {
      _history.removeRange(100, _history.length);
    }
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  Future<void> removeHistoryEntry(WatchHistoryEntry entry) async {
    _history.removeWhere(
      (h) =>
          h.id == entry.id &&
          h.serverId == entry.serverId &&
          h.isAudio == entry.isAudio,
    );
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  Future<void> clearWatchHistory() async {
    if (!_loaded) {
      _clearedHistoryBeforeLoad = true;
    }
    _history.clear();
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  bool isFavoriteStaff(String staffId) {
    final trimmed = staffId.trim();
    if (trimmed.isEmpty) return false;
    return _favoriteStaffIds.contains(trimmed);
  }

  Future<void> toggleFavoriteStaff(String staffId) async {
    final trimmed = staffId.trim();
    if (trimmed.isEmpty) return;
    if (!_favoriteStaffIds.add(trimmed)) {
      _favoriteStaffIds.remove(trimmed);
    }
    _safeNotify();

    await ensureLoaded();
    await _writeToDisk();
  }

  Future<String?> readBffTabCacheJson(String tabId) async {
    final key = tabId.trim();
    if (key.isEmpty) return null;
    try {
      final dir = await _resolveDir();
      final file = File('${dir.path}/moviebox_bff_tab_$key.json');
      if (await file.exists()) {
        final raw = await file.readAsString();
        if (raw.trim().isNotEmpty) return raw;
      }
    } catch (_) {}
    return null;
  }

  Future<void> writeBffTabCacheJson(String tabId, String jsonStr) async {
    final key = tabId.trim();
    if (key.isEmpty || jsonStr.trim().isEmpty) return;
    try {
      final dir = await _resolveDir();
      if (!await dir.exists()) {
        await dir.create(recursive: true);
      }
      final file = File('${dir.path}/moviebox_bff_tab_$key.json');
      await file.writeAsString(jsonStr, flush: false);
    } catch (_) {}
  }
}
