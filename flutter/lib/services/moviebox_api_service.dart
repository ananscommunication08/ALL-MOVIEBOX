import 'dart:convert';
import 'package:crypto/crypto.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import 'lookr_api_service.dart';
import 'storytv_api_service.dart';

class MovieBoxApiService {
  MovieBoxApiService._();

  static const Duration _detailCacheTtl = Duration(minutes: 5);
  static final Map<String, SubjectDetailResult> _subjectDetailCache = {};
  static final Map<String, DateTime> _subjectDetailCacheAt = {};

  static const String _homeUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/home';
  static const String _rankingUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/ranking-list/content';
  static const String _suggestUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/search-suggest';
  static const String _searchUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/search';
  static const String _detailUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/detail';
  static const String _playUrl =
      'https://movieboxph.org/wefeed-h5api-bff/subject/play';
  static const String _playUrlFallback =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play';

  static const String _userAgent =
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36';
  static const String _origin = 'https://movieboxph.org';
  static const String _referer = 'https://movieboxph.org/';

  /// CDN-safe playback headers for MovieBox / Lookr CDN streams.
  /// bcdn.hakunaymatata.com returns HTTP 429 for Referer: movieboxph.org / fzmovienow.top
  /// and HTTP 428 for browser Chrome User-Agents.
  static const Map<String, String> streamPlaybackHeaders = {
    'User-Agent': 'okhttp/4.12.0',
    'Accept': '*/*',
  };

  /// Merges base and per-stream headers (such as Cookie for DASH streams) and strips
  /// Referer/Origin/x-source + Chrome User-Agents for hakunaymatata/aoneroom CDNs.
  static Map<String, String> sanitizePlaybackHeaders(
    String url,
    Map<String, String> baseHeaders, {
    Map<String, String> streamHeaders = const {},
  }) {
    final merged = <String, String>{};
    baseHeaders.forEach((k, v) {
      if (v.trim().isNotEmpty) merged[k] = v;
    });
    streamHeaders.forEach((k, v) {
      if (v.trim().isNotEmpty) merged[k] = v;
    });

    final lowerUrl = url.trim().toLowerCase();
    final isBlockedCdn = lowerUrl.contains('hakunaymatata.com') ||
        lowerUrl.contains('aoneroom.com');
    if (isBlockedCdn) {
      merged.removeWhere((k, _) {
        final lk = k.toLowerCase();
        return lk == 'referer' || lk == 'origin' || lk == 'x-source';
      });
      final uaKey = merged.keys.firstWhere(
        (k) => k.toLowerCase() == 'user-agent',
        orElse: () => '',
      );
      if (uaKey.isEmpty) {
        merged['User-Agent'] = 'okhttp/4.12.0';
      } else {
        final uaVal = (merged[uaKey] ?? '').toLowerCase();
        if (uaVal.contains('chrome/') || uaVal.contains('mozilla/')) {
          merged.remove(uaKey);
          merged['User-Agent'] = 'okhttp/4.12.0';
        }
      }
      final hasAccept = merged.keys.any((k) => k.toLowerCase() == 'accept');
      if (!hasAccept) {
        merged['Accept'] = '*/*';
      }
    }
    return merged;
  }

  static String _cachedSessionToken = '';
  static DateTime? _tokenUpdatedAt;
  static final Map<String, StreamPlayResult> _playCache = {};

  static String _generateClientToken() {
    final nowSec = DateTime.now().millisecondsSinceEpoch ~/ 1000;
    final reversed = nowSec.toString().split('').reversed.join();
    final digest = md5.convert(utf8.encode(reversed)).toString();
    return '$nowSec,$digest';
  }

  /// Force-refreshes both Lookr's fresh visitor token and MovieBox's H5 session token.
  /// Called on every app open (initState) and restart/resume (AppLifecycleState.resumed).
  static Future<String> refreshSessionTokens({bool forceRefresh = true}) async {
    if (forceRefresh) {
      _cachedSessionToken = '';
      _tokenUpdatedAt = null;
      _playCache.clear();
      LookrApiService.clearStreamCache();
    }
    final freshLookrBearer =
        await LookrApiService.refreshSessionToken(forceRefresh: forceRefresh);
    try {
      await _ensureFreshToken(force: forceRefresh);
    } catch (_) {}
    return freshLookrBearer;
  }

  static Future<void> _ensureFreshToken({bool force = false}) async {
    final now = DateTime.now();
    if (!force &&
        _cachedSessionToken.isNotEmpty &&
        _tokenUpdatedAt != null &&
        now.difference(_tokenUpdatedAt!).inMinutes < 30 &&
        !LookrApiService.isJwtExpired(_cachedSessionToken)) {
      return;
    }
    // 1. Try search-suggest endpoint (returns fresh x-user token header)
    try {
      final resp = await http
          .post(
            Uri.parse(_suggestUrl),
            headers: const {
              'Content-Type': 'application/json',
              'User-Agent': _userAgent,
              'Origin': _origin,
              'Referer': _referer,
            },
            body: jsonEncode({'keyword': 'a'}),
          )
          .timeout(const Duration(seconds: 8));
      _captureTokenFromHeaders(resp.headers);
      if (_cachedSessionToken.isNotEmpty &&
          !LookrApiService.isJwtExpired(_cachedSessionToken)) {
        return;
      }
    } catch (_) {}

    // 2. Try home endpoint fallback
    try {
      final resp = await http
          .get(
            Uri.parse('$_homeUrl?page=1&perPage=1'),
            headers: const {
              'User-Agent': _userAgent,
              'Origin': _origin,
              'Referer': _referer,
            },
          )
          .timeout(const Duration(seconds: 8));
      _captureTokenFromHeaders(resp.headers);
    } catch (_) {}
  }

  static void _captureTokenFromHeaders(Map<String, String> headers) {
    final xUser = headers['x-user'];
    if (xUser == null || xUser.isEmpty) return;
    try {
      final decoded = jsonDecode(xUser);
      if (decoded is Map<String, dynamic>) {
        final tok = (decoded['token'] ?? '').toString();
        if (tok.isNotEmpty) {
          _cachedSessionToken = tok;
          _tokenUpdatedAt = DateTime.now();
        }
      }
    } catch (_) {}
  }

