import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class KukuTvTab {
  const KukuTvTab({
    required this.slug,
    required this.title,
    this.isSelected = false,
  });

  final String slug;
  final String title;
  final bool isSelected;
}

class KukuTvGenreFilter {
  const KukuTvGenreFilter({
    required this.slug,
    required this.title,
    required this.uri,
    this.imageUrl = '',
  });

  final String slug;
  final String title;
  final String uri;
  final String imageUrl;
}

class KukuTvHomeFeed {
  const KukuTvHomeFeed({
    this.tabs = const [],
    this.filters = const [],
    this.heroItems = const [],
    this.sections = const [],
    this.gridShows = const [],
    this.hasMore = false,
    this.nextPageNum = 2,
  });

  final List<KukuTvTab> tabs;
  final List<KukuTvGenreFilter> filters;
  final List<MovieItem> heroItems;
  final List<CategorySection> sections;
  final List<MovieItem> gridShows;
  final bool hasMore;
  final int nextPageNum;
}

class KukuTvEpisodesResult {
  const KukuTvEpisodesResult({
    this.totalEpisodes = 0,
    this.totalPages = 1,
    this.episodes = const [],
  });

  final int totalEpisodes;
  final int totalPages;
  final List<DramaEpisodeItem> episodes;

  KukuTvEpisodesResult copyWith({
    int? totalEpisodes,
    int? totalPages,
    List<DramaEpisodeItem>? episodes,
  }) {
    return KukuTvEpisodesResult(
      totalEpisodes: totalEpisodes ?? this.totalEpisodes,
      totalPages: totalPages ?? this.totalPages,
      episodes: episodes ?? this.episodes,
    );
  }
}

class KukuTvSearchLanguage {
  const KukuTvSearchLanguage({
    required this.id,
    required this.title,
    this.slug = '',
    this.isSelected = false,
  });

  final String id;
  final String title;
  final String slug;
  final bool isSelected;
}

class KukuTvSearchResult {
  const KukuTvSearchResult({
    this.items = const [],
    this.languages = const [],
    this.selectedLanguageId = '',
    this.hasMore = false,
  });

  final List<MovieItem> items;
  final List<KukuTvSearchLanguage> languages;
  final String selectedLanguageId;
  final bool hasMore;
}

class KukuTvApiService {
  KukuTvApiService._();

  static final http.Client _http = http.Client();
  static const String baseUrl = 'https://kukurlx.ixadrama.in';
  static const String fallbackBaseUrl = 'https://kukufm.com';
  static const String userAgent = 'kukufm-android-reels/6.0.6';

  static String _activeAuthHeader = '';
  static DateTime? _primaryHostDownUntil;
  static const Duration _primaryHostCooldown = Duration(minutes: 2);

  static const Map<String, String> streamHeaders = {
    'User-Agent': userAgent,
    'Accept': '*/*',
  };

  static const List<KukuTvTab> defaultTabs = [
    KukuTvTab(slug: 'popular', title: 'Popular', isSelected: true),
    KukuTvTab(slug: 'ai-drama', title: 'AI Drama'),
    KukuTvTab(slug: 'originals', title: 'Originals'),
    KukuTvTab(slug: 'k-drama', title: 'K Drama'),
    KukuTvTab(slug: 'ranking', title: 'Ranking'),
  ];

  static const List<(String, String)> defaultLanguageCards = [
    ('Hindi', 'hindi'),
    ('English', 'english'),
    ('Telugu', 'telugu'),
    ('Bangla', 'bangla'),
    ('Tamil', 'tamil'),
    ('Malayalam', 'malayalam'),
    ('Kannada', 'kannada'),
  ];

  static const List<KukuTvSearchLanguage> defaultSearchLanguages = [
    KukuTvSearchLanguage(id: '1', title: 'Hindi', slug: 'hindi', isSelected: true),
    KukuTvSearchLanguage(id: '2', title: 'English', slug: 'english'),
    KukuTvSearchLanguage(id: '8', title: 'Tamil', slug: 'tamil'),
    KukuTvSearchLanguage(id: '3', title: 'Telugu', slug: 'telugu'),
    KukuTvSearchLanguage(id: '13', title: 'Kannada', slug: 'kannada'),
    KukuTvSearchLanguage(id: '9', title: 'Malayalam', slug: 'malayalam'),
    KukuTvSearchLanguage(id: '5', title: 'Bengali', slug: 'bengali'),
    KukuTvSearchLanguage(id: '7', title: 'Punjabi', slug: 'punjabi'),
    KukuTvSearchLanguage(id: '23', title: 'Haryanvi', slug: 'haryanvi'),
  ];

  static const List<(String, String)> defaultGenreCards = [
    ('Action', 'action'),
    ('Rebirth', 'rebirth'),
    ('Fantasy', 'fantasy'),
    ('Sports', 'sports'),
    ('Mythology', 'mythology'),
    ('Supernatural', 'supernatural'),
    ('Drama', 'drama'),
    ('Billionaire', 'billionaire'),
    ('Period drama', 'period-drama'),
    ('Politics', 'politics'),
    ('Crime', 'crime'),
    ('Romance', 'romance'),
    ('Horror', 'horror'),
    ('Revenge', 'revenge'),
    ('Mystery', 'mystery'),
    ('Thriller', 'thriller'),
    ('Reality', 'reality'),
  ];

  static final List<String> _cachedSuggestionTitles = [];
  static final Map<String, String> _episodeStreamCache = {};
  static final Map<String, int> _showTotalEpisodesCache = {};
  static final Map<String, KukuTvEpisodesResult> _episodePageCache = {};
  static final Map<String, Future<KukuTvEpisodesResult>> _inFlightEpisodePages = {};
  static final Map<String, List<MovieStream>> _hlsQualitiesCache = {};
  static final Map<String, ({KukuTvHomeFeed feed, DateTime cachedAt})>
      _homeFeedCache = {};
  static const Duration _homeCacheTtl = Duration(minutes: 4);

  static bool _isHomeV3AuthRejected = false;
  static bool _isSearchV3AuthRejected = false;

  /// Proxies raw KukuFM S3 / unoptimized CDN URLs through WebP thumbnail CDN
  /// so cards load fast and never hit HTTP 403 on direct S3 buckets.
  @visibleForTesting
  static String optimizeImageUrl(
    String rawUrl, {
    int width = 360,
    int quality = 70,
  }) {
    var trimmed = rawUrl.trim();
    if (trimmed.isEmpty) return '';
    if (trimmed.toLowerCase().startsWith('http://images.cdn.kukufm.com/')) {
      trimmed = 'https://${trimmed.substring('http://'.length)}';
    }
    const prefix = 'https://images.cdn.kukufm.com/';
    if (trimmed.toLowerCase().startsWith(prefix)) {
      final rest = trimmed.substring(prefix.length);
      final lowerRest = rest.toLowerCase();
      if (!lowerRest.startsWith('http://') &&
          !lowerRest.startsWith('https://')) {
        return trimmed;
      }
      return '${prefix}f:webp/w:$width/q:$quality/$rest';
    }
    final lower = trimmed.toLowerCase();
    final isRawKukuS3 = lower.contains('kukufm.s3.amazonaws.com') ||
        lower.contains('kukufm.s3.ap-south-1.amazonaws.com') ||
        lower.contains('s3.ap-south-1.amazonaws.com/kukufm') ||
        lower.contains('s3.amazonaws.com/kukufm');
    if (isRawKukuS3) {
      return '${prefix}f:webp/w:$width/q:$quality/$trimmed';
    }
    return trimmed;
  }

  /// Returns HTTP headers required by KukuFM's image CDN. Cloudflare rejects
  /// the default Dart User-Agent on `images.cdn.kukufm.com` with HTTP 403.
  static Map<String, String>? imageHeadersForUrl(
    String url, {
    Map<String, String> customHeaders = const {},
  }) {
    if (customHeaders.isNotEmpty) return customHeaders;
    final lower = url.trim().toLowerCase();
    if (lower.contains('kukufm.com') || lower.contains('ixadrama.in')) {
      return streamHeaders;
    }
    return null;
  }

