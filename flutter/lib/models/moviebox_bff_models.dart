import 'dart:math' as math;
import 'movie_models.dart';

enum MovieBoxBffTab {
  home(
    id: 'home',
    label: 'Home',
    operatingEndpoint: 'tab-operating-page',
    operatingTabId: '0',
    trendingTabId: '1',
    disablePlaylist: true,
    trendingClientStatus: '1',
    initialVersion: '44de04c2a3e3f44a3552bb44da7c9a75',
  ),
  movies(
    id: 'movies',
    label: 'Movies',
    operatingEndpoint: 'tab-operating-page',
    operatingTabId: '2',
    trendingTabId: '2',
    disablePlaylist: false,
    trendingClientStatus: '1',
    initialVersion: '7cd4bec23a5b5fa485784f26605760cd',
  ),
  tvSeries(
    id: 'tv_series',
    label: 'TV Series',
    operatingEndpoint: 'tab-operating-page',
    operatingTabId: '5',
    trendingTabId: '5',
    disablePlaylist: false,
    trendingClientStatus: '0',
    initialVersion: 'caa3cc1f653656a22c4fb3f640670bd0',
  ),
  anime(
    id: 'anime',
    label: 'Anime',
    operatingEndpoint: 'tab-operating-page',
    operatingTabId: '8',
    trendingTabId: '8',
    disablePlaylist: false,
    trendingClientStatus: '1',
    initialVersion: 'ac5f0c0f773867eb99ef33ace44a84f5',
  ),
  indian(
    id: 'indian',
    label: 'Indian',
    operatingEndpoint: 'tab-operating-page',
    operatingTabId: '20',
    trendingTabId: '20',
    disablePlaylist: false,
    trendingClientStatus: '1',
    initialVersion: 'eabea8d9150338e2b5b77f12f64af83d',
  ),
  shorts(
    id: 'shorts',
    label: 'Shorts',
    operatingEndpoint: 'tab-operating',
    operatingTabId: '13',
    trendingTabId: '13',
    disablePlaylist: false,
    trendingClientStatus: '1',
    initialVersion: '',
  );

  const MovieBoxBffTab({
    required this.id,
    required this.label,
    required this.operatingEndpoint,
    required this.operatingTabId,
    required this.trendingTabId,
    required this.disablePlaylist,
    required this.trendingClientStatus,
    required this.initialVersion,
  });

  final String id;
  final String label;
  final String operatingEndpoint;
  final String operatingTabId;
  final String trendingTabId;
  final bool disablePlaylist;
  final String trendingClientStatus;
  final String initialVersion;
}

sealed class MovieBoxDeepLinkRoute {
  const MovieBoxDeepLinkRoute();
}

class RankAllDeepLinkRoute extends MovieBoxDeepLinkRoute {
  const RankAllDeepLinkRoute({
    required this.tabId,
    required this.rankingListId,
    required this.categoryType,
    required this.title,
  });

  final String tabId;
  final String rankingListId;
  final String categoryType;
  final String title;
}

class HomeCategoryDeepLinkRoute extends MovieBoxDeepLinkRoute {
  const HomeCategoryDeepLinkRoute({
    required this.categoryType,
    required this.title,
  });

  final String categoryType;
  final String title;
}

class StaffProfileDeepLinkRoute extends MovieBoxDeepLinkRoute {
  const StaffProfileDeepLinkRoute({
    required this.staffId,
    this.name = '',
  });

  final String staffId;
  final String name;
}

class MovieDetailDeepLinkRoute extends MovieBoxDeepLinkRoute {
  const MovieDetailDeepLinkRoute({
    required this.subjectId,
    this.detailPath = '',
    this.subjectType = 0,
  });

  final String subjectId;
  final String detailPath;
  final int subjectType;
}

class MovieBoxDeepLinkParser {
  MovieBoxDeepLinkParser._();

