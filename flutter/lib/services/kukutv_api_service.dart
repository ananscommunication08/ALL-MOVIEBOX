import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import '../models/movie_models.dart';

@immutable
class KukuTvTab {
  const KukuTvTab({
    required this.slug,
    required this.title,
    this.uri = '',
  });

  final String slug;
  final String title;
  final String uri;
}

@immutable
class KukuTvGenreFilter {
  const KukuTvGenreFilter({
    required this.slug,
    required this.title,
    this.uri = '',
    this.imageUrl = '',
    this.colorHex = 0xFFFF6B35,
  });

  final String slug;
  final String title;
  final String uri;
  final String imageUrl;
  final int colorHex;
}

@immutable
class KukuTvSearchLanguage {
  const KukuTvSearchLanguage({
    required this.id,
    required this.title,
    required this.slug,
    this.isSelected = false,
    this.colorHex = 0xFFFF6B35,
  });

  final String id;
  final String title;
  final String slug;
  final bool isSelected;
  final int colorHex;
}

@immutable
class KukuTvHomeFeed {
  const KukuTvHomeFeed({
    this.tabs = const [],
    this.filters = const [],
    this.heroItems = const [],
    this.sections = const [],
    this.gridShows = const [],
    this.hasMore = false,
  });

  final List<KukuTvTab> tabs;
  final List<KukuTvGenreFilter> filters;
  final List<MovieItem> heroItems;
  final List<CategorySection> sections;
  final List<MovieItem> gridShows;
  final bool hasMore;
}

@immutable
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

@immutable
class KukuTvEpisodesResult {
  const KukuTvEpisodesResult({
    this.episodes = const [],
    this.totalEpisodes = 0,
    this.hasMore = false,
    this.page = 1,
    this.totalPages = 1,
  });

  final List<DramaEpisodeItem> episodes;
  final int totalEpisodes;
  final bool hasMore;
  final int page;
  final int totalPages;
}

class _CachedHomeEntry {
  _CachedHomeEntry(this.feed, this.timestampMs);
  final KukuTvHomeFeed feed;
  final int timestampMs;
}

class KukuTvApiService {
  KukuTvApiService._();

  static const String baseUrl = 'https://kukurlx.ixadrama.in';
  static const String userAgent = 'kukufm-android-reels/6.0.6';
  static const String packageName = 'com.vlv.aravali.reels';
  static const String rlxTag = 'RLX_SK';

  static const List<String> _authTokens = [
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjkwOTk3NTkyODM3MjU2NTIwMDAsImV4cCI6MTgwNDIzNzIyNywiaWF0IjoxNzk2NDYwOTI3fQ.qzJxuNkASVwl1iBesAP33XGgsrPc5HWrRc-Xbj_SLFI',
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs',
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjY2MjE1MzIxNTUwMDcwOTI5ODQsImV4cCI6MTc5ODc4MTQzMCwiaWF0IjoxNzkxMDA1MTMwfQ.6BQxSttGKMYAS06mbEnDP-YuiShZN8rMqPogwbQFebY',
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEzNzc5NDUxNDIxODgwNDAwNDgsImF0cCI6MywiZXh0IjoiMTc4OTkwNTk2NyIsImV4cCI6MTc5NzY4MTk2NywiaWF0IjoxNzg5OTA1NjY3fQ.nu-oeO3EcNKS1WUqxDeH2MKM7-v9-l1EPTvSmlQNiio',
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjc5MTY5NjY1MDE2OTIyMDQ4NDgsImF0cCI6MywiZXh0IjoiMTc4OTAxNDE4OSIsImV4cCI6MTc5Njc5MDE4OSwiaWF0IjoxNzg5MDEzODg5fQ.9-OmrTY-your3sdzcSvH-YjFc-WgmhJL7YmtiaDY42k',
    'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjY2MjE1MzIxNTUwMDcwOTI5ODQsImV4cCI6MTc5MjA4NTQyNywiaWF0IjoxNzg0MzA5MTI3fQ.tnk6Dd4Zf0AGywV95jtSEblaRusY7Hm2XY9btBpmGBg',
  ];

  static int _activeTokenIndex = 0;

  static const List<KukuTvTab> defaultTabs = [
    KukuTvTab(slug: 'popular', title: 'Popular'),
    KukuTvTab(slug: 'love', title: 'Romance'),
    KukuTvTab(slug: 'billionaire', title: 'Billionaire'),
    KukuTvTab(slug: 'revenge', title: 'Revenge'),
    KukuTvTab(slug: 'k-drama', title: 'K-Drama'),
    KukuTvTab(slug: 'thriller', title: 'Thriller'),
  ];

  static const List<int> languagePalette = [
    0xFFFF6B35, // Hindi - vibrant orange
    0xFF3B82F6, // English - royal blue
    0xFFE11D48, // Tamil - crimson rose
    0xFF0EA5E9, // Telugu - sky blue
    0xFF10B981, // Bengali - emerald
    0xFF8B5CF6, // Marathi - violet
    0xFFF59E0B, // Malayalam - amber
    0xFFEC4899, // Kannada - pink
    0xFF14B8A6, // Gujarati - teal
    0xFF6366F1, // Punjabi - indigo
  ];

