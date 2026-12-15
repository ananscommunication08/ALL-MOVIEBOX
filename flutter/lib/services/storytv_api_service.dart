import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import 'local_hls_proxy_service.dart';

class StoryTvStructSection {
  const StoryTvStructSection({
    required this.id,
    required this.lyt,
    this.text = '',
    this.actionText = '',
    this.btnOver = '',
  });

  final String id;
  final String lyt;
  final String text;
  final String actionText;
  final String btnOver;
}

sealed class StoryTvMixedEntry {
  const StoryTvMixedEntry();
}

class StoryTvSingleShowEntry extends StoryTvMixedEntry {
  const StoryTvSingleShowEntry(this.movie);
  final MovieItem movie;
}

class StoryTvCollectionRowEntry extends StoryTvMixedEntry {
  const StoryTvCollectionRowEntry({
    required this.id,
    required this.title,
    required this.items,
  });

  final String id;
  final String title;
  final List<MovieItem> items;
}

class StoryTvHomeFeed {
  const StoryTvHomeFeed({
    this.heroItems = const [],
    this.sections = const [],
    this.trendingSectionId = '133',
    this.trendingEntries = const [],
    this.trendingHasMore = false,
    this.isFallbackExplore = false,
  });

  final List<MovieItem> heroItems;
  final List<CategorySection> sections;
  final String trendingSectionId;
  final List<StoryTvMixedEntry> trendingEntries;
  final bool trendingHasMore;
  final bool isFallbackExplore;
}

class StoryTvApiService {
  StoryTvApiService._();

  static final http.Client _http = http.Client();
  static const String primaryBaseUrl = 'https://storytv.ixadrama.in';
  static const String fallbackBaseUrl = 'https://elitemods-tv.onrender.com';
  static const List<String> _hosts = [primaryBaseUrl, fallbackBaseUrl];

  static const String _authToken =
      'Bearer eyJhbGciOiJIUzI1NiJ9.eyJjcmVhdGVkRGF0ZSI6IkZyaSBKdW4gMTIgMDc6MDQ6MTAgVVRDIDIwMjYiLCJzZXNzaW9uSWQiOiIxNTI0MDExNDMiLCJkZXZpY2VJZCI6IjI4MDhkNDliN2UwOGI3MTYiLCJzdWIiOiIxMTYwMDQ2NDciLCJleHAiOjE3ODE1MDcwNTB9._GKqF_5WtYkgAIJVhkt3L27t9fvgLkFtfgaOLSPsrOA';

  static int activeLanguageId = 2;
  static final Map<int, bool> _initializedLangs = {};
  static final Map<String, bool> _zeroBasedByShow = {};
  static final List<String> _cachedExploreTitles = [];
  static List<StoryTvLanguage>? _cachedLanguages;
  static DateTime? _languagesCachedAt;
  static final Map<int, ({StoryTvHomeFeed feed, DateTime cachedAt})>
      _cachedHomeByLang = {};
  static const Duration _homeCacheTtl = Duration(minutes: 4);

  static const Map<String, String> playbackHeaders = {
    'User-Agent': 'okhttp/4.12.0',
  };

  static Map<String, String> _headers({
    String deviceId = '2808d49b7e08b716',
  }) {
    final ts = (DateTime.now().millisecondsSinceEpoch ~/ 1000).toString();
    return {
      'User-Agent': 'ktor-client',
      'Accept': 'application/json',
      'appversion': '60',
      'platform': '0',
      'deviceid': deviceId,
      'os': 'Android 14 (API 34)',
      'ts': ts,
      'network_type': 'WIFI',
      'x-rlx-tag': 'RLX_SK',
      'authorization': _authToken,
      'content-type': 'application/json',
    };
  }

  static String _cleanShowId(String showId) {
    final digits = showId.replaceAll(RegExp(r'[^0-9]'), '');
    return digits.isNotEmpty ? digits : showId.trim();
  }

  static void _rememberTitle(String title) {
    final t = title.trim();
    if (t.isNotEmpty &&
        !_cachedExploreTitles.contains(t) &&
        _cachedExploreTitles.length < 400) {
      _cachedExploreTitles.add(t);
    }
  }