  static Map<String, String> parseParams(String rawDeepLink) {
    final raw = rawDeepLink.trim();
    if (raw.isEmpty) return const {};
    var decoded = raw;
    try {
      decoded = Uri.decodeComponent(raw.replaceAll('+', '%2B'));
    } catch (_) {}

    final String queryPart;
    if (decoded.contains('?')) {
      queryPart = decoded.split('?').skip(1).join('?');
    } else if (decoded.contains('://')) {
      final afterScheme = decoded.split('://').skip(1).join('://');
      final slashIdx = afterScheme.indexOf('/');
      queryPart = slashIdx >= 0 ? afterScheme.substring(slashIdx + 1) : afterScheme;
    } else {
      queryPart = decoded;
    }

    final map = <String, String>{};
    for (final segment in queryPart.split('&')) {
      final idx = segment.indexOf('=');
      if (idx > 0) {
        final key = segment.substring(0, idx).trim();
        final value = segment.substring(idx + 1).trim();
        if (key.isNotEmpty) {
          map[key] = value;
        }
      }
    }
    if (!map.containsKey('type')) {
      final typeIdx = decoded.indexOf('type=');
      if (typeIdx >= 0) {
        final tail = decoded.substring(typeIdx + 5).split('&').first;
        if (tail.isNotEmpty) map['type'] = tail;
      }
    }
    return map;
  }

