import 'dart:async';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/kukutv_api_service.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayHeroCarousel extends StatefulWidget {
  const ClayHeroCarousel({
    super.key,
    required this.banners,
    required this.onBannerTap,
    this.onPlayTap,
  });

  final List<HeroBanner> banners;
  final ValueChanged<HeroBanner> onBannerTap;
  final ValueChanged<HeroBanner>? onPlayTap;

  @override
  State<ClayHeroCarousel> createState() => _ClayHeroCarouselState();
}

class _ClayHeroCarouselState extends State<ClayHeroCarousel> {
  static const int _loopMultiplier = 2000;
  late PageController _controller;
  late String _bannersSig;
  int _currentIndex = 0;
  Timer? _autoTimer;

  int get _initialVirtualPage => widget.banners.length > 1
      ? widget.banners.length * (_loopMultiplier ~/ 2)
      : 0;

  static String _bannersSignature(List<HeroBanner> banners) => banners
      .map((b) =>
          '${b.id}|${b.title}|${b.backdropUrl}|${b.posterUrl}|${b.contentType.name}|${b.deepLink}')
      .join('||');

  @override
  void initState() {
    super.initState();
    _bannersSig = _bannersSignature(widget.banners);
    _controller = PageController(
      viewportFraction: 0.78,
      initialPage: _initialVirtualPage,
    );
    _startAutoScroll();
  }

  @override
  void didUpdateWidget(covariant ClayHeroCarousel oldWidget) {
    super.didUpdateWidget(oldWidget);
    final newSig = _bannersSignature(widget.banners);
    if (newSig != _bannersSig) {
      _bannersSig = newSig;
      _autoTimer?.cancel();
      _currentIndex = 0;
      final oldController = _controller;
      _controller = PageController(
        viewportFraction: 0.78,
        initialPage: _initialVirtualPage,
      );
      WidgetsBinding.instance.addPostFrameCallback((_) {
        oldController.dispose();
      });
      _startAutoScroll();
    }
  }

  void _startAutoScroll() {
    _autoTimer?.cancel();
    if (widget.banners.length <= 1) return;
    _autoTimer = Timer.periodic(const Duration(seconds: 5), (_) {
      if (!mounted || !_controller.hasClients) return;
      _controller.nextPage(
        duration: const Duration(milliseconds: 520),
        curve: Curves.easeInOutCubic,
      );
    });
  }

