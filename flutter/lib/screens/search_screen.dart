import 'dart:async';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import '../services/app_storage_service.dart';
import '../services/freereels_api_service.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/kukutv_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/moviebox_bff_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_widgets.dart';
import 'mobile_bff_pages.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';
import 'saavn_collection_screen.dart';

class SearchScreen extends StatefulWidget {
  const SearchScreen({
    super.key,
    this.initialServer = AppServer.server1,
    this.initialQuery = '',
    this.movieBoxSearchOverride,
    this.lookrSearchOverride,
    this.storyTvSearchOverride,
    this.kukuTvSearchOverride,
    this.saavnSearchOverride,
    this.saavnMediaSearchOverride,
  });

  final AppServer initialServer;
  final String initialQuery;
  final Future<(List<MovieItem>, bool)> Function(
    String query,
    MovieBoxSearchTab tab,
    int page,
  )? movieBoxSearchOverride;
  final Future<(List<MovieItem>, bool)> Function(String query, int page)?
      lookrSearchOverride;
  final Future<(List<MovieItem>, bool)> Function(String query, int page)?
      storyTvSearchOverride;
  final Future<KukuTvSearchResult> Function(
    String query,
    String languageId,
    int page,
  )? kukuTvSearchOverride;
  final Future<List<SaavnSongTrack>> Function(String query, int page)?
      saavnSearchOverride;
  final Future<List<SaavnMediaItem>> Function(
    String query,
    SaavnMediaType type,
    int page,
  )? saavnMediaSearchOverride;