  /// Unwraps a `images.cdn.kukufm.com/f:webp/.../https://...` transform URL
  /// back to its direct origin S3 URL for fallback loading.
  static String fallbackRawImageUrl(String url) {
    final trimmed = url.trim();
    const prefix = 'https://images.cdn.kukufm.com/';
    if (!trimmed.toLowerCase().startsWith(prefix)) return '';
    final rest = trimmed.substring(prefix.length);
    final idx = rest.indexOf('https://');
    if (idx > 0) return rest.substring(idx);
    if (idx == 0) return rest;
    final httpIdx = rest.indexOf('http://');
    if (httpIdx >= 0) return rest.substring(httpIdx);
    return '';
  }

  /// Strips native-script suffix like "Hindi • हिंदी" to English-only "Hindi".
  static String cleanSearchLanguageTitle(String rawTitle, {String slug = ''}) {
    final beforeBullet =
        rawTitle.split('•').first.split('·').first.trim();
    final hasAsciiLetter =
        RegExp(r'[A-Za-z]').hasMatch(beforeBullet);
    if (beforeBullet.isNotEmpty && hasAsciiLetter) {
      return beforeBullet;
    }
    final fromSlug = slug.replaceAll('-', ' ').trim();
    if (fromSlug.isNotEmpty) {
      return fromSlug[0].toUpperCase() + fromSlug.substring(1);
    }
    return rawTitle.trim();
  }

  /// Returns true if the given JWT header is empty, malformed, or expired
  /// (within a 60-second safety buffer).
  @visibleForTesting
  static bool isJwtExpired(String authHeader) {
    final trimmed = authHeader.trim();
    if (trimmed.isEmpty) return true;
    final token = trimmed
        .replaceFirst(RegExp(r'^(jwt|bearer)\s+', caseSensitive: false), '')
        .trim();
    final parts = token.split('.');
    if (parts.length != 3) return true;
    try {
      final normalized = base64Url.normalize(parts[1]);
      final decoded = utf8.decode(base64Url.decode(normalized));
      final payload = jsonDecode(decoded);
      if (payload is! Map<String, dynamic>) return true;
      final exp = _parseInt(payload['exp']);
      if (exp <= 0) return true;
      final nowSec = DateTime.now().millisecondsSinceEpoch ~/ 1000;
      return nowSec >= (exp - 60);
    } catch (_) {
      return true;
    }
  }

  /// Stores a fresh JWT only if it is valid and not expired.
  static void setAuthToken(String rawToken) {
    final trimmed = rawToken.trim();
    if (trimmed.isEmpty) return;
    final formatted = RegExp(r'^(jwt|bearer)\s+', caseSensitive: false)
            .hasMatch(trimmed)
        ? trimmed
        : 'jwt $trimmed';
    if (!isJwtExpired(formatted)) {
      _activeAuthHeader = formatted;
      _isHomeV3AuthRejected = false;
      _isSearchV3AuthRejected = false;
    }
  }

  static bool get _hasValidAuthToken =>
      _activeAuthHeader.isNotEmpty && !isJwtExpired(_activeAuthHeader);

  /// Resets auth-rejection flags, host failover cooldown, and page-1 cache so
  /// app open and pull-to-refresh always probe fresh state and latest data.
  static void resetSessionForRefresh() {
    _isHomeV3AuthRejected = false;
    _isSearchV3AuthRejected = false;
    _primaryHostDownUntil = null;
    if (isJwtExpired(_activeAuthHeader)) {
      _activeAuthHeader = '';
    }
    _homeFeedCache.removeWhere((key, _) => key.endsWith('_1'));
  }

  static void _captureRefreshedToken(Map<String, String> responseHeaders) {
    for (final key in const [
      'x-auth-token',
      'x-jwt-token',
      'x-access-token',
      'authorization',
    ]) {
      final value = responseHeaders[key];
      if (value != null && value.trim().isNotEmpty) {
        setAuthToken(value);
        return;
      }
    }
  }

  static Map<String, String> _headers({bool includeAuth = false}) {
    final attachAuth = includeAuth && _hasValidAuthToken;
    return {
      'User-Agent': userAgent,
      'cache-control': 'no-cache',
      'content-type': 'application/json',
      'client-country': 'IN',
      if (attachAuth) 'authorization': _activeAuthHeader,
      'install-source': 'google_play',
      'lang': 'english',
      'app-version': '60006',
      'package-name': 'com.vlv.aravali.reels',
      'build-number': '6000600',
      'os-version': '34',
      'play-store-country': 'IN',
    };
  }

  static String? _extractRelativePath(String pathOrUrl) {
    final trimmed = pathOrUrl.trim();
    if (trimmed.isEmpty) return null;
    if (!trimmed.startsWith('http://') && !trimmed.startsWith('https://')) {
      return trimmed.startsWith('/') ? trimmed : '/$trimmed';
    }
    final uri = Uri.tryParse(trimmed);
    if (uri == null) return null;
    final host = uri.host.toLowerCase();
    if (host == 'kukurlx.ixadrama.in' ||
        host == 'kukufm.com' ||
        host.endsWith('.kukufm.com')) {
      final query = uri.hasQuery ? '?${uri.query}' : '';
      return '${uri.path}$query';
    }
    return null;
  }

  static Future<({String? body, int statusCode, bool networkFailed})>
      _getSingleHost(
    String fullUrl, {
    required bool includeAuth,
    required Duration timeout,
  }) async {
    try {
      final resp = await _http
          .get(
            Uri.parse(fullUrl),
            headers: _headers(includeAuth: includeAuth),
          )
          .timeout(timeout);
      _captureRefreshedToken(resp.headers);
      if (resp.statusCode >= 200 &&
          resp.statusCode < 300 &&
          resp.bodyBytes.isNotEmpty) {
        return (
          body: utf8.decode(resp.bodyBytes, allowMalformed: true),
          statusCode: resp.statusCode,
          networkFailed: false,
        );
      }
      return (
        body: null,
        statusCode: resp.statusCode,
        networkFailed: resp.statusCode >= 500,
      );
    } catch (_) {
      return (body: null, statusCode: 0, networkFailed: true);
    }
  }

  static Future<String?> _executeGet(
    String pathOrUrl, {
    bool requireAuth = false,
    Duration timeout = const Duration(seconds: 10),
  }) async {
    final trimmed = pathOrUrl.trim();
    if (trimmed.isEmpty) return null;

    final relativePath = _extractRelativePath(trimmed);
    final checkPath = relativePath ?? trimmed;
    final isHomeV3 = checkPath.contains('/api/v3/home/');
    final isSearchV3 = checkPath.contains('/api/v3/search/');
    final isV3 = checkPath.contains('/api/v3/');

    if (isHomeV3 && _isHomeV3AuthRejected) return null;
    if (isSearchV3 && _isSearchV3AuthRejected) return null;

    final shouldIncludeAuth = requireAuth || isV3;

    // External absolute URL outside kukurlx/kukufm hosts.
    if (relativePath == null) {
      final res = await _getSingleHost(
        trimmed,
        includeAuth: shouldIncludeAuth,
        timeout: timeout,
      );
      return res.body;
    }

    final now = DateTime.now();
    final primaryInCooldown = _primaryHostDownUntil != null &&
        now.isBefore(_primaryHostDownUntil!);

    // 1. Try primary proxy host first (snappy probe so downtime doesn't stall).
    if (!primaryInCooldown) {
      final primaryTimeout = timeout > const Duration(milliseconds: 3500)
          ? const Duration(milliseconds: 3500)
          : timeout;
      final primaryRes = await _getSingleHost(
        '$baseUrl$relativePath',
        includeAuth: shouldIncludeAuth,
        timeout: primaryTimeout,
      );
      if (primaryRes.body != null) return primaryRes.body;
      if (primaryRes.statusCode == 401 || primaryRes.statusCode == 403) {
        if (shouldIncludeAuth && _hasValidAuthToken) {
          if (isHomeV3) {
            _isHomeV3AuthRejected = true;
          } else if (isSearchV3) {
            _isSearchV3AuthRejected = true;
          }
        }
        if (isV3 && !_hasValidAuthToken) return null;
      }
      if (primaryRes.networkFailed) {
        _primaryHostDownUntil = DateTime.now().add(_primaryHostCooldown);
      }
      if (!primaryRes.networkFailed &&
          primaryRes.statusCode != 401 &&
          primaryRes.statusCode != 403 &&
          primaryRes.statusCode != 404) {
        return null;
      }
    }

    // 2. Skip guaranteed-401 v3 requests on direct kukufm.com without a valid JWT
    // so callers immediately use the fast public no-auth v2.2/v1.2/v2.3 endpoints.
    if (isV3 && !_hasValidAuthToken) {
      return null;
    }

    final fallbackRes = await _getSingleHost(
      '$fallbackBaseUrl$relativePath',
      includeAuth: shouldIncludeAuth,
      timeout: timeout,
    );
    if (fallbackRes.statusCode == 401 || fallbackRes.statusCode == 403) {
      if (shouldIncludeAuth) {
        if (isHomeV3) {
          _isHomeV3AuthRejected = true;
        } else if (isSearchV3) {
          _isSearchV3AuthRejected = true;
        }
      }
      return null;
    }
    return fallbackRes.body;
  }