  static int languageColorFor(String keyOrSlug, [int index = 0]) {
    final lower = keyOrSlug.trim().toLowerCase();
    if (lower.contains('hindi') || lower == '1') return 0xFFFF6B35;
    if (lower.contains('english') || lower == '2') return 0xFF3B82F6;
    if (lower.contains('tamil') || lower == '8') return 0xFFE11D48;
    if (lower.contains('telugu') || lower == '3') return 0xFF0EA5E9;
    if (lower.contains('bengali') || lower.contains('bangla') || lower == '5') {
      return 0xFF10B981;
    }
    if (lower.contains('marathi') || lower == '4') return 0xFF8B5CF6;
    if (lower.contains('malayalam') || lower == '7') return 0xFFF59E0B;
    if (lower.contains('kannada') || lower == '6') return 0xFFEC4899;
    if (lower.contains('gujarati') || lower == '9') return 0xFF14B8A6;
    if (lower.contains('punjabi') || lower == '10') return 0xFF6366F1;
    return languagePalette[index.abs() % languagePalette.length];
  }

  static const List<KukuTvSearchLanguage> defaultSearchLanguages = [
    KukuTvSearchLanguage(
      id: '1',
      title: 'Hindi',
      slug: 'hindi',
      isSelected: true,
      colorHex: 0xFFFF6B35,
    ),
    KukuTvSearchLanguage(
      id: '2',
      title: 'English',
      slug: 'english',
      colorHex: 0xFF3B82F6,
    ),
    KukuTvSearchLanguage(
      id: '8',
      title: 'Tamil',
      slug: 'tamil',
      colorHex: 0xFFE11D48,
    ),
    KukuTvSearchLanguage(
      id: '3',
      title: 'Telugu',
      slug: 'telugu',
      colorHex: 0xFF0EA5E9,
    ),
    KukuTvSearchLanguage(
      id: '5',
      title: 'Bengali',
      slug: 'bengali',
      colorHex: 0xFF10B981,
    ),
    KukuTvSearchLanguage(
      id: '4',
      title: 'Marathi',
      slug: 'marathi',
      colorHex: 0xFF8B5CF6,
    ),
    KukuTvSearchLanguage(
      id: '7',
      title: 'Malayalam',
      slug: 'malayalam',
      colorHex: 0xFFF59E0B,
    ),
    KukuTvSearchLanguage(
      id: '6',
      title: 'Kannada',
      slug: 'kannada',
      colorHex: 0xFFEC4899,
    ),
  ];

  static const List<KukuTvGenreFilter> defaultGenreCards = [
    KukuTvGenreFilter(
      slug: 'love',
      title: 'Romance',
      uri: 'kukutv_query:love',
      colorHex: 0xFFE11D48,
    ),
    KukuTvGenreFilter(
      slug: 'billionaire',
      title: 'Billionaire',
      uri: 'kukutv_query:billionaire',
      colorHex: 0xFFF59E0B,
    ),
    KukuTvGenreFilter(
      slug: 'revenge',
      title: 'Revenge',
      uri: 'kukutv_query:revenge',
      colorHex: 0xFF7C3AED,
    ),
    KukuTvGenreFilter(
      slug: 'k-drama',
      title: 'K-Drama',
      uri: 'kukutv_query:k drama',
      colorHex: 0xFFEC4899,
    ),
    KukuTvGenreFilter(
      slug: 'thriller',
      title: 'Thriller',
      uri: 'kukutv_query:thriller',
      colorHex: 0xFF0EA5E9,
    ),
    KukuTvGenreFilter(
      slug: 'original',
      title: 'Originals',
      uri: 'kukutv_query:original',
      colorHex: 0xFF10B981,
    ),
  ];

  static final HttpClient _client = HttpClient()
    ..connectionTimeout = const Duration(seconds: 12)
    ..idleTimeout = const Duration(seconds: 25)
    ..maxConnectionsPerHost = 6
    ..autoUncompress = true;

  static const int _homeCacheTtlMs = 4 * 60 * 1000;
  static final Map<String, _CachedHomeEntry> _homeCache = {};
  static final Map<String, KukuTvEpisodesResult> _episodePageCache = {};
  static final Map<String, Future<KukuTvEpisodesResult>> _inflightEpPage = {};
  static final Map<String, List<MovieStream>> _hlsQualityCache = {};

  static Map<String, String> defaultStreamHeaders() => {
        'User-Agent': userAgent,
        'package-name': packageName,
        'x-rlx-tag': rlxTag,
        'Authorization': _authTokens[_activeTokenIndex % _authTokens.length],
        'Accept': '*/*',
      };

  static Map<String, String> _apiHeaders({int? tokenIndex}) {
    final idx = (tokenIndex ?? _activeTokenIndex) % _authTokens.length;
    return {
      'User-Agent': userAgent,
      'Accept': 'application/json',
      'package-name': packageName,
      'x-rlx-tag': rlxTag,
      'Authorization': _authTokens[idx],
    };
  }

  static Map<String, String>? imageHeadersForUrl(String url) {
    final lower = url.trim().toLowerCase();
    if (lower.contains('kukufm') ||
        lower.contains('kukurlx') ||
        lower.contains('ixadrama')) {
      return const {
        'User-Agent': userAgent,
        'Referer': 'https://kukufm.com/',
      };
    }
    return null;
  }

