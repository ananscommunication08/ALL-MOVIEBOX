import 'dart:async' show unawaited;
import 'dart:convert';
import 'dart:math' as math;
import 'dart:typed_data';
import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart' show visibleForTesting;
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import 'app_storage_service.dart';
import 'lookr_api_service.dart';

class MovieBoxBffService {
  MovieBoxBffService._();

  static const String _baseUrl = 'https://api6.aoneroom.com/wefeed-mobile-bff/';
  static const String _clientBuildSalt =
      '03d4b741632d136bc23e2de4c6adcdb7712f1980b619c183221801730bbd0410';
  static const String _hmacKeyB64 = '76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O';
  static const String _postContentType = 'application/json; charset=UTF-8';
  static const String _userAgent =
      'com.community.oneroom.clone1/50020134 (Linux; U; Android 14; en_IN; Infinix X6711; Build/UP1A.231005.007; Cronet/158.0.8127.36)';

  static const String _primaryJwt =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjkwOTk3NTkyODM3MjU2NTIwMDAsImV4cCI6MTgwNDIzNzIyNywiaWF0IjoxNzk2NDYwOTI3fQ.qzJxuNkASVwl1iBesAP33XGgsrPc5HWrRc-Xbj_SLFI';
  static const String _secondaryJwt =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEzNzc5NDUxNDIxODgwNDAwNDgsImF0cCI6MywiZXh0IjoiMTc4OTkwNTk2NyIsImV4cCI6MTc5NzY4MTk2NywiaWF0IjoxNzg5OTA1NjY3fQ.nu-oeO3EcNKS1WUqxDeH2MKM7-v9-l1EPTvSmlQNiio';

  static final http.Client _client = http.Client();
  static final math.Random _rng = math.Random.secure();
  static final Uint8List _hmacKeyBytes =
      Uint8List.fromList(base64Decode(_hmacKeyB64));

  static String _md5Hex(List<int> bytes) => md5.convert(bytes).toString();

  static String buildClientBuild(
    int timestampMs, {
    int? randomPart,
  }) {
    final rand = randomPart ?? _rng.nextInt(1000);
    final stamp = '${timestampMs}000$rand';
    final hash = _md5Hex(utf8.encode('${_clientBuildSalt}oneroom$stamp'));
    return '$stamp.$hash';
  }

  static String buildClientInfoJson(
    String clientBuild, {
    String familyMode = '1',
  }) {
    return '{"package_name":"com.community.oneroom.clone1","version_name":"4.0.03.1029.03","version_code":50020134,"os":"android","os_version":"14","install_ch":"ps","device_id":"7687b2810a9648b3aeb459373125c9e4","install_store":"ps","gaid":"dfa2b45c-0134-49be-87b0-47203e73a707","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia\\/Kolkata","sp_code":"405872","X-Child-UID":"","X-PM-Active":"true","X-Client-Build":"$clientBuild","X-PM-Level":"2","X-Lab-Info":"1","X-Play-Mode":"2","X-Idle-Data":"0","X-Family-Mode":"$familyMode","X-Content-Mode":"0"}';
  }

  @visibleForTesting
  static String effectiveFamilyModeForEndpoint(String endpoint) {
    final clean = endpoint.replaceFirst(RegExp(r'^/+'), '');
    if (clean == 'subject-api/search-suggest' ||
        clean == 'subject-api/search/v2') {
      return '0';
    }
    return '1';
  }

  @visibleForTesting
  static Map<String, String> buildRequestHeaders({
    required String token,
    required String clientBuild,
    required String clientInfo,
    required String trSignature,
    String clientStatus = '1',
    String familyMode = '1',
  }) {
    return {
      'User-Agent': _userAgent,
      'authorization': token,
      'x-child-uid': '',
      'x-pm-active': 'true',
      'x-pm-level': '2',
      'x-lab-info': '1',
      'x-play-mode': '2',
      'x-idle-data': '0',
      'x-family-mode': familyMode,
      'x-content-mode': '0',
      'x-client-status': clientStatus,
      'priority': 'u=1, i',
      'x-client-build': clientBuild,
      'x-client-info': clientInfo,
      'x-tr-signature': trSignature,
    };
  }

  static String buildSignedUrlPath(
    String endpoint,
    Map<String, String> queryParams,
  ) {
    final cleanEndpoint = endpoint.replaceFirst(RegExp(r'^/+'), '');
    if (queryParams.isEmpty) {
      return '/wefeed-mobile-bff/$cleanEndpoint';
    }
    final keys = queryParams.keys.toList()..sort();
    final sortedQuery = keys.map((k) => '$k=${queryParams[k] ?? ''}').join('&');
    return '/wefeed-mobile-bff/$cleanEndpoint?$sortedQuery';
  }

  static String buildCanonicalString({
    required String method,
    required String acceptHeader,
    required String contentTypeHeader,
    required List<int>? bodyBytes,
    required int timestampMs,
    required String endpoint,
    required Map<String, String> queryParams,
  }) {
    final upperMethod = method.toUpperCase();
    final bodyLength =
        (upperMethod == 'GET' || bodyBytes == null) ? '' : '${bodyBytes.length}';
    final String bodyMd5;
    if (upperMethod == 'GET' || bodyBytes == null) {
      bodyMd5 = '';
    } else {
      final slice = bodyBytes.length > 102400
          ? bodyBytes.sublist(0, 102400)
          : bodyBytes;
      bodyMd5 = _md5Hex(slice);
    }
    final pathWithSortedQuery = buildSignedUrlPath(endpoint, queryParams);
    return [
      upperMethod,
      acceptHeader,
      contentTypeHeader,
      bodyLength,
      '$timestampMs',
      bodyMd5,
      pathWithSortedQuery,
    ].join('\n');
  }

  static String buildTrSignature({
    required String method,
    required String acceptHeader,
    required String contentTypeHeader,
    required List<int>? bodyBytes,
    required int timestampMs,
    required String endpoint,
    required Map<String, String> queryParams,
  }) {
    final canonical = buildCanonicalString(
      method: method,
      acceptHeader: acceptHeader,
      contentTypeHeader: contentTypeHeader,
      bodyBytes: bodyBytes,
      timestampMs: timestampMs,
      endpoint: endpoint,
      queryParams: queryParams,
    );
    final hmac = Hmac(md5, _hmacKeyBytes);
    final digest = hmac.convert(utf8.encode(canonical));
    final signatureB64 = base64Encode(digest.bytes);
    return '$timestampMs|2|$signatureB64';
  }

  static Uri _buildWireUri(String endpoint, Map<String, String> queryParams) {
    final cleanEndpoint = endpoint.replaceFirst(RegExp(r'^/+'), '');
    if (queryParams.isEmpty) {
      return Uri.parse('$_baseUrl$cleanEndpoint');
    }
    final keys = queryParams.keys.toList()..sort();
    final encodedQuery = keys
        .map(
          (k) =>
              '${Uri.encodeQueryComponent(k)}=${Uri.encodeQueryComponent(queryParams[k] ?? '').replaceAll('+', '%20')}',
        )
        .join('&');
    return Uri.parse('$_baseUrl$cleanEndpoint?$encodedQuery');
  }

  static int _preferredTokenIndex = 0;

  static final Map<String, MobileBffOperatingPageResult> _tabOperatingCache = {};
  static final Map<String, GenreTopPageResult> _genreTopCache = {};
  static final Map<String, RankingListPageResult> _rankingListCache = {};
  static final Map<String, List<MovieItem>> _rankListMultiCache = {};

  static MobileBffOperatingPageResult? getCachedTabOperatingPage(
    MovieBoxBffTab tab,
  ) {
    return _tabOperatingCache[tab.id];
  }

  static Future<MobileBffOperatingPageResult?> loadDiskCachedTabOperatingPage(
    MovieBoxBffTab tab,
  ) async {
    final mem = _tabOperatingCache[tab.id];
    if (mem != null) return mem;
    final raw = await AppStorageService.instance.readBffTabCacheJson(tab.id);
    if (raw == null) return null;
    final parsed = parseOperatingResponse(raw, tab);
    if (parsed.isSuccess &&
        (parsed.banners.isNotEmpty || parsed.blocks.isNotEmpty)) {
      _tabOperatingCache[tab.id] = parsed;
      return parsed;
    }
    return null;
  }

