import 'package:flutter/material.dart';
import '../theme/clay_theme.dart';

enum AppServer {
  server1(
    id: 'server_1',
    title: 'MovieBox',
    badge: 'MovieBox',
    description: 'Movies, Series & Anime',
    logoUrl:
        'https://h5-static.aoneroom.com/ssrStatic/mbOfficial/public/_nuxt/qr-logo.C4FQ4H7K.png',
    accentColor: ClayPalette.movieBoxRed,
  ),
  server3(
    id: 'server_3',
    title: 'Lookr',
    badge: 'Lookr',
    description: 'Lookr Movies & Series',
    logoUrl:
        'https://videodownloader.site/assets/brand/omnisave-icon-hd.png?x-oss-process=image/resize%2Cw_600',
    accentColor: ClayPalette.cyan,
  ),
  server4(
    id: 'server_4',
    title: 'Story TV',
    badge: 'Shorts',
    description: 'Story TV Short Dramas',
    logoUrl:
        'https://th.bing.com/th/id/OIP.377J0ugZWaO9W5fXv5A7pAHaHa?w=108&h=108&c=1&bgcl=bde66a&r=0&o=7&dpr=2&pid=ImgRC&rm=3',
    accentColor: ClayPalette.rose,
  ),
  server5(
    id: 'server_5',
    title: 'FreeReels',
    badge: 'Shorts',
    description: 'FreeReels Short Dramas',
    logoUrl:
        'https://play-lh.googleusercontent.com/4UD1HiZkmoTR3nzr5Z8qPvKzi7K1JptSmHPZtJ7MN7hi5WE8fNxHumvhRFHZS0r1SQ',
    accentColor: ClayPalette.purple,
  ),
  server6(
    id: 'server_6',
    title: 'JioSaavn',
    badge: 'Music',
    description: 'JioSaavn Music & Charts',
    logoUrl:
        'https://play-lh.googleusercontent.com/kl-7LqnjbT0onFUgWNrcz06oRXovfvO_GVYZoLW1jNwl8NlpFx8NCwKgXuvp1hbWdZI',
    accentColor: ClayPalette.emerald,
  ),
  server7(
    id: 'server_7',
    title: 'KukuTV',
    badge: 'Shorts',
    description: 'KukuTV Short Dramas',
    logoUrl:
        'https://play-lh.googleusercontent.com/dWUBy6t6HcyHv3ThwCMVWvj80HG_lndyVHQf66Q34IPDN27QFB-sAKBTXT_5WV7Atrmlynpj5oc9syOycSZ6dA',
    accentColor: ClayPalette.kukuOrange,
  );

  const AppServer({
    required this.id,
    required this.title,
    required this.badge,
    required this.description,
    required this.logoUrl,
    required this.accentColor,
  });

  final String id;
  final String title;
  final String badge;
  final String description;
  final String logoUrl;
  final Color accentColor;
}

class SubjectTypeInfo {
  const SubjectTypeInfo({
    required this.code,
    required this.title,
    required this.shortBadge,
    required this.icon,
    required this.primaryColor,
    required this.isDirectShortsPlayer,
  });

  final int code;
  final String title;
  final String shortBadge;
  final IconData icon;
  final Color primaryColor;
  final bool isDirectShortsPlayer;

  static const movie = SubjectTypeInfo(
    code: 1,
    title: 'Movie',
    shortBadge: 'Movie',
    icon: Icons.movie_rounded,
    primaryColor: ClayPalette.movieBoxRed,
    isDirectShortsPlayer: false,
  );

  static const tvSeries = SubjectTypeInfo(
    code: 2,
    title: 'TV Series',
    shortBadge: 'Series',
    icon: Icons.tv_rounded,
    primaryColor: ClayPalette.blue,
    isDirectShortsPlayer: false,
  );

  static const kids = SubjectTypeInfo(
    code: 5,
    title: 'Kids & Learning',
    shortBadge: 'Kids',
    icon: Icons.auto_stories_rounded,
    primaryColor: ClayPalette.emerald,
    isDirectShortsPlayer: false,
  );

  static const musicVideo = SubjectTypeInfo(
    code: 6,
    title: 'Music Video',
    shortBadge: 'Music',
    icon: Icons.music_note_rounded,
    primaryColor: ClayPalette.purple,
    isDirectShortsPlayer: false,
  );

  static const shortTv = SubjectTypeInfo(
    code: 7,
    title: 'Short Drama',
    shortBadge: 'Shorts',
    icon: Icons.bolt_rounded,
    primaryColor: ClayPalette.amber,
    isDirectShortsPlayer: true,
  );

  static const liveSports = SubjectTypeInfo(
    code: 9,
    title: 'Sports & Live',
    shortBadge: 'Sports',
    icon: Icons.sports_mma_rounded,
    primaryColor: ClayPalette.rose,
    isDirectShortsPlayer: false,
  );

  static SubjectTypeInfo from({
    required int code,
    bool isSeriesFallback = false,
    bool isShortsFallback = false,
    String genreOrTag = '',
  }) {
    switch (code) {
      case 1:
        return movie;
      case 2:
        return tvSeries;
      case 5:
        return kids;
      case 6:
        return musicVideo;
      case 7:
        return shortTv;
      case 9:
        return liveSports;
      default:
        if (isShortsFallback) {
          return shortTv;
        }
        final lower = genreOrTag.toLowerCase();
        if (lower.contains('music') || lower.contains('song')) {
          return musicVideo;
        }
        if (lower.contains('kids') ||
            lower.contains('learning') ||
            lower.contains('cartoon')) {
          return kids;
        }
        if (lower.contains('sport') ||
            lower.contains('wrestling') ||
            lower.contains('live')) {
          return liveSports;
        }
        if (isSeriesFallback ||
            lower.contains('series') ||
            lower.contains('tv show')) {
          return tvSeries;
        }
        return movie;
    }
  }
}

