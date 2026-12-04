import 'package:flutter/material.dart';
import '../theme/clay_theme.dart';

enum AppServer {
  server1(
    id: 'server_1',
    title: 'MovieBox',
    badge: 'MovieBox',
    description: 'Movies, Series & Anime',
    logoUrl: '',
    accentColor: ClayPalette.movieBoxRed,
  ),
  server2(
    id: 'server_2',
    title: 'VSKit',
    badge: 'VSKit',
    description: 'VSKit Short Dramas',
    logoUrl: 'https://vskit.online/logo.svg',
    accentColor: ClayPalette.amber,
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
    badge: 'Story TV',
    description: 'Story TV Short Dramas',
    logoUrl: 'https://cdn.storytv.asia/wa/prod/splash_logo.svg',
    accentColor: ClayPalette.rose,
  ),
  server5(
    id: 'server_5',
    title: 'FreeReels',
    badge: 'FreeReels',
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
        final lower = genreOrTag.toLowerCase();
        if (isShortsFallback ||
            lower.contains('short tv') ||
            lower.contains('mini drama') ||
            lower.contains('shorts')) {
          return shortTv;
        }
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
    this.source = '',
    this.uploadBy = '',
    this.coverWidth = 0,
    this.coverHeight = 0,
    this.totalEpisodes = 0,
    this.isSeries = false,
    this.isVskitServer = false,
    this.isStoryTvServer = false,
    this.isFreeReelsServer = false,
    this.subjectType = 1,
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
  final String source;
  final String uploadBy;
  final int coverWidth;
  final int coverHeight;
  final int totalEpisodes;
  final bool isSeries;
  final bool isVskitServer;
  final bool isStoryTvServer;
  final bool isFreeReelsServer;
  final int subjectType;

  bool get isLandscapeCover =>
      coverWidth > 0 && coverHeight > 0 && coverWidth > coverHeight;

  bool get isShortsContent =>
      isStoryTvServer ||
      isFreeReelsServer ||
      isVskitServer ||
      subjectType == 7 ||
      isShort;

  SubjectTypeInfo get subjectTypeInfo => SubjectTypeInfo.from(
        code: subjectType,
        isSeriesFallback: isSeries,
        isShortsFallback: isShortsContent,
        genreOrTag: genre.isNotEmpty ? genre : corner,
      );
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
    this.subjectType = 1,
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
  final int subjectType;

  MovieItem toMovieItem() {
    final realId =
        subjectId.isNotEmpty && subjectId != '0' ? subjectId : id;
    final effectiveType =
        subjectType > 0 ? subjectType : (isSeries ? 2 : 1);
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
      isSeries: isSeries,
      subjectType: effectiveType,
      isShort: effectiveType == 7 ||
          genre.toLowerCase().contains('short') ||
          corner.toLowerCase().contains('short'),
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
    this.isVskitSection = false,
  });

  final String id;
  final String title;
  final String type;
  final List<MovieItem> items;
  final String genreTopId;
  final String detailPath;
  final String opId;
  final bool isVskitSection;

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

  bool get isShortsSection => isHotShortTvSection || isVskitSection;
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
  });

  final String id;
  final String title;
  final String subtitle;
  final String imageUrl;
  final SaavnMediaType type;
  final String language;
  final String badge;
}

class SaavnHomeData {
  const SaavnHomeData({
    this.trendingNow = const [],
    this.editorialPicks = const [],
    this.newTrendingAlbums = const [],
    this.topCharts = const [],
    this.genresAndMoods = const [],
  });

  final List<SaavnMediaItem> trendingNow;
  final List<SaavnMediaItem> editorialPicks;
  final List<SaavnMediaItem> newTrendingAlbums;
  final List<SaavnMediaItem> topCharts;
  final List<SaavnMediaItem> genresAndMoods;

  bool get isEmpty =>
      trendingNow.isEmpty &&
      editorialPicks.isEmpty &&
      newTrendingAlbums.isEmpty &&
      topCharts.isEmpty &&
      genresAndMoods.isEmpty;
}
