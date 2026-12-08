import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class JioSaavnApiService {
  JioSaavnApiService._();

  static const List<String> _baseUrls = [
    'https://www.jiosaavn.com/api.php',
    'https://saavn.com/api.php',
    'https://www.saavn.com/api.php',
  ];

  static const List<String> _contexts = [
    'ctx=web6dot0&api_version=4',
    'ctx=android&api_version=4',
    'ctx=wap6dot0&api_version=4',
  ];

  static final http.Client _http = http.Client();
  static int _serverIdx = 0;
  static SaavnHomeData? _cachedHomeData;
  static DateTime? _homeCachedAt;
  static const Duration _homeCacheTtl = Duration(minutes: 5);

  static Future<String?> _executeWithFailover(
    String callQuery, {
    Duration timeout = const Duration(seconds: 5),
    int maxAttempts = 2,
  }) async {
    final attempts = maxAttempts.clamp(1, _baseUrls.length);
    for (var i = 0; i < attempts; i++) {
      final base = _baseUrls[(_serverIdx + i) % _baseUrls.length];
      final ctx = _contexts[(_serverIdx + i) % _contexts.length];
      final sep = callQuery.contains('?') ? '&' : '?';
      final hasCtx = callQuery.contains('ctx=');
      final hasFmt = callQuery.contains('_format=');
      final url =
          '$base$sep$callQuery${hasCtx ? '' : '&$ctx'}${hasFmt ? '' : '&_format=json&_marker=0'}';

      try {
        final resp = await _http.get(
          Uri.parse(url),
          headers: const {
            'User-Agent':
                'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36',
            'Accept': 'application/json, text/plain, */*',
            'Accept-Language': 'en-US,en;q=0.9,hi;q=0.8',
            'Cookie': 'L=hindi%2Cenglish; gdpr_acceptance=true; DL=english',
          },
        ).timeout(timeout);

        if (resp.statusCode == 200 &&
            resp.body.isNotEmpty &&
            !resp.body.contains('"error":"API_EXPIRED"')) {
          _serverIdx = (_serverIdx + i) % _baseUrls.length;
          return resp.body;
        }
      } catch (_) {}
    }
    return null;
  }

  static Future<SaavnHomeData> fetchHomeFeed({
    bool forceRefresh = false,
    void Function(SaavnHomeData partial)? onPartial,
  }) async {
    if (!forceRefresh &&
        _cachedHomeData != null &&
        _homeCachedAt != null &&
        !_cachedHomeData!.isEmpty &&
        DateTime.now().difference(_homeCachedAt!) < _homeCacheTtl) {
      return _cachedHomeData!;
    }
    try {
      final launchFuture = _executeWithFailover(
        '__call=webapi.getLaunchData&api_version=4&_format=json&_marker=0&ctx=web6dot0',
        timeout: const Duration(seconds: 6),
        maxAttempts: 2,
      );
      final chartsFuture = _executeWithFailover(
        '__call=content.getCharts&_format=json&_marker=0&ctx=web6dot0&api_version=4',
        timeout: const Duration(seconds: 5),
        maxAttempts: 1,
      );
      final albumsFuture = _executeWithFailover(
        '__call=content.getAlbums&_format=json&_marker=0&ctx=web6dot0&api_version=4&n=20&p=1',
        timeout: const Duration(seconds: 5),
        maxAttempts: 1,
      );
      final artistsFuture = _executeWithFailover(
        '__call=social.getTopArtists&_format=json&_marker=0&ctx=web6dot0&api_version=4',
        timeout: const Duration(seconds: 5),
        maxAttempts: 1,
      );

      final trendingNow = <SaavnMediaItem>[];
      final editorialPicks = <SaavnMediaItem>[];
      final newReleasesPopHindi = <SaavnMediaItem>[];
      final newTrendingAlbums = <SaavnMediaItem>[];
      final popHindiAlbums = <SaavnMediaItem>[];
      final topCharts = <SaavnMediaItem>[];
      final genresAndMoods = <SaavnMediaItem>[];
      final topArtists = <SaavnMediaItem>[];
      final freeHits = <SaavnMediaItem>[];
      final bestOf90s = <SaavnMediaItem>[];

      SaavnHomeData buildSnapshot() => SaavnHomeData(
            trendingNow: List<SaavnMediaItem>.of(trendingNow),
            editorialPicks: List<SaavnMediaItem>.of(editorialPicks),
            newReleasesPopHindi: List<SaavnMediaItem>.of(newReleasesPopHindi),
            newTrendingAlbums: List<SaavnMediaItem>.of(newTrendingAlbums),
            popHindiAlbums: List<SaavnMediaItem>.of(popHindiAlbums),
            topCharts: List<SaavnMediaItem>.of(topCharts),
            genresAndMoods: List<SaavnMediaItem>.of(genresAndMoods),
            topArtists: List<SaavnMediaItem>.of(topArtists),
            freeHits: List<SaavnMediaItem>.of(freeHits),
            bestOf90s: List<SaavnMediaItem>.of(bestOf90s),
          );

      final launchBody = await launchFuture;
      if (launchBody != null && launchBody.trim().startsWith('{')) {
        final root = jsonDecode(launchBody);
        if (root is Map<String, dynamic>) {
          _parseMediaArray(_extractArray(root, 'new_trending'), trendingNow);
          _parseMediaArray(
            _extractArray(root, 'top_playlists'),
            editorialPicks,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'new_albums'),
            newTrendingAlbums,
            defaultType: SaavnMediaType.album,
          );
          _parseMediaArray(
            _extractArray(root, 'charts'),
            topCharts,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'browse_discover'),
            genresAndMoods,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'artist_recos') ??
                _extractArray(root, 'top_artists'),
            topArtists,
            defaultType: SaavnMediaType.artist,
          );
          _parseMediaArray(
            _extractArray(root, 'tag_mixes'),
            genresAndMoods,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'radio') ??
                _extractArray(root, 'featured_stations'),
            genresAndMoods,
            defaultType: SaavnMediaType.playlist,
          );

          // Scan dynamic promo/module blocks by title and key without re-scanning static keys
          const staticRootKeys = {
            'new_trending',
            'top_playlists',
            'new_albums',
            'charts',
            'browse_discover',
            'artist_recos',
            'top_artists',
            'tag_mixes',
            'radio',
            'featured_stations',
            'modules',
            'global_config',
          };
          final scannedKeys = <String>{};
          final modules = root['modules'];
          void scanPromoList(dynamic container) {
            if (container is Map<String, dynamic>) {
              for (final entry in container.entries) {
                final val = entry.value;
                final keyLower = entry.key.toLowerCase();
                if (staticRootKeys.contains(keyLower) ||
                    !scannedKeys.add(keyLower)) {
                  continue;
                }
                final modTitle = val is Map<String, dynamic>
                    ? (val['title'] ?? '').toString().toLowerCase()
                    : '';
                final listData = val is List
                    ? val
                    : (val is Map<String, dynamic>
                        ? (val['data'] as List? ??
                            val['list'] as List? ??
                            val['items'] as List?)
                        : null);
                if (listData == null || listData.isEmpty) continue;

                final combined = '$keyLower $modTitle';
                if (combined.contains('90s') || combined.contains('retro')) {
                  _parseMediaArray(
                    listData,
                    bestOf90s,
                    defaultType: SaavnMediaType.playlist,
                  );
                } else if (combined.contains('free') ||
                    combined.contains('hits')) {
                  _parseMediaArray(
                    listData,
                    freeHits,
                    defaultType: SaavnMediaType.playlist,
                  );
                } else if (combined.contains('pop') &&
                    combined.contains('album')) {
                  _parseMediaArray(
                    listData,
                    popHindiAlbums,
                    defaultType: SaavnMediaType.album,
                  );
                } else if (combined.contains('pop') ||
                    combined.contains('new release')) {
                  _parseMediaArray(
                    listData,
                    newReleasesPopHindi,
                    defaultType: SaavnMediaType.song,
                  );
                } else if (combined.contains('artist')) {
                  _parseMediaArray(
                    listData,
                    topArtists,
                    defaultType: SaavnMediaType.artist,
                  );
                } else if (combined.contains('genre') ||
                    combined.contains('mood') ||
                    combined.contains('discover')) {
                  _parseMediaArray(
                    listData,
                    genresAndMoods,
                    defaultType: SaavnMediaType.playlist,
                  );
                } else if (combined.contains('editorial') ||
                    combined.contains('pick') ||
                    combined.contains('playlist')) {
                  _parseMediaArray(
                    listData,
                    editorialPicks,
                    defaultType: SaavnMediaType.playlist,
                  );
                } else if (combined.contains('chart')) {
                  _parseMediaArray(
                    listData,
                    topCharts,
                    defaultType: SaavnMediaType.playlist,
                  );
                } else if (combined.contains('album')) {
                  _parseMediaArray(
                    listData,
                    newTrendingAlbums,
                    defaultType: SaavnMediaType.album,
                  );
                }
              }
            }
          }

          scanPromoList(modules);
          scanPromoList(root);
        }
      }

      final earlySnapshot = buildSnapshot();
      if (!earlySnapshot.isEmpty) {
        onPartial?.call(earlySnapshot);
      }

      final secondary = await Future.wait([
        chartsFuture,
        albumsFuture,
        artistsFuture,
      ]).timeout(
        const Duration(seconds: 6),
        onTimeout: () => <String?>[null, null, null],
      );
      final chartsBody = secondary[0];
      final albumsBody = secondary[1];
      final artistsBody = secondary[2];

      if (chartsBody != null && chartsBody.isNotEmpty) {
        final decoded = jsonDecode(chartsBody);
        List<dynamic>? arr;
        if (decoded is List) {
          arr = decoded;
        } else if (decoded is Map<String, dynamic>) {
          arr = decoded['data'] as List? ??
              decoded['charts'] as List? ??
              decoded['list'] as List?;
        }
        _parseMediaArray(
          arr,
          topCharts,
          defaultType: SaavnMediaType.playlist,
        );
      }

      if (albumsBody != null && albumsBody.isNotEmpty) {
        final decoded = jsonDecode(albumsBody);
        List<dynamic>? arr;
        if (decoded is List) {
          arr = decoded;
        } else if (decoded is Map<String, dynamic>) {
          arr = decoded['data'] as List? ??
              decoded['albums'] as List? ??
              decoded['list'] as List?;
        }
        _parseMediaArray(
          arr,
          newTrendingAlbums,
          defaultType: SaavnMediaType.album,
        );
      }

      if (artistsBody != null && artistsBody.isNotEmpty) {
        final decoded = jsonDecode(artistsBody);
        List<dynamic>? arr;
        if (decoded is List) {
          arr = decoded;
        } else if (decoded is Map<String, dynamic>) {
          arr = decoded['top_artists'] as List? ??
              decoded['data'] as List? ??
              decoded['artists'] as List?;
        }
        _parseMediaArray(
          arr,
          topArtists,
          defaultType: SaavnMediaType.artist,
        );
      }

      // Parallel topic fill for missing curated Hindi/90s/Artist/Genre sections
      final missingFetches = <Future<void>>[
        if (trendingNow.isEmpty)
          searchSongs('Trending Hindi', limit: 15).then((tracks) {
            for (final t in tracks) {
              trendingNow.add(
                SaavnMediaItem(
                  id: t.id,
                  title: t.title,
                  subtitle: t.artist,
                  imageUrl: t.imageUrl,
                  type: SaavnMediaType.song,
                  language: t.language,
                  encryptedMediaUrl: t.encryptedMediaUrl,
                  durationSec: t.durationSec,
                ),
              );
            }
          }),
        if (editorialPicks.isEmpty)
          searchPlaylists('Bollywood Hits', limit: 15).then(editorialPicks.addAll),
        if (newReleasesPopHindi.isEmpty)
          searchSongs('Pop Hindi', limit: 15).then((tracks) {
            for (final t in tracks) {
              newReleasesPopHindi.add(
                SaavnMediaItem(
                  id: t.id,
                  title: t.title,
                  subtitle: t.artist,
                  imageUrl: t.imageUrl,
                  type: SaavnMediaType.song,
                  language: t.language,
                  encryptedMediaUrl: t.encryptedMediaUrl,
                  durationSec: t.durationSec,
                ),
              );
            }
          }),
        if (newTrendingAlbums.isEmpty)
          searchAlbums('Hindi', limit: 15).then(newTrendingAlbums.addAll),
        if (popHindiAlbums.isEmpty)
          searchAlbums('Pop Hindi', limit: 15).then(popHindiAlbums.addAll),
        if (topCharts.isEmpty)
          searchPlaylists('Top Charts', limit: 15).then(topCharts.addAll),
        if (topArtists.isEmpty)
          searchArtists('Hindi', limit: 15).then(topArtists.addAll),
        if (freeHits.isEmpty)
          searchPlaylists('Hindi Hits', limit: 15).then(freeHits.addAll),
        if (bestOf90s.isEmpty)
          searchPlaylists('90s Hindi', limit: 15).then(bestOf90s.addAll),
        if (genresAndMoods.length < 4)
          searchPlaylists('Hindi Mood', limit: 15).then((list) {
            for (final item in list) {
              if (!genresAndMoods.any(
                (e) =>
                    (item.id.isNotEmpty && e.id == item.id) ||
                    e.title.toLowerCase() == item.title.toLowerCase(),
              )) {
                genresAndMoods.add(item);
              }
            }
          }),
      ];
      if (missingFetches.isNotEmpty) {
        await Future.wait(missingFetches).timeout(
          const Duration(seconds: 6),
          onTimeout: () => const <void>[],
        );
      }

      final finalData = buildSnapshot();
      if (!finalData.isEmpty) {
        _cachedHomeData = finalData;
        _homeCachedAt = DateTime.now();
        onPartial?.call(finalData);
      }
      return finalData;
    } catch (_) {
      return _cachedHomeData ?? const SaavnHomeData();
    }
  }

  static Future<List<SaavnSongTrack>> searchSongs(
    String query, {
    int page = 1,
    int limit = 30,
  }) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return [];
    final encoded = Uri.encodeQueryComponent(trimmed);
    final body = await _executeWithFailover(
      '__call=search.getResults&q=$encoded&p=$page&n=$limit',
    );
    if (body == null || body.isEmpty) return [];
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final results = root['results'];
      if (results is! List) return [];
      final out = <SaavnSongTrack>[];
      for (final raw in results) {
        if (raw is Map<String, dynamic>) {
          final track = _parseSongObject(raw);
          if (!isJunkSampleTrack(track) &&
              (track.streamUrl.isNotEmpty ||
                  track.encryptedMediaUrl.isNotEmpty)) {
            out.add(track);
          }
        }
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<List<SaavnMediaItem>> searchAlbums(
    String query, {
    int page = 1,
    int limit = 20,
  }) =>
      _searchTypedEntities(
        callName: 'search.getAlbumResults',
        query: query,
        page: page,
        limit: limit,
        type: SaavnMediaType.album,
      );

  static Future<List<SaavnMediaItem>> searchPlaylists(
    String query, {
    int page = 1,
    int limit = 20,
  }) =>
      _searchTypedEntities(
        callName: 'search.getPlaylistResults',
        query: query,
        page: page,
        limit: limit,
        type: SaavnMediaType.playlist,
      );

  static Future<List<SaavnMediaItem>> searchArtists(
    String query, {
    int page = 1,
    int limit = 20,
  }) =>
      _searchTypedEntities(
        callName: 'search.getArtistResults',
        query: query,
        page: page,
        limit: limit,
        type: SaavnMediaType.artist,
      );

  static Future<List<SaavnMediaItem>> _searchTypedEntities({
    required String callName,
    required String query,
    required int page,
    required int limit,
    required SaavnMediaType type,
  }) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return [];
    final encoded = Uri.encodeQueryComponent(trimmed);
    final body = await _executeWithFailover(
      '__call=$callName&q=$encoded&p=$page&n=$limit',
    );
    if (body == null || body.isEmpty) return [];
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final results = root['results'];
      if (results is! List) return [];
      final out = <SaavnMediaItem>[];
      _parseMediaArray(results, out, defaultType: type);
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<List<SaavnSongTrack>> getAlbumDetails(String albumId) async {
    final cleanId = albumId.trim();
    if (cleanId.isEmpty) return [];
    final body = await _executeWithFailover(
      '__call=content.getAlbumDetails&albumid=${Uri.encodeQueryComponent(cleanId)}',
    );
    return _parseTracklistBody(body);
  }

  static Future<List<SaavnSongTrack>> getPlaylistDetails(
    String listId, {
    int page = 1,
    int limit = 50,
  }) async {
    final cleanId = listId.trim();
    if (cleanId.isEmpty) return [];
    final body = await _executeWithFailover(
      '__call=playlist.getDetails&listid=${Uri.encodeQueryComponent(cleanId)}&p=$page&n=$limit',
    );
    return _parseTracklistBody(body);
  }

  static Future<List<SaavnSongTrack>> getArtistDetails(
    String artistId, {
    int page = 1,
    int limit = 40,
  }) async {
    final cleanId = artistId.trim();
    if (cleanId.isEmpty) return [];
    final body = await _executeWithFailover(
      '__call=artist.getArtistPageDetails&artistId=${Uri.encodeQueryComponent(cleanId)}&n_song=$limit&page=${page - 1}',
    );
    if (body == null || body.isEmpty) return [];
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final topSongs = root['topSongs'];
      final List<dynamic>? arr;
      if (topSongs is List) {
        arr = topSongs;
      } else if (topSongs is Map<String, dynamic>) {
        arr = topSongs['songs'] as List? ?? topSongs['list'] as List?;
      } else {
        arr = root['songs'] as List? ?? root['list'] as List?;
      }
      if (arr == null) return [];
      final out = <SaavnSongTrack>[];
      for (final raw in arr) {
        if (raw is Map<String, dynamic>) {
          final track = _parseSongObject(raw);
          if (!isJunkSampleTrack(track) &&
              (track.streamUrl.isNotEmpty ||
                  track.encryptedMediaUrl.isNotEmpty)) {
            out.add(track);
          }
        }
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<List<SaavnSongTrack>> fetchCollectionTracksPage(
    SaavnMediaItem item, {
    required int page,
    int limit = 20,
  }) async {
    if (page <= 1) {
      return resolveTracksForMediaItem(item);
    }
    if (item.isRadioOrStation) {
      final radioMore = await getRadioStationTracks(item, k: limit);
      if (radioMore.isNotEmpty) return radioMore;
      final query = item.language.isNotEmpty
          ? '${item.title} ${item.language}'
          : item.title;
      return searchSongs(query, page: page, limit: limit);
    }
    if (item.type == SaavnMediaType.playlist) {
      final list = await getPlaylistDetails(item.id, page: page, limit: limit);
      if (list.isNotEmpty) return list;
      return searchSongs(item.title, page: page, limit: limit);
    }
    if (item.type == SaavnMediaType.artist) {
      final fromArtist = await getArtistDetails(
        item.id,
        page: page,
        limit: limit,
      );
      if (fromArtist.isNotEmpty) return fromArtist;
      return searchSongs(item.title, page: page - 1, limit: limit);
    }
    if (item.type == SaavnMediaType.song) {
      return [];
    }
    return [];
  }

  static Future<List<MovieItem>> fetchSectionPage(
    String sectionTitle, {
    required int page,
    int limit = 20,
  }) async {
    final lower = sectionTitle.toLowerCase();
    if (lower.contains('new & trending albums') ||
        lower == 'new & trending albums') {
      final body = await _executeWithFailover(
        '__call=content.getAlbums&_format=json&_marker=0&ctx=web6dot0&api_version=4&n=$limit&p=$page',
      );
      if (body != null && body.isNotEmpty) {
        try {
          final decoded = jsonDecode(body);
          List<dynamic>? arr;
          if (decoded is List) {
            arr = decoded;
          } else if (decoded is Map<String, dynamic>) {
            arr = decoded['data'] as List? ??
                decoded['albums'] as List? ??
                decoded['list'] as List?;
          }
          final out = <SaavnMediaItem>[];
          _parseMediaArray(
            arr,
            out,
            defaultType: SaavnMediaType.album,
          );
          if (out.isNotEmpty) {
            return out.map((e) => e.toMovieItem()).toList();
          }
        } catch (_) {}
      }
      final fallback = await searchAlbums(
        'Trending Hindi',
        page: page,
        limit: limit,
      );
      return fallback.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('pop hindi albums')) {
      final list = await searchAlbums('Pop Hindi', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('new releases')) {
      final tracks = await searchSongs('Pop Hindi', page: page, limit: limit);
      return tracks.map((t) => t.toMovieItem()).toList();
    }
    if (lower.contains('trending now')) {
      final tracks =
          await searchSongs('Trending Hindi', page: page, limit: limit);
      return tracks.map((t) => t.toMovieItem()).toList();
    }
    if (lower.contains('editorial')) {
      final list = await searchPlaylists('Bollywood', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('top charts')) {
      final list =
          await searchPlaylists('Top Charts', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('genre') || lower.contains('mood')) {
      final list = await searchPlaylists('Mood', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('artist')) {
      final list = await searchArtists('Hindi', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('free hits')) {
      final list =
          await searchPlaylists('Hindi Hits', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    if (lower.contains('90s')) {
      final list = await searchPlaylists('90s Hindi', page: page, limit: limit);
      return list.map((e) => e.toMovieItem()).toList();
    }
    final fallback = await searchSongs(sectionTitle, page: page, limit: limit);
    return fallback.map((t) => t.toMovieItem()).toList();
  }

  static Future<SaavnSongTrack?> getSongDetails(String songId) async {
    final cleanId = songId.trim();
    if (cleanId.isEmpty) return null;
    final body = await _executeWithFailover(
      '__call=song.getDetails&pids=${Uri.encodeQueryComponent(cleanId)}&cc=in',
    );
    if (body == null || body.isEmpty) return null;
    try {
      final root = jsonDecode(body);
      if (root is Map<String, dynamic>) {
        final direct = root[cleanId];
        if (direct is Map<String, dynamic>) {
          final track = _parseSongObject(direct);
          return isJunkSampleTrack(track) ? null : track;
        }
        final songs = root['songs'];
        if (songs is List &&
            songs.isNotEmpty &&
            songs.first is Map<String, dynamic>) {
          final track = _parseSongObject(songs.first as Map<String, dynamic>);
          return isJunkSampleTrack(track) ? null : track;
        }
      }
    } catch (_) {}
    return null;
  }

  @visibleForTesting
  static bool isJunkSampleTrack(SaavnSongTrack track) {
    final titleLower = track.title.trim().toLowerCase();
    if (titleLower.isEmpty) return true;
    return titleLower == 'this is a sample track' ||
        titleLower.startsWith('this is a sample tr') ||
        titleLower == 'sample track' ||
        titleLower == 'test track';
  }

  static bool _isJunkMediaTitle(String rawTitle) {
    final lower = rawTitle.trim().toLowerCase();
    return lower.isEmpty ||
        lower == 'this is a sample track' ||
        lower.startsWith('this is a sample tr') ||
        lower == 'sample track' ||
        lower == 'test track';
  }

  @visibleForTesting
  static List<SaavnSongTrack> parseWebRadioSongsBody(String? body) {
    if (body == null || body.isEmpty) return [];
    try {
      final decoded = jsonDecode(body);
      final out = <SaavnSongTrack>[];

      void tryAddRaw(dynamic raw) {
        if (raw is! Map<String, dynamic>) return;
        final nested = raw['song'] is Map<String, dynamic>
            ? raw['song'] as Map<String, dynamic>
            : raw;
        final track = _parseSongObject(nested);
        if (!isJunkSampleTrack(track) &&
            (track.streamUrl.isNotEmpty ||
                track.encryptedMediaUrl.isNotEmpty)) {
          out.add(track);
        }
      }

      if (decoded is List) {
        for (final entry in decoded) {
          tryAddRaw(entry);
        }
        return out;
      }

      if (decoded is Map<String, dynamic>) {
        final directList = decoded['songs'] ?? decoded['list'];
        if (directList is List) {
          for (final entry in directList) {
            tryAddRaw(entry);
          }
          if (out.isNotEmpty) return out;
        }
        for (final entry in decoded.entries) {
          if (entry.key == 'stationid' || entry.key == 'error') continue;
          tryAddRaw(entry.value);
        }
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<List<SaavnSongTrack>> getRadioStationTracks(
    SaavnMediaItem item, {
    int k = 25,
  }) async {
    final lang = item.language.trim().isNotEmpty
        ? item.language.trim().toLowerCase()
        : 'hindi';
    final nameCandidates = <String>[
      if (item.stationQuery.trim().isNotEmpty) item.stationQuery.trim(),
      if (item.title.trim().isNotEmpty) item.title.trim(),
    ];

    String stationId = '';
    for (final name in nameCandidates) {
      final qName = Uri.encodeQueryComponent(name);
      final qLang = Uri.encodeQueryComponent(lang);
      final createBody = await _executeWithFailover(
        '__call=webradio.createFeaturedStation&language=$qLang&name=$qName&pid=&query=$qName&mode=&artistid=',
      );
      if (createBody != null && createBody.isNotEmpty) {
        try {
          final root = jsonDecode(createBody);
          if (root is Map<String, dynamic>) {
            final sid = (root['stationid'] ?? '').toString().trim();
            if (sid.isNotEmpty) {
              stationId = sid;
              break;
            }
          }
        } catch (_) {}
      }
    }

    if (stationId.isEmpty &&
        item.id.trim().isNotEmpty &&
        !item.id.startsWith('http')) {
      final entityBody = await _executeWithFailover(
        '__call=webradio.createEntityStation&entity_id=${Uri.encodeQueryComponent(item.id.trim())}&entity_type=queue&language=${Uri.encodeQueryComponent(lang)}',
      );
      if (entityBody != null && entityBody.isNotEmpty) {
        try {
          final root = jsonDecode(entityBody);
          if (root is Map<String, dynamic>) {
            final sid = (root['stationid'] ?? '').toString().trim();
            if (sid.isNotEmpty) stationId = sid;
          }
        } catch (_) {}
      }
    }

    if (stationId.isEmpty) return [];
    final songsBody = await _executeWithFailover(
      '__call=webradio.getSong&stationid=${Uri.encodeQueryComponent(stationId)}&k=$k&next=1',
    );
    return parseWebRadioSongsBody(songsBody);
  }

  static Future<List<SaavnSongTrack>> getDetailsFromPermaUrl(
    String permaUrl,
  ) async {
    final raw = permaUrl.trim();
    if (raw.isEmpty || !raw.contains('http')) return [];
    final uri = Uri.tryParse(raw);
    if (uri == null || uri.pathSegments.isEmpty) return [];
    final segments = uri.pathSegments.where((s) => s.isNotEmpty).toList();
    if (segments.isEmpty) return [];
    final token = segments.last.trim();
    if (token.isEmpty) return [];

    final lowerPath = uri.path.toLowerCase();
    final candidateTypes = <String>[
      if (lowerPath.contains('/album/')) 'album',
      if (lowerPath.contains('/playlist/') || lowerPath.contains('/featured/'))
        'playlist',
      if (lowerPath.contains('/mix/')) 'mix',
      if (lowerPath.contains('/channel/')) 'channel',
      if (lowerPath.contains('/artist/')) 'artist',
      if (lowerPath.contains('/song/')) 'song',
    ];
    if (candidateTypes.isEmpty) {
      candidateTypes.addAll(const ['playlist', 'album', 'mix', 'channel']);
    }

    for (final t in candidateTypes) {
      final body = await _executeWithFailover(
        '__call=webapi.get&token=${Uri.encodeQueryComponent(token)}&type=$t&includeMetaTags=0&n=40&p=1',
      );
      if (body == null || body.isEmpty) continue;
      final directTracks = _parseTracklistBody(body);
      if (directTracks.isNotEmpty) return directTracks;

      try {
        final root = jsonDecode(body);
        if (root is Map<String, dynamic>) {
          final songs = _parseRadioOrNestedTracks(root);
          if (songs.isNotEmpty) return songs;

          final nestedId =
              (root['listid'] ?? root['albumid'] ?? root['id'] ?? '')
                  .toString()
                  .trim();
          if (nestedId.isNotEmpty && !nestedId.startsWith('http')) {
            if (t == 'album') {
              final alb = await getAlbumDetails(nestedId);
              if (alb.isNotEmpty) return alb;
            } else {
              final pl = await getPlaylistDetails(nestedId);
              if (pl.isNotEmpty) return pl;
            }
          }

          // Channel / discover pages often list playlists instead of raw songs
          final rawList = root['list'] ?? root['data'] ?? root['playlists'];
          if (rawList is List) {
            for (final entry in rawList) {
              if (entry is Map<String, dynamic>) {
                final subId = (entry['id'] ?? entry['listid'] ?? '')
                    .toString()
                    .trim();
                if (subId.isNotEmpty && !subId.startsWith('http')) {
                  final subTracks = await getPlaylistDetails(subId, limit: 25);
                  if (subTracks.isNotEmpty) return subTracks;
                }
              }
            }
          }
        }
      } catch (_) {}
    }
    return [];
  }

  static List<SaavnSongTrack> _parseRadioOrNestedTracks(
    Map<String, dynamic> root,
  ) {
    final out = <SaavnSongTrack>[];
    for (final key in ['songs', 'topSongs', 'top_songs', 'list']) {
      final val = root[key];
      final list = val is List
          ? val
          : (val is Map<String, dynamic>
              ? (val['songs'] as List? ?? val['list'] as List?)
              : null);
      if (list != null) {
        for (final raw in list) {
          if (raw is Map<String, dynamic>) {
            final track = _parseSongObject(raw);
            if (!isJunkSampleTrack(track) &&
                (track.streamUrl.isNotEmpty ||
                    track.encryptedMediaUrl.isNotEmpty)) {
              out.add(track);
            }
          }
        }
      }
      if (out.isNotEmpty) return out;
    }
    return out;
  }

  static Future<List<SaavnSongTrack>> getChannelDetails(String channelId) async {
    final cleanId = channelId.trim();
    if (cleanId.isEmpty || cleanId.startsWith('http')) return [];
    final body = await _executeWithFailover(
      '__call=channel.getDetails&channel_id=${Uri.encodeQueryComponent(cleanId)}',
    );
    if (body == null || body.isEmpty) return [];
    final direct = _parseTracklistBody(body);
    if (direct.isNotEmpty) return direct;
    try {
      final root = jsonDecode(body);
      if (root is Map<String, dynamic>) {
        final nested = _parseRadioOrNestedTracks(root);
        if (nested.isNotEmpty) return nested;
        final pls = root['playlists'] ?? root['data'] ?? root['top_playlists'];
        if (pls is List) {
          for (final entry in pls) {
            if (entry is Map<String, dynamic>) {
              final pid =
                  (entry['id'] ?? entry['listid'] ?? '').toString().trim();
              if (pid.isNotEmpty) {
                final sub = await getPlaylistDetails(pid, limit: 25);
                if (sub.isNotEmpty) return sub;
              }
            }
          }
        }
      }
    } catch (_) {}
    return [];
  }

  static Future<List<SaavnSongTrack>> resolveTracksForMediaItem(
    SaavnMediaItem item,
  ) async {
    if (item.encryptedMediaUrl.isNotEmpty) {
      final url = decryptMediaUrl(item.encryptedMediaUrl) ?? '';
      if (url.isNotEmpty) {
        final direct = SaavnSongTrack(
          id: item.id,
          title: item.title,
          artist: item.subtitle,
          durationSec: item.durationSec,
          imageUrl: item.imageUrl,
          encryptedMediaUrl: item.encryptedMediaUrl,
          streamUrl: url,
          language: item.language,
        );
        if (!isJunkSampleTrack(direct)) return [direct];
      }
    }

    if (item.isRadioOrStation) {
      final radioTracks = await getRadioStationTracks(item);
      if (radioTracks.isNotEmpty) return radioTracks;
      if (item.permaUrl.isNotEmpty) {
        final viaPerma = await getDetailsFromPermaUrl(item.permaUrl);
        if (viaPerma.isNotEmpty) return viaPerma;
      }
    }

    if (item.rawType == 'channel') {
      final chTracks = await getChannelDetails(item.id);
      if (chTracks.isNotEmpty) return chTracks;
    }

    if (item.type == SaavnMediaType.album) {
      final tracks = await getAlbumDetails(item.id);
      if (tracks.isNotEmpty) return tracks;
    }
    if (item.type == SaavnMediaType.playlist) {
      final tracks = await getPlaylistDetails(item.id);
      if (tracks.isNotEmpty) return tracks;
    }
    if (item.type == SaavnMediaType.artist) {
      final tracks = await getArtistDetails(item.id);
      if (tracks.isNotEmpty) return tracks;
    }

    if (item.permaUrl.isNotEmpty) {
      final viaPerma = await getDetailsFromPermaUrl(item.permaUrl);
      if (viaPerma.isNotEmpty) return viaPerma;
    }

    if (item.type == SaavnMediaType.song) {
      final single = await getSongDetails(item.id);
      if (single != null && single.streamUrl.isNotEmpty) {
        return [single];
      }
    }

    final fallbackAlbum = await getAlbumDetails(item.id);
    if (fallbackAlbum.isNotEmpty) return fallbackAlbum;
    final fallbackPlaylist = await getPlaylistDetails(item.id);
    if (fallbackPlaylist.isNotEmpty) return fallbackPlaylist;
    final fallbackArtist = await getArtistDetails(item.id);
    if (fallbackArtist.isNotEmpty) return fallbackArtist;

    // Collection fallback: search matching playlists before falling back to song search
    if (item.type != SaavnMediaType.song) {
      final matchedPlaylists = await searchPlaylists(item.title, limit: 4);
      for (final pl in matchedPlaylists) {
        final plTracks = await getPlaylistDetails(pl.id, limit: 25);
        if (plTracks.isNotEmpty) return plTracks;
      }
      if (item.type == SaavnMediaType.album) {
        final matchedAlbums = await searchAlbums(item.title, limit: 3);
        for (final alb in matchedAlbums) {
          final albTracks = await getAlbumDetails(alb.id);
          if (albTracks.isNotEmpty) return albTracks;
        }
      }
    }

    final directSongs = await searchSongs(item.title, limit: 20);
    if (directSongs.isNotEmpty) return directSongs;

    if (item.language.trim().isNotEmpty) {
      final langSongs = await searchSongs(
        '${item.title} ${item.language.trim()}',
        limit: 20,
      );
      if (langSongs.isNotEmpty) return langSongs;
    }

    final words = item.title
        .trim()
        .split(RegExp(r'\s+'))
        .where((w) => w.isNotEmpty)
        .toList();
    if (words.length > 1) {
      return searchSongs(words.take(2).join(' '), limit: 20);
    }
    return [];
  }

  static Future<String?> fetchLyrics(
    String songId, {
    String title = '',
    String artist = '',
    String album = '',
    int durationSec = 0,
  }) async {
    final cleanId = songId.trim();
    if (cleanId.isNotEmpty) {
      final body = await _executeWithFailover(
        '__call=lyrics.getLyrics&lyrics_id=${Uri.encodeQueryComponent(cleanId)}',
      );
      if (body != null && body.isNotEmpty) {
        try {
          final root = jsonDecode(body);
          if (root is Map<String, dynamic>) {
            final cleaned = _cleanLyricsMarkup((root['lyrics'] ?? '').toString());
            if (cleaned.isNotEmpty) return cleaned;
          }
        } catch (_) {}
      }

      // Check song.getDetails for snippet or canonical title/artist fallback
      final detailsBody = await _executeWithFailover(
        '__call=song.getDetails&pids=${Uri.encodeQueryComponent(cleanId)}&cc=in',
      );
      if (detailsBody != null && detailsBody.isNotEmpty) {
        try {
          final root = jsonDecode(detailsBody);
          if (root is Map<String, dynamic>) {
            final songObj = root[cleanId] is Map<String, dynamic>
                ? root[cleanId] as Map<String, dynamic>
                : (root['songs'] is List && (root['songs'] as List).isNotEmpty
                    ? (root['songs'] as List).first as Map<String, dynamic>?
                    : null);
            if (songObj != null) {
              final more = songObj['more_info'] is Map<String, dynamic>
                  ? songObj['more_info'] as Map<String, dynamic>
                  : null;
              final snippet = _cleanLyricsMarkup(
                (more?['lyrics_snippet'] ?? songObj['lyrics_snippet'] ?? '')
                    .toString(),
              );
              if (title.trim().isEmpty) {
                title = _cleanText(
                  (songObj['title'] ?? songObj['song'] ?? '').toString(),
                );
              }
              if (artist.trim().isEmpty) {
                artist = _parseSongObject(songObj).artist;
              }
              if (album.trim().isEmpty) {
                album = _cleanText(
                  (more?['album'] ?? songObj['album'] ?? '').toString(),
                );
              }
              if (durationSec <= 0) {
                durationSec = int.tryParse(
                      (more?['duration'] ?? songObj['duration'] ?? '0')
                          .toString(),
                    ) ??
                    0;
              }
              // Try lrclib first for full lyrics before returning short snippet
              final lrclib = await _fetchFromLrclib(
                title: title,
                artist: artist,
                album: album,
                durationSec: durationSec,
              );
              if (lrclib != null && lrclib.isNotEmpty) return lrclib;
              if (snippet.isNotEmpty) return snippet;
            }
          }
        } catch (_) {}
      }
    }

    if (title.trim().isNotEmpty) {
      final lrclib = await _fetchFromLrclib(
        title: title,
        artist: artist,
        album: album,
        durationSec: durationSec,
      );
      if (lrclib != null && lrclib.isNotEmpty) return lrclib;
    }
    return null;
  }

  static String _cleanLyricsMarkup(String raw) {
    if (raw.trim().isEmpty) return '';
    final withNewlines = raw.replaceAll(
      RegExp(r'<br\s*/?>', caseSensitive: false),
      '\n',
    );
    return withNewlines
        .replaceAll('&quot;', '"')
        .replaceAll('&amp;', '&')
        .replaceAll('&#039;', "'")
        .replaceAll('&lt;', '<')
        .replaceAll('&gt;', '>')
        .replaceAll('&nbsp;', ' ')
        .replaceAll(RegExp(r'<.*?>'), '')
        .replaceAll(RegExp(r'\r\n?'), '\n')
        .trim();
  }

  static String _normalizeSongTitleForLyrics(String rawTitle) {
    var t = rawTitle
        .replaceAll(RegExp(r'\([^)]*\)'), ' ')
        .replaceAll(RegExp(r'\[[^\]]*\]'), ' ')
        .replaceAll(
          RegExp(
            r'\b(feat\.?|ft\.?|from|lofi|slowed|reverb|remix|version|unplugged)\b.*$',
            caseSensitive: false,
          ),
          '',
        );
    if (t.contains(' - ')) {
      t = t.split(' - ').first;
    }
    return t.replaceAll(RegExp(r'\s+'), ' ').trim();
  }

  static Future<String?> _fetchFromLrclib({
    required String title,
    required String artist,
    String album = '',
    int durationSec = 0,
  }) async {
    final cleanTitle = _normalizeSongTitleForLyrics(title);
    if (cleanTitle.isEmpty) return null;
    final primaryArtist = artist.split(',').first.trim();

    Future<String?> queryGet(String track, String art) async {
      final params = <String, String>{
        'track_name': track,
        if (art.isNotEmpty) 'artist_name': art,
        if (album.trim().isNotEmpty) 'album_name': album.trim(),
        if (durationSec > 0) 'duration': '$durationSec',
      };
      final uri = Uri.https('lrclib.net', '/api/get', params);
      try {
        final resp = await _http
            .get(uri, headers: const {'User-Agent': 'MovieBoxApp/1.0'})
            .timeout(const Duration(seconds: 7));
        if (resp.statusCode == 200 && resp.body.isNotEmpty) {
          return parseLrclibLyrics(resp.body);
        }
      } catch (_) {}
      return null;
    }

    Future<String?> querySearch(String q, [String track = '', String art = '']) async {
      final params = <String, String>{
        if (q.isNotEmpty) 'q': q,
        if (track.isNotEmpty) 'track_name': track,
        if (art.isNotEmpty) 'artist_name': art,
      };
      final uri = Uri.https('lrclib.net', '/api/search', params);
      try {
        final resp = await _http
            .get(uri, headers: const {'User-Agent': 'MovieBoxApp/1.0'})
            .timeout(const Duration(seconds: 7));
        if (resp.statusCode == 200 && resp.body.isNotEmpty) {
          return parseLrclibLyrics(resp.body);
        }
      } catch (_) {}
      return null;
    }

    // Fast parallel lookup across exact get & search
    final results = await Future.wait([
      if (primaryArtist.isNotEmpty) queryGet(cleanTitle, primaryArtist),
      querySearch(
        primaryArtist.isNotEmpty ? '$cleanTitle $primaryArtist' : cleanTitle,
      ),
    ]);
    for (final r in results) {
      if (r != null && r.isNotEmpty) return r;
    }
    return querySearch('', cleanTitle);
  }

  @visibleForTesting
  static String? parseLrclibLyrics(String body) {
    try {
      final decoded = jsonDecode(body);
      Map<String, dynamic>? best;
      if (decoded is Map<String, dynamic>) {
        best = decoded;
      } else if (decoded is List && decoded.isNotEmpty) {
        for (final item in decoded) {
          if (item is Map<String, dynamic>) {
            final plain = (item['plainLyrics'] ?? '').toString().trim();
            final synced = (item['syncedLyrics'] ?? '').toString().trim();
            if (plain.isNotEmpty || synced.isNotEmpty) {
              best = item;
              break;
            }
          }
        }
      }
      if (best == null) return null;
      final plain = (best['plainLyrics'] ?? '').toString().trim();
      if (plain.isNotEmpty) return plain.replaceAll(RegExp(r'\r\n?'), '\n').trim();
      final synced = (best['syncedLyrics'] ?? '').toString().trim();
      if (synced.isNotEmpty) {
        final stripped = stripLrcTimestamps(synced);
        return stripped.isNotEmpty ? stripped : null;
      }
    } catch (_) {}
    return null;
  }

  @visibleForTesting
  static String stripLrcTimestamps(String raw) {
    if (raw.trim().isEmpty) return '';
    final out = <String>[];
    final tagReg = RegExp(r'^\[(?:ti|ar|al|au|length|by|offset|re|ve):[^\]]*\]$',
        caseSensitive: false);
    final tsReg = RegExp(r'\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\]');
    for (final line in raw.replaceAll(RegExp(r'\r\n?'), '\n').split('\n')) {
      final trimmed = line.trim();
      if (trimmed.isEmpty || tagReg.hasMatch(trimmed)) continue;
      final cleanLine = trimmed.replaceAll(tsReg, '').trim();
      if (cleanLine.isNotEmpty) out.add(cleanLine);
    }
    return out.join('\n').trim();
  }

  static Future<List<SaavnSongTrack>> fetchRelatedTracks(
    SaavnSongTrack track,
  ) async {
    final seedQuery = track.artist.isNotEmpty
        ? track.artist.split(',').first.trim()
        : track.title;
    if (seedQuery.isEmpty) return [];
    final results = await searchSongs(seedQuery, page: 1, limit: 25);
    return results.where((t) => t.id != track.id).toList();
  }

  static List<SaavnSongTrack> _parseTracklistBody(String? body) {
    if (body == null || body.isEmpty) return [];
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final arr = root['songs'] ?? root['list'];
      if (arr is! List) return [];
      final songs = <SaavnSongTrack>[];
      for (final raw in arr) {
        if (raw is Map<String, dynamic>) {
          final track = _parseSongObject(raw);
          if (!isJunkSampleTrack(track) &&
              (track.streamUrl.isNotEmpty ||
                  track.encryptedMediaUrl.isNotEmpty)) {
            songs.add(track);
          }
        }
      }
      return songs;
    } catch (_) {
      return [];
    }
  }

  static SaavnSongTrack _parseSongObject(Map<String, dynamic> obj) {
    final id = (obj['id'] ?? obj['songid'] ?? '').toString();
    final title = _cleanText((obj['title'] ?? obj['song'] ?? '').toString());
    final moreInfo = obj['more_info'] is Map<String, dynamic>
        ? obj['more_info'] as Map<String, dynamic>
        : null;

    var artistName = '';
    final artistMap = moreInfo?['artistMap'];
    if (artistMap is Map<String, dynamic>) {
      final prim = artistMap['primary_artists'];
      if (prim is List && prim.isNotEmpty) {
        final names = <String>[];
        for (final a in prim) {
          if (a is Map<String, dynamic>) {
            final n = (a['name'] ?? '').toString().trim();
            if (n.isNotEmpty) names.add(n);
          }
        }
        artistName = names.join(', ');
      }
    }
    if (artistName.isEmpty) {
      artistName = _cleanText(
        (moreInfo?['singers'] ??
                moreInfo?['music'] ??
                obj['primary_artists'] ??
                obj['singers'] ??
                obj['subtitle'] ??
                '')
            .toString(),
      );
    }

    final album =
        _cleanText((moreInfo?['album'] ?? obj['album'] ?? '').toString());
    final durStr =
        (moreInfo?['duration'] ?? obj['duration'] ?? '0').toString();
    final durSec = int.tryParse(durStr) ?? 0;

    final rawImg = (obj['image'] ?? moreInfo?['image'] ?? '').toString();
    final hdImg = rawImg
        .replaceAll('150x150', '500x500')
        .replaceAll('50x50', '500x500')
        .replaceFirst('http://', 'https://');

    final encrypted = (moreInfo?['encrypted_media_url'] ??
            obj['encrypted_media_url'] ??
            '')
        .toString()
        .trim();
    final decrypted = decryptMediaUrl(encrypted) ?? '';

    return SaavnSongTrack(
      id: id,
      title: title,
      artist: artistName,
      album: album,
      durationSec: durSec,
      imageUrl: hdImg,
      encryptedMediaUrl: encrypted,
      streamUrl: decrypted,
      language: _cleanText((obj['language'] ?? 'hindi').toString()),
    );
  }

  static List<dynamic>? _extractArray(Map<String, dynamic> root, String key) {
    final direct = root[key];
    if (direct is List) return direct;
    final modules = root['modules'];
    if (modules is Map<String, dynamic>) {
      final inMod = modules[key];
      if (inMod is List) return inMod;
      if (inMod is Map<String, dynamic>) {
        return inMod['data'] as List? ??
            inMod['list'] as List? ??
            inMod['items'] as List?;
      }
    }
    return null;
  }

  static void _parseMediaArray(
    List<dynamic>? arr,
    List<SaavnMediaItem> target, {
    SaavnMediaType? defaultType,
  }) {
    if (arr == null) return;
    for (final raw in arr) {
      if (raw is! Map<String, dynamic>) continue;
      final parsed = _parseMediaItem(raw, defaultType: defaultType);
      if (!_isJunkMediaTitle(parsed.title) &&
          !target.any((e) =>
              (parsed.id.isNotEmpty && e.id == parsed.id) ||
              e.title.toLowerCase() == parsed.title.toLowerCase())) {
        target.add(parsed);
      }
    }
  }

  static SaavnMediaItem _parseMediaItem(
    Map<String, dynamic> obj, {
    SaavnMediaType? defaultType,
  }) {
    final rawType = (obj['type'] ?? '').toString().toLowerCase().trim();
    final moreInfo = obj['more_info'] is Map<String, dynamic>
        ? obj['more_info'] as Map<String, dynamic>
        : null;
    final encrypted = (moreInfo?['encrypted_media_url'] ??
            obj['encrypted_media_url'] ??
            '')
        .toString()
        .trim();
    final permaUrl =
        (obj['perma_url'] ?? moreInfo?['perma_url'] ?? '').toString().trim();
    final stationQuery = _cleanText(
      (moreInfo?['query'] ??
              moreInfo?['featured_station_type'] ??
              obj['station_display_text'] ??
              '')
          .toString(),
    );

    SaavnMediaType type;
    if (encrypted.isNotEmpty || rawType == 'song' || rawType == 'track') {
      type = SaavnMediaType.song;
    } else if (rawType == 'album') {
      type = SaavnMediaType.album;
    } else if (rawType == 'playlist' ||
        rawType == 'chart' ||
        rawType == 'channel' ||
        rawType == 'mix' ||
        rawType.contains('radio') ||
        rawType == 'featured' ||
        rawType == 'station') {
      type = SaavnMediaType.playlist;
    } else if (rawType == 'artist') {
      type = SaavnMediaType.artist;
    } else {
      type = defaultType ?? SaavnMediaType.song;
    }

    final id = (obj['id'] ??
            obj['listid'] ??
            obj['songid'] ??
            obj['albumid'] ??
            obj['artistid'] ??
            obj['artistId'] ??
            moreInfo?['listid'] ??
            permaUrl)
        .toString()
        .trim();
    final title = _cleanText((obj['title'] ?? obj['name'] ?? '').toString());
    final subtitle = _cleanText(
      (obj['subtitle'] ??
              moreInfo?['subtitle'] ??
              moreInfo?['music'] ??
              moreInfo?['singers'] ??
              obj['header_desc'] ??
              '')
          .toString(),
    );
    final rawImg = (obj['image'] ?? moreInfo?['image'] ?? '').toString();
    final hdImg = rawImg
        .replaceAll('150x150', '500x500')
        .replaceAll('50x50', '500x500')
        .replaceFirst('http://', 'https://');
    final durStr =
        (moreInfo?['duration'] ?? obj['duration'] ?? '0').toString();
    final lang = _cleanText(
      (moreInfo?['language'] ?? obj['language'] ?? 'hindi').toString(),
    );

    return SaavnMediaItem(
      id: id,
      title: title,
      subtitle: subtitle,
      imageUrl: hdImg,
      type: type,
      language: lang.isNotEmpty ? lang : 'hindi',
      encryptedMediaUrl: encrypted,
      durationSec: int.tryParse(durStr) ?? 0,
      permaUrl: permaUrl,
      rawType: rawType,
      stationQuery: stationQuery,
    );
  }

  static String _cleanText(String input) {
    if (input.trim().isEmpty) return '';
    var s = input.trim();
    if (s == '{}' || s == '[]' || s == 'null') return '';
    if (s.startsWith('{') || s.startsWith('[')) return '';
    return s
        .replaceAll('&quot;', '"')
        .replaceAll('&amp;', '&')
        .replaceAll('&#039;', "'")
        .replaceAll('&lt;', '<')
        .replaceAll('&gt;', '>')
        .replaceAll('&nbsp;', ' ')
        .replaceAll(RegExp(r'<.*?>'), '')
        .replaceAll(RegExp(r'\s+'), ' ')
        .trim();
  }

  /// Decrypts JioSaavn DES/ECB/PKCS5Padding encrypted_media_url with key "38346591".
  static String? decryptMediaUrl(
    String encryptedUrl, {
    String bitrate = '320',
  }) {
    final trimmed = encryptedUrl.trim();
    if (trimmed.isEmpty) return null;
    try {
      final cipherBytes = base64Decode(trimmed.replaceAll(RegExp(r'\s+'), ''));
      if (cipherBytes.isEmpty || cipherBytes.length % 8 != 0) return null;
      final plainBytes = _DesEcb.decrypt(
        cipherBytes,
        Uint8List.fromList(utf8.encode('38346591')),
      );
      if (plainBytes == null) return null;
      var url = utf8.decode(plainBytes, allowMalformed: true).trim();
      url = url.replaceAll(RegExp(r'_\d+\.mp4'), '_$bitrate.mp4');
      url = url.replaceAll(RegExp(r'_\d+\.m4a'), '_$bitrate.m4a');
      if (url.startsWith('http://')) {
        url = url.replaceFirst('http://', 'https://');
      }
      return url;
    } catch (_) {
      return null;
    }
  }
}

class _DesEcb {
  _DesEcb._();

  static const List<int> _ip = [
    58, 50, 42, 34, 26, 18, 10, 2,
    60, 52, 44, 36, 28, 20, 12, 4,
    62, 54, 46, 38, 30, 22, 14, 6,
    64, 56, 48, 40, 32, 24, 16, 8,
    57, 49, 41, 33, 25, 17, 9, 1,
    59, 51, 43, 35, 27, 19, 11, 3,
    61, 53, 45, 37, 29, 21, 13, 5,
    63, 55, 47, 39, 31, 23, 15, 7,
  ];

  static const List<int> _fp = [
    40, 8, 48, 16, 56, 24, 64, 32,
    39, 7, 47, 15, 55, 23, 63, 31,
    38, 6, 46, 14, 54, 22, 62, 30,
    37, 5, 45, 13, 53, 21, 61, 29,
    36, 4, 44, 12, 52, 20, 60, 28,
    35, 3, 43, 11, 51, 19, 59, 27,
    34, 2, 42, 10, 50, 18, 58, 26,
    33, 1, 41, 9, 49, 17, 57, 25,
  ];

  static const List<int> _e = [
    32, 1, 2, 3, 4, 5,
    4, 5, 6, 7, 8, 9,
    8, 9, 10, 11, 12, 13,
    12, 13, 14, 15, 16, 17,
    16, 17, 18, 19, 20, 21,
    20, 21, 22, 23, 24, 25,
    24, 25, 26, 27, 28, 29,
    28, 29, 30, 31, 32, 1,
  ];

  static const List<int> _p = [
    16, 7, 20, 21, 29, 12, 28, 17,
    1, 15, 23, 26, 5, 18, 31, 10,
    2, 8, 24, 14, 32, 27, 3, 9,
    19, 13, 30, 6, 22, 11, 4, 25,
  ];

  static const List<int> _pc1 = [
    57, 49, 41, 33, 25, 17, 9,
    1, 58, 50, 42, 34, 26, 18,
    10, 2, 59, 51, 43, 35, 27,
    19, 11, 3, 60, 52, 44, 36,
    63, 55, 47, 39, 31, 23, 15,
    7, 62, 54, 46, 38, 30, 22,
    14, 6, 61, 53, 45, 37, 29,
    21, 13, 5, 28, 20, 12, 4,
  ];

  static const List<int> _pc2 = [
    14, 17, 11, 24, 1, 5,
    3, 28, 15, 6, 21, 10,
    23, 19, 12, 4, 26, 8,
    16, 7, 27, 20, 13, 2,
    41, 52, 31, 37, 47, 55,
    30, 40, 51, 45, 33, 48,
    44, 49, 39, 56, 34, 53,
    46, 42, 50, 36, 29, 32,
  ];

  static const List<int> _shifts = [
    1, 1, 2, 2, 2, 2, 2, 2, 1, 2, 2, 2, 2, 2, 2, 1,
  ];

  static const List<List<int>> _s = [
    [
      14, 4, 13, 1, 2, 15, 11, 8, 3, 10, 6, 12, 5, 9, 0, 7,
      0, 15, 7, 4, 14, 2, 13, 1, 10, 6, 12, 11, 9, 5, 3, 8,
      4, 1, 14, 8, 13, 6, 2, 11, 15, 12, 9, 7, 3, 10, 5, 0,
      15, 12, 8, 2, 4, 9, 1, 7, 5, 11, 3, 14, 10, 0, 6, 13,
    ],
    [
      15, 1, 8, 14, 6, 11, 3, 4, 9, 7, 2, 13, 12, 0, 5, 10,
      3, 13, 4, 7, 15, 2, 8, 14, 12, 0, 1, 10, 6, 9, 11, 5,
      0, 14, 7, 11, 10, 4, 13, 1, 5, 8, 12, 6, 9, 3, 2, 15,
      13, 8, 10, 1, 3, 15, 4, 2, 11, 6, 7, 12, 0, 5, 14, 9,
    ],
    [
      10, 0, 9, 14, 6, 3, 15, 5, 1, 13, 12, 7, 11, 4, 2, 8,
      13, 7, 0, 9, 3, 4, 6, 10, 2, 8, 5, 14, 12, 11, 15, 1,
      13, 6, 4, 9, 8, 15, 3, 0, 11, 1, 2, 12, 5, 10, 14, 7,
      1, 10, 13, 0, 6, 9, 8, 7, 4, 15, 14, 3, 11, 5, 2, 12,
    ],
    [
      7, 13, 14, 3, 0, 6, 9, 10, 1, 2, 8, 5, 11, 12, 4, 15,
      13, 8, 11, 5, 6, 15, 0, 3, 4, 7, 2, 12, 1, 10, 14, 9,
      10, 6, 9, 0, 12, 11, 7, 13, 15, 1, 3, 14, 5, 2, 8, 4,
      3, 15, 0, 6, 10, 1, 13, 8, 9, 4, 5, 11, 12, 7, 2, 14,
    ],
    [
      2, 12, 4, 1, 7, 10, 11, 6, 8, 5, 3, 15, 13, 0, 14, 9,
      14, 11, 2, 12, 4, 7, 13, 1, 5, 0, 15, 10, 3, 9, 8, 6,
      4, 2, 1, 11, 10, 13, 7, 8, 15, 9, 12, 5, 6, 3, 0, 14,
      11, 8, 12, 7, 1, 14, 2, 13, 6, 15, 0, 9, 10, 4, 5, 3,
    ],
    [
      12, 1, 10, 15, 9, 2, 6, 8, 0, 13, 3, 4, 14, 7, 5, 11,
      10, 15, 4, 2, 7, 12, 9, 5, 6, 1, 13, 14, 0, 11, 3, 8,
      9, 14, 15, 5, 2, 8, 12, 3, 7, 0, 4, 10, 1, 13, 11, 6,
      4, 3, 2, 12, 9, 5, 15, 10, 11, 14, 1, 7, 6, 0, 8, 13,
    ],
    [
      4, 11, 2, 14, 15, 0, 8, 13, 3, 12, 9, 7, 5, 10, 6, 1,
      13, 0, 11, 7, 4, 9, 1, 10, 14, 3, 5, 12, 2, 15, 8, 6,
      1, 4, 11, 13, 12, 3, 7, 14, 10, 15, 6, 8, 0, 5, 9, 2,
      6, 11, 13, 8, 1, 4, 10, 7, 9, 5, 0, 15, 14, 2, 3, 12,
    ],
    [
      13, 2, 8, 4, 6, 15, 11, 1, 10, 9, 3, 14, 5, 0, 12, 7,
      1, 15, 13, 8, 10, 3, 7, 4, 12, 5, 6, 11, 0, 14, 9, 2,
      7, 11, 4, 1, 9, 12, 14, 2, 0, 6, 10, 13, 15, 3, 5, 8,
      2, 1, 14, 7, 4, 10, 8, 13, 15, 12, 9, 0, 3, 5, 6, 11,
    ],
  ];

  static int _permute(int val, int inBits, List<int> table) {
    var out = 0;
    for (var i = 0; i < table.length; i++) {
      final bit = (val >> (inBits - table[i])) & 1;
      out = (out << 1) | bit;
    }
    return out;
  }

  static List<int> _generateSubkeys(Uint8List keyBytes) {
    var key64 = 0;
    for (var i = 0; i < 8; i++) {
      key64 = (key64 << 8) | (keyBytes[i] & 0xFF);
    }
    final cd = _permute(key64, 64, _pc1);
    var c = (cd >> 28) & 0x0FFFFFFF;
    var d = cd & 0x0FFFFFFF;
    final subkeys = List<int>.filled(16, 0);
    for (var round = 0; round < 16; round++) {
      final s = _shifts[round];
      c = ((c << s) | (c >> (28 - s))) & 0x0FFFFFFF;
      d = ((d << s) | (d >> (28 - s))) & 0x0FFFFFFF;
      subkeys[round] = _permute((c << 28) | d, 56, _pc2);
    }
    return subkeys;
  }

  static int _feistel(int r32, int subkey48) {
    final expanded = _permute(r32, 32, _e) ^ subkey48;
    var sOut = 0;
    for (var i = 0; i < 8; i++) {
      final chunk = (expanded >> (42 - i * 6)) & 0x3F;
      final row = ((chunk & 0x20) >> 4) | (chunk & 0x01);
      final col = (chunk >> 1) & 0x0F;
      sOut = (sOut << 4) | _s[i][row * 16 + col];
    }
    return _permute(sOut, 32, _p);
  }

  static int _decryptBlock(int block64, List<int> subkeys) {
    final permuted = _permute(block64, 64, _ip);
    var l = (permuted >> 32) & 0xFFFFFFFF;
    var r = permuted & 0xFFFFFFFF;
    for (var round = 15; round >= 0; round--) {
      final nextR = l ^ _feistel(r, subkeys[round]);
      l = r;
      r = nextR;
    }
    return _permute((r << 32) | l, 64, _fp);
  }

  static Uint8List? decrypt(Uint8List cipherBytes, Uint8List keyBytes) {
    if (keyBytes.length != 8 ||
        cipherBytes.isEmpty ||
        cipherBytes.length % 8 != 0) {
      return null;
    }
    final subkeys = _generateSubkeys(keyBytes);
    final out = Uint8List(cipherBytes.length);
    for (var offset = 0; offset < cipherBytes.length; offset += 8) {
      var block = 0;
      for (var i = 0; i < 8; i++) {
        block = (block << 8) | (cipherBytes[offset + i] & 0xFF);
      }
      final dec = _decryptBlock(block, subkeys);
      for (var i = 7; i >= 0; i--) {
        out[offset + i] = (dec >> ((7 - i) * 8)) & 0xFF;
      }
    }
    final padLen = out.last;
    if (padLen < 1 || padLen > 8 || padLen > out.length) return out;
    for (var i = out.length - padLen; i < out.length; i++) {
      if (out[i] != padLen) return out;
    }
    return Uint8List.sublistView(out, 0, out.length - padLen);
  }
}
