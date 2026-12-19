import 'dart:async' show Timer, unawaited;
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import '../services/app_storage_service.dart';
import '../services/device_controls_bridge.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/kukutv_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/moviebox_bff_service.dart';
import '../services/music_playback_controller.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_hero_carousel.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_movie_row.dart';
import '../widgets/clay_moviebox_bff_sections.dart';
import '../widgets/clay_server_bottom_sheet.dart';
import '../widgets/clay_widgets.dart';
import 'downloads_screen.dart';
import 'mobile_bff_pages.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';
import 'saavn_collection_screen.dart';
import 'search_screen.dart';
import 'view_more_screen.dart';
import 'watch_history_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({
    super.key,
    this.autoLoadOnInit = true,
    this.isDarkMode = false,
    this.onToggleTheme,
    this.initialSaavnData,
  });

  final bool autoLoadOnInit;
  final bool isDarkMode;
  final VoidCallback? onToggleTheme;
  final SaavnHomeData? initialSaavnData;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final ScrollController _scrollController = ScrollController();

  AppServer _activeServer = AppServer.server1;

  // Server 1: MovieBox (Primary Mobile BFF + Classic H5 Fallback)
  HomeFeedData _movieBoxFeed = const HomeFeedData();
  bool _isMovieBoxLoading = true;
  MovieBoxBffTab _activeMobileTab = MovieBoxBffTab.home;
  final Map<MovieBoxBffTab, MobileBffTabFeedState> _mobileTabStates = {};
  final Map<String, String> _selectedRankingSubTabs = {};
  final Map<String, List<MovieItem>> _inlineRankingCache = {};
  final Set<String> _inlineRankingLoadingKeys = {};
  final Map<MovieBoxBffTab, int> _mobileLoadGen = {};
  bool _isMobileBffActive = false;
  bool _useMobileBffFallback = false;

  // Server 3: Lookr
  LookrCategory _selectedLookrCategory = LookrApiService.categories.first;
  LookrSubTag? _selectedLookrSubTag =
      LookrApiService.categories.first.subTags.first;
  List<MovieItem> _lookrItems = [];
  int _lookrPage = 1;
  bool _lookrHasMore = true;
  bool _isLookrLoading = false;
  bool _isLookrLoadingMore = false;

  // Server 4: Story TV
  List<StoryTvLanguage> _storyTvLanguages = [];
  StoryTvLanguage? _selectedStoryTvLang;
  List<MovieItem> _storyTvItems = [];
  List<MovieItem> _storyTvHeroItems = [];
  List<CategorySection> _storyTvSections = [];
  String _storyTvTrendingSectionId = '133';
  List<StoryTvMixedEntry> _storyTvTrendingEntries = [];
  bool _storyTvIsFallbackMode = false;
  int _storyTvPage = 0;
  bool _storyTvHasMore = true;
  bool _isStoryTvLoading = false;
  bool _isStoryTvLoadingMore = false;

  // Server 5: FreeReels
  List<MovieItem> _freeReelsItems = [];
  String? _freeReelsCursor;
  bool _freeReelsHasMore = false;
  bool _isFreeReelsLoading = false;
  bool _isFreeReelsLoadingMore = false;

  // Server 6: JioSaavn
  SaavnHomeData _saavnData = const SaavnHomeData();
  bool _isSaavnLoading = false;

  // Server 7: KukuTV
  List<KukuTvTab> _kukuTvTabs = KukuTvApiService.defaultTabs;
  String _selectedKukuTvTabSlug = 'popular';
  List<KukuTvGenreFilter> _kukuTvFilters = [];
  String? _selectedKukuTvFilterUri;
  List<MovieItem> _kukuTvHeroItems = [];
  List<CategorySection> _kukuTvSections = [];
  List<MovieItem> _kukuTvItems = [];
  int _kukuTvPage = 1;
  bool _kukuTvHasMore = false;
  bool _isKukuTvLoading = false;
  bool _isKukuTvLoadingMore = false;
  int _kukuTvLoadGen = 0;

  @override
  void initState() {
    super.initState();
    AppStorageService.instance.ensureLoaded();
    _scrollController.addListener(_handleScrollPagination);
    if (widget.initialSaavnData != null) {
      _saavnData = widget.initialSaavnData!;
    }
    if (widget.autoLoadOnInit) {
      _loadMovieBoxHome();
    } else {
      _isMovieBoxLoading = false;
    }
  }

  @override
  void dispose() {
    _scrollController.removeListener(_handleScrollPagination);
    _scrollController.dispose();
    super.dispose();
  }

  MobileBffTabFeedState _mobileStateFor(MovieBoxBffTab tab) =>
      _mobileTabStates[tab] ?? MobileBffTabFeedState(tab: tab);

  void _handleScrollPagination() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels < pos.maxScrollExtent - 340) return;

    switch (_activeServer) {
      case AppServer.server1:
        if (_isMobileBffActive && !_useMobileBffFallback) {
          _loadMoreMobileTab();
        }
      case AppServer.server3:
        _loadMoreLookr();
      case AppServer.server4:
        _loadMoreStoryTv();
      case AppServer.server5:
        _loadMoreFreeReels();
      case AppServer.server6:
        break;
      case AppServer.server7:
        _loadMoreKukuTv();
    }
  }

  Future<void> _loadMovieBoxHome({bool forceRefresh = false}) async {
    if (_useMobileBffFallback && _activeMobileTab == MovieBoxBffTab.home) {
      setState(() {
        _useMobileBffFallback = false;
        _isMobileBffActive = true;
      });
    }
    await _loadMobileBffTab(
      _activeMobileTab,
      isInitialLaunch:
          _activeMobileTab == MovieBoxBffTab.home && !forceRefresh,
      forceRefresh: forceRefresh,
    );
  }

  Future<void> _refreshMobileBffTab([MovieBoxBffTab? targetTab]) async {
    final tab = targetTab ?? _activeMobileTab;
    if (_useMobileBffFallback && tab == MovieBoxBffTab.home) {
      setState(() {
        _useMobileBffFallback = false;
        _isMobileBffActive = true;
      });
    }
    await _loadMobileBffTab(
      tab,
      isInitialLaunch: tab == MovieBoxBffTab.home,
      forceRefresh: true,
    );
  }

  Future<void> _switchToClassicFallback() async {
    setState(() {
      _useMobileBffFallback = true;
      _isMobileBffActive = false;
      _isMovieBoxLoading = _movieBoxFeed.sections.isEmpty &&
          _movieBoxFeed.heroBanners.isEmpty;
    });
    if (_movieBoxFeed.sections.isEmpty && _movieBoxFeed.heroBanners.isEmpty) {
      await _loadClassicMovieBoxFallback();
    }
  }

  Future<void> _loadClassicMovieBoxFallback() async {
    if (mounted) {
      setState(() => _isMovieBoxLoading = true);
    }
    final live = await MovieBoxApiService.fetchHomeFeed();
    if (!mounted) return;
    setState(() {
      _movieBoxFeed = live;
      _isMovieBoxLoading = false;
    });
  }

  void _selectMobileTab(MovieBoxBffTab tab) {
    setState(() => _activeMobileTab = tab);
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }
    final tabState = _mobileStateFor(tab);
    if ((!tabState.hasLoadedOnce && !tabState.isLoadingInitial) ||
        tabState.hasFailed) {
      _loadMobileBffTab(tab, isInitialLaunch: false);
    }
  }

  String _bannerMergeKey(HeroBanner b) {
    final idPart = b.subjectId.trim().isNotEmpty
        ? b.subjectId.trim()
        : b.id.trim();
    return '$idPart|${b.detailPath.trim()}|${b.deepLink.trim()}|${b.categoryType.trim()}|${b.rankingListId.trim()}|${b.staffId.trim()}|${b.title.trim()}';
  }

  List<HeroBanner> _mergeBanners(
    List<HeroBanner> existing,
    List<HeroBanner> incoming,
  ) {
    if (incoming.isEmpty) return existing;
    final seen = existing.map(_bannerMergeKey).toSet();
    final result = List<HeroBanner>.of(existing);
    for (final b in incoming) {
      if (seen.add(_bannerMergeKey(b))) {
        result.add(b);
      }
    }
    return result;
  }

  List<MobileBffBlock> _mergeBlocks(
    List<MobileBffBlock> existing,
    List<MobileBffBlock> incoming,
  ) {
    if (incoming.isEmpty) return existing;
    final seenIds = existing.map((b) => b.blockId).toSet();
    final result = List<MobileBffBlock>.of(existing);
    for (final block in incoming) {
      if (seenIds.add(block.blockId)) {
        result.add(block);
      }
    }
    return result;
  }

  Future<void> _loadMobileBffTab(
    MovieBoxBffTab tab, {
    bool isInitialLaunch = false,
    bool forceRefresh = false,
  }) async {
    final gen = (_mobileLoadGen[tab] ?? 0) + 1;
    _mobileLoadGen[tab] = gen;
    final freshSessionId = MobileBffTabFeedState.generateSessionId();

    final prev = _mobileStateFor(tab);
    MobileBffOperatingPageResult? cachedPage;
    if (!forceRefresh && tab != MovieBoxBffTab.shorts) {
      cachedPage = MovieBoxBffService.getCachedTabOperatingPage(tab) ??
          await MovieBoxBffService.loadDiskCachedTabOperatingPage(tab);
      if (!mounted || _mobileLoadGen[tab] != gen) return;
    }
    final usableCache = (cachedPage != null &&
            (cachedPage.banners.isNotEmpty || cachedPage.blocks.isNotEmpty))
        ? cachedPage
        : null;
    final hasCache = usableCache != null;

    if (usableCache != null) {
      for (final block in usableCache.blocks) {
        if (block is MultiTabRankingUiBlock && block.ranking.tabs.isNotEmpty) {
          final firstCatId = block.ranking.tabs.first.categoryId.trim();
          if (firstCatId.isNotEmpty) {
            _selectedRankingSubTabs.putIfAbsent(
              block.ranking.id,
              () => firstCatId,
            );
          }
        }
      }
      setState(() {
        _isMobileBffActive = true;
        _useMobileBffFallback = false;
        _isMovieBoxLoading = false;
        _mobileTabStates[tab] = prev.copyWith(
          banners: usableCache.banners,
          blocks: usableCache.blocks,
          operatingPageNum: 1,
          operatingVersion: usableCache.version.trim().isNotEmpty
              ? usableCache.version
              : tab.initialVersion,
          operatingHasMore: usableCache.hasMore,
          trendingPageNum: 0,
          trendingHasMore: true,
          sessionId: freshSessionId,
          isLoadingInitial: false,
          isLoadingMore: false,
          hasLoadedOnce: true,
          hasFailed: false,
        );
      });
      _prefetchInitialBffImages(
        banners: usableCache.banners,
        blocks: usableCache.blocks,
      );
    } else {
      setState(() {
        _isMovieBoxLoading = true;
        _mobileTabStates[tab] = prev.copyWith(
          banners: forceRefresh ? const [] : prev.banners,
          blocks: forceRefresh ? const [] : prev.blocks,
          trendingItems: forceRefresh ? const [] : prev.trendingItems,
          operatingPageNum: 1,
          operatingVersion: tab.initialVersion,
          operatingHasMore: tab != MovieBoxBffTab.shorts,
          trendingPageNum: 0,
          trendingHasMore: true,
          sessionId: freshSessionId,
          isLoadingInitial: true,
          isLoadingMore: false,
          hasFailed: false,
        );
      });
    }

    var accumulatedBanners = const <HeroBanner>[];
    var accumulatedBlocks = const <MobileBffBlock>[];
    var opPageNum = 1;
    var opVersion = tab.initialVersion;
    var opHasMore = tab != MovieBoxBffTab.shorts;
    var anyOperatingSucceeded = false;

    var attempts = 0;
    while (attempts < 4) {
      attempts++;
      MobileBffOperatingPageResult opRes;
      try {
        opRes = await MovieBoxBffService.fetchTabOperatingPage(
          tab,
          pageNum: opPageNum,
          version: opVersion,
        );
      } catch (_) {
        opRes = const MobileBffOperatingPageResult();
      }
      if (!mounted || _mobileLoadGen[tab] != gen) return;

      if (!opRes.isSuccess) {
        if (attempts == 1) opHasMore = false;
        break;
      }

      anyOperatingSucceeded = true;
      accumulatedBanners = _mergeBanners(accumulatedBanners, opRes.banners);
      accumulatedBlocks = _mergeBlocks(accumulatedBlocks, opRes.blocks);
      if (opRes.version.trim().isNotEmpty) {
        opVersion = opRes.version;
      }

      if (tab == MovieBoxBffTab.shorts) {
        opHasMore = false;
        break;
      }

      opHasMore = opRes.hasMore;
      if (attempts == 1 &&
          !hasCache &&
          (accumulatedBanners.isNotEmpty || accumulatedBlocks.isNotEmpty)) {
        for (final block in accumulatedBlocks) {
          if (block is MultiTabRankingUiBlock && block.ranking.tabs.isNotEmpty) {
            final firstCatId = block.ranking.tabs.first.categoryId.trim();
            if (firstCatId.isNotEmpty) {
              _selectedRankingSubTabs.putIfAbsent(
                block.ranking.id,
                () => firstCatId,
              );
            }
          }
        }
        setState(() {
          _mobileTabStates[tab] = _mobileStateFor(tab).copyWith(
            banners: accumulatedBanners,
            blocks: accumulatedBlocks,
            operatingPageNum: opPageNum,
            operatingVersion: opVersion,
            operatingHasMore: opHasMore,
            sessionId: freshSessionId,
            isLoadingInitial: false,
            isLoadingMore: false,
            hasLoadedOnce: true,
            hasFailed: false,
          );
          _isMobileBffActive = true;
          _useMobileBffFallback = false;
          _isMovieBoxLoading = false;
        });
        _prefetchInitialBffImages(
          banners: accumulatedBanners,
          blocks: accumulatedBlocks,
        );
      }

      if (!opHasMore || accumulatedBlocks.length >= 3) {
        break;
      }
      opPageNum++;
    }

    for (final block in accumulatedBlocks) {
      if (block is MultiTabRankingUiBlock && block.ranking.tabs.isNotEmpty) {
        final firstCatId = block.ranking.tabs.first.categoryId.trim();
        if (firstCatId.isNotEmpty) {
          _selectedRankingSubTabs.putIfAbsent(
            block.ranking.id,
            () => firstCatId,
          );
        }
      }
    }

    var initialTrendingItems = const <MovieItem>[];
    var initialTrendingHasMore = true;
    var initialTrendingPage = 0;

    if (!hasCache &&
        (tab == MovieBoxBffTab.shorts || !opHasMore || !anyOperatingSucceeded)) {
      (List<MovieItem>, bool) trendingRes;
      try {
        trendingRes = tab == MovieBoxBffTab.shorts
            ? await MovieBoxBffService.fetchShortsMostTrending(
                page: 1,
                sessionId: freshSessionId,
                perPage: 12,
              )
            : await MovieBoxBffService.fetchTrendingV2(
                tab: tab,
                page: 1,
                sessionId: freshSessionId,
                perPage: 12,
              );
      } catch (_) {
        trendingRes = (const <MovieItem>[], false);
      }
      if (!mounted || _mobileLoadGen[tab] != gen) return;

      final (items, hasMore) = trendingRes;
      if (items.isNotEmpty) {
        initialTrendingItems = items;
        initialTrendingPage = 1;
        initialTrendingHasMore = hasMore;
      } else if (!anyOperatingSucceeded) {
        initialTrendingHasMore = false;
      }
    }

    if (!hasCache &&
        accumulatedBlocks.isEmpty &&
        initialTrendingHasMore &&
        initialTrendingItems.isNotEmpty) {
      (List<MovieItem>, bool) page2Res;
      try {
        page2Res = tab == MovieBoxBffTab.shorts
            ? await MovieBoxBffService.fetchShortsMostTrending(
                page: 2,
                sessionId: freshSessionId,
                perPage: 12,
              )
            : await MovieBoxBffService.fetchTrendingV2(
                tab: tab,
                page: 2,
                sessionId: freshSessionId,
                perPage: 12,
              );
      } catch (_) {
        page2Res = (const <MovieItem>[], false);
      }
      if (!mounted || _mobileLoadGen[tab] != gen) return;

      final (page2Items, page2HasMore) = page2Res;
      if (page2Items.isNotEmpty) {
        final existingKeys = initialTrendingItems
            .map((m) => m.id.trim().isNotEmpty ? m.id : m.title)
            .toSet();
        final uniquePage2 = page2Items
            .where((m) =>
                !existingKeys.contains(m.id.trim().isNotEmpty ? m.id : m.title))
            .toList();
        initialTrendingItems = [...initialTrendingItems, ...uniquePage2];
        initialTrendingPage = 2;
        initialTrendingHasMore = page2HasMore;
      }
    }

    final totalLoaded = accumulatedBanners.isNotEmpty ||
        accumulatedBlocks.isNotEmpty ||
        initialTrendingItems.isNotEmpty;

    if (!totalLoaded) {
      if (hasCache) {
        setState(() => _isMovieBoxLoading = false);
        return;
      }
      setState(() {
        _mobileTabStates[tab] = _mobileStateFor(tab).copyWith(
          isLoadingInitial: false,
          isLoadingMore: false,
          hasLoadedOnce: true,
          hasFailed: true,
          operatingHasMore: false,
          trendingHasMore: false,
        );
        _isMovieBoxLoading = false;
      });
      if (isInitialLaunch && tab == MovieBoxBffTab.home) {
        await _switchToClassicFallback();
      }
      return;
    }

    setState(() {
      final current = _mobileStateFor(tab);
      _mobileTabStates[tab] = current.copyWith(
        banners: accumulatedBanners,
        blocks: accumulatedBlocks,
        trendingItems: initialTrendingItems.isNotEmpty
            ? initialTrendingItems
            : current.trendingItems,
        operatingPageNum: opPageNum,
        operatingVersion: opVersion,
        operatingHasMore: opHasMore,
        trendingPageNum: initialTrendingPage > 0
            ? initialTrendingPage
            : current.trendingPageNum,
        trendingHasMore: initialTrendingItems.isNotEmpty
            ? initialTrendingHasMore
            : current.trendingHasMore,
        sessionId: freshSessionId,
        isLoadingInitial: false,
        isLoadingMore: false,
        hasLoadedOnce: true,
        hasFailed: false,
      );
      _isMobileBffActive = true;
      _useMobileBffFallback = false;
      _isMovieBoxLoading = false;
    });
    if (!hasCache) {
      _prefetchInitialBffImages(
        banners: accumulatedBanners,
        blocks: accumulatedBlocks,
        trendingItems: initialTrendingItems,
      );
    }
  }

  void _prefetchInitialBffImages({
    List<HeroBanner> banners = const [],
    List<MobileBffBlock> blocks = const [],
    List<MovieItem> trendingItems = const [],
  }) {
    if (!mounted) return;
    final seen = <String>{};

    void warm(String rawUrl, int memW, int maxDiskW) {
      final url = rawUrl.trim();
      if (url.isEmpty || !seen.add('$url@$memW@$maxDiskW')) return;
      unawaited(
        precacheImage(
          ResizeImage.resizeIfNeeded(
            memW,
            null,
            CachedNetworkImageProvider(
              url,
              headers: KukuTvApiService.imageHeadersForUrl(url),
            ),
          ),
          context,
          onError: (_, __) {},
        ),
      );
    }

    for (final b in banners.take(2)) {
      warm(b.backdropUrl.isNotEmpty ? b.backdropUrl : b.posterUrl, 720, 760);
      final poster = b.posterUrl.isNotEmpty ? b.posterUrl : b.backdropUrl;
      if (poster.isNotEmpty) warm(poster, 140, 160);
    }

    var warmedRows = 0;
    for (final block in blocks) {
      if (warmedRows >= 2) break;
      switch (block) {
        case MultiTabRankingUiBlock():
          final subjects = block.ranking.tabs.isNotEmpty
              ? block.ranking.tabs.first.subjects
                  .where((m) => m.corner.trim().toUpperCase() != 'LIVE')
                  .toList()
              : const <MovieItem>[];
          if (subjects.isNotEmpty) {
            warmedRows++;
            final isCompact = shouldUseCompactMovieBoxCards(
              hasDestination: block.ranking.hasAllDestination,
              totalCount: subjects.length,
              titledCount:
                  subjects.where((m) => m.title.trim().isNotEmpty).length,
            );
            final memW = isCompact ? 180 : 260;
            for (final m in subjects.take(4)) {
              warm(
                m.coverUrl.isNotEmpty ? m.coverUrl : m.backdropUrl,
                memW,
                memW + 20,
              );
            }
          }
        case CarouselSectionBlock():
          final sec = block.section;
          if (sec.type.trim().toUpperCase() == 'SPORT_LIVE') continue;
          final visibleItems = sec.items
              .where((m) =>
                  (m.coverUrl.trim().isNotEmpty ||
                      m.backdropUrl.trim().isNotEmpty) &&
                  m.corner.trim().toUpperCase() != 'LIVE')
              .toList();
          if (visibleItems.isNotEmpty) {
            warmedRows++;
            final isLand = sec.isLandscapeDetected;
            final isCompact = shouldUseCompactMovieBoxCards(
              hasDestination: sec.hasViewMoreDestination,
              totalCount: visibleItems.length,
              titledCount:
                  visibleItems.where((m) => m.title.trim().isNotEmpty).length,
            );
            final memW = isLand
                ? (isCompact ? 350 : 420)
                : (isCompact ? 180 : 260);
            for (final m in visibleItems.take(4)) {
              warm(
                isLand
                    ? (m.backdropUrl.isNotEmpty ? m.backdropUrl : m.coverUrl)
                    : (m.coverUrl.isNotEmpty ? m.coverUrl : m.backdropUrl),
                memW,
                memW + 20,
              );
            }
          }
        case CustomGridBlock():
          final visible = block.items
              .where((it) =>
                  it.imageUrl.trim().isNotEmpty &&
                  it.subject?.corner.trim().toUpperCase() != 'LIVE')
              .toList();
          if (visible.isNotEmpty) {
            warmedRows++;
            final dims = visible
                .where((it) => it.imageWidth > 0 && it.imageHeight > 0)
                .toList();
            final isLand = dims.isNotEmpty &&
                dims.where((it) => it.imageWidth > it.imageHeight).length * 2 >=
                    dims.length;
            final isCompact = shouldUseCompactMovieBoxCards(
              hasDestination: block.hasViewMoreDestination,
              totalCount: visible.length,
              titledCount:
                  visible.where((it) => it.title.trim().isNotEmpty).length,
            );
            final memW = isLand
                ? (isCompact ? 350 : 420)
                : (isCompact ? 180 : 260);
            for (final it in visible.take(4)) {
              warm(it.imageUrl, memW, memW + 20);
            }
          }
      }
    }

    if (blocks.isEmpty) {
      for (final m in trendingItems.take(6)) {
        warm(m.coverUrl.isNotEmpty ? m.coverUrl : m.backdropUrl, 260, 280);
      }
    }
  }

  Future<void> _loadMoreMobileTab([MovieBoxBffTab? targetTab]) async {
    final tab = targetTab ?? _activeMobileTab;
    final tabState = _mobileTabStates[tab];
    if (tabState == null ||
        tabState.isLoadingInitial ||
        tabState.isLoadingMore ||
        tabState.hasFailed) {
      return;
    }
    if (tab != MovieBoxBffTab.shorts && tabState.operatingHasMore) {
      await _loadMoreMobileOperating(tab, tabState);
    } else if (tabState.trendingHasMore) {
      await _loadMoreMobileTrending(tab, tabState);
    }
  }

  Future<void> _loadMoreMobileOperating(
    MovieBoxBffTab tab,
    MobileBffTabFeedState tabState,
  ) async {
    final gen = _mobileLoadGen[tab] ?? 0;
    setState(() {
      _mobileTabStates[tab] = tabState.copyWith(isLoadingMore: true);
    });

    var nextPage = tabState.operatingPageNum + 1;
    var currentVersion = tabState.operatingVersion;
    var currentBanners = tabState.banners;
    var currentBlocks = tabState.blocks;
    var stillHasMore = true;
    var addedBlocksCount = 0;
    var loopCount = 0;

    while (stillHasMore && loopCount < 3) {
      loopCount++;
      MobileBffOperatingPageResult res;
      try {
        res = await MovieBoxBffService.fetchTabOperatingPage(
          tab,
          pageNum: nextPage,
          version: currentVersion,
        );
      } catch (_) {
        res = const MobileBffOperatingPageResult();
      }
      if (!mounted || (_mobileLoadGen[tab] ?? 0) != gen) return;

      if (!res.isSuccess) {
        stillHasMore = false;
        break;
      }
      final beforeSize = currentBlocks.length;
      currentBanners = _mergeBanners(currentBanners, res.banners);
      currentBlocks = _mergeBlocks(currentBlocks, res.blocks);
      addedBlocksCount += (currentBlocks.length - beforeSize);
      if (res.version.trim().isNotEmpty) {
        currentVersion = res.version;
      }
      stillHasMore = res.hasMore;
      if (addedBlocksCount > 0 || !stillHasMore) {
        break;
      }
      nextPage++;
    }

    for (final block in currentBlocks) {
      if (block is MultiTabRankingUiBlock && block.ranking.tabs.isNotEmpty) {
        final firstId = block.ranking.tabs.first.categoryId.trim();
        if (firstId.isNotEmpty) {
          _selectedRankingSubTabs.putIfAbsent(block.ranking.id, () => firstId);
        }
      }
    }

    var trendingItems = tabState.trendingItems;
    var trendingPage = tabState.trendingPageNum;
    var trendingHasMore = tabState.trendingHasMore;

    if (!stillHasMore && addedBlocksCount == 0 && trendingHasMore) {
      final nextTPage = trendingPage + 1;
      (List<MovieItem>, bool) tRes;
      try {
        tRes = await MovieBoxBffService.fetchTrendingV2(
          tab: tab,
          page: nextTPage,
          sessionId: tabState.sessionId,
          perPage: 12,
        );
      } catch (_) {
        tRes = (const <MovieItem>[], false);
      }
      if (!mounted || (_mobileLoadGen[tab] ?? 0) != gen) return;

      final (items, tHasMore) = tRes;
      final existingKeys = trendingItems
          .map((m) => m.id.trim().isNotEmpty ? m.id : m.title)
          .toSet();
      final unique = items
          .where((m) =>
              !existingKeys.contains(m.id.trim().isNotEmpty ? m.id : m.title))
          .toList();
      trendingItems = [...trendingItems, ...unique];
      trendingPage = nextTPage;
      trendingHasMore = tHasMore && items.isNotEmpty;
    }

    final prevBlockCount = tabState.blocks.length;
    final prevTrendingCount = tabState.trendingItems.length;
    setState(() {
      _mobileTabStates[tab] = _mobileStateFor(tab).copyWith(
        banners: currentBanners,
        blocks: currentBlocks,
        trendingItems: trendingItems,
        operatingPageNum: nextPage,
        operatingVersion: currentVersion,
        operatingHasMore: stillHasMore,
        trendingPageNum: trendingPage,
        trendingHasMore: trendingHasMore,
        isLoadingMore: false,
      );
    });
    _prefetchInitialBffImages(
      blocks: currentBlocks.skip(prevBlockCount).toList(),
      trendingItems: trendingItems.skip(prevTrendingCount).toList(),
    );
  }

  Future<void> _loadMoreMobileTrending(
    MovieBoxBffTab tab,
    MobileBffTabFeedState tabState,
  ) async {
    final gen = _mobileLoadGen[tab] ?? 0;
    setState(() {
      _mobileTabStates[tab] = tabState.copyWith(isLoadingMore: true);
    });

    final nextPage = tabState.trendingPageNum + 1;
    (List<MovieItem>, bool) res;
    try {
      res = tab == MovieBoxBffTab.shorts
          ? await MovieBoxBffService.fetchShortsMostTrending(
              page: nextPage,
              sessionId: tabState.sessionId,
              perPage: 8,
            )
          : await MovieBoxBffService.fetchTrendingV2(
              tab: tab,
              page: nextPage,
              sessionId: tabState.sessionId,
              perPage: 12,
            );
    } catch (_) {
      res = (const <MovieItem>[], false);
    }
    if (!mounted || (_mobileLoadGen[tab] ?? 0) != gen) return;

    final (items, hasMore) = res;
    final prevTrendingCount = tabState.trendingItems.length;
    setState(() {
      final current = _mobileStateFor(tab);
      final existingKeys = current.trendingItems
          .map((m) => m.id.trim().isNotEmpty ? m.id : m.title)
          .toSet();
      final unique = items
          .where((m) =>
              !existingKeys.contains(m.id.trim().isNotEmpty ? m.id : m.title))
          .toList();
      _mobileTabStates[tab] = current.copyWith(
        trendingItems: [...current.trendingItems, ...unique],
        trendingPageNum: nextPage,
        trendingHasMore: hasMore && items.isNotEmpty,
        isLoadingMore: false,
      );
    });
    final updatedTrending = _mobileStateFor(tab).trendingItems;
    if (updatedTrending.length > prevTrendingCount) {
      _prefetchInitialBffImages(
        trendingItems: updatedTrending.skip(prevTrendingCount).toList(),
      );
    }
  }

  Future<void> _selectInlineRankingSubTab(
    String rankingBlockId,
    String categoryId,
    List<MovieItem> preloadedSubjects,
  ) async {
    setState(() {
      _selectedRankingSubTabs[rankingBlockId] = categoryId;
    });
    if (preloadedSubjects.isNotEmpty || categoryId.trim().isEmpty) return;
    final cacheKey = '${rankingBlockId}_$categoryId';
    if (_inlineRankingCache.containsKey(cacheKey) ||
        _inlineRankingLoadingKeys.contains(cacheKey)) {
      return;
    }

    setState(() => _inlineRankingLoadingKeys.add(cacheKey));
    final isShortTab = _activeMobileTab == MovieBoxBffTab.shorts;
    List<MovieItem> loadedItems = const [];
    try {
      final rankMultiItems =
          await MovieBoxBffService.fetchOperatingRankListMulti(
        opId: rankingBlockId,
        categoryId: categoryId,
        isShortTab: isShortTab,
      );
      if (rankMultiItems.isNotEmpty) {
        loadedItems = rankMultiItems;
      } else {
        final genreRes = await MovieBoxBffService.fetchGenreTop(
          categoryType: categoryId,
          page: 1,
          perPage: 12,
        );
        loadedItems = genreRes.items;
      }
    } catch (_) {
      loadedItems = const [];
    }
    if (!mounted) return;
    setState(() {
      if (loadedItems.isNotEmpty) {
        _inlineRankingCache[cacheKey] = loadedItems;
      }
      _inlineRankingLoadingKeys.remove(cacheKey);
    });
    if (loadedItems.isNotEmpty) {
      final blocks = _mobileTabStates[_activeMobileTab]?.blocks ?? const [];
      var isCompact = false;
      for (final b in blocks) {
        if (b is MultiTabRankingUiBlock && b.ranking.id == rankingBlockId) {
          isCompact = shouldUseCompactMovieBoxCards(
            hasDestination: b.ranking.hasAllDestination,
            totalCount: loadedItems.length,
            titledCount:
                loadedItems.where((m) => m.title.trim().isNotEmpty).length,
          );
          break;
        }
      }
      final memW = isCompact ? 180 : 260;
      for (final m in loadedItems.take(8)) {
        final url = (m.coverUrl.isNotEmpty ? m.coverUrl : m.backdropUrl).trim();
        if (url.isNotEmpty) {
          unawaited(
            precacheImage(
              ResizeImage.resizeIfNeeded(
                memW,
                null,
                CachedNetworkImageProvider(
                  url,
                  headers: KukuTvApiService.imageHeadersForUrl(url),
                ),
              ),
              context,
              onError: (_, __) {},
            ),
          );
        }
      }
    }
  }

  void _openMobileDeepLink(
    String rawDeepLink, {
    String fallbackTitle = '',
    String? fallbackTabId,
    String fallbackRankingListId = '',
    String fallbackGenreTopId = '',
  }) {
    final route = MovieBoxDeepLinkParser.parse(
      rawDeepLink,
      fallbackTitle: fallbackTitle,
      fallbackTabId: fallbackTabId ?? _activeMobileTab.operatingTabId,
      fallbackRankingListId: fallbackRankingListId,
      fallbackGenreTopId: fallbackGenreTopId,
    );
    switch (route) {
      case RankAllDeepLinkRoute():
        Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => MobileRankingScreen(
              tabId: route.tabId,
              rankingListId: route.rankingListId,
              initialCategoryType: route.categoryType,
              title: route.title,
            ),
          ),
        );
      case HomeCategoryDeepLinkRoute():
        Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => MobileCategoryScreen(
              categoryType: route.categoryType,
              title: route.title,
            ),
          ),
        );
      case StaffProfileDeepLinkRoute():
        Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => MobileStaffProfileScreen(
              staffId: route.staffId,
              initialName: route.name,
            ),
          ),
        );
      case MovieDetailDeepLinkRoute():
        final target = MovieItem(
          id: route.subjectId,
          title: fallbackTitle.trim().isNotEmpty ? fallbackTitle : 'Details',
          detailPath: route.detailPath,
          deepLink: rawDeepLink,
          isShort: route.subjectType == 7,
          subjectType: route.subjectType > 0 ? route.subjectType : 1,
        );
        _openPlayerScreen(target);
      case null:
        if (fallbackTitle.trim().isNotEmpty) {
          _openSearchScreen(initialQuery: fallbackTitle.trim());
        }
    }
  }

  Future<void> _loadLookrHome() async {
    setState(() {
      _isLookrLoading = true;
      _lookrPage = 1;
    });
    final (items, hasMore) = await LookrApiService.fetchRecommend(
      tag: _selectedLookrCategory.tagName,
      subTag: _selectedLookrSubTag?.tagName ?? '',
      opId: _selectedLookrSubTag?.opId ?? '0',
      page: 1,
    );
    if (!mounted) return;
    setState(() {
      _lookrItems = items;
      _lookrHasMore = hasMore;
      _isLookrLoading = false;
    });
  }

  Future<void> _loadMoreLookr() async {
    if (_isLookrLoadingMore || !_lookrHasMore) return;
    setState(() => _isLookrLoadingMore = true);
    final nextPage = _lookrPage + 1;
    final (items, hasMore) = await LookrApiService.fetchRecommend(
      tag: _selectedLookrCategory.tagName,
      subTag: _selectedLookrSubTag?.tagName ?? '',
      opId: _selectedLookrSubTag?.opId ?? '0',
      page: nextPage,
    );
    if (!mounted) return;
    setState(() {
      final existing = _lookrItems.map((e) => e.id).toSet();
      _lookrItems = [
        ..._lookrItems,
        ...items.where((e) => !existing.contains(e.id)),
      ];
      _lookrPage = nextPage;
      _lookrHasMore = hasMore;
      _isLookrLoadingMore = false;
    });
  }

  Future<void> _loadStoryTvHome({bool forceRefresh = false}) async {
    setState(() {
      _isStoryTvLoading = forceRefresh ||
          (_storyTvHeroItems.isEmpty &&
              _storyTvSections.isEmpty &&
              _storyTvTrendingEntries.isEmpty);
      _storyTvPage = 0;
    });
    final startedLangId = StoryTvApiService.activeLanguageId;
    final langsFuture = _storyTvLanguages.isEmpty
        ? StoryTvApiService.fetchLanguages(forceRefresh: forceRefresh)
        : Future.value(_storyTvLanguages);
    final feedFuture = StoryTvApiService.fetchHomepageFeed(
      forceRefresh: forceRefresh,
    );

    final langs = await langsFuture;
    if (!mounted) return;
    var languageChanged = false;
    if (_storyTvLanguages.isEmpty && langs.isNotEmpty) {
      _storyTvLanguages = langs;
      _selectedStoryTvLang ??= langs.firstWhere(
        (l) => l.langId == 2 || l.isPreSelected,
        orElse: () => langs.first,
      );
      if (StoryTvApiService.activeLanguageId != _selectedStoryTvLang!.langId) {
        StoryTvApiService.activeLanguageId = _selectedStoryTvLang!.langId;
        languageChanged = _selectedStoryTvLang!.langId != startedLangId;
      }
    }

    final feed = languageChanged
        ? await StoryTvApiService.fetchHomepageFeed(forceRefresh: true)
        : await feedFuture;
    if (!mounted) return;

    final seen = <String>{};
    final flattened = <MovieItem>[];
    void addAllUnique(Iterable<MovieItem> items) {
      for (final m in items) {
        if (seen.add(m.id)) flattened.add(m);
      }
    }

    addAllUnique(feed.heroItems);
    for (final s in feed.sections) {
      addAllUnique(s.items);
    }
    for (final e in feed.trendingEntries) {
      switch (e) {
        case StoryTvSingleShowEntry(:final movie):
          addAllUnique([movie]);
        case StoryTvCollectionRowEntry(:final items):
          addAllUnique(items);
      }
    }

    setState(() {
      _storyTvItems = flattened;
      _storyTvHeroItems = feed.heroItems;
      _storyTvSections = feed.sections;
      _storyTvTrendingSectionId = feed.trendingSectionId;
      _storyTvTrendingEntries = feed.trendingEntries;
      _storyTvIsFallbackMode = feed.isFallbackExplore;
      _storyTvHasMore = feed.trendingHasMore;
      _isStoryTvLoading = false;
    });
  }

  Future<void> _loadMoreStoryTv() async {
    if (_isStoryTvLoading || _isStoryTvLoadingMore || !_storyTvHasMore) return;
    setState(() => _isStoryTvLoadingMore = true);
    final nextPage = _storyTvPage + 1;

    if (_storyTvIsFallbackMode || _storyTvTrendingSectionId.isEmpty) {
      final (items, hasMore) = await StoryTvApiService.fetchExploreShows(
        page: nextPage,
      );
      if (!mounted) return;
      setState(() {
        final existing = _storyTvItems.map((e) => e.id).toSet();
        final fresh = items.where((e) => !existing.contains(e.id)).toList();
        _storyTvItems = [..._storyTvItems, ...fresh];
        _storyTvTrendingEntries = [
          ..._storyTvTrendingEntries,
          ...fresh.map(StoryTvSingleShowEntry.new),
        ];
        _storyTvPage = nextPage;
        _storyTvHasMore = hasMore && items.isNotEmpty;
        _isStoryTvLoadingMore = false;
      });
      return;
    }

    final (entries, hasMore) = await StoryTvApiService.fetchMixedGridPage(
      _storyTvTrendingSectionId,
      page: nextPage,
      size: 20,
    );
    if (!mounted) return;
    setState(() {
      final existingShowIds = _storyTvTrendingEntries
          .whereType<StoryTvSingleShowEntry>()
          .map((e) => e.movie.id)
          .toSet();
      final existingColIds = _storyTvTrendingEntries
          .whereType<StoryTvCollectionRowEntry>()
          .map((e) => e.id)
          .toSet();
      final filteredEntries = <StoryTvMixedEntry>[];
      final extraFlat = <MovieItem>[];
      for (final e in entries) {
        switch (e) {
          case StoryTvSingleShowEntry(:final movie):
            if (!existingShowIds.contains(movie.id)) {
              existingShowIds.add(movie.id);
              filteredEntries.add(e);
              extraFlat.add(movie);
            }
          case StoryTvCollectionRowEntry(:final id, :final items):
            if (!existingColIds.contains(id) && items.isNotEmpty) {
              existingColIds.add(id);
              filteredEntries.add(e);
              extraFlat.addAll(items);
            }
        }
      }
      final flatSeen = _storyTvItems.map((e) => e.id).toSet();
      _storyTvItems = [
        ..._storyTvItems,
        ...extraFlat.where((e) => flatSeen.add(e.id)),
      ];
      _storyTvTrendingEntries = [..._storyTvTrendingEntries, ...filteredEntries];
      _storyTvPage = nextPage;
      _storyTvHasMore = hasMore && entries.isNotEmpty;
      _isStoryTvLoadingMore = false;
    });
  }

  Future<void> _loadFreeReelsHome() async {
    setState(() => _isFreeReelsLoading = true);
    final (items, cursor) = await FreeReelsApiService.fetchHomeTab();
    if (!mounted) return;
    setState(() {
      _freeReelsItems = items;
      _freeReelsCursor = cursor;
      _freeReelsHasMore = cursor != null && cursor.isNotEmpty;
      _isFreeReelsLoading = false;
    });
  }

  Future<void> _loadMoreFreeReels() async {
    if (_isFreeReelsLoadingMore ||
        !_freeReelsHasMore ||
        _freeReelsCursor == null) {
      return;
    }
    setState(() => _isFreeReelsLoadingMore = true);
    final (items, nextCursor, hasMore) =
        await FreeReelsApiService.fetchFeed(nextCursor: _freeReelsCursor!);
    if (!mounted) return;
    setState(() {
      final existing = _freeReelsItems.map((e) => e.id).toSet();
      _freeReelsItems = [
        ..._freeReelsItems,
        ...items.where((e) => !existing.contains(e.id)),
      ];
      _freeReelsCursor = nextCursor;
      _freeReelsHasMore = hasMore && nextCursor != null;
      _isFreeReelsLoadingMore = false;
    });
  }

  Future<void> _loadSaavnHome({bool forceRefresh = false}) async {
    setState(() => _isSaavnLoading = true);
    final data = await JioSaavnApiService.fetchHomeFeed(
      forceRefresh: forceRefresh,
      onPartial: (partial) {
        if (!mounted || partial.isEmpty) return;
        setState(() {
          _saavnData = partial;
          _isSaavnLoading = false;
        });
      },
    );
    if (!mounted) return;
    setState(() {
      _saavnData = data;
      _isSaavnLoading = false;
    });
  }

  void _switchServer(AppServer server) {
    if (_activeServer == server) return;
    MusicPlaybackController.instance.stopAndDismiss();
    setState(() => _activeServer = server);
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }

    switch (server) {
      case AppServer.server1:
        final homeState = _mobileStateFor(MovieBoxBffTab.home);
        if (_useMobileBffFallback) {
          if (_movieBoxFeed.sections.isEmpty &&
              _movieBoxFeed.heroBanners.isEmpty) {
            _loadClassicMovieBoxFallback();
          }
        } else if (!homeState.hasLoadedOnce && !homeState.isLoadingInitial) {
          _loadMovieBoxHome();
        }
      case AppServer.server3:
        if (_lookrItems.isEmpty) _loadLookrHome();
      case AppServer.server4:
        if (_storyTvItems.isEmpty) _loadStoryTvHome();
      case AppServer.server5:
        if (_freeReelsItems.isEmpty) _loadFreeReelsHome();
      case AppServer.server6:
        if (_saavnData.isEmpty) _loadSaavnHome();
      case AppServer.server7:
        if (_kukuTvHeroItems.isEmpty &&
            _kukuTvSections.isEmpty &&
            _kukuTvItems.isEmpty) {
          _loadKukuTvHome(forceRefresh: true);
        }
    }
  }

  Future<void> _loadKukuTvHome({
    String? tabSlug,
    bool forceRefresh = false,
  }) async {
    final targetTab = (tabSlug ?? _selectedKukuTvTabSlug).trim().isNotEmpty
        ? (tabSlug ?? _selectedKukuTvTabSlug).trim()
        : 'popular';
    final gen = ++_kukuTvLoadGen;
    setState(() {
      _selectedKukuTvTabSlug = targetTab;
      _selectedKukuTvFilterUri = null;
      _isKukuTvLoading = true;
      _isKukuTvLoadingMore = false;
      if (forceRefresh || tabSlug != null) {
        _kukuTvHeroItems = [];
        _kukuTvSections = [];
        _kukuTvItems = [];
        _kukuTvFilters = [];
        _kukuTvHasMore = false;
      }
    });

    try {
      final feed = await KukuTvApiService.fetchHomepageFeed(
        tabSlug: targetTab,
        page: 1,
        forceRefresh: forceRefresh,
      ).timeout(const Duration(seconds: 18));
      if (!mounted || gen != _kukuTvLoadGen) return;
      setState(() {
        if (feed.tabs.isNotEmpty) {
          _kukuTvTabs = feed.tabs;
        }
        _kukuTvFilters = feed.filters;
        _kukuTvHeroItems = feed.heroItems;
        _kukuTvSections = feed.sections;
        _kukuTvItems = feed.gridShows;
        _kukuTvPage = feed.nextPageNum;
        _kukuTvHasMore = feed.hasMore;
        _isKukuTvLoading = false;
      });
    } catch (_) {
      if (!mounted || gen != _kukuTvLoadGen) return;
      setState(() => _isKukuTvLoading = false);
    }
  }

  void _selectKukuTvTab(KukuTvTab tab) {
    if (tab.slug == _selectedKukuTvTabSlug && _selectedKukuTvFilterUri == null) {
      return;
    }
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }
    _loadKukuTvHome(tabSlug: tab.slug);
  }

  Future<void> _selectKukuTvFilter(KukuTvGenreFilter? filter) async {
    if (filter == null) {
      if (_selectedKukuTvFilterUri == null) return;
      if (_scrollController.hasClients) {
        _scrollController.jumpTo(0);
      }
      await _loadKukuTvHome(tabSlug: _selectedKukuTvTabSlug);
      return;
    }
    if (_selectedKukuTvFilterUri == filter.uri) return;
    final gen = ++_kukuTvLoadGen;
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }
    setState(() {
      _selectedKukuTvFilterUri = filter.uri;
      _isKukuTvLoading = true;
      _isKukuTvLoadingMore = false;
      _kukuTvItems = [];
      _kukuTvHasMore = false;
    });
    try {
      final (fetched, hasMore) = await KukuTvApiService.fetchMoreShows(
        filter.uri,
        page: 1,
      ).timeout(const Duration(seconds: 10));
      if (!mounted ||
          gen != _kukuTvLoadGen ||
          _selectedKukuTvFilterUri != filter.uri) {
        return;
      }
      setState(() {
        _kukuTvItems = fetched;
        _kukuTvPage = 2;
        _kukuTvHasMore = hasMore && fetched.length >= 10;
        _isKukuTvLoading = false;
      });
    } catch (_) {
      if (!mounted || gen != _kukuTvLoadGen) return;
      setState(() => _isKukuTvLoading = false);
    }
  }

  Future<void> _loadMoreKukuTv() async {
    if (_isKukuTvLoading || _isKukuTvLoadingMore || !_kukuTvHasMore) return;
    final gen = _kukuTvLoadGen;
    final reqTab = _selectedKukuTvTabSlug;
    final reqFilter = _selectedKukuTvFilterUri;
    final nextPage = _kukuTvPage;

    setState(() => _isKukuTvLoadingMore = true);
    try {
      if (reqFilter != null && reqFilter.trim().isNotEmpty) {
        final (fetched, hasMore) = await KukuTvApiService.fetchMoreShows(
          reqFilter,
          page: nextPage,
        ).timeout(const Duration(seconds: 10));
        if (!mounted ||
            gen != _kukuTvLoadGen ||
            reqFilter != _selectedKukuTvFilterUri) {
          return;
        }
        setState(() {
          final existing = _kukuTvItems.map((e) => e.id).toSet();
          final unique =
              fetched.where((e) => !existing.contains(e.id)).toList();
          if (unique.isNotEmpty) {
            _kukuTvItems = [..._kukuTvItems, ...unique];
          }
          _kukuTvPage = nextPage + 1;
          _kukuTvHasMore = hasMore && fetched.isNotEmpty && unique.isNotEmpty;
          _isKukuTvLoadingMore = false;
        });
      } else {
        final feed = await KukuTvApiService.fetchHomepageFeed(
          tabSlug: reqTab,
          page: nextPage,
        ).timeout(const Duration(seconds: 10));
        if (!mounted ||
            gen != _kukuTvLoadGen ||
            reqTab != _selectedKukuTvTabSlug ||
            _selectedKukuTvFilterUri != null) {
          return;
        }
        setState(() {
          final existing = _kukuTvItems.map((e) => e.id).toSet();
          final unique =
              feed.gridShows.where((e) => !existing.contains(e.id)).toList();
          if (unique.isNotEmpty) {
            _kukuTvItems = [..._kukuTvItems, ...unique];
          }
          _kukuTvPage = feed.nextPageNum > nextPage
              ? feed.nextPageNum
              : nextPage + 1;
          _kukuTvHasMore = feed.hasMore && unique.isNotEmpty;
          _isKukuTvLoadingMore = false;
        });
      }
    } catch (_) {
      if (!mounted || gen != _kukuTvLoadGen) return;
      setState(() => _isKukuTvLoadingMore = false);
    }
  }

  void _openViewMoreScreen(CategorySection section) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => ViewMoreScreen(
          section: section,
          server: _activeServer,
          accentColor: _activeServer.accentColor,
        ),
      ),
    );
  }

  void _openPlayerScreen(
    MovieItem movie, {
    List<MovieItem> playlist = const [],
  }) {
    final idx = playlist.indexWhere((m) => m.id == movie.id);
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => PlayerDetailScreen(
          movie: movie,
          server: _activeServer,
          playlist: playlist,
          initialPlaylistIndex: idx >= 0 ? idx : 0,
        ),
      ),
    );
  }

  void _openBanner(HeroBanner banner) {
    final fallbackTabId = banner.tabId.trim().isNotEmpty
        ? banner.tabId.trim()
        : _activeMobileTab.operatingTabId;
    final movie = banner.toMovieItem();

    switch (banner.contentType) {
      case HeroBannerContentType.rankingList:
        if (banner.rankingListId.trim().isNotEmpty ||
            banner.categoryType.trim().isNotEmpty) {
          Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => MobileRankingScreen(
                tabId: fallbackTabId,
                rankingListId: banner.rankingListId.trim(),
                initialCategoryType: banner.categoryType.trim(),
                title: banner.title.trim().isNotEmpty
                    ? banner.title.trim()
                    : 'Rankings',
              ),
            ),
          );
          return;
        }
        if (banner.deepLink.trim().isNotEmpty) {
          _openMobileDeepLink(
            banner.deepLink,
            fallbackTitle: banner.title,
            fallbackTabId: fallbackTabId,
            fallbackRankingListId: banner.rankingListId,
            fallbackGenreTopId: banner.categoryType,
          );
          return;
        }

      case HeroBannerContentType.categoryGrid:
        if (banner.categoryType.trim().isNotEmpty) {
          Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => MobileCategoryScreen(
                categoryType: banner.categoryType.trim(),
                title: banner.title.trim().isNotEmpty
                    ? banner.title.trim()
                    : 'Collection',
              ),
            ),
          );
          return;
        }
        if (banner.deepLink.trim().isNotEmpty) {
          _openMobileDeepLink(
            banner.deepLink,
            fallbackTitle: banner.title,
            fallbackTabId: fallbackTabId,
            fallbackRankingListId: banner.rankingListId,
            fallbackGenreTopId: banner.categoryType,
          );
          return;
        }
        if (banner.embeddedSubjects.isNotEmpty) {
          _openViewMoreScreen(
            CategorySection(
              id: 'hero_${banner.id}',
              title: banner.title.trim().isNotEmpty
                  ? banner.title.trim()
                  : 'Featured Collection',
              type: 'CUSTOM_COLLECTION',
              items: banner.embeddedSubjects,
            ),
          );
          return;
        }
        if (banner.title.trim().isNotEmpty) {
          _openSearchScreen(initialQuery: banner.title.trim());
          return;
        }

      case HeroBannerContentType.starProfile:
        if (banner.staffId.trim().isNotEmpty) {
          Navigator.of(context).push(
            MaterialPageRoute<void>(
              builder: (_) => MobileStaffProfileScreen(
                staffId: banner.staffId.trim(),
                initialName: banner.title.trim().isNotEmpty
                    ? banner.title.trim()
                    : 'Star Profile',
                initialAvatarUrl: banner.posterUrl.trim().isNotEmpty
                    ? banner.posterUrl.trim()
                    : banner.backdropUrl.trim(),
              ),
            ),
          );
          return;
        }
        if (banner.deepLink.trim().isNotEmpty) {
          _openMobileDeepLink(
            banner.deepLink,
            fallbackTitle: banner.title,
            fallbackTabId: fallbackTabId,
          );
          return;
        }

      case HeroBannerContentType.subjectList:
        if (banner.embeddedSubjects.length == 1) {
          _openPlayerScreen(banner.embeddedSubjects.first);
          return;
        }
        if (banner.embeddedSubjects.isNotEmpty) {
          _openViewMoreScreen(
            CategorySection(
              id: 'hero_${banner.id}',
              title: banner.title.trim().isNotEmpty
                  ? banner.title.trim()
                  : 'Featured Collection',
              type: 'CUSTOM_COLLECTION',
              items: banner.embeddedSubjects,
            ),
          );
          return;
        }

      case HeroBannerContentType.shorts:
      case HeroBannerContentType.movie:
      case HeroBannerContentType.series:
      case HeroBannerContentType.music:
        _openPlayerScreen(movie);
        return;

      case HeroBannerContentType.unknown:
        if (banner.deepLink.trim().isNotEmpty) {
          final parsed = MovieBoxDeepLinkParser.parse(
            banner.deepLink,
            fallbackTitle: banner.title,
            fallbackTabId: fallbackTabId,
            fallbackRankingListId: banner.rankingListId,
            fallbackGenreTopId: banner.categoryType,
          );
          if (parsed != null) {
            _openMobileDeepLink(
              banner.deepLink,
              fallbackTitle: banner.title,
              fallbackTabId: fallbackTabId,
              fallbackRankingListId: banner.rankingListId,
              fallbackGenreTopId: banner.categoryType,
            );
            return;
          }
        }
        if (banner.subjectId.trim().isNotEmpty ||
            banner.detailPath.trim().isNotEmpty) {
          _openPlayerScreen(movie);
          return;
        }
        if (banner.embeddedSubjects.isNotEmpty) {
          _openViewMoreScreen(
            CategorySection(
              id: 'hero_${banner.id}',
              title: banner.title.trim().isNotEmpty
                  ? banner.title.trim()
                  : 'Featured Collection',
              type: 'CUSTOM_COLLECTION',
              items: banner.embeddedSubjects,
            ),
          );
          return;
        }
        if (banner.title.trim().isNotEmpty) {
          _openSearchScreen(initialQuery: banner.title.trim());
          return;
        }
    }

    if (banner.deepLink.trim().isNotEmpty) {
      _openMobileDeepLink(
        banner.deepLink,
        fallbackTitle: banner.title,
        fallbackTabId: fallbackTabId,
        fallbackRankingListId: banner.rankingListId,
        fallbackGenreTopId: banner.categoryType,
      );
    } else if (banner.subjectId.trim().isNotEmpty ||
        banner.detailPath.trim().isNotEmpty) {
      _openPlayerScreen(movie);
    } else if (banner.title.trim().isNotEmpty) {
      _openSearchScreen(initialQuery: banner.title.trim());
    }
  }

  void _openSearchScreen({String initialQuery = ''}) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => SearchScreen(
          initialServer: _activeServer,
          initialQuery: initialQuery,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle(
        statusBarColor: clay.canvas,
        statusBarIconBrightness:
            clay.isDark ? Brightness.light : Brightness.dark,
        statusBarBrightness: clay.isDark ? Brightness.dark : Brightness.light,
        systemNavigationBarColor: clay.canvas,
        systemNavigationBarIconBrightness:
            clay.isDark ? Brightness.light : Brightness.dark,
      ),
      child: ListenableBuilder(
        listenable: MusicPlaybackController.instance,
        builder: (context, child) {
          final shouldMinimizeOnBack = _activeServer == AppServer.server6 &&
              MusicPlaybackController.instance.isActive;
          return PopScope(
            canPop: !shouldMinimizeOnBack,
            onPopInvokedWithResult: (didPop, _) {
              if (!didPop && shouldMinimizeOnBack) {
                DeviceControlsBridge.instance.moveTaskToBack();
              }
            },
            child: child!,
          );
        },
        child: Scaffold(
          backgroundColor: clay.canvas,
          body: SafeArea(
            top: true,
            bottom: true,
            child: Stack(
              fit: StackFit.expand,
              children: [
                AnimatedSwitcher(
                  duration: const Duration(milliseconds: 220),
                  switchInCurve: Curves.easeOutCubic,
                  switchOutCurve: Curves.easeInCubic,
                  child: KeyedSubtree(
                    key: ValueKey(_activeServer),
                    child: _buildActiveServerBody(context, clay),
                  ),
                ),
                Positioned(
                  left: 0,
                  right: 0,
                  bottom: 10,
                  child: Center(
                    child: _buildClayFloatingBottomNav(context, clay),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildClayFloatingBottomNav(BuildContext context, ClayColors clay) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(28),
        color: clay.surfaceElevated.withValues(alpha: 0.94),
        border: Border.all(color: clay.specularBorder, width: 1),
      ),
      child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              ClayIconButton(
                icon: Icons.search_rounded,
                tooltip: 'Search',
                size: 38,
                onTap: _openSearchScreen,
              ),
              const SizedBox(width: 6),
              ClayIconButton(
                icon: Icons.history_rounded,
                tooltip: 'Watch History',
                size: 38,
                onTap: () {
                  Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => const WatchHistoryScreen(),
                    ),
                  );
                },
              ),
              const SizedBox(width: 8),
              Tooltip(
                message: 'Switch Server',
                child: ClayTapScale(
                  onTap: () => showClayServerBottomSheet(
                    context,
                    activeServer: _activeServer,
                    onSelectServer: _switchServer,
                  ),
                  pressedScale: 0.90,
                  child: SizedBox(
                    width: 48,
                    height: 48,
                    child: Center(
                      child: ClayServerBadgeIcon(
                        server: _activeServer,
                        size: 46,
                        circular: true,
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 8),
              ClayIconButton(
                icon: Icons.download_rounded,
                tooltip: 'Downloads',
                size: 38,
                onTap: () {
                  Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => const DownloadsScreen(),
                    ),
                  );
                },
              ),
              const SizedBox(width: 6),
              ClayIconButton(
                icon: widget.isDarkMode
                    ? Icons.light_mode_rounded
                    : Icons.dark_mode_rounded,
                tooltip: 'Toggle Theme',
                size: 38,
                iconColor:
                    widget.isDarkMode ? ClayPalette.gold : ClayPalette.purple,
                onTap: () => widget.onToggleTheme?.call(),
              ),
            ],
          ),
    );
  }

  Widget _buildActiveServerBody(BuildContext context, ClayColors clay) {
    switch (_activeServer) {
      case AppServer.server1:
        return _buildMovieBoxView(context, clay);
      case AppServer.server3:
        return _buildLookrView(context, clay);
      case AppServer.server4:
        return _buildStoryTvView(context, clay);
      case AppServer.server5:
        return _buildFreeReelsView(context, clay);
      case AppServer.server6:
        return _buildSaavnView(context, clay);
      case AppServer.server7:
        return _buildKukuTvView(context, clay);
    }
  }

  Widget _buildSaavnView(BuildContext context, ClayColors clay) {
    if (_isSaavnLoading && _saavnData.isEmpty) {
      return CustomScrollView(
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          _buildGridSkeletonSliver(),
        ],
      );
    }

    if (_saavnData.isEmpty) {
      return RefreshIndicator(
        color: ClayPalette.emerald,
        backgroundColor: clay.surfaceElevated,
        onRefresh: _loadSaavnHome,
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(24, 24, 24, 110),
          children: [
            const SizedBox(height: 80),
            ClayContainer(
              radius: 20,
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Icon(
                    Icons.music_off_rounded,
                    size: 42,
                    color: ClayPalette.emerald,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Could not reach JioSaavn right now',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 15.5,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 16),
                  ClayPillChip(
                    label: 'Retry',
                    icon: Icons.refresh_rounded,
                    selected: true,
                    accentColor: ClayPalette.emerald,
                    onTap: _loadSaavnHome,
                  ),
                ],
              ),
            ),
          ],
        ),
      );
    }

    final saavnSections = <({String title, List<MovieItem> items})>[
      if (_saavnData.trendingNow.isNotEmpty)
        (
          title: 'Trending Now',
          items: _saavnData.trendingNow.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.editorialPicks.isNotEmpty)
        (
          title: 'Editorial Picks',
          items: _saavnData.editorialPicks.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.newReleasesPopHindi.isNotEmpty)
        (
          title: 'New Releases: Pop Hindi',
          items: _saavnData.newReleasesPopHindi
              .map((e) => e.toMovieItem())
              .toList(),
        ),
      if (_saavnData.newTrendingAlbums.isNotEmpty)
        (
          title: 'New & Trending Albums',
          items:
              _saavnData.newTrendingAlbums.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.popHindiAlbums.isNotEmpty)
        (
          title: 'Pop Hindi Albums',
          items: _saavnData.popHindiAlbums.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.topCharts.isNotEmpty)
        (
          title: 'Top Charts',
          items: _saavnData.topCharts.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.genresAndMoods.isNotEmpty)
        (
          title: 'Genres & Moods',
          items: _saavnData.genresAndMoods.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.topArtists.isNotEmpty)
        (
          title: 'Top Artists',
          items: _saavnData.topArtists.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.freeHits.isNotEmpty)
        (
          title: 'Free Hits',
          items: _saavnData.freeHits.map((e) => e.toMovieItem()).toList(),
        ),
      if (_saavnData.bestOf90s.isNotEmpty)
        (
          title: 'Best of 90s',
          items: _saavnData.bestOf90s.map((e) => e.toMovieItem()).toList(),
        ),
    ];

    return RefreshIndicator(
      color: ClayPalette.emerald,
      backgroundColor: clay.surfaceElevated,
      onRefresh: () => _loadSaavnHome(forceRefresh: true),
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 2)),
          for (var idx = 0; idx < saavnSections.length; idx++) ...[
            SliverToBoxAdapter(
              child: ClaySectionHeader(
                title: saavnSections[idx].title,
                padding: idx == 0
                    ? const EdgeInsets.fromLTRB(16, 6, 16, 10)
                    : const EdgeInsets.fromLTRB(16, 14, 16, 10),
                onViewMoreTap: () => _openViewMoreScreen(
                  CategorySection(
                    id: 'saavn_${saavnSections[idx].title.toLowerCase()}',
                    title: saavnSections[idx].title,
                    type: 'MUSIC',
                    items: saavnSections[idx].items,
                  ),
                ),
              ),
            ),
            ClayMovieSliverGrid(
              items: saavnSections[idx].items,
              onMovieTap: (movie) =>
                  _openSaavnMovie(movie, saavnSections[idx].items),
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 108)),
        ],
      ),
    );
  }

  void _openSaavnMovie(MovieItem movie, List<MovieItem> sectionItems) {
    final media = movie.saavnMediaItem;
    final directTrack = movie.saavnTrack;
    if (directTrack != null ||
        (media != null && media.type == SaavnMediaType.song)) {
      final playableTracks = <SaavnSongTrack>[];
      var initialIndex = 0;
      SaavnSongTrack? tappedTrack;
      for (final m in sectionItems) {
        SaavnSongTrack? track = m.saavnTrack;
        if (track == null &&
            m.saavnMediaItem != null &&
            m.saavnMediaItem!.type == SaavnMediaType.song &&
            m.saavnMediaItem!.encryptedMediaUrl.isNotEmpty) {
          final decrypted = JioSaavnApiService.decryptMediaUrl(
                m.saavnMediaItem!.encryptedMediaUrl,
              ) ??
              '';
          if (decrypted.isNotEmpty || m.saavnMediaItem!.id.isNotEmpty) {
            track = SaavnSongTrack(
              id: m.saavnMediaItem!.id,
              title: m.saavnMediaItem!.title,
              artist: m.saavnMediaItem!.subtitle,
              durationSec: m.saavnMediaItem!.durationSec,
              imageUrl: m.saavnMediaItem!.imageUrl,
              encryptedMediaUrl: m.saavnMediaItem!.encryptedMediaUrl,
              streamUrl: decrypted,
              language: m.saavnMediaItem!.language,
            );
          }
        }
        if (track != null &&
            (track.streamUrl.isNotEmpty || track.id.isNotEmpty)) {
          if (m.id == movie.id) {
            initialIndex = playableTracks.length;
            tappedTrack = track;
          }
          playableTracks.add(track);
        }
      }
      final useResolvedMedia =
          (tappedTrack == null || tappedTrack.streamUrl.isEmpty) &&
              media != null;
      if (!useResolvedMedia && playableTracks.isEmpty && media == null) {
        return;
      }
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => (!useResolvedMedia && playableTracks.isNotEmpty)
              ? MusicPlayerScreen(
                  initialTracks: playableTracks,
                  initialIndex: initialIndex,
                )
              : MusicPlayerScreen(mediaItem: media),
        ),
      );
      return;
    }

    if (media != null) {
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => SaavnCollectionScreen(mediaItem: media),
        ),
      );
    }
  }

  Widget _buildMovieBoxView(BuildContext context, ClayColors clay) {
    final tabState = _mobileStateFor(_activeMobileTab);
    final showMobileBffUi = !_useMobileBffFallback &&
        (_isMobileBffActive ||
            tabState.isLoadingInitial ||
            tabState.hasLoadedOnce);

    if (showMobileBffUi) {
      return _buildMobileBffMovieBoxView(context, clay, tabState);
    }

    final sections = _movieBoxFeed.sections;
    final hasAnyData =
        sections.isNotEmpty || _movieBoxFeed.heroBanners.isNotEmpty;

    if (_isMovieBoxLoading && !hasAnyData) {
      return _buildClaySkeleton();
    }

    if (!hasAnyData) {
      return RefreshIndicator(
        color: ClayPalette.movieBoxRed,
        backgroundColor: clay.surfaceElevated,
        onRefresh: () => _refreshMobileBffTab(MovieBoxBffTab.home),
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(24, 24, 24, 110),
          children: [
            const SizedBox(height: 80),
            ClayContainer(
              radius: 20,
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Icon(
                    Icons.cloud_off_rounded,
                    size: 42,
                    color: ClayPalette.movieBoxRed,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Could not load MovieBox catalog',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 15.5,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Check your internet connection and tap retry.',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textSecondary,
                      fontSize: 12.5,
                    ),
                  ),
                  const SizedBox(height: 16),
                  ClayPillChip(
                    label: 'Retry',
                    icon: Icons.refresh_rounded,
                    selected: true,
                    accentColor: ClayPalette.movieBoxRed,
                    onTap: () => _loadMovieBoxHome(forceRefresh: true),
                  ),
                ],
              ),
            ),
          ],
        ),
      );
    }

    return RefreshIndicator(
      color: ClayPalette.movieBoxRed,
      backgroundColor: clay.surfaceElevated,
      onRefresh: () => _refreshMobileBffTab(MovieBoxBffTab.home),
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 950,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          if (_movieBoxFeed.heroBanners.isNotEmpty)
            SliverToBoxAdapter(
              child: ClayHeroCarousel(
                banners: _movieBoxFeed.heroBanners,
                onBannerTap: _openBanner,
                onPlayTap: _openBanner,
              ),
            )
          else
            const SliverToBoxAdapter(child: SizedBox(height: 8)),
          for (final sec in sections)
            SliverToBoxAdapter(
              child: ClayMovieRow(
                section: sec,
                isLandscape: sec.isLandscapeDetected,
                compactCards: false,
                onMovieTap: (movie) =>
                    _openPlayerScreen(movie, playlist: sec.items),
                onViewMoreTap: _openViewMoreScreen,
              ),
            ),
          const SliverToBoxAdapter(child: SizedBox(height: 108)),
        ],
      ),
    );
  }

  Widget _buildMobileBffMovieBoxView(
    BuildContext context,
    ClayColors clay,
    MobileBffTabFeedState tabState,
  ) {
    final hasAnyTabContent = tabState.banners.isNotEmpty ||
        tabState.blocks.isNotEmpty ||
        tabState.trendingItems.isNotEmpty;

    final visibleTrending = tabState.trendingItems
        .where((m) =>
            m.coverUrl.trim().isNotEmpty || m.backdropUrl.trim().isNotEmpty)
        .toList();
    final isShortsFeed = _activeMobileTab == MovieBoxBffTab.shorts;
    final trendingTitle = isShortsFeed ? 'Most Trending Shorts' : 'Trending';
    final trendingType =
        isShortsFeed ? 'MOBILE_SHORTS_TRENDING' : 'MOBILE_TRENDING';
    final stillHasMore =
        (!isShortsFeed && tabState.operatingHasMore) || tabState.trendingHasMore;

    return Column(
      children: [
        ClayMobileTabSwitcher(
          activeTab: _activeMobileTab,
          onSelectTab: _selectMobileTab,
        ),
        Expanded(
          child: (tabState.isLoadingInitial && !hasAnyTabContent)
              ? _buildClaySkeleton()
              : (tabState.hasFailed && !hasAnyTabContent)
                  ? RefreshIndicator(
                      color: ClayPalette.movieBoxRed,
                      backgroundColor: clay.surfaceElevated,
                      onRefresh: () => _refreshMobileBffTab(_activeMobileTab),
                      child: ListView(
                        physics: const AlwaysScrollableScrollPhysics(),
                        padding: const EdgeInsets.fromLTRB(24, 24, 24, 110),
                        children: [
                          const SizedBox(height: 64),
                          ClayContainer(
                            radius: 20,
                            padding: const EdgeInsets.all(24),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                const Icon(
                                  Icons.cloud_off_rounded,
                                  size: 42,
                                  color: ClayPalette.movieBoxRed,
                                ),
                                const SizedBox(height: 12),
                                Text(
                                  'Couldn\'t load ${_activeMobileTab.label}',
                                  textAlign: TextAlign.center,
                                  style: TextStyle(
                                    color: clay.textPrimary,
                                    fontSize: 15.5,
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                                const SizedBox(height: 6),
                                Text(
                                  'Check your connection or switch to the classic feed.',
                                  textAlign: TextAlign.center,
                                  style: TextStyle(
                                    color: clay.textSecondary,
                                    fontSize: 12.5,
                                  ),
                                ),
                                const SizedBox(height: 16),
                                Wrap(
                                  alignment: WrapAlignment.center,
                                  spacing: 10,
                                  runSpacing: 10,
                                  children: [
                                    ClayPillChip(
                                      label: 'Retry',
                                      icon: Icons.refresh_rounded,
                                      selected: true,
                                      accentColor: ClayPalette.movieBoxRed,
                                      onTap: () =>
                                          _refreshMobileBffTab(_activeMobileTab),
                                    ),
                                    ClayPillChip(
                                      label: 'Classic Feed',
                                      selected: false,
                                      accentColor: ClayPalette.movieBoxRed,
                                      onTap: _switchToClassicFallback,
                                    ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    )
                  : RefreshIndicator(
                      color: ClayPalette.movieBoxRed,
                      backgroundColor: clay.surfaceElevated,
                      onRefresh: () => _refreshMobileBffTab(_activeMobileTab),
                      child: CustomScrollView(
                        controller: _scrollController,
                        cacheExtent: 950,
                        physics: const AlwaysScrollableScrollPhysics(),
                        slivers: [
                          if (tabState.banners.isNotEmpty)
                            SliverToBoxAdapter(
                              child: ClayHeroCarousel(
                                key: ValueKey('mobile_hero_${_activeMobileTab.id}'),
                                banners: tabState.banners,
                                onBannerTap: _openBanner,
                                onPlayTap: _openBanner,
                              ),
                            )
                          else
                            const SliverToBoxAdapter(
                              child: SizedBox(height: 6),
                            ),
                          for (final block in tabState.blocks)
                            _buildMobileBffBlockSliver(block),
                          if (visibleTrending.isNotEmpty) ...[
                            SliverToBoxAdapter(
                              child: ClaySectionHeader(
                                title: trendingTitle,
                                onViewMoreTap: () => _openViewMoreScreen(
                                  CategorySection(
                                    id: 'mobile_trending_${_activeMobileTab.id}',
                                    title: trendingTitle,
                                    type: trendingType,
                                    items: visibleTrending,
                                    genreTopId: _activeMobileTab.trendingTabId,
                                  ),
                                ),
                              ),
                            ),
                            ClayMovieSliverGrid(
                              items: visibleTrending,
                              compactColumns: false,
                              onMovieTap: (movie) => _openPlayerScreen(
                                movie,
                                playlist: visibleTrending,
                              ),
                            ),
                          ],
                          if (tabState.isLoadingMore || stillHasMore)
                            ClayGridLoadMoreSliver(
                              isLoadingMore: tabState.isLoadingMore,
                              hasMore: stillHasMore,
                              onLoadMore: _loadMoreMobileTab,
                            ),
                          const SliverToBoxAdapter(child: SizedBox(height: 108)),
                        ],
                      ),
                    ),
        ),
      ],
    );
  }

  Widget _buildMobileBffBlockSliver(MobileBffBlock block) {
    switch (block) {
      case MultiTabRankingUiBlock():
        final ranking = block.ranking;
        final activeSubCatId = _selectedRankingSubTabs[ranking.id] ??
            (ranking.tabs.isNotEmpty ? ranking.tabs.first.categoryId : '');
        final activeSubTab = ranking.tabs.cast<MultiTabRankingSubTab?>().firstWhere(
              (t) => t?.categoryId == activeSubCatId,
              orElse: () =>
                  ranking.tabs.isNotEmpty ? ranking.tabs.first : null,
            );
        final cacheKey = '${ranking.id}_$activeSubCatId';
        final rawItems =
            (activeSubTab != null && activeSubTab.subjects.isNotEmpty)
                ? activeSubTab.subjects
                : (_inlineRankingCache[cacheKey] ?? const <MovieItem>[]);
        final resolvedItems = rawItems
            .where((m) => m.corner.trim().toUpperCase() != 'LIVE')
            .toList();
        final titleSample = resolvedItems.isNotEmpty
            ? resolvedItems
            : (ranking.tabs.isNotEmpty
                ? ranking.tabs.first.subjects
                    .where((m) => m.corner.trim().toUpperCase() != 'LIVE')
                    .toList()
                : const <MovieItem>[]);
        final useCompactCards = shouldUseCompactMovieBoxCards(
          hasDestination: ranking.hasAllDestination,
          totalCount: titleSample.length,
          titledCount:
              titleSample.where((m) => m.title.trim().isNotEmpty).length,
        );
        final isLoadingSubTab =
            _inlineRankingLoadingKeys.contains(cacheKey) &&
                resolvedItems.isEmpty;

        return SliverToBoxAdapter(
          child: ClayMultiTabRankingSection(
            ranking: ranking,
            activeCategoryId: activeSubCatId,
            items: resolvedItems,
            isLoadingSubTab: isLoadingSubTab,
            compactCards: useCompactCards,
            onSelectSubTab: (subTab) => _selectInlineRankingSubTab(
              ranking.id,
              subTab.categoryId,
              subTab.subjects,
            ),
            onAllTap: () => _openMobileDeepLink(
              ranking.deepLink,
              fallbackTitle: ranking.title,
              fallbackTabId: ranking.tabId.trim().isNotEmpty
                  ? ranking.tabId
                  : _activeMobileTab.operatingTabId,
              fallbackRankingListId: ranking.rankingListId,
            ),
            onMovieTap: (movie) => _openPlayerScreen(
              movie,
              playlist: resolvedItems,
            ),
          ),
        );

      case CarouselSectionBlock():
        final rawSection = block.section;
        if (rawSection.type.trim().toUpperCase() == 'SPORT_LIVE') {
          return const SliverToBoxAdapter(child: SizedBox.shrink());
        }
        final visibleItems = rawSection.items
            .where((m) =>
                (m.coverUrl.trim().isNotEmpty ||
                    m.backdropUrl.trim().isNotEmpty) &&
                m.corner.trim().toUpperCase() != 'LIVE')
            .toList();
        if (visibleItems.isEmpty) {
          return const SliverToBoxAdapter(child: SizedBox.shrink());
        }
        final section = CategorySection(
          id: rawSection.id,
          title: rawSection.title,
          type: rawSection.type,
          items: visibleItems,
          genreTopId: rawSection.genreTopId,
          detailPath: rawSection.detailPath,
          opId: rawSection.opId,
          deepLink: rawSection.deepLink,
          rankingListId: rawSection.rankingListId,
        );
        final isLandscape = section.isLandscapeDetected;
        final useCompactCards = shouldUseCompactMovieBoxCards(
          hasDestination: section.hasViewMoreDestination,
          totalCount: visibleItems.length,
          titledCount:
              visibleItems.where((m) => m.title.trim().isNotEmpty).length,
        );
        return SliverToBoxAdapter(
          child: ClayMovieRow(
            section: section,
            isLandscape: isLandscape,
            compactCards: useCompactCards,
            onMovieTap: (movie) =>
                _openPlayerScreen(movie, playlist: visibleItems),
            onViewMoreTap: section.hasViewMoreDestination
                ? (clickedSection) {
                    _openMobileDeepLink(
                      clickedSection.deepLink,
                      fallbackTitle: clickedSection.title,
                      fallbackTabId: _activeMobileTab.operatingTabId,
                      fallbackRankingListId: clickedSection.rankingListId,
                      fallbackGenreTopId: clickedSection.genreTopId,
                    );
                  }
                : null,
          ),
        );

      case CustomGridBlock():
        final visibleItems = block.items
            .where((it) =>
                it.imageUrl.trim().isNotEmpty &&
                it.subject?.corner.trim().toUpperCase() != 'LIVE')
            .toList();
        if (visibleItems.isEmpty) {
          return const SliverToBoxAdapter(child: SizedBox.shrink());
        }
        final filteredBlock = CustomGridBlock(
          blockId: block.blockId,
          title: block.title,
          deepLink: block.deepLink,
          rowCount: block.rowCount,
          items: visibleItems,
        );
        final playableItems = visibleItems
            .map((e) => e.subject)
            .whereType<MovieItem>()
            .toList();
        final useCompactCards = shouldUseCompactMovieBoxCards(
          hasDestination: filteredBlock.hasViewMoreDestination,
          totalCount: visibleItems.length,
          titledCount:
              visibleItems.where((it) => it.title.trim().isNotEmpty).length,
        );
        return SliverToBoxAdapter(
          child: ClayCustomCollectionRow(
            block: filteredBlock,
            compactCards: useCompactCards,
            onViewMoreTap: filteredBlock.hasViewMoreDestination
                ? () {
                    _openMobileDeepLink(
                      filteredBlock.deepLink,
                      fallbackTitle: filteredBlock.title,
                      fallbackTabId: _activeMobileTab.operatingTabId,
                    );
                  }
                : null,
            onItemTap: (item) {
              final subj = item.subject;
              if (subj != null &&
                  (subj.id.trim().isNotEmpty ||
                      subj.detailPath.trim().isNotEmpty)) {
                _openPlayerScreen(
                  subj,
                  playlist: playableItems.isNotEmpty ? playableItems : [subj],
                );
              } else if (item.deepLink.trim().isNotEmpty) {
                _openMobileDeepLink(
                  item.deepLink,
                  fallbackTitle: item.title.trim().isNotEmpty
                      ? item.title
                      : filteredBlock.title,
                  fallbackTabId: _activeMobileTab.operatingTabId,
                );
              }
            },
          ),
        );
    }
  }

  Widget _buildLookrView(BuildContext context, ClayColors clay) {
    final sectionTitle = _selectedLookrSubTag?.tagDisplayName ??
        _selectedLookrCategory.tagDisplayName;

    return RefreshIndicator(
      color: ClayPalette.cyan,
      backgroundColor: clay.surfaceElevated,
      onRefresh: _loadLookrHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
              child: Row(
                children: [
                  for (var i = 0; i < LookrApiService.categories.length; i++) ...[
                    if (i > 0) const SizedBox(width: 8),
                    Expanded(
                      child: ClayPillChip(
                        label: LookrApiService.categories[i].tagDisplayName,
                        selected: LookrApiService.categories[i].tagName ==
                            _selectedLookrCategory.tagName,
                        accentColor: ClayPalette.cyan,
                        borderRadius: 10,
                        expand: true,
                        onTap: () {
                          final cat = LookrApiService.categories[i];
                          setState(() {
                            _selectedLookrCategory = cat;
                            _selectedLookrSubTag = cat.subTags.isNotEmpty
                                ? cat.subTags.first
                                : null;
                          });
                          _loadLookrHome();
                        },
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          if (_selectedLookrCategory.subTags.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 46,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  itemCount: _selectedLookrCategory.subTags.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (context, i) {
                    final sub = _selectedLookrCategory.subTags[i];
                    final selected =
                        sub.tagName == _selectedLookrSubTag?.tagName;
                    return ClayPillChip(
                      label: sub.tagDisplayName,
                      selected: selected,
                      accentColor: ClayPalette.purple,
                      borderRadius: 10,
                      onTap: () {
                        setState(() => _selectedLookrSubTag = sub);
                        _loadLookrHome();
                      },
                    );
                  },
                ),
              ),
            ),
          if (_isLookrLoading && _lookrItems.isEmpty)
            _buildGridSkeletonSliver()
          else if (_lookrItems.isEmpty)
            _buildServerEmptyRetrySliver(
              clay,
              icon: Icons.movie_filter_rounded,
              accentColor: ClayPalette.cyan,
              message: 'Could not load Lookr titles right now.',
              onRetry: _loadLookrHome,
            )
          else ...[
            SliverToBoxAdapter(
              child: ClaySectionHeader(title: sectionTitle),
            ),
            ClayMovieSliverGrid(
              items: _lookrItems,
              onMovieTap: (m) => _openPlayerScreen(m, playlist: _lookrItems),
            ),
            ClayGridLoadMoreSliver(
              isLoadingMore: _isLookrLoadingMore,
              hasMore: _lookrHasMore,
              accentColor: ClayPalette.cyan,
              onLoadMore: _loadMoreLookr,
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
      ),
    );
  }

  List<Widget> _buildStoryTvMixedSlivers() {
    final entries = _storyTvTrendingEntries.isNotEmpty
        ? _storyTvTrendingEntries
        : _storyTvItems.map(StoryTvSingleShowEntry.new).toList();
    if (entries.isEmpty) return const [];

    final slivers = <Widget>[
      const SliverToBoxAdapter(
        child: ClaySectionHeader(title: 'All Dramas'),
      ),
    ];

    final pendingGridItems = <MovieItem>[];
    void flushGrid() {
      if (pendingGridItems.isEmpty) return;
      final chunk = List<MovieItem>.of(pendingGridItems);
      pendingGridItems.clear();
      slivers.add(
        ClayMovieSliverGrid(
          items: chunk,
          onMovieTap: (m) => _openPlayerScreen(m, playlist: _storyTvItems),
        ),
      );
    }

    for (final entry in entries) {
      switch (entry) {
        case StoryTvSingleShowEntry(:final movie):
          pendingGridItems.add(movie);
        case StoryTvCollectionRowEntry(:final id, :final title, :final items):
          flushGrid();
          if (items.isNotEmpty) {
            final sec = CategorySection(
              id: 'storytv_inline_$id',
              title: title,
              type: 'STORYTV_INLINE',
              items: items,
            );
            slivers.add(
              SliverToBoxAdapter(
                child: ClayMovieRow(
                  section: sec,
                  isLandscape: false,
                  compactCards: false,
                  onMovieTap: (m) => _openPlayerScreen(m, playlist: items),
                  onViewMoreTap: null,
                ),
              ),
            );
          }
      }
    }
    flushGrid();
    return slivers;
  }

  Widget _buildStoryTvView(BuildContext context, ClayColors clay) {
    final heroItems = _storyTvHeroItems.isNotEmpty
        ? _storyTvHeroItems
        : _storyTvItems.take(7).toList();
    final hasAnyContent = heroItems.isNotEmpty ||
        _storyTvSections.isNotEmpty ||
        _storyTvTrendingEntries.isNotEmpty ||
        _storyTvItems.isNotEmpty;

    return RefreshIndicator(
      color: ClayPalette.rose,
      backgroundColor: clay.surfaceElevated,
      onRefresh: () => _loadStoryTvHome(forceRefresh: true),
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          if (_storyTvLanguages.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 48,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  itemCount: _storyTvLanguages.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (context, i) {
                    final lang = _storyTvLanguages[i];
                    final selected =
                        lang.langId == _selectedStoryTvLang?.langId;
                    return ClayPillChip(
                      label: lang.title,
                      selected: selected,
                      accentColor: ClayPalette.rose,
                      borderRadius: 6,
                      onTap: () async {
                        setState(() {
                          _selectedStoryTvLang = lang;
                          _storyTvItems = [];
                          _storyTvHeroItems = [];
                          _storyTvSections = [];
                          _storyTvTrendingEntries = [];
                        });
                        await StoryTvApiService.selectLanguage(lang.langId);
                        _loadStoryTvHome(forceRefresh: true);
                      },
                    );
                  },
                ),
              ),
            ),
          if (_isStoryTvLoading && !hasAnyContent)
            _buildGridSkeletonSliver()
          else ...[
            if (heroItems.isNotEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.only(top: 6, bottom: 8),
                  child: ClayShortsHeroCarousel(
                    items: heroItems,
                    onItemTap: (m) =>
                        _openPlayerScreen(m, playlist: _storyTvItems),
                  ),
                ),
              ),
            for (final sec in _storyTvSections)
              if (sec.items.isNotEmpty)
                SliverToBoxAdapter(
                  child: ClayMovieRow(
                    section: sec,
                    isLandscape: false,
                    compactCards: false,
                    onMovieTap: (m) =>
                        _openPlayerScreen(m, playlist: sec.items),
                    onViewMoreTap: sec.hasViewMoreDestination
                        ? _openViewMoreScreen
                        : null,
                  ),
                ),
            if (!hasAnyContent)
              _buildServerEmptyRetrySliver(
                clay,
                icon: Icons.live_tv_rounded,
                accentColor: ClayPalette.rose,
                message: 'Story TV dramas are taking a moment to wake up.',
                onRetry: () => _loadStoryTvHome(forceRefresh: true),
              )
            else ...[
              ..._buildStoryTvMixedSlivers(),
              ClayGridLoadMoreSliver(
                isLoadingMore: _isStoryTvLoadingMore,
                hasMore: _storyTvHasMore,
                accentColor: ClayPalette.rose,
                onLoadMore: _loadMoreStoryTv,
              ),
            ],
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
      ),
    );
  }

  Widget _buildFreeReelsView(BuildContext context, ClayColors clay) {
    if (_isFreeReelsLoading && _freeReelsItems.isEmpty) {
      return CustomScrollView(
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          _buildGridSkeletonSliver(),
        ],
      );
    }

    final heroItems = _freeReelsItems.take(7).toList();

    return RefreshIndicator(
      color: ClayPalette.purple,
      backgroundColor: clay.surfaceElevated,
      onRefresh: _loadFreeReelsHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          if (_freeReelsItems.isEmpty)
            _buildServerEmptyRetrySliver(
              clay,
              icon: Icons.bolt_rounded,
              accentColor: ClayPalette.purple,
              message: 'Could not load FreeReels dramas right now.',
              onRetry: _loadFreeReelsHome,
            )
          else ...[
            if (heroItems.isNotEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.only(top: 4, bottom: 2),
                  child: ClayShortsHeroCarousel(
                    items: heroItems,
                    onItemTap: (m) =>
                        _openPlayerScreen(m, playlist: _freeReelsItems),
                  ),
                ),
              ),
            const SliverToBoxAdapter(
              child: ClaySectionHeader(title: 'FreeReels Short Dramas'),
            ),
            ClayMovieSliverGrid(
              items: _freeReelsItems,
              onMovieTap: (m) =>
                  _openPlayerScreen(m, playlist: _freeReelsItems),
            ),
            ClayGridLoadMoreSliver(
              isLoadingMore: _isFreeReelsLoadingMore,
              hasMore: _freeReelsHasMore,
              accentColor: ClayPalette.purple,
              onLoadMore: _loadMoreFreeReels,
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
      ),
    );
  }

  Widget _buildKukuTvView(BuildContext context, ClayColors clay) {
    const accent = ClayPalette.kukuOrange;
    final hasFilter = _selectedKukuTvFilterUri != null &&
        _selectedKukuTvFilterUri!.trim().isNotEmpty;
    final resolvedHero = hasFilter ? const <MovieItem>[] : _kukuTvHeroItems;
    final nonEmptySections = hasFilter
        ? const <CategorySection>[]
        : _kukuTvSections.where((s) => s.items.isNotEmpty).toList();
    final filteredGridItems = _kukuTvItems
        .where((m) => m.coverUrl.isNotEmpty || m.backdropUrl.isNotEmpty)
        .toList();
    final hasAnyContent = resolvedHero.isNotEmpty ||
        nonEmptySections.isNotEmpty ||
        filteredGridItems.isNotEmpty;

    final fullPlaylist = <MovieItem>[];
    final seenIds = <String>{};
    for (final m in [
      ..._kukuTvHeroItems,
      for (final sec in _kukuTvSections)
        if (sec.type != 'KUKUTV_GENRE_CARDS') ...sec.items,
      ..._kukuTvItems,
    ]) {
      if (seenIds.add(m.id)) fullPlaylist.add(m);
    }

    final hasHomeDefaultFilter = _kukuTvFilters
        .any((f) => f.uri.toLowerCase().contains('/home/all'));
    final gridTitle = _kukuTvFilters
            .where((f) => f.uri == _selectedKukuTvFilterUri)
            .firstOrNull
            ?.title ??
        (_selectedKukuTvTabSlug == 'ranking'
            ? 'Top Ranked Dramas'
            : 'All KukuTV Dramas');

    void openKukuShow(MovieItem clicked, List<MovieItem> playlist) {
      unawaited(KukuTvApiService.prefetchEpisodePage(clicked.detailPath.isNotEmpty ? clicked.detailPath : clicked.id));
      _openPlayerScreen(clicked, playlist: playlist);
    }

    return RefreshIndicator(
      color: accent,
      backgroundColor: clay.surfaceElevated,
      onRefresh: () => _loadKukuTvHome(
        tabSlug: _selectedKukuTvTabSlug,
        forceRefresh: true,
      ),
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          if (_kukuTvTabs.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 48,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  itemCount: _kukuTvTabs.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, idx) {
                    final tab = _kukuTvTabs[idx];
                    return ClayPillChip(
                      label: tab.title,
                      selected: tab.slug == _selectedKukuTvTabSlug,
                      accentColor: accent,
                      borderRadius: 6,
                      onTap: () => _selectKukuTvTab(tab),
                    );
                  },
                ),
              ),
            ),
          if (_kukuTvFilters.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 44,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 2),
                  itemCount:
                      _kukuTvFilters.length + (hasHomeDefaultFilter ? 0 : 1),
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, idx) {
                    if (!hasHomeDefaultFilter && idx == 0) {
                      return ClayPillChip(
                        label: 'All',
                        selected: !hasFilter,
                        accentColor: accent,
                        borderRadius: 6,
                        onTap: () => _selectKukuTvFilter(null),
                      );
                    }
                    final fIdx = hasHomeDefaultFilter ? idx : idx - 1;
                    final filter = _kukuTvFilters[fIdx];
                    final isDefaultFilter =
                        filter.uri.toLowerCase().contains('/home/all');
                    final isSelected = isDefaultFilter
                        ? (!hasFilter || _selectedKukuTvFilterUri == filter.uri)
                        : _selectedKukuTvFilterUri == filter.uri;
                    return ClayPillChip(
                      label: filter.title,
                      selected: isSelected,
                      accentColor: accent,
                      borderRadius: 6,
                      onTap: () => _selectKukuTvFilter(
                        (isDefaultFilter || isSelected) ? null : filter,
                      ),
                    );
                  },
                ),
              ),
            ),
          if (_isKukuTvLoading && !hasAnyContent)
            _buildGridSkeletonSliver()
          else if (!hasAnyContent)
            _buildServerEmptyRetrySliver(
              clay,
              icon: Icons.local_fire_department_rounded,
              accentColor: accent,
              message: 'Could not load KukuTV dramas right now.',
              onRetry: () => _loadKukuTvHome(
                tabSlug: _selectedKukuTvTabSlug,
                forceRefresh: true,
              ),
            )
          else ...[
            if (resolvedHero.isNotEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.only(top: 6, bottom: 8),
                  child: ClayShortsHeroCarousel(
                    items: resolvedHero,
                    onItemTap: (m) => openKukuShow(m, fullPlaylist),
                  ),
                ),
              ),
            for (final section in nonEmptySections)
              if (section.type == 'KUKUTV_GENRE_CARDS')
                SliverToBoxAdapter(
                  child: _buildKukuTvUnknownCardsSection(section),
                )
              else
                SliverToBoxAdapter(
                  child: ClayMovieRow(
                    section: section,
                    isLandscape: false,
                    compactCards: false,
                    onMovieTap: (m) => openKukuShow(m, section.items),
                    onViewMoreTap: section.genreTopId.trim().isNotEmpty
                        ? _openViewMoreScreen
                        : null,
                  ),
                ),
            if (filteredGridItems.isNotEmpty) ...[
              SliverToBoxAdapter(
                child: ClaySectionHeader(title: gridTitle),
              ),
              ClayMovieSliverGrid(
                items: filteredGridItems,
                onMovieTap: (m) => openKukuShow(m, fullPlaylist),
              ),
            ],
            ClayGridLoadMoreSliver(
              isLoadingMore: _isKukuTvLoadingMore,
              hasMore: _kukuTvHasMore,
              accentColor: accent,
              onLoadMore: _loadMoreKukuTv,
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
      ),
    );
  }

  Widget _buildKukuTvUnknownCardsSection(CategorySection section) {
    final lowerTitle = section.title.toLowerCase();
    final lowerDetail = section.detailPath.toLowerCase();
    final lowerId = section.id.toLowerCase();
    final isLanguageRow = lowerTitle.contains('language') ||
        lowerDetail.contains('language') ||
        lowerId.contains('language');
    final cardWidth = isLanguageRow ? 172.0 : 188.0;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (section.title.trim().isNotEmpty)
          ClaySectionHeader(
            title: section.title,
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
          ),
        SizedBox(
          height: 84,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            itemCount: section.items.length,
            separatorBuilder: (_, __) => const SizedBox(width: 12),
            itemBuilder: (_, idx) {
              final card = section.items[idx];
              return _KukuTvUnknownCard(
                movie: card,
                isLanguageCard: isLanguageRow,
                cardWidth: cardWidth,
                cardHeight: 68,
                onTap: () {
                  final label = card.genre.trim().isNotEmpty
                      ? card.genre.trim()
                      : (card.description.trim().isNotEmpty
                          ? card.description.trim()
                          : section.title);
                  _openViewMoreScreen(
                    CategorySection(
                      id: card.id,
                      title: label,
                      type: 'KUKUTV_SECTION',
                      items: const [],
                      genreTopId: card.detailPath,
                      detailPath: card.id,
                    ),
                  );
                },
              );
            },
          ),
        ),
      ],
    );
  }

  Widget _buildServerEmptyRetrySliver(
    ClayColors clay, {
    required IconData icon,
    required Color accentColor,
    required String message,
    required VoidCallback onRetry,
  }) {
    return SliverFillRemaining(
      hasScrollBody: false,
      child: Center(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 28, vertical: 32),
          child: ClayContainer(
            radius: 22,
            depth: 0.78,
            color: clay.surfaceElevated,
            padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 26),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 42, color: accentColor),
                const SizedBox(height: 12),
                Text(
                  message,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                    color: clay.textPrimary,
                    fontSize: 14.5,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 16),
                ClayPillChip(
                  label: 'Retry',
                  selected: true,
                  accentColor: accentColor,
                  borderRadius: 12,
                  onTap: onRetry,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildClaySkeleton() {
    return CustomScrollView(
      slivers: [
        const SliverToBoxAdapter(
          child: AspectRatio(
            aspectRatio: 16 / 11.2,
            child: ClayShimmerBox(radius: 0),
          ),
        ),
        const SliverToBoxAdapter(
          child: Padding(
            padding: EdgeInsets.fromLTRB(16, 16, 16, 10),
            child: ClayShimmerBox(width: 160, height: 22, radius: 6),
          ),
        ),
        _buildGridSkeletonSliver(),
      ],
    );
  }

  Widget _buildGridSkeletonSliver() {
    return SliverPadding(
      padding: const EdgeInsets.all(14),
      sliver: SliverGrid(
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 3,
          mainAxisSpacing: 12,
          crossAxisSpacing: 10,
          childAspectRatio: 0.58,
        ),
        delegate: SliverChildBuilderDelegate(
          (_, __) => const ClayShimmerBox(radius: 6),
          childCount: 9,
        ),
      ),
    );
  }
}

