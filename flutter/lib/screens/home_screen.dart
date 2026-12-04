import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../services/vskit_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_hero_carousel.dart';
import '../widgets/clay_jiosaavn_view.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_movie_row.dart';
import '../widgets/clay_preview_sheet.dart';
import '../widgets/clay_server_drawer.dart';
import '../widgets/clay_widgets.dart';

enum MovieBoxFilter { all, movies, series, shorts, anime }

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key, this.autoLoadOnInit = true});

  final bool autoLoadOnInit;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final ScrollController _scrollController = ScrollController();

  AppServer _activeServer = AppServer.server1;
  bool _isServerDrawerOpen = false;
  MovieBoxFilter _movieBoxFilter = MovieBoxFilter.all;

  // Server 1: MovieBox
  HomeFeedData _movieBoxFeed = const HomeFeedData();
  bool _isMovieBoxLoading = true;

  // Server 2: VSKit
  HomeFeedData _vskitFeed = const HomeFeedData();
  List<MovieItem> _vskitFilterItems = [];
  int _vskitFilterPage = 1;
  bool _vskitFilterHasMore = true;
  bool _isVskitLoading = false;
  bool _isVskitLoadingMore = false;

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

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_handleScrollPagination);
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

  void _handleScrollPagination() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels < pos.maxScrollExtent - 320) return;

    switch (_activeServer) {
      case AppServer.server2:
        _loadMoreVskit();
      case AppServer.server3:
        _loadMoreLookr();
      case AppServer.server4:
        _loadMoreStoryTv();
      case AppServer.server5:
        _loadMoreFreeReels();
      default:
        break;
    }
  }

  Future<void> _loadMovieBoxHome() async {
    setState(() => _isMovieBoxLoading = true);
    // Render instant bundled cache first if feed is still empty
    if (_movieBoxFeed.sections.isEmpty) {
      final bundled = await MovieBoxApiService.loadBundledHomeFeed();
      if (mounted && bundled.sections.isNotEmpty) {
        setState(() {
          _movieBoxFeed = bundled;
          _isMovieBoxLoading = false;
        });
      }
    }
    final live = await MovieBoxApiService.fetchHomeFeed();
    if (mounted) {
      setState(() {
        if (live.sections.isNotEmpty || live.heroBanners.isNotEmpty) {
          _movieBoxFeed = live;
        }
        _isMovieBoxLoading = false;
      });
    }
  }

  Future<void> _loadVskitHome() async {
    if (_isVskitLoading) return;
    setState(() => _isVskitLoading = true);
    final results = await Future.wait([
      VskitApiService.fetchHomepage(),
      VskitApiService.fetchFilterShortsList(page: 1),
    ]);
    if (!mounted) return;
    final feed = results[0] as HomeFeedData;
    final filterPair = results[1] as (List<MovieItem>, bool);
    setState(() {
      _vskitFeed = feed;
      _vskitFilterItems = filterPair.$1;
      _vskitFilterHasMore = filterPair.$2;
      _vskitFilterPage = 1;
      _isVskitLoading = false;
    });
  }

  Future<void> _loadMoreVskit() async {
    if (_isVskitLoadingMore || !_vskitFilterHasMore) return;
    setState(() => _isVskitLoadingMore = true);
    final nextPage = _vskitFilterPage + 1;
    final (items, hasMore) =
        await VskitApiService.fetchFilterShortsList(page: nextPage);
    if (!mounted) return;
    setState(() {
      final existingIds = _vskitFilterItems.map((e) => e.id).toSet();
      _vskitFilterItems = [
        ..._vskitFilterItems,
        ...items.where((e) => !existingIds.contains(e.id)),
      ];
      _vskitFilterPage = nextPage;
      _vskitFilterHasMore = hasMore;
      _isVskitLoadingMore = false;
    });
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

  Future<void> _loadStoryTvHome() async {
    setState(() {
      _isStoryTvLoading = true;
      _storyTvPage = 0;
    });
    if (_storyTvLanguages.isEmpty) {
      final langs = await StoryTvApiService.fetchLanguages();
      if (mounted && langs.isNotEmpty) {
        _storyTvLanguages = langs;
        _selectedStoryTvLang ??= langs.firstWhere(
          (l) => l.langId == 2 || l.isPreSelected,
          orElse: () => langs.first,
        );
        StoryTvApiService.activeLanguageId = _selectedStoryTvLang!.langId;
      }
    }
    final (items, hasMore) = await StoryTvApiService.fetchExploreShows(page: 0);
    if (!mounted) return;
    setState(() {
      _storyTvItems = items;
      _storyTvHasMore = hasMore;
      _isStoryTvLoading = false;
    });
  }

  Future<void> _loadMoreStoryTv() async {
    if (_isStoryTvLoadingMore || !_storyTvHasMore) return;
    setState(() => _isStoryTvLoadingMore = true);
    final nextPage = _storyTvPage + 1;
    final (items, hasMore) =
        await StoryTvApiService.fetchExploreShows(page: nextPage);
    if (!mounted) return;
    setState(() {
      final existing = _storyTvItems.map((e) => e.id).toSet();
      _storyTvItems = [
        ..._storyTvItems,
        ...items.where((e) => !existing.contains(e.id)),
      ];
      _storyTvPage = nextPage;
      _storyTvHasMore = hasMore;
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

  Future<void> _loadSaavnHome() async {
    setState(() => _isSaavnLoading = true);
    final data = await JioSaavnApiService.fetchHomeFeed();
    if (!mounted) return;
    setState(() {
      _saavnData = data;
      _isSaavnLoading = false;
    });
  }

  void _switchServer(AppServer server) {
    setState(() {
      _activeServer = server;
      _isServerDrawerOpen = false;
    });
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }

    switch (server) {
      case AppServer.server1:
        if (_movieBoxFeed.sections.isEmpty) _loadMovieBoxHome();
      case AppServer.server2:
        if (_vskitFeed.sections.isEmpty && _vskitFilterItems.isEmpty) {
          _loadVskitHome();
        }
      case AppServer.server3:
        if (_lookrItems.isEmpty) _loadLookrHome();
      case AppServer.server4:
        if (_storyTvItems.isEmpty) _loadStoryTvHome();
      case AppServer.server5:
        if (_freeReelsItems.isEmpty) _loadFreeReelsHome();
      case AppServer.server6:
        if (_saavnData.isEmpty) _loadSaavnHome();
    }
  }

  List<CategorySection> _filteredMovieBoxSections() {
    if (_movieBoxFilter == MovieBoxFilter.all) {
      return _movieBoxFeed.sections;
    }
    final filtered = <CategorySection>[];
    for (final sec in _movieBoxFeed.sections) {
      final matching = sec.items.where((m) {
        switch (_movieBoxFilter) {
          case MovieBoxFilter.all:
            return true;
          case MovieBoxFilter.movies:
            return m.subjectType == 1 && !m.isSeries && !m.isShortsContent;
          case MovieBoxFilter.series:
            return m.subjectType == 2 || m.isSeries;
          case MovieBoxFilter.shorts:
            return m.subjectType == 7 || m.isShortsContent;
          case MovieBoxFilter.anime:
            return m.genre.toLowerCase().contains('anime') ||
                sec.title.toLowerCase().contains('anime');
        }
      }).toList();
      if (matching.isNotEmpty) {
        filtered.add(
          CategorySection(
            id: sec.id,
            title: sec.title,
            type: sec.type,
            items: matching,
            genreTopId: sec.genreTopId,
            detailPath: sec.detailPath,
            opId: sec.opId,
            isVskitSection: sec.isVskitSection,
          ),
        );
      }
    }
    return filtered;
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: !_isServerDrawerOpen,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _isServerDrawerOpen) {
          setState(() => _isServerDrawerOpen = false);
        }
      },
      child: Scaffold(
        backgroundColor: ClayPalette.canvas,
        body: Stack(
          children: [
            Column(
              children: [
                _buildClayHeaderBar(context),
                Expanded(
                  child: _buildActiveServerBody(context),
                ),
              ],
            ),
            ClayServerDrawer(
              isOpen: _isServerDrawerOpen,
              activeServer: _activeServer,
              onSelectServer: _switchServer,
              onDismiss: () => setState(() => _isServerDrawerOpen = false),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildClayHeaderBar(BuildContext context) {
    return SafeArea(
      bottom: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 10, 12, 8),
        child: Row(
          children: [
            // Tactile Clay Brand & Server Switcher Pill
            ClayTapScale(
              onTap: () => setState(() => _isServerDrawerOpen = true),
              child: ClayContainer(
                radius: 20,
                depth: 0.85,
                color: ClayPalette.claySurfaceElevated,
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    ClayServerBadgeIcon(server: _activeServer, size: 34),
                    const SizedBox(width: 10),
                    Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          _activeServer.title,
                          style: const TextStyle(
                            color: ClayPalette.textPrimary,
                            fontSize: 16.5,
                            fontWeight: FontWeight.w800,
                            letterSpacing: -0.3,
                          ),
                        ),
                        Text(
                          'Switch Server',
                          style: TextStyle(
                            color: _activeServer.accentColor,
                            fontSize: 10,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(width: 6),
                    const Icon(
                      Icons.keyboard_arrow_down_rounded,
                      color: ClayPalette.textSecondary,
                      size: 18,
                    ),
                  ],
                ),
              ),
            ),
            const Spacer(),
            ClayIconButton(
              icon: Icons.search_rounded,
              tooltip: 'Search',
              onTap: () => showClayHomepageNoticeSheet(
                context,
                title: 'Search Screen',
                message:
                    'Abhi sirf Claymorphism Homepage ready kiya gaya hai. Next step me Search, Detail aur Player pages add honge.',
                icon: Icons.search_rounded,
                accentColor: ClayPalette.cyan,
              ),
            ),
            ClayIconButton(
              icon: Icons.download_rounded,
              tooltip: 'Downloads',
              onTap: () => showClayHomepageNoticeSheet(
                context,
                title: 'Downloads',
                message:
                    'Homepage build complete hai — offline downloads manager agle phase me connect kiya jayega.',
                icon: Icons.download_rounded,
                accentColor: ClayPalette.purple,
              ),
            ),
            ClayIconButton(
              icon: Icons.history_rounded,
              tooltip: 'Watch History',
              onTap: () => showClayHomepageNoticeSheet(
                context,
                title: 'Watch History',
                message:
                    'Watch history page next milestone me Claymorphism style ke saath joda jayega.',
                icon: Icons.history_rounded,
                accentColor: ClayPalette.amber,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildActiveServerBody(BuildContext context) {
    switch (_activeServer) {
      case AppServer.server1:
        return _buildMovieBoxView(context);
      case AppServer.server2:
        return _buildVskitView(context);
      case AppServer.server3:
        return _buildLookrView(context);
      case AppServer.server4:
        return _buildStoryTvView(context);
      case AppServer.server5:
        return _buildFreeReelsView(context);
      case AppServer.server6:
        return ClayJioSaavnView(
          data: _saavnData,
          isLoading: _isSaavnLoading,
          onRefresh: _loadSaavnHome,
          onItemTap: (item) => showClayHomepageNoticeSheet(
            context,
            title: item.title,
            message:
                '${item.subtitle.isNotEmpty ? item.subtitle : "JioSaavn Audio"}\n\nMusic player screen agle update me connect hoga.',
            icon: Icons.music_note_rounded,
            accentColor: ClayPalette.emerald,
          ),
        );
    }
  }

  Widget _buildMovieBoxView(BuildContext context) {
    if (_isMovieBoxLoading && _movieBoxFeed.sections.isEmpty) {
      return _buildClaySkeleton();
    }
    final sections = _filteredMovieBoxSections();

    return RefreshIndicator(
      color: ClayPalette.movieBoxRed,
      backgroundColor: ClayPalette.claySurface,
      onRefresh: _loadMovieBoxHome,
      child: ListView(
        controller: _scrollController,
        padding: const EdgeInsets.only(bottom: 48),
        children: [
          // Clay Category Filter Pills
          SizedBox(
            height: 50,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              children: [
                ClayPillChip(
                  label: 'All',
                  icon: Icons.auto_awesome_mosaic_rounded,
                  selected: _movieBoxFilter == MovieBoxFilter.all,
                  onTap: () =>
                      setState(() => _movieBoxFilter = MovieBoxFilter.all),
                ),
                const SizedBox(width: 10),
                ClayPillChip(
                  label: 'Movies',
                  icon: Icons.movie_rounded,
                  selected: _movieBoxFilter == MovieBoxFilter.movies,
                  onTap: () =>
                      setState(() => _movieBoxFilter = MovieBoxFilter.movies),
                ),
                const SizedBox(width: 10),
                ClayPillChip(
                  label: 'Series',
                  icon: Icons.tv_rounded,
                  selected: _movieBoxFilter == MovieBoxFilter.series,
                  accentColor: ClayPalette.blue,
                  onTap: () =>
                      setState(() => _movieBoxFilter = MovieBoxFilter.series),
                ),
                const SizedBox(width: 10),
                ClayPillChip(
                  label: 'Shorts',
                  icon: Icons.bolt_rounded,
                  selected: _movieBoxFilter == MovieBoxFilter.shorts,
                  accentColor: ClayPalette.amber,
                  onTap: () =>
                      setState(() => _movieBoxFilter = MovieBoxFilter.shorts),
                ),
                const SizedBox(width: 10),
                ClayPillChip(
                  label: 'Anime',
                  icon: Icons.animation_rounded,
                  selected: _movieBoxFilter == MovieBoxFilter.anime,
                  accentColor: ClayPalette.purple,
                  onTap: () =>
                      setState(() => _movieBoxFilter = MovieBoxFilter.anime),
                ),
              ],
            ),
          ),

          if (_movieBoxFeed.heroBanners.isNotEmpty)
            ClayHeroCarousel(
              banners: _movieBoxFeed.heroBanners,
              onBannerTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
              onPlayTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
            ),

          if (_movieBoxFeed.platforms.isNotEmpty) _buildPlatformsRow(),

          ...sections.map(
            (sec) => ClayMovieRow(
              section: sec,
              isLandscape: sec.isLandscapeDetected,
              onMovieTap: (movie) => showClayMoviePreviewSheet(context, movie),
              onViewMoreTap: (section) => showClayHomepageNoticeSheet(
                context,
                title: section.title,
                message:
                    '${section.items.length} featured titles loaded on Homepage. Full View More catalog screen next phase me aayega.',
                icon: Icons.grid_view_rounded,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPlatformsRow() {
    return SizedBox(
      height: 54,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
        itemCount: _movieBoxFeed.platforms.length,
        separatorBuilder: (_, __) => const SizedBox(width: 10),
        itemBuilder: (context, index) {
          final p = _movieBoxFeed.platforms[index];
          return ClayContainer(
            radius: 14,
            depth: 0.55,
            color: ClayPalette.claySurface,
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
            child: Center(
              child: Text(
                p.name,
                style: const TextStyle(
                  color: ClayPalette.textSecondary,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          );
        },
      ),
    );
  }

  Widget _buildVskitView(BuildContext context) {
    if (_isVskitLoading &&
        _vskitFeed.sections.isEmpty &&
        _vskitFilterItems.isEmpty) {
      return _buildClaySkeleton();
    }

    return RefreshIndicator(
      color: ClayPalette.amber,
      backgroundColor: ClayPalette.claySurface,
      onRefresh: _loadVskitHome,
      child: ListView(
        controller: _scrollController,
        padding: const EdgeInsets.only(bottom: 48),
        children: [
          if (_vskitFeed.heroBanners.isNotEmpty)
            ClayHeroCarousel(
              banners: _vskitFeed.heroBanners,
              onBannerTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
              onPlayTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
            ),
          ..._vskitFeed.sections.map(
            (sec) => ClayMovieRow(
              section: sec,
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
              onViewMoreTap: (s) => showClayHomepageNoticeSheet(
                context,
                title: s.title,
                message: '${s.items.length} VSKit shorts available.',
                icon: Icons.bolt_rounded,
                accentColor: ClayPalette.amber,
              ),
            ),
          ),
          if (_vskitFilterItems.isNotEmpty)
            ClayMovieGridSection(
              title: '⚡ All Quick Shorts',
              items: _vskitFilterItems,
              hasMore: _vskitFilterHasMore,
              isLoadingMore: _isVskitLoadingMore,
              onLoadMore: _loadMoreVskit,
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
            ),
        ],
      ),
    );
  }

  Widget _buildLookrView(BuildContext context) {
    return RefreshIndicator(
      color: ClayPalette.cyan,
      backgroundColor: ClayPalette.claySurface,
      onRefresh: _loadLookrHome,
      child: ListView(
        controller: _scrollController,
        padding: const EdgeInsets.only(bottom: 48),
        children: [
          SizedBox(
            height: 50,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              itemCount: LookrApiService.categories.length,
              separatorBuilder: (_, __) => const SizedBox(width: 10),
              itemBuilder: (context, i) {
                final cat = LookrApiService.categories[i];
                final selected = cat.tagName == _selectedLookrCategory.tagName;
                return ClayPillChip(
                  label: cat.tagDisplayName,
                  selected: selected,
                  accentColor: ClayPalette.cyan,
                  onTap: () {
                    setState(() {
                      _selectedLookrCategory = cat;
                      _selectedLookrSubTag =
                          cat.subTags.isNotEmpty ? cat.subTags.first : null;
                    });
                    _loadLookrHome();
                  },
                );
              },
            ),
          ),
          if (_selectedLookrCategory.subTags.isNotEmpty)
            SizedBox(
              height: 46,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                itemCount: _selectedLookrCategory.subTags.length,
                separatorBuilder: (_, __) => const SizedBox(width: 8),
                itemBuilder: (context, i) {
                  final sub = _selectedLookrCategory.subTags[i];
                  final selected = sub.tagName == _selectedLookrSubTag?.tagName;
                  return ClayPillChip(
                    label: sub.tagDisplayName,
                    selected: selected,
                    accentColor: ClayPalette.purple,
                    onTap: () {
                      setState(() => _selectedLookrSubTag = sub);
                      _loadLookrHome();
                    },
                  );
                },
              ),
            ),
          if (_isLookrLoading && _lookrItems.isEmpty)
            _buildGridSkeleton()
          else
            ClayMovieGridSection(
              title: _selectedLookrSubTag?.tagDisplayName ??
                  _selectedLookrCategory.tagDisplayName,
              items: _lookrItems,
              hasMore: _lookrHasMore,
              isLoadingMore: _isLookrLoadingMore,
              onLoadMore: _loadMoreLookr,
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
            ),
        ],
      ),
    );
  }

  Widget _buildStoryTvView(BuildContext context) {
    return RefreshIndicator(
      color: ClayPalette.rose,
      backgroundColor: ClayPalette.claySurface,
      onRefresh: _loadStoryTvHome,
      child: ListView(
        controller: _scrollController,
        padding: const EdgeInsets.only(bottom: 48),
        children: [
          if (_storyTvLanguages.isNotEmpty)
            SizedBox(
              height: 50,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                itemCount: _storyTvLanguages.length,
                separatorBuilder: (_, __) => const SizedBox(width: 10),
                itemBuilder: (context, i) {
                  final lang = _storyTvLanguages[i];
                  final selected = lang.langId == _selectedStoryTvLang?.langId;
                  return ClayPillChip(
                    label: lang.title,
                    selected: selected,
                    accentColor: ClayPalette.rose,
                    onTap: () async {
                      setState(() => _selectedStoryTvLang = lang);
                      await StoryTvApiService.selectLanguage(lang.langId);
                      _loadStoryTvHome();
                    },
                  );
                },
              ),
            ),
          if (_isStoryTvLoading && _storyTvItems.isEmpty)
            _buildGridSkeleton()
          else
            ClayMovieGridSection(
              title: 'Story TV Explore Dramas',
              items: _storyTvItems,
              hasMore: _storyTvHasMore,
              isLoadingMore: _isStoryTvLoadingMore,
              onLoadMore: _loadMoreStoryTv,
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
            ),
        ],
      ),
    );
  }

  Widget _buildFreeReelsView(BuildContext context) {
    if (_isFreeReelsLoading && _freeReelsItems.isEmpty) {
      return _buildGridSkeleton();
    }

    final heroBanners = _freeReelsItems.take(5).map((m) {
      return HeroBanner(
        id: m.id,
        title: m.title,
        description: m.description,
        backdropUrl: m.coverUrl,
        posterUrl: m.coverUrl,
        subjectId: m.id,
        genre: m.genre,
        corner: m.corner,
        isSeries: true,
        subjectType: 7,
      );
    }).toList();

    return RefreshIndicator(
      color: ClayPalette.purple,
      backgroundColor: ClayPalette.claySurface,
      onRefresh: _loadFreeReelsHome,
      child: ListView(
        controller: _scrollController,
        padding: const EdgeInsets.only(bottom: 48),
        children: [
          if (heroBanners.isNotEmpty)
            ClayHeroCarousel(
              banners: heroBanners,
              onBannerTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
              onPlayTap: (b) =>
                  showClayMoviePreviewSheet(context, b.toMovieItem()),
            ),
          ClayMovieGridSection(
            title: 'FreeReels Short Dramas',
            items: _freeReelsItems,
            hasMore: _freeReelsHasMore,
            isLoadingMore: _isFreeReelsLoadingMore,
            onLoadMore: _loadMoreFreeReels,
            onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
          ),
        ],
      ),
    );
  }

  Widget _buildClaySkeleton() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const ClayShimmerBox(height: 204, radius: 24),
        const SizedBox(height: 20),
        const ClayShimmerBox(width: 150, height: 22, radius: 10),
        const SizedBox(height: 12),
        SizedBox(
          height: 204,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: 4,
            separatorBuilder: (_, __) => const SizedBox(width: 12),
            itemBuilder: (_, __) =>
                const ClayShimmerBox(width: 132, height: 196, radius: 18),
          ),
        ),
        const SizedBox(height: 22),
        const ClayShimmerBox(width: 170, height: 22, radius: 10),
        const SizedBox(height: 12),
        SizedBox(
          height: 204,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: 4,
            separatorBuilder: (_, __) => const SizedBox(width: 12),
            itemBuilder: (_, __) =>
                const ClayShimmerBox(width: 132, height: 196, radius: 18),
          ),
        ),
      ],
    );
  }

  Widget _buildGridSkeleton() {
    return Padding(
      padding: const EdgeInsets.all(16),
      child: GridView.builder(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 3,
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          childAspectRatio: 0.62,
        ),
        itemCount: 9,
        itemBuilder: (_, __) => const ClayShimmerBox(radius: 18),
      ),
    );
  }
}