class DubLanguage {
  const DubLanguage({
    this.subjectId = '',
    this.lanName = '',
    this.lanCode = '',
    this.original = false,
    this.detailPath = '',
  });

  final String subjectId;
  final String lanName;
  final String lanCode;
  final bool original;
  final String detailPath;

  String get displayName {
    final clean = lanName.trim();
    if (clean.isNotEmpty && clean.toLowerCase() != 'null') return clean;
    final code = lanCode.trim().toUpperCase();
    if (code.isNotEmpty) return code;
    return original ? 'Original' : 'Audio';
  }

  bool get isOriginalLabel {
    if (original) return true;
    final lower = displayName.trim().toLowerCase();
    return lower == 'original' || lower.contains('original');
  }
}

class SeasonInfo {
  const SeasonInfo({
    required this.seasonNumber,
    required this.maxEp,
    this.resolutions = const [],
    this.episodeNumbers = const [],
  });

  final int seasonNumber;
  final int maxEp;
  final List<int> resolutions;
  final List<int> episodeNumbers;

  List<int> get resolvedEpisodeNumbers {
    if (episodeNumbers.isNotEmpty) {
      final cleaned = episodeNumbers.where((e) => e > 0).toSet().toList()
        ..sort();
      if (cleaned.isNotEmpty) return cleaned;
    }
    if (maxEp > 0) {
      return List<int>.generate(maxEp, (i) => i + 1);
    }
    return const [];
  }

  int get startEp {
    final eps = resolvedEpisodeNumbers;
    return eps.isNotEmpty ? eps.first : 0;
  }

  int get endEp {
    final eps = resolvedEpisodeNumbers;
    return eps.isNotEmpty ? eps.last : maxEp;
  }

  int get episodeCount => resolvedEpisodeNumbers.length;

  bool get isCustomRange {
    final eps = resolvedEpisodeNumbers;
    return eps.isNotEmpty && (eps.first != 1 || eps.last != eps.length);
  }

  String get episodeRangeLabel {
    final eps = resolvedEpisodeNumbers;
    if (eps.isEmpty) return '';
    return eps.first == eps.last ? '${eps.first}' : '${eps.first}-${eps.last}';
  }

  SeasonInfo copyWith({
    int? seasonNumber,
    int? maxEp,
    List<int>? resolutions,
    List<int>? episodeNumbers,
  }) {
    return SeasonInfo(
      seasonNumber: seasonNumber ?? this.seasonNumber,
      maxEp: maxEp ?? this.maxEp,
      resolutions: resolutions ?? this.resolutions,
      episodeNumbers: episodeNumbers ?? this.episodeNumbers,
    );
  }

  static const int _maxExpandedRange = 2000;

  static int _asPositiveInt(dynamic raw) {
    if (raw is int) return raw > 0 ? raw : 0;
    if (raw is num) {
      final v = raw.toInt();
      return v > 0 ? v : 0;
    }
    if (raw is String) {
      final v = int.tryParse(raw.trim());
      return (v != null && v > 0) ? v : 0;
    }
    return 0;
  }

  /// Parses episode specs such as "18,19,20,21", "18-21", "15–25", "1, 2, 5-8",
  /// or space/semicolon-separated numbers into a sorted distinct positive list.
  static List<int> parseEpisodeNumbersSpec(String raw) {
    final cleaned = raw
        .trim()
        .replaceAll(RegExp(r'[–—]'), '-')
        .replaceAll(RegExp(r'\b(?:eps?|episodes?)\b', caseSensitive: false), ' ');
    if (cleaned.isEmpty || cleaned.toLowerCase() == 'null') {
      return const [];
    }

    final result = <int>{};
    final tokens = cleaned.split(RegExp(r'[,;|/\s]+'));
    final rangeRegex = RegExp(r'^(\d+)-(\d+)$');
    final digitsRegex = RegExp(r'^\d+$');

    for (final rawToken in tokens) {
      final t = rawToken.trim();
      if (t.isEmpty) continue;
      final rangeMatch = rangeRegex.firstMatch(t);
      if (rangeMatch != null) {
        final start = int.tryParse(rangeMatch.group(1) ?? '');
        final end = int.tryParse(rangeMatch.group(2) ?? '');
        if (start != null && end != null && start > 0 && end > 0) {
          final low = start <= end ? start : end;
          final high = start <= end ? end : start;
          if ((high - low) <= _maxExpandedRange) {
            for (var n = low; n <= high; n++) {
              result.add(n);
            }
          }
        }
        continue;
      }
      if (digitsRegex.hasMatch(t)) {
        final single = int.tryParse(t);
        if (single != null && single > 0) {
          result.add(single);
        }
      }
    }

    final sorted = result.toList()..sort();
    return sorted;
  }

