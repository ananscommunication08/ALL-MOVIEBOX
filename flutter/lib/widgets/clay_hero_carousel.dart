import 'dart:async';
import 'dart:ui' show ImageFilter;
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayHeroCarousel extends StatefulWidget {
  const ClayHeroCarousel({
    super.key,
    required this.banners,
    required this.onBannerTap,
    required this.onPlayTap,
  });

  final List<HeroBanner> banners;
  final ValueChanged<HeroBanner> onBannerTap;
  final ValueChanged<HeroBanner> onPlayTap;

  @override
  State<ClayHeroCarousel> createState() => _ClayHeroCarouselState();
}

class _ClayHeroCarouselState extends State<ClayHeroCarousel> {
  late final PageController _controller = PageController(viewportFraction: 0.78);
  int _currentIndex = 0;
  Timer? _autoTimer;

  @override
  void initState() {
    super.initState();
    _startAutoScroll();
  }

  @override
  void didUpdateWidget(covariant ClayHeroCarousel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.banners.length != widget.banners.length) {
      _currentIndex = 0;
      _startAutoScroll();
    }
  }

  void _startAutoScroll() {
    _autoTimer?.cancel();
    if (widget.banners.length <= 1) return;
    _autoTimer = Timer.periodic(const Duration(seconds: 5), (_) {
      if (!mounted || !_controller.hasClients) return;
      final next = (_currentIndex + 1) % widget.banners.length;
      _controller.animateToPage(
        next,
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
    final currentBanner =
        widget.banners[_currentIndex.clamp(0, widget.banners.length - 1)];

    return RepaintBoundary(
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
                          currentBanner.id + currentBanner.backdropUrl,
                        ),
                        imageUrl: currentBanner.backdropUrl.isNotEmpty
                            ? currentBanner.backdropUrl
                            : currentBanner.posterUrl,
                        memCacheWidth: 900,
                        fadeInDuration: const Duration(milliseconds: 160),
                        fit: BoxFit.fill,
                        width: double.infinity,
                        height: double.infinity,
                        placeholder: (_, __) =>
                            Container(color: clay.canvasDeep),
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
              Positioned.fill(
                child: IgnorePointer(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [
                          Colors.black.withValues(alpha: 0.18),
                          Colors.transparent,
                          Colors.black.withValues(alpha: 0.48),
                        ],
                        stops: const [0.0, 0.45, 1.0],
                      ),
                    ),
                  ),
                ),
              ),
              Positioned(
                left: 0,
                right: 0,
                bottom: 10,
                height: 80,
                child: PageView.builder(
                  controller: _controller,
                  padEnds: false,
                  itemCount: widget.banners.length,
                  onPageChanged: (idx) {
                    setState(() => _currentIndex = idx);
                  },
                  itemBuilder: (context, index) {
                    final banner = widget.banners[index];
                    return Padding(
                      padding: const EdgeInsets.only(left: 12, right: 6),
                      child: _HeroClayOverlayCard(
                        banner: banner,
                        onTap: () => widget.onBannerTap(banner),
                        onPlayTap: () => widget.onPlayTap(banner),
                      ),
                    );
                  },
                ),
              ),
            ],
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
    required this.onPlayTap,
  });

  final HeroBanner banner;
  final VoidCallback onTap;
  final VoidCallback onPlayTap;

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
            child: BackdropFilter(
              filter: ImageFilter.blur(sigmaX: 3.0, sigmaY: 3.0),
              child: Container(
                height: 64,
                padding: const EdgeInsets.only(left: 60, right: 10),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.10),
                  borderRadius: BorderRadius.circular(10),
                  border: Border.all(
                    color: Colors.white.withValues(alpha: 0.22),
                    width: 0.9,
                  ),
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        banner.title,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 13.5,
                          fontWeight: FontWeight.w800,
                          shadows: [
                            Shadow(color: Colors.black54, blurRadius: 5),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    ClayTapScale(
                      onTap: onPlayTap,
                      pressedScale: 0.90,
                      child: Container(
                        width: 40,
                        height: 40,
                        decoration: ClayDecorations.crimsonOrb(depth: 0.75),
                        child: const Icon(
                          Icons.play_arrow_rounded,
                          color: Colors.white,
                          size: 24,
                        ),
                      ),
                    ),
                  ],
                ),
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
                        memCacheWidth: 180,
                        fadeInDuration: const Duration(milliseconds: 140),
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
  late PageController _controller;
  late int _currentIndex;
  Timer? _autoTimer;

  @override
  void initState() {
    super.initState();
    _currentIndex = widget.items.length >= 3 ? 1 : 0;
    _controller = PageController(
      viewportFraction: 0.56,
      initialPage: _currentIndex,
    );
    _startAutoScroll();
  }

  @override
  void didUpdateWidget(covariant ClayShortsHeroCarousel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.items.length != widget.items.length) {
      final safeTarget = widget.items.length >= 3 ? 1 : 0;
      _currentIndex = safeTarget;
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
      final next = (_currentIndex + 1) % widget.items.length;
      _controller.animateToPage(
        next,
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

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxW = constraints.maxWidth > 0 ? constraints.maxWidth : 390.0;
        final pageWidth = maxW * 0.56;
        final carouselHeight = (maxW * 0.72).clamp(245.0, 330.0);

        return RepaintBoundary(
          child: SizedBox(
            width: double.infinity,
            height: carouselHeight,
            child: PageView.builder(
              controller: _controller,
              clipBehavior: Clip.none,
              itemCount: widget.items.length,
              onPageChanged: (idx) {
                setState(() => _currentIndex = idx);
              },
              itemBuilder: (context, index) {
                final item = widget.items[index];
                final img = item.coverUrl.isNotEmpty
                    ? item.coverUrl
                    : item.backdropUrl;

                return AnimatedBuilder(
                  animation: _controller,
                  builder: (context, child) {
                    var page = _currentIndex.toDouble();
                    if (_controller.hasClients &&
                        _controller.position.haveDimensions) {
                      page = _controller.page ?? _currentIndex.toDouble();
                    }
                    final diff = (page - index).clamp(-1.5, 1.5);
                    final absDiff = diff.abs().clamp(0.0, 1.0);
                    final scale = 1.0 - (absDiff * 0.11);
                    final opacity = (1.0 - (absDiff * 0.22)).clamp(0.72, 1.0);
                    final isCentered = absDiff < 0.35;
                    final inwardShift = diff * (pageWidth * 0.072);

                    final transform = Matrix4.identity()
                      ..setEntry(3, 2, 0.0012)
                      ..multiply(
                        Matrix4.translationValues(inwardShift, 0.0, 0.0),
                      )
                      ..rotateY(diff * 0.22)
                      ..rotateZ(-diff * 0.022)
                      ..multiply(Matrix4.diagonal3Values(scale, scale, 1.0));

                    return Center(
                      child: Transform(
                        alignment: Alignment.center,
                        transform: transform,
                        child: Opacity(
                          opacity: opacity,
                          child: ClayTapScale(
                            onTap: () {
                              if (isCentered || widget.items.length == 1) {
                                widget.onItemTap(item);
                              } else {
                                _controller.animateToPage(
                                  index,
                                  duration: const Duration(milliseconds: 320),
                                  curve: Curves.easeOutCubic,
                                );
                              }
                            },
                            child: Container(
                              margin: const EdgeInsets.symmetric(
                                horizontal: 0,
                                vertical: 6,
                              ),
                              decoration: BoxDecoration(
                                borderRadius: BorderRadius.circular(18),
                                border: Border.all(
                                  color: Colors.white.withValues(alpha: 0.28),
                                  width: 1.0,
                                ),
                                boxShadow: [
                                  BoxShadow(
                                    color: clay.deepShadow,
                                    offset: const Offset(0, 10),
                                    blurRadius: 18,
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
                                        memCacheWidth: 520,
                                        fadeInDuration:
                                            const Duration(milliseconds: 160),
                                        fit: BoxFit.fill,
                                        placeholder: (_, __) =>
                                            Container(color: clay.canvasDeep),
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
                                    if (isCentered)
                                      Center(
                                        child: Container(
                                          width: 56,
                                          height: 56,
                                          decoration: BoxDecoration(
                                            shape: BoxShape.circle,
                                            color: Colors.black
                                                .withValues(alpha: 0.38),
                                            border: Border.all(
                                              color: Colors.white
                                                  .withValues(alpha: 0.42),
                                              width: 1.2,
                                            ),
                                          ),
                                          child: const Icon(
                                            Icons.play_arrow_rounded,
                                            color: Colors.white,
                                            size: 34,
                                          ),
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    );
                  },
                );
              },
            ),
          ),
        );
      },
    );
  }
}