  static String fallbackRawImageUrl(String url) {
    final clean = url.trim();
    if (clean.isEmpty) return '';
    // Strip images.cdn.kukufm.com/.../https://... wrapper back to raw S3 URL
    final markerIdx = clean.indexOf('https://kukufm.s3');
    if (markerIdx > 0) {
      return clean.substring(markerIdx);
    }
    final markerHttp = clean.indexOf('http://kukufm.s3');
    if (markerHttp > 0) {
      return clean.substring(markerHttp);
    }
    final markerAny = clean.lastIndexOf('/https://');
    if (clean.contains('images.cdn.kukufm.com') && markerAny > 0) {
      return clean.substring(markerAny + 1);
    }
    return '';
  }

  static String _normalizeImageUrl(String raw) {
    var s = raw.trim();
    if (s.isEmpty || s.toLowerCase() == 'null') return '';
    if (s.startsWith('//')) s = 'https:$s';
    if (!s.startsWith('http')) {
      if (s.startsWith('/')) {
        s = 'https://kukufm.s3.amazonaws.com$s';
      } else {
        s = 'https://images.cdn.kukufm.com/$s';
      }
    }
    // Prefer direct S3 or webp over AVIF which older Android decoders sometimes fail on
    if (s.contains('f:avif')) {
      final rawFallback = fallbackRawImageUrl(s);
      if (rawFallback.isNotEmpty) return rawFallback;
      s = s.replaceAll('f:avif', 'f:webp');
    }
    return s;
  }

  static Future<String?> _httpGet(
    String pathOrUrl, {
    bool isAbsolute = false,
    bool retryOn429 = true,
  }) async {
    final urlStr = isAbsolute
        ? pathOrUrl
        : (pathOrUrl.startsWith('http') ? pathOrUrl : '$baseUrl$pathOrUrl');
    final uri = Uri.tryParse(urlStr);
    if (uri == null) return null;

    for (var attempt = 0; attempt < 2; attempt++) {
      try {
        final req = await _client.getUrl(uri).timeout(
              const Duration(seconds: 12),
            );
        _apiHeaders(tokenIndex: _activeTokenIndex + attempt).forEach(
          (k, v) => req.headers.set(k, v),
        );
        final res = await req.close().timeout(const Duration(seconds: 14));
        if (res.statusCode == 200) {
          final body = await res.transform(utf8.decoder).join();
          if (attempt > 0) {
            _activeTokenIndex = (_activeTokenIndex + attempt) % _authTokens.length;
          }
          return body;
        }
        await res.drain<void>();
        if (res.statusCode == 429 && retryOn429 && attempt == 0) {
          await Future<void>.delayed(const Duration(milliseconds: 900));
          continue;
        }
        if (res.statusCode == 401 || res.statusCode == 403) {
          // Try next token once
          continue;
        }
        return null;
      } catch (e) {
        if (kDebugMode) {
          debugPrint('KukuTvApiService GET error ($urlStr): $e');
        }
        if (attempt == 0) continue;
        return null;
      }
    }
    return null;
  }

  static String _extractSlugFromUri(String rawUri) {
    final clean = rawUri.trim();
    if (clean.isEmpty) return '';
    final m = RegExp(r'kukufm/show/([^/?#]+)').firstMatch(clean);
    if (m != null) return m.group(1) ?? '';
    final m2 = RegExp(r'/show/([^/?#]+)').firstMatch(clean);
    if (m2 != null) return m2.group(1) ?? '';
    final m3 = RegExp(r'/channels/([^/?#]+)').firstMatch(clean);
    if (m3 != null) return m3.group(1) ?? '';
    return '';
  }

  static String _cleanLanguageTitle(String raw) {
    final cleaned = raw.trim();
    if (cleaned.isEmpty) return 'Hindi';
    final parts = cleaned.split(RegExp(r'\s*[•·|]\s*'));
    final first = parts.first.trim();
    return first.isNotEmpty ? first : cleaned;
  }