class _KukuTvUnknownCard extends StatefulWidget {
  const _KukuTvUnknownCard({
    required this.movie,
    required this.isLanguageCard,
    required this.onTap,
    this.cardWidth = 188,
    this.cardHeight = 68,
  });

  final MovieItem movie;
  final bool isLanguageCard;
  final VoidCallback onTap;
  final double cardWidth;
  final double cardHeight;

  @override
  State<_KukuTvUnknownCard> createState() => _KukuTvUnknownCardState();
}

class _KukuTvUnknownCardState extends State<_KukuTvUnknownCard> {
  bool _useFallbackUrl = false;
  int _retryAttempt = 0;
  Timer? _retryTimer;

  static const Map<String, ({Color start, Color end, String glyph})>
      _languageStyles = {
    'hindi': (
      start: Color(0xFF81419B),
      end: Color(0xFFB88AD0),
      glyph: 'हि',
    ),
    'english': (
      start: Color(0xFFBA3D3B),
      end: Color(0xFFE08684),
      glyph: 'En',
    ),
    'telugu': (
      start: Color(0xFF2C31BA),
      end: Color(0xFF7C80E0),
      glyph: 'తె',
    ),
    'bangla': (
      start: Color(0xFF327E5B),
      end: Color(0xFF7CB89B),
      glyph: 'বা',
    ),
    'bengali': (
      start: Color(0xFF327E5B),
      end: Color(0xFF7CB89B),
      glyph: 'বা',
    ),
    'tamil': (
      start: Color(0xFF784522),
      end: Color(0xFFC07A48),
      glyph: 'த',
    ),
    'malayalam': (
      start: Color(0xFFA59600),
      end: Color(0xFFD9CE5C),
      glyph: 'മ',
    ),
    'kannada': (
      start: Color(0xFF017D97),
      end: Color(0xFF5CB6CA),
      glyph: 'ಕ',
    ),
  };