  @override
  State<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends State<SearchScreen> {
  static const List<String> _saavnFilterLabels = [
    'Music',
    'Album',
    'Playlist',
    'Artist',
  ];

  final TextEditingController _queryController = TextEditingController();
  final FocusNode _focusNode = FocusNode();
  final ScrollController _scrollController = ScrollController();

  late final AppServer _selectedServer = widget.initialServer;
  Timer? _suggestDebounce;

  bool _isSearching = false;
  bool _isLoadingMore = false;
  bool _hasSearched = false;
  bool _hasMore = false;
  int _page = 1;
  int _searchGeneration = 0;
  String _activeQuery = '';
  String? _freeReelsCursor;

  MovieBoxSearchTab _selectedMovieBoxTab = MovieBoxSearchTab.all;
  int _selectedSaavnFilter = 0;
  List<KukuTvSearchLanguage> _kukuTvLanguages =
      KukuTvApiService.defaultSearchLanguages;
  String _selectedKukuTvLanguageId = '1';

  List<String> _suggestions = [];
  List<MovieItem> _videoResults = [];
  List<SaavnSongTrack> _saavnResults = [];
  List<SaavnMediaItem> _saavnMediaResults = [];

  @override
  void initState() {
    super.initState();
    AppStorageService.instance.ensureLoaded();
    _scrollController.addListener(_onScroll);
    final prefill = widget.initialQuery.trim();
    if (prefill.isNotEmpty) {
      _queryController.text = prefill;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) {
          unawaited(_executeSearch(prefill));
        }
      });
    }
  }

  @override
  void dispose() {
    _searchGeneration++;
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
          final primary = await MovieBoxBffService.fetchSearchSuggestions(trimmed);
          list = primary.isNotEmpty
              ? primary
              : await MovieBoxApiService.fetchSearchSuggestions(trimmed);
        case AppServer.server3:
          list = await LookrApiService.fetchSearchSuggestions(trimmed);
        case AppServer.server4:
          list = await StoryTvApiService.fetchSearchSuggestions(trimmed);
        case AppServer.server5:
          list = await FreeReelsApiService.fetchSearchKeywords(trimmed);
        case AppServer.server6:
          list = [];
        case AppServer.server7:
          list = await KukuTvApiService.fetchSearchSuggestions(trimmed);
      }
      if (!mounted) return;
      if (_queryController.text.trim() == trimmed) {
        setState(() => _suggestions = list);
      }
    });
  }

  Future<void> _confirmClearRecentSearches(BuildContext context) async {
    final recent =
        AppStorageService.instance.recentSearchesFor(_selectedServer);
    if (recent.isEmpty) return;

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) {
        final clay = ctx.clay;
        return AlertDialog(
          backgroundColor: clay.surfaceElevated,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          title: Text(
            'Clear Recent Searches',
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          content: Text(
            'Do you want to clear all recent searches?',
            style: TextStyle(
              color: clay.textSecondary,
              fontSize: 13.5,
              fontWeight: FontWeight.w600,
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: const Text('No'),
            ),
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(true),
              child: const Text(
                'Yes',
                style: TextStyle(
                  color: ClayPalette.movieBoxRed,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
    if (confirmed == true) {
      await AppStorageService.instance.clearRecentSearches(_selectedServer);
    }
  }

  SaavnMediaType get _activeSaavnMediaType {
    switch (_selectedSaavnFilter) {
      case 1:
        return SaavnMediaType.album;
      case 2:
        return SaavnMediaType.playlist;
      case 3:
        return SaavnMediaType.artist;
      case 0:
      default:
        return SaavnMediaType.song;
    }
  }

  Future<void> _executeSaavnSearch(
    String query, {
    required int page,
    int? generation,
  }) async {
    final requestGen = generation ?? (page == 1 ? ++_searchGeneration : _searchGeneration);
    final filterTab = _selectedSaavnFilter;
    final mediaType = _activeSaavnMediaType;

    if (page == 1) {
      setState(() {
        _isSearching = true;
        _isLoadingMore = false;
        _page = 1;
        _hasMore = false;
        _saavnResults = [];
        _saavnMediaResults = [];
      });
    }

    if (filterTab == 0) {
      final songs = widget.saavnSearchOverride != null
          ? await widget.saavnSearchOverride!(query, page)
          : await JioSaavnApiService.searchSongs(query, page: page);
      if (!mounted ||
          requestGen != _searchGeneration ||
          _activeQuery != query ||
          _selectedSaavnFilter != filterTab) {
        return;
      }
      setState(() {
        var added = 0;
        if (page == 1) {
          _saavnResults = songs;
          added = songs.length;
        } else {
          final existing = _saavnResults.map((e) => e.id).toSet();
          final fresh =
              songs.where((e) => !existing.contains(e.id)).toList();
          added = fresh.length;
          _saavnResults = [..._saavnResults, ...fresh];
        }
        _page = page;
        _hasMore = added > 0;
        _isSearching = false;
        _isLoadingMore = false;
      });
      return;
    }

    final mediaItems = widget.saavnMediaSearchOverride != null
        ? await widget.saavnMediaSearchOverride!(query, mediaType, page)
        : switch (mediaType) {
            SaavnMediaType.album =>
              await JioSaavnApiService.searchAlbums(query, page: page),
            SaavnMediaType.playlist =>
              await JioSaavnApiService.searchPlaylists(query, page: page),
            SaavnMediaType.artist =>
              await JioSaavnApiService.searchArtists(query, page: page),
            SaavnMediaType.song => <SaavnMediaItem>[],
          };

    if (!mounted ||
        requestGen != _searchGeneration ||
        _activeQuery != query ||
        _selectedSaavnFilter != filterTab) {
      return;
    }
    setState(() {
      var added = 0;
      if (page == 1) {
        _saavnMediaResults = mediaItems;
        added = mediaItems.length;
      } else {
        final existing = _saavnMediaResults.map((e) => e.id).toSet();
        final fresh =
            mediaItems.where((e) => !existing.contains(e.id)).toList();
        added = fresh.length;
        _saavnMediaResults = [..._saavnMediaResults, ...fresh];
      }
      _page = page;
      _hasMore = added > 0;
      _isSearching = false;
      _isLoadingMore = false;
    });
  }

  Future<(List<MovieItem>, bool)> _fetchMovieBoxPage(
    String query, {
    required MovieBoxSearchTab tab,
    required int page,
  }) async {
    if (widget.movieBoxSearchOverride != null) {
      return widget.movieBoxSearchOverride!(query, tab, page);
    }
    final bffResult = await MovieBoxBffService.searchV2(
      query,
      tab: tab,
      page: page,
      perPage: 20,
    );
    if (bffResult.isSuccess) {
      return (bffResult.items, bffResult.hasMore);
    }
    final (fallbackItems, fallbackMore) =
        await MovieBoxApiService.searchMoviesPage(query, page: page);
    return (
      MovieBoxBffService.filterFallbackSearchItems(fallbackItems, tab),
      fallbackMore,
    );
  }

  Future<void> _executeMovieBoxTabSearch(
    String query, {
    required MovieBoxSearchTab tab,
    required int page,
    int? generation,
  }) async {
    final requestGen =
        generation ?? (page == 1 ? ++_searchGeneration : _searchGeneration);

    if (page == 1) {
      setState(() {
        _isSearching = true;
        _isLoadingMore = false;
        _page = 1;
        _hasMore = false;
        _videoResults = [];
      });
    }

    final (items, more) = await _fetchMovieBoxPage(
      query,
      tab: tab,
      page: page,
    );
    if (!mounted ||
        requestGen != _searchGeneration ||
        _activeQuery != query ||
        _selectedMovieBoxTab != tab) {
      return;
    }

    setState(() {
      if (page == 1) {
        _videoResults = items;
      } else {
        final existing = _videoResults
            .map((e) => '${e.id.isNotEmpty ? e.id : e.title}_${e.source}')
            .toSet();
        final fresh = items
            .where((e) => !existing
                .contains('${e.id.isNotEmpty ? e.id : e.title}_${e.source}'))
            .toList();
        _videoResults = [..._videoResults, ...fresh];
      }
      _page = page;
      _hasMore = more && items.isNotEmpty;
      _isSearching = false;
      _isLoadingMore = false;
    });
  }

  Future<void> _executeKukuTvLanguageSearch(
    String query, {
    required String languageId,
    required int page,
    int? generation,
  }) async {
    final requestGen =
        generation ?? (page == 1 ? ++_searchGeneration : _searchGeneration);
    final effectiveLangId =
        languageId.trim().isNotEmpty ? languageId.trim() : '1';

    if (page == 1) {
      setState(() {
        _isSearching = true;
        _isLoadingMore = false;
        _page = 1;
        _hasMore = false;
        _videoResults = [];
      });
    }

    KukuTvSearchResult result;
    try {
      result = widget.kukuTvSearchOverride != null
          ? await widget.kukuTvSearchOverride!(query, effectiveLangId, page)
          : await KukuTvApiService.searchShowsWithLanguages(
              query,
              languageId: effectiveLangId,
              page: page,
            ).timeout(const Duration(seconds: 10));
    } catch (_) {
      result = const KukuTvSearchResult();
    }

    if (!mounted ||
        requestGen != _searchGeneration ||
        _activeQuery != query ||
        _selectedKukuTvLanguageId != effectiveLangId) {
      return;
    }

    setState(() {
      if (result.languages.isNotEmpty) {
        _kukuTvLanguages = result.languages;
      }
      if (page == 1) {
        _videoResults = result.items;
        _hasMore = result.hasMore && result.items.length >= 20;
      } else {
        final existing = _videoResults.map((e) => e.id).toSet();
        final fresh =
            result.items.where((e) => !existing.contains(e.id)).toList();
        if (fresh.isNotEmpty) {
          _videoResults = [..._videoResults, ...fresh];
        }
        _hasMore =
            result.hasMore && result.items.length >= 20 && fresh.isNotEmpty;
      }
      _page = page;
      _isSearching = false;
      _isLoadingMore = false;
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

    final requestGen = ++_searchGeneration;

    setState(() {
      _activeQuery = trimmed;
      _hasSearched = true;
      _isSearching = true;
      _isLoadingMore = false;
      _suggestions = [];
      _page = _selectedServer == AppServer.server4 ? 0 : 1;
      _hasMore = false;
      _freeReelsCursor = null;
      _videoResults = [];
      _saavnResults = [];
      _saavnMediaResults = [];
    });

    unawaited(AppStorageService.instance.addRecentSearch(_selectedServer, trimmed));

    if (_selectedServer == AppServer.server6) {
      await _executeSaavnSearch(trimmed, page: 1, generation: requestGen);
      return;
    }

    if (_selectedServer == AppServer.server1) {
      await _executeMovieBoxTabSearch(
        trimmed,
        tab: _selectedMovieBoxTab,
        page: 1,
        generation: requestGen,
      );
      return;
    }

    if (_selectedServer == AppServer.server7) {
      await _executeKukuTvLanguageSearch(
        trimmed,
        languageId: _selectedKukuTvLanguageId,
        page: 1,
        generation: requestGen,
      );
      return;
    }

    var results = <MovieItem>[];
    var hasMore = false;
    String? frCursor;

    switch (_selectedServer) {
      case AppServer.server1:
        break;
      case AppServer.server3:
        final (items, more) = widget.lookrSearchOverride != null
            ? await widget.lookrSearchOverride!(trimmed, 1)
            : await LookrApiService.searchMovies(trimmed, page: 1);
        results = items;
        hasMore = more;
      case AppServer.server4:
        final (items, more) = widget.storyTvSearchOverride != null
            ? await widget.storyTvSearchOverride!(trimmed, 0)
            : await StoryTvApiService.searchShowsPage(trimmed, page: 0);
        results = items;
        hasMore = more;
      case AppServer.server5:
        final (items, cursor, more) =
            await FreeReelsApiService.searchDramasPage(trimmed);
        results = items;
        frCursor = cursor;
        hasMore = more && cursor != null && cursor.isNotEmpty;
      case AppServer.server6:
      case AppServer.server7:
        break;
    }

    if (!mounted || requestGen != _searchGeneration || _activeQuery != trimmed) {
      return;
    }
    setState(() {
      _videoResults = results;
      _freeReelsCursor = frCursor;
      _hasMore = hasMore;
      _isSearching = false;
    });

    if (_selectedServer == AppServer.server3 && results.length == 1) {
      Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => PlayerDetailScreen(
            movie: results.first,
            server: _selectedServer,
            playlist: results,
            initialPlaylistIndex: 0,
          ),
        ),
      );
    }
  }

  Future<void> _loadMore() async {
    if (_isLoadingMore || _isSearching || !_hasMore || _activeQuery.isEmpty) {
      return;
    }
    final requestGen = _searchGeneration;
    final requestQuery = _activeQuery;
    setState(() => _isLoadingMore = true);
    final nextPage = _page + 1;

    if (_selectedServer == AppServer.server6) {
      await _executeSaavnSearch(
        requestQuery,
        page: nextPage,
        generation: requestGen,
      );
      return;
    }

    if (_selectedServer == AppServer.server1) {
      await _executeMovieBoxTabSearch(
        requestQuery,
        tab: _selectedMovieBoxTab,
        page: nextPage,
        generation: requestGen,
      );
      return;
    }

    if (_selectedServer == AppServer.server7) {
      await _executeKukuTvLanguageSearch(
        requestQuery,
        languageId: _selectedKukuTvLanguageId,
        page: nextPage,
        generation: requestGen,
      );
      return;
    }

    var fetched = <MovieItem>[];
    var more = false;
    String? nextFrCursor = _freeReelsCursor;

    switch (_selectedServer) {
      case AppServer.server1:
        break;
      case AppServer.server3:
        final (items, m) = widget.lookrSearchOverride != null
            ? await widget.lookrSearchOverride!(requestQuery, nextPage)
            : await LookrApiService.searchMovies(
                requestQuery,
                page: nextPage,
              );
        fetched = items;
        more = m;
      case AppServer.server4:
        final (items, m) = widget.storyTvSearchOverride != null
            ? await widget.storyTvSearchOverride!(requestQuery, nextPage)
            : await StoryTvApiService.searchShowsPage(
                requestQuery,
                page: nextPage,
              );
        fetched = items;
        more = m;
      case AppServer.server5:
        final cursor = _freeReelsCursor ?? '';
        if (cursor.isNotEmpty) {
          final (items, newCursor, m) =
              await FreeReelsApiService.searchDramasPage(
            requestQuery,
            nextCursor: cursor,
          );
          fetched = items;
          nextFrCursor = newCursor;
          more = m && newCursor != null && newCursor.isNotEmpty;
        }
      case AppServer.server6:
      case AppServer.server7:
        break;
    }

    if (!mounted ||
        requestGen != _searchGeneration ||
        _activeQuery != requestQuery) {
      return;
    }
    setState(() {
      final existing = _videoResults.map((e) => e.id).toSet();
      _videoResults = [
        ..._videoResults,
        ...fetched.where((e) => !existing.contains(e.id)),
      ];
      _page = nextPage;
      _freeReelsCursor = nextFrCursor;
      _hasMore = more && fetched.isNotEmpty;
      _isLoadingMore = false;
    });
  }

  List<MovieItem> get _filteredVideoResults => _videoResults;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final showFilterTabs = _hasSearched &&
        _suggestions.isEmpty &&
        (_selectedServer == AppServer.server1 ||
            _selectedServer == AppServer.server6 ||
            _selectedServer == AppServer.server7);

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            _buildSearchHeader(context, clay),
            if (showFilterTabs) _buildFilterTabs(),
            Expanded(
              child: _buildBody(context, clay),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSearchHeader(BuildContext context, ClayColors clay) {
    return Padding(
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
                          _saavnMediaResults = [];
                          _activeQuery = '';
                          _freeReelsCursor = null;
                          _hasMore = false;
                          _selectedMovieBoxTab = MovieBoxSearchTab.all;
                          _selectedKukuTvLanguageId = '1';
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
    );
  }

  Widget _buildFilterTabs() {
    if (_selectedServer == AppServer.server6) {
      return Padding(
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 8),
        child: Row(
          children: [
            for (var i = 0; i < _saavnFilterLabels.length; i++) ...[
              if (i > 0) const SizedBox(width: 8),
              Expanded(
                child: ClayPillChip(
                  label: _saavnFilterLabels[i],
                  selected: _selectedSaavnFilter == i,
                  accentColor: _selectedServer.accentColor,
                  borderRadius: 8,
                  expand: true,
                  onTap: () {
                    if (_selectedSaavnFilter == i) return;
                    setState(() => _selectedSaavnFilter = i);
                    if (_activeQuery.isNotEmpty) {
                      _executeSaavnSearch(_activeQuery, page: 1);
                    }
                  },
                ),
              ),
            ],
          ],
        ),
      );
    }

    if (_selectedServer == AppServer.server7) {
      return SizedBox(
        height: 48,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.fromLTRB(14, 0, 14, 8),
          itemCount: _kukuTvLanguages.length,
          separatorBuilder: (_, __) => const SizedBox(width: 8),
          itemBuilder: (context, index) {
            final lang = _kukuTvLanguages[index];
            final cleanLabel = KukuTvApiService.cleanSearchLanguageTitle(
              lang.title,
              slug: lang.slug,
            );
            return ClayPillChip(
              label: cleanLabel,
              selected: _selectedKukuTvLanguageId == lang.id,
              accentColor: _selectedServer.accentColor,
              borderRadius: 8,
              onTap: () {
                if (_selectedKukuTvLanguageId == lang.id) return;
                setState(() => _selectedKukuTvLanguageId = lang.id);
                if (_activeQuery.isNotEmpty) {
                  _executeKukuTvLanguageSearch(
                    _activeQuery,
                    languageId: lang.id,
                    page: 1,
                  );
                }
              },
            );
          },
        ),
      );
    }

    const tabs = MovieBoxSearchTab.values;
    return SizedBox(
      height: 48,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 8),
        itemCount: tabs.length,
        separatorBuilder: (_, __) => const SizedBox(width: 8),
        itemBuilder: (context, index) {
          final tab = tabs[index];
          return ClayPillChip(
            label: tab.label,
            selected: _selectedMovieBoxTab == tab,
            accentColor: _selectedServer.accentColor,
            borderRadius: 8,
            onTap: () {
              if (_selectedMovieBoxTab == tab) return;
              setState(() => _selectedMovieBoxTab = tab);
              if (_activeQuery.isNotEmpty) {
                _executeMovieBoxTabSearch(_activeQuery, tab: tab, page: 1);
              }
            },
          );
        },
      ),
    );
  }

  Widget _buildBody(BuildContext context, ClayColors clay) {
    if (_suggestions.isNotEmpty && !_isSearching) {
      return SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
        child: Wrap(
          spacing: 8,
          runSpacing: 8,
          children: _suggestions
              .map(
                (word) => ClayPillChip(
                  label: word,
                  selected: false,
                  borderRadius: 8,
                  accentColor: _selectedServer.accentColor,
                  onTap: () => _executeSearch(word),
                ),
              )
              .toList(),
        ),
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
                (_, __) => const ClayShimmerBox(radius: 8),
                childCount: 9,
              ),
            ),
          ),
        ],
      );
    }

    if (!_hasSearched) {
      return ListenableBuilder(
        listenable: AppStorageService.instance,
        builder: (context, _) {
          final recent =
              AppStorageService.instance.recentSearchesFor(_selectedServer);
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
            children: [
              ClaySectionHeader(
                title: 'Recent Searches',
                actionLabel: 'Clear All',
                onViewMoreTap: () => _confirmClearRecentSearches(context),
                padding: const EdgeInsets.only(bottom: 10),
              ),
              if (recent.isEmpty)
                Text(
                  'No recent searches yet.',
                  style: TextStyle(
                    color: clay.textSecondary,
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                  ),
                )
              else
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: recent
                      .map(
                        (q) => ClayPillChip(
                          label: q,
                          selected: false,
                          borderRadius: 8,
                          accentColor: _selectedServer.accentColor,
                          onTap: () => _executeSearch(q),
                        ),
                      )
                      .toList(),
                ),
            ],
          );
        },
      );
    }

    final items = _selectedServer == AppServer.server6
        ? (_selectedSaavnFilter == 0
            ? _saavnResults.map((t) => t.toMovieItem()).toList()
            : _saavnMediaResults.map((e) => e.toMovieItem()).toList())
        : _filteredVideoResults;

    if (items.isEmpty) {
      return _buildNoResults(clay);
    }

    return CustomScrollView(
      controller: _scrollController,
      cacheExtent: 650,
      slivers: [
        const SliverToBoxAdapter(child: SizedBox(height: 4)),
        ClayMovieSliverGrid(
          items: items,
          onMovieTap: (movie) {
            if (_selectedServer == AppServer.server6) {
              if (_selectedSaavnFilter == 0) {
                final idx = _saavnResults.indexWhere((t) => t.id == movie.id);
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => MusicPlayerScreen(
                      initialTracks: _saavnResults,
                      initialIndex: idx >= 0 ? idx : 0,
                    ),
                  ),
                );
                return;
              }
              final media = movie.saavnMediaItem;
              if (media != null) {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => SaavnCollectionScreen(mediaItem: media),
                  ),
                );
              }
              return;
            }
            if (_selectedServer == AppServer.server1 &&
                movie.source.toLowerCase() == 'staff') {
              Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => MobileStaffProfileScreen(
                    staffId: movie.id,
                    initialName: movie.title,
                    initialAvatarUrl: movie.coverUrl,
                  ),
                ),
              );
              return;
            }
            final idx =
                _filteredVideoResults.indexWhere((m) => m.id == movie.id);
            Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => PlayerDetailScreen(
                  movie: movie,
                  server: _selectedServer,
                  playlist: _filteredVideoResults,
                  initialPlaylistIndex: idx >= 0 ? idx : 0,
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
          radius: 14,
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
                'Try another tab, shorter keyword, or another server.',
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
