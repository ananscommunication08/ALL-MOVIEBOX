import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import 'local_hls_proxy_service.dart';

class StoryTvApiService {
  StoryTvApiService._();

  static final http.Client _http = http.Client();
  static const String _baseUrl = 'https://elitemods-tv.onrender.com';
  static const String _authToken =
      'Bearer eyJhbGciOiJIUzI1NiJ9.eyJjcmVhdGVkRGF0ZSI6IkZyaSBKdW4gMTIgMDc6MDQ6MTAgVVRDIDIwMjYiLCJzZXNzaW9uSWQiOiIxNTI0MDExNDMiLCJkZXZpY2VJZCI6IjI4MDhkNDliN2UwOGI3MTYiLCJzdWIiOiIxMTYwMDQ2NDciLCJleHAiOjE3ODE1MDcwNTB9._GKqF_5WtYkgAIJVhkt3L27t9fvgLkFtfgaOLSPsrOA';

  static int activeLanguageId = 2;
  static final Map<int, bool> _initializedLangs = {};
  static final Map<String, bool> _zeroBasedByShow = {};
  static final List<String> _cachedExploreTitles = [];
  static List<StoryTvLanguage>? _cachedLanguages;
  static DateTime? _languagesCachedAt;
  static final Map<int, ({List<MovieItem> items, bool hasMore, DateTime cachedAt})>
      _cachedExploreByLang = {};
  static const Duration _homeCacheTtl = Duration(minutes: 5);

  static const Map<String, String> playbackHeaders = {
    'User-Agent': 'okhttp/4.12.0',
  };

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

  static String _pickFirstUrl(Map<String, dynamic>? map) {
    if (map == null) return '';
    const keys = [
      'epsUrl',
      'url',
      'videoUrl',
      'hlsUrl',
      'm3u8Url',
      'playUrl',
      'streamUrl',
    ];
    for (final k in keys) {
      final v = (map[k] ?? '').toString().trim();
      if (v.isNotEmpty && (v.startsWith('http://') || v.startsWith('https://'))) {
        return v;
      }
    }
    return '';
  }

  static Future<List<StoryTvLanguage>> fetchLanguages({
    bool forceRefresh = false,
  }) async {
    if (!forceRefresh &&
        _cachedLanguages != null &&
        _cachedLanguages!.isNotEmpty &&
        _languagesCachedAt != null &&
        DateTime.now().difference(_languagesCachedAt!) < _homeCacheTtl) {
      return _cachedLanguages!;
    }
    try {
      final resp = await _http
          .get(Uri.parse('$_baseUrl/userservice/v1/languages'),
              headers: _headers())
          .timeout(const Duration(seconds: 8));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return _cachedLanguages ?? [];
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return _cachedLanguages ?? [];
      final data = root['data'];
      final langArr =
          data is Map<String, dynamic> ? data['languages'] : null;
      if (langArr is! List) return _cachedLanguages ?? [];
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
      if (list.isNotEmpty) {
        _cachedLanguages = list;
        _languagesCachedAt = DateTime.now();
      }
      return list;
    } catch (_) {
      return _cachedLanguages ?? [];
    }
  }

  static Future<bool> selectLanguage(int langId) async {
    activeLanguageId = langId;
    try {
      final resp = await _http
          .post(
            Uri.parse('$_baseUrl/userservice/v1/language/select?langId=$langId'),
            headers: _headers(),
            body: jsonEncode({'langId': langId}),
          )
          .timeout(const Duration(seconds: 6));
      final ok = resp.statusCode >= 200 && resp.statusCode < 300;
      if (ok) _initializedLangs[langId] = true;
      return ok;
    } catch (_) {
      return false;
    }
  }