  static MovieItem? _parseShowEntry(Map<String, dynamic> rawMap) {
    final showObj = rawMap['show'] is Map<String, dynamic>
        ? rawMap['show'] as Map<String, dynamic>
        : (rawMap['channel'] is Map<String, dynamic>
            ? rawMap['channel'] as Map<String, dynamic>
            : rawMap);
    final meta = rawMap['metadata'] is Map<String, dynamic>
        ? rawMap['metadata'] as Map<String, dynamic>
        : const <String, dynamic>{};

    final viewType = (rawMap['view_type'] ?? '').toString().toLowerCase();
    if (viewType == 'feedback' || viewType == 'banner_ad') return null;

    final rawUri = (showObj['uri'] ?? rawMap['uri'] ?? '').toString();
    var slug = (showObj['slug'] ?? rawMap['slug'] ?? '').toString().trim();
    if (slug.isEmpty) slug = _extractSlugFromUri(rawUri);
    final numericId = (showObj['id'] ?? rawMap['id'] ?? '').toString().trim();
    final resolvedId = slug.isNotEmpty ? slug : numericId;
    if (resolvedId.isEmpty) return null;

    final title = (showObj['title'] ?? rawMap['title'] ?? '').toString().trim();
    if (title.isEmpty) return null;

    final thumbData = showObj['thumbnail_data'] is Map<String, dynamic>
        ? showObj['thumbnail_data'] as Map<String, dynamic>
        : const <String, dynamic>{};
    final imageSizes = showObj['image_sizes'] is Map<String, dynamic>
        ? showObj['image_sizes'] as Map<String, dynamic>
        : const <String, dynamic>{};

    final portraitCandidate = _normalizeImageUrl(
      (thumbData['dvd_portrait'] ??
              showObj['original_image'] ??
              showObj['image'] ??
              imageSizes['300'] ??
              imageSizes['200'] ??
              rawMap['image'] ??
              '')
          .toString(),
    );
    final backdropCandidate = _normalizeImageUrl(
      (thumbData['key_art'] ??
              showObj['original_image'] ??
              showObj['image'] ??
              portraitCandidate)
          .toString(),
    );
    final rawFallback = fallbackRawImageUrl(
      (showObj['image'] ?? showObj['original_image'] ?? '').toString(),
    );
    final cover = portraitCandidate.isNotEmpty ? portraitCandidate : rawFallback;
    if (cover.isEmpty) return null;

    final totalEps = _asInt(showObj['n_episodes'] ?? rawMap['n_episodes']);
    final ratingVal = showObj['overall_rating'] ?? showObj['rating'] ?? rawMap['rating'];
    final rating = ratingVal != null && ratingVal.toString() != 'null'
        ? ratingVal.toString()
        : '';
    final genre = _asStringField(showObj['genre'] ?? rawMap['genre']);
    final lang = _asStringField(
      showObj['language_label'] ?? showObj['language'] ?? rawMap['language'],
    );
    final bottomText = (meta['bottom_label_text'] ?? '').toString().trim();
    final corner = bottomText.isNotEmpty
        ? bottomText
        : (totalEps > 0 ? '$totalEps Eps' : '');
    final titleImage = _normalizeImageUrl(
      (thumbData['title_image'] ?? '').toString(),
    );

    return MovieItem(
      id: resolvedId,
      title: title,
      description: (showObj['description'] ?? rawMap['description'] ?? '')
          .toString()
          .trim(),
      coverUrl: cover,
      backdropUrl: backdropCandidate.isNotEmpty ? backdropCandidate : cover,
      rating: rating,
      genre: genre,
      corner: corner,
      detailPath: slug.isNotEmpty ? slug : resolvedId,
      source: 'kukutv',
      totalEpisodes: totalEps,
      isSeries: true,
      isShort: true,
      isKukuTvServer: true,
      subjectType: 7,
      language: lang,
      titleImageUrl: titleImage,
      customHeaders: imageHeadersForUrl(cover) ?? const {},
    );
  }

  static String _asStringField(dynamic v) {
    if (v == null) return '';
    if (v is String) return v.trim();
    if (v is Map) {
      return (v['title'] ?? v['name'] ?? v['slug'] ?? '').toString().trim();
    }
    return '';
  }

  static int _asInt(dynamic v) {
    if (v is int) return v;
    if (v is num) return v.toInt();
    if (v is String) return int.tryParse(v.trim()) ?? 0;
    return 0;
  }

  static Future<KukuTvHomeFeed> fetchHomepageFeed({
    String tabSlug = 'popular',
    int page = 1,
    bool forceRefresh = false,
  }) async {
    final cleanTab = tabSlug.trim().isEmpty ? 'popular' : tabSlug.trim();
    final cacheKey = '$cleanTab#$page';
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    if (!forceRefresh) {
      final cached = _homeCache[cacheKey];
      if (cached != null && (nowMs - cached.timestampMs) < _homeCacheTtlMs) {
        return cached.feed;
      }
    }

    // Primary attempt: v3 home endpoint (if server accepts user token)
    if (cleanTab == 'popular') {
      final v3Body = await _httpGet(
        '/api/v3/home/all/?page=$page',
        retryOn429: false,
      );
      if (v3Body != null && v3Body.isNotEmpty) {
        final parsed = _parseV3HomeResponse(v3Body, page);
        if (parsed.heroItems.isNotEmpty ||
            parsed.sections.isNotEmpty ||
            parsed.gridShows.isNotEmpty) {
          _homeCache[cacheKey] = _CachedHomeEntry(parsed, nowMs);
          return parsed;
        }
      }
    }

    // Reliable fallback built from live KukuTV public search endpoints
    final fallbackFeed = await _fetchPublicHomepageFeed(
      tabSlug: cleanTab,
      page: page,
    );
    if (fallbackFeed.heroItems.isNotEmpty ||
        fallbackFeed.sections.isNotEmpty ||
        fallbackFeed.gridShows.isNotEmpty) {
      _homeCache[cacheKey] = _CachedHomeEntry(fallbackFeed, nowMs);
    }
    return fallbackFeed;
  }