  static Future<String?> _executeRequest({
    required String method,
    required String endpoint,
    Map<String, String> queryParams = const {},
    String? jsonBody,
    String clientStatus = '1',
    String? familyMode,
  }) async {
    final resolvedFamilyMode =
        familyMode ?? effectiveFamilyModeForEndpoint(endpoint);
    final orderedTokens = _preferredTokenIndex == 1
        ? const [_secondaryJwt, _primaryJwt]
        : const [_primaryJwt, _secondaryJwt];
    final tokens = orderedTokens
        .where((t) => !LookrApiService.isJwtExpired(t))
        .toList();
    if (tokens.isEmpty) return null;
    for (var i = 0; i < tokens.length; i++) {
      final token = tokens[i];
      final timestampMs = DateTime.now().millisecondsSinceEpoch;
      final clientBuild = buildClientBuild(timestampMs);
      final clientInfo = buildClientInfoJson(
        clientBuild,
        familyMode: resolvedFamilyMode,
      );
      final upperMethod = method.toUpperCase();
      final List<int>? bodyBytes =
          upperMethod == 'POST' ? utf8.encode(jsonBody ?? '{}') : null;
      final wireContentType = upperMethod == 'POST' ? _postContentType : '';

      final trSignature = buildTrSignature(
        method: upperMethod,
        acceptHeader: '',
        contentTypeHeader: wireContentType,
        bodyBytes: bodyBytes,
        timestampMs: timestampMs,
        endpoint: endpoint,
        queryParams: queryParams,
      );

      final request =
          http.Request(upperMethod, _buildWireUri(endpoint, queryParams));
      if (upperMethod == 'POST' && bodyBytes != null) {
        request.bodyBytes = bodyBytes;
      }
      request.headers.addAll(
        buildRequestHeaders(
          token: token,
          clientBuild: clientBuild,
          clientInfo: clientInfo,
          trSignature: trSignature,
          clientStatus: clientStatus,
          familyMode: resolvedFamilyMode,
        ),
      );
      if (upperMethod == 'POST') {
        request.headers['Content-Type'] = wireContentType;
      }

      try {
        final streamed =
            await _client.send(request).timeout(const Duration(seconds: 8));
        final resp = await http.Response.fromStream(streamed)
            .timeout(const Duration(seconds: 8));
        if (resp.statusCode >= 200 &&
            resp.statusCode < 300 &&
            resp.body.trim().isNotEmpty) {
          final root = jsonDecode(resp.body);
          if (root is Map<String, dynamic>) {
            final code = _int(root['code']);
            if (code == 0 && root['data'] != null) {
              if (i == 1) {
                _preferredTokenIndex = _preferredTokenIndex == 0 ? 1 : 0;
              }
              return resp.body;
            }
          }
          if (i == 0) continue;
          return null;
        } else {
          if ((resp.statusCode == 401 ||
                  resp.statusCode == 403 ||
                  resp.statusCode == 407) &&
              i == 0) {
            continue;
          }
          return null;
        }
      } catch (_) {
        if (i == 0) continue;
        return null;
      }
    }
    return null;
  }