  static Future<(List<MovieItem>, bool)> fetchExploreShows({
    int page = 0,
    int size = 30,
    bool forceRefresh = false,
  }) async {
    if (page == 0 && !forceRefresh) {
      final cached = _cachedExploreByLang[activeLanguageId];
      if (cached != null &&
          cached.items.isNotEmpty &&
          DateTime.now().difference(cached.cachedAt) < _homeCacheTtl) {
        return (cached.items, cached.hasMore);
      }
    }

    if (page == 0 &&
        activeLanguageId > 0 &&
        _initializedLangs[activeLanguageId] != true) {
      await selectLanguage(activeLanguageId);
    }

    var result = await _fetchExploreShowsAttempt(page: page, size: size);
    if (result.$1.isNotEmpty) {
      if (page == 0) {
        _cachedExploreByLang[activeLanguageId] = (
          items: result.$1,
          hasMore: result.$2,
          cachedAt: DateTime.now(),
        );
      }
      return result;
    }
    if (page > 0) return result;

    // Brief retry in case Render backend just finished cold-start wakeup
    await Future<void>.delayed(const Duration(milliseconds: 300));
    if (activeLanguageId > 0) {
      await selectLanguage(activeLanguageId);
    }
    result = await _fetchExploreShowsAttempt(page: page, size: size);
    if (result.$1.isNotEmpty) {
      _cachedExploreByLang[activeLanguageId] = (
        items: result.$1,
        hasMore: result.$2,
        cachedAt: DateTime.now(),
      );
      return result;
    }

    // Single quick fallback to English/Hindi if active language returned empty
    final fallbackLangId = activeLanguageId == 2 ? 6 : 2;
    await selectLanguage(fallbackLangId);
    result = await _fetchExploreShowsAttempt(page: page, size: size);
    if (result.$1.isNotEmpty) {
      _cachedExploreByLang[fallbackLangId] = (
        items: result.$1,
        hasMore: result.$2,
        cachedAt: DateTime.now(),
      );
    }
    return result;
  }