  static List<int> _extractFromValue(dynamic value) {
    if (value == null) return const [];
    if (value is String) return parseEpisodeNumbersSpec(value);
    if (value is num) {
      final v = value.toInt();
      return v > 0 ? [v] : const [];
    }
    if (value is List) {
      final out = <int>{};
      for (final elem in value) {
        if (elem is num) {
          final v = elem.toInt();
          if (v > 0) out.add(v);
        } else if (elem is String) {
          out.addAll(parseEpisodeNumbersSpec(elem));
        } else if (elem is Map) {
          for (final k in const [
            'ep',
            'episode',
            'epNum',
            'epNo',
            'index',
            'number',
            'num',
          ]) {
            final v = _asPositiveInt(elem[k]);
            if (v > 0) {
              out.add(v);
              break;
            }
          }
        }
      }
      final sorted = out.toList()..sort();
      return sorted;
    }
    return const [];
  }

  static List<int> _extractFromMap(Map<String, dynamic> map, int maxEpHint) {
    const directKeys = [
      'allEp',
      'all_ep',
      'allEps',
      'epList',
      'ep_list',
      'episodes',
      'episode_list',
      'availableEps',
      'availableEpisodes',
      'epNums',
      'epIndexes',
    ];
    for (final key in directKeys) {
      if (!map.containsKey(key)) continue;
      final parsed = _extractFromValue(map[key]);
      if (parsed.isNotEmpty) return parsed;
    }

    const startKeys = [
      'minEp',
      'startEp',
      'firstEp',
      'fromEp',
      'beginEp',
      'min_ep',
      'start_ep',
      'first_ep',
    ];
    const endKeys = [
      'maxEp',
      'endEp',
      'toEp',
      'lastEp',
      'max_ep',
      'end_ep',
    ];
    var startEp = 0;
    for (final key in startKeys) {
      final v = _asPositiveInt(map[key]);
      if (v > 0) {
        startEp = v;
        break;
      }
    }
    if (startEp > 0) {
      var endEp = maxEpHint;
      for (final key in endKeys) {
        final v = _asPositiveInt(map[key]);
        if (v > endEp) endEp = v;
      }
      if (endEp >= startEp && (endEp - startEp) <= _maxExpandedRange) {
        return List<int>.generate(endEp - startEp + 1, (i) => startEp + i);
      }
    }
    return const [];
  }

  /// Extracts exact episode numbers for a season JSON map from MovieBox / Lookr.
  static List<int> parseFromSeasonJson(
    Map<String, dynamic> seasonJson, {
    int maxEp = 0,
    Map<String, dynamic>? resourceJson,
    bool allowResourceFallback = false,
  }) {
    final fromSeason = _extractFromMap(seasonJson, maxEp);
    if (fromSeason.isNotEmpty) return fromSeason;
    if (allowResourceFallback && resourceJson != null) {
      return _extractFromMap(resourceJson, maxEp);
    }
    return const [];
  }
}

class CastActor {
  const CastActor({
    this.staffId = '',
    required this.name,
    this.character = '',
    this.avatarUrl = '',
  });

  final String staffId;
  final String name;
  final String character;
  final String avatarUrl;
}

class MovieStream {
  const MovieStream({
    this.id = '',
    required this.resolution,
    this.format = 'MP4',
    required this.url,
    this.downloadUrl = '',
    this.size = 0,
    this.duration = 0,
    this.codecName = '',
    this.bandwidth = 0,
    this.headers = const {},
  });

  final String id;
  final String resolution;
  final String format;
  final String url;
  final String downloadUrl;
  final int size;
  final int duration;
  final String codecName;
  final int bandwidth;
  final Map<String, String> headers;

  String get effectiveDownloadUrl =>
      downloadUrl.trim().isNotEmpty ? downloadUrl.trim() : url.trim();

  static String normalizeResolutionDigits(String raw) {
    final clean = raw.trim();
    if (clean.isEmpty) return '';

    final dimMatch =
        RegExp(r'(\d+)\s*[xX×]\s*(\d+)').firstMatch(clean);
    if (dimMatch != null) {
      final w = int.tryParse(dimMatch.group(1) ?? '') ?? 0;
      final h = int.tryParse(dimMatch.group(2) ?? '') ?? 0;
      if (w > 0 && h > 0) {
        return (w < h ? w : h).toString();
      }
    }

    final withoutCodec = clean.replaceAll(
      RegExp(
        r'\b(?:x264|x265|h\.?264|h\.?265|hevc|av1|vp9)\b',
        caseSensitive: false,
      ),
      ' ',
    );

    final pMatch = RegExp(r'(\d{3,4})\s*p\b', caseSensitive: false)
        .firstMatch(withoutCodec);
    if (pMatch != null) {
      return pMatch.group(1) ?? clean;
    }

    for (final m in RegExp(r'\d{3,4}').allMatches(withoutCodec)) {
      final val = int.tryParse(m.group(0) ?? '') ?? 0;
      if (val >= 144 && val <= 8640) {
        return val.toString();
      }
    }

    if (RegExp(r'\b(?:8\s*k|fuhd)\b', caseSensitive: false)
        .hasMatch(withoutCodec)) {
      return '4320';
    }
    if (RegExp(r'\b(?:4\s*k|uhd|ultra\s*hd)\b', caseSensitive: false)
        .hasMatch(withoutCodec)) {
      return '2160';
    }
    if (RegExp(r'\b(?:2\s*k|w?qhd)\b', caseSensitive: false)
        .hasMatch(withoutCodec)) {
      return '1440';
    }
    if (RegExp(r'\b(?:fhd|full\s*hd)\b', caseSensitive: false)
        .hasMatch(withoutCodec)) {
      return '1080';
    }
    if (RegExp(r'\bhd\b', caseSensitive: false).hasMatch(withoutCodec)) {
      return '720';
    }

    final single = RegExp(r'\d+').firstMatch(withoutCodec)?.group(0);
    return single ?? clean;
  }