  // 1) Main Paginated Sections (Home, Movies, TV Series, Anime, Indian)
  static Future<MobileBffOperatingPageResult> fetchTabOperatingPage(
    MovieBoxBffTab tab, {
    int pageNum = 1,
    String? version,
    int pageSize = 12,
  }) async {
    if (tab == MovieBoxBffTab.shorts) {
      return fetchShortsTabOperating(version: version ?? tab.initialVersion);
    }
    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'tab-operating-page',
      queryParams: {
        'tabId': tab.operatingTabId,
        'pageNum': '$pageNum',
        'pageSize': '$pageSize',
        'version': version ?? tab.initialVersion,
      },
    );
    if (jsonStr == null) return const MobileBffOperatingPageResult();
    final parsed = parseOperatingResponse(jsonStr, tab);
    if (pageNum == 1 &&
        parsed.isSuccess &&
        (parsed.banners.isNotEmpty || parsed.blocks.isNotEmpty)) {
      _tabOperatingCache[tab.id] = parsed;
      unawaited(AppStorageService.instance.writeBffTabCacheJson(tab.id, jsonStr));
    }
    return parsed;
  }

  // 2) Shorts Sections (GET tab-operating?tabId=13&version="")
  static Future<MobileBffOperatingPageResult> fetchShortsTabOperating({
    String version = '',
  }) async {
    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'tab-operating',
      queryParams: {
        'tabId': MovieBoxBffTab.shorts.operatingTabId,
        'version': version,
      },
    );
    if (jsonStr == null) return const MobileBffOperatingPageResult();
    return parseOperatingResponse(jsonStr, MovieBoxBffTab.shorts);
  }

  // 3) Infinite Trending Grid (POST subject-api/trending/v2)
  static Future<(List<MovieItem>, bool)> fetchTrendingV2({
    required MovieBoxBffTab tab,
    required int page,
    required String sessionId,
    int perPage = 12,
  }) async {
    final latestEvents = tab.disablePlaylist
        ? <Map<String, dynamic>>[]
        : List.generate(
            3,
            (_) => {
              'groupId': '0',
              'id': 1,
              'playCount': 0,
              'playDuration': 0,
              'postId': '0',
              'source': 1,
              'subjectId': '0',
            },
          );
    final bodyJson = jsonEncode({
      'deepLink': '',
      'disablePlaylist': tab.disablePlaylist,
      'grade': null,
      'latest_events': latestEvents,
      'page': '$page',
      'perPage': perPage,
      'sessionId': sessionId,
      'tabCode': null,
      'tabId': tab.trendingTabId,
    });

    final jsonStr = await _executeRequest(
      method: 'POST',
      endpoint: 'subject-api/trending/v2',
      jsonBody: bodyJson,
      clientStatus: tab.trendingClientStatus,
    );
    if (jsonStr == null) return (const <MovieItem>[], false);

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return (const <MovieItem>[], false);
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return (const <MovieItem>[], false);

      final items = <MovieItem>[];
      final itemsArray = dataObj['items'];
      if (itemsArray is List) {
        for (final elem in itemsArray) {
          if (elem is! Map<String, dynamic>) continue;
          final subjectObj =
              _asMap(elem['subject']) ?? _asMap(elem['info']) ?? elem;
          final movie = parseBffMovieItem(
            subjectObj,
            defaultDeepLink: _str(elem['deepLink']),
          );
          if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty) {
            items.add(movie);
          }
        }
      }
      if (items.isEmpty) {
        final subjectList = dataObj['subjectList'];
        if (subjectList is List) {
          for (final sObj in subjectList) {
            if (sObj is! Map<String, dynamic>) continue;
            final movie = parseBffMovieItem(sObj);
            if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty) {
              items.add(movie);
            }
          }
        }
      }
      final pager = _asMap(dataObj['pager']);
      final hasMore = pager != null && pager['hasMore'] is bool
          ? pager['hasMore'] as bool
          : items.length >= perPage;
      return (items, hasMore);
    } catch (_) {
      return (const <MovieItem>[], false);
    }
  }

  // 4) Infinite Shorts Grid (POST shorts/most-trending)
  static Future<(List<MovieItem>, bool)> fetchShortsMostTrending({
    required int page,
    required String sessionId,
    int perPage = 8,
  }) async {
    final bodyJson = jsonEncode({
      'deepLink': '',
      'immersiveRecType': 0,
      'page': '$page',
      'perPage': perPage,
      'postId': '',
      'sessionId': sessionId,
      'tabId': 0,
      'userPrefer': '',
    });

    final jsonStr = await _executeRequest(
      method: 'POST',
      endpoint: 'shorts/most-trending',
      jsonBody: bodyJson,
    );
    if (jsonStr == null) return (const <MovieItem>[], false);

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return (const <MovieItem>[], false);
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return (const <MovieItem>[], false);
      final itemsArray = dataObj['items'];
      final list = <MovieItem>[];
      if (itemsArray is List) {
        for (final obj in itemsArray) {
          if (obj is! Map<String, dynamic>) continue;
          final nestedSubj = _asMap(obj['subject']);
          if (nestedSubj != null) {
            final movie = parseBffMovieItem(
              nestedSubj,
              isShortCategory: false,
              defaultDeepLink: _str(obj['deepLink']),
            );
            if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty) {
              list.add(movie);
            }
          } else {
            final subjectId = _firstNonEmpty([
              _str(obj['subjectId']),
              _str(obj['postId']),
            ]);
            final title = _firstNonEmpty([
              _str(obj['title']),
              _str(obj['name']),
            ]);
            final coverObj = _asMap(obj['cover']);
            final coverUrl = _firstNonEmpty([
              _str(coverObj?['url']),
              _str(obj['coverUrl']),
              obj['cover'] is String ? _str(obj['cover']) : '',
            ]);
            final viewCount = _int(obj['viewCount']);
            final cornerText = _firstNonEmpty([
              _str(obj['corner']),
              viewCount > 0 ? _formatViewCount(viewCount) : '',
            ]);
            final directUrl = _firstNonEmpty([
              _str(_asMap(obj['videoAddress'])?['url']),
              _str(obj['videoUrl']),
            ]);
            final rawSt = _int(obj['subjectType']);
            final st = rawSt > 0 ? rawSt : 7;
            if (coverUrl.isNotEmpty) {
              list.add(
                MovieItem(
                  id: subjectId,
                  title: title,
                  coverUrl: coverUrl,
                  backdropUrl: coverUrl,
                  corner: cornerText,
                  detailPath: _str(obj['detailPath']),
                  directUrl: directUrl,
                  isShort: st == 7,
                  isSeries: st == 2 || st == 7,
                  subjectType: st,
                  coverWidth:
                      _int(coverObj?['width']) > 0 ? _int(coverObj?['width']) : 540,
                  coverHeight: _int(coverObj?['height']) > 0
                      ? _int(coverObj?['height'])
                      : 720,
                  deepLink: _str(obj['deepLink']),
                ),
              );
            }
          }
        }
      }
      final pager = _asMap(dataObj['pager']);
      final hasMore = pager != null && pager['hasMore'] is bool
          ? pager['hasMore'] as bool
          : list.isNotEmpty;
      return (list, hasMore);
    } catch (_) {
      return (const <MovieItem>[], false);
    }
  }

  // 5) Sub-Tabs & Category Grid (POST subject-api/genre-top)
  static Future<GenreTopPageResult> fetchGenreTop({
    required String categoryType,
    int page = 1,
    int perPage = 10,
  }) async {
    final catKey = categoryType.trim();
    if (catKey.isEmpty) return const GenreTopPageResult();
    final cacheKey = '$catKey:$page:$perPage';
    final cached = _genreTopCache[cacheKey];
    if (cached != null) return cached;

    final bodyJson = jsonEncode({
      'type': catKey,
      'page': page,
      'perPage': perPage,
    });

    final jsonStr = await _executeRequest(
      method: 'POST',
      endpoint: 'subject-api/genre-top',
      jsonBody: bodyJson,
    );
    if (jsonStr == null) return const GenreTopPageResult();

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return const GenreTopPageResult();
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const GenreTopPageResult();

      final desc = _str(dataObj['desc']).trim();
      final listArr = dataObj['list'] ?? dataObj['items'];
      final items = <MovieItem>[];
      if (listArr is List) {
        for (final elem in listArr) {
          if (elem is! Map<String, dynamic>) continue;
          final infoObj =
              _asMap(elem['info']) ?? _asMap(elem['subject']) ?? elem;
          final movie = parseBffMovieItem(
            infoObj,
            defaultDeepLink: _str(elem['deepLink']),
          );
          if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty) {
            items.add(movie);
          }
        }
      }
      final pager = _asMap(dataObj['pager']);
      final hasMore = pager != null && pager['hasMore'] is bool
          ? pager['hasMore'] as bool
          : items.length >= perPage;
      final res = GenreTopPageResult(
        desc: desc,
        items: items,
        hasMore: hasMore,
        isSuccess: true,
      );
      if (items.isNotEmpty) {
        if (_genreTopCache.length >= 60) _genreTopCache.clear();
        _genreTopCache[cacheKey] = res;
      }
      return res;
    } catch (_) {
      return const GenreTopPageResult();
    }
  }

  // 6) Section "All >" Ranking List Page (GET tab/ranking-list)
  static Future<RankingListPageResult> fetchTabRankingList({
    required String tabId,
    required String rankingListId,
    String categoryType = '',
    int page = 1,
    int perPage = 12,
  }) async {
    final cacheKey = '$tabId:$rankingListId:$categoryType:$page:$perPage';
    final cached = _rankingListCache[cacheKey];
    if (cached != null) return cached;

    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'tab/ranking-list',
      queryParams: {
        'tabId': tabId,
        'categoryType': categoryType,
        'page': '$page',
        'perPage': '$perPage',
        'rankingListId': rankingListId,
      },
    );
    if (jsonStr == null) return const RankingListPageResult();

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return const RankingListPageResult();
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const RankingListPageResult();

      final title = _str(dataObj['title']).trim();
      final currentCategory = _str(dataObj['currentCategoryType']);
      final catArray = dataObj['categoryList'];
      final categories = <RankingCategoryTab>[];
      if (catArray is List) {
        for (final cObj in catArray) {
          if (cObj is! Map<String, dynamic>) continue;
          final cName = _str(cObj['name']).trim();
          final cType = _str(cObj['type']);
          if (cName.isNotEmpty) {
            categories.add(RankingCategoryTab(name: cName, type: cType));
          }
        }
      }
      final subjects = _parseSubjectArray(
        dataObj['subjects'],
        isShortCategory: false,
      );
      final pager = _asMap(dataObj['pager']);
      final hasMore = pager != null && pager['hasMore'] is bool
          ? pager['hasMore'] as bool
          : subjects.length >= perPage;
      final nextPage =
          _int(pager?['nextPage']) > 0 ? _int(pager?['nextPage']) : page + 1;

      final res = RankingListPageResult(
        title: title,
        categories: categories,
        currentCategoryType: currentCategory,
        subjects: subjects,
        hasMore: hasMore,
        nextPage: nextPage,
        isSuccess: true,
      );
      if (subjects.isNotEmpty) {
        if (_rankingListCache.length >= 60) _rankingListCache.clear();
        _rankingListCache[cacheKey] = res;
      }
      return res;
    } catch (_) {
      return const RankingListPageResult();
    }
  }

  // 6b) Inline Multi-Tab Ranking Sub-Tab Data (GET tab-operating-ranklistmulti)
  static Future<List<MovieItem>> fetchOperatingRankListMulti({
    required String opId,
    required String categoryId,
    bool isShortTab = false,
  }) async {
    if (opId.trim().isEmpty || categoryId.trim().isEmpty) return const [];
    final cacheKey = '${opId.trim()}:${categoryId.trim()}:$isShortTab';
    final cached = _rankListMultiCache[cacheKey];
    if (cached != null) return cached;

    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'tab-operating-ranklistmulti',
      queryParams: {
        'opId': opId,
        'categoryId': categoryId,
      },
      clientStatus: '0',
    );
    if (jsonStr == null) return const [];
    final items = parseOperatingRankListMultiResponse(
      jsonStr,
      isShortTab: isShortTab,
    );
    if (items.isNotEmpty) {
      if (_rankListMultiCache.length >= 60) _rankListMultiCache.clear();
      _rankListMultiCache[cacheKey] = items;
    }
    return items;
  }

  @visibleForTesting
  static List<MovieItem> parseOperatingRankListMultiResponse(
    String jsonStr, {
    bool isShortTab = false,
  }) {
    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return const [];
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const [];
      final subjectsArr = dataObj['subjects'] ?? dataObj['items'];
      final items = _parseSubjectArray(
        subjectsArr,
        isShortCategory: false,
      ).toList();
      final moreCard = _parseMoreCard(_asMap(dataObj['more']));
      if (moreCard != null &&
          !items.any((m) => m.title.trim().isEmpty)) {
        items.add(moreCard);
      }
      return items;
    } catch (_) {
      return const [];
    }
  }

  static final Map<String, StaffProfileInfo> _staffInfoCache = {};
  static final Map<String, StaffSubjectListResult> _staffSubjectPageCache = {};

  static StaffProfileInfo? getCachedStaffInfo(String staffId) {
    final key = staffId.trim();
    if (key.isEmpty) return null;
    return _staffInfoCache[key];
  }

  static StaffSubjectListResult? getCachedStaffSubjectList(
    String staffId, {
    int start = 1,
    int end = 15,
  }) {
    final key = staffId.trim();
    if (key.isEmpty) return null;
    return _staffSubjectPageCache['$key:$start:$end'];
  }

  // 7) Star / Actor Profile Details (GET subject-api/staff-info)
  static Future<StaffProfileInfo?> fetchStaffInfo(String staffId) async {
    final key = staffId.trim();
    if (key.isEmpty) return null;
    final cached = _staffInfoCache[key];
    if (cached != null) return cached;

    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'subject-api/staff-info',
      queryParams: {'staffId': key},
    );
    if (jsonStr == null) return null;

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return null;
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return null;

      final typesArr = dataObj['staffTypes'];
      final types = <String>[];
      if (typesArr is List) {
        for (final tObj in typesArr) {
          if (tObj is! Map<String, dynamic>) continue;
          final name = _str(tObj['name']).trim();
          if (name.isNotEmpty) types.add(name);
        }
      }
      final info = StaffProfileInfo(
        staffId: _firstNonEmpty([_str(dataObj['staffId']), key]),
        name: _str(dataObj['name']).trim(),
        avatarUrl: _str(dataObj['avatarUrl']),
        description: _str(dataObj['description']).trim(),
        staffTypes: types,
        subjectNum: _int(dataObj['subjectNum']),
      );
      if (_staffInfoCache.length >= 40) _staffInfoCache.clear();
      _staffInfoCache[key] = info;
      return info;
    } catch (_) {
      return null;
    }
  }

  // 8) Star Filmography List (GET subject-api/staff-subject-list)
  static Future<StaffSubjectListResult> fetchStaffSubjectList({
    required String staffId,
    int start = 1,
    int end = 15,
  }) async {
    final key = staffId.trim();
    if (key.isEmpty) return const StaffSubjectListResult();
    final cacheKey = '$key:$start:$end';
    final cached = _staffSubjectPageCache[cacheKey];
    if (cached != null) return cached;

    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'subject-api/staff-subject-list',
      queryParams: {
        'staffId': key,
        'start': '$start',
        'end': '$end',
        'pagerMode': '1',
      },
    );
    if (jsonStr == null) return const StaffSubjectListResult();

    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) {
        return const StaffSubjectListResult();
      }
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const StaffSubjectListResult();

      final itemsArray = dataObj['items'] ?? dataObj['subjects'];
      final items = _parseSubjectArray(itemsArray, isShortCategory: false);
      final pager = _asMap(dataObj['pager']);
      final totalCount = _int(pager?['totalCount']);
      final hasMore = pager != null && pager['hasMore'] is bool
          ? pager['hasMore'] as bool
          : items.isNotEmpty;
      final result = StaffSubjectListResult(
        items: items,
        hasMore: hasMore,
        totalCount: totalCount,
        isSuccess: true,
      );
      if (_staffSubjectPageCache.length >= 60) _staffSubjectPageCache.clear();
      _staffSubjectPageCache[cacheKey] = result;
      return result;
    } catch (_) {
      return const StaffSubjectListResult();
    }
  }

  @visibleForTesting
  static MobileBffOperatingPageResult parseOperatingResponse(
    String jsonString,
    MovieBoxBffTab tab,
  ) {
    try {
      final root = jsonDecode(jsonString);
      if (root is! Map<String, dynamic>) {
        return const MobileBffOperatingPageResult();
      }
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const MobileBffOperatingPageResult();

      final hasMore = dataObj['hasMore'] == true;
      final version = _str(dataObj['version']);
      final itemsRaw = dataObj['items'] ?? dataObj['operatingList'];
      final itemsArray = itemsRaw is List ? itemsRaw : const <dynamic>[];

      final banners = <HeroBanner>[];
      final blocks = <MobileBffBlock>[];

      for (var i = 0; i < itemsArray.length; i++) {
        final opObj = itemsArray[i];
        if (opObj is! Map<String, dynamic>) continue;

        final type = _str(opObj['type']).trim().toUpperCase();
        final title = _cleanTitle(_str(opObj['title']));
        final opId = _firstNonEmpty([
          _str(opObj['opId']),
          _str(opObj['id']),
          '$i',
        ]);
        final playListData = _asMap(opObj['playListData']);
        final customData = _asMap(opObj['customData']);
        final rankData = _asMap(opObj['rankingListData']);
        final rankingObj = _asMap(opObj['rankingData']);
        final blockDeepLink = _resolveValidDeepLink([
          _str(opObj['deepLink']),
          _str(_asMap(opObj['more'])?['deepLink']),
          _str(opObj['moreDeepLink']),
          _str(playListData?['deepLink']),
          _str(_asMap(playListData?['more'])?['deepLink']),
          _str(customData?['deepLink']),
          _str(_asMap(customData?['more'])?['deepLink']),
          _str(rankingObj?['deepLink']),
          _str(_asMap(rankingObj?['more'])?['deepLink']),
        ]);
        final genreTopId = _firstNonEmpty([
          _str(opObj['genreTopId']),
          _str(playListData?['genreTopId']),
          _str(rankingObj?['genreTopId']),
        ]);
        final rowRankingListId = _firstNonEmpty([
          _str(opObj['rankingListId']),
          _str(playListData?['rankingListId']),
          _str(rankingObj?['rankingListId']),
        ]);

        switch (type) {
          case 'BANNER':
            final bannerObj = _asMap(opObj['banner']);
            final bannerArr = bannerObj?['banners'] ?? bannerObj?['items'];
            if (bannerArr is List) {
              for (var bIdx = 0; bIdx < bannerArr.length; bIdx++) {
                final bItem = bannerArr[bIdx];
                if (bItem is! Map<String, dynamic>) continue;
                final parsedBanner = _parseBannerItem(
                  bItem,
                  bIdx,
                  tab == MovieBoxBffTab.shorts,
                  operatingTabId: tab.operatingTabId,
                );
                final isLiveBanner = parsedBanner.subjectType == 9 ||
                    parsedBanner.corner.trim().toLowerCase() == 'live';
                final hasArtwork = parsedBanner.backdropUrl.isNotEmpty ||
                    parsedBanner.posterUrl.isNotEmpty;
                final hasNavigableTarget = parsedBanner.subjectId.isNotEmpty ||
                    parsedBanner.detailPath.isNotEmpty ||
                    parsedBanner.deepLink.isNotEmpty ||
                    parsedBanner.categoryType.isNotEmpty ||
                    parsedBanner.rankingListId.isNotEmpty ||
                    parsedBanner.staffId.isNotEmpty ||
                    parsedBanner.embeddedSubjects.isNotEmpty ||
                    parsedBanner.title.isNotEmpty;
                final isNonMediaOrPromo = isPromoOrAdEntry(
                      title: parsedBanner.title,
                      deepLink: parsedBanner.deepLink,
                    ) ||
                    isLiveBanner ||
                    !hasArtwork ||
                    !hasNavigableTarget;
                if (!isNonMediaOrPromo) {
                  banners.add(parsedBanner);
                }
              }
            }

          case 'FILTER':
          case 'SINGLE_IMAGE':
            // Standalone filter chips & promotional / ad / refer-premium banners omitted
            break;

          case 'RANKING_LIST_MULTI_TAB':
            final rankingListId = _firstNonEmpty([
              _str(rankData?['rankingListId']),
              _str(opObj['rankingListId']),
              opId,
            ]);
            final rankDeepLink = _resolveValidDeepLink([
              blockDeepLink,
              _str(rankData?['deepLink']),
              _str(_asMap(rankData?['more'])?['deepLink']),
            ]);
            final rankTitle = _firstNonEmpty([
              title,
              _cleanTitle(_str(rankData?['title'])),
            ]);
            final subItemsArr = rankData?['items'];
            final subTabs = <MultiTabRankingSubTab>[];
            if (subItemsArr is List) {
              for (final tObj in subItemsArr) {
                if (tObj is! Map<String, dynamic>) continue;
                final subTitle = _firstNonEmpty([
                  _str(tObj['title']),
                  _str(tObj['name']),
                ]);
                final catId = _firstNonEmpty([
                  _str(tObj['categoryId']),
                  _str(tObj['type']),
                  _str(tObj['id']),
                ]);
                final subjects = _parseSubjectArray(
                  tObj['subjects'],
                  isShortCategory: false,
                ).toList();
                final subMoreCard = _parseMoreCard(_asMap(tObj['more']));
                if (subMoreCard != null &&
                    !subjects.any((m) => m.title.trim().isEmpty)) {
                  subjects.add(subMoreCard);
                }
                if (subTitle.isNotEmpty) {
                  subTabs.add(
                    MultiTabRankingSubTab(
                      categoryId: catId,
                      title: subTitle,
                      subjects: subjects,
                    ),
                  );
                }
              }
            }
            if (subTabs.isNotEmpty) {
              blocks.add(
                MultiTabRankingUiBlock(
                  blockId: 'ranking_multi_${opId}_$i',
                  ranking: MultiTabRankingBlock(
                    id: opId,
                    title: rankTitle,
                    rankingListId: rankingListId,
                    deepLink: rankDeepLink,
                    tabId: tab.operatingTabId,
                    tabs: subTabs,
                  ),
                ),
              );
            }

          case 'SUBJECTS_MOVIE':
          case 'SUBJECTS_TV':
          case 'PLAY_LIST':
          case 'APPOINTMENT_LIST':
            final subjectsArr = opObj['subjects'] ??
                playListData?['subjects'] ??
                playListData?['items'] ??
                opObj['subjectList'];
            final resolvedTitle = _firstNonEmpty([
              title,
              _cleanTitle(_str(playListData?['label'])),
            ]);
            final movies = _parseSubjectArray(
              subjectsArr,
              isShortCategory: false,
            )
                .where((m) => m.corner.trim().toUpperCase() != 'LIVE')
                .toList();
            if (movies.isNotEmpty) {
              blocks.add(
                CarouselSectionBlock(
                  blockId: 'sec_${type}_${opId}_$i',
                  section: CategorySection(
                    id: opId,
                    title: resolvedTitle,
                    type: type,
                    items: movies,
                    genreTopId: genreTopId,
                    detailPath: _str(opObj['detailPath']),
                    opId: opId,
                    deepLink: blockDeepLink,
                    rankingListId: rowRankingListId,
                  ),
                ),
              );
            }

          case 'CUSTOM':
            final rawRowCount = _int(customData?['rowCount']);
            final rowCount = rawRowCount > 0 ? rawRowCount : 1;
            final customItemsArr = customData?['items'];
            final parsedCustomItems = <CustomCollectionItem>[];
            if (customItemsArr is List) {
              for (var cIdx = 0; cIdx < customItemsArr.length; cIdx++) {
                final cObj = customItemsArr[cIdx];
                if (cObj is! Map<String, dynamic>) continue;
                final parsed = _parseCustomItem(
                  cObj: cObj,
                  opId: opId,
                  index: cIdx,
                  sectionTitle: title,
                  defaultRowCount: rowCount,
                );
                if (parsed != null) parsedCustomItems.add(parsed);
              }
            }
            if (parsedCustomItems.isNotEmpty) {
              blocks.add(
                CustomGridBlock(
                  blockId: 'custom_${opId}_$i',
                  title: title,
                  deepLink: blockDeepLink,
                  rowCount: rowCount,
                  items: parsedCustomItems,
                ),
              );
            }

          case 'SPORT_LIVE':
            // LIVE-tagged sports card rows are intentionally omitted from homepage
            break;

          default:
            final fallbackArr = opObj['subjects'] ??
                opObj['verticalStyleSubjects'] ??
                opObj['postData'] ??
                opObj['subjectList'] ??
                opObj['rankings'] ??
                opObj['items'] ??
                playListData?['subjects'] ??
                playListData?['items'] ??
                rankingObj?['subjects'];
            final movies = _parseSubjectArray(
              fallbackArr,
              isShortCategory: false,
            )
                .where((m) => m.corner.trim().toUpperCase() != 'LIVE')
                .toList();
            if (movies.isNotEmpty) {
              blocks.add(
                CarouselSectionBlock(
                  blockId: 'other_${opId}_$i',
                  section: CategorySection(
                    id: opId,
                    title: title,
                    type: type,
                    items: movies,
                    genreTopId: genreTopId,
                    deepLink: blockDeepLink,
                    rankingListId: rowRankingListId,
                  ),
                ),
              );
            } else {
              final altItems = _asMap(opObj['customData'])?['items'] ??
                  opObj['groups'] ??
                  opObj['icons'];
              if (altItems is List && altItems.isNotEmpty) {
                final parsedAlt = <CustomCollectionItem>[];
                for (var aIdx = 0; aIdx < altItems.length; aIdx++) {
                  final aObj = altItems[aIdx];
                  if (aObj is! Map<String, dynamic>) continue;
                  final parsed = _parseCustomItem(
                    cObj: aObj,
                    opId: opId,
                    index: aIdx,
                    sectionTitle: title,
                    defaultRowCount: 1,
                    allowIconImage: true,
                  );
                  if (parsed != null) parsedAlt.add(parsed);
                }
                if (parsedAlt.isNotEmpty) {
                  blocks.add(
                    CustomGridBlock(
                      blockId: 'other_custom_${opId}_$i',
                      title: title,
                      deepLink: blockDeepLink,
                      rowCount: 1,
                      items: parsedAlt,
                    ),
                  );
                }
              }
            }
        }
      }

      return MobileBffOperatingPageResult(
        banners: banners,
        blocks: blocks,
        version: version,
        hasMore: hasMore,
        isSuccess: true,
      );
    } catch (_) {
      return const MobileBffOperatingPageResult();
    }
  }

  static CustomCollectionItem? _parseCustomItem({
    required Map<String, dynamic> cObj,
    required String opId,
    required int index,
    required String sectionTitle,
    required int defaultRowCount,
    bool allowIconImage = false,
  }) {
    final cSubjectObj = _asMap(cObj['subject']);
    final cDeepLink = _str(cObj['deepLink']);
    final cSubjectId = _str(cObj['subjectId']);
    final cImgObj = _asMap(cObj['image']) ??
        (allowIconImage ? _asMap(cObj['icon']) : null);
    final wrapperImageUrl = _str(cImgObj?['url']).trim();

    MovieItem? parsedSubject;
    if (cSubjectObj != null) {
      parsedSubject = parseBffMovieItem(
        cSubjectObj,
        isShortCategory: false,
        defaultDeepLink: cDeepLink,
      );
    } else if (cSubjectId.isNotEmpty &&
        (cDeepLink.isEmpty ||
            cDeepLink.toLowerCase().contains('/movie/detail'))) {
      parsedSubject = MovieItem(
        id: cSubjectId,
        title: _firstNonEmpty([
          _str(cObj['title']),
          _str(cObj['content']),
        ]),
        coverUrl: wrapperImageUrl,
        backdropUrl: wrapperImageUrl,
        deepLink: cDeepLink,
      );
    }

    if (parsedSubject != null &&
        parsedSubject.corner.trim().toUpperCase() == 'LIVE') {
      return null;
    }

    final cImg = _firstNonEmpty([
      wrapperImageUrl,
      parsedSubject?.coverUrl ?? '',
    ]);
    if (cImg.isEmpty) return null;

    final rawWrapperTitle = _firstNonEmpty([
      _str(cObj['title']),
      _str(cObj['content']),
      if (allowIconImage) _str(cObj['name']),
    ]);
    final cTitle = rawWrapperTitle.isNotEmpty
        ? rawWrapperTitle
        : (wrapperImageUrl.isEmpty ? (parsedSubject?.title ?? '') : '');

    final promoCheckTitle =
        cTitle.isNotEmpty ? cTitle : (parsedSubject?.title ?? '');
    if (isPromoOrAdEntry(title: promoCheckTitle, deepLink: cDeepLink)) {
      return null;
    }

    final cId = _firstNonEmpty([
      _str(cObj['id']),
      cSubjectId,
      parsedSubject?.id ?? '',
      '${opId}_$index',
    ]);
    final rawRowCount = _int(cObj['rowCount']);
    return CustomCollectionItem(
      id: cId,
      title: cTitle,
      imageUrl: cImg,
      deepLink: cDeepLink,
      subject: parsedSubject,
      rowCount: rawRowCount > 0 ? rawRowCount : defaultRowCount,
      imageWidth: _int(cImgObj?['width']),
      imageHeight: _int(cImgObj?['height']),
    );
  }

  static HeroBanner _parseBannerItem(
    Map<String, dynamic> bItem,
    int bIndex,
    bool isShortTab, {
    String operatingTabId = '0',
  }) {
    final bSubject = _asMap(bItem['subject']);
    final bCustomData = _asMap(bItem['customData']);
    final bImage = _asMap(bItem['image']) ??
        _asMap(bItem['cover']) ??
        _asMap(bItem['banner']);

    final rawEmbedded = bItem['subjects'] ??
        bItem['subjectList'] ??
        bCustomData?['subjects'];
    final embeddedSubjects = _parseSubjectArray(
      rawEmbedded,
      isShortCategory: isShortTab,
    )
        .where(
          (m) => m.subjectType != 9 && m.corner.trim().toLowerCase() != 'live',
        )
        .toList();

    final bannerTitle = _firstNonEmpty([
      _str(bItem['title']),
      _str(bItem['name']),
      _str(bItem['content']),
      _str(bSubject?['title']),
      _str(bCustomData?['title']),
    ]);

    final backdropUrl = _firstNonEmpty([
      _str(bImage?['url']),
      _str(_asMap(bSubject?['stills'])?['url']),
      _str(_asMap(bSubject?['cover'])?['url']),
      _str(bItem['coverUrl']),
      embeddedSubjects.isNotEmpty ? embeddedSubjects.first.backdropUrl : '',
    ]);

    final itemCoverUrl = _str(_asMap(bItem['cover'])?['url']);
    final posterUrl = _firstNonEmpty([
      _str(_asMap(bSubject?['cover'])?['url']),
      if (itemCoverUrl != backdropUrl) itemCoverUrl,
      if (bSubject == null && embeddedSubjects.isNotEmpty)
        embeddedSubjects.first.coverUrl,
      backdropUrl,
    ]);

    final deepLink = _firstNonEmpty([
      _str(bItem['deepLink']),
      _str(bSubject?['deepLink']),
      _str(bItem['moreDeepLink']),
      _str(_asMap(bItem['more'])?['deepLink']),
      _str(bCustomData?['deepLink']),
      _str(bItem['jumpUrl']),
      _str(bItem['url']),
    ]);

    final deepLinkParams = MovieBoxDeepLinkParser.parseParams(deepLink);
    final parsedRoute = deepLink.isNotEmpty
        ? MovieBoxDeepLinkParser.parse(
            deepLink,
            fallbackTitle: bannerTitle,
            fallbackTabId: operatingTabId,
          )
        : null;

    final rDate = _firstNonEmpty([
      _str(bSubject?['releaseDate']),
      _str(bItem['releaseDate']),
    ]);
    final rYear = rDate.length >= 4 ? rDate.substring(0, 4) : '';
    final bGenre = _firstNonEmpty([
      _str(bSubject?['genre']),
      _str(bItem['genre']),
    ]);
    final bCorner = _firstNonEmpty([
      _extractCornerText(bSubject?['corner']),
      _extractCornerText(bItem['corner']),
      _str(bSubject?['appointmentDate']),
    ]);

    final rawTabId = _firstNonEmpty([
      _str(bItem['tabId']),
      deepLinkParams['tabId'] ?? '',
      if (parsedRoute is RankAllDeepLinkRoute) parsedRoute.tabId,
      operatingTabId,
    ]);

    final rawRankingListId = _firstNonEmpty([
      _str(bItem['rankingListId']),
      _str(bCustomData?['rankingListId']),
      deepLinkParams['rankingListId'] ?? '',
      if (parsedRoute is RankAllDeepLinkRoute) parsedRoute.rankingListId,
    ]);

    final rawCategoryType = _firstNonEmpty([
      _str(bItem['categoryType']),
      _str(bItem['genreTopId']),
      _str(bItem['categoryId']),
      _str(bCustomData?['categoryType']),
      _str(bCustomData?['genreTopId']),
      deepLinkParams['categoryType'] ?? '',
      deepLinkParams['genreTopId'] ?? '',
      deepLinkParams['categoryId'] ?? '',
      if (parsedRoute is HomeCategoryDeepLinkRoute) parsedRoute.categoryType,
    ]);

    final rawStaffId = _firstNonEmpty([
      _str(bItem['staffId']),
      deepLinkParams['staffId'] ?? '',
      if (parsedRoute is StaffProfileDeepLinkRoute) parsedRoute.staffId,
    ]);

    final routeDetail =
        parsedRoute is MovieDetailDeepLinkRoute ? parsedRoute : null;

    final rawSubjectId = _firstNonEmpty([
      _nonZero(_str(bSubject?['subjectId'])),
      _nonZero(_str(bSubject?['id'])),
      _nonZero(_str(bItem['subjectId'])),
      _nonZero(routeDetail?.subjectId ?? ''),
      _nonZero(deepLinkParams['subjectId'] ?? ''),
    ]);

    String cleanPath(String raw) {
      final t = raw.trim();
      return (t.isEmpty || t.toLowerCase() == 'null') ? '' : t;
    }

    final urlPathMatch = RegExp(r'/detail/([^/?#]+)').firstMatch(deepLink);
    final rawDetailPath = _firstNonEmpty([
      cleanPath(_str(bSubject?['detailPath'])),
      cleanPath(_str(bItem['detailPath'])),
      cleanPath(routeDetail?.detailPath ?? ''),
      cleanPath(deepLinkParams['detailPath'] ?? ''),
      cleanPath(urlPathMatch?.group(1) ?? ''),
    ]);

    final bSubjectType = _int(bSubject?['subjectType']) > 0
        ? _int(bSubject?['subjectType'])
        : (_int(bItem['subjectType']) > 0
            ? _int(bItem['subjectType'])
            : ((routeDetail?.subjectType ?? 0) > 0
                ? routeDetail!.subjectType
                : (int.tryParse(deepLinkParams['subjectType'] ?? '') ?? 0)));

    final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
        .firstMatch(bCorner);
    final totalEpCount = int.tryParse(epMatch?.group(1) ?? '') ??
        (_int(bSubject?['totalEpisodes']) > 0
            ? _int(bSubject?['totalEpisodes'])
            : _int(bSubject?['maxEp']));

    final lowerGenre = bGenre.toLowerCase();
    final lowerCorner = bCorner.toLowerCase();
    final lowerDeepLink = deepLink.toLowerCase();

    final isMusicHint = bSubjectType == 6 ||
        lowerGenre.contains('music') ||
        lowerGenre.contains('song') ||
        lowerDeepLink.contains('/music') ||
        lowerDeepLink.contains('/song');
    final isShortsHint = bSubjectType == 7 ||
        lowerDeepLink.contains('/shorts/detail') ||
        (isShortTab && bSubjectType == 0 && rawSubjectId.isNotEmpty);
    final isKidsHint = bSubjectType == 5 ||
        lowerGenre.contains('kids') ||
        lowerGenre.contains('cartoon');
    final isSportsHint = bSubjectType == 9 ||
        lowerGenre.contains('sport') ||
        lowerCorner.trim() == 'live';

    final isSeries = !isMusicHint &&
        bSubjectType != 1 &&
        (bSubjectType == 2 ||
            isShortsHint ||
            totalEpCount > 1 ||
            epMatch != null ||
            lowerCorner.contains('season') ||
            lowerCorner.contains('series') ||
            lowerGenre.contains('tv series') ||
            lowerGenre.contains('tv show') ||
            lowerGenre.contains('drama series') ||
            lowerGenre == 'series');

    final effectiveType = bSubjectType > 0
        ? bSubjectType
        : (isShortsHint
            ? 7
            : (isMusicHint
                ? 6
                : (isKidsHint
                    ? 5
                    : (isSportsHint ? 9 : (isSeries ? 2 : 1)))));

    final hasMediaSubject = bSubject != null ||
        rawSubjectId.isNotEmpty ||
        rawDetailPath.isNotEmpty;
    final itemTypeRaw = _str(bItem['type']).trim().toUpperCase();

    final HeroBannerContentType analyzedContentType;
    if (parsedRoute is RankAllDeepLinkRoute || rawRankingListId.isNotEmpty) {
      analyzedContentType = HeroBannerContentType.rankingList;
    } else if (parsedRoute is StaffProfileDeepLinkRoute ||
        rawStaffId.isNotEmpty) {
      analyzedContentType = HeroBannerContentType.starProfile;
    } else if (parsedRoute is HomeCategoryDeepLinkRoute ||
        (!hasMediaSubject && rawCategoryType.isNotEmpty)) {
      analyzedContentType = HeroBannerContentType.categoryGrid;
    } else if (!hasMediaSubject && embeddedSubjects.isNotEmpty) {
      analyzedContentType = HeroBannerContentType.subjectList;
    } else if (!hasMediaSubject &&
        (itemTypeRaw.contains('CUSTOM') ||
            itemTypeRaw.contains('GRID') ||
            itemTypeRaw.contains('CATEGORY'))) {
      analyzedContentType = HeroBannerContentType.categoryGrid;
    } else if (hasMediaSubject && effectiveType == 7) {
      analyzedContentType = HeroBannerContentType.shorts;
    } else if (hasMediaSubject && effectiveType == 6) {
      analyzedContentType = HeroBannerContentType.music;
    } else if (hasMediaSubject && isSeries) {
      analyzedContentType = HeroBannerContentType.series;
    } else if (hasMediaSubject) {
      analyzedContentType = HeroBannerContentType.movie;
    } else {
      analyzedContentType = HeroBannerContentType.unknown;
    }

    final badgeLabel = switch (analyzedContentType) {
      HeroBannerContentType.rankingList => 'Ranking',
      HeroBannerContentType.starProfile => 'Artist',
      HeroBannerContentType.categoryGrid => 'Collection',
      HeroBannerContentType.subjectList => 'Collection',
      HeroBannerContentType.shorts => 'Shorts',
      HeroBannerContentType.music => 'Music',
      HeroBannerContentType.series => 'Series',
      HeroBannerContentType.movie => effectiveType == 5 ? 'Kids' : 'Movie',
      HeroBannerContentType.unknown =>
        deepLink.isNotEmpty ? 'Featured' : '',
    };

    final rawRating = _str(bSubject?['imdbRatingValue']).trim();
    final rating = (rawRating.isEmpty || rawRating == '0') ? '' : rawRating;

    return HeroBanner(
      id: rawSubjectId.isNotEmpty
          ? rawSubjectId
          : _str(bItem['id'], fallback: 'banner_$bIndex'),
      title: bannerTitle,
      description: _firstNonEmpty([
        _str(bSubject?['description']),
        _str(bItem['description']),
      ]),
      backdropUrl: backdropUrl.isNotEmpty ? backdropUrl : posterUrl,
      posterUrl: posterUrl.isNotEmpty ? posterUrl : backdropUrl,
      subjectId: rawSubjectId,
      rating: rating,
      genre: bGenre,
      releaseDate: rDate,
      releaseYear: rYear,
      country: _str(bSubject?['countryName']),
      corner: bCorner,
      detailPath: rawDetailPath,
      isSeries: isSeries,
      subjectType: effectiveType,
      deepLink: deepLink,
      contentType: analyzedContentType,
      contentBadge: badgeLabel,
      categoryType: rawCategoryType,
      rankingListId: rawRankingListId,
      staffId: rawStaffId,
      tabId: rawTabId,
      embeddedSubjects: embeddedSubjects,
    );
  }

  static List<MovieItem> _parseSubjectArray(
    dynamic array, {
    required bool isShortCategory,
  }) {
    if (array is! List) return const [];
    final list = <MovieItem>[];
    for (final sObj in array) {
      if (sObj is! Map<String, dynamic>) continue;
      final movie = parseBffMovieItem(sObj, isShortCategory: isShortCategory);
      if (movie.coverUrl.isNotEmpty || movie.backdropUrl.isNotEmpty) {
        list.add(movie);
      }
    }
    return list;
  }

  @visibleForTesting
  static MovieItem parseBffMovieItem(
    Map<String, dynamic> sObj, {
    bool isShortCategory = false,
    String defaultDeepLink = '',
  }) {
    final subjectId = _firstNonEmpty([
      _str(sObj['subjectId']),
      _str(sObj['id']),
    ]);
    final title = _firstNonEmpty([
      _str(sObj['title']),
      _str(sObj['name']),
    ]);
    final description = _str(sObj['description']);
    final releaseDate = _str(sObj['releaseDate']);
    final releaseYear =
        releaseDate.length >= 4 ? releaseDate.substring(0, 4) : '';
    final rawRating = _firstNonEmpty([
      _str(sObj['imdbRatingValue']),
      _str(sObj['imdbRate']),
    ]);
    final rating = (rawRating.isEmpty || rawRating == '0') ? '' : rawRating;

    final coverObj = _asMap(sObj['cover']);
    final stillsObj = _asMap(sObj['stills']);
    final imageObj = _asMap(sObj['image']);
    final iconObj = _asMap(sObj['icon']);
    final bannerObj = _asMap(sObj['banner']);
    final coverUrl = _firstNonEmpty([
      _str(coverObj?['url']),
      _str(imageObj?['url']),
      _str(sObj['coverUrl']),
      _str(stillsObj?['url']),
      _str(iconObj?['url']),
      _str(bannerObj?['url']),
    ]);
    final stillsUrl = _firstNonEmpty([
      _str(stillsObj?['url']),
      coverUrl,
    ]);
    final coverWidth = _int(coverObj?['width']) > 0
        ? _int(coverObj?['width'])
        : _int(imageObj?['width']);
    final coverHeight = _int(coverObj?['height']) > 0
        ? _int(coverObj?['height'])
        : _int(imageObj?['height']);

    final genre = _str(sObj['genre']);
    final country = _str(sObj['countryName']);
    final appointmentDate = _str(sObj['appointmentDate']).trim();
    final corner = _firstNonEmpty([
      _extractCornerText(sObj['corner']),
      _extractCornerText(sObj['tag']),
      appointmentDate,
    ]);
    final durationFormatted = _formatDuration(_int(sObj['duration']));
    final source = _str(sObj['source']);
    final uploadBy = _str(sObj['uploadBy']);
    final deepLink = _firstNonEmpty([
      _str(sObj['deepLink']),
      defaultDeepLink,
    ]);

    final dubsArray = sObj['dubs'];
    final parsedDubs = <DubLanguage>[];
    if (dubsArray is List) {
      for (final dObj in dubsArray) {
        if (dObj is! Map<String, dynamic>) continue;
        final orig = dObj['original'] == true;
        final dSubjId = _firstNonEmpty([
          _str(dObj['subjectId']),
          _str(dObj['id']),
          orig ? subjectId : '',
        ]);
        final lanName = _str(dObj['lanName']);
        final lanCode = _str(dObj['lanCode']);
        final dDetailPath = _str(dObj['detailPath']);
        if (lanName.isNotEmpty || dSubjId.isNotEmpty) {
          parsedDubs.add(
            DubLanguage(
              subjectId: dSubjId,
              lanName: lanName,
              lanCode: lanCode,
              original: orig,
              detailPath: dDetailPath,
            ),
          );
        }
      }
    }

    final rawSubjectType = _int(sObj['subjectType']);
    final epMatch =
        RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b').firstMatch(corner);
    final totalEpCount = int.tryParse(epMatch?.group(1) ?? '') ??
        (_int(sObj['totalEpisodes']) > 0
            ? _int(sObj['totalEpisodes'])
            : _int(sObj['maxEp']));

    final effectiveSubjectType = rawSubjectType > 0
        ? rawSubjectType
        : (genre.toLowerCase().contains('music') ||
                genre.toLowerCase().contains('song')
            ? 6
            : (genre.toLowerCase().contains('kids') ||
                    genre.toLowerCase().contains('cartoon')
                ? 5
                : (genre.toLowerCase().contains('sport') ||
                        genre.toLowerCase().contains('live')
                    ? 9
                    : (totalEpCount > 1 ||
                            corner.toLowerCase().contains('season') ||
                            genre.toLowerCase().contains('tv series')
                        ? 2
                        : 1))));

    final isSeriesItem = effectiveSubjectType != 6 &&
        effectiveSubjectType != 1 &&
        (effectiveSubjectType == 2 ||
            effectiveSubjectType == 7 ||
            totalEpCount > 1 ||
            epMatch != null ||
            corner.toLowerCase().contains('season') ||
            corner.toLowerCase().contains('series') ||
            genre.toLowerCase().contains('tv series') ||
            genre.toLowerCase().contains('tv show') ||
            genre.toLowerCase().contains('drama series') ||
            genre.toLowerCase() == 'series');

    final rawDetailPath = _str(sObj['detailPath']).trim();
    final resolvedDetailPath =
        (rawDetailPath.isNotEmpty && rawDetailPath.toLowerCase() != 'null')
            ? rawDetailPath
            : (RegExp(r'/detail/([^/?#]+)')
                    .firstMatch(_str(sObj['detailUrl']).trim())
                    ?.group(1) ??
                '');

    return MovieItem(
      id: subjectId,
      title: title,
      description: description,
      coverUrl: coverUrl,
      backdropUrl: stillsUrl,
      rating: rating,
      releaseDate: releaseDate,
      releaseYear: releaseYear,
      genre: genre,
      country: country,
      corner: corner,
      duration: durationFormatted,
      isShort: effectiveSubjectType == 7,
      detailPath: resolvedDetailPath,
      source: source,
      uploadBy: uploadBy,
      coverWidth: coverWidth,
      coverHeight: coverHeight,
      dubs: parsedDubs,
      totalEpisodes: totalEpCount,
      isSeries: isSeriesItem,
      subjectType: effectiveSubjectType,
      deepLink: deepLink,
      appointmentDate: appointmentDate,
      language: _firstNonEmpty([
        _str(sObj['language']),
        _str(sObj['lanName']),
        _str(sObj['lan']),
        _str(sObj['lang']),
        _str(sObj['dubLanguage']),
        _str(sObj['audio']),
      ]),
    );
  }

  // 9) Search Suggestions (GET subject-api/search-suggest)
  static Future<List<String>> fetchSearchSuggestions(
    String keyword, {
    int perPage = 20,
  }) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return const [];
    final jsonStr = await _executeRequest(
      method: 'GET',
      endpoint: 'subject-api/search-suggest',
      queryParams: {
        'keyword': trimmed,
        'perPage': '$perPage',
        'resultMode': '2',
      },
      clientStatus: '0',
      familyMode: '0',
    );
    if (jsonStr == null) return const [];
    return parseSearchSuggestionsResponse(jsonStr);
  }

  @visibleForTesting
  static List<String> parseSearchSuggestionsResponse(String jsonStr) {
    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) return const [];
      if (_int(root['code']) != 0) return const [];
      final dataObj = _asMap(root['data']);
      final items = dataObj?['items'];
      if (items is! List) return const [];
      final out = <String>[];
      final seen = <String>{};
      for (final raw in items) {
        if (raw is! Map<String, dynamic>) continue;
        final subj = _asMap(raw['subject']);
        final staff = _asMap(raw['staff']);
        final word = _firstNonEmpty([
          _str(raw['word']),
          _str(subj?['title']),
          _str(subj?['name']),
          _str(staff?['name']),
        ]);
        if (word.isNotEmpty &&
            word.toLowerCase() != 'null' &&
            seen.add(word.toLowerCase())) {
          out.add(word);
        }
      }
      return out;
    } catch (_) {
      return const [];
    }
  }

  // 10) Search Results V2 (POST subject-api/search/v2)
  static Future<MobileBffSearchPageResult> searchV2(
    String keyword, {
    MovieBoxSearchTab tab = MovieBoxSearchTab.all,
    int page = 1,
    int perPage = 20,
  }) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return const MobileBffSearchPageResult();
    final jsonStr = await _executeRequest(
      method: 'POST',
      endpoint: 'subject-api/search/v2',
      jsonBody: jsonEncode({
        'page': page,
        'perPage': perPage,
        'keyword': trimmed,
        'tabId': tab.apiTabId,
      }),
      clientStatus: '1',
      familyMode: '0',
    );
    if (jsonStr == null) return const MobileBffSearchPageResult();
    return parseSearchV2Response(jsonStr);
  }

  @visibleForTesting
  static MobileBffSearchPageResult parseSearchV2Response(String jsonStr) {
    try {
      final root = jsonDecode(jsonStr);
      if (root is! Map<String, dynamic>) {
        return const MobileBffSearchPageResult();
      }
      if (_int(root['code']) != 0) {
        return const MobileBffSearchPageResult();
      }
      final dataObj = _asMap(root['data']);
      if (dataObj == null) return const MobileBffSearchPageResult();

      final items = <MovieItem>[];
      final seenKeys = <String>{};

      void appendSubjectArray(dynamic arr) {
        if (arr is! List) return;
        for (final raw in arr) {
          if (raw is! Map<String, dynamic>) continue;
          final movie = parseBffMovieItem(raw, isShortCategory: false);
          if (movie.title.isNotEmpty ||
              movie.coverUrl.isNotEmpty ||
              movie.backdropUrl.isNotEmpty) {
            final key = 'subj_${movie.id.isNotEmpty ? movie.id : movie.title}';
            if (seenKeys.add(key)) {
              items.add(movie);
            }
          }
        }
      }

      void appendStaffArray(dynamic arr) {
        if (arr is! List) return;
        for (final raw in arr) {
          if (raw is! Map<String, dynamic>) continue;
          final staffId = _firstNonEmpty([
            _str(raw['staffId']),
            _str(raw['id']),
          ]);
          final name = _str(raw['name']).trim();
          if (staffId.isEmpty || name.isEmpty) continue;
          final avatarUrl = _str(raw['avatarUrl']).trim();
          final desc = _str(raw['description']).trim();
          final subjectNum = _int(raw['subjectNum']);
          final roleNames = <String>[];
          final typesArr = raw['staffTypes'];
          if (typesArr is List) {
            for (final tObj in typesArr) {
              if (tObj is! Map<String, dynamic>) continue;
              final role = _str(tObj['name']).trim();
              if (role.isNotEmpty) roleNames.add(role);
            }
          }
          final key = 'staff_$staffId';
          if (seenKeys.add(key)) {
            items.add(
              MovieItem(
                id: staffId,
                title: name,
                description: desc,
                coverUrl: avatarUrl,
                backdropUrl: avatarUrl,
                genre:
                    roleNames.isNotEmpty ? roleNames.join(', ') : 'Star',
                corner: subjectNum > 0 ? '$subjectNum works' : 'Star',
                source: 'staff',
                subjectType: 0,
                isSeries: false,
                isShort: false,
              ),
            );
          }
        }
      }

      final resultsArr = dataObj['results'];
      if (resultsArr is List) {
        for (final group in resultsArr) {
          if (group is! Map<String, dynamic>) continue;
          appendSubjectArray(group['subjects'] ?? group['items']);
          appendStaffArray(group['staffs']);
        }
      } else {
        appendSubjectArray(dataObj['subjects'] ?? dataObj['items']);
        appendStaffArray(dataObj['staffs']);
      }

      final pager = _asMap(dataObj['pager']);
      final hasMore = pager?['hasMore'] == true;

      return MobileBffSearchPageResult(
        items: items,
        hasMore: hasMore,
        isSuccess: true,
      );
    } catch (_) {
      return const MobileBffSearchPageResult();
    }
  }

  static List<MovieItem> filterFallbackSearchItems(
    List<MovieItem> items,
    MovieBoxSearchTab tab,
  ) {
    switch (tab) {
      case MovieBoxSearchTab.all:
        return items;
      case MovieBoxSearchTab.movies:
        return items
            .where(
              (m) =>
                  !m.isSeries &&
                  !m.isShortsContent &&
                  m.subjectType != 2 &&
                  m.subjectType != 5 &&
                  m.subjectType != 6 &&
                  m.subjectType != 7 &&
                  m.subjectType != 9 &&
                  m.source.toLowerCase() != 'staff',
            )
            .toList();
      case MovieBoxSearchTab.series:
        return items
            .where(
              (m) =>
                  m.subjectType == 2 ||
                  (m.isSeries && !m.isShortsContent && m.subjectType != 7),
            )
            .toList();
      case MovieBoxSearchTab.shorts:
        return items.where((m) => m.subjectType == 7).toList();
      case MovieBoxSearchTab.sports:
        return items
            .where(
              (m) =>
                  m.subjectType == 9 ||
                  m.genre.toLowerCase().contains('sport'),
            )
            .toList();
      case MovieBoxSearchTab.music:
        return items
            .where(
              (m) =>
                  m.subjectType == 6 ||
                  m.genre.toLowerCase().contains('music'),
            )
            .toList();
      case MovieBoxSearchTab.people:
        return items
            .where((m) => m.source.toLowerCase() == 'staff')
            .toList();
      case MovieBoxSearchTab.education:
        return items
            .where(
              (m) =>
                  m.subjectType == 5 ||
                  m.genre.toLowerCase().contains('education') ||
                  m.genre.toLowerCase().contains('kids') ||
                  m.genre.toLowerCase().contains('documentary'),
            )
            .toList();
    }
  }

  static bool isPromoOrAdEntry({
    required String title,
    required String deepLink,
  }) {
    final dl = deepLink.toLowerCase();
    final t = title.toLowerCase();
    final hasValidDeepLinkTarget = dl.contains('/detail/') ||
        dl.contains('/rank/') ||
        dl.contains('/category') ||
        dl.contains('/staff') ||
        dl.contains('subjectid=') ||
        dl.contains('categorytype=') ||
        dl.contains('genretopid=') ||
        dl.contains('rankinglistid=') ||
        dl.contains('staffid=');
    return dl.contains('/web/web') ||
        dl.contains('type=/web') ||
        dl.contains('%2fweb%2f') ||
        dl.contains('/post/detail') ||
        dl.contains('type=/post') ||
        dl.contains('%2fpost%2f') ||
        dl.contains('invite-friends') ||
        dl.contains('fission_reward') ||
        dl.contains('spaactivity') ||
        dl.contains('movieboxhd') ||
        dl.contains('tvdownload') ||
        ((dl.startsWith('http://') || dl.startsWith('https://')) &&
            !hasValidDeepLinkTarget) ||
        t.contains('free premium') ||
        t.contains('get premium') ||
        t.contains('invite new friends') ||
        t.contains('watch on tv');
  }

  static String _cleanTitle(String title) {
    return title.replaceAll('Banner_Africa', 'Featured Releases').trim();
  }

  static String _formatDuration(int val) {
    if (val <= 0) return '';
    final seconds = val > 100000 ? val ~/ 1000 : val;
    final hours = seconds ~/ 3600;
    final minutes = (seconds % 3600) ~/ 60;
    if (hours > 0) return '${hours}h ${minutes}m';
    if (minutes > 0) return '${minutes}m';
    return '${seconds}s';
  }

  static String _formatViewCount(int count) {
    if (count >= 1000000) {
      return '${(count / 1000000).toStringAsFixed(1)}M';
    }
    if (count >= 1000) {
      return '${(count / 1000).toStringAsFixed(1)}K';
    }
    return '$count';
  }

  static String _extractCornerText(dynamic raw) {
    if (raw == null) return '';
    if (raw is String) return raw.trim();
    if (raw is Map<String, dynamic>) {
      return _firstNonEmpty([
        _str(raw['text']),
        _str(raw['name']),
        _str(raw['title']),
        _str(raw['label']),
        _str(raw['desc']),
      ]);
    }
    if (raw is List) {
      return raw
          .map(_extractCornerText)
          .where((s) => s.isNotEmpty)
          .join(' ');
    }
    return raw.toString().trim();
  }

  static Map<String, dynamic>? _asMap(dynamic v) =>
      v is Map<String, dynamic> ? v : null;

  static String _str(dynamic v, {String fallback = ''}) =>
      v == null ? fallback : v.toString();

  static int _int(dynamic v) {
    if (v is int) return v;
    if (v is num) return v.toInt();
    if (v is String) return int.tryParse(v) ?? 0;
    return 0;
  }

  static String _nonZero(String v) => (v.trim().isEmpty || v.trim() == '0') ? '' : v.trim();

  static String _resolveValidDeepLink(List<String> candidates) {
    for (final raw in candidates) {
      final dl = raw.trim();
      if (dl.isEmpty) continue;
      if (isPromoOrAdEntry(title: '', deepLink: dl)) continue;
      if (MovieBoxDeepLinkParser.parse(dl, fallbackTabId: '') != null) {
        return dl;
      }
    }
    return '';
  }

  static MovieItem? _parseMoreCard(Map<String, dynamic>? moreObj) {
    if (moreObj == null) return null;
    final imgObj = _asMap(moreObj['image']) ??
        _asMap(moreObj['cover']) ??
        _asMap(moreObj['icon']);
    final imgUrl = _firstNonEmpty([
      _str(imgObj?['url']),
      _str(moreObj['imageUrl']),
      _str(moreObj['coverUrl']),
      moreObj['image'] is String ? _str(moreObj['image']) : '',
    ]);
    if (imgUrl.isEmpty) return null;
    final dl = _str(moreObj['deepLink']).trim();
    if (isPromoOrAdEntry(title: '', deepLink: dl)) return null;
    final moreId = _str(moreObj['id']).trim();
    return MovieItem(
      id: moreId.isNotEmpty ? moreId : '__more_card__',
      title: '',
      coverUrl: imgUrl,
      backdropUrl: imgUrl,
      deepLink: dl,
      coverWidth: _int(imgObj?['width']),
      coverHeight: _int(imgObj?['height']),
    );
  }

  static String _firstNonEmpty(List<String> values) {
    for (final v in values) {
      if (v.trim().isNotEmpty) return v.trim();
    }
    return '';
  }
}
