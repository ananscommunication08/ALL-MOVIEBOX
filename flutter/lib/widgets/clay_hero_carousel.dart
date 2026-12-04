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
  late final PageController _controller = PageController(viewportFraction: 1.0);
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
      child: Column(
        children: [
          SizedBox(
            width: double.infinity,
            child: AspectRatio(
              aspectRatio: 16 / 9.6,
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
                            fit: BoxFit.cover,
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
                              Colors.transparent,
                              Colors.transparent,
                              Colors.black.withValues(alpha: 0.42),
                            ],
                            stops: const [0.0, 0.5, 1.0],
                          ),
                        ),
                      ),
                    ),
                  ),
                  Positioned(
                    left: 0,
                    right: 0,
                    bottom: 8,
                    height: 80,
                    child: PageView.builder(
                      controller: _controller,
                      itemCount: widget.banners.length,
                      onPageChanged: (idx) {
                        setState(() => _currentIndex = idx);
                      },
                      itemBuilder: (context, index) {
                        final banner = widget.banners[index];
                        return Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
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
          if (widget.banners.length > 1)
            Padding(
              padding: const EdgeInsets.only(top: 8, bottom: 4),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(
                  widget.banners.length.clamp(0, 12),
                  (i) {
                    final active = i == _currentIndex;
                    return AnimatedContainer(
                      duration: const Duration(milliseconds: 220),
                      margin: const EdgeInsets.symmetric(horizontal: 3),
                      width: active ? 20 : 7,
                      height: 7,
                      decoration: active
                          ? ClayDecorations.crimsonOrb(radius: 99, depth: 0.4)
                          : BoxDecoration(
                              borderRadius: BorderRadius.circular(99),
                              color: clay.surfaceBright,
                              border: Border.all(
                                color: clay.insetBorder,
                                width: 0.7,
                              ),
                            ),
                    );
                  },
                ),
              ),
            ),
        ],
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
                        fit: BoxFit.cover,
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