  static Future<(List<MovieItem>, bool)> _fetchExploreShowsAttempt({
    required int page,
    required int size,
  }) async {
    final url =
        '$_baseUrl/feedservice/v2/explore/shows?page=$page&size=$size&intCount=0';
    try {
      final resp = await _http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      final rawArr = data is Map<String, dynamic>
          ? (data['content'] ??
              data['shows'] ??
              data['items'] ??
              data['records'] ??
              data['list'])
          : (root['content'] ?? root['shows'] ?? root['items']);
      if (rawArr is! List) return (<MovieItem>[], false);
      final contentArr = rawArr;

      final items = <MovieItem>[];
      for (var i = 0; i < contentArr.length; i++) {
        final wrapper = contentArr[i];
        if (wrapper is! Map<String, dynamic>) continue;
        final inner = wrapper['data'] is Map<String, dynamic>
            ? wrapper['data'] as Map<String, dynamic>
            : wrapper;
        final showInfo = inner['showInfo'] is Map<String, dynamic>
            ? inner['showInfo'] as Map<String, dynamic>
            : (wrapper['showInfo'] is Map<String, dynamic>
                ? wrapper['showInfo'] as Map<String, dynamic>
                : inner);
        final contentInfo = inner['contentInfo'] is Map<String, dynamic>
            ? inner['contentInfo'] as Map<String, dynamic>
            : (wrapper['contentInfo'] is Map<String, dynamic>
                ? wrapper['contentInfo'] as Map<String, dynamic>
                : null);

        final showId = (showInfo['id'] ?? '').toString();
        final title = (showInfo['title'] ?? '').toString().trim();
        if (showId.isEmpty && title.isEmpty) continue;
        if (title.isNotEmpty && !_cachedExploreTitles.contains(title)) {
          _cachedExploreTitles.add(title);
        }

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
            contentInfo?['index'] is int ? contentInfo!['index'] as int : 1;
        final rawEpsUrl = _pickFirstUrl(contentInfo);
        final epsUrl = (epsIdx <= 1) ? rawEpsUrl : '';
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
      final resp = await _http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 10));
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
      if (epArr is List && epArr.isNotEmpty) {
        final firstObj = epArr.whereType<Map<String, dynamic>>().firstOrNull;
        final zeroBased = firstObj != null && firstObj['index'] == 0;
        if (firstObj != null && firstObj['index'] is int) {
          _zeroBasedByShow[cleanId] = zeroBased;
        }
        for (var i = 0; i < epArr.length; i++) {
          final obj = epArr[i];
          if (obj is! Map<String, dynamic>) continue;
          final rawIdx = obj['index'] is int ? obj['index'] as int : null;
          final idx = rawIdx != null
              ? (zeroBased ? rawIdx + 1 : rawIdx)
              : (i + 1);
          final title = (obj['epTitle'] ?? obj['epsTitle'] ?? obj['title'] ?? '')
              .toString()
              .trim();
          final contentInfo = obj['contentInfo'] is Map<String, dynamic>
              ? obj['contentInfo'] as Map<String, dynamic>
              : null;
          var streamUrl = _pickFirstUrl(obj);
          if (streamUrl.isEmpty) streamUrl = _pickFirstUrl(contentInfo);
          eps.add(
            DramaEpisodeItem(
              index: idx,
              title: title.isNotEmpty ? title : 'Episode $idx',
              url: streamUrl,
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
    bool includeDirNext = true,
  }) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return [];
    final suffix = includeDirNext ? '&dir=NEXT' : '';
    final url =
        '$_baseUrl/feedservice/v1/episode/metadata/$cleanId?cursor=$cursor$suffix';
    try {
      final resp = await _http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      return parseEpisodeMetadataResponse(cleanId, resp.body, cursor: cursor);
    } catch (_) {
      return [];
    }
  }

  @visibleForTesting
  static List<DramaEpisodeItem> parseEpisodeMetadataResponse(
    String showId,
    String body, {
    int cursor = 0,
  }) {
    try {
      final cleanId = _cleanShowId(showId);
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      if (data is! Map<String, dynamic>) return [];
      final arr = data['content'] ??
          data['metadata'] ??
          data['data'] ??
          data['episodes'] ??
          data['list'];
      if (arr is! List || arr.isEmpty) return [];

      Map<String, dynamic>? firstObj;
      for (final raw in arr) {
        if (raw is Map<String, dynamic>) {
          firstObj = raw['contentInfo'] is Map<String, dynamic>
              ? raw['contentInfo'] as Map<String, dynamic>
              : raw;
          break;
        }
      }
      final firstRawIdx =
          firstObj?['index'] is int ? firstObj!['index'] as int : null;
      if (firstRawIdx == 0) {
        _zeroBasedByShow[cleanId] = true;
      } else if (cursor == 0 && firstRawIdx == 1) {
        _zeroBasedByShow[cleanId] = false;
      }
      final zeroBased = _zeroBasedByShow[cleanId] ?? (firstRawIdx == 0);

      final list = <DramaEpisodeItem>[];
      for (var i = 0; i < arr.length; i++) {
        final rawObj = arr[i];
        if (rawObj is! Map<String, dynamic>) continue;
        final obj = rawObj['contentInfo'] is Map<String, dynamic>
            ? rawObj['contentInfo'] as Map<String, dynamic>
            : rawObj;
        final rawIdx = obj['index'] is int ? obj['index'] as int : null;
        final idx = rawIdx != null
            ? (zeroBased ? rawIdx + 1 : rawIdx)
            : (cursor + i + 1);
        final epsTitle =
            (obj['epsTitle'] ?? obj['epTitle'] ?? obj['title'] ?? '')
                .toString()
                .trim();
        var streamUrl = _pickFirstUrl(obj);
        if (streamUrl.isEmpty && !identical(obj, rawObj)) {
          streamUrl = _pickFirstUrl(rawObj);
        }
        final thumb =
            (obj['thumb'] ?? obj['imageUrl'] ?? '').toString().trim();
        final subTxt = (obj['subTxt'] ?? '').toString().trim();
        list.add(
          DramaEpisodeItem(
            index: idx,
            id: (obj['contentId'] ?? rawObj['contentId'] ?? '').toString(),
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
    bool forceRefresh = true,
  }) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return null;

    if (activeLanguageId > 0 && _initializedLangs[activeLanguageId] != true) {
      await selectLanguage(activeLanguageId);
    }

    // If indexing convention (0-based vs 1-based) isn't known yet and episode > 1,
    // probe cursor=0 first so all subsequent cursor lookups map exact episode indices.
    if (!_zeroBasedByShow.containsKey(cleanId) && episodeIndex > 1) {
      final firstPage = await fetchEpisodeMetadata(cleanId, cursor: 0);
      final quickMatch = firstPage
          .where((e) => e.url.isNotEmpty && e.index == episodeIndex)
          .firstOrNull;
      if (quickMatch != null) return quickMatch.url;
    }

    final cursorsToTry = <int>{
      ((episodeIndex - 1) ~/ 5) * 5,
      (episodeIndex - 1).clamp(0, 10000),
      (episodeIndex - 2).clamp(0, 10000),
      episodeIndex,
      0,
    }.toList();

    for (final cursor in cursorsToTry) {
      final metadata = await fetchEpisodeMetadata(cleanId, cursor: cursor);
      final found = metadata
          .where((e) =>
              e.url.isNotEmpty &&
              (e.index == episodeIndex ||
                  (episodeIndex == 1 && e.index == 0)))
          .firstOrNull;
      if (found != null) {
        return found.url;
      }
    }

    // Fallback without dir=NEXT for backends rejecting dir param
    final noDirMeta = await fetchEpisodeMetadata(
      cleanId,
      cursor: (episodeIndex - 1).clamp(0, 10000),
      includeDirNext: false,
    );
    final noDirFound = noDirMeta
        .where((e) => e.url.isNotEmpty && e.index == episodeIndex)
        .firstOrNull;
    if (noDirFound != null) {
      return noDirFound.url;
    }

    // Final fallback: pick fresh url from episode/list if present
    final (_, epList) = await fetchEpisodeList(cleanId);
    final fromList = epList
        .where((e) => e.index == episodeIndex && e.url.isNotEmpty)
        .firstOrNull;
    if (fromList != null) {
      return fromList.url;
    }
    return null;
  }

  static Uri _resolveHlsUri(Uri base, String rawRef) {
    var resolved =
        (rawRef.startsWith('http://') || rawRef.startsWith('https://'))
            ? Uri.parse(rawRef)
            : base.resolve(rawRef);
    if (base.hasQuery && !resolved.hasQuery) {
      resolved = resolved.replace(query: base.query);
    }
    return resolved;
  }

  static Future<List<MovieStream>> fetchHlsStreamQualities(
    String masterUrl, {
    Map<String, String>? headers,
    bool useLocalAudioProxy = true,
  }) async {
    final trimmedMaster = masterUrl.trim();
    if (trimmedMaster.isEmpty) return [];
    final isHlsUrl = trimmedMaster.toLowerCase().contains('m3u8');
    final masterFallback = MovieStream(
      id: 'storytv_master',
      resolution: '720',
      format: isHlsUrl ? 'HLS' : 'MP4',
      url: trimmedMaster,
      downloadUrl: trimmedMaster,
    );
    if (!isHlsUrl) {
      return [masterFallback];
    }

    try {
      final masterUri = Uri.parse(trimmedMaster);
      final resp = await _http
          .get(masterUri, headers: headers ?? playbackHeaders)
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode != 200 ||
          !resp.body.contains('#EXT-X-STREAM-INF')) {
        return [masterFallback];
      }

      final lines = resp.body.split('\n');
      final mediaLines = <String>[];
      final headerMetaLines = <String>[];
      var hasExternalAudio = false;

      for (final rawLine in lines) {
        final line = rawLine.trim();
        if (line.startsWith('#EXT-X-VERSION:') ||
            line.startsWith('#EXT-X-INDEPENDENT-SEGMENTS')) {
          headerMetaLines.add(line);
        } else if (line.startsWith('#EXT-X-MEDIA:')) {
          if (line.contains('TYPE=AUDIO')) {
            hasExternalAudio = true;
          }
          final updated = line.replaceAllMapped(
            RegExp(r'URI="([^"]+)"'),
            (m) {
              final rawUri = m.group(1) ?? '';
              if (rawUri.isEmpty) return m.group(0)!;
              final abs = _resolveHlsUri(masterUri, rawUri);
              return 'URI="$abs"';
            },
          );
          mediaLines.add(updated);
        }
      }

      final streams = <MovieStream>[];
      var currentInfLine = '';
      var currentRes = '';
      var currentBw = 0;

      for (final rawLine in lines) {
        final line = rawLine.trim();
        if (line.startsWith('#EXT-X-STREAM-INF:')) {
          currentInfLine = line;
          final resM = RegExp(r'RESOLUTION=(\d+)[xX×](\d+)').firstMatch(line);
          if (resM != null) {
            currentRes = MovieStream.normalizeResolutionDigits(
              '${resM.group(1)}x${resM.group(2)}',
            );
          } else {
            currentRes = '';
          }
          final bwM = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
          currentBw = int.tryParse(bwM?.group(1) ?? '') ?? 0;
          if (currentRes.isEmpty && currentBw > 0) {
            if (currentBw >= 2800000) {
              currentRes = '1080';
            } else if (currentBw >= 1400000) {
              currentRes = '720';
            } else if (currentBw >= 700000) {
              currentRes = '540';
            } else {
              currentRes = '480';
            }
          }
        } else if (line.isNotEmpty && !line.startsWith('#')) {
          if (currentRes.isNotEmpty) {
            final resolvedUri = _resolveHlsUri(masterUri, line);
            final realDownloadUrl =
                hasExternalAudio ? trimmedMaster : resolvedUri.toString();
            var streamUrl = realDownloadUrl;
            if (useLocalAudioProxy &&
                hasExternalAudio &&
                mediaLines.isNotEmpty &&
                currentInfLine.isNotEmpty) {
              final singleVariantM3u8 = StringBuffer()
                ..writeln('#EXTM3U');
              for (final h in headerMetaLines) {
                singleVariantM3u8.writeln(h);
              }
              for (final m in mediaLines) {
                singleVariantM3u8.writeln(m);
              }
              singleVariantM3u8
                ..writeln(currentInfLine)
                ..writeln(resolvedUri.toString());
              try {
                streamUrl = await LocalHlsProxyService.instance
                    .registerPlaylist(singleVariantM3u8.toString());
              } catch (_) {
                streamUrl = realDownloadUrl;
              }
            }
            streams.add(
              MovieStream(
                id: 'storytv_hls_${currentRes}_${streams.length}',
                resolution: currentRes,
                format: 'HLS',
                url: streamUrl,
                downloadUrl: realDownloadUrl,
                bandwidth: currentBw,
              ),
            );
          }
          currentInfLine = '';
          currentRes = '';
          currentBw = 0;
        }
      }

      if (streams.isEmpty) {
        return [masterFallback];
      }
      return MovieStream.normalizeTopQualities(streams, maxCount: 3);
    } catch (_) {
      return [masterFallback];
    }
  }

  static Future<List<String>> fetchSearchSuggestions(String keyword) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return [];
    final lower = trimmed.toLowerCase();
    final out = <String>[];

    for (final title in _cachedExploreTitles) {
      if (title.toLowerCase().contains(lower) && !out.contains(title)) {
        out.add(title);
        if (out.length >= 10) return out;
      }
    }

    try {
      final (matches, _) = await searchShowsPage(trimmed, page: 0, size: 12);
      for (final m in matches) {
        final t = m.title.trim();
        if (t.isNotEmpty && !out.contains(t)) {
          out.add(t);
          if (!_cachedExploreTitles.contains(t)) {
            _cachedExploreTitles.add(t);
          }
          if (out.length >= 10) break;
        }
      }
    } catch (_) {}
    return out;
  }

  static Future<(List<MovieItem>, bool)> _searchShowsForLanguage(
    String encodedQuery,
    int langId, {
    int page = 0,
    int size = 20,
  }) async {
    final devId = 'storytv_lang_$langId';
    if (_initializedLangs[langId] != true) {
      try {
        await _http
            .post(
              Uri.parse(
                  '$_baseUrl/userservice/v1/language/select?langId=$langId'),
              headers: _headers(deviceId: devId),
              body: jsonEncode({'langId': langId}),
            )
            .timeout(const Duration(seconds: 6));
        _initializedLangs[langId] = true;
      } catch (_) {}
    }

    try {
      final resp = await _http
          .get(
            Uri.parse(
              '$_baseUrl/searchservice/v1/search/$encodedQuery?page=$page&size=$size',
            ),
            headers: _headers(deviceId: devId),
          )
          .timeout(const Duration(seconds: 10));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      final contentArr = data is Map<String, dynamic> ? data['content'] : null;
      if (contentArr is! List) return (<MovieItem>[], false);

      final isLast = data is Map<String, dynamic> && data['last'] == true;
      final totalPages = data is Map<String, dynamic> && data['totalPages'] is int
          ? data['totalPages'] as int
          : 0;
      final hasMore = totalPages > 0
          ? (page + 1 < totalPages)
          : (!isLast && contentArr.length >= size);

      final list = <MovieItem>[];
      for (final raw in contentArr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = (raw['id'] ?? '').toString();
        final title = (raw['title'] ?? '').toString().trim();
        if (id.isEmpty && title.isEmpty) continue;
        if (title.isNotEmpty && !_cachedExploreTitles.contains(title)) {
          _cachedExploreTitles.add(title);
        }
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
      return (list, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  static Future<(List<MovieItem>, bool)> searchShowsPage(
    String query, {
    int page = 0,
    int size = 20,
  }) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return (<MovieItem>[], false);
    final encoded = Uri.encodeComponent(trimmed);
    const langs = [2, 6, 7, 8, 9];
    final batches = await Future.wait(
      langs.map(
        (lid) => _searchShowsForLanguage(
          encoded,
          lid,
          page: page,
          size: size,
        ),
      ),
    );
    final seen = <String>{};
    final out = <MovieItem>[];
    var anyHasMore = false;
    for (final (list, more) in batches) {
      if (more) anyHasMore = true;
      for (final m in list) {
        final key = m.id.isNotEmpty ? m.id : m.title;
        if (seen.add(key)) {
          out.add(m);
        }
      }
    }
    return (out, anyHasMore && out.isNotEmpty);
  }

  static Future<List<MovieItem>> searchShows(String query) async {
    final (items, _) = await searchShowsPage(query, page: 0);
    return items;
  }
}