  static KukuTvHomeFeed _parseV3HomeResponse(String body, int page) {
    try {
      final json = jsonDecode(body);
      if (json is! Map<String, dynamic>) return const KukuTvHomeFeed();
      final itemsRaw = json['items'];
      final hero = <MovieItem>[];
      final sections = <CategorySection>[];
      final grid = <MovieItem>[];
      if (itemsRaw is List) {
        for (var i = 0; i < itemsRaw.length; i++) {
          final entry = itemsRaw[i];
          if (entry is! Map<String, dynamic>) continue;
          final nested = entry['items'] ?? entry['shows'];
          if (nested is List && nested.isNotEmpty) {
            final secTitle =
                (entry['title'] ?? entry['label'] ?? 'Dramas').toString().trim();
            final secShows = <MovieItem>[];
            for (final s in nested) {
              if (s is Map<String, dynamic>) {
                final m = _parseShowEntry(s);
                if (m != null) secShows.add(m);
              }
            }
            if (secShows.isNotEmpty) {
              sections.add(
                CategorySection(
                  id: 'kukutv_sec_${page}_$i',
                  title: secTitle,
                  type: 'KUKUTV_SECTION',
                  items: secShows,
                  genreTopId: (entry['uri'] ?? entry['more_uri'] ?? '').toString(),
                ),
              );
              if (hero.isEmpty) hero.addAll(secShows.take(6));
            }
          } else {
            final m = _parseShowEntry(entry);
            if (m != null) grid.add(m);
          }
        }
      }
      final hasMore = json['has_more'] == true || grid.length >= 10 || sections.isNotEmpty;
      return KukuTvHomeFeed(
        tabs: defaultTabs,
        filters: defaultGenreCards,
        heroItems: hero.isNotEmpty ? hero : grid.take(6).toList(),
        sections: [
          if (page == 1) _buildGenreCardsSection(),
          ...sections,
        ],
        gridShows: grid,
        hasMore: hasMore,
      );
    } catch (_) {
      return const KukuTvHomeFeed();
    }
  }

  static CategorySection _buildGenreCardsSection() {
    final cards = defaultGenreCards
        .map(
          (g) => MovieItem(
            id: 'kukutv_cat_${g.slug}',
            title: g.title,
            genre: g.title,
            description: g.title,
            detailPath: g.uri,
            source: 'kukutv_category',
            isKukuTvServer: true,
            isShort: true,
            subjectType: 7,
            coverWidth: g.colorHex,
          ),
        )
        .toList();
    return CategorySection(
      id: 'kukutv_genre_cards',
      title: 'Browse Genres',
      type: 'KUKUTV_GENRE_CARDS',
      items: cards,
    );
  }

  static Future<List<MovieItem>> _fetchPublicQuery(
    String query, {
    int page = 1,
    String languageId = '1',
  }) async {
    final qEnc = Uri.encodeQueryComponent(query);
    final langPart =
        languageId.trim().isNotEmpty ? '&language_id=${languageId.trim()}' : '';
    final v3Body = await _httpGet(
      '/api/v3/search/?q=$qEnc&page=$page$langPart',
    );
    if (v3Body != null && v3Body.isNotEmpty) {
      final res = _parseSearchJson(v3Body);
      if (res.items.isNotEmpty) return res.items;
    }
    final v2Body = await _httpGet('/api/v2.2/search/?q=$qEnc&page=$page');
    if (v2Body != null && v2Body.isNotEmpty) {
      return _parseSearchJson(v2Body).items;
    }
    return const [];
  }

  static Future<KukuTvHomeFeed> _fetchPublicHomepageFeed({
    required String tabSlug,
    required int page,
  }) async {
    final queryForTab = switch (tabSlug.toLowerCase()) {
      'love' => 'love',
      'billionaire' => 'billionaire',
      'revenge' => 'revenge',
      'k-drama' => 'k drama',
      'thriller' => 'thriller',
      _ => 'love',
    };

    if (page > 1) {
      final more = await _fetchPublicQuery(queryForTab, page: page);
      return KukuTvHomeFeed(
        tabs: defaultTabs,
        filters: defaultGenreCards,
        gridShows: more,
        hasMore: more.length >= 12,
      );
    }

    if (tabSlug != 'popular') {
      final shows = await _fetchPublicQuery(queryForTab, page: 1);
      final seen = <String>{};
      final unique = shows.where((m) => seen.add(m.id)).toList();
      final hero = unique.take(6).toList();
      final rest = unique.length > 6 ? unique.sublist(6) : unique;
      final label = defaultTabs
          .firstWhere(
            (t) => t.slug == tabSlug,
            orElse: () => KukuTvTab(slug: tabSlug, title: tabSlug),
          )
          .title;
      return KukuTvHomeFeed(
        tabs: defaultTabs,
        filters: defaultGenreCards,
        heroItems: hero,
        sections: [
          if (unique.isNotEmpty)
            CategorySection(
              id: 'kukutv_tab_$tabSlug',
              title: 'Top $label Dramas',
              type: 'KUKUTV_SECTION',
              items: unique.take(16).toList(),
              genreTopId: 'kukutv_query:$queryForTab',
            ),
        ],
        gridShows: rest,
        hasMore: shows.length >= 12,
      );
    }

    // Popular home: run in gentle batches of 2 to avoid bursting the proxy
    final pair1 = await Future.wait([
      _fetchPublicQuery('love', page: 1),
      _fetchPublicQuery('billionaire', page: 1),
    ]);
    final pair2 = await Future.wait([
      _fetchPublicQuery('revenge', page: 1),
      _fetchPublicQuery('k drama', page: 1),
    ]);

    final loveList = pair1[0];
    final billList = pair1[1];
    final revList = pair2[0];
    final kdList = pair2[1];

    final sections = <CategorySection>[];
    if (loveList.isNotEmpty) {
      sections.add(
        CategorySection(
          id: 'kukutv_sec_love',
          title: 'Trending Romance',
          type: 'KUKUTV_SECTION',
          items: loveList.take(18).toList(),
          genreTopId: 'kukutv_query:love',
        ),
      );
    }
    sections.add(_buildGenreCardsSection());
    if (billList.isNotEmpty) {
      sections.add(
        CategorySection(
          id: 'kukutv_sec_billionaire',
          title: 'Billionaire & CEO Hits',
          type: 'KUKUTV_SECTION',
          items: billList.take(18).toList(),
          genreTopId: 'kukutv_query:billionaire',
        ),
      );
    }
    if (revList.isNotEmpty) {
      sections.add(
        CategorySection(
          id: 'kukutv_sec_revenge',
          title: 'Revenge & Suspense',
          type: 'KUKUTV_SECTION',
          items: revList.take(18).toList(),
          genreTopId: 'kukutv_query:revenge',
        ),
      );
    }
    if (kdList.isNotEmpty) {
      sections.add(
        CategorySection(
          id: 'kukutv_sec_kdrama',
          title: 'Popular K-Dramas',
          type: 'KUKUTV_SECTION',
          items: kdList.take(18).toList(),
          genreTopId: 'kukutv_query:k drama',
        ),
      );
    }

    final seen = <String>{};
    final pool = <MovieItem>[
      ...loveList,
      ...billList,
      ...revList,
      ...kdList,
    ].where((m) => seen.add(m.id)).toList();

    return KukuTvHomeFeed(
      tabs: defaultTabs,
      filters: defaultGenreCards,
      heroItems: pool.take(7).toList(),
      sections: sections,
      gridShows: pool.length > 7 ? pool.sublist(7) : pool,
      hasMore: loveList.length >= 12 || billList.length >= 12,
    );
  }