  static MovieBoxDeepLinkRoute? parse(
    String rawDeepLink, {
    String fallbackTitle = '',
    String fallbackTabId = '0',
    String fallbackRankingListId = '',
    String fallbackGenreTopId = '',
  }) {
    final params = parseParams(rawDeepLink);
    final type = (params['type'] ?? '').toLowerCase();
    final lowerRaw = rawDeepLink.toLowerCase();

    if (type.contains('/rank/all') ||
        type.contains('/ranking') ||
        lowerRaw.contains('type=/rank/all') ||
        lowerRaw.contains('%2frank%2fall')) {
      final rankingListId = _firstNonEmpty([
        params['rankingListId'] ?? '',
        params['id'] ?? '',
        fallbackRankingListId,
      ]);
      final tabId = _firstNonEmpty([params['tabId'] ?? '', fallbackTabId]);
      final categoryType = _firstNonEmpty([
        params['categoryType'] ?? '',
        params['category'] ?? '',
      ]);
      final title = _firstNonEmpty([
        params['title'] ?? '',
        fallbackTitle,
        'Rankings',
      ]);
      if (rankingListId.isNotEmpty || tabId.isNotEmpty) {
        return RankAllDeepLinkRoute(
          tabId: tabId,
          rankingListId: rankingListId,
          categoryType: categoryType,
          title: title,
        );
      }
    }

    if (type.contains('/home/category') ||
        type.contains('/category') ||
        type.contains('/collection') ||
        type.contains('/subject/list') ||
        type.contains('/topic') ||
        type.contains('/genre') ||
        type.contains('/custom') ||
        type.contains('/grid') ||
        lowerRaw.contains('type=/home/category') ||
        lowerRaw.contains('%2fhome%2fcategory')) {
      final categoryType = _firstNonEmpty([
        params['categoryType'] ?? '',
        params['categoryId'] ?? '',
        params['genreTopId'] ?? '',
        params['collectionId'] ?? '',
        params['topicId'] ?? '',
        params['id'] ?? '',
        fallbackGenreTopId,
      ]);
      final title = _firstNonEmpty([
        params['title'] ?? '',
        params['name'] ?? '',
        fallbackTitle,
        'Category',
      ]);
      if (categoryType.isNotEmpty) {
        return HomeCategoryDeepLinkRoute(
          categoryType: categoryType,
          title: title,
        );
      }
    }

    if (type.contains('/movie/staff') ||
        type.contains('/staff') ||
        lowerRaw.contains('type=/movie/staff') ||
        lowerRaw.contains('%2fmovie%2fstaff')) {
      final staffId = _firstNonEmpty([
        params['staffId'] ?? '',
        params['id'] ?? '',
      ]);
      final name = _firstNonEmpty([
        params['name'] ?? '',
        params['title'] ?? '',
        fallbackTitle,
      ]);
      if (staffId.isNotEmpty) {
        return StaffProfileDeepLinkRoute(staffId: staffId, name: name);
      }
    }

    final isExplicitShortsRoute = type.contains('/shorts/detail') ||
        lowerRaw.contains('type=/shorts/detail') ||
        lowerRaw.contains('%2fshorts%2fdetail');
    final isExplicitMusicRoute = type.contains('/music/detail') ||
        type.contains('/song/detail') ||
        type.contains('/mv/detail');

    if (isExplicitShortsRoute ||
        isExplicitMusicRoute ||
        type.contains('/movie/detail') ||
        type.contains('/subject/detail') ||
        type.contains('/detail') ||
        lowerRaw.contains('type=/movie/detail') ||
        lowerRaw.contains('%2fmovie%2fdetail')) {
      final subjectId = _firstNonEmpty([
        params['subjectId'] ?? '',
        params['id'] ?? '',
      ]);
      final pathMatch = RegExp(r'/detail/([^/?#]+)').firstMatch(rawDeepLink);
      final detailPath = _firstNonEmpty([
        params['detailPath'] ?? '',
        pathMatch?.group(1) ?? '',
      ]);
      final parsedType = int.tryParse(params['subjectType'] ?? '') ?? 0;
      final inferredType = parsedType > 0
          ? parsedType
          : (isExplicitShortsRoute ? 7 : (isExplicitMusicRoute ? 6 : 0));
      if (subjectId.isNotEmpty || detailPath.isNotEmpty) {
        return MovieDetailDeepLinkRoute(
          subjectId: subjectId,
          detailPath: detailPath,
          subjectType: inferredType,
        );
      }
    }

    // Query-param-only / web URL routes (without explicit type= path)
    final paramRankingId = (params['rankingListId'] ?? '').trim();
    if (paramRankingId.isNotEmpty) {
      return RankAllDeepLinkRoute(
        tabId: _firstNonEmpty([params['tabId'] ?? '', fallbackTabId]),
        rankingListId: paramRankingId,
        categoryType: (params['categoryType'] ?? '').trim(),
        title: _firstNonEmpty([
          params['title'] ?? '',
          fallbackTitle,
          'Rankings',
        ]),
      );
    }

    final paramCategoryType = _firstNonEmpty([
      params['categoryType'] ?? '',
      params['genreTopId'] ?? '',
      params['categoryId'] ?? '',
      params['collectionId'] ?? '',
      params['topicId'] ?? '',
    ]);
    if (paramCategoryType.isNotEmpty) {
      return HomeCategoryDeepLinkRoute(
        categoryType: paramCategoryType,
        title: _firstNonEmpty([
          params['title'] ?? '',
          params['name'] ?? '',
          fallbackTitle,
          'Category',
        ]),
      );
    }

    final paramStaffId = (params['staffId'] ?? '').trim();
    if (paramStaffId.isNotEmpty) {
      return StaffProfileDeepLinkRoute(
        staffId: paramStaffId,
        name: _firstNonEmpty([
          params['name'] ?? '',
          params['title'] ?? '',
          fallbackTitle,
        ]),
      );
    }

    final paramSubjectId = (params['subjectId'] ?? '').trim();
    final urlDetailPath =
        RegExp(r'/detail/([^/?#]+)').firstMatch(rawDeepLink)?.group(1)?.trim() ??
            '';
    final paramDetailPath = _firstNonEmpty([
      params['detailPath'] ?? '',
      urlDetailPath,
    ]);
    if (paramSubjectId.isNotEmpty || paramDetailPath.isNotEmpty) {
      final parsedType = int.tryParse(params['subjectType'] ?? '') ?? 0;
      return MovieDetailDeepLinkRoute(
        subjectId: paramSubjectId,
        detailPath: paramDetailPath,
        subjectType: parsedType > 0 ? parsedType : 0,
      );
    }

    if (fallbackRankingListId.trim().isNotEmpty) {
      return RankAllDeepLinkRoute(
        tabId: fallbackTabId,
        rankingListId: fallbackRankingListId.trim(),
        categoryType: '',
        title: fallbackTitle.trim().isNotEmpty ? fallbackTitle.trim() : 'Rankings',
      );
    }

    if (fallbackGenreTopId.trim().isNotEmpty) {
      return HomeCategoryDeepLinkRoute(
        categoryType: fallbackGenreTopId.trim(),
        title: fallbackTitle.trim().isNotEmpty ? fallbackTitle.trim() : 'Category',
      );
    }

    return null;
  }

