import 'dart:async';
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
  late final PageController _controller =
      PageController(viewportFraction: 0.90);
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
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 6, 16, 6),
            child: AspectRatio(
              aspectRatio: 16 / 9.6,
              child: ClayContainer(
                radius: 26,
                depth: 1.1,
                color: clay.surfaceElevated,
                padding: const EdgeInsets.all(6),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(21),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      AnimatedSwitcher(
                        duration: const Duration(milliseconds: 300),
                        child: CachedNetworkImage(
                          key: ValueKey(
                              currentBanner.id + currentBanner.backdropUrl),
                          imageUrl: currentBanner.backdropUrl.isNotEmpty
                              ? currentBanner.backdropUrl
                              : currentBanner.posterUrl,
                          memCacheWidth: 900,
                          fadeInDuration: const Duration(milliseconds: 160),
                          fit: BoxFit.cover,
                          width: double.infinity,
                          height: double.infinity,
                          placeholder: (_, __) => Container(
                            color: clay.canvasDeep,
                          ),
                          errorWidget: (_, __, ___) => Container(
                            color: clay.surface,
                            child: Icon(
                              Icons.movie_filter_rounded,
                              color: clay.textMuted,
                              size: 40,
                            ),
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
                                  Colors.black.withValues(alpha: 0.45),
                                ],
                                stops: const [0.0, 0.48, 1.0],
                              ),
                            ),
                          ),
                        ),
                      ),
                      Positioned(
                        left: 0,
                        right: 0,
                        bottom: 8,
                        height: 82,
                        child: PageView.builder(
                          controller: _controller,
                          itemCount: widget.banners.length,
                          onPageChanged: (idx) {
                            setState(() => _currentIndex = idx);
                          },
                          itemBuilder: (context, index) {
                            final banner = widget.banners[index];
                            return Padding(
                              padding:
                                  const EdgeInsets.symmetric(horizontal: 5),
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
            ),
          ),
          if (widget.banners.length > 1)
            Padding(
              padding: const EdgeInsets.only(top: 6, bottom: 4),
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
    final primaryGenre = banner.genre
        .split(',')
        .firstWhere((e) => e.trim().isNotEmpty, orElse: () => 'Action')
        .trim();

    return ClayTapScale(
      onTap: onTap,
      child: Stack(
        clipBehavior: Clip.none,
        alignment: Alignment.bottomLeft,
        children: [
          Container(
            height: 66,
            padding: const EdgeInsets.only(left: 62, right: 10),
            decoration: ClayDecorations.puffy(
              clay,
              color: clay.surfaceElevated.withValues(alpha: 0.95),
              radius: 18,
              depth: 0.75,
            ),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        banner.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: clay.textPrimary,
                          fontSize: 13.5,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(height: 3),
                      Row(
                        children: [
                          Icon(
                            banner.isSeries
                                ? Icons.tv_rounded
                                : Icons.movie_rounded,
                            size: 13,
                            color: clay.textSecondary,
                          ),
                          const SizedBox(width: 4),
                          Flexible(
                            child: Text(
                              '${banner.releaseYear.isNotEmpty ? banner.releaseYear : "2026"} • $primaryGenre',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: clay.textSecondary,
                                fontSize: 11.5,
                                fontWeight: FontWeight.w500,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                ClayTapScale(
                  onTap: onPlayTap,
                  pressedScale: 0.90,
                  child: Container(
                    width: 40,
                    height: 40,
                    decoration: ClayDecorations.crimsonOrb(depth: 0.8),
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
          Positioned(
            left: 8,
            bottom: 6,
            child: Container(
              width: 46,
              height: 68,
              decoration: ClayDecorations.puffy(
                clay,
                color: clay.surfaceBright,
                radius: 11,
                depth: 0.65,
              ),
              padding: const EdgeInsets.all(2),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(9),
                child: CachedNetworkImage(
                  imageUrl: banner.posterUrl.isNotEmpty
                      ? banner.posterUrl
                      : banner.backdropUrl,
                  memCacheWidth: 180,
                  fadeInDuration: const Duration(milliseconds: 140),
                  fit: BoxFit.cover,
                  errorWidget: (_, __, ___) => Container(
                    color: clay.surface,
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