  static Future<(List<MovieItem>, bool)> fetchMoreShows(
    String rawUri, {
    int page = 1,
  }) async {
    final uri = rawUri.trim();
    if (uri.isEmpty) return (const <MovieItem>[], false);
    if (uri.startsWith('kukutv_query:')) {
      final q = uri.substring('kukutv_query:'.length).trim();
      final items = await _fetchPublicQuery(q, page: page);
      return (items, items.length >= 12);
    }
    final sep = uri.contains('?') ? '&' : '?';
    final path = '$uri${sep}page=$page';
    final body = await _httpGet(path, isAbsolute: path.startsWith('http'));
    if (body == null || body.isEmpty) {
      final fallbackQ = uri.split('=').last.replaceAll('_', ' ').trim();
      if (fallbackQ.isNotEmpty) {
        final items = await _fetchPublicQuery(fallbackQ, page: page);
        return (items, items.length >= 12);
      }
      return (const <MovieItem>[], false);
    }
    final parsed = _parseSearchJson(body);
    return (parsed.items, parsed.hasMore);
  }

  static Future<KukuTvSearchResult> searchShowsWithLanguages(
    String query, {
    String languageId = '1',
    int page = 1,
  }) async {
    final q = query.trim();
    if (q.isEmpty) return const KukuTvSearchResult();
    final qEnc = Uri.encodeQueryComponent(q);
    final langEnc = Uri.encodeQueryComponent(languageId.trim().isEmpty ? '1' : languageId.trim());
    final body = await _httpGet('/api/v3/search/?q=$qEnc&language_id=$langEnc&page=$page');
    if (body != null && body.isNotEmpty) {
      final parsed = _parseSearchJson(body);
      if (parsed.items.isNotEmpty || parsed.languages.isNotEmpty) {
        return parsed;
      }
    }
    final v2Body = await _httpGet('/api/v2.2/search/?q=$qEnc&page=$page');
    if (v2Body != null && v2Body.isNotEmpty) {
      final parsed = _parseSearchJson(v2Body);
      return KukuTvSearchResult(
        items: parsed.items,
        languages: parsed.languages.isNotEmpty
            ? parsed.languages
            : defaultSearchLanguages,
        selectedLanguageId: languageId.isNotEmpty ? languageId : '1',
        hasMore: parsed.hasMore,
      );
    }
    return const KukuTvSearchResult(languages: defaultSearchLanguages);
  }

  static KukuTvSearchResult _parseSearchJson(String body) {
    try {
      final json = jsonDecode(body);
      if (json is! Map<String, dynamic>) return const KukuTvSearchResult();
      final langs = <KukuTvSearchLanguage>[];
      var selectedLang = '';
      final langsRaw = json['languages'];
      if (langsRaw is List) {
        for (var i = 0; i < langsRaw.length; i++) {
          final l = langsRaw[i];
          if (l is! Map<String, dynamic>) continue;
          final id = (l['id'] ?? '').toString().trim();
          if (id.isEmpty) continue;
          final title = _cleanLanguageTitle((l['title'] ?? '').toString());
          final slug = (l['slug'] ?? title.toLowerCase()).toString().trim();
          final sel = l['is_selected'] == true;
          if (sel) selectedLang = id;
          langs.add(
            KukuTvSearchLanguage(
              id: id,
              title: title,
              slug: slug,
              isSelected: sel,
              colorHex: languageColorFor(slug.isNotEmpty ? slug : id, i),
            ),
          );
        }
      }
      final items = <MovieItem>[];
      final rawItems = json['items'] ?? json['shows'] ?? json['results'];
      if (rawItems is List) {
        for (final it in rawItems) {
          if (it is Map<String, dynamic>) {
            final parsed = _parseShowEntry(it);
            if (parsed != null) items.add(parsed);
          }
        }
      }
      final hasMore = json['has_more'] == true || items.length >= 15;
      return KukuTvSearchResult(
        items: items,
        languages: langs.isNotEmpty ? langs : defaultSearchLanguages,
        selectedLanguageId: selectedLang,
        hasMore: hasMore,
      );
    } catch (_) {
      return const KukuTvSearchResult();
    }
  }