  static String _firstNonEmpty(List<String> values) {
    for (final v in values) {
      if (v.trim().isNotEmpty) return v.trim();
    }
    return '';
  }
}

class MultiTabRankingSubTab {
  const MultiTabRankingSubTab({
    required this.categoryId,
    required this.title,
    this.subjects = const [],
    this.isLoading = false,
  });

  final String categoryId;
  final String title;
  final List<MovieItem> subjects;
  final bool isLoading;
}

class MultiTabRankingBlock {
  const MultiTabRankingBlock({
    required this.id,
    required this.title,
    this.rankingListId = '',
    this.deepLink = '',
    this.tabId = '0',
    this.tabs = const [],
  });

  final String id;
  final String title;
  final String rankingListId;
  final String deepLink;
  final String tabId;
  final List<MultiTabRankingSubTab> tabs;

  bool get hasAllDestination =>
      deepLink.trim().isNotEmpty || rankingListId.trim().isNotEmpty;
}

class CustomCollectionItem {
  const CustomCollectionItem({
    required this.id,
    required this.title,
    required this.imageUrl,
    this.deepLink = '',
    this.subject,
    this.rowCount = 1,
    this.imageWidth = 0,
    this.imageHeight = 0,
  });

  final String id;
  final String title;
  final String imageUrl;
  final String deepLink;
  final MovieItem? subject;
  final int rowCount;
  final int imageWidth;
  final int imageHeight;
}

sealed class MobileBffBlock {
  const MobileBffBlock({required this.blockId});

  final String blockId;
}

class MultiTabRankingUiBlock extends MobileBffBlock {
  const MultiTabRankingUiBlock({
    required super.blockId,
    required this.ranking,
  });

  final MultiTabRankingBlock ranking;
}

class CarouselSectionBlock extends MobileBffBlock {
  const CarouselSectionBlock({
    required super.blockId,
    required this.section,
  });

  final CategorySection section;
}

class CustomGridBlock extends MobileBffBlock {
  const CustomGridBlock({
    required super.blockId,
    required this.title,
    required this.deepLink,
    required this.rowCount,
    required this.items,
  });

  final String title;
  final String deepLink;
  final int rowCount;
  final List<CustomCollectionItem> items;

  bool get hasViewMoreDestination => deepLink.trim().isNotEmpty;
}

class MobileBffOperatingPageResult {
  const MobileBffOperatingPageResult({
    this.banners = const [],
    this.blocks = const [],
    this.version = '',
    this.hasMore = false,
    this.isSuccess = false,
  });

  final List<HeroBanner> banners;
  final List<MobileBffBlock> blocks;
  final String version;
  final bool hasMore;
  final bool isSuccess;
}

class MobileBffTabFeedState {
  MobileBffTabFeedState({
    required this.tab,
    this.banners = const [],
    this.blocks = const [],
    this.trendingItems = const [],
    this.operatingPageNum = 1,
    String? operatingVersion,
    bool? operatingHasMore,
    this.trendingPageNum = 0,
    this.trendingHasMore = true,
    String? sessionId,
    this.isLoadingInitial = false,
    this.isLoadingMore = false,
    this.hasLoadedOnce = false,
    this.hasFailed = false,
  })  : operatingVersion = operatingVersion ?? tab.initialVersion,
        operatingHasMore = operatingHasMore ?? (tab != MovieBoxBffTab.shorts),
        sessionId = sessionId ?? generateSessionId();

  final MovieBoxBffTab tab;
  final List<HeroBanner> banners;
  final List<MobileBffBlock> blocks;
  final List<MovieItem> trendingItems;
  final int operatingPageNum;
  final String operatingVersion;
  final bool operatingHasMore;
  final int trendingPageNum;
  final bool trendingHasMore;
  final String sessionId;
  final bool isLoadingInitial;
  final bool isLoadingMore;
  final bool hasLoadedOnce;
  final bool hasFailed;

