import 'dart:async';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_music_player_sheet.dart';
import '../widgets/clay_widgets.dart';
import 'player_detail_screen.dart';

class SearchScreen extends StatefulWidget {
  const SearchScreen({
    super.key,
    this.initialServer = AppServer.server1,
  });

  final AppServer initialServer;

  @override
  State<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends State<SearchScreen> {
  static const List<String> _quickQueries = [
    'Avengers',
    'Hindi',
    'Action',
    'Anime',
    'Romance',
    'Arijit Singh',
  ];

  final TextEditingController _queryController = TextEditingController();
  final FocusNode _focusNode = FocusNode();
  final ScrollController _scrollController = ScrollController();

  late AppServer _selectedServer = widget.initialServer;
  Timer? _suggestDebounce;

  bool _isSearching = false;
  bool _isLoadingMore = false;
  bool _hasSearched = false;
  bool _hasMore = false;
  int _page = 1;
  String _activeQuery = '';

  List<String> _suggestions = [];
  final List<String> _recentSearches = [];
  List<MovieItem> _videoResults = [];
  List<SaavnSongTrack> _saavnResults = [];

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
  }

  @override
  void dispose() {
    _suggestDebounce?.cancel();
    _queryController.dispose();
    _focusNode.dispose();
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  void _onScroll() {
    if (!_scrollController.hasClients) return;
    final pos = _scrollController.position;
    if (pos.pixels < pos.maxScrollExtent - 320) return;
    _loadMore();
  }

  void _onQueryChanged(String value) {
    setState(() {});
    _suggestDebounce?.cancel();
    final trimmed = value.trim();
    if (trimmed.length < 2) {
      setState(() => _suggestions = []);
      return;
    }
    _suggestDebounce = Timer(const Duration(milliseconds: 300), () async {
      List<String> list = [];
      switch (_selectedServer) {
        case AppServer.server1:
          list = await MovieBoxApiService.fetchSearchSuggestions(trimmed);
        case AppServer.server3:
          list = await LookrApiService.fetchSearchSuggestions(trimmed);
        case AppServer.server5:
          list = await FreeReelsApiService.fetchSearchKeywords(trimmed);
        case AppServer.server4:
        case AppServer.server6:
          list = [];
      }
      if (!mounted) return;
      if (_queryController.text.trim() == trimmed) {
        setState(() => _suggestions = list);
      }
    });
  }

  Future<void> _executeSearch(String rawQuery) async {
    final trimmed = rawQuery.trim();
    if (trimmed.isEmpty) return;
    _suggestDebounce?.cancel();
    _focusNode.unfocus();

    _queryController.text = trimmed;
    _queryController.selection =
        TextSelection.fromPosition(TextPosition(offset: trimmed.length));

    setState(() {
      _activeQuery = trimmed;
      _hasSearched = true;
      _isSearching = true;
      _suggestions = [];
      _page = 1;
      _hasMore = false;
      _videoResults = [];
      _saavnResults = [];
      _recentSearches.removeWhere(
          (e) => e.toLowerCase() == trimmed.toLowerCase());
      _recentSearches.insert(0, trimmed);
      if (_recentSearches.length > 8) {
        _recentSearches.removeLast();
      }
    });

    if (_selectedServer == AppServer.server6) {
      final songs = await JioSaavnApiService.searchSongs(trimmed, page: 1);
      if (!mounted || _activeQuery != trimmed) return;
      setState(() {
        _saavnResults = songs;
        _hasMore = songs.length >= 30;
        _isSearching = false;
      });
      return;
    }

    var results = <MovieItem>[];
    var hasMore = false;

    switch (_selectedServer) {
      case AppServer.server1:
        final (items, more) =
            await MovieBoxApiService.searchMoviesPage(trimmed, page: 1);
        results = items;
        hasMore = more;
      case AppServer.server3:
        final (items, more) =
            await LookrApiService.searchMovies(trimmed, page: 1);
        results = items;
        hasMore = more;
      case AppServer.server4:
        results = await StoryTvApiService.searchShows(trimmed);
        hasMore = false;
      case AppServer.server5:
        results = await FreeReelsApiService.searchDramas(trimmed);
        hasMore = false;
      case AppServer.server6:
        break;
    }

    if (!mounted || _activeQuery != trimmed) return;
    setState(() {
      _videoResults = results;
      _hasMore = hasMore;
      _isSearching = false;
    });
  }

  Future<void> _loadMore() async {
    if (_isLoadingMore || _isSearching || !_hasMore || _activeQuery.isEmpty) {
      return;
    }
    setState(() => _isLoadingMore = true);
    final nextPage = _page + 1;

    if (_selectedServer == AppServer.server6) {
      final songs = await JioSaavnApiService.searchSongs(
        _activeQuery,
        page: nextPage,
      );
      if (!mounted) return;
      setState(() {
        final existing = _saavnResults.map((e) => e.id).toSet();
        _saavnResults = [
          ..._saavnResults,
          ...songs.where((e) => !existing.contains(e.id)),
        ];
        _page = nextPage;
        _hasMore = songs.length >= 30;
        _isLoadingMore = false;
      });
      return;
    }

    var fetched = <MovieItem>[];
    var more = false;
    switch (_selectedServer) {
      case AppServer.server1:
        final (items, m) = await MovieBoxApiService.searchMoviesPage(
          _activeQuery,
          page: nextPage,
        );
        fetched = items;
        more = m;
      case AppServer.server3:
        final (items, m) = await LookrApiService.searchMovies(
          _activeQuery,
          page: nextPage,
        );
        fetched = items;
        more = m;
      case AppServer.server4:
      case AppServer.server5:
      case AppServer.server6:
        break;
    }

    if (!mounted) return;
    setState(() {
      final existing = _videoResults.map((e) => e.id).toSet();
      _videoResults = [
        ..._videoResults,
        ...fetched.where((e) => !existing.contains(e.id)),
      ];
      _page = nextPage;
      _hasMore = more && fetched.isNotEmpty;
      _isLoadingMore = false;
    });
  }

  void _switchServer(AppServer server) {
    if (_selectedServer == server) return;
    setState(() {
      _selectedServer = server;
      _suggestions = [];
    });
    final q = _queryController.text.trim();
    if (_hasSearched && q.isNotEmpty) {
      _executeSearch(q);
    } else if (q.length >= 2) {
      _onQueryChanged(q);
    }
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: Column(
        children: [
          _buildSearchHeader(context, clay),
          _buildServerFilterStrip(clay),
          Expanded(
            child: _buildBody(context, clay),
          ),
        ],
      ),
    );
  }