  static Future<List<String>> fetchSearchSuggestions(String query) async {
    final q = query.trim();
    if (q.isEmpty) return const [];
    final qEnc = Uri.encodeQueryComponent(q);
    final body = await _httpGet('/api/v1/search/suggestions/?q=$qEnc');
    if (body == null || body.isEmpty) return const [];
    try {
      final json = jsonDecode(body);
      if (json is Map<String, dynamic> && json['suggestions'] is List) {
        return (json['suggestions'] as List)
            .map((e) => e.toString().trim())
            .where((e) => e.isNotEmpty)
            .toList();
      }
    } catch (_) {}
    return const [];
  }

  static Future<SubjectDetailResult?> fetchShowDetail(String slugOrId) async {
    final slug = slugOrId.trim();
    if (slug.isEmpty) return null;
    final body = await _httpGet('/api/v1.2/channels/$slug/');
    if (body == null || body.isEmpty) return null;
    try {
      final json = jsonDecode(body);
      if (json is! Map<String, dynamic>) return null;
      final ch = json['channel'] is Map<String, dynamic>
          ? json['channel'] as Map<String, dynamic>
          : json;
      final thumbData = ch['thumbnail_data'] is Map<String, dynamic>
          ? ch['thumbnail_data'] as Map<String, dynamic>
          : const <String, dynamic>{};
      final cover = _normalizeImageUrl(
        (thumbData['dvd_portrait'] ?? ch['original_image'] ?? ch['image'] ?? '')
            .toString(),
      );
      final backdrop = _normalizeImageUrl(
        (thumbData['key_art'] ?? ch['original_image'] ?? ch['image'] ?? cover)
            .toString(),
      );
      final ratingRaw = ch['overall_rating'] ?? ch['rating'];
      final rating =
          ratingRaw != null && ratingRaw.toString() != 'null' ? ratingRaw.toString() : '';
      return SubjectDetailResult(
        subjectId: (ch['slug'] ?? ch['id'] ?? slug).toString(),
        subjectType: 7,
        title: (ch['title'] ?? '').toString().trim(),
        description: (ch['description'] ?? '').toString().trim(),
        coverUrl: cover,
        backdropUrl: backdrop.isNotEmpty ? backdrop : cover,
        genre: _asStringField(ch['genre']),
        rating: rating,
        isSeries: true,
        totalEpisodes: _asInt(ch['n_episodes']),
        detailPath: (ch['slug'] ?? slug).toString(),
        source: 'kukutv',
      );
    } catch (_) {
      return null;
    }
  }

  static void prefetchEpisodePage(String slug, int episodeNumber) {
    final page = ((episodeNumber - 1) ~/ 10) + 1;
    unawaited(fetchEpisodesPage(slug, page: page > 0 ? page : 1));
  }

  static Future<KukuTvEpisodesResult> fetchEpisodesPage(
    String slugOrId, {
    int page = 1,
  }) async {
    final slug = slugOrId.trim();
    if (slug.isEmpty) return const KukuTvEpisodesResult();
    final safePage = page > 0 ? page : 1;
    final key = '$slug#$safePage';
    final cached = _episodePageCache[key];
    if (cached != null && cached.episodes.isNotEmpty) return cached;
    final inflight = _inflightEpPage[key];
    if (inflight != null) return inflight;

    final future = _fetchEpisodesPageInternal(slug, safePage, key);
    _inflightEpPage[key] = future;
    try {
      return await future;
    } finally {
      _inflightEpPage.remove(key);
    }
  }

  static Future<KukuTvEpisodesResult> _fetchEpisodesPageInternal(
    String slug,
    int page,
    String cacheKey,
  ) async {
    final body = await _httpGet('/api/v2.3/channels/$slug/episodes/?page=$page');
    if (body == null || body.isEmpty) return const KukuTvEpisodesResult();
    try {
      final json = jsonDecode(body);
      if (json is! Map<String, dynamic>) return const KukuTvEpisodesResult();
      final totalEps = _asInt(json['n_episodes'] ?? json['season_n_episodes']);
      final totalPages = _asInt(json['n_pages']).clamp(1, 999);
      final hasMore = json['has_more'] == true;
      final epsRaw = json['episodes'];
      final eps = <DramaEpisodeItem>[];
      if (epsRaw is List) {
        for (var i = 0; i < epsRaw.length; i++) {
          final e = epsRaw[i];
          if (e is! Map<String, dynamic>) continue;
          final idx = _asInt(e['index']);
          final resolvedIdx = idx > 0 ? idx : ((page - 1) * 10 + i + 1);
          final content = e['content'] is Map<String, dynamic>
              ? e['content'] as Map<String, dynamic>
              : const <String, dynamic>{};
          final rawHls = (content['video_hls_url'] ??
                  content['hls_url'] ??
                  content['url'] ??
                  '')
              .toString()
              .trim();
          final thumb = _normalizeImageUrl(
            (e['original_image'] ?? e['image'] ?? e['thumbnail_image'] ?? '')
                .toString(),
          );
          final subUrl = (content['subtitle_url'] ?? '').toString().trim();
          eps.add(
            DramaEpisodeItem(
              index: resolvedIdx,
              id: (e['id'] ?? '').toString(),
              title: (e['title'] ?? 'Episode $resolvedIdx').toString().trim(),
              url: rawHls,
              thumb: thumb,
              durationSec: _asInt(e['duration_s'] ?? content['duration']),
              subtitlesUrl: subUrl,
            ),
          );
        }
      }
      eps.sort((a, b) => a.index.compareTo(b.index));
      final result = KukuTvEpisodesResult(
        episodes: eps,
        totalEpisodes: totalEps > 0 ? totalEps : eps.length,
        hasMore: hasMore,
        page: page,
        totalPages: totalPages,
      );
      if (eps.isNotEmpty) {
        _episodePageCache[cacheKey] = result;
      }
      return result;
    } catch (_) {
      return const KukuTvEpisodesResult();
    }
  }