  String get displayLabel {
    final n = numericResolution;
    if (n > 0) return '${n}p';
    final clean = resolution.trim();
    if (clean.isEmpty || clean.toLowerCase() == 'auto') return 'Auto';
    return clean;
  }

  int get numericResolution {
    final normalized = normalizeResolutionDigits(resolution);
    final parsed = int.tryParse(normalized);
    if (parsed != null && parsed > 0) return parsed;
    final matches = RegExp(r'\d+').allMatches(resolution);
    var best = 0;
    for (final m in matches) {
      final v = int.tryParse(m.group(0) ?? '') ?? 0;
      if (v > best) best = v;
    }
    return best;
  }

  static List<MovieStream> normalizeTopQualities(
    List<MovieStream> raw, {
    int? maxCount,
  }) {
    if (raw.isEmpty) return const [];
    final normalized = raw
        .where((s) => s.url.trim().isNotEmpty)
        .map((s) {
          final normRes = normalizeResolutionDigits(s.resolution);
          return MovieStream(
            id: s.id,
            resolution: normRes.isNotEmpty ? normRes : s.resolution,
            format: s.format,
            url: s.url.trim(),
            downloadUrl: s.downloadUrl.trim(),
            size: s.size,
            duration: s.duration,
            codecName: s.codecName,
            bandwidth: s.bandwidth,
            headers: s.headers,
          );
        })
        .toList();

    normalized.sort((a, b) {
      final resCmp = b.numericResolution.compareTo(a.numericResolution);
      if (resCmp != 0) return resCmp;
      final aIsDash = a.format.toUpperCase() == 'DASH' ? 1 : 0;
      final bIsDash = b.format.toUpperCase() == 'DASH' ? 1 : 0;
      if (aIsDash != bIsDash) return aIsDash.compareTo(bIsDash);
      final aMp4 = a.format.toUpperCase() == 'MP4' ? 0 : 1;
      final bMp4 = b.format.toUpperCase() == 'MP4' ? 0 : 1;
      if (aMp4 != bMp4) return aMp4.compareTo(bMp4);
      final aHevc = a.codecName.toLowerCase().contains('hevc') ||
              a.codecName.toLowerCase().contains('265')
          ? 1
          : 0;
      final bHevc = b.codecName.toLowerCase().contains('hevc') ||
              b.codecName.toLowerCase().contains('265')
          ? 1
          : 0;
      return aHevc.compareTo(bHevc);
    });

    final unique = <MovieStream>[];
    final seenRes = <int>{};
    final seenUrls = <String>{};
    for (final s in normalized) {
      if (!seenUrls.add(s.url)) continue;
      final res = s.numericResolution;
      if (res > 0) {
        if (!seenRes.add(res)) continue;
      }
      unique.add(s);
      if (maxCount != null && maxCount > 0 && unique.length >= maxCount) break;
    }
    return unique;
  }
}

class StreamPlayResult {
  const StreamPlayResult({
    this.streams = const [],
    this.hasResource = false,
    this.defaultStream,
    this.errorMessage = '',
    this.httpCode = 0,
  });

  final List<MovieStream> streams;
  final bool hasResource;
  final MovieStream? defaultStream;
  final String errorMessage;
  final int httpCode;
}

class SubjectDetailResult {
  const SubjectDetailResult({
    required this.subjectId,
    required this.subjectType,
    required this.title,
    this.description = '',
    this.coverUrl = '',
    this.backdropUrl = '',
    this.releaseDate = '',
    this.releaseYear = '',
    this.genre = '',
    this.country = '',
    this.rating = '',
    this.durationFormatted = '',
    this.corner = '',
    this.isSeries = false,
    this.totalEpisodes = 0,
    this.seasons = const [],
    this.cast = const [],
    this.detailPath = '',
    this.hasResource = true,
    this.source = '',
    this.dubs = const [],
  });

  final String subjectId;
  final int subjectType;
  final String title;
  final String description;
  final String coverUrl;
  final String backdropUrl;
  final String releaseDate;
  final String releaseYear;
  final String genre;
  final String country;
  final String rating;
  final String durationFormatted;
  final String corner;
  final bool isSeries;
  final int totalEpisodes;
  final List<SeasonInfo> seasons;
  final List<CastActor> cast;
  final String detailPath;
  final bool hasResource;
  final String source;
  final List<DubLanguage> dubs;
}

class DramaEpisodeItem {
  const DramaEpisodeItem({
    required this.index,
    this.id = '',
    required this.title,
    this.url = '',
    this.thumb = '',
    this.durationSec = 0,
    this.subtitlesUrl = '',
    this.qualities = const [],
  });

  final int index;
  final String id;
  final String title;
  final String url;
  final String thumb;
  final int durationSec;
  final String subtitlesUrl;
  final List<MovieStream> qualities;
}

