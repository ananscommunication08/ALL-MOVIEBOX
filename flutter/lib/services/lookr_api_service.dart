import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart' show visibleForTesting;
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import 'storytv_api_service.dart';

class LookrApiService {
  LookrApiService._();

  static const String _gogoBffBaseUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff';
  static const String _visitorLoginUrl = '$_gogoBffBaseUrl/user/visitor-login';
  static const String _recommendUrl = '$_gogoBffBaseUrl/recommend';
  static const String _suggestUrl = '$_gogoBffBaseUrl/subject/search-suggest';
  static const String _searchUrl = '$_gogoBffBaseUrl/subject/search/v3';
  static const String _h5DetailUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/detail';
  static const String _h5PlayUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play';

  static const String _defaultBearer =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs';
  static String _cachedBearer = _defaultBearer;
  static bool _hasRefreshedThisSession = false;
  static Future<String>? _refreshInFlight;

  static const String _clientInfo =
      '{"package_name":"com.wecloud.lookr","version_name":"3.0.16.0706.03","version_code":316,"os":"android","os_version":"14","install_ch":"google-play","device_id":"45fc9f58647307f975f5c2e70048a08e","install_store":"ps","gaid":"ad74fab5dc9bf1f9","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia/Kolkata","sp_code":"405872"}';

  /// CDN-safe playback headers for Lookr streams.
  /// bcdn.hakunaymatata.com returns HTTP 429 for Referer: fzmovienow.top / movieboxph.org
  /// and HTTP 428 for browser Chrome User-Agents.
  static const Map<String, String> videoHeaders = {
    'User-Agent': 'okhttp/4.12.0',
    'Accept': '*/*',
  };

  static const Duration _cacheTtl = Duration(minutes: 5);
  static final Map<String, List<MovieStream>> _streamCache = {};
  static final Map<String, DateTime> _streamCacheAt = {};
  static final Map<String, SubjectDetailResult> _subjectDetailCache = {};
  static final Map<String, DateTime> _subjectDetailCacheAt = {};
  static final Map<String, Map<String, List<MovieStream>>> _resourceIndexCache = {};
  static final Map<String, DateTime> _resourceIndexCacheAt = {};
  static final Map<String, Future<Map<String, List<MovieStream>>>>
      _resourceInFlight = {};

  static bool _isCacheFresh(DateTime? ts) =>
      ts != null && DateTime.now().difference(ts) < _cacheTtl;

