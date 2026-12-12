import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import '../services/app_storage_service.dart';
import '../services/moviebox_bff_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_widgets.dart';
import 'player_detail_screen.dart';

class MobileRankingScreen extends StatefulWidget {
  const MobileRankingScreen({
    super.key,
    required this.tabId,
    required this.rankingListId,
    this.initialCategoryType = '',
    this.title = 'Rankings',
  });

  final String tabId;
  final String rankingListId;
  final String initialCategoryType;
  final String title;

  @override
  State<MobileRankingScreen> createState() => _MobileRankingScreenState();
}

class _MobileRankingScreenState extends State<MobileRankingScreen> {
  final ScrollController _scrollController = ScrollController();

  late String _title = widget.title;
  List<RankingCategoryTab> _categories = const [];
  late String _selectedCategoryType = widget.initialCategoryType;
  List<MovieItem> _items = const [];
  bool _isLoading = true;
  bool _isLoadingMore = false;
  bool _hasMore = false;
  int _nextPage = 2;

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
    _loadInitial(categoryType: _selectedCategoryType);
  }

  @override
  void dispose() {
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  void _onScroll() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels >= pos.maxScrollExtent - 340) {
      _loadMore();
    }
  }

  Future<void> _loadInitial({required String categoryType}) async {
    setState(() {
      _selectedCategoryType = categoryType;
      _isLoading = true;
      _hasMore = false;
      _nextPage = 2;
    });
    final res = await MovieBoxBffService.fetchTabRankingList(
      tabId: widget.tabId,
      rankingListId: widget.rankingListId,
      categoryType: categoryType,
      page: 1,
      perPage: 12,
    );
    if (!mounted) return;
    setState(() {
      if (res.title.isNotEmpty) _title = res.title;
      if (res.categories.isNotEmpty) _categories = res.categories;
      if (res.currentCategoryType.isNotEmpty) {
        _selectedCategoryType = res.currentCategoryType;
      } else if (_selectedCategoryType.isEmpty && _categories.isNotEmpty) {
        _selectedCategoryType = _categories.first.type;
      }
      _items = res.subjects;
      _hasMore = res.hasMore && res.subjects.isNotEmpty;
      _nextPage = res.nextPage;
      _isLoading = false;
    });
  }

  Future<void> _loadMore() async {
    if (_isLoading || _isLoadingMore || !_hasMore) return;
    setState(() => _isLoadingMore = true);
    final res = await MovieBoxBffService.fetchTabRankingList(
      tabId: widget.tabId,
      rankingListId: widget.rankingListId,
      categoryType: _selectedCategoryType,
      page: _nextPage,
      perPage: 12,
    );
    if (!mounted) return;
    setState(() {
      final seen = _items.map((m) => m.id.isNotEmpty ? m.id : m.title).toSet();
      final unique = res.subjects
          .where((m) => !seen.contains(m.id.isNotEmpty ? m.id : m.title))
          .toList();
      _items = [..._items, ...unique];
      _hasMore = res.hasMore && res.subjects.isNotEmpty;
      _nextPage = res.nextPage;
      _isLoadingMore = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            _MobileBffTopBar(
              title: _title,
              accentColor: ClayPalette.gold,
            ),
            if (_categories.isNotEmpty)
              SizedBox(
                height: 46,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  itemCount: _categories.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (context, idx) {
                    final cat = _categories[idx];
                    final selected = cat.type == _selectedCategoryType;
                    return ClayPillChip(
                      label: cat.name,
                      selected: selected,
                      accentColor: ClayPalette.movieBoxRed,
                      borderRadius: 10,
                      onTap: () {
                        if (!selected || _items.isEmpty) {
                          _loadInitial(categoryType: cat.type);
                        }
                      },
                    );
                  },
                ),
              ),
            Expanded(
              child: _isLoading
                  ? _buildSkeletonGrid(context)
                  : _items.isEmpty
                      ? _MobileBffEmptyRetry(
                          clay: clay,
                          message: 'No ranking titles available right now.',
                          onRetry: () =>
                              _loadInitial(categoryType: _selectedCategoryType),
                        )
                      : RefreshIndicator(
                          color: ClayPalette.movieBoxRed,
                          backgroundColor: clay.surfaceElevated,
                          onRefresh: () =>
                              _loadInitial(categoryType: _selectedCategoryType),
                          child: CustomScrollView(
                            controller: _scrollController,
                            cacheExtent: 700,
                            physics: const AlwaysScrollableScrollPhysics(),
                            slivers: [
                              const SliverToBoxAdapter(
                                child: SizedBox(height: 6),
                              ),
                              ClayMovieSliverGrid(
                                items: _items,
                                showRank: false,
                                onMovieTap: (movie) => _openMovie(movie),
                              ),
                              ClayGridLoadMoreSliver(
                                isLoadingMore: _isLoadingMore,
                                hasMore: _hasMore,
                                onLoadMore: _loadMore,
                              ),
                            ],
                          ),
                        ),
            ),
          ],
        ),
      ),
    );
  }

  void _openMovie(MovieItem movie) {
    final idx = _items.indexWhere((m) => m.id == movie.id);
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => PlayerDetailScreen(
          movie: movie,
          server: AppServer.server1,
          playlist: _items,
          initialPlaylistIndex: idx >= 0 ? idx : 0,
        ),
      ),
    );
  }
}