class MovieItem {
  const MovieItem({
    required this.id,
    required this.title,
    this.description = '',
    this.coverUrl = '',
    this.backdropUrl = '',
    this.rating = '',
    this.releaseDate = '',
    this.releaseYear = '',
    this.genre = '',
    this.country = '',
    this.corner = '',
    this.duration = '',
    this.isShort = false,
    this.detailPath = '',
    this.directUrl = '',
    this.source = '',
    this.uploadBy = '',
    this.coverWidth = 0,
    this.coverHeight = 0,
    this.totalEpisodes = 0,
    this.isSeries = false,
    this.isStoryTvServer = false,
    this.isFreeReelsServer = false,
    this.isKukuTvServer = false,
    this.subjectType = 1,
    this.dubs = const [],
    this.customHeaders = const {},
    this.language = '',
    this.deepLink = '',
    this.appointmentDate = '',
    this.titleImageUrl = '',
    this.saavnMediaItem,
    this.saavnTrack,
  });

  final String id;
  final String title;
  final String description;
  final String coverUrl;
  final String backdropUrl;
  final String rating;
  final String releaseDate;
  final String releaseYear;
  final String genre;
  final String country;
  final String corner;
  final String duration;
  final bool isShort;
  final String detailPath;
  final String directUrl;
  final String source;
  final String uploadBy;
  final int coverWidth;
  final int coverHeight;
  final int totalEpisodes;
  final bool isSeries;
  final bool isStoryTvServer;
  final bool isFreeReelsServer;
  final bool isKukuTvServer;
  final int subjectType;
  final List<DubLanguage> dubs;
  final Map<String, String> customHeaders;
  final String language;
  final String deepLink;
  final String appointmentDate;
  final String titleImageUrl;
  final SaavnMediaItem? saavnMediaItem;
  final SaavnSongTrack? saavnTrack;

  bool get isLandscapeCover =>
      coverWidth > 0 && coverHeight > 0 && coverWidth > coverHeight;

  bool get isShortsContent =>
      isStoryTvServer ||
      isFreeReelsServer ||
      isKukuTvServer ||
      subjectType == 7;

  bool get isLookrServer => source.toLowerCase() == 'lookr';

  bool get isMovieContent =>
      !isStoryTvServer &&
      !isFreeReelsServer &&
      !isKukuTvServer &&
      !isSeries &&
      !isShortsContent &&
      subjectType == 1;

  /// Language badge shown on MovieBox / Lookr cards whenever the API
  /// supplies language, dubs, or corner-tag language metadata (and movie country fallback).
  /// Never returns a badge for Story TV, FreeReels, KukuTV, or JioSaavn items.
  String? get movieLanguageBadge {
    if (isStoryTvServer ||
        isFreeReelsServer ||
        isKukuTvServer ||
        source.toLowerCase() == 'jiosaavn' ||
        subjectType == 6) {
      return null;
    }

    if (language.trim().isNotEmpty) {
      final norm =
          _normalizeLanguage(language) ?? _languageFromCode(language);
      if (norm != null) return norm;
    }

    if (dubs.isNotEmpty) {
      final hindiDub = dubs.where(
        (d) =>
            d.lanName.toLowerCase().contains('hindi') ||
            d.lanCode.toLowerCase() == 'hi' ||
            d.lanCode.toLowerCase() == 'hin',
      );
      if (hindiDub.isNotEmpty) return 'Hindi';
      for (final d in dubs) {
        final norm = _normalizeLanguage(d.lanName) ??
            _languageFromCode(d.lanCode);
        if (norm != null) return norm;
      }
    }

    if (corner.trim().isNotEmpty) {
      final fromCorner = _extractLanguageFromText(corner) ??
          _normalizeLanguage(corner) ??
          _languageFromCode(corner);
      if (fromCorner != null) return fromCorner;
    }

    final fromText = _extractLanguageFromText('$title $genre');
    if (fromText != null) return fromText;

    if (isMovieContent) {
      return _languageFromCountry(country);
    }
    return null;
  }

  /// Resolves language hint regardless of whether the card is a Movie or Series,
  /// matching whatever language badge or metadata the user saw on the card.
  String? get resolvedHintLanguage {
    final badge = movieLanguageBadge;
    if (badge != null && badge.isNotEmpty) return badge;

    if (language.trim().isNotEmpty) {
      final norm =
          _normalizeLanguage(language) ?? _languageFromCode(language);
      if (norm != null) return norm;
    }

    if (dubs.isNotEmpty) {
      for (final d in dubs) {
        if (!d.original) {
          final norm = _normalizeLanguage(d.lanName) ??
              _languageFromCode(d.lanCode);
          if (norm != null) return norm;
        }
      }
    }

    final fromText =
        _extractLanguageFromText('$corner $title $genre');
    if (fromText != null) return fromText;

    return _languageFromCountry(country);
  }

  static String? _languageFromCode(String code) {
    switch (code.trim().toLowerCase()) {
      case 'hi':
      case 'hin':
        return 'Hindi';
      case 'en':
      case 'eng':
        return 'English';
      case 'ta':
      case 'tam':
        return 'Tamil';
      case 'te':
      case 'tel':
        return 'Telugu';
      case 'ml':
      case 'mal':
        return 'Malayalam';
      case 'kn':
      case 'kan':
        return 'Kannada';
      case 'pa':
      case 'pan':
        return 'Punjabi';
      case 'bn':
      case 'ben':
        return 'Bengali';
      case 'mr':
      case 'mar':
        return 'Marathi';
      case 'gu':
      case 'guj':
        return 'Gujarati';
      case 'ne':
      case 'nep':
        return 'Nepali';
      case 'ko':
      case 'kor':
        return 'Korean';
      case 'ja':
      case 'jpn':
        return 'Japanese';
      case 'zh':
      case 'chi':
      case 'zho':
        return 'Chinese';
      case 'es':
      case 'spa':
        return 'Spanish';
      case 'fr':
      case 'fre':
      case 'fra':
        return 'French';
      case 'de':
      case 'ger':
      case 'deu':
        return 'German';
      case 'it':
      case 'ita':
        return 'Italian';
      case 'pt':
      case 'por':
        return 'Portuguese';
      case 'ru':
      case 'rus':
        return 'Russian';
      case 'tr':
      case 'tur':
        return 'Turkish';
      case 'th':
      case 'tha':
        return 'Thai';
      case 'id':
      case 'ind':
        return 'Indonesian';
      case 'ur':
      case 'urd':
        return 'Urdu';
      case 'ar':
      case 'ara':
        return 'Arabic';
      default:
        return null;
    }
  }