  static void _rememberTitle(String title) {
    final t = title.trim();
    if (t.isNotEmpty &&
        !_cachedSuggestionTitles.contains(t) &&
        _cachedSuggestionTitles.length < 400) {
      _cachedSuggestionTitles.add(t);
    }
  }

  static String cleanShowSlug(String rawIdOrSlug) {
    var trimmed = rawIdOrSlug.trim();
    if (trimmed.startsWith('kukutv_')) {
      trimmed = trimmed.substring('kukutv_'.length);
    }
    final uriMatch = RegExp(r'kukufm/show/([^/?#]+)').firstMatch(trimmed);
    if (uriMatch != null) {
      return (uriMatch.group(1) ?? '').replaceAll(RegExp(r'^/+|/+$'), '');
    }
    return trimmed.replaceAll(RegExp(r'^/+|/+$'), '');
  }

  static String _firstNonEmpty(List<dynamic> candidates) {
    for (final c in candidates) {
      if (c == null) continue;
      final s = c.toString().trim();
      if (s.isNotEmpty && s.toLowerCase() != 'null') return s;
    }
    return '';
  }

  static int _parseInt(dynamic raw, {int fallback = 0}) {
    if (raw is int) return raw;
    if (raw is double) return raw.toInt();
    return int.tryParse('${raw ?? ''}') ?? fallback;
  }

  @visibleForTesting
  static MovieItem? parseShowEntry(
    Map<String, dynamic> obj, {
    int fallbackIndex = 0,
  }) {
    final entryType = (obj['view_type'] ?? '').toString().trim();
    if (entryType.toLowerCase() == 'feedback') return null;

    final showObj = obj['show'] is Map<String, dynamic>
        ? obj['show'] as Map<String, dynamic>
        : obj;
    final showType = (showObj['show_type'] ?? '').toString().trim();
    if (showType.isNotEmpty && showType.toLowerCase() != 'reel') return null;
    if (showObj['is_reel'] == false) return null;

    final uri = _firstNonEmpty([obj['uri'], showObj['uri']]);
    final slugFromUri =
        RegExp(r'kukufm/show/([^/?#]+)').firstMatch(uri)?.group(1) ?? '';

    final slug = _firstNonEmpty([showObj['slug'], obj['slug'], slugFromUri]);
    final rawNumericId =
        showObj['id'] != null && showObj['id'].toString() != 'null'
            ? showObj['id'].toString().trim()
            : '';
    final resolvedId = slug.isNotEmpty ? slug : rawNumericId;
    if (resolvedId.isEmpty) return null;

    var title = _firstNonEmpty([showObj['title'], obj['title']]);
    if (title.isEmpty && slug.isNotEmpty) {
      final spaced = slug.replaceAll('-', ' ');
      title = spaced[0].toUpperCase() + spaced.substring(1);
    }
    _rememberTitle(title);

    final description = (showObj['description'] ?? '').toString().trim();
    final otherImages = showObj['other_images'] is Map<String, dynamic>
        ? showObj['other_images'] as Map<String, dynamic>
        : null;
    // Search API sets other_images=null while show.thumbnail_data is populated.
    final thumbData = showObj['thumbnail_data'] is Map<String, dynamic>
        ? showObj['thumbnail_data'] as Map<String, dynamic>
        : (otherImages?['thumbnail_data'] is Map<String, dynamic>
            ? otherImages!['thumbnail_data'] as Map<String, dynamic>
            : null);
    final titleImgSizes = otherImages?['title_image_sizes'] is Map<String, dynamic>
        ? otherImages!['title_image_sizes'] as Map<String, dynamic>
        : null;

    final rawPortraitUrl = _firstNonEmpty([
      thumbData?['dvd_portrait'],
      otherImages?['dvd_portrait'],
      otherImages?['reel_image'],
      otherImages?['vertical_thumbnail'],
      showObj['image'],
      obj['image'],
      thumbData?['key_art'],
      otherImages?['landscape_image'],
    ]);
    final portraitUrl =
        optimizeImageUrl(rawPortraitUrl, width: 360, quality: 70);

    final rawLandscapeUrl = _firstNonEmpty([
      thumbData?['key_art'],
      otherImages?['landscape_image'],
      obj['image'],
      showObj['image'],
      rawPortraitUrl,
    ]);
    final landscapeUrl =
        optimizeImageUrl(rawLandscapeUrl, width: 720, quality: 75);

    final rawTitleImageUrl = _firstNonEmpty([
      thumbData?['title_image'],
      (otherImages?['thumbnail_data'] is Map<String, dynamic>)
          ? (otherImages!['thumbnail_data'] as Map<String, dynamic>)['title_image']
          : null,
      titleImgSizes?['360'],
      otherImages?['title_image'],
    ]);
    final titleImageUrl =
        optimizeImageUrl(rawTitleImageUrl, width: 360, quality: 85);

    final metaObj = obj['metadata'] is Map<String, dynamic>
        ? obj['metadata'] as Map<String, dynamic>
        : null;
    final showMetaObj = showObj['metadata'] is Map<String, dynamic>
        ? showObj['metadata'] as Map<String, dynamic>
        : null;

    final tags = <String>[];
    if (showMetaObj?['genres'] is List) {
      for (final g in showMetaObj!['genres'] as List) {
        final s = g.toString().trim();
        if (s.isNotEmpty) tags.add(s);
      }
    }
    if (metaObj?['styled_tropes'] is List) {
      for (final st in metaObj!['styled_tropes'] as List) {
        if (st is Map<String, dynamic> && st['tropes'] is List) {
          for (final tObj in st['tropes'] as List) {
            if (tObj is Map<String, dynamic>) {
              final t = (tObj['text'] ?? '').toString().trim();
              if (t.isNotEmpty && !tags.contains(t)) tags.add(t);
            }
          }
        }
      }
    }
    if (metaObj?['tags'] is List) {
      for (final tObj in metaObj!['tags'] as List) {
        if (tObj is Map<String, dynamic>) {
          final t = (tObj['tag_text'] ?? '').toString().trim();
          if (t.isNotEmpty && !tags.contains(t)) tags.add(t);
        }
      }
    }

    final epiInfoText = (metaObj?['epi_info_text'] ?? '').toString().trim();
    final parsedEpFromText =
        int.tryParse(RegExp(r'(\d+)').firstMatch(epiInfoText)?.group(1) ?? '') ??
            0;
    final rawNEpisodes = _parseInt(showObj['n_episodes']);
    final totalEpisodes = rawNEpisodes > 0 ? rawNEpisodes : parsedEpFromText;
    if (totalEpisodes > 0) {
      _showTotalEpisodesCache[resolvedId] = totalEpisodes;
    }

    final topLabel = _firstNonEmpty([
      metaObj?['top_label_text'],
      showMetaObj?['top_label'],
    ]);

    final genreStr =
        tags.isNotEmpty ? tags.take(2).join(' • ') : 'Short Drama';
    final cornerText = epiInfoText.isNotEmpty
        ? epiInfoText
        : (totalEpisodes > 0 ? '$totalEpisodes Eps' : topLabel);

    return MovieItem(
      id: resolvedId.isNotEmpty ? resolvedId : 'kukutv_$fallbackIndex',
      title: title,
      description:
          description.isNotEmpty ? description : tags.join(' • '),
      coverUrl: portraitUrl,
      backdropUrl: landscapeUrl.isNotEmpty ? landscapeUrl : portraitUrl,
      genre: genreStr,
      country: 'KukuTV',
      corner: cornerText,
      isShort: true,
      detailPath: resolvedId,
      source: 'kukutv',
      uploadBy: 'KukuTV',
      customHeaders: streamHeaders,
      totalEpisodes: totalEpisodes,
      isSeries: true,
      isKukuTvServer: true,
      subjectType: 7,
      titleImageUrl: titleImageUrl,
    );
  }