  static String _pickFirstUrl(Map<String, dynamic>? map) {
    if (map == null) return '';
    const keys = [
      'epsUrl',
      'epUrl',
      'url',
      'videoUrl',
      'hlsUrl',
      'm3u8Url',
      'playUrl',
      'streamUrl',
    ];
    for (final k in keys) {
      final v = (map[k] ?? '').toString().trim();
      if (v.isNotEmpty &&
          (v.startsWith('http://') || v.startsWith('https://'))) {
        return v;
      }
    }
    return '';
  }

  static Future<String?> _getBody(
    String baseUrl,
    String path, {
    String deviceId = '2808d49b7e08b716',
    Duration timeout = const Duration(seconds: 9),
  }) async {
    try {
      final resp = await _http
          .get(Uri.parse('$baseUrl$path'), headers: _headers(deviceId: deviceId))
          .timeout(timeout);
      if (resp.statusCode >= 200 &&
          resp.statusCode < 300 &&
          resp.body.isNotEmpty) {
        return resp.body;
      }
    } catch (_) {}
    return null;
  }

  static MovieItem? parseShowObject(
    Map<String, dynamic> raw, {
    int fallbackIndex = 0,
  }) {
    final id = (raw['id'] ?? '').toString().trim();
    final title = (raw['title'] ?? '').toString().trim();
    if (id.isEmpty && title.isEmpty) return null;
    _rememberTitle(title);

    final imageUrl = (raw['imageUrl'] ?? '').toString().trim();
    final meta = raw['metadata'];
    final genre = meta is Map<String, dynamic>
        ? (meta['genre'] ?? '').toString().trim()
        : '';
    final tagsList = <String>[];
    if (meta is Map<String, dynamic> && meta['tags'] is List) {
      for (final t in meta['tags'] as List) {
        final clean = t.toString().trim();
        if (clean.isNotEmpty) tagsList.add(clean);
      }
    }

    final watchInfo = raw['watchInfo'];
    var watchEps = 0;
    if (watchInfo is Map<String, dynamic>) {
      final rawWt = watchInfo['totalEpisodes'];
      watchEps = rawWt is int ? rawWt : int.tryParse('${rawWt ?? ''}') ?? 0;
    }
    final rawNumEps = raw['numOfEpisodes'];
    final parsedNumEps =
        rawNumEps is int ? rawNumEps : int.tryParse('${rawNumEps ?? ''}') ?? 0;
    final totalEpisodes = parsedNumEps > 0 ? parsedNumEps : watchEps;

    final epUrl = _pickFirstUrl(raw);
    final realTag = genre.isNotEmpty
        ? genre
        : (tagsList.isNotEmpty ? tagsList.first : 'Drama');

    return MovieItem(
      id: id.isNotEmpty ? id : 'storytv_$fallbackIndex',
      title: title,
      description: tagsList.join(' • '),
      coverUrl: imageUrl,
      backdropUrl: imageUrl,
      genre: realTag,
      country: 'Story TV',
      corner: '',
      isShort: true,
      detailPath: id,
      directUrl: epUrl,
      source: 'storytv',
      uploadBy: 'StoryTV',
      totalEpisodes: totalEpisodes,
      isSeries: true,
      isStoryTvServer: true,
      subjectType: 7,
    );
  }