class MobileCategoryScreen extends StatefulWidget {
  const MobileCategoryScreen({
    super.key,
    required this.categoryType,
    this.title = 'Category',
  });

  final String categoryType;
  final String title;

  @override
  State<MobileCategoryScreen> createState() => _MobileCategoryScreenState();
}

class _MobileCategoryScreenState extends State<MobileCategoryScreen> {
  final ScrollController _scrollController = ScrollController();

  List<MovieItem> _items = const [];
  bool _isLoading = true;
  bool _isLoadingMore = false;
  bool _hasMore = false;
  int _page = 1;

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
    _loadInitial();
  }

  @override
  void dispose() {
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  void _onScroll() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels >= pos.maxScrollExtent - 340) {
      _loadMore();
    }
  }

  Future<void> _loadInitial() async {
    setState(() {
      _isLoading = true;
      _page = 1;
      _hasMore = false;
    });
    final res = await MovieBoxBffService.fetchGenreTop(
      categoryType: widget.categoryType,
      page: 1,
      perPage: 12,
    );
    if (!mounted) return;
    setState(() {
      _items = res.items;
      _hasMore = res.hasMore && res.items.isNotEmpty;
      _isLoading = false;
    });
  }

  Future<void> _loadMore() async {
    if (_isLoading || _isLoadingMore || !_hasMore) return;
    setState(() => _isLoadingMore = true);
    final nextPage = _page + 1;
    final res = await MovieBoxBffService.fetchGenreTop(
      categoryType: widget.categoryType,
      page: nextPage,
      perPage: 12,
    );
    if (!mounted) return;
    setState(() {
      final seen = _items.map((m) => m.id.isNotEmpty ? m.id : m.title).toSet();
      final unique = res.items
          .where((m) => !seen.contains(m.id.isNotEmpty ? m.id : m.title))
          .toList();
      _items = [..._items, ...unique];
      _page = nextPage;
      _hasMore = res.hasMore && res.items.isNotEmpty;
      _isLoadingMore = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            _MobileBffTopBar(
              title: widget.title,
              accentColor: ClayPalette.movieBoxRed,
            ),
            Expanded(
              child: _isLoading
                  ? _buildSkeletonGrid(context)
                  : _items.isEmpty
                      ? _MobileBffEmptyRetry(
                          clay: clay,
                          message: 'No titles available in this category.',
                          onRetry: _loadInitial,
                        )
                      : RefreshIndicator(
                          color: ClayPalette.movieBoxRed,
                          backgroundColor: clay.surfaceElevated,
                          onRefresh: _loadInitial,
                          child: CustomScrollView(
                            controller: _scrollController,
                            cacheExtent: 700,
                            physics: const AlwaysScrollableScrollPhysics(),
                            slivers: [
                              const SliverToBoxAdapter(
                                child: SizedBox(height: 6),
                              ),
                              ClayMovieSliverGrid(
                                items: _items,
                                onMovieTap: (movie) {
                                  final idx = _items
                                      .indexWhere((m) => m.id == movie.id);
                                  Navigator.of(context).push(
                                    MaterialPageRoute<void>(
                                      builder: (_) => PlayerDetailScreen(
                                        movie: movie,
                                        server: AppServer.server1,
                                        playlist: _items,
                                        initialPlaylistIndex:
                                            idx >= 0 ? idx : 0,
                                      ),
                                    ),
                                  );
                                },
                              ),
                              ClayGridLoadMoreSliver(
                                isLoadingMore: _isLoadingMore,
                                hasMore: _hasMore,
                                onLoadMore: _loadMore,
                              ),
                            ],
                          ),
                        ),
            ),
          ],
        ),
      ),
    );
  }
}

