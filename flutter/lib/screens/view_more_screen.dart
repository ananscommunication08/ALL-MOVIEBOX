import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../models/moviebox_bff_models.dart';
import '../services/jiosaavn_api_service.dart';
import '../services/kukutv_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/moviebox_bff_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_widgets.dart';
import 'music_player_screen.dart';
import 'player_detail_screen.dart';
import 'saavn_collection_screen.dart';

class ViewMoreScreen extends StatefulWidget {
  const ViewMoreScreen({
    super.key,
    required this.section,
    this.server = AppServer.server1,
    this.accentColor = ClayPalette.movieBoxRed,
  });

  final CategorySection section;
  final AppServer server;
  final Color accentColor;

  @override
  State<ViewMoreScreen> createState() => _ViewMoreScreenState();
}

class _ViewMoreScreenState extends State<ViewMoreScreen> {
  final ScrollController _scrollController = ScrollController();

  late List<MovieItem> _items;
  int _page = 1;
  bool _isLoadingInitial = false;
  bool _isLoadingMore = false;
  bool _hasMore = false;

  bool get _isSaavnSection => widget.server == AppServer.server6;
  bool get _isStoryTvSection =>
      widget.section.type == 'STORYTV_SECTION' &&
      widget.section.genreTopId.trim().isNotEmpty;
  bool get _isKukuTvSection =>
      widget.section.type == 'KUKUTV_SECTION' &&
      widget.section.genreTopId.trim().isNotEmpty;
  bool get _isMobileTrendingSection =>
      widget.section.type == 'MOBILE_TRENDING' ||
      widget.section.type == 'MOBILE_SHORTS_TRENDING';
  String _sessionId = MobileBffTabFeedState.generateSessionId();

  @override
  void initState() {
    super.initState();
    _items = List<MovieItem>.of(widget.section.items);
    _hasMore = _isSaavnSection ||
        _isMobileTrendingSection ||
        (_isStoryTvSection && (_items.isEmpty || _items.length >= 20)) ||
        (_isKukuTvSection && (_items.isEmpty || _items.length >= 10)) ||
        (!_isStoryTvSection &&
            !_isKukuTvSection &&
            widget.section.genreTopId.trim().isNotEmpty);
    if (_isSaavnSection || _isStoryTvSection) {
      _page = 0;
    } else if (_isKukuTvSection) {
      _page = 1;
    }
    _scrollController.addListener(_onScroll);
    if (_isStoryTvSection) {
      if (_items.isEmpty) {
        _loadInitialStoryTvSection();
      }
    } else if (_isKukuTvSection) {
      if (_items.isEmpty) {
        _loadInitialKukuTvSection();
      }
    } else if (_isMobileTrendingSection) {
      if (_items.isEmpty) {
        _loadInitialMobileTrending();
      } else {
        _page = (_items.length / 12).ceil().clamp(1, 100);
      }
    } else if (widget.section.genreTopId.trim().isNotEmpty) {
      _loadInitialRanking();
    } else if (_isSaavnSection && _items.isEmpty) {
      _loadMore();
    }
  }

  Future<void> _loadInitialKukuTvSection() async {
    final uri = widget.section.genreTopId.trim();
    if (uri.isEmpty) return;
    setState(() => _isLoadingInitial = _items.isEmpty);
    final (fetched, hasMore) =
        await KukuTvApiService.fetchMoreShows(uri, page: 1);
    if (!mounted) return;
    setState(() {
      if (fetched.isNotEmpty) {
        _items = fetched;
      }
      _page = 1;
      _hasMore = hasMore && fetched.isNotEmpty;
      _isLoadingInitial = false;
    });
  }

  Future<void> _loadInitialStoryTvSection() async {
    final sid = widget.section.genreTopId.trim();
    if (sid.isEmpty) return;
    setState(() => _isLoadingInitial = _items.isEmpty);
    final (fetched, hasMore) =
        await StoryTvApiService.fetchSectionShows(sid, page: 0, size: 20);
    if (!mounted) return;
    setState(() {
      if (fetched.isNotEmpty) {
        _items = fetched;
      }
      _page = 0;
      _hasMore = hasMore;
      _isLoadingInitial = false;
    });
  }