  static String? _normalizeLanguage(String raw) {
    final trimmed = raw.trim();
    final lower = trimmed.toLowerCase();
    if (lower.isEmpty ||
        lower == 'null' ||
        lower == 'original' ||
        lower == 'hd' ||
        lower == 'fhd' ||
        lower == 'uhd' ||
        lower == 'sd' ||
        lower == 'new' ||
        lower == 'hot' ||
        lower == 'top' ||
        lower == 'vip' ||
        lower == 'free' ||
        lower == '4k' ||
        lower == 'cam' ||
        lower == 'ts' ||
        lower == 'series' ||
        lower == 'movie' ||
        lower == 'movies' ||
        lower == 'short' ||
        lower == 'shorts' ||
        lower == 'short tv' ||
        lower == 'drama' ||
        lower == 'anime' ||
        lower == 'trailer' ||
        lower == 'dubbed' ||
        lower == 'lookr' ||
        lower.contains('coming soon')) {
      return null;
    }
    if (lower.contains('dual')) return 'Dual Audio';
    if (lower.contains('hindi')) return 'Hindi';
    if (lower.contains('english')) return 'English';
    if (lower.contains('tamil')) return 'Tamil';
    if (lower.contains('telugu')) return 'Telugu';
    if (lower.contains('malayalam')) return 'Malayalam';
    if (lower.contains('kannada')) return 'Kannada';
    if (lower.contains('punjabi')) return 'Punjabi';
    if (lower.contains('bengali') || lower.contains('bangla')) return 'Bengali';
    if (lower.contains('marathi')) return 'Marathi';
    if (lower.contains('bhojpuri')) return 'Bhojpuri';
    if (lower.contains('gujarati')) return 'Gujarati';
    if (lower.contains('nepali')) return 'Nepali';
    if (lower.contains('korean')) return 'Korean';
    if (lower.contains('japanese')) return 'Japanese';
    if (lower.contains('chinese') || lower.contains('mandarin')) {
      return 'Chinese';
    }
    if (lower.contains('spanish')) return 'Spanish';
    if (lower.contains('french')) return 'French';
    if (lower.contains('german')) return 'German';
    if (lower.contains('italian')) return 'Italian';
    if (lower.contains('portuguese')) return 'Portuguese';
    if (lower.contains('russian')) return 'Russian';
    if (lower.contains('turkish')) return 'Turkish';
    if (lower.contains('thai')) return 'Thai';
    if (lower.contains('indonesian') || lower.contains('bahasa')) {
      return 'Indonesian';
    }
    if (lower.contains('urdu')) return 'Urdu';
    if (lower.contains('arabic')) return 'Arabic';
    if (trimmed.length >= 3 &&
        trimmed.length <= 14 &&
        !RegExp(r'\d').hasMatch(trimmed) &&
        !RegExp(
          r'\b(ep|eps|episode|episodes|season|sub|only|full|best|hd|fhd|uhd|sd|cam|ts|new|hot|top|vip|free|dub|dubbed|series|movie|movies|short|shorts|drama|anime|trailer|lookr)\b',
        ).hasMatch(lower)) {
      return trimmed;
    }
    return null;
  }

  static String? _extractLanguageFromText(String text) {
    final lower = text.toLowerCase();
    const candidates = <String, String>{
      'dual audio': 'Dual Audio',
      'hindi': 'Hindi',
      'english': 'English',
      'tamil': 'Tamil',
      'telugu': 'Telugu',
      'malayalam': 'Malayalam',
      'kannada': 'Kannada',
      'punjabi': 'Punjabi',
      'bengali': 'Bengali',
      'bangla': 'Bengali',
      'marathi': 'Marathi',
      'bhojpuri': 'Bhojpuri',
      'gujarati': 'Gujarati',
      'nepali': 'Nepali',
      'korean': 'Korean',
      'japanese': 'Japanese',
      'chinese': 'Chinese',
      'mandarin': 'Chinese',
      'spanish': 'Spanish',
      'french': 'French',
      'german': 'German',
      'italian': 'Italian',
      'portuguese': 'Portuguese',
      'russian': 'Russian',
      'turkish': 'Turkish',
      'thai': 'Thai',
      'indonesian': 'Indonesian',
      'urdu': 'Urdu',
      'arabic': 'Arabic',
    };
    for (final entry in candidates.entries) {
      if (RegExp('\\b${entry.key}\\b').hasMatch(lower)) {
        return entry.value;
      }
    }
    return null;
  }