  Widget _buildSearchHeader(BuildContext context, ClayColors clay) {
    return SafeArea(
      bottom: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 10, 14, 8),
        child: Row(
          children: [
            ClayIconButton(
              icon: Icons.arrow_back_rounded,
              tooltip: 'Back',
              onTap: () => Navigator.of(context).pop(),
            ),
            const SizedBox(width: 6),
            Expanded(
              child: Container(
                height: 48,
                decoration: ClayDecorations.inset(clay, radius: 18),
                padding: const EdgeInsets.symmetric(horizontal: 12),
                child: Row(
                  children: [
                    Icon(
                      Icons.search_rounded,
                      color: _selectedServer.accentColor,
                      size: 20,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: TextField(
                        controller: _queryController,
                        focusNode: _focusNode,
                        textInputAction: TextInputAction.search,
                        style: TextStyle(
                          color: clay.textPrimary,
                          fontSize: 14,
                          fontWeight: FontWeight.w600,
                        ),
                        decoration: InputDecoration(
                          isDense: true,
                          border: InputBorder.none,
                          hintText: 'Search ${_selectedServer.title}...',
                          hintStyle: TextStyle(
                            color: clay.textMuted,
                            fontSize: 13.5,
                          ),
                        ),
                        onChanged: _onQueryChanged,
                        onSubmitted: _executeSearch,
                      ),
                    ),
                    if (_queryController.text.isNotEmpty)
                      GestureDetector(
                        onTap: () {
                          _queryController.clear();
                          setState(() {
                            _suggestions = [];
                            _hasSearched = false;
                            _videoResults = [];
                            _saavnResults = [];
                            _activeQuery = '';
                          });
                        },
                        child: Padding(
                          padding: const EdgeInsets.all(6),
                          child: Icon(
                            Icons.close_rounded,
                            size: 18,
                            color: clay.textSecondary,
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 8),
            ClayTapScale(
              onTap: () => _executeSearch(_queryController.text),
              child: Container(
                height: 44,
                padding: const EdgeInsets.symmetric(horizontal: 14),
                alignment: Alignment.center,
                decoration: ClayDecorations.crimsonOrb(radius: 15, depth: 0.7),
                child: const Text(
                  'Go',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildServerFilterStrip(ClayColors clay) {
    return SizedBox(
      height: 50,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
        itemCount: AppServer.values.length,
        separatorBuilder: (_, __) => const SizedBox(width: 8),
        itemBuilder: (context, index) {
          final srv = AppServer.values[index];
          return ClayPillChip(
            label: srv.title,
            selected: srv == _selectedServer,
            accentColor: srv.accentColor,
            onTap: () => _switchServer(srv),
          );
        },
      ),
    );
  }

  Widget _buildBody(BuildContext context, ClayColors clay) {
    if (_suggestions.isNotEmpty && !_isSearching) {
      return ListView.separated(
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 24),
        itemCount: _suggestions.length,
        separatorBuilder: (_, __) => const SizedBox(height: 8),
        itemBuilder: (context, index) {
          final word = _suggestions[index];
          return ClayTapScale(
            onTap: () => _executeSearch(word),
            child: ClayContainer(
              radius: 16,
              depth: 0.65,
              color: clay.surfaceElevated,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
              child: Row(
                children: [
                  Icon(
                    Icons.search_rounded,
                    size: 18,
                    color: _selectedServer.accentColor,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Text(
                      word,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 14,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                  Icon(
                    Icons.north_west_rounded,
                    size: 16,
                    color: clay.textMuted,
                  ),
                ],
              ),
            ),
          );
        },
      );
    }

    if (_isSearching) {
      return CustomScrollView(
        slivers: [
          SliverPadding(
            padding: const EdgeInsets.all(16),
            sliver: SliverGrid(
              gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                crossAxisCount: 3,
                mainAxisSpacing: 14,
                crossAxisSpacing: 12,
                childAspectRatio: 0.56,
              ),
              delegate: SliverChildBuilderDelegate(
                (_, __) => const ClayShimmerBox(radius: 18),
                childCount: 9,
              ),
            ),
          ),
        ],
      );
    }

    if (!_hasSearched) {
      return ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          if (_recentSearches.isNotEmpty) ...[
            const ClaySectionHeader(
              title: 'Recent Searches',
              padding: EdgeInsets.only(bottom: 10),
            ),
            Wrap(
              spacing: 10,
              runSpacing: 10,
              children: _recentSearches
                  .map(
                    (q) => ClayPillChip(
                      label: q,
                      icon: Icons.history_rounded,
                      selected: false,
                      accentColor: _selectedServer.accentColor,
                      onTap: () => _executeSearch(q),
                    ),
                  )
                  .toList(),
            ),
            const SizedBox(height: 22),
          ],
          const ClaySectionHeader(
            title: 'Popular Searches',
            padding: EdgeInsets.only(bottom: 10),
          ),
          Wrap(
            spacing: 10,
            runSpacing: 10,
            children: _quickQueries
                .map(
                  (q) => ClayPillChip(
                    label: q,
                    icon: Icons.trending_up_rounded,
                    selected: false,
                    accentColor: _selectedServer.accentColor,
                    onTap: () => _executeSearch(q),
                  ),
                )
                .toList(),
          ),
        ],
      );
    }

    if (_selectedServer == AppServer.server6) {
      if (_saavnResults.isEmpty) {
        return _buildNoResults(clay);
      }
      return CustomScrollView(
        controller: _scrollController,
        cacheExtent: 600,
        slivers: [
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 20),
            sliver: SliverList(
              delegate: SliverChildBuilderDelegate(
                (context, index) {
                  final track = _saavnResults[index];
                  return Padding(
                    padding: const EdgeInsets.only(bottom: 12),
                    child: ClayTapScale(
                      onTap: () => showClayMusicPlayerSheet(
                        context,
                        initialTracks: _saavnResults,
                        initialIndex: index,
                      ),
                      child: ClayContainer(
                        radius: 18,
                        depth: 0.75,
                        color: clay.surfaceElevated,
                        padding: const EdgeInsets.all(10),
                        child: Row(
                          children: [
                            ClipRRect(
                              borderRadius: BorderRadius.circular(12),
                              child: CachedNetworkImage(
                                imageUrl: track.imageUrl,
                                width: 54,
                                height: 54,
                                memCacheWidth: 160,
                                fit: BoxFit.cover,
                                placeholder: (_, __) => Container(
                                  width: 54,
                                  height: 54,
                                  color: clay.canvasDeep,
                                ),
                                errorWidget: (_, __, ___) => Container(
                                  width: 54,
                                  height: 54,
                                  color: clay.surface,
                                  child: const Icon(
                                    Icons.music_note_rounded,
                                    color: ClayPalette.emerald,
                                  ),
                                ),
                              ),
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Text(
                                track.title,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: clay.textPrimary,
                                  fontSize: 14,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                            const SizedBox(width: 10),
                            Container(
                              width: 36,
                              height: 36,
                              decoration: const BoxDecoration(
                                color: ClayPalette.emerald,
                                shape: BoxShape.circle,
                              ),
                              child: const Icon(
                                Icons.play_arrow_rounded,
                                color: Colors.white,
                                size: 22,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  );
                },
                childCount: _saavnResults.length,
              ),
            ),
          ),
          ClayGridLoadMoreSliver(
            isLoadingMore: _isLoadingMore,
            hasMore: _hasMore,
            accentColor: ClayPalette.emerald,
            onLoadMore: _loadMore,
          ),
        ],
      );
    }

    if (_videoResults.isEmpty) {
      return _buildNoResults(clay);
    }

    return CustomScrollView(
      controller: _scrollController,
      cacheExtent: 650,
      slivers: [
        const SliverToBoxAdapter(child: SizedBox(height: 8)),
        ClayMovieSliverGrid(
          items: _videoResults,
          onMovieTap: (movie) {
            Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => PlayerDetailScreen(
                  movie: movie,
                  server: _selectedServer,
                ),
              ),
            );
          },
        ),
        ClayGridLoadMoreSliver(
          isLoadingMore: _isLoadingMore,
          hasMore: _hasMore,
          accentColor: _selectedServer.accentColor,
          onLoadMore: _loadMore,
        ),
      ],
    );
  }

  Widget _buildNoResults(ClayColors clay) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: ClayContainer(
          radius: 26,
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                Icons.search_off_rounded,
                size: 42,
                color: _selectedServer.accentColor,
              ),
              const SizedBox(height: 12),
              Text(
                'No results found on ${_selectedServer.title}',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 15.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Try a shorter keyword or switch to another server above.',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textSecondary,
                  fontSize: 12.5,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