  static const List<(Color, Color)> _genreFallbacks = [
    (Color(0xFF5E3F1E), Color(0xFF2C1E10)),
    (Color(0xFF144E5A), Color(0xFF0C2A32)),
    (Color(0xFF4A285C), Color(0xFF241330)),
    (Color(0xFF5C2432), Color(0xFF2D1219)),
    (Color(0xFF1E4A36), Color(0xFF0F261C)),
    (Color(0xFF243B64), Color(0xFF121E36)),
  ];

  @override
  void didUpdateWidget(covariant _KukuTvUnknownCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.movie.backdropUrl != widget.movie.backdropUrl ||
        oldWidget.movie.coverUrl != widget.movie.coverUrl) {
      _retryTimer?.cancel();
      _useFallbackUrl = false;
      _retryAttempt = 0;
    }
  }

  @override
  void dispose() {
    _retryTimer?.cancel();
    super.dispose();
  }

  void _handleImageError(String failedUrl, String rawFallback) {
    if (!mounted) return;
    if (!_useFallbackUrl && rawFallback.isNotEmpty && rawFallback != failedUrl) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || _useFallbackUrl) return;
        setState(() => _useFallbackUrl = true);
      });
      return;
    }
    if (_retryAttempt < 1) {
      _retryTimer?.cancel();
      _retryTimer = Timer(const Duration(milliseconds: 900), () {
        if (!mounted) return;
        setState(() => _retryAttempt++);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final primaryUrl = widget.movie.backdropUrl.trim().isNotEmpty
        ? widget.movie.backdropUrl.trim()
        : widget.movie.coverUrl.trim();
    final rawFallback = KukuTvApiService.fallbackRawImageUrl(primaryUrl);
    final imageUrl =
        (_useFallbackUrl && rawFallback.isNotEmpty) ? rawFallback : primaryUrl;
    final cardLabel = widget.movie.genre.trim().isNotEmpty
        ? widget.movie.genre.trim()
        : widget.movie.description.trim();
    final langKey = cardLabel.toLowerCase();
    final langStyle =
        widget.isLanguageCard ? _languageStyles[langKey] : null;
    final genreColors = _genreFallbacks[
        langKey.hashCode.abs() % _genreFallbacks.length];
    final gradStart = langStyle?.start ?? genreColors.$1;
    final gradEnd = langStyle?.end ?? genreColors.$2;

    Widget buildFallbackBackdrop() {
      return DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.centerLeft,
            end: Alignment.centerRight,
            colors: [gradStart, gradEnd],
          ),
        ),
        child: (langStyle != null && langStyle.glyph.isNotEmpty)
            ? Align(
                alignment: Alignment.centerRight,
                child: Padding(
                  padding: const EdgeInsets.only(right: 16),
                  child: Text(
                    langStyle.glyph,
                    style: TextStyle(
                      color: Colors.white.withValues(alpha: 0.90),
                      fontSize: 28,
                      fontWeight: FontWeight.w800,
                      height: 1.0,
                    ),
                  ),
                ),
              )
            : const SizedBox.shrink(),
      );
    }

    return ClayTapScale(
      onTap: widget.onTap,
      pressedScale: 0.96,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(10),
        child: SizedBox(
          width: widget.cardWidth,
          height: widget.cardHeight,
          child: Stack(
            fit: StackFit.expand,
            children: [
              buildFallbackBackdrop(),
              if (imageUrl.isNotEmpty)
                CachedNetworkImage(
                  key: ValueKey('${imageUrl}_r$_retryAttempt'),
                  imageUrl: imageUrl,
                  httpHeaders: KukuTvApiService.imageHeadersForUrl(
                    imageUrl,
                    customHeaders: widget.movie.customHeaders,
                  ),
                  memCacheWidth: 376,
                  fadeInDuration: Duration.zero,
                  fadeOutDuration: Duration.zero,
                  placeholderFadeInDuration: Duration.zero,
                  filterQuality: FilterQuality.low,
                  imageBuilder: (_, provider) => DecoratedBox(
                    decoration: BoxDecoration(
                      color: widget.isLanguageCard
                          ? Color.lerp(gradStart, Colors.white, 0.86)
                          : Colors.transparent,
                    ),
                    child: Image(
                      image: provider,
                      fit: BoxFit.fill,
                      filterQuality: FilterQuality.low,
                    ),
                  ),
                  placeholder: (_, __) => buildFallbackBackdrop(),
                  errorWidget: (_, url, __) {
                    _handleImageError(url, rawFallback);
                    return buildFallbackBackdrop();
                  },
                ),
              DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.centerLeft,
                    end: Alignment.centerRight,
                    stops: widget.isLanguageCard
                        ? const [0.0, 0.55]
                        : const [0.0, 0.65, 1.0],
                    colors: widget.isLanguageCard
                        ? [
                            Colors.black.withValues(alpha: 0.16),
                            Colors.transparent,
                          ]
                        : [
                            Colors.black.withValues(alpha: 0.50),
                            Colors.black.withValues(alpha: 0.12),
                            Colors.transparent,
                          ],
                  ),
                ),
              ),
              if (cardLabel.isNotEmpty)
                Positioned(
                  left: 12,
                  bottom: 11,
                  right: widget.isLanguageCard ? 54 : 14,
                  child: Text(
                    cardLabel,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                      shadows: [
                        Shadow(
                          color: Color(0x73000000),
                          offset: Offset(0, 1.5),
                          blurRadius: 4,
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