  static String generateSessionId() {
    final rng = math.Random();
    String hex(int count) => List.generate(
          count,
          (_) => rng.nextInt(16).toRadixString(16),
        ).join();
    return '${hex(8)}-${hex(4)}-4${hex(3)}-${(8 + rng.nextInt(4)).toRadixString(16)}${hex(3)}-${hex(12)}';
  }

  MobileBffTabFeedState copyWith({
    List<HeroBanner>? banners,
    List<MobileBffBlock>? blocks,
    List<MovieItem>? trendingItems,
    int? operatingPageNum,
    String? operatingVersion,
    bool? operatingHasMore,
    int? trendingPageNum,
    bool? trendingHasMore,
    String? sessionId,
    bool? isLoadingInitial,
    bool? isLoadingMore,
    bool? hasLoadedOnce,
    bool? hasFailed,
  }) {
    return MobileBffTabFeedState(
      tab: tab,
      banners: banners ?? this.banners,
      blocks: blocks ?? this.blocks,
      trendingItems: trendingItems ?? this.trendingItems,
      operatingPageNum: operatingPageNum ?? this.operatingPageNum,
      operatingVersion: operatingVersion ?? this.operatingVersion,
      operatingHasMore: operatingHasMore ?? this.operatingHasMore,
      trendingPageNum: trendingPageNum ?? this.trendingPageNum,
      trendingHasMore: trendingHasMore ?? this.trendingHasMore,
      sessionId: sessionId ?? this.sessionId,
      isLoadingInitial: isLoadingInitial ?? this.isLoadingInitial,
      isLoadingMore: isLoadingMore ?? this.isLoadingMore,
      hasLoadedOnce: hasLoadedOnce ?? this.hasLoadedOnce,
      hasFailed: hasFailed ?? this.hasFailed,
    );
  }
}

class RankingCategoryTab {
  const RankingCategoryTab({
    required this.name,
    required this.type,
  });

  final String name;
  final String type;
}

class RankingListPageResult {
  const RankingListPageResult({
    this.title = '',
    this.categories = const [],
    this.currentCategoryType = '',
    this.subjects = const [],
    this.hasMore = false,
    this.nextPage = 2,
    this.isSuccess = false,
  });

  final String title;
  final List<RankingCategoryTab> categories;
  final String currentCategoryType;
  final List<MovieItem> subjects;
  final bool hasMore;
  final int nextPage;
  final bool isSuccess;
}

class GenreTopPageResult {
  const GenreTopPageResult({
    this.desc = '',
    this.items = const [],
    this.hasMore = false,
    this.isSuccess = false,
  });

  final String desc;
  final List<MovieItem> items;
  final bool hasMore;
  final bool isSuccess;
}

class StaffProfileInfo {
  const StaffProfileInfo({
    required this.staffId,
    required this.name,
    this.avatarUrl = '',
    this.description = '',
    this.staffTypes = const [],
    this.subjectNum = 0,
  });

  final String staffId;
  final String name;
  final String avatarUrl;
  final String description;
  final List<String> staffTypes;
  final int subjectNum;
}

class StaffSubjectListResult {
  const StaffSubjectListResult({
    this.items = const [],
    this.hasMore = false,
    this.totalCount = 0,
    this.isSuccess = false,
  });

  final List<MovieItem> items;
  final bool hasMore;
  final int totalCount;
  final bool isSuccess;
}

enum MovieBoxSearchTab {
  all('All', 'All'),
  movies('Movies', 'Movie'),
  series('Series', 'TV'),
  shorts('Shorts', 'ShortTV'),
  sports('Sports', 'Sports'),
  music('Music', 'Music'),
  people('People', 'People'),
  education('Education', 'Education');

  const MovieBoxSearchTab(this.label, this.apiTabId);
  final String label;
  final String apiTabId;
}

class MobileBffSearchPageResult {
  const MobileBffSearchPageResult({
    this.items = const [],
    this.hasMore = false,
    this.isSuccess = false,
  });

  final List<MovieItem> items;
  final bool hasMore;
  final bool isSuccess;
}