  MovieBoxBffTab _resolveMobileTab() {
    final topId = widget.section.genreTopId.trim();
    return MovieBoxBffTab.values.firstWhere(
      (t) => t.trendingTabId == topId || t.operatingTabId == topId,
      orElse: () => MovieBoxBffTab.home,
    );
  }

  Future<void> _loadInitialMobileTrending() async {
    setState(() => _isLoadingInitial = _items.isEmpty);
    _sessionId = MobileBffTabFeedState.generateSessionId();
    final (fetched, hasMore) = widget.section.type == 'MOBILE_SHORTS_TRENDING'
        ? await MovieBoxBffService.fetchShortsMostTrending(
            page: 1,
            sessionId: _sessionId,
            perPage: 12,
          )
        : await MovieBoxBffService.fetchTrendingV2(
            tab: _resolveMobileTab(),
            page: 1,
            sessionId: _sessionId,
            perPage: 12,
          );
    if (!mounted) return;
    setState(() {
      if (fetched.isNotEmpty) {
        final seen = fetched.map((m) => m.id).toSet();
        _items = [
          ...fetched,
          ...widget.section.items.where((m) => !seen.contains(m.id)),
        ];
      }
      _page = 1;
      _hasMore = hasMore;
      _isLoadingInitial = false;
    });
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
    if (pos.pixels >= pos.maxScrollExtent - 360) {
      _loadMore();
    }
  }

  Future<void> _loadInitialRanking() async {
    final topId = widget.section.genreTopId.trim();
    if (topId.isEmpty) return;

    setState(() => _isLoadingInitial = _items.isEmpty);

    final (fetched, hasMore) = await MovieBoxApiService.fetchRankingList(
      genreTopId: topId,
      page: 1,
      perPage: 20,
      isShortCategory: false,
    );

    if (!mounted) return;
    setState(() {
      if (fetched.isNotEmpty) {
        final seen = fetched.map((m) => m.id).toSet();
        _items = [
          ...fetched,
          ...widget.section.items.where((m) => !seen.contains(m.id)),
        ];
      }
      _page = 1;
      _hasMore = hasMore;
      _isLoadingInitial = false;
    });
  }

  Future<void> _loadMore() async {
    if (_isLoadingMore || !_hasMore) return;

    if (_isStoryTvSection) {
      setState(() => _isLoadingMore = true);
      final nextPage = _page + 1;
      final (fetched, hasMore) = await StoryTvApiService.fetchSectionShows(
        widget.section.genreTopId.trim(),
        page: nextPage,
        size: 20,
      );
      if (!mounted) return;
      setState(() {
        final existing = _items.map((e) => e.id).toSet();
        final unique = fetched.where((e) => !existing.contains(e.id)).toList();
        _items = [..._items, ...unique];
        _page = nextPage;
        _hasMore = hasMore && fetched.isNotEmpty;
        _isLoadingMore = false;
      });
      return;
    }

    if (_isKukuTvSection) {
      setState(() => _isLoadingMore = true);
      final nextPage = _page + 1;
      try {
        final (fetched, hasMore) = await KukuTvApiService.fetchMoreShows(
          widget.section.genreTopId.trim(),
          page: nextPage,
        ).timeout(const Duration(seconds: 10));
        if (!mounted) return;
        setState(() {
          final existing = _items.map((e) => e.id).toSet();
          final unique =
              fetched.where((e) => !existing.contains(e.id)).toList();
          if (unique.isNotEmpty) {
            _items = [..._items, ...unique];
          }
          _page = nextPage;
          _hasMore = hasMore && unique.isNotEmpty;
          _isLoadingMore = false;
        });
      } catch (_) {
        if (!mounted) return;
        setState(() => _isLoadingMore = false);
      }
      return;
    }

    if (_isMobileTrendingSection) {
      setState(() => _isLoadingMore = true);
      final nextPage = _page + 1;
      final (fetched, hasMore) =
          widget.section.type == 'MOBILE_SHORTS_TRENDING'
              ? await MovieBoxBffService.fetchShortsMostTrending(
                  page: nextPage,
                  sessionId: _sessionId,
                  perPage: 12,
                )
              : await MovieBoxBffService.fetchTrendingV2(
                  tab: _resolveMobileTab(),
                  page: nextPage,
                  sessionId: _sessionId,
                  perPage: 12,
                );
      if (!mounted) return;
      setState(() {
        final existing = _items.map((e) => e.id).toSet();
        final unique = fetched.where((e) => !existing.contains(e.id)).toList();
        _items = [..._items, ...unique];
        _page = nextPage;
        _hasMore = hasMore && fetched.isNotEmpty;
        _isLoadingMore = false;
      });
      return;
    }

    if (_isSaavnSection) {
      setState(() => _isLoadingMore = true);
      var nextPage = _page + 1;
      var fetched = await JioSaavnApiService.fetchSectionPage(
        widget.section.title,
        page: nextPage,
      );
      if (!mounted) return;
      final existing = _items.map((e) => e.id).toSet();
      var fresh = fetched.where((e) => !existing.contains(e.id)).toList();
      if (fresh.isEmpty && fetched.isNotEmpty && nextPage == 1) {
        nextPage = 2;
        fetched = await JioSaavnApiService.fetchSectionPage(
          widget.section.title,
          page: nextPage,
        );
        if (!mounted) return;
        fresh = fetched.where((e) => !existing.contains(e.id)).toList();
      }
      setState(() {
        if (fresh.isNotEmpty) {
          _items = [..._items, ...fresh];
          _page = nextPage;
        }
        _hasMore = fresh.isNotEmpty;
        _isLoadingMore = false;
      });
      return;
    }

    final topId = widget.section.genreTopId.trim();
    if (topId.isEmpty) return;

    setState(() => _isLoadingMore = true);
    final nextPage = _page + 1;
    final (fetched, hasMore) = await MovieBoxApiService.fetchRankingList(
      genreTopId: topId,
      page: nextPage,
      perPage: 20,
      isShortCategory: false,
    );

    if (!mounted) return;
    setState(() {
      final existing = _items.map((e) => e.id).toSet();
      _items = [
        ..._items,
        ...fetched.where((e) => !existing.contains(e.id)),
      ];
      _page = nextPage;
      _hasMore = hasMore && fetched.isNotEmpty;
      _isLoadingMore = false;
    });
  }