  @visibleForTesting
  static KukuTvHomeFeed parseHomepageFeed(
    String body,
    String tabSlug,
    int page,
  ) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) {
        return const KukuTvHomeFeed(tabs: defaultTabs);
      }
      final navArr = root['nav_bar_items'];
      final tabs = <KukuTvTab>[];
      if (navArr is List) {
        for (final raw in navArr) {
          if (raw is! Map<String, dynamic>) continue;
          final slug = (raw['slug'] ?? '').toString().trim();
          final title = (raw['title'] ?? '').toString().trim();
          if (slug.isNotEmpty && title.isNotEmpty) {
            tabs.add(
              KukuTvTab(
                slug: slug,
                title: title,
                isSelected: raw['is_selected'] == true || slug == tabSlug,
              ),
            );
          }
        }
      }

      final itemsArr = root['items'] is List ? root['items'] as List : const [];
      final heroItems = <MovieItem>[];
      final sections = <CategorySection>[];
      final gridShows = <MovieItem>[];
      final filters = <KukuTvGenreFilter>[];

      for (var i = 0; i < itemsArr.length; i++) {
        final secObj = itemsArr[i];
        if (secObj is! Map<String, dynamic>) continue;
        final viewType = (secObj['view_type'] ?? '').toString().trim();
        final secTitle = (secObj['title'] ?? '').toString().trim();
        final rawSecSlug = (secObj['slug'] ?? '').toString().trim();
        final secSlug =
            rawSecSlug.isNotEmpty ? rawSecSlug : 'kuku_sec_${page}_$i';
        final secUri = secObj['uri'] == null
            ? ''
            : secObj['uri'].toString().trim();
        final innerArr =
            secObj['items'] is List ? secObj['items'] as List : const [];

        switch (viewType) {
          case 'banner':
            for (var j = 0; j < innerArr.length; j++) {
              final bObj = innerArr[j];
              if (bObj is Map<String, dynamic>) {
                final item = parseShowEntry(bObj, fallbackIndex: j);
                if (item != null) heroItems.add(item);
              }
            }
          case 'filters':
            for (var j = 0; j < innerArr.length; j++) {
              final fWrap = innerArr[j];
              if (fWrap is! Map<String, dynamic>) continue;
              final fObj = fWrap['filter'] is Map<String, dynamic>
                  ? fWrap['filter'] as Map<String, dynamic>
                  : fWrap;
              final fTitle = (fObj['title'] ?? '').toString().trim();
              final fSlug = _firstNonEmpty([fObj['slug'], 'filter_$j']);
              final fUri = _firstNonEmpty([fObj['uri'], fWrap['uri']]);
              if (fTitle.isNotEmpty && fUri.isNotEmpty) {
                filters.add(
                  KukuTvGenreFilter(slug: fSlug, title: fTitle, uri: fUri),
                );
              }
            }
          case 'grid_genres_tray':
          case 'grid_genres':
            final genreCards = <MovieItem>[];
            for (var j = 0; j < innerArr.length; j++) {
              final gWrap = innerArr[j];
              if (gWrap is! Map<String, dynamic>) continue;
              final gObj = gWrap['genre'] is Map<String, dynamic>
                  ? gWrap['genre'] as Map<String, dynamic>
                  : gWrap;
              final gTitle = (gObj['title'] ?? '').toString().trim();
              final gSlug = _firstNonEmpty([
                gObj['slug'],
                gWrap['slug'],
                'genre_$j',
              ]);
              final gUri = _firstNonEmpty([gObj['uri'], gWrap['uri']]);
              final rawGImg = _firstNonEmpty([gObj['image']]);
              final gImg =
                  optimizeImageUrl(rawGImg, width: 360, quality: 70);
              if (gImg.isNotEmpty && gUri.isNotEmpty) {
                genreCards.add(
                  MovieItem(
                    id: 'kukutv_cat_$gSlug',
                    title: '',
                    description: gTitle,
                    coverUrl: gImg,
                    backdropUrl: gImg,
                    genre: gTitle,
                    country: 'KukuTV',
                    detailPath: gUri,
                    source: 'kukutv_category',
                    customHeaders: streamHeaders,
                    coverWidth: 352,
                    coverHeight: 122,
                    isKukuTvServer: true,
                    subjectType: 0,
                  ),
                );
              }
            }
            if (genreCards.isNotEmpty) {
              sections.add(
                CategorySection(
                  id: '${tabSlug}_${secSlug}_$i',
                  title: secTitle.isNotEmpty ? secTitle : 'Popular Genres',
                  type: 'KUKUTV_GENRE_CARDS',
                  items: genreCards,
                  detailPath: secSlug,
                ),
              );
            }
          case 'grid_single_show':
          case 'grid_ranking_single_show':
            for (var j = 0; j < innerArr.length; j++) {
              final sObj = innerArr[j];
              if (sObj is Map<String, dynamic>) {
                final item =
                    parseShowEntry(sObj, fallbackIndex: i * 100 + j);
                if (item != null) gridShows.add(item);
              }
            }
          default:
            final shows = <MovieItem>[];
            for (var j = 0; j < innerArr.length; j++) {
              final sObj = innerArr[j];
              if (sObj is Map<String, dynamic>) {
                final item =
                    parseShowEntry(sObj, fallbackIndex: i * 100 + j);
                if (item != null) shows.add(item);
              }
            }
            if (shows.isNotEmpty) {
              if (page > 1 && secUri.isEmpty) {
                gridShows.addAll(shows);
              } else {
                sections.add(
                  CategorySection(
                    id: '${tabSlug}_${secSlug}_$i',
                    title: secTitle.isNotEmpty ? secTitle : 'Featured Dramas',
                    type: 'KUKUTV_SECTION',
                    items: shows,
                    genreTopId: secUri,
                    detailPath: secSlug,
                  ),
                );
              }
            }
        }
      }

      final hasMore = root['has_more'] == true;
      final nextPage = _parseInt(root['next_page_num'], fallback: page + 1);

      return KukuTvHomeFeed(
        tabs: tabs.isNotEmpty ? tabs : defaultTabs,
        filters: _distinctFilters(filters),
        heroItems: _distinctMovies(heroItems),
        sections: sections,
        gridShows: _distinctMovies(gridShows),
        hasMore: hasMore,
        nextPageNum: nextPage,
      );
    } catch (_) {
      return const KukuTvHomeFeed(tabs: defaultTabs);
    }
  }

  static List<MovieItem> _distinctMovies(List<MovieItem> list) {
    final seen = <String>{};
    return list.where((m) => seen.add(m.id)).toList();
  }

  static List<KukuTvGenreFilter> _distinctFilters(
    List<KukuTvGenreFilter> list,
  ) {
    final seen = <String>{};
    return list.where((f) => seen.add(f.slug)).toList();
  }

  static CategorySection _buildDefaultLanguageSection(String tabSlug) {
    final cards = defaultLanguageCards.map((entry) {
      final (title, iconSlug) = entry;
      final imgUrl = optimizeImageUrl(
        'https://images.cdn.kukufm.com/https://kukufm.s3.ap-south-1.amazonaws.com/lang_icons/home-section/${iconSlug}_v2.webp',
        width: 360,
        quality: 70,
      );
      final enc = Uri.encodeQueryComponent(title);
      return MovieItem(
        id: 'kukutv_lang_$iconSlug',
        title: '',
        description: title,
        coverUrl: imgUrl,
        backdropUrl: imgUrl,
        genre: title,
        country: 'KukuTV',
        detailPath:
            '/api/v3/home/category_more_shows?size=10&show_category=$enc&selected_tab=popular&item_type=language',
        source: 'kukutv_category',
        customHeaders: streamHeaders,
        coverWidth: 352,
        coverHeight: 122,
        isKukuTvServer: true,
        subjectType: 0,
      );
    }).toList();
    return CategorySection(
      id: '${tabSlug}_browse_by_language',
      title: 'Browse by Language',
      type: 'KUKUTV_GENRE_CARDS',
      items: cards,
      detailPath: 'ml_popular_language_3_9',
    );
  }

  static CategorySection _buildDefaultGenreSection(String tabSlug) {
    final cards = defaultGenreCards.map((entry) {
      final (title, iconSlug) = entry;
      final imgUrl = optimizeImageUrl(
        'https://images.cdn.kukufm.com/https://kukufm.s3.ap-south-1.amazonaws.com/genre_icons/$iconSlug-col.webp',
        width: 360,
        quality: 70,
      );
      final enc = Uri.encodeQueryComponent(title);
      return MovieItem(
        id: 'kukutv_cat_$iconSlug',
        title: '',
        description: title,
        coverUrl: imgUrl,
        backdropUrl: imgUrl,
        genre: title,
        country: 'KukuTV',
        detailPath:
            '/api/v3/home/category_more_shows?size=10&show_category=$enc&selected_tab=popular&item_type=genre',
        source: 'kukutv_category',
        customHeaders: streamHeaders,
        coverWidth: 352,
        coverHeight: 122,
        isKukuTvServer: true,
        subjectType: 0,
      );
    }).toList();
    return CategorySection(
      id: '${tabSlug}_popular_genres',
      title: 'Popular Genres',
      type: 'KUKUTV_GENRE_CARDS',
      items: cards,
      detailPath: 'popular_genres',
    );
  }

  @visibleForTesting
  static String extractSearchQueryFromUri(String uriOrPath) {
    final catMatch =
        RegExp(r'[?&]show_category=([^&]+)').firstMatch(uriOrPath);
    if (catMatch != null) {
      final decoded =
          Uri.decodeQueryComponent(catMatch.group(1) ?? '').replaceAll('_', ' ').trim();
      return decoded.isNotEmpty ? decoded : 'drama';
    }
    final qMatch = RegExp(r'[?&]q=([^&]+)').firstMatch(uriOrPath);
    if (qMatch != null) {
      final decoded = Uri.decodeQueryComponent(qMatch.group(1) ?? '').trim();
      return decoded.isNotEmpty ? decoded : 'drama';
    }
    final lower = uriOrPath.toLowerCase();
    if (lower.contains('top_10') || lower.contains('most_searched')) {
      return 'love';
    }
    if (lower.contains('new_on_kuku') || lower.contains('new_releases')) {
      return 'drama';
    }
    if (lower.contains('most_watched')) return 'revenge';
    if (lower.contains('trending')) return 'billionaire';
    if (lower.contains('top_shows')) return 'thriller';
    return 'drama';
  }

  static Future<List<MovieItem>> _fetchPublicReelsQuery(
    String query, {
    int page = 1,
    Duration timeout = const Duration(seconds: 8),
  }) async {
    final trimmed = query.trim().isNotEmpty ? query.trim() : 'drama';
    final encoded = Uri.encodeQueryComponent(trimmed);
    final body = await _executeGet(
      '/api/v2.2/search/?q=$encoded&page=$page',
      timeout: timeout,
    );
    if (body == null) return const [];
    return parseShowListPage(body).$1;
  }

  static Future<KukuTvHomeFeed> _fetchPublicHomepageFeed(
    String tabSlug,
    int page,
  ) async {
    const rankingFilters = [
      KukuTvGenreFilter(
        slug: 'trending',
        title: 'Trending',
        uri: '/api/v2.2/search/?q=love',
      ),
      KukuTvGenreFilter(
        slug: 'most_searched',
        title: 'Most Searched',
        uri: '/api/v2.2/search/?q=billionaire',
      ),
      KukuTvGenreFilter(
        slug: 'most_watched',
        title: 'Most Watched',
        uri: '/api/v2.2/search/?q=revenge',
      ),
      KukuTvGenreFilter(
        slug: 'new_releases',
        title: 'New Releases',
        uri: '/api/v2.2/search/?q=thriller',
      ),
    ];

    if (page > 1) {
      final pageQuery = switch (tabSlug) {
        'ai-drama' => 'fantasy',
        'originals' => 'hindi',
        'k-drama' => 'romance',
        'ranking' => 'thriller',
        _ => 'drama',
      };
      final gridShows = await _fetchPublicReelsQuery(pageQuery, page: page);
      return KukuTvHomeFeed(
        tabs: defaultTabs,
        filters: tabSlug == 'ranking' ? rankingFilters : const [],
        gridShows: gridShows,
        hasMore: gridShows.length >= 10,
        nextPageNum: page + 1,
      );
    }

    switch (tabSlug) {
      case 'ai-drama':
        final results = await Future.wait([
          _fetchPublicReelsQuery('ai'),
          _fetchPublicReelsQuery('fantasy'),
        ]);
        final hot = results[0];
        final grid = results[1];
        return KukuTvHomeFeed(
          tabs: defaultTabs,
          sections: hot.isNotEmpty
              ? [
                  CategorySection(
                    id: 'ai_drama_hottest',
                    title: 'Hottest AI Dramas',
                    type: 'KUKUTV_SECTION',
                    items: hot,
                    genreTopId: '/api/v2.2/search/?q=ai',
                    detailPath: 'ai_drama_hottest',
                  ),
                ]
              : const [],
          gridShows: grid.isNotEmpty ? grid : hot,
          hasMore: grid.length >= 10,
          nextPageNum: 2,
        );
      case 'originals':
        final results = await Future.wait([
          _fetchPublicReelsQuery('original'),
          _fetchPublicReelsQuery('hindi'),
        ]);
        final orig = results[0];
        final grid = results[1];
        return KukuTvHomeFeed(
          tabs: defaultTabs,
          sections: orig.isNotEmpty
              ? [
                  CategorySection(
                    id: 'originals_featured',
                    title: 'KukuTV Originals',
                    type: 'KUKUTV_SECTION',
                    items: orig,
                    genreTopId: '/api/v2.2/search/?q=original',
                    detailPath: 'originals_featured',
                  ),
                ]
              : const [],
          gridShows: grid.isNotEmpty ? grid : orig,
          hasMore: grid.length >= 10,
          nextPageNum: 2,
        );
      case 'k-drama':
        final results = await Future.wait([
          _fetchPublicReelsQuery('k drama'),
          _fetchPublicReelsQuery('romance'),
        ]);
        final kList = results[0];
        final rom = results[1];
        return KukuTvHomeFeed(
          tabs: defaultTabs,
          sections: kList.isNotEmpty
              ? [
                  CategorySection(
                    id: 'kdrama_hottest',
                    title: 'Hottest K-Dramas',
                    type: 'KUKUTV_SECTION',
                    items: kList,
                    genreTopId: '/api/v2.2/search/?q=k+drama',
                    detailPath: 'kdrama_hottest',
                  ),
                ]
              : const [],
          gridShows: rom.isNotEmpty ? rom : kList,
          hasMore: rom.length >= 10,
          nextPageNum: 2,
        );
      case 'ranking':
        final top = await _fetchPublicReelsQuery('love');
        return KukuTvHomeFeed(
          tabs: defaultTabs,
          filters: rankingFilters,
          gridShows: top,
          hasMore: top.length >= 10,
          nextPageNum: 2,
        );
      default:
        final results = await Future.wait([
          _fetchPublicReelsQuery('love'),
          _fetchPublicReelsQuery('billionaire'),
          _fetchPublicReelsQuery('revenge'),
          _fetchPublicReelsQuery('drama'),
        ]);
        final love = results[0];
        final picks = results[1];
        final newly = results[2];
        final grid = results[3];

        final sections = <CategorySection>[
          if (picks.isNotEmpty)
            CategorySection(
              id: 'popular_top_picks',
              title: 'Top Picks For You',
              type: 'KUKUTV_SECTION',
              items: picks,
              genreTopId: '/api/v2.2/search/?q=billionaire',
              detailPath: 'top_picks',
            ),
          _buildDefaultLanguageSection(tabSlug),
          if (love.length > 4)
            CategorySection(
              id: 'popular_top_10',
              title: 'Top 10 in India',
              type: 'KUKUTV_SECTION',
              items: love.skip(2).take(12).toList(),
              genreTopId: '/api/v2.2/search/?q=love',
              detailPath: 'top_10_in_india',
            ),
          if (newly.isNotEmpty)
            CategorySection(
              id: 'popular_new_on_kuku',
              title: 'New on Kuku',
              type: 'KUKUTV_SECTION',
              items: newly,
              genreTopId: '/api/v2.2/search/?q=revenge',
              detailPath: 'new_on_kuku',
            ),
          _buildDefaultGenreSection(tabSlug),
        ];

        return KukuTvHomeFeed(
          tabs: defaultTabs,
          heroItems: love.take(10).toList(),
          sections: sections,
          gridShows: grid.isNotEmpty ? grid : love,
          hasMore: grid.length >= 10 || love.length >= 10,
          nextPageNum: 2,
        );
    }
  }

  static Future<KukuTvHomeFeed> fetchHomepageFeed({
    String tabSlug = 'popular',
    int page = 1,
    bool forceRefresh = false,
  }) async {
    final cleanTab = tabSlug.trim().isNotEmpty ? tabSlug.trim() : 'popular';
    final cacheKey = '${cleanTab}_$page';
    if (forceRefresh) {
      resetSessionForRefresh();
    } else if (page == 1) {
      final cached = _homeFeedCache[cacheKey];
      if (cached != null &&
          DateTime.now().difference(cached.cachedAt) < _homeCacheTtl &&
          (cached.feed.heroItems.isNotEmpty ||
              cached.feed.sections.isNotEmpty ||
              cached.feed.gridShows.isNotEmpty)) {
        return cached.feed;
      }
    }

    final v3Path =
        '/api/v3/home/all/?page=$page&selected_tab=${Uri.encodeQueryComponent(cleanTab)}';
    final v3Body = await _executeGet(
      v3Path,
      requireAuth: true,
      timeout: const Duration(seconds: 4),
    );
    KukuTvHomeFeed feed;
    if (v3Body != null) {
      final parsed = parseHomepageFeed(v3Body, cleanTab, page);
      if (parsed.heroItems.isNotEmpty ||
          parsed.sections.isNotEmpty ||
          parsed.gridShows.isNotEmpty) {
        feed = parsed;
      } else {
        feed = await _fetchPublicHomepageFeed(cleanTab, page);
      }
    } else {
      feed = await _fetchPublicHomepageFeed(cleanTab, page);
    }

    if (page == 1 &&
        (feed.heroItems.isNotEmpty ||
            feed.sections.isNotEmpty ||
            feed.gridShows.isNotEmpty)) {
      _homeFeedCache[cacheKey] = (feed: feed, cachedAt: DateTime.now());
    }
    return feed;
  }

  @visibleForTesting
  static (List<MovieItem>, bool) parseShowListPage(String body) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return (const [], false);
      final itemsArr = root['items'] is List ? root['items'] as List : const [];
      final out = <MovieItem>[];
      for (var i = 0; i < itemsArr.length; i++) {
        final itemObj = itemsArr[i];
        if (itemObj is! Map<String, dynamic>) continue;
        final innerArr = itemObj['items'];
        if (innerArr is List && innerArr.isNotEmpty) {
          for (var j = 0; j < innerArr.length; j++) {
            final sObj = innerArr[j];
            if (sObj is Map<String, dynamic>) {
              final m = parseShowEntry(sObj, fallbackIndex: i * 100 + j);
              if (m != null) out.add(m);
            }
          }
        } else {
          final m = parseShowEntry(itemObj, fallbackIndex: i);
          if (m != null) out.add(m);
        }
      }
      final distinct = _distinctMovies(out);
      final hasMore = root.containsKey('has_more')
          ? root['has_more'] == true
          : distinct.length >= 10;
      return (distinct, hasMore);
    } catch (_) {
      return (const [], false);
    }
  }

  static Future<(List<MovieItem>, bool)> fetchMoreShows(
    String uriOrPath, {
    int page = 1,
  }) async {
    final raw = uriOrPath.trim();
    if (raw.isEmpty) return (const <MovieItem>[], false);
    final withoutPage = raw
        .replaceAllMapped(
          RegExp(r'([?&])page=\d+&?'),
          (m) => m.group(1) == '?' ? '?' : '&',
        )
        .replaceAll(RegExp(r'[&?]+$'), '');
    final sep = withoutPage.contains('?') ? '&' : '?';
    final pagedUri = '$withoutPage${sep}page=$page';

    final body = await _executeGet(
      pagedUri,
      requireAuth: pagedUri.contains('/api/v3/'),
      timeout: const Duration(seconds: 6),
    );
    if (body != null) {
      final parsed = parseShowListPage(body);
      if (parsed.$1.isNotEmpty || !pagedUri.contains('/api/v3/')) {
        return parsed;
      }
    }

    final fallbackQuery = extractSearchQueryFromUri(raw);
    final encoded = Uri.encodeQueryComponent(fallbackQuery);
    final fallbackBody =
        await _executeGet('/api/v2.2/search/?q=$encoded&page=$page');
    if (fallbackBody == null) return (const <MovieItem>[], false);
    return parseShowListPage(fallbackBody);
  }

  @visibleForTesting
  static SubjectDetailResult? parseShowDetail(String body) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return null;
      final showObj = root['show'] is Map<String, dynamic>
          ? root['show'] as Map<String, dynamic>
          : root;
      final slug = (showObj['slug'] ?? '').toString().trim();
      final numericId =
          showObj['id'] != null && showObj['id'].toString() != 'null'
              ? showObj['id'].toString().trim()
              : '';
      final resolvedSlug = slug.isNotEmpty ? slug : numericId;
      if (resolvedSlug.isEmpty) return null;

      var title = (showObj['title'] ?? '').toString().trim();
      if (title.isEmpty) {
        final spaced = resolvedSlug.replaceAll('-', ' ');
        title = spaced[0].toUpperCase() + spaced.substring(1);
      }
      final description = (showObj['description'] ?? '').toString().trim();

      final otherImages = showObj['other_images'] is Map<String, dynamic>
          ? showObj['other_images'] as Map<String, dynamic>
          : null;
      final thumbData = showObj['thumbnail_data'] is Map<String, dynamic>
          ? showObj['thumbnail_data'] as Map<String, dynamic>
          : (otherImages?['thumbnail_data'] is Map<String, dynamic>
              ? otherImages!['thumbnail_data'] as Map<String, dynamic>
              : null);
      final rawPortraitUrl = _firstNonEmpty([
        thumbData?['dvd_portrait'],
        otherImages?['dvd_portrait'],
        otherImages?['reel_image'],
        otherImages?['vertical_thumbnail'],
        showObj['image'],
      ]);
      final portraitUrl =
          optimizeImageUrl(rawPortraitUrl, width: 540, quality: 75);
      final rawLandscapeUrl = _firstNonEmpty([
        thumbData?['key_art'],
        otherImages?['landscape_image'],
        showObj['image'],
        rawPortraitUrl,
      ]);
      final landscapeUrl =
          optimizeImageUrl(rawLandscapeUrl, width: 720, quality: 75);

      final nEps = _parseInt(showObj['n_episodes']);
      final nEpisodes =
          nEps > 0 ? nEps : _parseInt(showObj['total_episodes']);
      if (nEpisodes > 0) {
        _showTotalEpisodesCache[resolvedSlug] = nEpisodes;
        if (numericId.isNotEmpty) {
          _showTotalEpisodesCache[numericId] = nEpisodes;
        }
      }

      final previewHls = _firstNonEmpty([showObj['banner_preview_url']]);
      if (previewHls.toLowerCase().contains('.m3u8')) {
        _episodeStreamCache.putIfAbsent('${resolvedSlug}_1', () => previewHls);
        if (numericId.isNotEmpty) {
          _episodeStreamCache.putIfAbsent('${numericId}_1', () => previewHls);
        }
      }

      final metaData = showObj['meta_data'] is Map<String, dynamic>
          ? showObj['meta_data'] as Map<String, dynamic>
          : null;
      final genres = <String>[];
      if (metaData?['genres'] is List) {
        for (final g in metaData!['genres'] as List) {
          final s = g.toString().trim();
          if (s.isNotEmpty) genres.add(s);
        }
      }
      final rawLangLabel = (showObj['language_label'] ?? '').toString().trim();
      final rawLang = (showObj['language'] ?? '').toString().trim();
      final lang = rawLangLabel.isNotEmpty
          ? rawLangLabel
          : (rawLang.isNotEmpty
              ? rawLang[0].toUpperCase() + rawLang.substring(1)
              : '');
      final publishedOn = (showObj['published_on'] ?? '').toString().trim();

      return SubjectDetailResult(
        subjectId: numericId.isNotEmpty ? numericId : resolvedSlug,
        subjectType: 7,
        title: title,
        description: description,
        coverUrl: portraitUrl,
        backdropUrl: landscapeUrl,
        releaseDate:
            publishedOn.length >= 10 ? publishedOn.substring(0, 10) : publishedOn,
        genre: genres.isNotEmpty ? genres.take(3).join(' • ') : 'Short Drama',
        country: lang.isNotEmpty ? lang : 'KukuTV',
        corner: nEpisodes > 0 ? '$nEpisodes Eps' : '',
        isSeries: true,
        totalEpisodes: nEpisodes,
        seasons: [
          SeasonInfo(
            seasonNumber: 1,
            maxEp: nEpisodes > 0 ? nEpisodes : 1,
          ),
        ],
        detailPath: resolvedSlug,
        source: 'kukutv',
      );
    } catch (_) {
      return null;
    }
  }

  static Future<SubjectDetailResult?> fetchShowDetail(
    String showSlugOrId,
  ) async {
    final cleanId = cleanShowSlug(showSlugOrId);
    if (cleanId.isEmpty) return null;
    final encoded = Uri.encodeComponent(cleanId);
    final path =
        '/api/v1.2/channels/$encoded/details/?play_store_country_code=IN&is_store_visited=false&lang=english&is_coin_based_monetization=false';
    final body = await _executeGet(path);
    if (body == null) return null;
    return parseShowDetail(body);
  }

  @visibleForTesting
  static KukuTvEpisodesResult parseEpisodesResponse(
    String showSlug,
    String body,
  ) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return const KukuTvEpisodesResult();
      final showObj = root['show'] is Map<String, dynamic>
          ? root['show'] as Map<String, dynamic>
          : null;
      final rootEps = _parseInt(root['n_episodes']);
      final nEpisodes =
          rootEps > 0 ? rootEps : _parseInt(showObj?['n_episodes']);
      final nPages = _parseInt(root['n_pages'], fallback: 1).clamp(1, 5000);
      final epArr =
          root['episodes'] is List ? root['episodes'] as List : const [];
      final cleanSlug = cleanShowSlug(showSlug);
      final list = <DramaEpisodeItem>[];
      var maxIdx = 0;

      for (var i = 0; i < epArr.length; i++) {
        final epObj = epArr[i];
        if (epObj is! Map<String, dynamic>) continue;
        final epId =
            epObj['id'] != null && epObj['id'].toString() != 'null'
                ? epObj['id'].toString().trim()
                : '';
        final rawIndex = _parseInt(epObj['index'], fallback: i + 1);
        final index = rawIndex < 1 ? 1 : rawIndex;
        if (index > maxIdx) maxIdx = index;
        final rawTitle = (epObj['title'] ?? '').toString().trim();
        final title = rawTitle.isNotEmpty ? rawTitle : 'Episode $index';
        final durationSec = _parseInt(epObj['duration_s']);
        final thumbUrl = _firstNonEmpty([
          epObj['video_thumbnail'],
          epObj['image'],
          epObj['original_image'],
        ]);
        final contentObj = epObj['content'] is Map<String, dynamic>
            ? epObj['content'] as Map<String, dynamic>
            : null;
        final hlsUrl = _firstNonEmpty([
          contentObj?['hls_url'],
          contentObj?['video_hls_url'],
          contentObj?['url'],
        ]);
        final subtitleUrl = _firstNonEmpty([contentObj?['subtitle_url']]);

        if (hlsUrl.isNotEmpty) {
          _episodeStreamCache['${cleanSlug}_$index'] = hlsUrl;
        }

        list.add(
          DramaEpisodeItem(
            index: index,
            id: epId,
            title: title,
            url: hlsUrl,
            thumb: thumbUrl,
            durationSec: durationSec,
            subtitlesUrl: subtitleUrl,
          ),
        );
      }

      list.sort((a, b) => a.index.compareTo(b.index));
      final finalTotal = nEpisodes > maxIdx ? nEpisodes : maxIdx;
      if (finalTotal > 0) {
        _showTotalEpisodesCache[cleanSlug] = finalTotal;
      }
      return KukuTvEpisodesResult(
        totalEpisodes: finalTotal,
        totalPages: nPages,
        episodes: list,
      );
    } catch (_) {
      return const KukuTvEpisodesResult();
    }
  }

  static Future<KukuTvEpisodesResult> fetchEpisodesPage(
    String showSlugOrId, {
    int page = 1,
  }) {
    final slug = cleanShowSlug(showSlugOrId);
    if (slug.isEmpty) return Future.value(const KukuTvEpisodesResult());
    final cacheKey = '${slug}_p$page';
    final cached = _episodePageCache[cacheKey];
    if (cached != null && cached.episodes.isNotEmpty) {
      return Future.value(cached);
    }
    final existing = _inFlightEpisodePages[cacheKey];
    if (existing != null) return existing;

    final future = () async {
      try {
        final encodedSlug = Uri.encodeComponent(slug);
        final body = await _executeGet(
          '/api/v2.3/channels/$encodedSlug/episodes/?page=$page',
        );
        if (body == null) return const KukuTvEpisodesResult();
        final parsed = parseEpisodesResponse(slug, body);
        if (parsed.episodes.isNotEmpty) {
          _episodePageCache[cacheKey] = parsed;
        }
        return parsed;
      } finally {
        _inFlightEpisodePages.remove(cacheKey);
      }
    }();
    _inFlightEpisodePages[cacheKey] = future;
    return future;
  }

  static Future<void> prefetchEpisodePage(
    String showSlugOrId, {
    int episodeIndex = 1,
  }) async {
    final targetPage = (((episodeIndex - 1) < 0 ? 0 : (episodeIndex - 1)) ~/ 10) + 1;
    final pageRes = await fetchEpisodesPage(showSlugOrId, page: targetPage);
    final match = pageRes.episodes
        .where((e) => e.index == episodeIndex && e.url.isNotEmpty)
        .firstOrNull;
    if (match != null && match.url.toLowerCase().contains('.m3u8')) {
      await fetchHlsStreamQualities(match.url);
    }
  }

  static Future<KukuTvEpisodesResult> fetchEpisodes(
    String showSlugOrId, {
    int maxInitialPages = 3,
  }) async {
    final slug = cleanShowSlug(showSlugOrId);
    if (slug.isEmpty) return const KukuTvEpisodesResult();

    final firstPage = await fetchEpisodesPage(slug, page: 1);
    if (firstPage.episodes.isEmpty) return firstPage;

    final totalPagesToLoad =
        firstPage.totalPages.clamp(1, maxInitialPages);
    if (totalPagesToLoad <= 1) return firstPage;

    final extraPages = await Future.wait([
      for (var p = 2; p <= totalPagesToLoad; p++)
        fetchEpisodesPage(slug, page: p),
    ]);
    final byIdx = <int, DramaEpisodeItem>{};
    for (final ep in firstPage.episodes) {
      byIdx[ep.index] = ep;
    }
    for (final res in extraPages) {
      for (final ep in res.episodes) {
        byIdx[ep.index] = ep;
      }
    }
    final combined = byIdx.values.toList()
      ..sort((a, b) => a.index.compareTo(b.index));
    return firstPage.copyWith(episodes: combined);
  }

  static Future<String?> fetchEpisodeStream(
    String showSlugOrId,
    int episodeIndex, {
    bool forceRefresh = false,
  }) async {
    final slug = cleanShowSlug(showSlugOrId);
    if (slug.isEmpty) return null;
    final cacheKey = '${slug}_$episodeIndex';
    if (!forceRefresh) {
      final cached = _episodeStreamCache[cacheKey];
      if (cached != null && cached.isNotEmpty) return cached;
    }

    final estimatedPage =
        (((episodeIndex - 1) < 0 ? 0 : (episodeIndex - 1)) ~/ 10) + 1;
    final pageRes = await fetchEpisodesPage(slug, page: estimatedPage);
    final match = pageRes.episodes
        .where((e) => e.index == episodeIndex && e.url.isNotEmpty)
        .firstOrNull;
    if (match != null) {
      _episodeStreamCache[cacheKey] = match.url;
      return match.url;
    }

    if (estimatedPage > 1) {
      final prevRes = await fetchEpisodesPage(slug, page: estimatedPage - 1);
      final prevMatch = prevRes.episodes
          .where((e) => e.index == episodeIndex && e.url.isNotEmpty)
          .firstOrNull;
      if (prevMatch != null) {
        _episodeStreamCache[cacheKey] = prevMatch.url;
        return prevMatch.url;
      }
    }
    return null;
  }

  static Future<List<MovieStream>> fetchHlsStreamQualities(
    String masterUrl,
  ) async {
    final trimmed = masterUrl.trim();
    if (!trimmed.toLowerCase().contains('.m3u8')) return const [];
    final cached = _hlsQualitiesCache[trimmed];
    if (cached != null && cached.isNotEmpty) return cached;
    try {
      final resp = await _http
          .get(Uri.parse(trimmed), headers: const {'User-Agent': userAgent})
          .timeout(const Duration(seconds: 8));
      if (resp.statusCode < 200 || resp.statusCode >= 300) return const [];
      final body = resp.body;
      if (!body.contains('#EXT-X-STREAM-INF')) return const [];

      final masterUri = Uri.parse(trimmed);
      final streams = <MovieStream>[];
      var currentRes = '';
      var currentBw = 0;

      for (final rawLine in body.split('\n')) {
        final line = rawLine.trim();
        if (line.startsWith('#EXT-X-STREAM-INF:')) {
          final resMatch =
              RegExp(r'RESOLUTION=(\d+)[xX×](\d+)').firstMatch(line);
          if (resMatch != null) {
            final w = int.tryParse(resMatch.group(1) ?? '') ?? 0;
            final h = int.tryParse(resMatch.group(2) ?? '') ?? 0;
            currentRes = (w > 0 && h > 0) ? (w < h ? w : h).toString() : '';
          } else {
            currentRes = '';
          }
          final bwMatch = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
          currentBw = int.tryParse(bwMatch?.group(1) ?? '') ?? 0;
        } else if (line.isNotEmpty && !line.startsWith('#')) {
          if (currentRes.isNotEmpty) {
            var variantUri =
                (line.startsWith('http://') || line.startsWith('https://'))
                    ? Uri.parse(line)
                    : masterUri.resolve(line);
            if (masterUri.hasQuery && !variantUri.hasQuery) {
              variantUri = variantUri.replace(query: masterUri.query);
            }
            final fullUrl = variantUri.toString();
            streams.add(
              MovieStream(
                id: 'kukutv_hls_${currentRes}_${streams.length}',
                resolution: currentRes,
                format: 'HLS',
                url: fullUrl,
                downloadUrl: fullUrl,
                bandwidth: currentBw,
              ),
            );
          }
          currentRes = '';
          currentBw = 0;
        }
      }

      final sorted = MovieStream.normalizeTopQualities(streams);
      if (sorted.isNotEmpty) {
        _hlsQualitiesCache[trimmed] = sorted;
      }
      return sorted;
    } catch (_) {
      return const [];
    }
  }

  @visibleForTesting
  static KukuTvSearchResult parseSearchResponse(
    String body, {
    String requestedLanguageId = '',
  }) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return const KukuTvSearchResult();
      final langArr =
          root['languages'] is List ? root['languages'] as List : const [];
      final languages = <KukuTvSearchLanguage>[];
      var serverSelectedId = '';

      for (final raw in langArr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = raw['id'] != null && raw['id'].toString() != 'null'
            ? raw['id'].toString().trim()
            : '';
        final rawTitle = (raw['title'] ?? '').toString().trim();
        final slug = (raw['slug'] ?? '').toString().trim();
        final title = cleanSearchLanguageTitle(rawTitle, slug: slug);
        final isSelected = raw['is_selected'] == true;
        if (id.isNotEmpty && title.isNotEmpty) {
          if (isSelected && serverSelectedId.isEmpty) {
            serverSelectedId = id;
          }
          languages.add(
            KukuTvSearchLanguage(
              id: id,
              title: title,
              slug: slug,
              isSelected: isSelected,
            ),
          );
        }
      }

      final itemsArr = root['items'] is List ? root['items'] as List : const [];
      final list = <MovieItem>[];
      for (var i = 0; i < itemsArr.length; i++) {
        final obj = itemsArr[i];
        if (obj is Map<String, dynamic>) {
          final item = parseShowEntry(obj, fallbackIndex: i);
          if (item != null) list.add(item);
        }
      }
      final distinct = _distinctMovies(list);
      final hasMore = root.containsKey('has_more')
          ? root['has_more'] == true
          : distinct.length >= 20;
      final resolvedSelectedId = requestedLanguageId.isNotEmpty
          ? requestedLanguageId
          : serverSelectedId;

      return KukuTvSearchResult(
        items: distinct,
        languages: languages,
        selectedLanguageId: resolvedSelectedId,
        hasMore: hasMore,
      );
    } catch (_) {
      return const KukuTvSearchResult();
    }
  }

  static Future<KukuTvSearchResult> searchShowsWithLanguages(
    String query, {
    String languageId = '',
    int page = 1,
  }) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return const KukuTvSearchResult();
    final encoded = Uri.encodeQueryComponent(trimmed);
    // Always pass explicit language_ids (default Hindi=1) so KukuTV doesn't mix languages/duplicates.
    final effectiveLangId = languageId.trim().isNotEmpty ? languageId.trim() : '1';
    final langParam =
        '&language_ids=${Uri.encodeQueryComponent(effectiveLangId)}';
    final pageParam = page > 1 ? '&page=$page' : '';
    final v3Url =
        '/api/v3/search/?q=$encoded$langParam&is_kid_profile=false&click_analytics=true&lang=english&user_set=6&has_premium=false$pageParam';
    final v3Body = await _executeGet(v3Url, requireAuth: true);
    if (v3Body != null) {
      final parsed =
          parseSearchResponse(v3Body, requestedLanguageId: effectiveLangId);
      if (parsed.items.isNotEmpty || page > 1) {
        return parsed;
      }
    }
    final v22Body = await _executeGet(
      '/api/v2.2/search/?q=$encoded$langParam&page=$page',
    );
    if (v22Body == null) return const KukuTvSearchResult();
    final parsed =
        parseSearchResponse(v22Body, requestedLanguageId: effectiveLangId);
    if (parsed.languages.isEmpty) {
      return KukuTvSearchResult(
        items: parsed.items,
        languages: defaultSearchLanguages,
        selectedLanguageId: effectiveLangId,
        hasMore: parsed.hasMore,
      );
    }
    return parsed;
  }

  static Future<List<MovieItem>> searchShows(
    String query, {
    int page = 1,
  }) async {
    final res = await searchShowsWithLanguages(
      query,
      languageId: '1',
      page: page,
    );
    return res.items;
  }

  static Future<List<String>> fetchSearchSuggestions(String query) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return const [];
    final lower = trimmed.toLowerCase();
    final out = <String>[];

    for (final title in _cachedSuggestionTitles) {
      if (title.toLowerCase().contains(lower) && !out.contains(title)) {
        out.add(title);
        if (out.length >= 10) return out;
      }
    }

    final encoded = Uri.encodeQueryComponent(trimmed);
    final sugBody =
        await _executeGet('/api/v1/search/suggestions/?q=$encoded');
    if (sugBody != null) {
      try {
        final root = jsonDecode(sugBody);
        final sugArr =
            root is Map<String, dynamic> ? root['suggestions'] : null;
        if (sugArr is List) {
          for (final item in sugArr) {
            final t = item.toString().trim();
            if (t.isNotEmpty && !out.contains(t)) {
              out.add(t);
              if (out.length >= 10) return out;
            }
          }
        }
      } catch (_) {}
    }

    final remote = await searchShows(trimmed, page: 1);
    for (final item in remote) {
      final t = item.title.trim();
      if (t.isNotEmpty && !out.contains(t)) {
        out.add(t);
        if (out.length >= 10) break;
      }
    }
    return out;
  }
}