  static Future<KukuTvEpisodesResult> fetchEpisodes(
    String slugOrId, {
    int maxPages = 15,
  }) async {
    final first = await fetchEpisodesPage(slugOrId, page: 1);
    if (first.episodes.isEmpty) return first;
    final all = List<DramaEpisodeItem>.of(first.episodes);
    var page = 2;
    var hasMore = first.hasMore;
    final targetPages =
        first.totalPages > 1 ? first.totalPages.clamp(1, maxPages) : maxPages;
    while (hasMore && page <= targetPages) {
      final res = await fetchEpisodesPage(slugOrId, page: page);
      if (res.episodes.isEmpty) break;
      final existing = all.map((e) => e.index).toSet();
      final fresh = res.episodes.where((e) => existing.add(e.index)).toList();
      if (fresh.isEmpty) break;
      all.addAll(fresh);
      hasMore = res.hasMore;
      page++;
    }
    all.sort((a, b) => a.index.compareTo(b.index));
    return KukuTvEpisodesResult(
      episodes: all,
      totalEpisodes: first.totalEpisodes > all.length
          ? first.totalEpisodes
          : all.length,
      hasMore: hasMore,
      page: page - 1,
      totalPages: first.totalPages,
    );
  }

  static Future<List<MovieStream>> fetchEpisodeStreamQualities(
    String slugOrId,
    int episodeIndex, {
    String? knownMasterUrl,
  }) async {
    var masterUrl = knownMasterUrl?.trim() ?? '';
    if (masterUrl.isEmpty) {
      final page = ((episodeIndex - 1) ~/ 10) + 1;
      final res = await fetchEpisodesPage(slugOrId, page: page > 0 ? page : 1);
      final match = res.episodes.where((e) => e.index == episodeIndex);
      if (match.isNotEmpty) {
        masterUrl = match.first.url.trim();
      } else if (res.episodes.isNotEmpty) {
        masterUrl = res.episodes.first.url.trim();
      }
    }
    if (masterUrl.isEmpty) return const [];
    return fetchHlsStreamQualities(masterUrl);
  }

  /// Parses an HLS master playlist into explicit quality streams sorted
  /// highest-resolution first, with NO "Auto" option.
  static Future<List<MovieStream>> fetchHlsStreamQualities(
    String masterUrl,
  ) async {
    final cleanUrl = masterUrl.trim();
    if (cleanUrl.isEmpty) return const [];
    final cached = _hlsQualityCache[cleanUrl];
    if (cached != null && cached.isNotEmpty) return cached;

    final body = await _httpGet(cleanUrl, isAbsolute: true);
    if (body == null || !body.contains('#EXTM3U')) {
      return [
        MovieStream(
          id: 'kukutv_default',
          resolution: '720p',
          format: 'HLS',
          url: cleanUrl,
        ),
      ];
    }

    final baseUri = Uri.tryParse(cleanUrl);
    final lines = body
        .split('\n')
        .map((l) => l.trim())
        .where((l) => l.isNotEmpty)
        .toList();

    final parsed = <MovieStream>[];
    for (var i = 0; i < lines.length; i++) {
      final line = lines[i];
      if (!line.startsWith('#EXT-X-STREAM-INF:')) continue;
      if (i + 1 >= lines.length) continue;
      final nextLine = lines[i + 1];
      if (nextLine.startsWith('#')) continue;

      final resMatch = RegExp(r'RESOLUTION=(\d+)x(\d+)').firstMatch(line);
      final bwMatch = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
      final w = int.tryParse(resMatch?.group(1) ?? '') ?? 0;
      final h = int.tryParse(resMatch?.group(2) ?? '') ?? 0;
      final bw = int.tryParse(bwMatch?.group(1) ?? '') ?? 0;
      // Vertical video (e.g. 540x960) uses shorter side (540p) for clean quality label
      final resDigits = (w > 0 && h > 0) ? (w < h ? w : h) : (h > 0 ? h : 720);

      final resolvedUrl = baseUri != null
          ? baseUri.resolve(nextLine).toString()
          : nextLine;
      parsed.add(
        MovieStream(
          id: 'kukutv_hls_${resDigits}_$bw',
          resolution: '${resDigits}p',
          format: 'HLS',
          url: resolvedUrl,
          bandwidth: bw,
        ),
      );
    }

    if (parsed.isEmpty) {
      return [
        MovieStream(
          id: 'kukutv_hls_single',
          resolution: '720p',
          format: 'HLS',
          url: cleanUrl,
        ),
      ];
    }

    final deduped = MovieStream.dedupeAndSort(parsed);
    if (deduped.isNotEmpty) {
      _hlsQualityCache[cleanUrl] = deduped;
    }
    return deduped;
  }
}
