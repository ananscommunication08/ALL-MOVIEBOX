import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/jiosaavn_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_movie_grid.dart';
import '../widgets/clay_widgets.dart';
import 'music_player_screen.dart';

class SaavnCollectionScreen extends StatefulWidget {
  const SaavnCollectionScreen({
    super.key,
    required this.mediaItem,
    this.initialTracks,
    this.autoLoad = true,
  });

  final SaavnMediaItem mediaItem;
  final List<SaavnSongTrack>? initialTracks;
  final bool autoLoad;

  @override
  State<SaavnCollectionScreen> createState() => _SaavnCollectionScreenState();
}

class _SaavnCollectionScreenState extends State<SaavnCollectionScreen> {
  List<SaavnSongTrack> _tracks = [];
  bool _isLoading = true;

  @override
  void initState() {
    super.initState();
    if (widget.initialTracks != null) {
      _tracks = List<SaavnSongTrack>.of(widget.initialTracks!);
      _isLoading = false;
    } else if (widget.autoLoad) {
      _loadTracks();
    } else {
      _isLoading = false;
    }
  }

  Future<void> _loadTracks() async {
    setState(() => _isLoading = true);
    final tracks = await JioSaavnApiService.resolveTracksForMediaItem(
      widget.mediaItem,
    );
    if (!mounted) return;
    setState(() {
      _tracks = tracks;
      _isLoading = false;
    });
  }

  void _openPlayerAt(int index) {
    if (_tracks.isEmpty) return;
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => MusicPlayerScreen(
          initialTracks: _tracks,
          initialIndex: index.clamp(0, _tracks.length - 1),
        ),
      ),
    );
  }

  String _typeLabel(SaavnMediaType type) {
    switch (type) {
      case SaavnMediaType.album:
        return 'Album';
      case SaavnMediaType.playlist:
        return 'Playlist';
      case SaavnMediaType.artist:
        return 'Artist';
      case SaavnMediaType.song:
        return 'Tracks';
    }
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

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
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      widget.mediaItem.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 17,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: _isLoading
                  ? _buildLoadingGrid()
                  : _tracks.isEmpty
                      ? _buildEmptyState(clay)
                      : RefreshIndicator(
                          color: ClayPalette.emerald,
                          backgroundColor: clay.surfaceElevated,
                          onRefresh: _loadTracks,
                          child: CustomScrollView(
                            cacheExtent: 650,
                            physics: const AlwaysScrollableScrollPhysics(),
                            slivers: [
                              SliverToBoxAdapter(
                                child: Padding(
                                  padding:
                                      const EdgeInsets.fromLTRB(16, 4, 16, 8),
                                  child: ClayContainer(
                                    radius: 14,
                                    depth: 0.78,
                                    padding: const EdgeInsets.all(14),
                                    child: Row(
                                      children: [
                                        ClipRRect(
                                          borderRadius:
                                              BorderRadius.circular(10),
                                          child: widget.mediaItem.imageUrl
                                                  .isNotEmpty
                                              ? CachedNetworkImage(
                                                  imageUrl:
                                                      widget.mediaItem.imageUrl,
                                                  width: 84,
                                                  height: 84,
                                                  memCacheWidth: 260,
                                                  fit: BoxFit.cover,
                                                  errorWidget: (_, __, ___) =>
                                                      _artFallback(),
                                                )
                                              : _artFallback(),
                                        ),
                                        const SizedBox(width: 14),
                                        Expanded(
                                          child: Column(
                                            crossAxisAlignment:
                                                CrossAxisAlignment.start,
                                            children: [
                                              Text(
                                                widget.mediaItem.title,
                                                maxLines: 2,
                                                overflow: TextOverflow.ellipsis,
                                                style: TextStyle(
                                                  color: clay.textPrimary,
                                                  fontSize: 15.5,
                                                  fontWeight: FontWeight.w800,
                                                ),
                                              ),
                                              const SizedBox(height: 4),
                                              Text(
                                                widget.mediaItem.subtitle
                                                        .isNotEmpty
                                                    ? '${widget.mediaItem.subtitle} • ${_tracks.length} tracks'
                                                    : '${_typeLabel(widget.mediaItem.type)} • ${_tracks.length} tracks',
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: TextStyle(
                                                  color: clay.textSecondary,
                                                  fontSize: 12,
                                                  fontWeight: FontWeight.w600,
                                                ),
                                              ),
                                              const SizedBox(height: 10),
                                              ClayPillChip(
                                                label: 'Play All',
                                                icon: Icons.play_arrow_rounded,
                                                selected: true,
                                                borderRadius: 10,
                                                accentColor:
                                                    ClayPalette.emerald,
                                                onTap: () => _openPlayerAt(0),
                                              ),
                                            ],
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                              const SliverToBoxAdapter(
                                child: ClaySectionHeader(title: 'Tracks'),
                              ),
                              ClayMovieSliverGrid(
                                items:
                                    _tracks.map((t) => t.toMovieItem()).toList(),
                                onMovieTap: (movie) {
                                  final idx = _tracks
                                      .indexWhere((t) => t.id == movie.id);
                                  _openPlayerAt(idx >= 0 ? idx : 0);
                                },
                              ),
                              const SliverToBoxAdapter(
                                child: SizedBox(height: 28),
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

  Widget _artFallback() {
    return Container(
      width: 84,
      height: 84,
      color: ClayPalette.emerald.withValues(alpha: 0.14),
      alignment: Alignment.center,
      child: const Icon(
        Icons.music_note_rounded,
        size: 32,
        color: ClayPalette.emerald,
      ),
    );
  }

  Widget _buildLoadingGrid() {
    return CustomScrollView(
      slivers: [
        SliverPadding(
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
        ),
      ],
    );
  }

  Widget _buildEmptyState(ClayColors clay) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: ClayContainer(
          radius: 14,
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.music_off_rounded,
                size: 40,
                color: ClayPalette.emerald,
              ),
              const SizedBox(height: 12),
              Text(
                'No tracks found in this collection',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 15,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 16),
              ClayPillChip(
                label: 'Retry',
                icon: Icons.refresh_rounded,
                selected: true,
                borderRadius: 10,
                accentColor: ClayPalette.emerald,
                onTap: _loadTracks,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