  static Map<String, String> _buildHeaders({bool includeClientToken = true}) {
    final headers = <String, String>{
      'Accept': '*/*',
      'Content-Type': 'application/json',
      'Origin': _origin,
      'Referer': _referer,
      'User-Agent': _userAgent,
      'x-client-info': '{"timezone":"Asia/Calcutta"}',
      'x-request-lang': 'en',
      'Cache-Control': 'no-cache',
    };
    if (includeClientToken) {
      headers['x-client-token'] = _generateClientToken();
    }
    if (_cachedSessionToken.isNotEmpty &&
        !LookrApiService.isJwtExpired(_cachedSessionToken)) {
      headers['Authorization'] = 'Bearer $_cachedSessionToken';
      headers['x-user'] =
          '{"token":"$_cachedSessionToken","userType":0,"appType":3}';
      headers['Cookie'] =
          'token=$_cachedSessionToken; moviebox_web_tk=$_cachedSessionToken; NEXT_LOCALE=en';
    } else {
      final lookrBearer = LookrApiService.currentBearerOrEmpty();
      if (lookrBearer.isNotEmpty) {
        headers['Authorization'] = lookrBearer;
      }
    }
    return headers;
  }

  static Future<HomeFeedData> fetchHomeFeed() async {
    await _ensureFreshToken();
    try {
      final response = await http
          .get(Uri.parse(_homeUrl), headers: _buildHeaders())
          .timeout(const Duration(seconds: 12));

      _captureTokenFromHeaders(response.headers);

      if (response.statusCode == 200 && response.body.isNotEmpty) {
        return parseHomeFeedJson(response.body);
      }
    } catch (_) {
      // Live API only - no fallback data
    }
    return const HomeFeedData();
  }

  static Future<(List<MovieItem>, bool)> fetchRankingList({
    required String genreTopId,
    int page = 1,
    int perPage = 20,
    bool isShortCategory = false,
  }) async {
    final cleanId = genreTopId.trim();
    if (cleanId.isEmpty) return (<MovieItem>[], false);
    await _ensureFreshToken();

    final url = '$_rankingUrl?id=$cleanId&page=$page&perPage=$perPage';
    try {
      final response = await http
          .get(Uri.parse(url), headers: _buildHeaders())
          .timeout(const Duration(seconds: 12));
      if (response.statusCode == 200 && response.body.isNotEmpty) {
        final root = jsonDecode(response.body);
        if (root is Map<String, dynamic>) {
          final dataObj = _asMap(root['data']);
          if (dataObj != null) {
            final subjectList = dataObj['subjectList'] ?? dataObj['items'];
            final movies = _parseSubjectList(
              subjectList,
              isShortCategory: isShortCategory,
            );
            final pager = _asMap(dataObj['pager']);
            final hasMore = pager?['hasMore'] == true ||
                (pager == null && movies.length >= perPage);
            if (movies.isNotEmpty) {
              return (movies, hasMore);
            }
          }
        }
      }
    } catch (_) {}
    return (<MovieItem>[], false);
  }

