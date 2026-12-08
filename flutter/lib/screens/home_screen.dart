import 'dart:ui' show ImageFilter;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/movie_models.dart';
import '../services/app_storage_service.dart';
import '../services/device_controls_bridge.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/music_playback_controller.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_hero_carousel.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_server_bottom_sheet.dart';
import '../widgets/clay_widgets.dart';
import 'downloads_screen.dart';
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

  Future<void> _loadStoryTvHome({bool forceRefresh = false}) async {
    setState(() {
      _isStoryTvLoading = true;
      _storyTvPage = 0;
    });
    final startedLangId = StoryTvApiService.activeLanguageId;
    final langsFuture = _storyTvLanguages.isEmpty
        ? StoryTvApiService.fetchLanguages(forceRefresh: forceRefresh)
        : Future.value(_storyTvLanguages);
    final showsFuture = StoryTvApiService.fetchExploreShows(
      page: 0,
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

    final (items, hasMore) = languageChanged
        ? await StoryTvApiService.fetchExploreShows(
            page: 0,
            forceRefresh: true,
          )
        : await showsFuture;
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
    return ClipRRect(
      borderRadius: BorderRadius.circular(28),
      child: BackdropFilter(
        filter: ImageFilter.blur(sigmaX: 6, sigmaY: 6),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(28),
            color: (clay.isDark ? Colors.black : Colors.grey)
                .withValues(alpha: 0.12),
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
        return _buildSaavnView(context, clay);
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
        onRefresh: _loadMovieBoxHome,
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
            const SliverToBoxAdapter(child: SizedBox(height: 8)),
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

  Widget _buildStoryTvView(BuildContext context, ClayColors clay) {
    final heroItems = _storyTvItems.take(7).toList();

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
          if (_isStoryTvLoading && _storyTvItems.isEmpty)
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
            if (_storyTvLanguages.isNotEmpty)
              SliverToBoxAdapter(
                child: SizedBox(
                  height: 48,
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
                        borderRadius: 6,
                        onTap: () async {
                          setState(() => _selectedStoryTvLang = lang);
                          await StoryTvApiService.selectLanguage(lang.langId);
                          _loadStoryTvHome(forceRefresh: true);
                        },
                      );
                    },
                  ),
                ),
              ),
            if (_storyTvItems.isEmpty)
              _buildServerEmptyRetrySliver(
                clay,
                icon: Icons.live_tv_rounded,
                accentColor: ClayPalette.rose,
                message: 'Story TV dramas are taking a moment to wake up.',
                onRetry: _loadStoryTvHome,
              )
            else ...[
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