  static String? _languageFromCountry(String rawCountry) {
    final c = rawCountry.trim().toLowerCase();
    if (c.isEmpty) return null;
    if (c.contains('india')) return 'Hindi';
    if (c.contains('united states') ||
        c == 'usa' ||
        c == 'us' ||
        c.contains('united kingdom') ||
        c == 'uk' ||
        c.contains('canada') ||
        c.contains('australia') ||
        c.contains('new zealand') ||
        c.contains('ireland') ||
        c.contains('nigeria')) {
      return 'English';
    }
    if (c.contains('korea')) return 'Korean';
    if (c.contains('japan')) return 'Japanese';
    if (c.contains('china') ||
        c.contains('hong kong') ||
        c.contains('taiwan')) {
      return 'Chinese';
    }
    if (c.contains('spain') ||
        c.contains('mexico') ||
        c.contains('argentina') ||
        c.contains('colombia')) {
      return 'Spanish';
    }
    if (c.contains('france')) return 'French';
    if (c.contains('germany')) return 'German';
    if (c.contains('italy')) return 'Italian';
    if (c.contains('turkey')) return 'Turkish';
    if (c.contains('thailand')) return 'Thai';
    if (c.contains('indonesia')) return 'Indonesian';
    if (c.contains('russia')) return 'Russian';
    if (c.contains('brazil') || c.contains('portugal')) return 'Portuguese';
    if (c.contains('pakistan')) return 'Urdu';
    return null;
  }

  SubjectTypeInfo get subjectTypeInfo => SubjectTypeInfo.from(
        code: subjectType,
        isSeriesFallback: isSeries,
        isShortsFallback: isShortsContent,
        genreOrTag: genre.isNotEmpty ? genre : corner,
      );
}

enum HeroBannerContentType {
  movie,
  series,
  music,
  shorts,
  categoryGrid,
  rankingList,
  starProfile,
  subjectList,
  unknown,
}

class HeroBanner {
  const HeroBanner({
    required this.id,
    required this.title,
    this.description = '',
    this.backdropUrl = '',
    this.posterUrl = '',
    this.subjectId = '',
    this.rating = '',
    this.genre = '',
    this.releaseDate = '',
    this.releaseYear = '',
    this.country = '',
    this.corner = '',
    this.detailPath = '',
    this.isSeries = false,
    this.isFreeReelsServer = false,
    this.subjectType = 1,
    this.directUrl = '',
    this.deepLink = '',
    this.contentType = HeroBannerContentType.unknown,
    this.contentBadge = '',
    this.categoryType = '',
    this.rankingListId = '',
    this.staffId = '',
    this.tabId = '',
    this.embeddedSubjects = const [],
  });

  final String id;
  final String title;
  final String description;
  final String backdropUrl;
  final String posterUrl;
  final String subjectId;
  final String rating;
  final String genre;
  final String releaseDate;
  final String releaseYear;
  final String country;
  final String corner;
  final String detailPath;
  final bool isSeries;
  final bool isFreeReelsServer;
  final int subjectType;
  final String directUrl;
  final String deepLink;
  final HeroBannerContentType contentType;
  final String contentBadge;
  final String categoryType;
  final String rankingListId;
  final String staffId;
  final String tabId;
  final List<MovieItem> embeddedSubjects;

  bool get isCollectionOrGridSlide =>
      contentType == HeroBannerContentType.categoryGrid ||
      contentType == HeroBannerContentType.rankingList ||
      contentType == HeroBannerContentType.starProfile ||
      contentType == HeroBannerContentType.subjectList ||
      (contentType == HeroBannerContentType.unknown &&
          subjectId.trim().isEmpty &&
          detailPath.trim().isEmpty);

  MovieItem toMovieItem() {
    final realId =
        subjectId.isNotEmpty && subjectId != '0' ? subjectId : id;
    final effectiveType = switch (contentType) {
      HeroBannerContentType.shorts => 7,
      HeroBannerContentType.music => 6,
      HeroBannerContentType.series => 2,
      HeroBannerContentType.movie => subjectType > 0 ? subjectType : 1,
      _ => subjectType > 0 ? subjectType : (isSeries ? 2 : 1),
    };
    return MovieItem(
      id: realId,
      title: title,
      description: description,
      coverUrl: posterUrl.isNotEmpty ? posterUrl : backdropUrl,
      backdropUrl: backdropUrl.isNotEmpty ? backdropUrl : posterUrl,
      rating: rating,
      genre: genre,
      releaseDate: releaseDate,
      releaseYear: releaseYear,
      country: country,
      corner: corner,
      detailPath: detailPath,
      directUrl: directUrl,
      deepLink: deepLink,
      isSeries: isSeries,
      isFreeReelsServer: isFreeReelsServer,
      source: isFreeReelsServer ? 'freereels' : '',
      subjectType: effectiveType,
      isShort: effectiveType == 7 || isFreeReelsServer,
    );
  }
}

class PlatformItem {
  const PlatformItem({
    required this.name,
    this.uploadBy = '',
  });

  final String name;
  final String uploadBy;
}

class CategorySection {
  const CategorySection({
    required this.id,
    required this.title,
    required this.type,
    required this.items,
    this.genreTopId = '',
    this.detailPath = '',
    this.opId = '',
    this.deepLink = '',
    this.rankingListId = '',
  });

  final String id;
  final String title;
  final String type;
  final List<MovieItem> items;
  final String genreTopId;
  final String detailPath;
  final String opId;
  final String deepLink;
  final String rankingListId;

  bool get isLandscapeDetected {
    final withDims =
        items.where((m) => m.coverWidth > 0 && m.coverHeight > 0).toList();
    if (withDims.isEmpty) return false;
    final landscapeCount =
        withDims.where((m) => m.coverWidth > m.coverHeight).length;
    return landscapeCount * 2 >= withDims.length;
  }