  static const List<LookrCategory> categories = [
    LookrCategory(
      tagName: 'Movies',
      tagDisplayName: 'Movies',
      order: 1,
      subTags: [
        LookrSubTag(
            tagName: 'Popular Movies',
            tagDisplayName: 'Popular Movies',
            opId: '0'),
        LookrSubTag(
            tagName: 'Hollywood Movies',
            tagDisplayName: 'Hollywood Movies',
            opId: '4674513975244114264'),
        LookrSubTag(
            tagName: 'Bollywood Movies',
            tagDisplayName: 'Bollywood Movies',
            opId: '6017853301595819040'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Series',
      tagDisplayName: 'Series',
      order: 2,
      subTags: [
        LookrSubTag(
            tagName: 'Trending drama',
            tagDisplayName: 'Trending drama',
            opId: '0'),
        LookrSubTag(
            tagName: 'Indian Drama',
            tagDisplayName: 'Indian Drama',
            opId: '933386079317675808'),
        LookrSubTag(
            tagName: 'Western Drama',
            tagDisplayName: 'Western Drama',
            opId: '8398270291826328248'),
        LookrSubTag(
            tagName: 'Korean Drama',
            tagDisplayName: 'Korean Drama',
            opId: '4736632688541585768'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Anime',
      tagDisplayName: 'Anime',
      order: 3,
      subTags: [
        LookrSubTag(
            tagName: 'Trending Anime',
            tagDisplayName: 'Trending Anime',
            opId: '9019462595941650792'),
        LookrSubTag(
            tagName: 'Burning with Ardour',
            tagDisplayName: 'Burning with Ardour',
            opId: '4503689175828416400'),
        LookrSubTag(
            tagName: "Adventurers' Saga",
            tagDisplayName: "Adventurers' Saga",
            opId: '3134335833860375240'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Short TV',
      tagDisplayName: 'Short TV',
      order: 4,
      subTags: [],
    ),
  ];

  @visibleForTesting
  static String normalizeBearerToken(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return '';
    return trimmed.startsWith('Bearer ') ? trimmed : 'Bearer $trimmed';
  }

  static bool isJwtExpired(String bearerOrJwt, {int? nowSeconds}) {
    final raw = bearerOrJwt.replaceFirst(RegExp(r'^Bearer\s+'), '').trim();
    final parts = raw.split('.');
    if (parts.length < 2) return true;
    try {
      final normalized = base64Url.normalize(parts[1]);
      final payloadJson = utf8.decode(base64Url.decode(normalized));
      final map = jsonDecode(payloadJson);
      if (map is! Map<String, dynamic>) return true;
      final rawExp = map['exp'];
      final exp = rawExp is int
          ? rawExp
          : int.tryParse((rawExp ?? '').toString()) ?? 0;
      if (exp <= 0) return true;
      final now = nowSeconds ?? DateTime.now().millisecondsSinceEpoch ~/ 1000;
      return exp <= now + 60;
    } catch (_) {
      return true;
    }
  }

  static String currentBearerOrEmpty() {
    final current = _cachedBearer;
    return (current.isNotEmpty && !isJwtExpired(current)) ? current : '';
  }

  static void clearStreamCache() {
    _streamCache.clear();
    _streamCacheAt.clear();
    _resourceIndexCache.clear();
    _resourceIndexCacheAt.clear();
    _subjectDetailCache.clear();
    _subjectDetailCacheAt.clear();
  }

  static bool isPlaceholderOrDummyStream(
    String url, {
    int size = 0,
    int duration = 0,
  }) {
    final lower = url.trim().toLowerCase();
    if (lower.isEmpty) return true;
    return lower.contains('80da52722ee7de7a4303290af6783424.mp4') ||
        lower.contains('macdn.aoneroom.com/other/') ||
        (size == 824720 && duration >= 1 && duration <= 30);
  }

  static String generateClientToken() {
    final nowSec = DateTime.now().millisecondsSinceEpoch ~/ 1000;
    final reversed = nowSec.toString().split('').reversed.join();
    final digest = md5.convert(utf8.encode(reversed)).toString();
    return '$nowSec,$digest';
  }

  static String _optCleanString(
    Map<String, dynamic> map,
    String key, {
    String fallback = '',
  }) {
    final v = map[key];
    if (v == null) return fallback;
    final raw = v.toString().trim();
    if (raw.isEmpty || raw.toLowerCase() == 'null') return fallback;
    return raw;
  }

  static Future<String> refreshSessionToken({bool forceRefresh = true}) {
    if (forceRefresh) {
      _streamCache.clear();
      _streamCacheAt.clear();
      _resourceIndexCache.clear();
      _resourceIndexCacheAt.clear();
    }
    return ensureAuthBearer(forceRefresh: forceRefresh);
  }

  static Future<String> ensureAuthBearer({bool forceRefresh = false}) async {
    if (!forceRefresh &&
        _hasRefreshedThisSession &&
        _cachedBearer.isNotEmpty &&
        !isJwtExpired(_cachedBearer)) {
      return _cachedBearer;
    }
    final pending = _refreshInFlight;
    if (pending != null && !forceRefresh) return pending;

    final future = _fetchVisitorBearerToken().whenComplete(() {
      _refreshInFlight = null;
    });
    _refreshInFlight = future;
    return future;
  }

  static Future<String> _fetchVisitorBearerToken() async {
    try {
      final ts = DateTime.now().millisecondsSinceEpoch;
      final resp = await http
          .post(
            Uri.parse(_visitorLoginUrl),
            headers: {
              'User-Agent': 'okhttp/4.12.0',
              'Content-Type': 'application/json; charset=utf-8',
              'x-client-info': _clientInfo,
              'x-client-status': '0',
              'x-tr-signature': '$ts|2|',
            },
            body: '{}',
          )
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode == 200 && resp.bodyBytes.isNotEmpty) {
        final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
        if (root is Map<String, dynamic>) {
          final data = root['data'];
          if (data is Map<String, dynamic>) {
            final bearer = normalizeBearerToken((data['token'] ?? '').toString());
            if (bearer.isNotEmpty) {
              _cachedBearer = bearer;
              _hasRefreshedThisSession = true;
              _streamCache.clear();
              _streamCacheAt.clear();
              _resourceIndexCache.clear();
              _resourceIndexCacheAt.clear();
              return bearer;
            }
          }
        }
      }
    } catch (_) {
      // Keep current cached token as fallback if visitor-login fails temporarily
    }
    return _cachedBearer;
  }

  static Map<String, String> _gogoHeaders({String? bearer}) {
    final ts = DateTime.now().millisecondsSinceEpoch;
    return {
      'User-Agent': 'okhttp/4.12.0',
      'x-client-info': _clientInfo,
      'x-client-status': '0',
      'x-tr-signature': '$ts|2|',
      'authorization': bearer ?? _cachedBearer,
    };
  }

  static bool isAuthExpiredResponse(http.Response resp) {
    if (resp.statusCode == 401 || resp.statusCode == 403) return true;
    if (resp.statusCode < 200 || resp.statusCode >= 300) return false;
    if (resp.bodyBytes.isEmpty) return false;
    try {
      final sliceLen =
          resp.bodyBytes.length > 2048 ? 2048 : resp.bodyBytes.length;
      final text = _decodeBodyBytes(
        Uint8List.fromList(resp.bodyBytes.sublist(0, sliceLen)),
      );
      if (!text.trimLeft().startsWith('{')) return false;
      final fullText = resp.bodyBytes.length <= 2048
          ? text
          : _decodeBodyBytes(resp.bodyBytes);
      final decoded = jsonDecode(fullText);
      if (decoded is Map<String, dynamic>) {
        final rawCode = decoded['code'];
        final code = rawCode is int
            ? rawCode
            : int.tryParse((rawCode ?? '0').toString()) ?? 0;
        if (code == 0) return false;
        final msg = (decoded['message'] ?? '').toString().toLowerCase();
        return code == 401 ||
            code == 403 ||
            code == 40001 ||
            code == 40100 ||
            code == 40101 ||
            msg.contains('token') ||
            msg.contains('expired') ||
            msg.contains('unauthoriz') ||
            msg.contains('login');
      }
    } catch (_) {}
    return false;
  }

  static Future<http.Response> _getWithAuthRetry(
    Uri uri, {
    required Map<String, String> Function(String bearer) buildHeaders,
    Duration timeout = const Duration(seconds: 12),
  }) async {
    var bearer = await ensureAuthBearer();
    var resp = await http
        .get(uri, headers: buildHeaders(bearer))
        .timeout(timeout);
    if (isAuthExpiredResponse(resp)) {
      bearer = await ensureAuthBearer(forceRefresh: true);
      resp = await http
          .get(uri, headers: buildHeaders(bearer))
          .timeout(timeout);
    }
    return resp;
  }

  static Future<http.Response> _postWithAuthRetry(
    Uri uri, {
    required Map<String, String> Function(String bearer) buildHeaders,
    required String body,
    Duration timeout = const Duration(seconds: 12),
  }) async {
    var bearer = await ensureAuthBearer();
    var resp = await http
        .post(uri, headers: buildHeaders(bearer), body: body)
        .timeout(timeout);
    if (isAuthExpiredResponse(resp)) {
      bearer = await ensureAuthBearer(forceRefresh: true);
      resp = await http
          .post(uri, headers: buildHeaders(bearer), body: body)
          .timeout(timeout);
    }
    return resp;
  }

  static String _decodeBodyBytes(Uint8List bytes) {
    if (bytes.length >= 2 && bytes[0] == 0x1f && bytes[1] == 0x8b) {
      return utf8.decode(gzip.decode(bytes), allowMalformed: true);
    }
    return utf8.decode(bytes, allowMalformed: true);
  }

  static Future<(List<MovieItem>, bool)> fetchRecommend({
    required String tag,
    String subTag = '',
    String opId = '0',
    int page = 1,
    int pageSize = 18,
  }) async {
    final effectiveSubTag =
        tag.toLowerCase() == 'short tv' ? '' : subTag;
    final effectiveOpId = opId.isNotEmpty ? opId : '0';
    final uri = Uri.parse(_recommendUrl).replace(queryParameters: {
      'tag': tag,
      'subTag': effectiveSubTag,
      'opId': effectiveOpId,
      'page': page.toString(),
      'pageSize': pageSize.toString(),
    });

    try {
      final resp = await _getWithAuthRetry(
        uri,
        buildHeaders: (bearer) => _gogoHeaders(bearer: bearer),
      );

      if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) {
        return (<MovieItem>[], false);
      }

      final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (<MovieItem>[], false);
      final itemsArr = data['items'] ?? data['movieItems'];
      if (itemsArr is! List) return (<MovieItem>[], false);

      final results = <MovieItem>[];
      for (final raw in itemsArr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = (raw['id'] ?? raw['subjectId'] ?? '').toString();
        final name = (raw['name'] ?? raw['title'] ?? '').toString();
        final describe =
            (raw['describe'] ?? raw['description'] ?? '').toString();
        var cover = '';
        if (raw['cover'] is String) {
          cover = raw['cover'] as String;
        } else if (raw['cover'] is Map<String, dynamic>) {
          cover = ((raw['cover'] as Map<String, dynamic>)['url'] ?? '')
              .toString();
        }
        final tagStr = (raw['tag'] ?? '').toString();
        final itemUrl = (raw['itemUrl'] ?? '').toString();
        final rawCorner = _optCleanString(raw, 'corner').isNotEmpty
            ? _optCleanString(raw, 'corner')
            : _extractCornerText(raw['cornerTag']);
        var detailPath = _optCleanString(raw, 'detailPath');
        if (detailPath.isEmpty && itemUrl.isNotEmpty) {
          final m = RegExp(r'[?&]detailPath=([^&]+)').firstMatch(itemUrl);
          if (m != null) {
            detailPath = Uri.decodeComponent(m.group(1) ?? '');
          }
        }
        var itemSubjectId = '';
        if (itemUrl.isNotEmpty) {
          final m = RegExp(r'[?&]subjectId=([^&]+)').firstMatch(itemUrl);
          if (m != null) itemSubjectId = (m.group(1) ?? '').trim();
        }
        final rawSubjectId = _optCleanString(raw, 'subjectId');
        final effectiveId = rawSubjectId.isNotEmpty && rawSubjectId != '0'
            ? rawSubjectId
            : (itemSubjectId.isNotEmpty && itemSubjectId != '0'
                ? itemSubjectId
                : id);

        final parsedDubs = _parseLookrDubs(
          raw['dubs'],
          fallbackSubjectId: effectiveId,
          fallbackDetailPath: detailPath,
        );
        final rawLang = _optCleanString(raw, 'language').isNotEmpty
            ? _optCleanString(raw, 'language')
            : (_optCleanString(raw, 'lanName').isNotEmpty
                ? _optCleanString(raw, 'lanName')
                : (_optCleanString(raw, 'lan').isNotEmpty
                    ? _optCleanString(raw, 'lan')
                    : (_optCleanString(raw, 'lang').isNotEmpty
                        ? _optCleanString(raw, 'lang')
                        : (_optCleanString(raw, 'audio').isNotEmpty
                            ? _optCleanString(raw, 'audio')
                            : _optCleanString(raw, 'dubLanguage')))));

        final cornerEp = int.tryParse(
              RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
                      .firstMatch(rawCorner)
                      ?.group(1) ??
                  '',
            ) ??
            0;
        final normalizedTypeStr =
            _optCleanString(raw, 'subjectType').toLowerCase();
        final normalizedClassStr =
            _optCleanString(raw, 'classification').toLowerCase();
        final rawIntType = raw['subjectType'] is int
            ? raw['subjectType'] as int
            : (int.tryParse(normalizedTypeStr) ?? 0);
        final rawSubjectType = rawIntType > 0
            ? rawIntType
            : ((normalizedTypeStr.contains('short') ||
                    normalizedClassStr.contains('short') ||
                    tag.toLowerCase() == 'short tv')
                ? 7
                : ((normalizedTypeStr == 'tv' ||
                        normalizedTypeStr.contains('series') ||
                        normalizedTypeStr.contains('drama') ||
                        normalizedTypeStr.contains('anime') ||
                        normalizedClassStr.contains('series') ||
                        normalizedClassStr.contains('anime') ||
                        normalizedClassStr == 'tv')
                    ? 2
                    : ((normalizedTypeStr.contains('movie') ||
                            normalizedClassStr.contains('movie'))
                        ? 1
                        : 0)));
        final effectiveSubjectType = rawSubjectType > 0
            ? rawSubjectType
            : (tag.toLowerCase().contains('music') ||
                    normalizedClassStr.contains('music')
                ? 6
                : (tag.toLowerCase().contains('kids') ||
                        normalizedClassStr.contains('kids')
                    ? 5
                    : (tag.toLowerCase().contains('sport') ||
                            normalizedClassStr.contains('sport')
                        ? 9
                        : (tag.toLowerCase() == 'series' ||
                                tag.toLowerCase() == 'anime' ||
                                cornerEp > 1 ||
                                rawCorner.toLowerCase().contains('season') ||
                                rawCorner.toLowerCase().contains('series')
                            ? 2
                            : 1))));
        final isSeries = effectiveSubjectType != 6 &&
            effectiveSubjectType != 1 &&
            (effectiveSubjectType == 2 ||
                effectiveSubjectType == 7 ||
                cornerEp > 1 ||
                rawCorner.toLowerCase().contains('season') ||
                rawCorner.toLowerCase().contains('series'));

        final parts = tagStr.split('·');
        final year = parts.isNotEmpty ? parts.first.trim() : '';
        final country = parts.length > 1 ? parts[1].trim() : '';
        final genre = parts.length > 2 ? parts[2].trim() : tagStr;

        if (name.isNotEmpty && cover.isNotEmpty) {
          results.add(
            MovieItem(
              id: effectiveId,
              title: name,
              description: describe,
              coverUrl: cover,
              backdropUrl: cover,
              releaseYear: year,
              country: country,
              genre: genre,
              detailPath: detailPath,
              directUrl: itemUrl,
              source: 'lookr',
              isShort: effectiveSubjectType == 7,
              totalEpisodes: cornerEp,
              isSeries: isSeries,
              corner: rawCorner,
              customHeaders: videoHeaders,
              subjectType: effectiveSubjectType,
              dubs: parsedDubs,
              language: rawLang,
            ),
          );
        }
      }

      final pager = data['pager'];
      final hasMore = pager is Map<String, dynamic>
          ? (pager['hasMore'] == true)
          : results.length >= pageSize;
      return (results, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  static Future<List<String>> fetchSearchSuggestions(String keyword) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return [];
    final uri = Uri.parse(_suggestUrl).replace(queryParameters: {
      'keyword': trimmed,
      'perPage': '10',
    });
    try {
      final resp = await _getWithAuthRetry(
        uri,
        buildHeaders: (bearer) => _gogoHeaders(bearer: bearer),
        timeout: const Duration(seconds: 8),
      );
      if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) return [];
      final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      final items = data is Map<String, dynamic> ? data['items'] : null;
      if (items is! List) return [];
      final out = <String>[];
      for (final item in items) {
        if (item is Map<String, dynamic>) {
          final w = (item['word'] ?? '').toString().trim();
          if (w.isNotEmpty && !out.contains(w)) out.add(w);
        }
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<(List<MovieItem>, bool)> searchMovies(
    String keyword, {
    int page = 1,
    int perPage = 18,
  }) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return (<MovieItem>[], false);

    try {
      final resp = await _postWithAuthRetry(
        Uri.parse(_searchUrl),
        buildHeaders: (bearer) => {
          ..._gogoHeaders(bearer: bearer),
          'Content-Type': 'application/json; charset=utf-8',
        },
        body: jsonEncode({
          'page': page.toString(),
          'perPage': perPage.toString(),
          'keyword': trimmed,
          'subjectType': '0',
        }),
      );

      if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) {
        return (<MovieItem>[], false);
      }

      final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (<MovieItem>[], false);
      final cards = data['cards'];
      if (cards is! List) return (<MovieItem>[], false);

      final results = <MovieItem>[];
      for (final card in cards) {
        if (card is! Map<String, dynamic>) continue;
        final subj = card['subject'];
        if (subj is! Map<String, dynamic>) continue;
        final id = (subj['subjectId'] ?? '').toString();
        final title = (subj['title'] ?? '').toString();
        if (title.isEmpty) continue;
        final cover = subj['cover'] is Map<String, dynamic>
            ? ((subj['cover'] as Map<String, dynamic>)['url'] ?? '').toString()
            : '';
        final rDate = (subj['releaseDate'] ?? '').toString();
        final year = rDate.length >= 4 ? rDate.substring(0, 4) : '';
        final genre = (subj['genre'] ?? '').toString();
        final rawCorner = _extractCornerText(
          subj['corner'] ?? subj['cornerTag'] ?? card['corner'],
        );
        final rawType = subj['subjectType'] is int
            ? subj['subjectType'] as int
            : int.tryParse((subj['subjectType'] ?? '').toString()) ?? 0;
        final genreLower = genre.toLowerCase();
        final effectiveType = rawType > 0
            ? rawType
            : (genreLower.contains('music')
                ? 6
                : (genreLower.contains('kids')
                    ? 5
                    : (genreLower.contains('sport')
                        ? 9
                        : (rawCorner.toLowerCase().contains('season') ||
                                rawCorner.toLowerCase().contains('series')
                            ? 2
                            : 1))));
        final isSeries = effectiveType == 2 || effectiveType == 7;
        final durSec = subj['durationSeconds'] is int
            ? subj['durationSeconds'] as int
            : 0;
        final searchDubs = _parseLookrDubs(
          subj['dubs'],
          fallbackSubjectId: id,
          fallbackDetailPath: (subj['detailPath'] ?? '').toString(),
        );

        final rawLang = (subj['language'] ??
                subj['lanName'] ??
                subj['lan'] ??
                subj['lang'] ??
                subj['dubLanguage'] ??
                subj['audio'] ??
                '')
            .toString()
            .trim();

        results.add(
          MovieItem(
            id: id,
            title: title,
            description: (subj['description'] ?? '').toString(),
            coverUrl: cover,
            backdropUrl: cover,
            releaseYear: year,
            releaseDate: rDate,
            country: (subj['countryName'] ?? '').toString(),
            genre: genre,
            rating: (subj['imdbRatingValue'] ?? '').toString(),
            duration: durSec > 0 ? '${durSec ~/ 60}m' : '',
            detailPath: (subj['detailPath'] ?? '').toString(),
            source: 'lookr',
            isShort: effectiveType == 7,
            isSeries: isSeries,
            corner: rawCorner,
            customHeaders: videoHeaders,
            subjectType: effectiveType,
            dubs: searchDubs,
            language: rawLang,
          ),
        );
      }

      final pager = data['pager'];
      final hasMore = pager is Map<String, dynamic>
          ? pager['hasMore'] == true
          : results.length >= perPage;
      return (results, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  static Future<Map<String, dynamic>?> _fetchGogoJson(Uri uri) async {
    try {
      final resp = await _getWithAuthRetry(
        uri,
        buildHeaders: (bearer) => _gogoHeaders(bearer: bearer),
      );
      if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) return null;
      final decoded = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
      return decoded is Map<String, dynamic> ? decoded : null;
    } catch (_) {
      return null;
    }
  }

  static Future<List<SeasonInfo>> _fetchGogoSeasons(String subjectId) async {
    final uri = Uri.parse('$_gogoBffBaseUrl/subject/season-info').replace(
      queryParameters: {'subjectId': subjectId},
    );
    final root = await _fetchGogoJson(uri);
    if (root == null || root['code'] != 0) return const [];
    final data = root['data'];
    if (data is! Map<String, dynamic>) return const [];
    final seasonsArr = data['seasons'];
    if (seasonsArr is! List) return const [];

    final list = <SeasonInfo>[];
    for (final sRaw in seasonsArr) {
      if (sRaw is! Map<String, dynamic>) continue;
      final se = sRaw['se'] is int
          ? sRaw['se'] as int
          : (int.tryParse('${sRaw['se'] ?? ''}'.trim()) ?? 0);
      final rawMaxEp = sRaw['maxEp'] is int
          ? sRaw['maxEp'] as int
          : (int.tryParse('${sRaw['maxEp'] ?? ''}'.trim()) ?? 0);
      final parsedEps = SeasonInfo.parseFromSeasonJson(
        sRaw,
        maxEp: rawMaxEp,
        resourceJson: data,
        allowResourceFallback: seasonsArr.length == 1,
      );
      final maxEp = parsedEps.isNotEmpty && parsedEps.last > rawMaxEp
          ? parsedEps.last
          : rawMaxEp;
      final resList = <int>[];
      if (sRaw['resolutions'] is List) {
        for (final r in sRaw['resolutions'] as List) {
          if (r is Map<String, dynamic> && r['resolution'] is int) {
            resList.add(r['resolution'] as int);
          }
        }
      }
      if (se > 0 || maxEp > 0 || parsedEps.isNotEmpty) {
        list.add(
          SeasonInfo(
            seasonNumber: se > 0 ? se : 1,
            maxEp: maxEp > 0 ? maxEp : 1,
            resolutions: resList,
            episodeNumbers: parsedEps,
          ),
        );
      }
    }
    list.sort((a, b) => a.seasonNumber.compareTo(b.seasonNumber));
    return list;
  }

  static Future<SubjectDetailResult?> _fetchGogoSubjectDetail(
    String subjectId,
    String fallbackDetailPath,
  ) async {
    final cleanId = subjectId.trim().replaceFirst(RegExp(r'^lookr_'), '');
    if (cleanId.isEmpty || cleanId == '0') return null;
    final uri = Uri.parse('$_gogoBffBaseUrl/subject/get').replace(
      queryParameters: {'subjectId': cleanId},
    );
    final root = await _fetchGogoJson(uri);
    if (root == null || root['code'] != 0) return null;
    final subj = root['data'];
    if (subj is! Map<String, dynamic>) return null;

    final realId = _optCleanString(subj, 'subjectId', fallback: cleanId);
    final detailUrl = _optCleanString(subj, 'detailUrl');
    final extractedPath =
        RegExp(r'/detail/([^/?#]+)').firstMatch(detailUrl)?.group(1) ?? '';
    final realPath = _optCleanString(subj, 'detailPath').isNotEmpty
        ? _optCleanString(subj, 'detailPath')
        : (extractedPath.isNotEmpty ? extractedPath : fallbackDetailPath);

    final title = _optCleanString(subj, 'title');
    final desc = _optCleanString(subj, 'description');
    final rawType = subj['subjectType'] is int
        ? subj['subjectType'] as int
        : (int.tryParse(_optCleanString(subj, 'subjectType')) ?? 0);
    final rDate = _optCleanString(subj, 'releaseDate');
    final rYear = rDate.length >= 4 ? rDate.substring(0, 4) : '';
    final durRaw = subj['durationSeconds'] is int
        ? subj['durationSeconds'] as int
        : (subj['duration'] is int ? subj['duration'] as int : 0);
    final durationFmt = durRaw >= 3600
        ? '${durRaw ~/ 3600}h ${(durRaw % 3600) ~/ 60}m'
        : (durRaw > 0 ? '${durRaw ~/ 60}m' : '');
    final genre = _optCleanString(subj, 'genre');
    final country = _optCleanString(subj, 'countryName');
    final rating = _optCleanString(subj, 'imdbRatingValue');
    final corner = _optCleanString(subj, 'corner');
    final coverUrl = subj['cover'] is Map<String, dynamic>
        ? _optCleanString(subj['cover'] as Map<String, dynamic>, 'url')
        : '';
    final stillsUrl = subj['stills'] is Map<String, dynamic>
        ? _optCleanString(
            subj['stills'] as Map<String, dynamic>,
            'url',
            fallback: coverUrl,
          )
        : coverUrl;

    final castList = <CastActor>[];
    final staffArr = subj['staffList'];
    if (staffArr is List) {
      for (final cRaw in staffArr) {
        if (cRaw is! Map<String, dynamic>) continue;
        final name = _optCleanString(cRaw, 'name');
        if (name.isNotEmpty) {
          castList.add(
            CastActor(
              staffId: _optCleanString(cRaw, 'staffId'),
              name: name,
              character: _optCleanString(cRaw, 'character'),
              avatarUrl: _optCleanString(cRaw, 'avatarUrl'),
            ),
          );
        }
      }
    }

    final dubsList = _parseLookrDubs(
      subj['dubs'],
      fallbackSubjectId: realId,
      fallbackDetailPath: realPath,
    );

    final inlineSeasons = <SeasonInfo>[];
    if (subj['seasons'] is List) {
      final seasonsArr = subj['seasons'] as List;
      for (final sRaw in seasonsArr) {
        if (sRaw is! Map<String, dynamic>) continue;
        final se = sRaw['se'] is int
            ? sRaw['se'] as int
            : (int.tryParse('${sRaw['se'] ?? ''}'.trim()) ?? 0);
        final rawMaxEp = sRaw['maxEp'] is int
            ? sRaw['maxEp'] as int
            : (int.tryParse('${sRaw['maxEp'] ?? ''}'.trim()) ?? 0);
        final parsedEps = SeasonInfo.parseFromSeasonJson(
          sRaw,
          maxEp: rawMaxEp,
          resourceJson: subj,
          allowResourceFallback: seasonsArr.length == 1,
        );
        final maxEp = parsedEps.isNotEmpty && parsedEps.last > rawMaxEp
            ? parsedEps.last
            : rawMaxEp;
        if (se > 0 || maxEp > 0 || parsedEps.isNotEmpty) {
          inlineSeasons.add(
            SeasonInfo(
              seasonNumber: se > 0 ? se : 1,
              maxEp: maxEp > 0 ? maxEp : 1,
              episodeNumbers: parsedEps,
            ),
          );
        }
      }
    }

    final genreLower = genre.toLowerCase();
    final effectiveType = rawType > 0
        ? rawType
        : ((genreLower.contains('music') || genreLower.contains('song'))
            ? 6
            : ((genreLower.contains('kids') || genreLower.contains('cartoon'))
                ? 5
                : ((genreLower.contains('sport') ||
                        genreLower.contains('live'))
                    ? 9
                    : (inlineSeasons.any((s) => s.seasonNumber > 0 || s.maxEp > 1)
                        ? 2
                        : 1))));
    final isSeries = effectiveType != 6 &&
        effectiveType != 1 &&
        (effectiveType == 2 ||
            effectiveType == 7 ||
            inlineSeasons.any((s) => s.seasonNumber > 0 || s.maxEp > 1));

    final finalSeasons = <SeasonInfo>[];
    if (isSeries) {
      final fetched = await _fetchGogoSeasons(realId);
      if (fetched.isNotEmpty) {
        finalSeasons.addAll(fetched);
      } else if (inlineSeasons.isNotEmpty) {
        inlineSeasons.sort((a, b) => a.seasonNumber.compareTo(b.seasonNumber));
        finalSeasons.addAll(inlineSeasons);
      }
    }

    return SubjectDetailResult(
      subjectId: realId,
      subjectType: effectiveType,
      title: title,
      description: desc,
      coverUrl: coverUrl,
      backdropUrl: stillsUrl.isNotEmpty ? stillsUrl : coverUrl,
      releaseDate: rDate,
      releaseYear: rYear,
      genre: genre,
      country: country,
      rating: rating,
      durationFormatted: durationFmt,
      corner: corner,
      isSeries: isSeries,
      totalEpisodes: isSeries
          ? finalSeasons.fold<int>(0, (sum, s) => sum + s.episodeCount)
          : 0,
      seasons: finalSeasons,
      cast: castList,
      detailPath: realPath,
      hasResource: subj['hasResource'] != false,
      source: 'lookr',
      dubs: dubsList,
    );
  }

  static Future<SubjectDetailResult?> fetchSubjectDetail({
    String detailPath = '',
    String subjectId = '',
  }) async {
    final cleanSid = subjectId.trim().replaceFirst(RegExp(r'^lookr_'), '');
    final cleanPath = detailPath.trim();
    if (cleanPath.isEmpty && cleanSid.isEmpty) return null;

    final cacheKey = '$cleanSid|$cleanPath';
    if (_isCacheFresh(_subjectDetailCacheAt[cacheKey]) &&
        _subjectDetailCache.containsKey(cacheKey)) {
      return _subjectDetailCache[cacheKey];
    }

    Future<SubjectDetailResult?> runCall(String dPath, String sId) async {
      final params = <String, String>{};
      if (dPath.isNotEmpty) params['detailPath'] = dPath;
      if (sId.isNotEmpty && sId != '0') params['subjectId'] = sId;
      final uri = Uri.parse(_h5DetailUrl).replace(queryParameters: params);

      try {
        final resp = await _getWithAuthRetry(
          uri,
          buildHeaders: (bearer) => {
            'pragma': 'no-cache',
            'cache-control': 'no-cache',
            'authorization': bearer,
            'x-client-info': '{"timezone":"Asia/Calcutta"}',
            'x-source': 'lookr',
            'user-agent':
                'Mozilla/5.0 (Linux; Android 14; Infinix X6711 Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/154.0.8037.0 Mobile Safari/537.36 lookr/3.0.16;',
            'accept': 'application/json',
            'x-client-token': generateClientToken(),
            'x-request-lang': 'en',
            'origin': 'https://netnaijafilm.run',
            'referer': 'https://netnaijafilm.run/',
          },
        );
        if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) return null;

        final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
        if (root is! Map<String, dynamic>) return null;
        final data = root['data'];
        if (data is! Map<String, dynamic>) return null;
        final subj = data['subject'] is Map<String, dynamic>
            ? data['subject'] as Map<String, dynamic>
            : <String, dynamic>{};
        final resource = data['resource'] is Map<String, dynamic>
            ? data['resource'] as Map<String, dynamic>
            : <String, dynamic>{};

        final realId = (subj['subjectId'] ?? '').toString().trim().isNotEmpty
            ? (subj['subjectId'] ?? '').toString().trim()
            : (sId.isNotEmpty ? sId : subjectId);
        final realPath =
            (subj['detailPath'] ?? '').toString().trim().isNotEmpty
                ? (subj['detailPath'] ?? '').toString().trim()
                : (dPath.isNotEmpty ? dPath : detailPath);
        final title = (subj['title'] ?? '').toString();
        final desc = (subj['description'] ?? '').toString();
        final rawType = subj['subjectType'] is int
            ? subj['subjectType'] as int
            : int.tryParse((subj['subjectType'] ?? '').toString()) ?? 1;
        final rDate = (subj['releaseDate'] ?? '').toString();
        final rYear = rDate.length >= 4 ? rDate.substring(0, 4) : '';
        final durSec =
            subj['duration'] is int ? subj['duration'] as int : 0;
        final genre = (subj['genre'] ?? '').toString();
        final country = (subj['countryName'] ?? '').toString();
        final rating = (subj['imdbRatingValue'] ?? '').toString();
        final corner = (subj['corner'] ?? '').toString();
        final coverUrl = subj['cover'] is Map<String, dynamic>
            ? ((subj['cover'] as Map<String, dynamic>)['url'] ?? '').toString()
            : '';
        final stillsUrl = subj['stills'] is Map<String, dynamic>
            ? ((subj['stills'] as Map<String, dynamic>)['url'] ?? '').toString()
            : coverUrl;

        final dubsList = _parseLookrDubs(
          subj['dubs'] ?? data['dubs'],
          fallbackSubjectId: realId,
          fallbackDetailPath: realPath,
        );

        final castList = <CastActor>[];
        final starsArr = data['stars'];
        if (starsArr is List) {
          for (final cRaw in starsArr) {
            if (cRaw is! Map<String, dynamic>) continue;
            final name = (cRaw['name'] ?? '').toString().trim();
            if (name.isNotEmpty) {
              castList.add(
                CastActor(
                  staffId: (cRaw['staffId'] ?? '').toString(),
                  name: name,
                  character: (cRaw['character'] ?? '').toString(),
                  avatarUrl: (cRaw['avatarUrl'] ?? '').toString(),
                ),
              );
            }
          }
        }

        final rawSeasons = <SeasonInfo>[];
        var hasExplicitSeasons = false;
        if (resource['seasons'] is List) {
          final seasonsList = resource['seasons'] as List;
          for (final sRaw in seasonsList) {
            if (sRaw is! Map<String, dynamic>) continue;
            final se = sRaw['se'] is int
                ? sRaw['se'] as int
                : (int.tryParse('${sRaw['se'] ?? ''}'.trim()) ?? 0);
            final rawMaxEp = sRaw['maxEp'] is int
                ? sRaw['maxEp'] as int
                : (int.tryParse('${sRaw['maxEp'] ?? ''}'.trim()) ?? 0);
            final parsedEps = SeasonInfo.parseFromSeasonJson(
              sRaw,
              maxEp: rawMaxEp,
              resourceJson: resource,
              allowResourceFallback: seasonsList.length == 1,
            );
            final maxEp = parsedEps.isNotEmpty && parsedEps.last > rawMaxEp
                ? parsedEps.last
                : rawMaxEp;
            final resList = <int>[];
            if (sRaw['resolutions'] is List) {
              for (final r in sRaw['resolutions'] as List) {
                if (r is Map<String, dynamic> && r['resolution'] is int) {
                  resList.add(r['resolution'] as int);
                }
              }
            }
            if (se > 0 || maxEp > 0 || parsedEps.isNotEmpty) {
              if (se > 0 ||
                  maxEp > 1 ||
                  parsedEps.length > 1 ||
                  (parsedEps.isNotEmpty && parsedEps.first > 1)) {
                hasExplicitSeasons = true;
              }
              rawSeasons.add(
                SeasonInfo(
                  seasonNumber: se > 0 ? se : 1,
                  maxEp: maxEp > 0 ? maxEp : 1,
                  resolutions: resList,
                  episodeNumbers: parsedEps,
                ),
              );
            }
          }
        }

        final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
            .firstMatch(corner);
        final cornerHasEp = epMatch != null ||
            corner.toLowerCase().contains('season') ||
            corner.toLowerCase().contains('series');
        final genreLower = genre.toLowerCase();
        final genreHasSeries = genreLower.contains('tv series') ||
            genreLower.contains('tv show') ||
            genreLower.contains('drama series') ||
            genreLower.contains('anime series') ||
            genreLower == 'series';

        final effectiveType = rawType > 0
            ? rawType
            : (genreHasSeries || cornerHasEp || hasExplicitSeasons ? 2 : 1);
        final isSeries = effectiveType != 6 &&
            effectiveType != 1 &&
            (effectiveType == 2 ||
                effectiveType == 7 ||
                hasExplicitSeasons ||
                cornerHasEp ||
                genreHasSeries);

        final finalSeasons = <SeasonInfo>[];
        if (isSeries) {
          if (rawSeasons.isNotEmpty) {
            rawSeasons.sort((a, b) => a.seasonNumber.compareTo(b.seasonNumber));
            finalSeasons.addAll(rawSeasons);
          } else {
            final fallbackEps = SeasonInfo.parseFromSeasonJson(
              resource,
              maxEp: resource['maxEp'] is int
                  ? resource['maxEp'] as int
                  : (int.tryParse('${resource['maxEp'] ?? ''}'.trim()) ?? 0),
              resourceJson: data,
              allowResourceFallback: true,
            );
            final maxEp = fallbackEps.isNotEmpty
                ? fallbackEps.last
                : (int.tryParse(epMatch?.group(1) ?? '') ?? 0);
            if (fallbackEps.isNotEmpty || maxEp > 0) {
              finalSeasons.add(
                SeasonInfo(
                  seasonNumber: 1,
                  maxEp: maxEp,
                  episodeNumbers: fallbackEps,
                ),
              );
            }
          }
        }

        return SubjectDetailResult(
          subjectId: realId,
          subjectType: effectiveType,
          title: title,
          description: desc,
          coverUrl: coverUrl,
          backdropUrl: stillsUrl.isNotEmpty ? stillsUrl : coverUrl,
          releaseDate: rDate,
          releaseYear: rYear,
          genre: genre,
          country: country,
          rating: rating,
          durationFormatted: durSec > 0 ? '${durSec ~/ 60}m' : '',
          corner: corner,
          isSeries: isSeries,
          totalEpisodes: isSeries
              ? finalSeasons.fold<int>(0, (sum, s) => sum + s.episodeCount)
              : 0,
          seasons: finalSeasons,
          cast: castList,
          detailPath: realPath,
          hasResource: subj['hasResource'] != false,
          source: 'lookr',
          dubs: dubsList,
        );
      } catch (_) {
        return null;
      }
    }

    // Run primary gogo-bff detail and H5 detail enrichment IN PARALLEL.
    final parallelResults = await Future.wait<SubjectDetailResult?>([
      (cleanSid.isNotEmpty && cleanSid != '0')
          ? _fetchGogoSubjectDetail(cleanSid, cleanPath).then(
              (fetched) =>
                  (fetched != null && fetched.title.isNotEmpty) ? fetched : null,
            )
          : Future<SubjectDetailResult?>.value(null),
      runCall(cleanPath, cleanSid),
    ]);
    final gogoDetail = parallelResults[0];
    SubjectDetailResult? h5Res = parallelResults[1];
    final targetPath = (gogoDetail != null && gogoDetail.detailPath.isNotEmpty)
        ? gogoDetail.detailPath
        : cleanPath;
    final targetSid = (gogoDetail != null && gogoDetail.subjectId.isNotEmpty)
        ? gogoDetail.subjectId
        : cleanSid;
    if (gogoDetail == null &&
        h5Res == null &&
        targetPath.isNotEmpty &&
        targetSid.isNotEmpty) {
      h5Res = await runCall('', targetSid);
      h5Res ??= await runCall(targetPath, '');
    }

    SubjectDetailResult? finalResult;
    if (gogoDetail != null) {
      final mergedDubs =
          gogoDetail.dubs.isNotEmpty ? gogoDetail.dubs : (h5Res?.dubs ?? const []);
      final mergedCast =
          gogoDetail.cast.isNotEmpty ? gogoDetail.cast : (h5Res?.cast ?? const []);
      final mergedCorner = gogoDetail.corner.isNotEmpty
          ? gogoDetail.corner
          : (h5Res?.corner ?? '');
      final mergedBackdrop = gogoDetail.backdropUrl.isNotEmpty
          ? gogoDetail.backdropUrl
          : (h5Res?.backdropUrl ?? gogoDetail.coverUrl);
      final mergedSeasons = gogoDetail.seasons.isNotEmpty
          ? gogoDetail.seasons
          : (h5Res?.seasons ?? const []);
      finalResult = SubjectDetailResult(
        subjectId: gogoDetail.subjectId,
        subjectType: gogoDetail.subjectType,
        title: gogoDetail.title,
        description: gogoDetail.description.isNotEmpty
            ? gogoDetail.description
            : (h5Res?.description ?? ''),
        coverUrl: gogoDetail.coverUrl.isNotEmpty
            ? gogoDetail.coverUrl
            : (h5Res?.coverUrl ?? ''),
        backdropUrl: mergedBackdrop,
        releaseDate: gogoDetail.releaseDate,
        releaseYear: gogoDetail.releaseYear,
        genre: gogoDetail.genre,
        country: gogoDetail.country,
        rating: gogoDetail.rating,
        durationFormatted: gogoDetail.durationFormatted,
        corner: mergedCorner,
        isSeries: gogoDetail.isSeries,
        totalEpisodes: gogoDetail.isSeries
            ? mergedSeasons.fold<int>(0, (sum, s) => sum + s.episodeCount)
            : 0,
        seasons: mergedSeasons,
        cast: mergedCast,
        detailPath: gogoDetail.detailPath,
        hasResource: gogoDetail.hasResource,
        source: gogoDetail.source,
        dubs: mergedDubs,
      );
    } else {
      finalResult = h5Res;
    }

    if (finalResult != null && finalResult.title.isNotEmpty) {
      final now = DateTime.now();
      _subjectDetailCache[cacheKey] = finalResult;
      _subjectDetailCacheAt[cacheKey] = now;
      if (finalResult.subjectId.isNotEmpty) {
        final realKey = '${finalResult.subjectId}|${finalResult.detailPath}';
        _subjectDetailCache[realKey] = finalResult;
        _subjectDetailCacheAt[realKey] = now;
      }
    }
    return finalResult;
  }

  static List<DubLanguage> _parseLookrDubs(
    dynamic rawDubs, {
    String fallbackSubjectId = '',
    String fallbackDetailPath = '',
  }) {
    if (rawDubs is! List) return const [];
    final out = <DubLanguage>[];
    for (final d in rawDubs) {
      if (d is! Map<String, dynamic>) continue;
      final original = d['original'] == true;
      final subCandidates = [
        (d['subjectId'] ?? '').toString().trim(),
        (d['id'] ?? '').toString().trim(),
        (d['targetId'] ?? '').toString().trim(),
        if (original) fallbackSubjectId,
      ];
      final subId = subCandidates.firstWhere(
        (s) => s.isNotEmpty && s != '0',
        orElse: () => '',
      );
      final rawPath = (d['detailPath'] ?? '').toString().trim();
      final effectivePath =
          rawPath.isNotEmpty ? rawPath : (original ? fallbackDetailPath : '');
      final lanName = (d['lanName'] ?? '').toString().trim();
      final lanCode = (d['lanCode'] ?? '').toString().trim();
      if (lanName.isNotEmpty || lanCode.isNotEmpty || subId.isNotEmpty) {
        out.add(
          DubLanguage(
            subjectId: subId,
            lanName: lanName,
            lanCode: lanCode,
            original: original,
            detailPath: effectivePath,
          ),
        );
      }
    }
    return out;
  }

  static List<int> _parseAllResolutions(String rawRes) {
    final values = <int>{};
    if (rawRes.trim().isEmpty) return const [];
    for (final part in rawRes.split(RegExp(r'[,/|;]+'))) {
      final clean = part.trim();
      if (clean.isEmpty) continue;
      final dimMatch = RegExp(r'(\d+)\s*[xX×]\s*(\d+)').firstMatch(clean);
      if (dimMatch != null) {
        final w = int.tryParse(dimMatch.group(1) ?? '') ?? 0;
        final h = int.tryParse(dimMatch.group(2) ?? '') ?? 0;
        final shortSide = w < h ? w : h;
        if (shortSide >= 144 && shortSide <= 1080) {
          values.add(shortSide);
          continue;
        }
      }
      final lower = clean.toLowerCase();
      if (RegExp(r'\b(?:8\s*k|fuhd|4\s*k|uhd|ultra\s*hd|2\s*k|w?qhd)\b')
          .hasMatch(lower)) {
        // Hidden: qualities above 1080p are excluded.
        continue;
      } else if (RegExp(r'\b(?:fhd|full\s*hd)\b').hasMatch(lower)) {
        values.add(1080);
      } else if (RegExp(r'\bhd\b').hasMatch(lower) &&
          !RegExp(r'\d{3,4}').hasMatch(lower)) {
        values.add(720);
      } else {
        for (final sub in clean.split(RegExp(r'\s+'))) {
          final stripped = sub.replaceAll(
            RegExp(
              r'\b(?:x264|x265|h\.?264|h\.?265|hevc|av1|vp9)\b',
              caseSensitive: false,
            ),
            '',
          );
          final val = int.tryParse(stripped.replaceAll(RegExp(r'\D'), ''));
          if (val != null && val >= 144 && val <= 1080) {
            values.add(val);
          }
        }
      }
    }
    if (values.isEmpty) return const [];
    final sorted = values.toList()..sort((a, b) => b.compareTo(a));
    return sorted;
  }

  static Future<List<MovieStream>> _fetchGogoPlayInfoStreams(
    String subjectId,
    int se,
    int ep,
  ) async {
    final uri = Uri.parse('$_gogoBffBaseUrl/subject/play-info').replace(
      queryParameters: {
        'subjectId': subjectId,
        'se': se.toString(),
        'ep': ep.toString(),
      },
    );
    final root = await _fetchGogoJson(uri);
    if (root == null || root['code'] != 0) return const [];
    final data = root['data'];
    if (data is! Map<String, dynamic>) return const [];

    final out = <MovieStream>[];
    const sourceDefs = <(String, String)>[
      ('streams', ''),
      ('downloads', 'MP4'),
      ('dash', 'DASH'),
      ('hls', 'HLS'),
    ];
    for (final def in sourceDefs) {
      final key = def.$1;
      final defaultFmt = def.$2;
      final arr = data[key];
      if (arr is! List) continue;
      for (var i = 0; i < arr.length; i++) {
        final sObj = arr[i];
        if (sObj is! Map<String, dynamic>) continue;
        final streamUrl = _optCleanString(sObj, 'url');
        if (streamUrl.isEmpty) continue;
        final sizeVal = sObj['size'] is int
            ? sObj['size'] as int
            : int.tryParse((sObj['size'] ?? '').toString()) ?? 0;
        final durVal = sObj['duration'] is int
            ? sObj['duration'] as int
            : int.tryParse((sObj['duration'] ?? '').toString()) ?? 0;
        if (isPlaceholderOrDummyStream(
          streamUrl,
          size: sizeVal,
          duration: durVal,
        )) {
          continue;
        }

        final rawRes = _optCleanString(sObj, 'resolutions').isNotEmpty
            ? _optCleanString(sObj, 'resolutions')
            : (_optCleanString(sObj, 'resolution').isNotEmpty
                ? _optCleanString(sObj, 'resolution')
                : _optCleanString(sObj, 'quality'));
        final resList = _parseAllResolutions(rawRes);
        final signCookie = _optCleanString(sObj, 'signCookie');
        final streamHeaders = signCookie.isNotEmpty
            ? <String, String>{'Cookie': signCookie}
            : const <String, String>{};
        final lowerUrl = streamUrl.toLowerCase();
        final format = _optCleanString(sObj, 'format').isNotEmpty
            ? _optCleanString(sObj, 'format')
            : (defaultFmt.isNotEmpty
                ? defaultFmt
                : (lowerUrl.contains('.mpd')
                    ? 'DASH'
                    : (lowerUrl.contains('.m3u8') ? 'HLS' : 'MP4')));
        final baseId = _optCleanString(sObj, 'id', fallback: 'gogo_${key}_$i');
        final codecName = _optCleanString(sObj, 'codecName');

        final cleanSize = sizeVal >= 65536 ? sizeVal : 0;
        if (resList.isEmpty) {
          if (RegExp(
            r'\b(?:8\s*k|fuhd|4\s*k|uhd|ultra\s*hd|2\s*k|w?qhd|1440|2160|4320)\b',
            caseSensitive: false,
          ).hasMatch(rawRes)) {
            continue;
          }
          out.add(
            MovieStream(
              id: baseId,
              resolution: '',
              format: format,
              url: streamUrl,
              size: cleanSize,
              duration: durVal,
              codecName: codecName,
              headers: streamHeaders,
            ),
          );
        } else {
          final isMultiRes = resList.length > 1;
          for (final res in resList) {
            out.add(
              MovieStream(
                id: isMultiRes ? '${baseId}_${res}p' : baseId,
                resolution: '$res',
                format: format,
                url: streamUrl,
                // Never stamp one manifest/container size identically onto multiple resolutions.
                size: isMultiRes ? 0 : cleanSize,
                duration: durVal,
                codecName: codecName,
                headers: streamHeaders,
              ),
            );
          }
        }
      }
    }
    return out;
  }

  static Future<Map<String, List<MovieStream>>> _fetchGogoResourceIndex(
    String subjectId,
  ) {
    if (_isCacheFresh(_resourceIndexCacheAt[subjectId]) &&
        _resourceIndexCache.containsKey(subjectId)) {
      return Future<Map<String, List<MovieStream>>>.value(
        _resourceIndexCache[subjectId]!,
      );
    }
    final existing = _resourceInFlight[subjectId];
    if (existing != null) return existing;

    final future = () async {
      final index = <String, List<MovieStream>>{};

      void parsePage(Map<String, dynamic> data, int page) {
        final listArr = data['list'];
        if (listArr is! List) return;
        for (var i = 0; i < listArr.length; i++) {
          final item = listArr[i];
          if (item is! Map<String, dynamic>) continue;
          final rawSe = item['se'] is int
              ? item['se'] as int
              : (int.tryParse('${item['se'] ?? 0}') ?? 0);
          final rawEp = item['ep'] is int
              ? item['ep'] as int
              : (int.tryParse('${item['ep'] ?? 0}') ?? 0);
          final itemSe = rawSe < 0 ? 0 : rawSe;
          final itemEp = rawEp < 0 ? 0 : rawEp;

          final resourceLink = _optCleanString(item, 'resourceLink');
          if (!resourceLink.startsWith('http')) continue;
          final sizeVal = item['size'] is int
              ? item['size'] as int
              : int.tryParse((item['size'] ?? '').toString()) ?? 0;
          final durVal = item['duration'] is int
              ? item['duration'] as int
              : int.tryParse((item['duration'] ?? '').toString()) ?? 0;
          if (isPlaceholderOrDummyStream(
            resourceLink,
            size: sizeVal,
            duration: durVal,
          )) {
            continue;
          }
          final rawRes = _optCleanString(item, 'resolutions').isNotEmpty
              ? _optCleanString(item, 'resolutions')
              : (_optCleanString(item, 'resolution').isNotEmpty
                  ? _optCleanString(item, 'resolution')
                  : _optCleanString(item, 'quality'));
          final resList = _parseAllResolutions(rawRes);
          final lowerLink = resourceLink.toLowerCase();
          final fmt = lowerLink.contains('.m3u8')
              ? 'HLS'
              : (lowerLink.contains('.mpd') ? 'DASH' : 'MP4');
          final baseId =
              _optCleanString(item, 'resourceId', fallback: 'res_${page}_$i');
          final codecName = _optCleanString(item, 'codecName');
          final bucket = index.putIfAbsent('$itemSe:$itemEp', () => <MovieStream>[]);
          final cleanSize = sizeVal >= 65536 ? sizeVal : 0;
          if (resList.isEmpty) {
            bucket.add(
              MovieStream(
                id: baseId,
                resolution: '',
                format: fmt,
                url: resourceLink,
                size: cleanSize,
                duration: durVal,
                codecName: codecName,
              ),
            );
          } else {
            final isMultiRes = resList.length > 1;
            for (final res in resList) {
              bucket.add(
                MovieStream(
                  id: isMultiRes ? '${baseId}_${res}p' : baseId,
                  resolution: '$res',
                  format: fmt,
                  url: resourceLink,
                  // Never duplicate one parent byte size across multiple resolutions.
                  size: isMultiRes ? 0 : cleanSize,
                  duration: durVal,
                  codecName: codecName,
                ),
              );
            }
          }
        }
      }

      var hadError = false;
      try {
        final page1Uri = Uri.parse('$_gogoBffBaseUrl/subject/resource').replace(
          queryParameters: {
            'subjectId': subjectId,
            'page': '1',
            'perPage': '100',
          },
        );
        final page1Root = await _fetchGogoJson(page1Uri);
        if (page1Root == null || page1Root['code'] != 0) {
          hadError = true;
        } else {
          final page1Data = page1Root['data'];
          if (page1Data is Map<String, dynamic>) {
            parsePage(page1Data, 1);
            final pager = page1Data['pager'];
            final hasMore =
                pager is Map<String, dynamic> && pager['hasMore'] == true;
            if (hasMore) {
              final rawTotal = pager['totalCount'];
              final totalCount = rawTotal is int
                  ? rawTotal
                  : (int.tryParse('${rawTotal ?? 0}') ?? 0);
              final rawPerPage = pager['perPage'];
              final parsedPerPage = rawPerPage is int
                  ? rawPerPage
                  : (int.tryParse('${rawPerPage ?? 100}') ?? 100);
              final perPage = parsedPerPage < 1 ? 20 : parsedPerPage;
              final estPages = totalCount > 0
                  ? ((totalCount + perPage - 1) ~/ perPage).clamp(2, 25)
                  : 10;
              final nextPages = [for (var p = 2; p <= estPages; p++) p];
              for (var i = 0; i < nextPages.length; i += 4) {
                final batch = nextPages.sublist(
                  i,
                  (i + 4).clamp(0, nextPages.length),
                );
                final responses = await Future.wait(
                  batch.map((p) async {
                    final uri =
                        Uri.parse('$_gogoBffBaseUrl/subject/resource').replace(
                      queryParameters: {
                        'subjectId': subjectId,
                        'page': p.toString(),
                        'perPage': '100',
                      },
                    );
                    return (p, await _fetchGogoJson(uri));
                  }),
                );
                var reachedEnd = false;
                for (final pair in responses) {
                  final p = pair.$1;
                  final root = pair.$2;
                  if (root == null || root['code'] != 0) {
                    hadError = true;
                    continue;
                  }
                  final data = root['data'];
                  if (data is! Map<String, dynamic>) {
                    hadError = true;
                    continue;
                  }
                  final listArr = data['list'];
                  if (listArr is! List || listArr.isEmpty) {
                    reachedEnd = true;
                    continue;
                  }
                  parsePage(data, p);
                  final pg = data['pager'];
                  if (!(pg is Map<String, dynamic> && pg['hasMore'] == true)) {
                    reachedEnd = true;
                  }
                }
                if (reachedEnd) break;
              }
            }
          }
        }
      } catch (_) {
        hadError = true;
      }

      if (index.isNotEmpty && !hadError) {
        _resourceIndexCache[subjectId] = index;
        _resourceIndexCacheAt[subjectId] = DateTime.now();
      }
      return index;
    }().whenComplete(() {
      _resourceInFlight.remove(subjectId);
    });

    _resourceInFlight[subjectId] = future;
    return future;
  }

  static Future<List<MovieStream>> _fetchGogoResourceStreams(
    String subjectId,
    int se,
    int ep,
  ) async {
    final targetSe = se < 0 ? 0 : se;
    final targetEp = ep < 0 ? 0 : ep;
    final index = await _fetchGogoResourceIndex(subjectId);
    return index['$targetSe:$targetEp'] ?? const [];
  }

  static Future<List<MovieStream>> fetchStreams({
    required String subjectId,
    String detailPath = '',
    int se = 0,
    int ep = 0,
  }) async {
    final sid = subjectId.trim().replaceFirst(RegExp(r'^lookr_'), '');
    final dpath = detailPath.trim();
    if (sid.isEmpty && dpath.isEmpty) return [];

    final cacheKey = '${sid}_${dpath}_${se}_$ep';
    final cached = _streamCache[cacheKey];
    if (cached != null &&
        cached.isNotEmpty &&
        _isCacheFresh(_streamCacheAt[cacheKey])) {
      return cached;
    }

    // 1. Primary live gogo-bff endpoints IN PARALLEL (exact se, ep only)
    if (sid.isNotEmpty && sid != '0') {
      final results = await Future.wait<List<MovieStream>>([
        _fetchGogoPlayInfoStreams(sid, se, ep),
        _fetchGogoResourceStreams(sid, se, ep),
      ]);
      final combined = <MovieStream>[...results[0]];

      for (final rs in results[1]) {
        if (!combined.any(
          (c) =>
              c.url == rs.url &&
              c.numericResolution == rs.numericResolution,
        )) {
          combined.add(rs);
        }
      }

      if (combined.isNotEmpty) {
        final normalized = MovieStream.normalizeTopQualities(combined);
        if (normalized.isNotEmpty) {
          if (_resourceIndexCache.containsKey(sid)) {
            _streamCache[cacheKey] = normalized;
            _streamCacheAt[cacheKey] = DateTime.now();
          }
          return normalized;
        }
      }
    }

    // 2. Fallback to H5 play endpoint (exact se, ep only, filtering dummy clips)
    Future<List<MovieStream>> runPlay(
      String cSid,
      String cPath,
      int cSe,
      int cEp,
    ) async {
      final params = <String, String>{};
      if (cSid.isNotEmpty && cSid != '0') params['subjectId'] = cSid;
      if (cPath.isNotEmpty) params['detailPath'] = cPath;
      if (cSe > 0 || cEp > 0) {
        params['se'] = cSe.toString();
        params['ep'] = cEp.toString();
      } else {
        params['se'] = '0';
        params['ep'] = '0';
      }
      final uri = Uri.parse(_h5PlayUrl).replace(queryParameters: params);

      try {
        final resp = await _getWithAuthRetry(
          uri,
          buildHeaders: (bearer) => {
            'origin': 'https://fzmovienow.top',
            'referer': 'https://fzmovienow.top/',
            'accept': 'application/json',
            'x-source': 'lookr',
            'authorization': bearer,
            'user-agent': 'okhttp/4.12.0',
          },
        );
        if (resp.statusCode != 200 || resp.bodyBytes.isEmpty) return [];

        final root = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
        if (root is! Map<String, dynamic>) return [];
        final data = root['data'];
        if (data is! Map<String, dynamic>) return [];

        final streams = <MovieStream>[];
        void collectList(dynamic rawList, String defaultFormat) {
          if (rawList is! List) return;
          for (var i = 0; i < rawList.length; i++) {
            final sRaw = rawList[i];
            if (sRaw is! Map<String, dynamic>) continue;
            final url = (sRaw['url'] ?? '').toString().trim();
            if (url.isEmpty) continue;
            final sizeVal = sRaw['size'] is int
                ? sRaw['size'] as int
                : int.tryParse((sRaw['size'] ?? '').toString()) ?? 0;
            final durVal = sRaw['duration'] is int
                ? sRaw['duration'] as int
                : int.tryParse((sRaw['duration'] ?? '').toString()) ?? 0;
            if (isPlaceholderOrDummyStream(
              url,
              size: sizeVal,
              duration: durVal,
            )) {
              continue;
            }
            final rawRes = _optCleanString(sRaw, 'resolutions').isNotEmpty
                ? _optCleanString(sRaw, 'resolutions')
                : (_optCleanString(sRaw, 'resolution').isNotEmpty
                    ? _optCleanString(sRaw, 'resolution')
                    : _optCleanString(sRaw, 'quality'));
            final resList = _parseAllResolutions(rawRes);
            final signCookie = _optCleanString(sRaw, 'signCookie');
            final streamHeaders = signCookie.isNotEmpty
                ? <String, String>{'Cookie': signCookie}
                : const <String, String>{};
            final fmt = (sRaw['format'] ??
                    (url.toLowerCase().contains('.m3u8')
                        ? 'HLS'
                        : (url.toLowerCase().contains('.mpd')
                            ? 'DASH'
                            : defaultFormat)))
                .toString();
            final baseId = (sRaw['id'] ?? '${defaultFormat.toLowerCase()}_$i')
                .toString();
            final codecName = (sRaw['codecName'] ?? '').toString();
            final cleanSize = sizeVal >= 65536 ? sizeVal : 0;
            if (resList.isEmpty) {
              streams.add(
                MovieStream(
                  id: baseId,
                  resolution: '',
                  format: fmt,
                  url: url,
                  size: cleanSize,
                  duration: durVal,
                  codecName: codecName,
                  headers: streamHeaders,
                ),
              );
            } else {
              final isMultiRes = resList.length > 1;
              for (final res in resList) {
                streams.add(
                  MovieStream(
                    id: isMultiRes ? '${baseId}_${res}p' : baseId,
                    resolution: '$res',
                    format: fmt,
                    url: url,
                    size: isMultiRes ? 0 : cleanSize,
                    duration: durVal,
                    codecName: codecName,
                    headers: streamHeaders,
                  ),
                );
              }
            }
          }
        }

        collectList(data['streams'], 'MP4');
        collectList(data['downloads'], 'MP4');
        collectList(data['dash'], 'DASH');
        collectList(data['hls'], 'HLS');

        if (streams.isEmpty) return [];

        final hlsCandidates = streams
            .where((s) => s.url.toLowerCase().contains('.m3u8'))
            .toList();
        if (hlsCandidates.isNotEmpty && streams.length <= 2) {
          final expanded = await StoryTvApiService.fetchHlsStreamQualities(
            hlsCandidates.first.url,
            headers: videoHeaders,
          );
          if (expanded.length > 1) {
            streams.addAll(expanded);
          }
        }

        return MovieStream.normalizeTopQualities(streams);
      } catch (_) {
        return [];
      }
    }

    var results = await runPlay(sid, dpath, se, ep);
    if (results.isEmpty && sid.isNotEmpty && dpath.isNotEmpty) {
      results = await runPlay(sid, '', se, ep);
    }
    if (results.isEmpty && dpath.isNotEmpty) {
      results = await runPlay('', dpath, se, ep);
    }
    if (results.isNotEmpty) {
      _streamCache[cacheKey] = results;
    }
    return results;
  }

  static void prefetchStreams({
    required String subjectId,
    String detailPath = '',
    int se = 0,
    int ep = 0,
  }) {
    if (subjectId.trim().isEmpty && detailPath.trim().isEmpty) return;
    fetchStreams(
      subjectId: subjectId,
      detailPath: detailPath,
      se: se,
      ep: ep,
    );
  }

  static String _extractCornerText(dynamic raw) {
    if (raw == null) return '';
    if (raw is String) return raw.trim();
    if (raw is Map<String, dynamic>) {
      for (final key in const ['text', 'name', 'title', 'label', 'desc']) {
        final v = (raw[key] ?? '').toString().trim();
        if (v.isNotEmpty) return v;
      }
      return '';
    }
    if (raw is List) {
      return raw
          .map(_extractCornerText)
          .where((s) => s.isNotEmpty)
          .join(' ');
    }
    return raw.toString().trim();
  }
}