  Future<void> _handleRefresh() async {
    if (_isStoryTvSection) {
      await _loadInitialStoryTvSection();
    } else if (_isKukuTvSection) {
      await _loadInitialKukuTvSection();
    } else if (_isMobileTrendingSection) {
      await _loadInitialMobileTrending();
    } else if (widget.section.genreTopId.trim().isNotEmpty) {
      await _loadInitialRanking();
    } else if (_isSaavnSection) {
      final fetched = await JioSaavnApiService.fetchSectionPage(
        widget.section.title,
        page: 1,
      );
      if (!mounted) return;
      setState(() {
        final seen = fetched.map((m) => m.id).toSet();
        _items = [
          ...fetched,
          ...widget.section.items.where((m) => !seen.contains(m.id)),
        ];
        _page = 1;
        _hasMore = fetched.isNotEmpty;
      });
    }
  }

  Future<void> _retryLoad() async {
    if (_isStoryTvSection) {
      await _loadInitialStoryTvSection();
    } else if (_isKukuTvSection) {
      await _loadInitialKukuTvSection();
    } else if (_isMobileTrendingSection) {
      await _loadInitialMobileTrending();
    } else if (widget.section.genreTopId.trim().isNotEmpty) {
      await _loadInitialRanking();
    } else if (_isSaavnSection) {
      setState(() => _isLoadingInitial = _items.isEmpty);
      await _handleRefresh();
      if (mounted) {
        setState(() => _isLoadingInitial = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final isLandscape = widget.section.isLandscapeDetected;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            Padding(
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
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 10,
                      ),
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
                              widget.section.title,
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
          ),
          Expanded(
            child: _isLoadingInitial && _items.isEmpty
                ? _buildSkeletonGrid()
                : _items.isEmpty
                    ? _buildEmptyState(clay)
                    : RefreshIndicator(
                        color: widget.accentColor,
                        backgroundColor: clay.surfaceElevated,
                        onRefresh: _handleRefresh,
                        child: CustomScrollView(
                          controller: _scrollController,
                          cacheExtent: 700,
                          physics: const AlwaysScrollableScrollPhysics(),
                          slivers: [
                            const SliverToBoxAdapter(child: SizedBox(height: 6)),
                            ClayMovieSliverGrid(
                              items: _items,
                              isLandscape: isLandscape,
                              onMovieTap: (movie) {
                                if (widget.server == AppServer.server6) {
                                  final media = movie.saavnMediaItem;
                                  final track = movie.saavnTrack;
                                  if (track != null ||
                                      (media != null &&
                                          media.type == SaavnMediaType.song)) {
                                    final playableTracks = <SaavnSongTrack>[];
                                    var initialIdx = 0;
                                    SaavnSongTrack? tappedTrack;
                                    for (final m in _items) {
                                      SaavnSongTrack? t = m.saavnTrack;
                                      if (t == null &&
                                          m.saavnMediaItem != null &&
                                          m.saavnMediaItem!.type ==
                                              SaavnMediaType.song &&
                                          m.saavnMediaItem!.encryptedMediaUrl
                                              .isNotEmpty) {
                                        final decrypted = JioSaavnApiService
                                                .decryptMediaUrl(
                                              m.saavnMediaItem!
                                                  .encryptedMediaUrl,
                                            ) ??
                                            '';
                                        if (decrypted.isNotEmpty ||
                                            m.saavnMediaItem!.id.isNotEmpty) {
                                          t = SaavnSongTrack(
                                            id: m.saavnMediaItem!.id,
                                            title: m.saavnMediaItem!.title,
                                            artist: m.saavnMediaItem!.subtitle,
                                            durationSec:
                                                m.saavnMediaItem!.durationSec,
                                            imageUrl:
                                                m.saavnMediaItem!.imageUrl,
                                            encryptedMediaUrl: m.saavnMediaItem!
                                                .encryptedMediaUrl,
                                            streamUrl: decrypted,
                                            language:
                                                m.saavnMediaItem!.language,
                                          );
                                        }
                                      }
                                      if (t != null &&
                                          (t.streamUrl.isNotEmpty ||
                                              t.id.isNotEmpty)) {
                                        if (m.id == movie.id) {
                                          initialIdx = playableTracks.length;
                                          tappedTrack = t;
                                        }
                                        playableTracks.add(t);
                                      }
                                    }
                                    final useResolvedMedia =
                                        (tappedTrack == null ||
                                                tappedTrack
                                                    .streamUrl.isEmpty) &&
                                            media != null;
                                    if (!useResolvedMedia &&
                                        playableTracks.isEmpty &&
                                        media == null) {
                                      return;
                                    }
                                    Navigator.of(context).push(
                                      MaterialPageRoute<void>(
                                        builder: (_) => (!useResolvedMedia &&
                                                playableTracks.isNotEmpty)
                                            ? MusicPlayerScreen(
                                                initialTracks: playableTracks,
                                                initialIndex: initialIdx,
                                              )
                                            : MusicPlayerScreen(
                                                mediaItem: media,
                                              ),
                                      ),
                                    );
                                    return;
                                  }
                                  if (media != null) {
                                    Navigator.of(context).push(
                                      MaterialPageRoute<void>(
                                        builder: (_) => SaavnCollectionScreen(
                                          mediaItem: media,
                                        ),
                                      ),
                                    );
                                    return;
                                  }
                                }
                                final idx =
                                    _items.indexWhere((m) => m.id == movie.id);
                                Navigator.of(context).push(
                                  MaterialPageRoute<void>(
                                    builder: (_) => PlayerDetailScreen(
                                      movie: movie,
                                      server: widget.server,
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
                              accentColor: widget.accentColor,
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

  Widget _buildSkeletonGrid() {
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
              (_, __) => const ClayShimmerBox(radius: 18),
              childCount: 12,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildEmptyState(ClayColors clay) {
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
                Icons.movie_filter_rounded,
                size: 40,
                color: widget.accentColor,
              ),
              const SizedBox(height: 12),
              Text(
                'No titles available yet',
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 15.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Pull down or tap retry to reload this catalog.',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textSecondary,
                  fontSize: 12.5,
                ),
              ),
              if (_isSaavnSection ||
                  widget.section.genreTopId.trim().isNotEmpty) ...[
                const SizedBox(height: 16),
                ClayPillChip(
                  label: 'Retry',
                  icon: Icons.refresh_rounded,
                  selected: true,
                  accentColor: widget.accentColor,
                  onTap: _retryLoad,
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