  @visibleForTesting
  static List<StoryTvStructSection> parseHomepageStruct(String body) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      if (data is! Map<String, dynamic>) return [];
      final arr = data['sections'];
      if (arr is! List) return [];
      final out = <StoryTvStructSection>[];
      for (final raw in arr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = (raw['id'] ?? '').toString().trim();
        if (id.isEmpty) continue;
        out.add(
          StoryTvStructSection(
            id: id,
            lyt: (raw['lyt'] ?? '').toString().trim(),
            text: (raw['text'] ?? '').toString().trim(),
            actionText: (raw['acttxt'] ?? '').toString().trim(),
            btnOver: (raw['btnover'] ?? '').toString().trim(),
          ),
        );
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  @visibleForTesting
  static (List<MovieItem>, bool) parseSectionShowsResponse(
    String body, {
    int size = 20,
  }) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (<MovieItem>[], false);
      final arr = data['content'];
      if (arr is! List) return (<MovieItem>[], false);
      final out = <MovieItem>[];
      for (var i = 0; i < arr.length; i++) {
        final raw = arr[i];
        if (raw is! Map<String, dynamic>) continue;
        if (raw['cardDetails'] is Map<String, dynamic>) {
          final cd = raw['cardDetails'] as Map<String, dynamic>;
          final itemType = raw['type'] is int ? raw['type'] as int : 0;
          if (itemType == 1 && cd['shows'] is List) {
            final nested = cd['shows'] as List;
            for (var j = 0; j < nested.length; j++) {
              final s = nested[j];
              if (s is Map<String, dynamic>) {
                final m = parseShowObject(s, fallbackIndex: i * 100 + j);
                if (m != null) out.add(m);
              }
            }
          } else {
            final m = parseShowObject(cd, fallbackIndex: i);
            if (m != null) out.add(m);
          }
        } else {
          final m = parseShowObject(raw, fallbackIndex: i);
          if (m != null) out.add(m);
        }
      }
      final hasMore = arr.length >= size && out.isNotEmpty;
      return (out, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  @visibleForTesting
  static (List<StoryTvMixedEntry>, bool) parseMixedGridResponse(
    String body, {
    int size = 20,
  }) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) {
        return (<StoryTvMixedEntry>[], false);
      }
      final data = root['data'];
      if (data is! Map<String, dynamic>) {
        return (<StoryTvMixedEntry>[], false);
      }
      final arr = data['content'];
      if (arr is! List) return (<StoryTvMixedEntry>[], false);
      final entries = <StoryTvMixedEntry>[];
      for (var i = 0; i < arr.length; i++) {
        final raw = arr[i];
        if (raw is! Map<String, dynamic>) continue;
        if (raw['cardDetails'] is Map<String, dynamic>) {
          final cd = raw['cardDetails'] as Map<String, dynamic>;
          final itemType = raw['type'] is int ? raw['type'] as int : 0;
          if (itemType == 1) {
            final nested = cd['shows'] is List ? cd['shows'] as List : const [];
            final colItems = <MovieItem>[];
            for (var j = 0; j < nested.length; j++) {
              final s = nested[j];
              if (s is Map<String, dynamic>) {
                final m = parseShowObject(s, fallbackIndex: i * 100 + j);
                if (m != null) colItems.add(m);
              }
            }
            if (colItems.isNotEmpty) {
              final colTitle = (cd['title'] ?? '').toString().trim();
              entries.add(
                StoryTvCollectionRowEntry(
                  id: (cd['id'] ?? 'col_$i').toString(),
                  title: colTitle.isNotEmpty ? colTitle : 'Curated Dramas',
                  items: colItems,
                ),
              );
            }
          } else {
            final m = parseShowObject(cd, fallbackIndex: i);
            if (m != null) entries.add(StoryTvSingleShowEntry(m));
          }
        } else {
          final m = parseShowObject(raw, fallbackIndex: i);
          if (m != null) entries.add(StoryTvSingleShowEntry(m));
        }
      }
      final hasMore = arr.length >= size && entries.isNotEmpty;
      return (entries, hasMore);
    } catch (_) {
      return (<StoryTvMixedEntry>[], false);
    }
  }

  static Future<(List<MovieItem>, bool)> fetchSectionShows(
    String sectionId, {
    int page = 0,
    int size = 20,
  }) async {
    final cleanSec = sectionId.trim();
    if (cleanSec.isEmpty) return (<MovieItem>[], false);
    final path = '/feedservice/v1/shows/$cleanSec?page=$page&size=$size';
    for (final host in _hosts) {
      final body = await _getBody(host, path);
      if (body == null) continue;
      final parsed = parseSectionShowsResponse(body, size: size);
      if (parsed.$1.isNotEmpty) return parsed;
    }
    return (<MovieItem>[], false);
  }

  static Future<(List<StoryTvMixedEntry>, bool)> fetchMixedGridPage(
    String sectionId, {
    int page = 0,
    int size = 20,
  }) async {
    final cleanSec = sectionId.trim().isNotEmpty ? sectionId.trim() : '133';
    final path = '/feedservice/v1/shows/$cleanSec?page=$page&size=$size';
    for (final host in _hosts) {
      final body = await _getBody(host, path);
      if (body == null) continue;
      final parsed = parseMixedGridResponse(body, size: size);
      if (parsed.$1.isNotEmpty) return parsed;
    }
    return (<StoryTvMixedEntry>[], false);
  }

  static Future<StoryTvHomeFeed> fetchHomepageFeed({
    bool forceRefresh = false,
  }) async {
    final langKey = activeLanguageId;
    if (!forceRefresh) {
      final cached = _cachedHomeByLang[langKey];
      if (cached != null &&
          DateTime.now().difference(cached.cachedAt) < _homeCacheTtl &&
          (cached.feed.heroItems.isNotEmpty ||
              cached.feed.sections.isNotEmpty ||
              cached.feed.trendingEntries.isNotEmpty)) {
        return cached.feed;
      }
    }

    if (activeLanguageId > 0 &&
        (forceRefresh || _initializedLangs[activeLanguageId] != true)) {
      await selectLanguage(activeLanguageId);
    }

    var structSections = <StoryTvStructSection>[];
    String? structHost;
    for (final host in _hosts) {
      final body = await _getBody(host, '/feedservice/v1/homepage/struct');
      if (body == null) continue;
      final parsed = parseHomepageStruct(body);
      if (parsed.isNotEmpty) {
        structSections = parsed;
        structHost = host;
        break;
      }
    }

    if (structSections.isNotEmpty) {
      final heroStruct = structSections
          .where((s) => s.lyt.toUpperCase() == 'F1')
          .firstOrNull;
      final gridStruct = structSections
          .where(
            (s) =>
                s.lyt.toUpperCase() == 'AD2' ||
                s.lyt.toUpperCase() == 'AD1' ||
                s.text.toLowerCase() == 'all dramas',
          )
          .lastOrNull;
      final rowStructs = structSections
          .where((s) => s != heroStruct && s != gridStruct)
          .toList();

      final heroFuture = heroStruct != null
          ? fetchSectionShows(heroStruct.id, page: 0, size: 15)
              .then((r) => r.$1)
          : Future<List<MovieItem>>.value([]);
      final gridId = gridStruct?.id ?? '133';
      final gridFuture = fetchMixedGridPage(gridId, page: 0, size: 20);
      final rowsFuture = Future.wait(
        rowStructs.map((sec) async {
          final (items, _) =
              await fetchSectionShows(sec.id, page: 0, size: 20);
          if (items.isEmpty) return null;
          final hasViewMore = sec.actionText.isNotEmpty;
          return CategorySection(
            id: 'storytv_sec_${sec.id}',
            title: sec.text.isNotEmpty ? sec.text : 'Story TV',
            type: 'STORYTV_SECTION',
            items: items,
            genreTopId: hasViewMore ? sec.id : '',
            opId: sec.id,
          );
        }),
      );

      final heroItems = await heroFuture;
      final (gridEntries, gridHasMore) = await gridFuture;
      final rows = (await rowsFuture).whereType<CategorySection>().toList();

      if (heroItems.isNotEmpty || rows.isNotEmpty || gridEntries.isNotEmpty) {
        final feed = StoryTvHomeFeed(
          heroItems: heroItems,
          sections: rows,
          trendingSectionId: gridId,
          trendingEntries: gridEntries,
          trendingHasMore: gridHasMore,
          isFallbackExplore:
              structHost == fallbackBaseUrl && rows.isEmpty && gridEntries.isEmpty,
        );
        _cachedHomeByLang[langKey] = (
          feed: feed,
          cachedAt: DateTime.now(),
        );
        return feed;
      }
    }

    // Automatic fallback to legacy /feedservice/v2/explore/shows on current/fallback API
    final (exploreItems, exploreHasMore) =
        await fetchExploreShows(page: 0, size: 50, forceRefresh: forceRefresh);
    final fallbackFeed = StoryTvHomeFeed(
      heroItems: exploreItems.take(7).toList(),
      sections: const [],
      trendingSectionId: '',
      trendingEntries:
          exploreItems.map((m) => StoryTvSingleShowEntry(m)).toList(),
      trendingHasMore: exploreHasMore,
      isFallbackExplore: true,
    );
    if (exploreItems.isNotEmpty) {
      _cachedHomeByLang[langKey] = (
        feed: fallbackFeed,
        cachedAt: DateTime.now(),
      );
    }
    return fallbackFeed;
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
    for (final host in _hosts) {
      final body = await _getBody(host, '/userservice/v1/languages');
      if (body == null) continue;
      try {
        final root = jsonDecode(body);
        if (root is! Map<String, dynamic>) continue;
        final data = root['data'];
        final langArr =
            data is Map<String, dynamic> ? data['languages'] : null;
        if (langArr is! List) continue;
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
          return list;
        }
      } catch (_) {}
    }
    return _cachedLanguages ?? [];
  }

  static Future<bool> selectLanguage(int langId) async {
    activeLanguageId = langId;
    _cachedHomeByLang.remove(langId);
    final path = '/userservice/v1/language/select?langId=$langId';
    var ok = false;
    for (final host in _hosts) {
      try {
        final resp = await _http
            .post(
              Uri.parse('$host$path'),
              headers: _headers(),
              body: jsonEncode({'langId': langId}),
            )
            .timeout(const Duration(seconds: 7));
        if (resp.statusCode >= 200 && resp.statusCode < 300) {
          _initializedLangs[langId] = true;
          ok = true;
          if (host == primaryBaseUrl) break;
        }
      } catch (_) {}
    }
    return ok;
  }

  static Future<(List<MovieItem>, bool)> fetchExploreShows({
    int page = 0,
    int size = 50,
    bool forceRefresh = false,
  }) async {
    if (page == 0 &&
        activeLanguageId > 0 &&
        (_initializedLangs[activeLanguageId] != true || forceRefresh)) {
      await selectLanguage(activeLanguageId);
    }

    final path =
        '/feedservice/v2/explore/shows?page=$page&size=$size&intCount=0';
    for (final host in [fallbackBaseUrl, primaryBaseUrl]) {
      final body = await _getBody(host, path, timeout: const Duration(seconds: 10));
      if (body == null) continue;
      final parsed = _parseExploreShowsBody(body, size: size);
      if (parsed.$1.isNotEmpty) return parsed;
    }
    return (<MovieItem>[], false);
  }

  static (List<MovieItem>, bool) _parseExploreShowsBody(
    String body, {
    int size = 50,
  }) {
    try {
      final root = jsonDecode(body);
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

      final items = <MovieItem>[];
      for (var i = 0; i < rawArr.length; i++) {
        final wrapper = rawArr[i];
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
        _rememberTitle(title);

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
    String showId,
  ) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return (0, <DramaEpisodeItem>[]);
    final path = '/feedservice/v1/episode/list/$cleanId';
    for (final host in _hosts) {
      final body = await _getBody(host, path);
      if (body == null) continue;
      try {
        final root = jsonDecode(body);
        if (root is! Map<String, dynamic>) continue;
        final data = root['data'];
        if (data is! Map<String, dynamic>) continue;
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
        if (eps.isNotEmpty || epCount > 0) {
          return (epCount > 0 ? epCount : eps.length, eps);
        }
      } catch (_) {}
    }
    return (0, <DramaEpisodeItem>[]);
  }

  static Future<List<DramaEpisodeItem>> fetchEpisodeMetadata(
    String showId, {
    int cursor = 0,
    bool includeDirNext = true,
  }) async {
    final cleanId = _cleanShowId(showId);
    if (cleanId.isEmpty) return [];
    final suffix = includeDirNext ? '&dir=NEXT' : '';
    final path = '/feedservice/v1/episode/metadata/$cleanId?cursor=$cursor$suffix';
    for (final host in _hosts) {
      final body = await _getBody(host, path);
      if (body == null) continue;
      final parsed =
          parseEpisodeMetadataResponse(cleanId, body, cursor: cursor);
      if (parsed.isNotEmpty) return parsed;
    }
    return [];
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

  /// Dynamic cursor per episode switch: cursor = (episodeIndex - 1).clamp(0, 10000)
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

    // Dynamic cursor changes immediately when episode changes (ep 1 -> 0, ep 2 -> 1, ...)
    final dynamicCursor = (episodeIndex - 1).clamp(0, 10000);
    final cursorsToTry = <int>{
      dynamicCursor,
      ((episodeIndex - 1) ~/ 5) * 5,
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

    final noDirMeta = await fetchEpisodeMetadata(
      cleanId,
      cursor: dynamicCursor,
      includeDirNext: false,
    );
    final noDirFound = noDirMeta
        .where((e) => e.url.isNotEmpty && e.index == episodeIndex)
        .firstOrNull;
    if (noDirFound != null) {
      return noDirFound.url;
    }

    final (_, epList) = await fetchEpisodeList(cleanId);
    final fromList = epList
        .where((e) => e.index == episodeIndex && e.url.isNotEmpty)
        .firstOrNull;
    return fromList?.url;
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
            final nameM =
                RegExp(r'NAME="([^"]+)"', caseSensitive: false).firstMatch(line);
            final nameNorm = nameM != null
                ? MovieStream.normalizeResolutionDigits(nameM.group(1) ?? '')
                : '';
            currentRes =
                (int.tryParse(nameNorm) ?? 0) > 0 ? nameNorm : '';
          }
          final bwM = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
          currentBw = int.tryParse(bwM?.group(1) ?? '') ?? 0;
          if (currentRes.isEmpty && currentBw > 0) {
            if (currentBw >= 18000000) {
              currentRes = '4320';
            } else if (currentBw >= 8000000) {
              currentRes = '2160';
            } else if (currentBw >= 5000000) {
              currentRes = '1440';
            } else if (currentBw >= 2500000) {
              currentRes = '1080';
            } else if (currentBw >= 1200000) {
              currentRes = '720';
            } else if (currentBw >= 750000) {
              currentRes = '540';
            } else if (currentBw >= 450000) {
              currentRes = '480';
            } else if (currentBw >= 220000) {
              currentRes = '360';
            } else {
              currentRes = '240';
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
      return MovieStream.normalizeTopQualities(streams);
    } catch (_) {
      return [masterFallback];
    }
  }

  @visibleForTesting
  static (List<MovieItem>, bool) parseSearchResponse(
    String body, {
    int page = 0,
    int size = 20,
  }) {
    try {
      final root = jsonDecode(body);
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
      for (var i = 0; i < contentArr.length; i++) {
        final raw = contentArr[i];
        if (raw is! Map<String, dynamic>) continue;
        final m = parseShowObject(raw, fallbackIndex: i);
        if (m != null) list.add(m);
      }
      return (list, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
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
                '$fallbackBaseUrl/userservice/v1/language/select?langId=$langId',
              ),
              headers: _headers(deviceId: devId),
              body: jsonEncode({'langId': langId}),
            )
            .timeout(const Duration(seconds: 6));
        _initializedLangs[langId] = true;
      } catch (_) {}
    }

    final body = await _getBody(
      fallbackBaseUrl,
      '/searchservice/v1/search/$encodedQuery?page=$page&size=$size',
      deviceId: devId,
    );
    if (body == null) return (<MovieItem>[], false);
    return parseSearchResponse(body, page: page, size: size);
  }

  static Future<(List<MovieItem>, bool)> searchShowsPage(
    String query, {
    int page = 0,
    int size = 20,
  }) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return (<MovieItem>[], false);
    final encoded = Uri.encodeComponent(trimmed);
    final path = '/searchservice/v1/search/$encoded?page=$page&size=$size';

    // 1. Primary direct global search on storytv.ixadrama.in
    final primaryBody = await _getBody(primaryBaseUrl, path);
    if (primaryBody != null) {
      final parsed = parseSearchResponse(primaryBody, page: page, size: size);
      if (parsed.$1.isNotEmpty) {
        return parsed;
      }
    }

    // 2. Fallback host (direct first, then multi-language sweep)
    final fallbackBody = await _getBody(fallbackBaseUrl, path);
    if (fallbackBody != null) {
      final parsed = parseSearchResponse(fallbackBody, page: page, size: size);
      if (parsed.$1.isNotEmpty) {
        return parsed;
      }
    }

    const langs = [2, 6, 7, 3, 9];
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
