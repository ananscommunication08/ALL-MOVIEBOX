import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'package:flutter/foundation.dart' show visibleForTesting;
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import 'storytv_api_service.dart';

class LookrApiService {
  LookrApiService._();

  static const String _visitorLoginUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff/user/visitor-login';
  static const String _recommendUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff/recommend';
  static const String _suggestUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff/subject/search-suggest';
  static const String _searchUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff/subject/search/v3';
  static const String _h5DetailUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/detail';
  static const String _h5PlayUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play';

  static const String _defaultBearer =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs';
  static String _cachedBearer = _defaultBearer;
  static Future<String>? _refreshInFlight;

  static const String _clientInfo =
      '{"package_name":"com.wecloud.lookr","version_name":"3.0.16.0706.03","version_code":316,"os":"android","os_version":"14","install_ch":"google-play","device_id":"45fc9f58647307f975f5c2e70048a08e","install_store":"ps","gaid":"ad74fab5dc9bf1f9","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia/Kolkata","sp_code":"405872"}';

  static const Map<String, String> videoHeaders = {
    'User-Agent': 'okhttp/4.12.0',
    'Referer': 'https://fzmovienow.top/',
    'Origin': 'https://fzmovienow.top',
    'x-source': 'lookr',
  };

  static final Map<String, List<MovieStream>> _streamCache = {};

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

  @visibleForTesting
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

  static Future<String> ensureAuthBearer({bool forceRefresh = false}) async {
    if (!forceRefresh &&
        _cachedBearer.isNotEmpty &&
        !isJwtExpired(_cachedBearer)) {
      return _cachedBearer;
    }
    final pending = _refreshInFlight;
    if (pending != null) return pending;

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

  static bool _isUnauthorizedResponse(http.Response resp) {
    if (resp.statusCode == 401) return true;
    if (resp.bodyBytes.isEmpty || resp.bodyBytes.length > 512) return false;
    try {
      final decoded = jsonDecode(_decodeBodyBytes(resp.bodyBytes));
      if (decoded is Map<String, dynamic>) {
        return decoded['code'] == 401;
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
    if (_isUnauthorizedResponse(resp)) {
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
    if (_isUnauthorizedResponse(resp)) {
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
        final rawCorner = _extractCornerText(
          raw['corner'] ?? raw['cornerTag'],
        );
        var detailPath = (raw['detailPath'] ?? '').toString();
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
        final rawSubjectId = (raw['subjectId'] ?? '').toString().trim();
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
        var rawLang = (raw['language'] ??
                raw['lanName'] ??
                raw['lan'] ??
                raw['lang'] ??
                raw['audio'] ??
                raw['dubLanguage'] ??
                '')
            .toString()
            .trim();
        if (rawLang.isEmpty && subTag.toLowerCase().contains('bollywood')) {
          rawLang = 'Hindi';
        }

        final cornerEp = int.tryParse(
              RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
                      .firstMatch(rawCorner)
                      ?.group(1) ??
                  '',
            ) ??
            0;
        final rawSubjectType = raw['subjectType'] is int
            ? raw['subjectType'] as int
            : (int.tryParse(raw['subjectType'].toString()) ??
                (raw['subjectType'].toString().toLowerCase() == 'series'
                    ? 2
                    : (raw['subjectType'].toString().toLowerCase() == 'movie'
                        ? 1
                        : 0)));
        final effectiveSubjectType = rawSubjectType > 0
            ? rawSubjectType
            : (tag.toLowerCase() == 'series' ||
                    tag.toLowerCase() == 'anime' ||
                    cornerEp > 1 ||
                    rawCorner.toLowerCase().contains('season') ||
                    rawCorner.toLowerCase().contains('series')
                ? 2
                : 1);
        final isSeries = effectiveSubjectType == 2 ||
            effectiveSubjectType == 7 ||
            cornerEp > 1 ||
            rawCorner.toLowerCase().contains('season') ||
            rawCorner.toLowerCase().contains('series');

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

  static Future<SubjectDetailResult?> fetchSubjectDetail({
    String detailPath = '',
    String subjectId = '',
  }) async {
    if (detailPath.trim().isEmpty && subjectId.trim().isEmpty) return null;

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
            'x-client-token': '1789287678,e6566463fe12ca178a4ed38a5fd6b689',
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

    var res = await runCall(detailPath.trim(), subjectId.trim());
    if (res == null && detailPath.trim().isNotEmpty && subjectId.trim().isNotEmpty) {
      res = await runCall('', subjectId.trim());
      res ??= await runCall(detailPath.trim(), '');
    }
    return res;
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

  static Future<List<MovieStream>> fetchStreams({
    required String subjectId,
    String detailPath = '',
    int se = 0,
    int ep = 0,
  }) async {
    final sid = subjectId.trim();
    final dpath = detailPath.trim();
    if (sid.isEmpty && dpath.isEmpty) return [];

    final cacheKey = '${sid}_${dpath}_${se}_$ep';
    final cached = _streamCache[cacheKey];
    if (cached != null && cached.isNotEmpty) return cached;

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
            final rawRes = (sRaw['resolutions'] ??
                    sRaw['resolution'] ??
                    sRaw['quality'] ??
                    '720')
                .toString();
            final normRes = MovieStream.normalizeResolutionDigits(rawRes);
            final sizeVal = sRaw['size'] is int
                ? sRaw['size'] as int
                : int.tryParse((sRaw['size'] ?? '').toString()) ?? 0;
            final durVal = sRaw['duration'] is int
                ? sRaw['duration'] as int
                : int.tryParse((sRaw['duration'] ?? '').toString()) ?? 0;
            streams.add(
              MovieStream(
                id: (sRaw['id'] ?? '${defaultFormat.toLowerCase()}_$i')
                    .toString(),
                resolution: normRes.isNotEmpty ? normRes : '720',
                format: (sRaw['format'] ??
                        (url.toLowerCase().contains('.m3u8')
                            ? 'HLS'
                            : defaultFormat))
                    .toString(),
                url: url,
                size: sizeVal,
                duration: durVal,
                codecName: (sRaw['codecName'] ?? '').toString(),
              ),
            );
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
    if (results.isEmpty && ep > 0) {
      final altSe = se > 0 ? 0 : 1;
      results = await runPlay(sid, dpath, altSe, ep);
      if (results.isEmpty && sid.isNotEmpty && dpath.isNotEmpty) {
        results = await runPlay(sid, '', se, ep);
        if (results.isEmpty) results = await runPlay(sid, '', altSe, ep);
      }
      if (results.isEmpty && dpath.isNotEmpty) {
        results = await runPlay('', dpath, se, ep);
        if (results.isEmpty) results = await runPlay('', dpath, altSe, ep);
      }
    }
    if (results.isEmpty) {
      if (se > 0 || ep > 0) {
        results = await runPlay(sid, dpath, 0, 0);
        if (results.isEmpty) results = await runPlay(sid, dpath, 1, 1);
      } else {
        results = await runPlay(sid, dpath, 1, 1);
      }
    }
    if (results.isEmpty && sid.isNotEmpty && dpath.isNotEmpty) {
      results = await runPlay(sid, '', 0, 0);
      if (results.isEmpty) results = await runPlay(sid, '', 1, 1);
    }
    if (results.isEmpty && dpath.isNotEmpty) {
      results = await runPlay('', dpath, 0, 0);
      if (results.isEmpty) results = await runPlay('', dpath, 1, 1);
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
