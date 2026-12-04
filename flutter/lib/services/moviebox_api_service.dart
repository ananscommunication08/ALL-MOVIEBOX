import 'dart:convert';
import 'package:crypto/crypto.dart';
import 'package:flutter/services.dart' show rootBundle;
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class MovieBoxApiService {
  MovieBoxApiService._();

  static const String _homeUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/home';
  static const String _homeFallbackUrl =
      'https://movieboxph.org/wefeed-h5api-bff/home';
  static const String _rankingUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/ranking-list/content';
  static const String _rankingFallbackUrl =
      'https://movieboxph.org/wefeed-h5api-bff/ranking-list/content';
  static const String _suggestUrl =
      'https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/search-suggest';

  static const String _fallbackAuthToken =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEzNzc5NDUxNDIxODgwNDAwNDgsImF0cCI6MywiZXh0IjoiMTc4OTkwNTk2NyIsImV4cCI6MTc5NzY4MTk2NywiaWF0IjoxNzg5OTA1NjY3fQ.nu-oeO3EcNKS1WUqxDeH2MKM7-v9-l1EPTvSmlQNiio';

  static const String _userAgent =
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36';
  static const String _origin = 'https://movieboxph.org';
  static const String _referer = 'https://movieboxph.org/';

  static String _cachedSessionToken = '';
  static DateTime? _tokenUpdatedAt;
  static HomeFeedData? _cachedBundledFeed;

  static String _generateClientToken() {
    final nowSec = DateTime.now().millisecondsSinceEpoch ~/ 1000;
    final reversed = nowSec.toString().split('').reversed.join();
    final digest = md5.convert(utf8.encode(reversed)).toString();
    return '$nowSec,$digest';
  }

  static Future<void> _ensureFreshToken() async {
    final now = DateTime.now();
    if (_cachedSessionToken.isNotEmpty &&
        _tokenUpdatedAt != null &&
        now.difference(_tokenUpdatedAt!).inMinutes < 30) {
      return;
    }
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
      final xUser = resp.headers['x-user'];
      if (xUser != null && xUser.isNotEmpty) {
        final decoded = jsonDecode(xUser);
        if (decoded is Map<String, dynamic>) {
          final tok = (decoded['token'] ?? '').toString();
          if (tok.isNotEmpty) {
            _cachedSessionToken = tok;
            _tokenUpdatedAt = DateTime.now();
          }
        }
      }
    } catch (_) {
      // Fallback auth token handles requests if session renewal fails
    }
  }

  static Map<String, String> _buildHeaders() {
    final headers = <String, String>{
      'Accept': '*/*',
      'Content-Type': 'application/json',
      'Origin': _origin,
      'Referer': _referer,
      'User-Agent': _userAgent,
      'x-client-info': '{"timezone":"Asia/Calcutta"}',
      'x-request-lang': 'en',
      'x-client-token': _generateClientToken(),
      'Cache-Control': 'no-cache',
    };
    if (_cachedSessionToken.isNotEmpty) {
      headers['Authorization'] = 'Bearer $_cachedSessionToken';
      headers['x-user'] =
          '{"token":"$_cachedSessionToken","userType":0,"appType":3}';
      headers['Cookie'] =
          'token=$_cachedSessionToken; moviebox_web_tk=$_cachedSessionToken; NEXT_LOCALE=en';
    } else {
      headers['Authorization'] = _fallbackAuthToken;
    }
    return headers;
  }

  static Future<HomeFeedData> fetchHomeFeed() async {
    await _ensureFreshToken();
    const endpoints = [_homeUrl, _homeFallbackUrl];

    for (final url in endpoints) {
      try {
        final response = await http
            .get(Uri.parse(url), headers: _buildHeaders())
            .timeout(const Duration(seconds: 12));

        final returnedUser = response.headers['x-user'];
        if (returnedUser != null && returnedUser.isNotEmpty) {
          try {
            final parsedUser = jsonDecode(returnedUser);
            if (parsedUser is Map<String, dynamic>) {
              final tok = (parsedUser['token'] ?? '').toString();
              if (tok.isNotEmpty) {
                _cachedSessionToken = tok;
                _tokenUpdatedAt = DateTime.now();
              }
            }
          } catch (_) {}
        }

        if (response.statusCode == 200 && response.body.isNotEmpty) {
          final parsed = parseHomeFeedJson(response.body);
          if (parsed.sections.isNotEmpty || parsed.heroBanners.isNotEmpty) {
            return parsed;
          }
        }
      } catch (_) {
        // Try next mirror or bundled fallback
      }
    }

    return loadBundledHomeFeed();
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

    final endpoints = [
      '$_rankingUrl?id=$cleanId&page=$page&perPage=$perPage',
      '$_rankingFallbackUrl?id=$cleanId&page=$page&perPage=$perPage',
    ];

    for (final url in endpoints) {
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
      } catch (_) {
        // Try fallback mirror
      }
    }
    return (<MovieItem>[], false);
  }

  static Future<HomeFeedData> loadBundledHomeFeed() async {
    if (_cachedBundledFeed != null) return _cachedBundledFeed!;
    try {
      final raw = await rootBundle.loadString('assets/data/default_home.json');
      final parsed = parseHomeFeedJson(raw);
      _cachedBundledFeed = parsed;
      return parsed;
    } catch (_) {
      return const HomeFeedData();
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
          final items = bannerMap?['items'];
          if (items is List) {
            for (var bIdx = 0; bIdx < items.length; bIdx++) {
              final bItem = items[bIdx];
              if (bItem is! Map<String, dynamic>) continue;
              final bSubject = _asMap(bItem['subject']);
              final bImage = _asMap(bItem['image']);

              final bannerTitle = _str(bItem['title']).isNotEmpty
                  ? _str(bItem['title'])
                  : _str(bSubject?['title'], fallback: 'MovieBox Feature');
              final backdropUrl = _str(bImage?['url']).isNotEmpty
                  ? _str(bImage?['url'])
                  : _str(_asMap(bSubject?['stills'])?['url']);
              final posterUrl =
                  _str(_asMap(bSubject?['cover'])?['url']).isNotEmpty
                      ? _str(_asMap(bSubject?['cover'])?['url'])
                      : backdropUrl;
              final rDate = _str(bSubject?['releaseDate']);
              final rYear = rDate.length >= 4 ? rDate.substring(0, 4) : '2026';
              final bGenre = _str(bSubject?['genre'], fallback: 'Action');
              final bCorner = _str(bSubject?['corner']);
              final bSubjectType = _int(bSubject?['subjectType']) > 0
                  ? _int(bSubject?['subjectType'])
                  : _int(bItem['subjectType']);

              final effectiveType = bSubjectType > 0
                  ? bSubjectType
                  : (bCorner.toLowerCase().contains('short')
                      ? 7
                      : (bGenre.toLowerCase().contains('series') ||
                              bGenre.toLowerCase().contains('tv show')
                          ? 2
                          : 1));

              final isSeries = effectiveType == 2 ||
                  effectiveType == 7 ||
                  RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
                      .hasMatch(bCorner) ||
                  bCorner.toLowerCase().contains('season') ||
                  bGenre.toLowerCase().contains('series');

              final rawSubjectId = _firstNonEmpty([
                _nonZero(_str(bSubject?['subjectId'])),
                _nonZero(_str(bItem['subjectId'])),
                _nonZero(_str(bSubject?['id'])),
                _nonZero(_str(bItem['id'])),
              ]);

              final rawDetailPath = _firstNonEmpty([
                _str(bSubject?['detailPath']),
                _str(bItem['detailPath']),
              ]);

              if (backdropUrl.isNotEmpty || posterUrl.isNotEmpty) {
                heroBanners.add(
                  HeroBanner(
                    id: rawSubjectId.isNotEmpty
                        ? rawSubjectId
                        : _str(bItem['id'], fallback: bIdx.toString()),
                    title: bannerTitle,
                    description: _str(bSubject?['description']),
                    backdropUrl:
                        backdropUrl.isNotEmpty ? backdropUrl : posterUrl,
                    posterUrl: posterUrl.isNotEmpty ? posterUrl : backdropUrl,
                    subjectId: rawSubjectId,
                    rating:
                        _str(bSubject?['imdbRatingValue'], fallback: '8.2'),
                    genre: bGenre,
                    releaseDate: rDate,
                    releaseYear: rYear,
                    country: _str(bSubject?['countryName']),
                    corner: bCorner,
                    detailPath: rawDetailPath,
                    isSeries: isSeries,
                    subjectType: effectiveType,
                  ),
                );
              }
            }
          }
        } else if (type == 'SUBJECTS_MOVIE' || type == 'APPOINTMENT_LIST') {
          final subjects = opObj['subjects'];
          final movies = _parseSubjectList(
            subjects,
            isShortCategory: title.toLowerCase().contains('short'),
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
            final isShortCategory = title.toLowerCase().contains('short');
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
                parsed = MovieItem(
                  id: _str(cItem['id'], fallback: cIdx.toString()),
                  title: _str(cItem['title']),
                  coverUrl: cImg,
                  backdropUrl: cImg,
                  isShort: isShortCategory,
                  coverWidth: _int(cImgObj?['width']),
                  coverHeight: _int(cImgObj?['height']),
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
    final corner = _str(sObj['corner']);
    final duration = _formatDuration(_int(sObj['duration']));
    final source = _str(sObj['source']);
    final uploadBy = _str(sObj['uploadBy']);

    final isShortMovie = isShort ||
        (source.toLowerCase() == 'ugc-anime.com' &&
            uploadBy.toLowerCase() == 'minitv') ||
        title.toLowerCase().contains('short') ||
        genre.toLowerCase().contains('short');

    final rawSubjectType = _int(sObj['subjectType']);
    final epMatch = RegExp(r'\b(\d+)\s*(?:EP|ep|Episodes|Ep)\b')
        .firstMatch(corner);
    final totalEp = int.tryParse(epMatch?.group(1) ?? '') ??
        (_int(sObj['totalEpisodes']) > 0
            ? _int(sObj['totalEpisodes'])
            : _int(sObj['maxEp']));

    final effectiveSubjectType = rawSubjectType > 0
        ? rawSubjectType
        : (isShortMovie || corner.toLowerCase().contains('short')
            ? 7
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
                            : 1)))));

    final isSeriesItem = effectiveSubjectType == 2 ||
        effectiveSubjectType == 7 ||
        totalEp > 1 ||
        epMatch != null ||
        corner.toLowerCase().contains('season') ||
        genre.toLowerCase().contains('series');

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
      isShort: isShortMovie || effectiveSubjectType == 7,
      detailPath: _str(sObj['detailPath']),
      source: source,
      uploadBy: uploadBy,
      coverWidth: coverWidth,
      coverHeight: coverHeight,
      totalEpisodes: totalEp,
      isSeries: isSeriesItem,
      subjectType: effectiveSubjectType,
    );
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

  static String _nonZero(String v) => (v.isEmpty || v == '0') ? '' : v;

  static String _firstNonEmpty(List<String> values) {
    for (final v in values) {
      if (v.trim().isNotEmpty) return v.trim();
    }
    return '';
  }
}
