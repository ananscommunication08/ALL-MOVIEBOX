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
import '../widgets/clay_movie_row.dart';
import '../widgets/clay_preview_sheet.dart';
import '../widgets/clay_server_bottom_sheet.dart';
import '../widgets/clay_widgets.dart';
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
          accentColor: _activeServer.accentColor,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: Column(
        children: [
          _buildClayHeaderBar(context, clay),
          Expanded(
            child: AnimatedSwitcher(
              duration: const Duration(milliseconds: 220),
              switchInCurve: Curves.easeOutCubic,
              switchOutCurve: Curves.easeInCubic,
              child: KeyedSubtree(
                key: ValueKey(_activeServer),
                child: _buildActiveServerBody(context, clay),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildClayHeaderBar(BuildContext context, ClayColors clay) {
    return SafeArea(
      bottom: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 10, 10, 8),
        child: Row(
          children: [
            Flexible(
              child: ClayTapScale(
                onTap: () => showClayServerBottomSheet(
                  context,
                  activeServer: _activeServer,
                  onSelectServer: _switchServer,
                ),
                child: ClayContainer(
                  radius: 20,
                  depth: 0.85,
                  color: clay.surfaceElevated,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      ClayServerBadgeIcon(server: _activeServer, size: 34),
                      const SizedBox(width: 9),
                      Flexible(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              _activeServer.title,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: clay.textPrimary,
                                fontSize: 16,
                                fontWeight: FontWeight.w800,
                                letterSpacing: -0.3,
                              ),
                            ),
                            Text(
                              'Switch Server',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: _activeServer.accentColor,
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 4),
                      Icon(
                        Icons.keyboard_arrow_up_rounded,
                        color: clay.textSecondary,
                        size: 18,
                      ),
                    ],
                  ),
                ),
              ),
            ),
            const SizedBox(width: 6),
            ClayIconButton(
              icon: Icons.search_rounded,
              tooltip: 'Search',
              onTap: () => showClayHomepageNoticeSheet(
                context,
                title: 'Search Screen',
                message:
                    'Abhi Claymorphism Homepage ready hai. Next step me Search, Detail aur Player pages connect honge.',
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
                    'Offline downloads manager agle phase me connect kiya jayega.',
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
            ClayIconButton(
              icon: widget.isDarkMode
                  ? Icons.light_mode_rounded
                  : Icons.dark_mode_rounded,
              tooltip: 'Toggle Theme',
              iconColor:
                  widget.isDarkMode ? ClayPalette.gold : ClayPalette.purple,
              onTap: () => widget.onToggleTheme?.call(),
            ),
          ],
        ),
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

  Widget _buildMovieBoxView(BuildContext context, ClayColors clay) {
    if (_isMovieBoxLoading && _movieBoxFeed.sections.isEmpty) {
      return _buildClaySkeleton();
    }
    final sections = _movieBoxFeed.sections;

    return RefreshIndicator(
      color: ClayPalette.movieBoxRed,
      backgroundColor: clay.surfaceElevated,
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
                onBannerTap: (b) =>
                    showClayMoviePreviewSheet(context, b.toMovieItem()),
                onPlayTap: (b) =>
                    showClayMoviePreviewSheet(context, b.toMovieItem()),
              ),
            ),
          SliverList(
            delegate: SliverChildBuilderDelegate(
              (context, index) {
                final sec = sections[index];
                return ClayMovieRow(
                  section: sec,
                  isLandscape: sec.isLandscapeDetected,
                  onMovieTap: (movie) =>
                      showClayMoviePreviewSheet(context, movie),
                  onViewMoreTap: _openViewMoreScreen,
                );
              },
              childCount: sections.length,
            ),
          ),
          const SliverToBoxAdapter(child: SizedBox(height: 44)),
        ],
      ),
    );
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
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
            ),
            ClayGridLoadMoreSliver(
              isLoadingMore: _isLookrLoadingMore,
              hasMore: _lookrHasMore,
              accentColor: ClayPalette.cyan,
              onLoadMore: _loadMoreLookr,
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildStoryTvView(BuildContext context, ClayColors clay) {
    return RefreshIndicator(
      color: ClayPalette.rose,
      backgroundColor: clay.surfaceElevated,
      onRefresh: _loadStoryTvHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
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
            const SliverToBoxAdapter(
              child: ClaySectionHeader(title: 'Story TV Explore Dramas'),
            ),
            ClayMovieSliverGrid(
              items: _storyTvItems,
              forceShortsTag: true,
              onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
            ),
            ClayGridLoadMoreSliver(
              isLoadingMore: _isStoryTvLoadingMore,
              hasMore: _storyTvHasMore,
              accentColor: ClayPalette.rose,
              onLoadMore: _loadMoreStoryTv,
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildFreeReelsView(BuildContext context, ClayColors clay) {
    if (_isFreeReelsLoading && _freeReelsItems.isEmpty) {
      return CustomScrollView(slivers: [_buildGridSkeletonSliver()]);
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
      backgroundColor: clay.surfaceElevated,
      onRefresh: _loadFreeReelsHome,
      child: CustomScrollView(
        controller: _scrollController,
        cacheExtent: 700,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          if (heroBanners.isNotEmpty)
            SliverToBoxAdapter(
              child: ClayHeroCarousel(
                banners: heroBanners,
                onBannerTap: (b) =>
                    showClayMoviePreviewSheet(context, b.toMovieItem()),
                onPlayTap: (b) =>
                    showClayMoviePreviewSheet(context, b.toMovieItem()),
              ),
            ),
          const SliverToBoxAdapter(
            child: ClaySectionHeader(title: 'FreeReels Short Dramas'),
          ),
          ClayMovieSliverGrid(
            items: _freeReelsItems,
            forceShortsTag: true,
            onMovieTap: (m) => showClayMoviePreviewSheet(context, m),
          ),
          ClayGridLoadMoreSliver(
            isLoadingMore: _isFreeReelsLoadingMore,
            hasMore: _freeReelsHasMore,
            accentColor: ClayPalette.purple,
            onLoadMore: _loadMoreFreeReels,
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

  Widget _buildGridSkeletonSliver() {
    return SliverPadding(
      padding: const EdgeInsets.all(16),
      sliver: SliverGrid(
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 3,
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          childAspectRatio: 0.62,
        ),
        delegate: SliverChildBuilderDelegate(
          (_, __) => const ClayShimmerBox(radius: 18),
          childCount: 9,
        ),
      ),
    );
  }
}