String formatFilmographyTitle(int totalCount) {
  return totalCount > 0 ? 'Filmography ($totalCount)' : 'Filmography';
}

class MobileStaffProfileScreen extends StatefulWidget {
  const MobileStaffProfileScreen({
    super.key,
    required this.staffId,
    this.initialName = '',
    this.initialAvatarUrl = '',
    this.staffInfoLoader,
    this.staffSubjectsLoader,
  });

  final String staffId;
  final String initialName;
  final String initialAvatarUrl;
  final Future<StaffProfileInfo?> Function(String staffId)? staffInfoLoader;
  final Future<StaffSubjectListResult> Function({
    required String staffId,
    int start,
    int end,
  })? staffSubjectsLoader;

  @override
  State<MobileStaffProfileScreen> createState() =>
      _MobileStaffProfileScreenState();
}

class _MobileStaffProfileScreenState extends State<MobileStaffProfileScreen> {
  final ScrollController _scrollController = ScrollController();

  StaffProfileInfo? _profile;
  List<MovieItem> _items = const [];
  int _totalCount = 0;
  bool _bioExpanded = false;
  bool _isLoading = true;
  bool _isLoadingMore = false;
  bool _hasMore = false;

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
    AppStorageService.instance.ensureLoaded();
    _loadInitial();
  }

  @override
  void dispose() {
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  void _onScroll() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels >= pos.maxScrollExtent - 340) {
      _loadMore();
    }
  }

  Future<void> _loadInitial() async {
    setState(() => _isLoading = true);
    final infoLoader = widget.staffInfoLoader ?? MovieBoxBffService.fetchStaffInfo;
    final subjectsLoader =
        widget.staffSubjectsLoader ?? MovieBoxBffService.fetchStaffSubjectList;
    final results = await Future.wait([
      infoLoader(widget.staffId),
      subjectsLoader(
        staffId: widget.staffId,
        start: 1,
        end: 12,
      ),
    ]);
    if (!mounted) return;
    final profile = results[0] as StaffProfileInfo?;
    final listRes = results[1] as StaffSubjectListResult;
    setState(() {
      _profile = profile;
      _items = listRes.items;
      _totalCount = listRes.totalCount > 0
          ? listRes.totalCount
          : (profile?.subjectNum ?? listRes.items.length);
      _hasMore = listRes.hasMore && listRes.items.isNotEmpty;
      _isLoading = false;
    });
  }

  Future<void> _loadMore() async {
    if (_isLoading || _isLoadingMore || !_hasMore) return;
    setState(() => _isLoadingMore = true);
    final start = _items.length + 1;
    final end = start + 11;
    final subjectsLoader =
        widget.staffSubjectsLoader ?? MovieBoxBffService.fetchStaffSubjectList;
    final res = await subjectsLoader(
      staffId: widget.staffId,
      start: start,
      end: end,
    );
    if (!mounted) return;
    setState(() {
      final seen = _items.map((m) => m.id.isNotEmpty ? m.id : m.title).toSet();
      final unique = res.items
          .where((m) => !seen.contains(m.id.isNotEmpty ? m.id : m.title))
          .toList();
      _items = [..._items, ...unique];
      _hasMore = res.hasMore && unique.isNotEmpty;
      _isLoadingMore = false;
    });
  }

  Widget _buildHeroFallback(String resolvedName) {
    return Container(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Color(0xFF282032), Color(0xFF15131D)],
        ),
      ),
      child: Center(
        child: Semantics(
          label: resolvedName,
          child: const Icon(
            Icons.person_rounded,
            color: Color(0xFF71717A),
            size: 88,
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final media = MediaQuery.of(context);
    final topPadding = media.padding.top;
    final bottomPadding = media.padding.bottom;
    final heroHeight = 360.0 + topPadding;
    final screenWidth = media.size.width;
    final skeletonColumns =
        screenWidth >= 820 ? 5 : (screenWidth >= 560 ? 4 : 3);

    final resolvedName = _profile?.name.isNotEmpty == true
        ? _profile!.name
        : (widget.initialName.isNotEmpty ? widget.initialName : 'Artist');
    final resolvedAvatar = _profile?.avatarUrl.isNotEmpty == true
        ? _profile!.avatarUrl
        : widget.initialAvatarUrl;
    final roleText = (_profile?.staffTypes ?? const [])
        .where((r) => r.trim().isNotEmpty)
        .join(' • ');
    final filmographyTitle = formatFilmographyTitle(_totalCount);

    return Scaffold(
      backgroundColor: clay.canvas,
      body: Stack(
        children: [
          CustomScrollView(
            controller: _scrollController,
            cacheExtent: 700,
            slivers: [
              SliverToBoxAdapter(
                child: Stack(
                  children: [
                    SizedBox(
                      width: double.infinity,
                      height: heroHeight,
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          if (resolvedAvatar.isNotEmpty)
                            CachedNetworkImage(
                              imageUrl: resolvedAvatar,
                              fit: BoxFit.cover,
                              alignment: Alignment.topCenter,
                              placeholder: (_, __) =>
                                  _buildHeroFallback(resolvedName),
                              errorWidget: (_, __, ___) =>
                                  _buildHeroFallback(resolvedName),
                            )
                          else
                            _buildHeroFallback(resolvedName),
                          // Top contrast scrim under status icons & floating back button
                          Positioned(
                            top: 0,
                            left: 0,
                            right: 0,
                            height: topPadding + 76,
                            child: const DecoratedBox(
                              decoration: BoxDecoration(
                                gradient: LinearGradient(
                                  begin: Alignment.topCenter,
                                  end: Alignment.bottomCenter,
                                  colors: [
                                    Color(0x7A000000),
                                    Colors.transparent,
                                  ],
                                ),
                              ),
                            ),
                          ),
                          // Bottom dark gradient scrim behind name, role & favorite toggle
                          const Positioned(
                            left: 0,
                            right: 0,
                            bottom: 0,
                            height: 190,
                            child: DecoratedBox(
                              decoration: BoxDecoration(
                                gradient: LinearGradient(
                                  begin: Alignment.topCenter,
                                  end: Alignment.bottomCenter,
                                  colors: [
                                    Colors.transparent,
                                    Color(0x8F000000),
                                    Color(0xE6000000),
                                  ],
                                ),
                              ),
                            ),
                          ),
                          // Overlaid actor name, role subtitle & favorite action
                          Positioned(
                            left: 18,
                            right: 10,
                            bottom: 34,
                            child: Row(
                              crossAxisAlignment: CrossAxisAlignment.center,
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Text(
                                        resolvedName,
                                        maxLines: 2,
                                        overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(
                                          color: Colors.white,
                                          fontSize: 24,
                                          height: 1.2,
                                          fontWeight: FontWeight.w800,
                                        ),
                                      ),
                                      if (roleText.isNotEmpty) ...[
                                        const SizedBox(height: 3),
                                        Text(
                                          roleText,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: const TextStyle(
                                            color: Color(0xC7FFFFFF),
                                            fontSize: 13.5,
                                            fontWeight: FontWeight.w400,
                                          ),
                                        ),
                                      ],
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 8),
                                ListenableBuilder(
                                  listenable: AppStorageService.instance,
                                  builder: (context, _) {
                                    final isFav = AppStorageService.instance
                                        .isFavoriteStaff(widget.staffId);
                                    return SizedBox(
                                      width: 48,
                                      height: 48,
                                      child: IconButton(
                                        tooltip: isFav
                                            ? 'Remove favorite star'
                                            : 'Favorite star',
                                        onPressed: () {
                                          AppStorageService.instance
                                              .toggleFavoriteStaff(
                                            widget.staffId,
                                          );
                                        },
                                        icon: Icon(
                                          isFav
                                              ? Icons.favorite_rounded
                                              : Icons.favorite_border_rounded,
                                          color: isFav
                                              ? ClayPalette.movieBoxRed
                                              : Colors.white,
                                          size: 25,
                                        ),
                                      ),
                                    );
                                  },
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                    // Rounded-top sheet overlapping the bottom 20px of the hero photo
                    Padding(
                      padding: EdgeInsets.only(top: heroHeight - 20),
                      child: Container(
                        width: double.infinity,
                        decoration: BoxDecoration(
                          color: clay.canvas,
                          borderRadius: const BorderRadius.vertical(
                            top: Radius.circular(20),
                          ),
                        ),
                        padding: const EdgeInsets.fromLTRB(16, 18, 16, 10),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              filmographyTitle,
                              style: TextStyle(
                                color: clay.textPrimary,
                                fontSize: 18,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            if (_profile?.description.isNotEmpty == true) ...[
                              const SizedBox(height: 8),
                              GestureDetector(
                                onTap: () => setState(
                                  () => _bioExpanded = !_bioExpanded,
                                ),
                                child: Text(
                                  _profile!.description,
                                  maxLines: _bioExpanded ? null : 3,
                                  overflow: _bioExpanded
                                      ? TextOverflow.visible
                                      : TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: clay.textSecondary,
                                    fontSize: 13,
                                    height: 1.4,
                                  ),
                                ),
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              if (_isLoading)
                SliverPadding(
                  padding: const EdgeInsets.fromLTRB(14, 4, 14, 24),
                  sliver: SliverGrid(
                    gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: skeletonColumns,
                      mainAxisSpacing: 10,
                      crossAxisSpacing: 8,
                      childAspectRatio: 0.56,
                    ),
                    delegate: SliverChildBuilderDelegate(
                      (_, __) => const ClayShimmerBox(radius: 12),
                      childCount: 9,
                    ),
                  ),
                )
              else if (_items.isEmpty)
                SliverFillRemaining(
                  hasScrollBody: false,
                  child: _MobileBffEmptyRetry(
                    clay: clay,
                    message: 'No titles found for $resolvedName.',
                    onRetry: _loadInitial,
                  ),
                )
              else ...[
                ClayMovieSliverGrid(
                  items: _items,
                  onMovieTap: (movie) {
                    final idx = _items.indexWhere((m) => m.id == movie.id);
                    Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => PlayerDetailScreen(
                          movie: movie,
                          server: AppServer.server1,
                          playlist: _items,
                          initialPlaylistIndex: idx >= 0 ? idx : 0,
                        ),
                      ),
                    );
                  },
                ),
                ClayGridLoadMoreSliver(
                  isLoadingMore: _isLoadingMore,
                  hasMore: _hasMore,
                  onLoadMore: _loadMore,
                ),
                SliverToBoxAdapter(
                  child: SizedBox(height: bottomPadding + 16),
                ),
              ],
            ],
          ),
          // Floating circular translucent Back button inside top safe area
          Positioned(
            top: topPadding + 10,
            left: 14,
            child: Material(
              color: const Color(0x70000000),
              shape: const CircleBorder(
                side: BorderSide(color: Color(0x28FFFFFF), width: 1),
              ),
              clipBehavior: Clip.antiAlias,
              child: SizedBox(
                width: 48,
                height: 48,
                child: IconButton(
                  tooltip: 'Back',
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const Icon(
                    Icons.arrow_back_rounded,
                    color: Colors.white,
                    size: 22,
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _MobileBffTopBar extends StatelessWidget {
  const _MobileBffTopBar({
    required this.title,
    required this.accentColor,
  });

  final String title;
  final Color accentColor;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 10, 16, 10),
      child: Row(
        children: [
          ClayIconButton(
            icon: Icons.arrow_back_rounded,
            tooltip: 'Back',
            onTap: () => Navigator.of(context).pop(),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: ClayContainer(
              radius: 18,
              depth: 0.78,
              color: clay.surfaceElevated,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
              child: Row(
                children: [
                  Container(
                    width: 5,
                    height: 18,
                    decoration: ClayDecorations.crimsonOrb(
                      radius: 99,
                      depth: 0.4,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                        letterSpacing: -0.2,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _MobileBffEmptyRetry extends StatelessWidget {
  const _MobileBffEmptyRetry({
    required this.clay,
    required this.message,
    required this.onRetry,
  });

  final ClayColors clay;
  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: ClayContainer(
          radius: 24,
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.movie_filter_rounded,
                size: 40,
                color: ClayPalette.movieBoxRed,
              ),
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
                icon: Icons.refresh_rounded,
                selected: true,
                accentColor: ClayPalette.movieBoxRed,
                onTap: onRetry,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Widget _buildSkeletonGrid(BuildContext context) {
  final screenWidth = MediaQuery.sizeOf(context).width;
  final columns = screenWidth >= 820 ? 5 : (screenWidth >= 560 ? 4 : 3);
  return CustomScrollView(
    slivers: [
      SliverPadding(
        padding: const EdgeInsets.all(16),
        sliver: SliverGrid(
          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: columns,
            mainAxisSpacing: 14,
            crossAxisSpacing: 12,
            childAspectRatio: 0.62,
          ),
          delegate: SliverChildBuilderDelegate(
            (_, __) => const ClayShimmerBox(radius: 12),
            childCount: 12,
          ),
        ),
      ),
    ],
  );
}
