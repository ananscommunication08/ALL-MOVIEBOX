import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_hero_carousel.dart';
import '../widgets/clay_jiosaavn_view.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_preview_sheet.dart';
import '../widgets/clay_server_bottom_sheet.dart';
import '../widgets/clay_widgets.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';
import 'search_screen.dart';
import 'view_more_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({
    super.key,
    this.autoLoadOnInit = true,
    this.isDarkMode = false,
    this.onToggleTheme,
  });

  final bool autoLoadOnInit;
  final bool isDarkMode;
  final VoidCallback? onToggleTheme;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final ScrollController _scrollController = ScrollController();

  AppServer _activeServer = AppServer.server1;

  // Server 1: MovieBox
  HomeFeedData _movieBoxFeed = const HomeFeedData();
  bool _isMovieBoxLoading = true;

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
    if (pos.pixels < pos.maxScrollExtent - 340) return;

    switch (_activeServer) {
      case AppServer.server3:
        _loadMoreLookr();
      case AppServer.server4:
        _loadMoreStoryTv();
      case AppServer.server5:
        _loadMoreFreeReels();
      case AppServer.server1:
      case AppServer.server6:
        break;
    }
  }

  Future<void> _loadMovieBoxHome() async {
    setState(() => _isMovieBoxLoading = true);
    final live = await MovieBoxApiService.fetchHomeFeed();
    if (!mounted) return;
    setState(() {
      _movieBoxFeed = live;
      _isMovieBoxLoading = false;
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
    if (_activeServer == server) return;
    setState(() => _activeServer = server);
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }

    switch (server) {
      case AppServer.server1:
        if (_movieBoxFeed.sections.isEmpty) _loadMovieBoxHome();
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

  void _openSearchScreen() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => SearchScreen(initialServer: _activeServer),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: Stack(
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
            left: 12,
            right: 12,
            bottom: 10,
            child: SafeArea(
              top: false,
              child: _buildClayFloatingBottomNav(context, clay),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildClayFloatingBottomNav(BuildContext context, ClayColors clay) {
    final centerTint = Color.lerp(
      clay.surface,
      _activeServer.accentColor,
      clay.isDark ? 0.24 : 0.12,
    )!;

    return ClayContainer(
      radius: 30,
      depth: 1.05,
      color: clay.surfaceElevated,
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 7),
      child: Row(
        children: [
          ClayIconButton(
            icon: Icons.search_rounded,
            tooltip: 'Search',
            size: 38,
            onTap: _openSearchScreen,
          ),
          ClayIconButton(
            icon: Icons.history_rounded,
            tooltip: 'Watch History',
            size: 38,
            onTap: () => showClayHomepageNoticeSheet(
              context,
              title: 'Watch History',
              message:
                  'Watch history page next milestone me Claymorphism style ke saath joda jayega.',
              icon: Icons.history_rounded,
              accentColor: ClayPalette.amber,
            ),
          ),
          Expanded(
            child: Center(
              child: Tooltip(
                message: 'Switch Server',
                child: ClayTapScale(
                  onTap: () => showClayServerBottomSheet(
                    context,
                    activeServer: _activeServer,
                    onSelectServer: _switchServer,
                  ),
                  child: ClayContainer(
                    radius: 999,
                    depth: 0.92,
                    color: centerTint,
                    borderColor:
                        _activeServer.accentColor.withValues(alpha: 0.50),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 7,
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        ClayServerBadgeIcon(
                          server: _activeServer,
                          size: 32,
                          circular: true,
                        ),
                        const SizedBox(width: 7),
                        Flexible(
                          child: Text(
                            _activeServer.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: clay.textPrimary,
                              fontSize: 13.5,
                              fontWeight: FontWeight.w800,
                              letterSpacing: -0.2,
                            ),
                          ),
                        ),
                        const SizedBox(width: 2),
                        Icon(
                          Icons.keyboard_arrow_up_rounded,
                          color: _activeServer.accentColor,
                          size: 17,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
          ClayIconButton(
            icon: Icons.download_rounded,
            tooltip: 'Downloads',
            size: 38,
            onTap: () => showClayHomepageNoticeSheet(
              context,
              title: 'Downloads',
              message:
                  'Offline downloads manager agle phase me connect kiya jayega.',
              icon: Icons.download_rounded,
              accentColor: ClayPalette.purple,
            ),
          ),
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
        return ClayJioSaavnView(
          data: _saavnData,
          isLoading: _isSaavnLoading,
          onRefresh: _loadSaavnHome,
          onItemTap: (item) {
            Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => MusicPlayerScreen(mediaItem: item),
              ),
            );
          },
        );
    }
  }

  Widget _buildMovieBoxView(BuildContext context, ClayColors clay) {
    final sections = _movieBoxFeed.sections;
    final hasAnyData =
        sections.isNotEmpty || _movieBoxFeed.heroBanners.isNotEmpty;
    final topInset = MediaQuery.paddingOf(context).top;

    if (_isMovieBoxLoading && !hasAnyData) {
      return _buildClaySkeleton();
    }

    if (!hasAnyData) {
      return RefreshIndicator(
        color: ClayPalette.movieBoxRed,
        backgroundColor: clay.surfaceElevated,
        edgeOffset: topInset,
        onRefresh: _loadMovieBoxHome,
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: EdgeInsets.fromLTRB(24, topInset + 24, 24, 110),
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
                    onTap: _loadMovieBoxHome,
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
      edgeOffset: topInset,
      onRefresh: _loadMovieBoxHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 750,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          if (_movieBoxFeed.heroBanners.isNotEmpty)
            SliverToBoxAdapter(
              child: ClayHeroCarousel(
                banners: _movieBoxFeed.heroBanners,
                onBannerTap: (b) => _openPlayerScreen(b.toMovieItem()),
                onPlayTap: (b) => _openPlayerScreen(b.toMovieItem()),
              ),
            )
          else
            SliverToBoxAdapter(child: SizedBox(height: topInset + 8)),
          for (final sec in sections) ...[
            SliverToBoxAdapter(
              child: ClaySectionHeader(
                title: sec.title,
                onViewMoreTap: () => _openViewMoreScreen(sec),
              ),
            ),
            ClayMovieSliverGrid(
              items: sec.items,
              isLandscape: sec.isLandscapeDetected,
              onMovieTap: (movie) =>
                  _openPlayerScreen(movie, playlist: sec.items),
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 108)),
        ],
      ),
    );
  }

  Widget _buildLookrView(BuildContext context, ClayColors clay) {
    final sectionTitle = _selectedLookrSubTag?.tagDisplayName ??
        _selectedLookrCategory.tagDisplayName;
    final topInset = MediaQuery.paddingOf(context).top;

    return RefreshIndicator(
      color: ClayPalette.cyan,
      backgroundColor: clay.surfaceElevated,
      edgeOffset: topInset,
      onRefresh: _loadLookrHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverToBoxAdapter(child: SizedBox(height: topInset + 8)),
          SliverToBoxAdapter(
            child: SizedBox(
              height: 50,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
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

  Widget _buildStoryTvView(BuildContext context, ClayColors clay) {
    final topInset = MediaQuery.paddingOf(context).top;
    final heroItems = _storyTvItems.take(7).toList();

    return RefreshIndicator(
      color: ClayPalette.rose,
      backgroundColor: clay.surfaceElevated,
      edgeOffset: topInset,
      onRefresh: _loadStoryTvHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverToBoxAdapter(child: SizedBox(height: topInset + 8)),
          if (_storyTvLanguages.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 50,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  itemCount: _storyTvLanguages.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 10),
                  itemBuilder: (context, i) {
                    final lang = _storyTvLanguages[i];
                    final selected =
                        lang.langId == _selectedStoryTvLang?.langId;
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
            ),
          if (_isStoryTvLoading && _storyTvItems.isEmpty)
            _buildGridSkeletonSliver()
          else ...[
            if (heroItems.isNotEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.only(top: 6, bottom: 2),
                  child: ClayShortsHeroCarousel(
                    items: heroItems,
                    onItemTap: (m) =>
                        _openPlayerScreen(m, playlist: _storyTvItems),
                  ),
                ),
              ),
            const SliverToBoxAdapter(
              child: ClaySectionHeader(title: 'Story TV Explore Dramas'),
            ),
            ClayMovieSliverGrid(
              items: _storyTvItems,
              onMovieTap: (m) =>
                  _openPlayerScreen(m, playlist: _storyTvItems),
            ),
            ClayGridLoadMoreSliver(
              isLoadingMore: _isStoryTvLoadingMore,
              hasMore: _storyTvHasMore,
              accentColor: ClayPalette.rose,
              onLoadMore: _loadMoreStoryTv,
            ),
          ],
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
      ),
    );
  }

  Widget _buildFreeReelsView(BuildContext context, ClayColors clay) {
    final topInset = MediaQuery.paddingOf(context).top;

    if (_isFreeReelsLoading && _freeReelsItems.isEmpty) {
      return CustomScrollView(
        slivers: [
          SliverToBoxAdapter(child: SizedBox(height: topInset + 8)),
          _buildGridSkeletonSliver(),
        ],
      );
    }

    final heroItems = _freeReelsItems.take(7).toList();

    return RefreshIndicator(
      color: ClayPalette.purple,
      backgroundColor: clay.surfaceElevated,
      edgeOffset: topInset,
      onRefresh: _loadFreeReelsHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverToBoxAdapter(child: SizedBox(height: topInset + 8)),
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
          const SliverToBoxAdapter(child: SizedBox(height: 92)),
        ],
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