  bool get isHotShortTvSection {
    final normalized =
        title.replaceAll('🔥', '').replaceAll(' ', '').toLowerCase();
    return normalized.contains('hotshorttv') ||
        title.toLowerCase().contains('hot short tv');
  }

  bool get isShortsSection => isHotShortTvSection;

  bool get hasViewMoreDestination =>
      deepLink.trim().isNotEmpty ||
      genreTopId.trim().isNotEmpty ||
      rankingListId.trim().isNotEmpty;
}

class HomeFeedData {
  const HomeFeedData({
    this.heroBanners = const [],
    this.platforms = const [],
    this.sections = const [],
  });

  final List<HeroBanner> heroBanners;
  final List<PlatformItem> platforms;
  final List<CategorySection> sections;
}

class LookrSubTag {
  const LookrSubTag({
    required this.tagName,
    required this.tagDisplayName,
    required this.opId,
  });

  final String tagName;
  final String tagDisplayName;
  final String opId;
}

class LookrCategory {
  const LookrCategory({
    required this.tagName,
    required this.tagDisplayName,
    required this.order,
    required this.subTags,
  });

  final String tagName;
  final String tagDisplayName;
  final int order;
  final List<LookrSubTag> subTags;
}

class StoryTvLanguage {
  const StoryTvLanguage({
    required this.langId,
    required this.title,
    this.thumbnailUrl = '',
    this.isPreSelected = false,
  });

  final int langId;
  final String title;
  final String thumbnailUrl;
  final bool isPreSelected;
}

enum SaavnMediaType { song, album, playlist, artist }

class SaavnMediaItem {
  const SaavnMediaItem({
    required this.id,
    required this.title,
    this.subtitle = '',
    this.imageUrl = '',
    this.type = SaavnMediaType.song,
    this.language = 'hindi',
    this.badge = '',
    this.encryptedMediaUrl = '',
    this.durationSec = 0,
    this.permaUrl = '',
    this.rawType = '',
    this.stationQuery = '',
  });

  final String id;
  final String title;
  final String subtitle;
  final String imageUrl;
  final SaavnMediaType type;
  final String language;
  final String badge;
  final String encryptedMediaUrl;
  final int durationSec;
  final String permaUrl;
  final String rawType;
  final String stationQuery;

  bool get isRadioOrStation {
    final rt = rawType.toLowerCase();
    final sub = subtitle.toLowerCase();
    final url = permaUrl.toLowerCase();
    return rt.contains('radio') ||
        rt == 'featured' ||
        rt == 'station' ||
        sub.contains('radio') ||
        url.contains('/featured/') ||
        url.contains('/radio/');
  }

  MovieItem toMovieItem() => MovieItem(
        id: id,
        title: title,
        description: subtitle,
        coverUrl: imageUrl,
        backdropUrl: imageUrl,
        genre: subtitle.isNotEmpty ? subtitle : 'Music',
        source: 'jiosaavn',
        subjectType: 6,
        language: language,
        saavnMediaItem: this,
      );
}

class SaavnSongTrack {
  const SaavnSongTrack({
    required this.id,
    required this.title,
    this.artist = '',
    this.album = '',
    this.durationSec = 0,
    this.imageUrl = '',
    this.encryptedMediaUrl = '',
    this.streamUrl = '',
    this.language = 'hindi',
  });

  final String id;
  final String title;
  final String artist;
  final String album;
  final int durationSec;
  final String imageUrl;
  final String encryptedMediaUrl;
  final String streamUrl;
  final String language;

  MovieItem toMovieItem() => MovieItem(
        id: id,
        title: title,
        description: artist.isNotEmpty ? artist : album,
        coverUrl: imageUrl,
        backdropUrl: imageUrl,
        genre: album.isNotEmpty ? album : 'Music',
        source: 'jiosaavn',
        subjectType: 6,
        language: language,
        saavnTrack: this,
      );
}

class SaavnHomeData {
  const SaavnHomeData({
    this.trendingNow = const [],
    this.editorialPicks = const [],
    this.newReleasesPopHindi = const [],
    this.newTrendingAlbums = const [],
    this.popHindiAlbums = const [],
    this.topCharts = const [],
    this.genresAndMoods = const [],
    this.topArtists = const [],
    this.freeHits = const [],
    this.bestOf90s = const [],
  });

  final List<SaavnMediaItem> trendingNow;
  final List<SaavnMediaItem> editorialPicks;
  final List<SaavnMediaItem> newReleasesPopHindi;
  final List<SaavnMediaItem> newTrendingAlbums;
  final List<SaavnMediaItem> popHindiAlbums;
  final List<SaavnMediaItem> topCharts;
  final List<SaavnMediaItem> genresAndMoods;
  final List<SaavnMediaItem> topArtists;
  final List<SaavnMediaItem> freeHits;
  final List<SaavnMediaItem> bestOf90s;

  bool get isEmpty =>
      trendingNow.isEmpty &&
      editorialPicks.isEmpty &&
      newReleasesPopHindi.isEmpty &&
      newTrendingAlbums.isEmpty &&
      popHindiAlbums.isEmpty &&
      topCharts.isEmpty &&
      genresAndMoods.isEmpty &&
      topArtists.isEmpty &&
      freeHits.isEmpty &&
      bestOf90s.isEmpty;
}
