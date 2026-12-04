import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class StoryTvApiService {
  StoryTvApiService._();

  static const String _baseUrl = 'https://elitemods-tv.onrender.com';
  static const String _authToken =
      'Bearer eyJhbGciOiJIUzI1NiJ9.eyJjcmVhdGVkRGF0ZSI6IkZyaSBKdW4gMTIgMDc6MDQ6MTAgVVRDIDIwMjYiLCJzZXNzaW9uSWQiOiIxNTI0MDExNDMiLCJkZXZpY2VJZCI6IjI4MDhkNDliN2UwOGI3MTYiLCJzdWIiOiIxMTYwMDQ2NDciLCJleHAiOjE3ODE1MDcwNTB9._GKqF_5WtYkgAIJVhkt3L27t9fvgLkFtfgaOLSPsrOA';

  static int activeLanguageId = 2;
  static final Map<String, String> _episodeStreamCache = {};
  static final Map<int, bool> _initializedLangs = {};

  static Map<String, String> _headers({String deviceId = 'a6229bad5c179d51'}) {
    final ts = (DateTime.now().millisecondsSinceEpoch ~/ 1000).toString();
    return {
      'Authorization': _authToken,
      'appVersion': '62',
      'os': 'Android 13 (API 33)',
      'deviceId': deviceId,
      'platform': '0',
      'iamsinu': 'iamsinu',
      'network_type': 'WIFI',
      'Accept': 'application/json',
      'Content-Type': 'application/json',
      'User-Agent': 'ktor-client',
      'ts': ts,
    };
  }

  static String _cleanShowId(String showId) {
    final digits = showId.replaceAll(RegExp(r'[^0-9]'), '');
    return digits.isNotEmpty ? digits : showId.trim();
  }

  static Future<List<StoryTvLanguage>> fetchLanguages() async {
    try {
      final resp = await http
          .get(Uri.parse('$_baseUrl/userservice/v1/languages'),
              headers: _headers())
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      final langArr =
          data is Map<String, dynamic> ? data['languages'] : null;
      if (langArr is! List) return [];
      final list = <StoryTvLanguage>[];
      for (final item in langArr) {
        if (item is Map<String, dynamic>) {
          final id = item['langId'] is int ? item['langId'] as int : 0;
          final title = (item['title'] ?? '').toString();
          if (id > 0 && title.isNotEmpty) {
            list.add(
              StoryTvLanguage(
                langId: id,
                title: title,
                thumbnailUrl: (item['thumbnailUrl'] ?? '').toString(),
                isPreSelected: item['isPreSelected'] == true,
              ),
            );
          }
        }
      }
      return list;
    } catch (_) {
      return [];
    }
  }

  static Future<bool> selectLanguage(int langId) async {
    activeLanguageId = langId;
    try {
      final resp = await http
          .post(
            Uri.parse('$_baseUrl/userservice/v1/language/select?langId=$langId'),
            headers: _headers(),
            body: jsonEncode({'langId': langId}),
          )
          .timeout(const Duration(seconds: 10));
      return resp.statusCode >= 200 && resp.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  static Future<(List<MovieItem>, bool)> fetchExploreShows({
    int page = 0,
    int size = 30,
  }) async {
    if (page == 0 && activeLanguageId > 0) {
      await selectLanguage(activeLanguageId);
    }
    final url =
        '$_baseUrl/feedservice/v2/explore/shows?page=$page&size=$size&intCount=0';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 15));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      final contentArr =
          data is Map<String, dynamic> ? data['content'] : null;
      if (contentArr is! List) return (<MovieItem>[], false);

      final items = <MovieItem>[];
      for (var i = 0; i < contentArr.length; i++) {
        final wrapper = contentArr[i];
        if (wrapper is! Map<String, dynamic>) continue;
        final inner = wrapper['data'];
        if (inner is! Map<String, dynamic>) continue;
        final showInfo = inner['showInfo'];
        if (showInfo is! Map<String, dynamic>) continue;
        final contentInfo = inner['contentInfo'] is Map<String, dynamic>
            ? inner['contentInfo'] as Map<String, dynamic>
            : null;

        final showId = (showInfo['id'] ?? '').toString();
        final title = (showInfo['title'] ?? '').toString();
        if (showId.isEmpty && title.isEmpty) continue;

        final imageUrl = (showInfo['imageUrl'] ?? '').toString();
        final numEps = showInfo['numOfEpisodes'] is int
            ? showInfo['numOfEpisodes'] as int
            : 0;
        final meta = showInfo['metadata'];
        final genre =
            meta is Map<String, dynamic> ? (meta['genre'] ?? '').toString() : '';
        final tagsList = <String>[];
        if (meta is Map<String, dynamic> && meta['tags'] is List) {
          for (final t in meta['tags'] as List) {
            final clean = t.toString().trim();
            if (clean.isNotEmpty) tagsList.add(clean);
          }
        }
        final epsIdx =
            contentInfo?['index'] is int ? contentInfo!['index'] as int : 0;
        final rawEpsUrl = (contentInfo?['epsUrl'] ?? '').toString();
        final epsUrl = epsIdx == 1 ? rawEpsUrl : '';
        final realTag = genre.isNotEmpty
            ? genre
            : (tagsList.isNotEmpty ? tagsList.first : 'Drama');

        items.add(
          MovieItem(
            id: showId.isNotEmpty ? showId : 'storytv_$i',
            title: title,
            description: tagsList.join(' • '),
            coverUrl: imageUrl,
            backdropUrl: imageUrl,
            genre: realTag,
            country: 'Story TV',
            corner: '',
            isShort: true,
            detailPath: showId,
            directUrl: epsUrl,
            source: 'storytv',
            uploadBy: 'StoryTV',
            totalEpisodes: numEps,
            isSeries: true,
            isStoryTvServer: true,
            subjectType: 7,
          ),
        );
      }

      return (items, items.length >= size);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  static Future<(int, List<DramaEpisodeItem>)> fetchEpisodeList(
      String showId) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return (0, <DramaEpisodeItem>[]);
    final url = '$_baseUrl/feedservice/v1/episode/list/$cleanId';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (0, <DramaEpisodeItem>[]);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (0, <DramaEpisodeItem>[]);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (0, <DramaEpisodeItem>[]);
      final epCount = data['epCount'] is int ? data['epCount'] as int : 0;
      final epArr = data['data'];
      final eps = <DramaEpisodeItem>[];
      if (epArr is List) {
        for (var i = 0; i < epArr.length; i++) {
          final obj = epArr[i];
          if (obj is! Map<String, dynamic>) continue;
          final idx = obj['index'] is int ? obj['index'] as int : (i + 1);
          final title = (obj['epTitle'] ?? '').toString().trim();
          eps.add(
            DramaEpisodeItem(
              index: idx,
              title: title.isNotEmpty ? title : 'Episode $idx',
            ),
          );
        }
      }
      return (epCount > 0 ? epCount : eps.length, eps);
    } catch (_) {
      return (0, <DramaEpisodeItem>[]);
    }
  }

  static Future<List<DramaEpisodeItem>> fetchEpisodeMetadata(
    String showId, {
    int cursor = 0,
  }) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return [];
    final url =
        '$_baseUrl/feedservice/v1/episode/metadata/$cleanId?cursor=$cursor&dir=NEXT';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      if (data is! Map<String, dynamic>) return [];
      final arr =
          data['content'] ?? data['metadata'] ?? data['data'];
      if (arr is! List) return [];

      final list = <DramaEpisodeItem>[];
      for (var i = 0; i < arr.length; i++) {
        final obj = arr[i];
        if (obj is! Map<String, dynamic>) continue;
        final idx = obj['index'] is int ? obj['index'] as int : (i + 1);
        final epsTitle = (obj['epsTitle'] ?? obj['title'] ?? '').toString().trim();
        final streamUrl =
            (obj['epsUrl'] ?? obj['url'] ?? '').toString().trim();
        final thumb =
            (obj['thumb'] ?? obj['imageUrl'] ?? '').toString().trim();
        final subTxt = (obj['subTxt'] ?? '').toString().trim();
        if (streamUrl.isNotEmpty) {
          _episodeStreamCache['${cleanId}_$idx'] = streamUrl;
        }
        list.add(
          DramaEpisodeItem(
            index: idx,
            id: (obj['contentId'] ?? '').toString(),
            title: epsTitle.isNotEmpty ? epsTitle : 'Episode $idx',
            url: streamUrl,
            thumb: thumb,
            subtitlesUrl: subTxt,
          ),
        );
      }
      return list;
    } catch (_) {
      return [];
    }
  }

  static Future<String?> fetchEpisodeStream(
    String showId,
    int episodeIndex, {
    bool forceRefresh = false,
  }) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return null;
    final cacheKey = '${cleanId}_$episodeIndex';
    if (!forceRefresh) {
      final cached = _episodeStreamCache[cacheKey];
      if (cached != null && cached.isNotEmpty) return cached;
    }

    final alignedCursor = ((episodeIndex - 1) ~/ 5) * 5;
    var metadata = await fetchEpisodeMetadata(
      cleanId,
      cursor: alignedCursor < 0 ? 0 : alignedCursor,
    );
    var found = metadata.where((e) => e.index == episodeIndex).firstOrNull;
    if (found == null || found.url.isEmpty) {
      final offsetCursor = (episodeIndex - 1) < 0 ? 0 : (episodeIndex - 1);
      if (offsetCursor != alignedCursor) {
        metadata = await fetchEpisodeMetadata(cleanId, cursor: offsetCursor);
        found = metadata.where((e) => e.index == episodeIndex).firstOrNull;
      }
    }
    final url = found?.url.trim();
    if (url != null && url.isNotEmpty) {
      _episodeStreamCache[cacheKey] = url;
      return url;
    }
    return null;
  }

  static Future<List<MovieStream>> fetchHlsStreamQualities(
      String masterUrl) async {
    if (!masterUrl.toLowerCase().contains('.m3u8')) return [];
    try {
      final resp = await http
          .get(Uri.parse(masterUrl))
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode != 200 ||
          !resp.body.contains('#EXT-X-STREAM-INF')) {
        return [];
      }
      final idx = masterUrl.indexOf('master.m3u8');
      final baseDir = idx >= 0
          ? masterUrl.substring(0, idx)
          : masterUrl.substring(0, masterUrl.lastIndexOf('/') + 1);
      final streams = <MovieStream>[];
      final lines = resp.body.split('\n');
      var currentRes = '';
      var currentBw = 0;

      for (final rawLine in lines) {
        final line = rawLine.trim();
        if (line.startsWith('#EXT-X-STREAM-INF:')) {
          final resM = RegExp(r'RESOLUTION=(\d+)[xX](\d+)').firstMatch(line);
          if (resM != null) {
            currentRes = '${resM.group(1)} × ${resM.group(2)}';
          } else {
            currentRes = '';
          }
          final bwM = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
          currentBw = int.tryParse(bwM?.group(1) ?? '') ?? 0;
        } else if (line.isNotEmpty && !line.startsWith('#')) {
          if (currentRes.isNotEmpty) {
            final fullUrl =
                (line.startsWith('http://') || line.startsWith('https://'))
                    ? line
                    : '$baseDir$line';
            streams.add(
              MovieStream(
                id: 'storytv_hls_${currentRes.replaceAll(' ', '')}',
                resolution: currentRes,
                format: 'HLS',
                url: fullUrl,
                size: currentBw,
              ),
            );
          }
          currentRes = '';
          currentBw = 0;
        }
      }

      streams.sort(
          (a, b) => b.numericResolution.compareTo(a.numericResolution));
      return streams;
    } catch (_) {
      return [];
    }
  }

  static Future<List<MovieItem>> _searchShowsForLanguage(
    String encodedQuery,
    int langId,
  ) async {
    final devId = 'storytv_lang_$langId';
    if (_initializedLangs[langId] != true) {
      try {
        await http
            .post(
              Uri.parse(
                  '$_baseUrl/userservice/v1/language/select?langId=$langId'),
              headers: _headers(deviceId: devId),
              body: jsonEncode({'langId': langId}),
            )
            .timeout(const Duration(seconds: 8));
        _initializedLangs[langId] = true;
      } catch (_) {}
    }

    try {
      final resp = await http
          .get(
            Uri.parse('$_baseUrl/searchservice/v1/search/$encodedQuery'),
            headers: _headers(deviceId: devId),
          )
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      final contentArr = data is Map<String, dynamic> ? data['content'] : null;
      if (contentArr is! List) return [];

      final list = <MovieItem>[];
      for (final raw in contentArr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = (raw['id'] ?? '').toString();
        final title = (raw['title'] ?? '').toString();
        if (id.isEmpty && title.isEmpty) continue;
        final imageUrl = (raw['imageUrl'] ?? '').toString();
        final numEps =
            raw['numOfEpisodes'] is int ? raw['numOfEpisodes'] as int : 0;
        final meta = raw['metadata'];
        final genre = meta is Map<String, dynamic>
            ? (meta['genre'] ?? '').toString()
            : '';
        final tags = <String>[];
        if (meta is Map<String, dynamic> && meta['tags'] is List) {
          for (final t in meta['tags'] as List) {
            final clean = t.toString().trim();
            if (clean.isNotEmpty) tags.add(clean);
          }
        }
        list.add(
          MovieItem(
            id: id,
            title: title,
            description: tags.join(' • '),
            coverUrl: imageUrl,
            backdropUrl: imageUrl,
            genre: genre.isNotEmpty ? genre : 'Drama',
            country: 'Story TV',
            corner: '',
            isShort: true,
            detailPath: id,
            source: 'storytv',
            uploadBy: 'StoryTV',
            totalEpisodes: numEps,
            isSeries: true,
            isStoryTvServer: true,
            subjectType: 7,
          ),
        );
      }
      return list;
    } catch (_) {
      return [];
    }
  }

  static Future<List<MovieItem>> searchShows(String query) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return [];
    final encoded = Uri.encodeComponent(trimmed);
    const langs = [2, 6, 7, 8, 9];
    final batches = await Future.wait(
      langs.map((lid) => _searchShowsForLanguage(encoded, lid)),
    );
    final seen = <String>{};
    final out = <MovieItem>[];
    for (final list in batches) {
      for (final m in list) {
        final key = m.id.isNotEmpty ? m.id : m.title;
        if (seen.add(key)) {
          out.add(m);
        }
      }
    }
    return out;
  }
}