  @override
  void dispose() {
    _autoTimer?.cancel();
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (widget.banners.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;
    final len = widget.banners.length;
    final safeIndex = _currentIndex.clamp(0, len - 1);
    final currentBanner = widget.banners[safeIndex];
    final totalPages = len > 1 ? len * _loopMultiplier : len;

    return RepaintBoundary(
      child: GestureDetector(
        onTap: () => widget.onBannerTap(currentBanner),
        child: SizedBox(
          width: double.infinity,
          child: AspectRatio(
            aspectRatio: 16 / 11.2,
            child: Stack(
              fit: StackFit.expand,
              children: [
                AnimatedSwitcher(
                  duration: const Duration(milliseconds: 300),
                  child: (currentBanner.backdropUrl.isNotEmpty ||
                          currentBanner.posterUrl.isNotEmpty)
                      ? CachedNetworkImage(
                          key: ValueKey(
                            '${currentBanner.id}_${currentBanner.backdropUrl}',
                          ),
                          imageUrl: currentBanner.backdropUrl.isNotEmpty
                              ? currentBanner.backdropUrl
                              : currentBanner.posterUrl,
                          httpHeaders: KukuTvApiService.imageHeadersForUrl(
                            currentBanner.backdropUrl.isNotEmpty
                                ? currentBanner.backdropUrl
                                : currentBanner.posterUrl,
                          ),
                          memCacheWidth: 720,
                          fadeInDuration: Duration.zero,
                          fadeOutDuration: Duration.zero,
                          placeholderFadeInDuration: Duration.zero,
                          filterQuality: FilterQuality.low,
                          fit: BoxFit.fill,
                          width: double.infinity,
                          height: double.infinity,
                          placeholder: (_, __) =>
                              ColoredBox(color: clay.canvasDeep),
                          errorWidget: (_, __, ___) => Container(
                            color: clay.surface,
                            child: Icon(
                              Icons.movie_filter_rounded,
                              color: clay.textMuted,
                              size: 40,
                            ),
                          ),
                        )
                      : Container(
                          key: ValueKey(currentBanner.id),
                          color: clay.surface,
                          child: Icon(
                            Icons.movie_filter_rounded,
                            color: clay.textMuted,
                            size: 40,
                          ),
                        ),
                ),
                Positioned(
                  left: 0,
                  right: 0,
                  bottom: 10,
                  height: 80,
                  child: PageView.builder(
                    key: ValueKey('hero_pager_$_bannersSig'),
                    controller: _controller,
                    padEnds: false,
                    itemCount: totalPages,
                    onPageChanged: (virtualIdx) {
                      if (!mounted || len == 0) return;
                      setState(() => _currentIndex = virtualIdx % len);
                    },
                    itemBuilder: (context, virtualIndex) {
                      final banner = widget.banners[virtualIndex % len];
                      if (banner.title.trim().isEmpty) {
                        return const SizedBox.shrink();
                      }
                      return Padding(
                        padding: const EdgeInsets.only(left: 12, right: 6),
                        child: _HeroClayOverlayCard(
                          banner: banner,
                          onTap: () => widget.onBannerTap(banner),
                        ),
                      );
                    },
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _HeroClayOverlayCard extends StatelessWidget {
  const _HeroClayOverlayCard({
    required this.banner,
    required this.onTap,
  });

  final HeroBanner banner;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;

    return ClayTapScale(
      onTap: onTap,
      child: Stack(
        clipBehavior: Clip.none,
        alignment: Alignment.bottomLeft,
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: Container(
              height: 32,
              padding: const EdgeInsets.only(left: 60, right: 12),
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.10),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      banner.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 12.5,
                        fontWeight: FontWeight.w800,
                        shadows: [
                          Shadow(color: Colors.black54, blurRadius: 4),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          Positioned(
            left: 8,
            bottom: 6,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(5),
              child: SizedBox(
                width: 44,
                height: 66,
                child: (banner.posterUrl.isNotEmpty ||
                        banner.backdropUrl.isNotEmpty)
                    ? CachedNetworkImage(
                        imageUrl: banner.posterUrl.isNotEmpty
                            ? banner.posterUrl
                            : banner.backdropUrl,
                        httpHeaders: KukuTvApiService.imageHeadersForUrl(
                          banner.posterUrl.isNotEmpty
                              ? banner.posterUrl
                              : banner.backdropUrl,
                        ),
                        memCacheWidth: 140,
                        fadeInDuration: Duration.zero,
                        fadeOutDuration: Duration.zero,
                        placeholderFadeInDuration: Duration.zero,
                        filterQuality: FilterQuality.low,
                        fit: BoxFit.fill,
                        errorWidget: (_, __, ___) => Container(
                          color: clay.surface,
                        ),
                      )
                    : Container(color: clay.surface),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Center-focused 3D peek portrait carousel for Story TV & FreeReels Shorts servers
class ClayShortsHeroCarousel extends StatefulWidget {
  const ClayShortsHeroCarousel({
    super.key,
    required this.items,
    required this.onItemTap,
  });

  final List<MovieItem> items;
  final ValueChanged<MovieItem> onItemTap;

  @override
  State<ClayShortsHeroCarousel> createState() => _ClayShortsHeroCarouselState();
}

class _ClayShortsHeroCarouselState extends State<ClayShortsHeroCarousel> {
  static const int _loopMultiplier = 2000;
  late PageController _controller;
  late int _virtualIndex;
  Timer? _autoTimer;

  int get _initialVirtualPage =>
      widget.items.length > 1 ? widget.items.length * (_loopMultiplier ~/ 2) : 0;

  @override
  void initState() {
    super.initState();
    _virtualIndex = _initialVirtualPage;
    _controller = PageController(
      viewportFraction: 0.54,
      initialPage: _virtualIndex,
    );
    _startAutoScroll();
  }

  @override
  void didUpdateWidget(covariant ClayShortsHeroCarousel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.items.length != widget.items.length) {
      final safeTarget = _initialVirtualPage;
      _virtualIndex = safeTarget;
      if (_controller.hasClients && widget.items.isNotEmpty) {
        _controller.jumpToPage(safeTarget);
      }
      _startAutoScroll();
    }
  }

  void _startAutoScroll() {
    _autoTimer?.cancel();
    if (widget.items.length <= 1) return;
    _autoTimer = Timer.periodic(const Duration(seconds: 5), (_) {
      if (!mounted || !_controller.hasClients) return;
      _controller.nextPage(
        duration: const Duration(milliseconds: 480),
        curve: Curves.easeInOutCubic,
      );
    });
  }

  @override
  void dispose() {
    _autoTimer?.cancel();
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (widget.items.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;
    final len = widget.items.length;
    final totalPages = len > 1 ? len * _loopMultiplier : len;

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxW = constraints.maxWidth > 0 ? constraints.maxWidth : 390.0;
        final cardWidth = maxW * 0.54;
        final carouselHeight = (maxW * 0.72).clamp(245.0, 330.0);

        return RepaintBoundary(
          child: SizedBox(
            width: double.infinity,
            height: carouselHeight,
            child: Stack(
              fit: StackFit.expand,
              children: [
                AnimatedBuilder(
                  animation: _controller,
                  builder: (context, _) {
                    var page = _virtualIndex.toDouble();
                    if (_controller.hasClients &&
                        _controller.position.haveDimensions) {
                      page = _controller.page ?? _virtualIndex.toDouble();
                    }

                    final base = page.round();
                    final entries =
                        <({int virtualIndex, double diff, double absDiff})>[];
                    for (var v = base - 2; v <= base + 2; v++) {
                      if (v < 0 || v >= totalPages) continue;
                      final diff = page - v;
                      final absDiff = diff.abs();
                      if (absDiff <= 1.65) {
                        entries.add(
                          (virtualIndex: v, diff: diff, absDiff: absDiff),
                        );
                      }
                    }
                    // Paint furthest side cards FIRST, center card LAST (always on top).
                    entries.sort((a, b) => b.absDiff.compareTo(a.absDiff));

                    return Stack(
                      alignment: Alignment.center,
                      clipBehavior: Clip.none,
                      children: [
                        for (final e in entries)
                          _buildZCard(
                            item: widget.items[e.virtualIndex % len],
                            diff: e.diff,
                            absDiff: e.absDiff,
                            cardWidth: cardWidth,
                            cardHeight: carouselHeight - 12,
                            clay: clay,
                          ),
                      ],
                    );
                  },
                ),
                PageView.builder(
                  controller: _controller,
                  clipBehavior: Clip.none,
                  itemCount: totalPages,
                  onPageChanged: (idx) {
                    setState(() => _virtualIndex = idx);
                  },
                  itemBuilder: (context, index) {
                    return GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onTap: () {
                        if (index == _virtualIndex || len == 1) {
                          widget.onItemTap(widget.items[index % len]);
                        } else {
                          _controller.animateToPage(
                            index,
                            duration: const Duration(milliseconds: 320),
                            curve: Curves.easeOutCubic,
                          );
                        }
                      },
                      child: const SizedBox.expand(),
                    );
                  },
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _buildZCard({
    required MovieItem item,
    required double diff,
    required double absDiff,
    required double cardWidth,
    required double cardHeight,
    required ClayColors clay,
  }) {
    final clampedAbs = absDiff.clamp(0.0, 1.0);
    final scale = 1.0 - (clampedAbs * 0.12);
    final opacity = absDiff <= 1.0
        ? (1.0 - (clampedAbs * 0.14)).clamp(0.84, 1.0)
        : (0.86 * (1.0 - ((absDiff - 1.0) / 0.65))).clamp(0.0, 0.86);

    // Bottom edge tucked inward behind center card; top edge fans outward.
    final offsetX = -diff * (cardWidth * 0.34);
    final tiltZ = -diff * 0.14;
    final tiltY = -diff * 0.12;

    final transform = Matrix4.identity()
      ..setEntry(3, 2, 0.0012)
      ..multiply(Matrix4.translationValues(offsetX, 0.0, 0.0))
      ..rotateY(tiltY)
      ..rotateZ(tiltZ)
      ..multiply(Matrix4.diagonal3Values(scale, scale, 1.0));

    final img = item.coverUrl.isNotEmpty ? item.coverUrl : item.backdropUrl;

    return IgnorePointer(
      child: Opacity(
        opacity: opacity,
        child: Transform(
          alignment: Alignment.bottomCenter,
          transform: transform,
          child: Container(
            width: cardWidth,
            height: cardHeight,
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(18),
              boxShadow: [
                BoxShadow(
                  color: Colors.black.withValues(alpha: 0.22),
                  offset: const Offset(0, 6),
                  blurRadius: 12,
                ),
              ],
            ),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(17),
              child: Stack(
                fit: StackFit.expand,
                children: [
                  if (img.isNotEmpty)
                    CachedNetworkImage(
                      imageUrl: img,
                      httpHeaders: item.customHeaders.isNotEmpty
                          ? item.customHeaders
                          : KukuTvApiService.imageHeadersForUrl(img),
                      memCacheWidth: 380,
                      fadeInDuration: Duration.zero,
                      fadeOutDuration: Duration.zero,
                      placeholderFadeInDuration: Duration.zero,
                      filterQuality: FilterQuality.low,
                      fit: BoxFit.fill,
                      placeholder: (_, __) => ColoredBox(color: clay.canvasDeep),
                      errorWidget: (_, __, ___) => Container(
                        color: clay.surface,
                        child: Icon(
                          Icons.movie_creation_rounded,
                          color: clay.textMuted,
                          size: 36,
                        ),
                      ),
                    )
                  else
                    Container(
                      color: clay.surface,
                      child: Icon(
                        Icons.movie_creation_rounded,
                        color: clay.textMuted,
                        size: 36,
                      ),
                    ),
                  if (item.titleImageUrl.trim().isNotEmpty)
                    Positioned(
                      left: 0,
                      right: 0,
                      bottom: 0,
                      height: 84,
                      child: CachedNetworkImage(
                        imageUrl: item.titleImageUrl.trim(),
                        httpHeaders: item.customHeaders.isNotEmpty
                            ? item.customHeaders
                            : KukuTvApiService.imageHeadersForUrl(
                                item.titleImageUrl.trim(),
                              ),
                        memCacheWidth: 360,
                        fadeInDuration: Duration.zero,
                        fadeOutDuration: Duration.zero,
                        placeholderFadeInDuration: Duration.zero,
                        imageBuilder: (_, provider) => DecoratedBox(
                          decoration: BoxDecoration(
                            gradient: LinearGradient(
                              begin: Alignment.topCenter,
                              end: Alignment.bottomCenter,
                              colors: [
                                Colors.transparent,
                                Colors.black.withValues(alpha: 0.55),
                              ],
                            ),
                          ),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 14,
                              vertical: 12,
                            ),
                            child: Align(
                              alignment: Alignment.bottomCenter,
                              child: Image(
                                image: provider,
                                fit: BoxFit.contain,
                                filterQuality: FilterQuality.low,
                              ),
                            ),
                          ),
                        ),
                        placeholder: (_, __) => const SizedBox.shrink(),
                        errorWidget: (_, __, ___) => const SizedBox.shrink(),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