  static Future<List<String>> fetchSearchSuggestions(String keyword) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return [];
    try {
      final resp = await http
          .post(
            Uri.parse(_suggestUrl),
            headers: _buildHeaders(includeClientToken: false),
            body: jsonEncode({'keyword': trimmed}),
          )
          .timeout(const Duration(seconds: 8));
      _captureTokenFromHeaders(resp.headers);
      if (resp.statusCode == 200 && resp.body.isNotEmpty) {
        final root = jsonDecode(resp.body);
        if (root is Map<String, dynamic>) {
          final dataObj = _asMap(root['data']);
          final items = dataObj?['items'];
          if (items is List) {
            final out = <String>[];
            for (final item in items) {
              if (item is Map<String, dynamic>) {
                final w = _str(item['word']).trim();
                if (w.isNotEmpty && !out.contains(w)) {
                  out.add(w);
                }
              }
            }
            return out;
          }
        }
      }
    } catch (_) {}
    return [];
  }

  static Future<(List<MovieItem>, bool)> searchMoviesPage(
    String keyword, {
    int page = 1,
    int perPage = 20,
  }) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return (<MovieItem>[], false);
    await _ensureFreshToken();

    for (var attempt = 0; attempt < 2; attempt++) {
      try {
        final resp = await http
            .post(
              Uri.parse(_searchUrl),
              headers: _buildHeaders(includeClientToken: false),
              body: jsonEncode({
                'keyword': trimmed,
                'page': page,
                'perPage': perPage,
              }),
            )
            .timeout(const Duration(seconds: 12));

        _captureTokenFromHeaders(resp.headers);

        if (resp.statusCode == 200 && resp.body.isNotEmpty) {
          final root = jsonDecode(resp.body);
          if (root is Map<String, dynamic>) {
            final code = _int(root['code']);
            if (code == 0) {
              final dataObj = _asMap(root['data']);
              final itemsArr = dataObj?['items'];
              final pagerObj = _asMap(dataObj?['pager']);
              final hasMore = pagerObj?['hasMore'] == true;
              final list = <MovieItem>[];
              if (itemsArr is List) {
                for (final raw in itemsArr) {
                  if (raw is Map<String, dynamic>) {
                    final movie = _parseMovieItem(raw, isShort: false);
                    if (movie.title.isNotEmpty) {
                      list.add(movie);
                    }
                  }
                }
              }
              return (list, hasMore);
            } else if (attempt == 0) {
              _cachedSessionToken = '';
              await _ensureFreshToken(force: true);
              continue;
            }
          }
        } else if (attempt == 0 &&
            (resp.statusCode == 400 ||
                resp.statusCode == 401 ||
                resp.statusCode == 403)) {
          _cachedSessionToken = '';
          await _ensureFreshToken(force: true);
          continue;
        }
      } catch (_) {}
    }
    return (<MovieItem>[], false);
  }

  static Future<SubjectDetailResult?> fetchSubjectDetail({
    required String detailPath,
    String fallbackSubjectId = '',
  }) async {
    final path = detailPath.trim();
    final sid = fallbackSubjectId.trim().replaceFirst(RegExp(r'^lookr_'), '');
    if (path.isEmpty && sid.isEmpty) return null;

    final cacheKey = '$sid|$path';
    final cachedAt = _subjectDetailCacheAt[cacheKey];
    if (cachedAt != null &&
        DateTime.now().difference(cachedAt) < _detailCacheTtl &&
        _subjectDetailCache.containsKey(cacheKey)) {
      return _subjectDetailCache[cacheKey];
    }

    // H5 detail endpoint is frequently blocked (403); fetch fast live Lookr gogo-bff detail FIRST
    // (which uses Lookr's freshly refreshed API token) so detail screens open immediately.
    try {
      final lookrDetail = await LookrApiService.fetchSubjectDetail(
        detailPath: path,
        subjectId: sid,
      );
      if (lookrDetail != null && lookrDetail.title.isNotEmpty) {
        final now = DateTime.now();
        _subjectDetailCache[cacheKey] = lookrDetail;
        _subjectDetailCacheAt[cacheKey] = now;
        if (lookrDetail.subjectId.isNotEmpty) {
          final realKey = '${lookrDetail.subjectId}|${lookrDetail.detailPath}';
          _subjectDetailCache[realKey] = lookrDetail;
          _subjectDetailCacheAt[realKey] = now;
        }
        return lookrDetail;
      }
    } catch (_) {}

    // Always use Lookr's freshly refreshed API token for MovieBox detail requests.
    var lookrBearer = await LookrApiService.ensureAuthBearer(forceRefresh: false);

    final urls = <String>[];
    if (path.isNotEmpty) {
      final enc = Uri.encodeQueryComponent(path);
      urls.add('$_detailUrl?detailPath=$enc');
    } else if (sid.isNotEmpty && sid != '0') {
      urls.add('$_detailUrl?subjectId=$sid');
    }

    final refererUrl = path.isNotEmpty
        ? 'https://movieboxph.org/play/$path'
        : _referer;

    for (final url in urls) {
      for (var attempt = 0; attempt < 2; attempt++) {
        try {
          final headers = <String, String>{
            'Accept': '*/*',
            'Content-Type': 'application/json',
            'Origin': _origin,
            'Referer': refererUrl,
            'User-Agent': _userAgent,
            'x-client-info': '{"timezone":"Asia/Calcutta"}',
            'x-request-lang': 'en',
            'x-client-token': LookrApiService.generateClientToken(),
            'Cache-Control': 'no-cache',
            if (lookrBearer.isNotEmpty) 'Authorization': lookrBearer,
          };
          final resp = await http
              .get(Uri.parse(url), headers: headers)
              .timeout(const Duration(seconds: 6));
          if (attempt == 0 && LookrApiService.isAuthExpiredResponse(resp)) {
            lookrBearer =
                await LookrApiService.ensureAuthBearer(forceRefresh: true);
            continue;
          }
          if (resp.statusCode != 200 || resp.body.isEmpty) break;

          final root = jsonDecode(resp.body);
          if (root is! Map<String, dynamic> || _int(root['code']) != 0) {
            break;
          }
          final dataObj = _asMap(root['data']);
          final subj = _asMap(dataObj?['subject']);
          if (dataObj == null || subj == null) break;

          final realId = _firstNonEmpty([_str(subj['subjectId']), sid]);
        final rawType = _int(subj['subjectType']);
        final title = _str(subj['title']);
        final desc = _str(subj['description']);
        final rDate = _str(subj['releaseDate']);
        final rYear = rDate.length >= 4 ? rDate.substring(0, 4) : '';
        final durationFmt = _formatDuration(_int(subj['duration']));
        final genre = _str(subj['genre']);
        final country = _str(subj['countryName']);
        final rating = _str(subj['imdbRatingValue'], fallback: '7.8');
        final corner = _str(subj['corner']);
        final hasRes = subj['hasResource'] != false;
        final source = _firstNonEmpty([
          _str(subj['source']),
          _str(dataObj['source']),
          _str(_asMap(dataObj['resource'])?['source']),
        ]);

        final coverUrl = _str(_asMap(subj['cover'])?['url']);
        final stillsUrl = _firstNonEmpty([
          _str(_asMap(subj['stills'])?['url']),
          coverUrl,
        ]);

        final resourceObj = _asMap(dataObj['resource']);
        final seasonsArr = resourceObj?['seasons'];
        final rawSeasons = <SeasonInfo>[];
        var hasExplicitSeasons = false;
        if (seasonsArr is List) {
          for (final sRaw in seasonsArr) {
            if (sRaw is! Map<String, dynamic>) continue;
            final se = _int(sRaw['se']);
            final rawMaxEp = _int(sRaw['maxEp']);
            final parsedEps = SeasonInfo.parseFromSeasonJson(
              sRaw,
              maxEp: rawMaxEp,
              resourceJson: resourceObj,
              allowResourceFallback: seasonsArr.length == 1,
            );
            final maxEp = parsedEps.isNotEmpty && parsedEps.last > rawMaxEp
                ? parsedEps.last
                : rawMaxEp;
            final resList = <int>[];
            final resArr = sRaw['resolutions'];
            if (resArr is List) {
              for (final rRaw in resArr) {
                if (rRaw is Map<String, dynamic>) {
                  final rv = _int(rRaw['resolution']);
                  if (rv > 0) resList.add(rv);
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

        final castList = <CastActor>[];
        final starsArr = dataObj['stars'];
        if (starsArr is List) {
          for (final cRaw in starsArr) {
            if (cRaw is! Map<String, dynamic>) continue;
            final name = _str(cRaw['name']).trim();
            if (name.isNotEmpty) {
              castList.add(
                CastActor(
                  staffId: _str(cRaw['staffId']),
                  name: name,
                  character: _str(cRaw['character']),
                  avatarUrl: _str(cRaw['avatarUrl']),
                ),
              );
            }
          }
        }

        final dubList = _parseDubs(
          subj['dubs'] ?? dataObj['dubs'],
          fallbackSubjectId: realId,
        );

        final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
            .firstMatch(corner);
        final cornerHasEpisodes = epMatch != null ||
            corner.toLowerCase().contains('season') ||
            corner.toLowerCase().contains('series');
        final titleHasEpisodes = RegExp(
          r'\b(Season\s*\d+|Episode\s*\d+|S\d{1,2}\s*E\d{1,2}|S\d{1,2})\b',
          caseSensitive: false,
        ).hasMatch(title);
        final genreLower = genre.toLowerCase();
        final genreHasSeries = genreLower.contains('tv series') ||
            genreLower.contains('tv show') ||
            genreLower.contains('drama series') ||
            genreLower.contains('anime series') ||
            genreLower == 'series';

        final effectiveType = rawType > 0
            ? rawType
            : (genreLower.contains('music') || genreLower.contains('song')
                ? 6
                : (genreLower.contains('kids') ||
                        genreLower.contains('cartoon')
                    ? 5
                    : (genreLower.contains('sport') ||
                            genreLower.contains('live')
                        ? 9
                        : (genreHasSeries ||
                                cornerHasEpisodes ||
                                titleHasEpisodes ||
                                hasExplicitSeasons
                            ? 2
                            : 1))));

        final isSeries = effectiveType != 6 &&
            effectiveType != 1 &&
            (effectiveType == 2 ||
                effectiveType == 7 ||
                hasExplicitSeasons ||
                cornerHasEpisodes ||
                titleHasEpisodes ||
                genreHasSeries);

        final finalSeasons = <SeasonInfo>[];
        if (isSeries) {
          if (rawSeasons.isNotEmpty) {
            rawSeasons.sort((a, b) => a.seasonNumber.compareTo(b.seasonNumber));
            finalSeasons.addAll(rawSeasons);
          } else {
            final fallbackEps = resourceObj != null
                ? SeasonInfo.parseFromSeasonJson(
                    resourceObj,
                    maxEp: _int(resourceObj['maxEp']),
                    resourceJson: dataObj,
                    allowResourceFallback: true,
                  )
                : const <int>[];
            final fallbackMax = fallbackEps.isNotEmpty
                ? fallbackEps.last
                : (_firstPositive([
                      _int(resourceObj?['maxEp']),
                      _int(dataObj['maxEp']),
                      _int(subj['maxEp']),
                      _int(subj['episodeCount']),
                      _int(subj['totalEpisodes']),
                      int.tryParse(epMatch?.group(1) ?? '') ?? 0,
                    ]) ??
                    0);
            if (fallbackEps.isNotEmpty || fallbackMax > 0) {
              finalSeasons.add(
                SeasonInfo(
                  seasonNumber: 1,
                  maxEp: fallbackMax,
                  episodeNumbers: fallbackEps,
                ),
              );
            }
          }
        }

        final resolvedPath = _firstNonEmpty([
          _str(subj['detailPath']),
          _str(dataObj['detailPath']),
          path,
        ]);

        return SubjectDetailResult(
          subjectId: realId,
          subjectType: effectiveType,
          title: title,
          description: desc,
          coverUrl: coverUrl,
          backdropUrl: stillsUrl,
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
          detailPath: resolvedPath,
          hasResource: hasRes,
          source: source,
          dubs: dubList,
          );
        } catch (_) {
          break;
        }
      }
    }

    return null;
  }

  static Future<StreamPlayResult> fetchPlayStreams({
    required String subjectId,
    String detailPath = '',
    bool isShort = false,
    int? season,
    int? episode,
  }) async {
    var effectivePath = detailPath.trim();
    var realId = subjectId.trim();
    if (realId == '0') realId = '';
    if (realId.isEmpty && effectivePath.isEmpty) {
      return const StreamPlayResult();
    }

    if (effectivePath.isEmpty && realId.isNotEmpty) {
      final d = await fetchSubjectDetail(
        detailPath: '',
        fallbackSubjectId: realId,
      );
      if (d != null && d.detailPath.isNotEmpty) {
        effectivePath = d.detailPath;
      }
    } else if (realId.isEmpty && effectivePath.isNotEmpty) {
      final d = await fetchSubjectDetail(detailPath: effectivePath);
      if (d != null && d.subjectId.isNotEmpty && d.subjectId != '0') {
        realId = d.subjectId;
      }
    }

    final cacheKey = '${realId}_${effectivePath}_${isShort ? 1 : 0}_${season ?? -1}_${episode ?? -1}';
    final cached = _playCache[cacheKey];
    if (cached != null && cached.streams.isNotEmpty) {
      return cached;
    }

    final reqSeason = season ?? (isShort ? 1 : 0);
    final reqEpisode = episode ?? (isShort ? 1 : 0);

    // 1. Primary: Live Lookr gogo-bff endpoints using Lookr's fresh refreshed API token.
    // movieboxph.org / h5-api.aoneroom.com /subject/play currently return HTTP 200 with a
    // 23-second dummy placeholder MP4 (80da52722ee7de7a4303290af6783424.mp4).
    if (realId.isNotEmpty || effectivePath.isNotEmpty) {
      try {
        await LookrApiService.ensureAuthBearer(forceRefresh: false);
        final gogoStreams = (await LookrApiService.fetchStreams(
          subjectId: realId,
          detailPath: effectivePath,
          se: reqSeason,
          ep: reqEpisode,
        ))
            .where((s) => !LookrApiService.isPlaceholderOrDummyStream(
                  s.url,
                  size: s.size,
                  duration: s.duration,
                ))
            .toList();
        if (gogoStreams.isNotEmpty) {
          final defaultStream = gogoStreams
                  .where((s) =>
                      s.url.isNotEmpty && s.resolution.contains('720'))
                  .firstOrNull ??
              gogoStreams.first;
          final res = StreamPlayResult(
            streams: gogoStreams,
            hasResource: true,
            defaultStream: defaultStream,
            httpCode: 200,
          );
          _playCache[cacheKey] = res;
          return res;
        }
      } catch (_) {}
    }

    // 2. Secondary fallback: H5 play endpoints using Lookr's fresh API token (dummy clips blocked).
    final first = await _executePlayRequest(
      subjectId: realId,
      detailPath: effectivePath,
      season: reqSeason,
      episode: reqEpisode,
    );
    final realFirstStreams = first.streams
        .where((s) => !LookrApiService.isPlaceholderOrDummyStream(
              s.url,
              size: s.size,
              duration: s.duration,
            ))
        .toList();
    if (realFirstStreams.isNotEmpty) {
      final res = StreamPlayResult(
        streams: realFirstStreams,
        hasResource: true,
        defaultStream: realFirstStreams.first,
        httpCode: first.httpCode,
        errorMessage: first.errorMessage,
      );
      _playCache[cacheKey] = res;
      return res;
    }

    if (first.httpCode != 401 && first.httpCode != 403) {
      final altSe = (reqSeason != 0 || reqEpisode != 0) ? 0 : 1;
      final altEp = (reqSeason != 0 || reqEpisode != 0) ? 0 : 1;
      final altAttempt = await _executePlayRequest(
        subjectId: realId,
        detailPath: effectivePath,
        season: altSe,
        episode: altEp,
      );
      final realAltStreams = altAttempt.streams
          .where((s) => !LookrApiService.isPlaceholderOrDummyStream(
                s.url,
                size: s.size,
                duration: s.duration,
              ))
          .toList();
      if (realAltStreams.isNotEmpty) {
        final res = StreamPlayResult(
          streams: realAltStreams,
          hasResource: true,
          defaultStream: realAltStreams.first,
          httpCode: altAttempt.httpCode,
          errorMessage: altAttempt.errorMessage,
        );
        _playCache[cacheKey] = res;
        return res;
      }
    }

    return StreamPlayResult(
      streams: const [],
      hasResource: false,
      defaultStream: null,
      httpCode: first.httpCode,
      errorMessage: first.errorMessage,
    );
  }

  static void prefetchPlayStreams({
    required String subjectId,
    String detailPath = '',
    bool isShort = false,
    int? season,
    int? episode,
  }) {
    if (subjectId.trim().isEmpty && detailPath.trim().isEmpty) return;
    fetchPlayStreams(
      subjectId: subjectId,
      detailPath: detailPath,
      isShort: isShort,
      season: season,
      episode: episode,
    );
  }

  static Future<StreamPlayResult> _executePlayRequest({
    required String subjectId,
    required String detailPath,
    required int season,
    required int episode,
  }) async {
    var lastResult = const StreamPlayResult();
    final trimmedPath = detailPath.trim();
    final validId =
        (subjectId.trim().isNotEmpty && subjectId.trim() != '0')
            ? subjectId.trim()
            : '';

    const baseUrls = [_playUrl, _playUrlFallback];
    for (final baseUrl in baseUrls) {
      var requestUrl = validId.isNotEmpty
          ? '$baseUrl?subjectId=$validId&se=$season&ep=$episode'
          : '$baseUrl?detailPath=${Uri.encodeQueryComponent(trimmedPath)}&se=$season&ep=$episode';
      if (trimmedPath.isNotEmpty && validId.isNotEmpty) {
        requestUrl += '&detailPath=${Uri.encodeQueryComponent(trimmedPath)}';
      }

      for (final useAuth in const [false, true]) {
        try {
          final refererUrl = trimmedPath.isNotEmpty
              ? 'https://movieboxph.org/play/$trimmedPath'
              : _referer;
          final headers = <String, String>{
            'accept': '*/*',
            'accept-language': 'en-US,en;q=0.9,hi;q=0.8',
            'content-type': 'application/json',
            'referer': refererUrl,
            'origin': _origin,
            'user-agent': _userAgent,
            'x-client-info': '{"timezone":"Asia/Calcutta"}',
            'x-request-lang': 'en',
            'x-source': '',
          };
          if (useAuth) {
            final lookrBearer =
                await LookrApiService.ensureAuthBearer(forceRefresh: false);
            if (lookrBearer.isEmpty) continue;
            headers['authorization'] = lookrBearer;
          }

          var resp = await http
              .get(Uri.parse(requestUrl), headers: headers)
              .timeout(const Duration(seconds: 12));
          if (useAuth && LookrApiService.isAuthExpiredResponse(resp)) {
            final freshBearer =
                await LookrApiService.ensureAuthBearer(forceRefresh: true);
            if (freshBearer.isNotEmpty) {
              headers['authorization'] = freshBearer;
              resp = await http
                  .get(Uri.parse(requestUrl), headers: headers)
                  .timeout(const Duration(seconds: 12));
            }
          }

          if (resp.statusCode != 200 || resp.body.isEmpty) {
            lastResult = StreamPlayResult(
              httpCode: resp.statusCode,
              errorMessage: 'HTTP ${resp.statusCode}',
            );
            continue;
          }

        final root = jsonDecode(resp.body);
        if (root is! Map<String, dynamic>) continue;
        final dataObj = _asMap(root['data']);
        if (dataObj == null) {
          lastResult = StreamPlayResult(
            httpCode: resp.statusCode,
            errorMessage: _str(root['message'], fallback: 'No stream data'),
          );
          continue;
        }

        final streams = <MovieStream>[];
        _collectStreams(
          dataObj['streams'],
          streams,
          defaultFormat: 'MP4',
          defaultCodec: 'h264',
          prefix: 'stream',
        );
        _collectStreams(
          dataObj['downloads'],
          streams,
          defaultFormat: 'MP4',
          defaultCodec: 'h264',
          prefix: 'dl',
        );
        _collectStreams(
          dataObj['dash'],
          streams,
          defaultFormat: 'DASH',
          defaultCodec: 'hevc',
          prefix: 'dash',
        );
        _collectStreams(
          dataObj['hls'],
          streams,
          defaultFormat: 'HLS',
          defaultCodec: 'h264',
          prefix: 'hls',
        );

        streams.sort((a, b) {
          final aIsDash = a.format.toUpperCase() == 'DASH' ? 1 : 0;
          final bIsDash = b.format.toUpperCase() == 'DASH' ? 1 : 0;
          if (aIsDash != bIsDash) return aIsDash.compareTo(bIsDash);
          final resCmp = b.numericResolution.compareTo(a.numericResolution);
          if (resCmp != 0) return resCmp;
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

        final hlsOnly = streams.isNotEmpty &&
            streams.length <= 2 &&
            streams.every((s) => s.url.toLowerCase().contains('.m3u8'));
        if (hlsOnly) {
          final expanded = await StoryTvApiService.fetchHlsStreamQualities(
            streams.first.url,
            headers: streamPlaybackHeaders,
          );
          if (expanded.length > 1) {
            streams.addAll(expanded);
          }
        }

        final normalizedStreams = MovieStream.normalizeTopQualities(streams)
            .where((s) => !LookrApiService.isPlaceholderOrDummyStream(
                  s.url,
                  size: s.size,
                  duration: s.duration,
                ))
            .toList();
        final hasRes = normalizedStreams.isNotEmpty;
        final res = StreamPlayResult(
          streams: normalizedStreams,
          hasResource: hasRes,
          defaultStream:
              normalizedStreams.isNotEmpty ? normalizedStreams.first : null,
          httpCode: resp.statusCode,
        );
        if (normalizedStreams.isNotEmpty) return res;
        lastResult = res;
      } catch (e) {
        lastResult = StreamPlayResult(errorMessage: e.toString());
      }
      }
    }
    return lastResult;
  }

  static void _collectStreams(
    dynamic arr,
    List<MovieStream> out, {
    required String defaultFormat,
    required String defaultCodec,
    required String prefix,
  }) {
    if (arr is! List) return;
    for (var i = 0; i < arr.length; i++) {
      final item = arr[i];
      if (item is! Map<String, dynamic>) continue;
      final url = _str(item['url']).trim();
      if (url.isEmpty) continue;
      final sizeVal = _int(item['size']);
      final durVal = _int(item['duration']);
      if (LookrApiService.isPlaceholderOrDummyStream(
        url,
        size: sizeVal,
        duration: durVal,
      )) {
        continue;
      }
      final rawRes = _firstNonEmpty([
        _str(item['resolutions']),
        _str(item['resolution']),
        _str(item['quality']),
      ]);
      final resSet = <int>{};
      if (rawRes.isNotEmpty) {
        for (final part in rawRes.split(RegExp(r'[,/|;]+'))) {
          final clean = part.trim();
          if (clean.isEmpty) continue;
          final dimMatch = RegExp(r'(\d+)\s*[xX×]\s*(\d+)').firstMatch(clean);
          if (dimMatch != null) {
            final w = int.tryParse(dimMatch.group(1) ?? '') ?? 0;
            final h = int.tryParse(dimMatch.group(2) ?? '') ?? 0;
            final shortSide = w < h ? w : h;
            if (shortSide >= 144 && shortSide <= 1080) {
              resSet.add(shortSide);
              continue;
            }
          }
          final lower = clean.toLowerCase();
          if (RegExp(r'\b(?:8\s*k|fuhd|4\s*k|uhd|ultra\s*hd|2\s*k|w?qhd)\b')
              .hasMatch(lower)) {
            // Hidden: qualities above 1080p are excluded.
            continue;
          } else if (RegExp(r'\b(?:fhd|full\s*hd)\b').hasMatch(lower)) {
            resSet.add(1080);
          } else if (RegExp(r'\bhd\b').hasMatch(lower) &&
              !RegExp(r'\d{3,4}').hasMatch(lower)) {
            resSet.add(720);
          } else {
            for (final sub in clean.split(RegExp(r'\s+'))) {
              final stripped = sub.replaceAll(
                RegExp(
                  r'\b(?:x264|x265|h\.?264|h\.?265|hevc|av1|vp9)\b',
                  caseSensitive: false,
                ),
                '',
              );
              final v = int.tryParse(stripped.replaceAll(RegExp(r'\D'), ''));
              if (v != null && v >= 144 && v <= 1080) resSet.add(v);
            }
          }
        }
      }
      final resList = resSet.toList()..sort((a, b) => b.compareTo(a));
      final signCookie = _str(item['signCookie']).trim();
      final streamHeaders = (signCookie.isNotEmpty &&
              signCookie.toLowerCase() != 'null')
          ? <String, String>{'Cookie': signCookie}
          : const <String, String>{};
      final baseId = _str(item['id'], fallback: '${prefix}_$i');
      final fmt = _str(item['format'], fallback: defaultFormat);
      final codec = _str(item['codecName'], fallback: defaultCodec);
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
            format: fmt,
            url: url,
            size: cleanSize,
            duration: durVal,
            codecName: codec,
            headers: streamHeaders,
          ),
        );
      } else {
        final isMultiRes = resList.length > 1;
        for (final r in resList) {
          out.add(
            MovieStream(
              id: isMultiRes ? '${baseId}_${r}p' : baseId,
              resolution: '$r',
              format: fmt,
              url: url,
              // Never stamp one manifest/container size identically onto multiple resolutions.
              size: isMultiRes ? 0 : cleanSize,
              duration: durVal,
              codecName: codec,
              headers: streamHeaders,
            ),
          );
        }
      }
    }
  }

  static HomeFeedData parseHomeFeedJson(String jsonString) {
    final root = jsonDecode(jsonString);
    if (root is! Map<String, dynamic>) return const HomeFeedData();
    final dataObj = root['data'];
    if (dataObj is! Map<String, dynamic>) return const HomeFeedData();

    final platforms = <PlatformItem>[];
    final platformList = dataObj['platformList'];
    if (platformList is List) {
      for (final item in platformList) {
        if (item is Map<String, dynamic>) {
          final name = _str(item['name']);
          if (name.isNotEmpty) {
            platforms.add(
              PlatformItem(name: name, uploadBy: _str(item['uploadBy'])),
            );
          }
        }
      }
    }

    final heroBanners = <HeroBanner>[];
    final sections = <CategorySection>[];
    final opList = dataObj['operatingList'];
    if (opList is List) {
      for (var i = 0; i < opList.length; i++) {
        final opObj = opList[i];
        if (opObj is! Map<String, dynamic>) continue;

        final type = _str(opObj['type']);
        final title = _str(opObj['title']).trim();
        final opId = _str(opObj['opId'], fallback: i.toString());
        final genreTopId = _str(opObj['genreTopId']);
        final detailPath = _str(opObj['detailPath']);

        if (type == 'BANNER') {
          final bannerMap = _asMap(opObj['banner']);
          final items = bannerMap?['banners'] ?? bannerMap?['items'];
          if (items is List) {
            for (var bIdx = 0; bIdx < items.length; bIdx++) {
              final bItem = items[bIdx];
              if (bItem is! Map<String, dynamic>) continue;
              final bSubject = _asMap(bItem['subject']);
              final bCustomData = _asMap(bItem['customData']);
              final bImage = _asMap(bItem['image']) ??
                  _asMap(bItem['cover']) ??
                  _asMap(bItem['banner']);

              final rawEmbedded = bItem['subjects'] ??
                  bItem['subjectList'] ??
                  bCustomData?['subjects'];
              final embeddedSubjects = _parseSubjectList(
                rawEmbedded,
                isShortCategory: false,
              )
                  .where(
                    (m) =>
                        m.subjectType != 9 &&
                        m.corner.trim().toLowerCase() != 'live',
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
                embeddedSubjects.isNotEmpty
                    ? embeddedSubjects.first.backdropUrl
                    : '',
              ]);

              final itemCoverUrl = _str(_asMap(bItem['cover'])?['url']);
              final posterUrl = _firstNonEmpty([
                _str(_asMap(bSubject?['cover'])?['url']),
                if (itemCoverUrl != backdropUrl) itemCoverUrl,
                if (bSubject == null && embeddedSubjects.isNotEmpty)
                  embeddedSubjects.first.coverUrl,
                backdropUrl,
              ]);

              if (backdropUrl.isEmpty && posterUrl.isEmpty) continue;

              final deepLink = _firstNonEmpty([
                _str(bItem['deepLink']),
                _str(bSubject?['deepLink']),
                _str(bItem['moreDeepLink']),
                _str(_asMap(bItem['more'])?['deepLink']),
                _str(bCustomData?['deepLink']),
                _str(bItem['jumpUrl']),
                _str(bItem['url']),
              ]);

              final dlLower = deepLink.toLowerCase();
              final titleLower = bannerTitle.toLowerCase();
              final hasValidDlTarget = dlLower.contains('/detail/') ||
                  dlLower.contains('/rank/') ||
                  dlLower.contains('/category') ||
                  dlLower.contains('/staff') ||
                  dlLower.contains('subjectid=') ||
                  dlLower.contains('categorytype=') ||
                  dlLower.contains('genretopid=') ||
                  dlLower.contains('rankinglistid=') ||
                  dlLower.contains('staffid=');
              final isPromo = dlLower.contains('/web/web') ||
                  dlLower.contains('type=/web') ||
                  dlLower.contains('%2fweb%2f') ||
                  dlLower.contains('/post/detail') ||
                  dlLower.contains('type=/post') ||
                  dlLower.contains('%2fpost%2f') ||
                  dlLower.contains('invite-friends') ||
                  dlLower.contains('fission_reward') ||
                  dlLower.contains('spaactivity') ||
                  dlLower.contains('movieboxhd') ||
                  dlLower.contains('tvdownload') ||
                  ((dlLower.startsWith('http://') ||
                          dlLower.startsWith('https://')) &&
                      !hasValidDlTarget) ||
                  titleLower.contains('free premium') ||
                  titleLower.contains('get premium') ||
                  titleLower.contains('invite new friends') ||
                  titleLower.contains('watch on tv');
              if (isPromo) continue;

              final deepLinkParams = MovieBoxDeepLinkParser.parseParams(deepLink);
              final parsedRoute = deepLink.isNotEmpty
                  ? MovieBoxDeepLinkParser.parse(
                      deepLink,
                      fallbackTitle: bannerTitle,
                      fallbackTabId: '0',
                    )
                  : null;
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

              final urlPathMatch =
                  RegExp(r'/detail/([^/?#]+)').firstMatch(deepLink);
              final rawDetailPath = _firstNonEmpty([
                cleanPath(_str(bSubject?['detailPath'])),
                cleanPath(_str(bItem['detailPath'])),
                cleanPath(routeDetail?.detailPath ?? ''),
                cleanPath(deepLinkParams['detailPath'] ?? ''),
                cleanPath(urlPathMatch?.group(1) ?? ''),
              ]);

              final rawTabId = _firstNonEmpty([
                _str(bItem['tabId']),
                deepLinkParams['tabId'] ?? '',
                if (parsedRoute is RankAllDeepLinkRoute) parsedRoute.tabId,
                '0',
              ]);

              final rawRankingListId = _firstNonEmpty([
                _str(bItem['rankingListId']),
                _str(bCustomData?['rankingListId']),
                deepLinkParams['rankingListId'] ?? '',
                if (parsedRoute is RankAllDeepLinkRoute)
                  parsedRoute.rankingListId,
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
                if (parsedRoute is HomeCategoryDeepLinkRoute)
                  parsedRoute.categoryType,
              ]);

              final rawStaffId = _firstNonEmpty([
                _str(bItem['staffId']),
                deepLinkParams['staffId'] ?? '',
                if (parsedRoute is StaffProfileDeepLinkRoute)
                  parsedRoute.staffId,
              ]);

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
              ]);

              final bSubjectType = _int(bSubject?['subjectType']) > 0
                  ? _int(bSubject?['subjectType'])
                  : (_int(bItem['subjectType']) > 0
                      ? _int(bItem['subjectType'])
                      : ((routeDetail?.subjectType ?? 0) > 0
                          ? routeDetail!.subjectType
                          : (int.tryParse(
                                  deepLinkParams['subjectType'] ?? '') ??
                              0)));

              final lowerGenre = bGenre.toLowerCase();
              final lowerCorner = bCorner.toLowerCase();

              final isMusicHint = bSubjectType == 6 ||
                  lowerGenre.contains('music') ||
                  lowerGenre.contains('song') ||
                  dlLower.contains('/music') ||
                  dlLower.contains('/song');
              final isShortsHint = bSubjectType == 7 ||
                  dlLower.contains('/shorts/detail');
              final isKidsHint = bSubjectType == 5 ||
                  lowerGenre.contains('kids') ||
                  lowerGenre.contains('cartoon');
              final isSportsHint = bSubjectType == 9 ||
                  lowerGenre.contains('sport') ||
                  lowerCorner.trim() == 'live';

              final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
                  .firstMatch(bCorner);
              final isSeries = !isMusicHint &&
                  bSubjectType != 1 &&
                  (bSubjectType == 2 ||
                      isShortsHint ||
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

              if (effectiveType == 9 || lowerCorner.trim() == 'live') {
                continue;
              }

              final hasMediaSubject = bSubject != null ||
                  rawSubjectId.isNotEmpty ||
                  rawDetailPath.isNotEmpty;
              final itemTypeRaw = _str(bItem['type']).trim().toUpperCase();

              final HeroBannerContentType analyzedContentType;
              if (parsedRoute is RankAllDeepLinkRoute ||
                  rawRankingListId.isNotEmpty) {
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
                HeroBannerContentType.movie =>
                  effectiveType == 5 ? 'Kids' : 'Movie',
                HeroBannerContentType.unknown =>
                  deepLink.isNotEmpty ? 'Featured' : '',
              };

              final hasNavigableTarget = hasMediaSubject ||
                  deepLink.isNotEmpty ||
                  rawCategoryType.isNotEmpty ||
                  rawRankingListId.isNotEmpty ||
                  rawStaffId.isNotEmpty ||
                  embeddedSubjects.isNotEmpty ||
                  bannerTitle.isNotEmpty;
              if (!hasNavigableTarget) continue;

              final rawRating = _str(bSubject?['imdbRatingValue']).trim();
              final rating =
                  (rawRating.isEmpty || rawRating == '0') ? '' : rawRating;

              heroBanners.add(
                HeroBanner(
                  id: rawSubjectId.isNotEmpty
                      ? rawSubjectId
                      : _str(bItem['id'], fallback: 'classic_banner_$bIdx'),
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
                ),
              );
            }
          }
        } else if (type == 'SUBJECTS_MOVIE' || type == 'APPOINTMENT_LIST') {
          final subjects = opObj['subjects'];
          final movies = _parseSubjectList(
            subjects,
            isShortCategory: false,
          );
          if (movies.isNotEmpty) {
            sections.add(
              CategorySection(
                id: opId,
                title: _cleanTitle(title),
                type: type,
                items: movies,
                genreTopId: genreTopId,
                detailPath: detailPath,
                opId: opId,
              ),
            );
          }
        } else if (type == 'CUSTOM') {
          final customData = _asMap(opObj['customData']);
          final customItems = customData?['items'];
          final movies = <MovieItem>[];
          if (customItems is List) {
            const isShortCategory = false;
            for (var cIdx = 0; cIdx < customItems.length; cIdx++) {
              final cItem = customItems[cIdx];
              if (cItem is! Map<String, dynamic>) continue;
              final cSubject = _asMap(cItem['subject']);
              final MovieItem parsed;
              if (cSubject != null) {
                parsed = _parseMovieItem(cSubject, isShort: isShortCategory);
              } else {
                final cImgObj = _asMap(cItem['image']);
                final cImg = _str(cImgObj?['url']);
                final cCorner = _firstNonEmpty([
                  _extractCornerText(cItem['corner']),
                  _extractCornerText(cItem['cornerTag']),
                ]);
                final cDubs = _parseDubs(
                  cItem['dubs'],
                  fallbackSubjectId: _str(cItem['id'], fallback: cIdx.toString()),
                );
                parsed = MovieItem(
                  id: _str(cItem['id'], fallback: cIdx.toString()),
                  title: _str(cItem['title']),
                  coverUrl: cImg,
                  backdropUrl: cImg,
                  genre: _str(cItem['genre']),
                  country: _str(cItem['countryName']),
                  corner: cCorner,
                  isShort: isShortCategory,
                  coverWidth: _int(cImgObj?['width']),
                  coverHeight: _int(cImgObj?['height']),
                  dubs: cDubs,
                  language: _firstNonEmpty([
                    _str(cItem['language']),
                    _str(cItem['lanName']),
                    _str(cItem['lan']),
                    _str(cItem['lang']),
                    _str(cItem['dubLanguage']),
                    _str(cItem['audio']),
                  ]),
                );
              }
              if (parsed.title.isNotEmpty && parsed.coverUrl.isNotEmpty) {
                movies.add(parsed);
              }
            }
          }
          if (movies.isNotEmpty) {
            sections.add(
              CategorySection(
                id: opId,
                title: _cleanTitle(title),
                type: type,
                items: movies,
                genreTopId: genreTopId,
                detailPath: detailPath,
                opId: opId,
              ),
            );
          }
        }
      }
    }

    return HomeFeedData(
      heroBanners: heroBanners,
      platforms: platforms,
      sections: sections,
    );
  }

  static List<MovieItem> _parseSubjectList(
    dynamic subjects, {
    required bool isShortCategory,
  }) {
    final list = <MovieItem>[];
    if (subjects is! List) return list;
    for (final raw in subjects) {
      if (raw is Map<String, dynamic>) {
        final movie = _parseMovieItem(raw, isShort: isShortCategory);
        if (movie.title.isNotEmpty && movie.coverUrl.isNotEmpty) {
          list.add(movie);
        }
      }
    }
    return list;
  }

  static List<DubLanguage> _parseDubs(
    dynamic rawDubs, {
    String fallbackSubjectId = '',
  }) {
    if (rawDubs is! List) return const [];
    final out = <DubLanguage>[];
    for (final d in rawDubs) {
      if (d is! Map<String, dynamic>) continue;
      final original = d['original'] == true;
      final subId = _firstNonEmpty([
        _str(d['subjectId']),
        _str(d['id']),
        _str(d['targetId']),
        original ? fallbackSubjectId : '',
      ]);
      final lanName = _str(d['lanName']);
      final lanCode = _str(d['lanCode']);
      final detailPath = _str(d['detailPath']);
      if (lanName.isNotEmpty || subId.isNotEmpty) {
        out.add(
          DubLanguage(
            subjectId: subId,
            lanName: lanName,
            lanCode: lanCode,
            original: original,
            detailPath: detailPath,
          ),
        );
      }
    }
    return out;
  }

  static MovieItem _parseMovieItem(
    Map<String, dynamic> sObj, {
    required bool isShort,
  }) {
    final subjectId = _str(sObj['subjectId']);
    final title = _str(sObj['title']);
    final description = _str(sObj['description']);
    final releaseDate = _str(sObj['releaseDate']);
    final releaseYear =
        releaseDate.length >= 4 ? releaseDate.substring(0, 4) : '2026';
    final rawRating = _str(sObj['imdbRatingValue'], fallback: '7.5');
    final rating = (rawRating.isEmpty || rawRating == '0') ? '7.8' : rawRating;

    final coverObj = _asMap(sObj['cover']);
    final stillsObj = _asMap(sObj['stills']);
    final imageObj = _asMap(sObj['image']);
    final coverUrl = _firstNonEmpty([
      _str(coverObj?['url']),
      _str(imageObj?['url']),
    ]);
    final stillsUrl = _str(stillsObj?['url']).isNotEmpty
        ? _str(stillsObj?['url'])
        : coverUrl;
    final coverWidth = _int(coverObj?['width']) > 0
        ? _int(coverObj?['width'])
        : _int(imageObj?['width']);
    final coverHeight = _int(coverObj?['height']) > 0
        ? _int(coverObj?['height'])
        : _int(imageObj?['height']);

    final genre = _str(sObj['genre'], fallback: 'Drama, Action');
    final country = _str(sObj['countryName']);
    final corner = _firstNonEmpty([
      _extractCornerText(sObj['corner']),
      _extractCornerText(sObj['cornerTag']),
    ]);
    final duration = _formatDuration(_int(sObj['duration']));
    final source = _str(sObj['source']);
    final uploadBy = _str(sObj['uploadBy']);

    final parsedDubs = _parseDubs(
      sObj['dubs'],
      fallbackSubjectId: subjectId,
    );

    final rawSubjectType = _int(sObj['subjectType']);
    final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
        .firstMatch(corner);
    final totalEp = int.tryParse(epMatch?.group(1) ?? '') ??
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
                        genre.toLowerCase().contains('wrestling') ||
                        genre.toLowerCase().contains('live')
                    ? 9
                    : (totalEp > 1 ||
                            corner.toLowerCase().contains('season') ||
                            genre.toLowerCase().contains('series')
                        ? 2
                        : 1))));

    final isSeriesItem = effectiveSubjectType != 6 &&
        effectiveSubjectType != 1 &&
        (effectiveSubjectType == 2 ||
            effectiveSubjectType == 7 ||
            totalEp > 1 ||
            epMatch != null ||
            corner.toLowerCase().contains('season') ||
            genre.toLowerCase().contains('series'));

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
      duration: duration,
      isShort: effectiveSubjectType == 7,
      detailPath: _str(sObj['detailPath']),
      source: source,
      uploadBy: uploadBy,
      coverWidth: coverWidth,
      coverHeight: coverHeight,
      totalEpisodes: totalEp,
      isSeries: isSeriesItem,
      subjectType: effectiveSubjectType,
      dubs: parsedDubs,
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

  static int? _firstPositive(List<int> vals) {
    for (final v in vals) {
      if (v > 0) return v;
    }
    return null;
  }

  static String _nonZero(String v) => (v.isEmpty || v == '0') ? '' : v;

  static String _firstNonEmpty(List<String> values) {
    for (final v in values) {
      if (v.trim().isNotEmpty) return v.trim();
    }
    return '';
  }
}
