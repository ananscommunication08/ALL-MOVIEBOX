import 'dart:async';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/kukutv_api_service.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayMovieRow extends StatelessWidget {
  const ClayMovieRow({
    super.key,
    required this.section,
    required this.onMovieTap,
    this.onViewMoreTap,
    this.isLandscape = false,
    this.compactCards = false,
  });

  final CategorySection section;
  final ValueChanged<MovieItem> onMovieTap;
  final ValueChanged<CategorySection>? onViewMoreTap;
  final bool isLandscape;
  final bool compactCards;

  @override
  Widget build(BuildContext context) {
    if (section.items.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;
    final hasAnyTitle = section.items.any((m) => m.title.trim().isNotEmpty);
    final portraitW = compactCards ? 90.0 : 128.0;
    final portraitH = compactCards ? 135.0 : 192.0;
    final landscapeW = compactCards ? 176.0 : 210.0;
    final landscapeH = compactCards ? 99.0 : 118.0;
    final rowHeight = isLandscape
        ? (hasAnyTitle ? (landscapeH + 46.0) : (landscapeH + 16.0))
        : (hasAnyTitle ? (portraitH + 46.0) : (portraitH + 16.0));

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (section.title.trim().isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              child: Row(
                children: [
                  Container(
                    width: 5,
                    height: 20,
                    decoration: ClayDecorations.crimsonOrb(
                      radius: 99,
                      depth: 0.4,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      section.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 16.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  if (onViewMoreTap != null)
                    ClayTapScale(
                      onTap: () => onViewMoreTap!(section),
                      child: const Padding(
                        padding:
                            EdgeInsets.symmetric(horizontal: 6, vertical: 10),
                        child: Text(
                          'View More',
                          style: TextStyle(
                            color: ClayPalette.movieBoxRed,
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          SizedBox(
            height: rowHeight,
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              scrollDirection: Axis.horizontal,
              cacheExtent: 520,
              addAutomaticKeepAlives: false,
              itemCount: section.items.length,
              separatorBuilder: (_, __) => const SizedBox(width: 12),
              itemBuilder: (context, index) {
                final movie = section.items[index];
                if (isLandscape) {
                  return ClayLandscapeMovieCard(
                    movie: movie,
                    width: landscapeW,
                    frameHeight: landscapeH,
                    onTap: () => onMovieTap(movie),
                  );
                }
                return ClayPortraitMovieCard(
                  movie: movie,
                  width: portraitW,
                  posterHeight: portraitH,
                  onTap: () => onMovieTap(movie),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

class _TransparentPosterFrame extends StatefulWidget {
  const _TransparentPosterFrame({
    required this.imageUrl,
    required this.memCacheWidth,
    required this.radius,
    required this.fallbackIcon,
    this.fallbackImageUrl = '',
    this.httpHeaders,
    this.overlay,
  });

  final String imageUrl;
  final String fallbackImageUrl;
  final Map<String, String>? httpHeaders;
  final int memCacheWidth;
  final double radius;
  final Widget? overlay;
  final Widget fallbackIcon;

  @override
  State<_TransparentPosterFrame> createState() =>
      _TransparentPosterFrameState();
}

class _TransparentPosterFrameState extends State<_TransparentPosterFrame> {
  bool _useFallback = false;
  int _retryAttempt = 0;
  Timer? _retryTimer;

  @override
  void didUpdateWidget(covariant _TransparentPosterFrame oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.imageUrl != widget.imageUrl ||
        oldWidget.fallbackImageUrl != widget.fallbackImageUrl) {
      _retryTimer?.cancel();
      _useFallback = false;
      _retryAttempt = 0;
    }
  }

  @override
  void dispose() {
    _retryTimer?.cancel();
    super.dispose();
  }

  void _handleImageError(String failedUrl) {
    if (!mounted) return;
    final cleanFallback = widget.fallbackImageUrl.trim();
    if (!_useFallback && cleanFallback.isNotEmpty && cleanFallback != failedUrl) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || _useFallback) return;
        setState(() => _useFallback = true);
      });
      return;
    }
    if (_retryAttempt < 1) {
      _retryTimer?.cancel();
      _retryTimer = Timer(const Duration(milliseconds: 900), () {
        if (!mounted) return;
        setState(() => _retryAttempt++);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final primaryUrl = widget.imageUrl.trim();
    final fallbackUrl = widget.fallbackImageUrl.trim();
    final cleanUrl = (_useFallback && fallbackUrl.isNotEmpty)
        ? fallbackUrl
        : (primaryUrl.isNotEmpty ? primaryUrl : fallbackUrl);
    final hasImage = cleanUrl.isNotEmpty;
    final headers = (widget.httpHeaders != null && widget.httpHeaders!.isNotEmpty)
        ? widget.httpHeaders
        : null;
    final imageChild = hasImage
        ? CachedNetworkImage(
            key: ValueKey('${cleanUrl}_r$_retryAttempt'),
            imageUrl: cleanUrl,
            httpHeaders: headers,
            memCacheWidth: widget.memCacheWidth,
            fadeInDuration: Duration.zero,
            fadeOutDuration: Duration.zero,
            placeholderFadeInDuration: Duration.zero,
            filterQuality: FilterQuality.low,
            fit: BoxFit.fill,
            width: double.infinity,
            height: double.infinity,
            placeholder: (_, __) => ColoredBox(color: clay.canvasDeep),
            errorWidget: (_, url, __) {
              _handleImageError(url);
              return Container(
                color: clay.surfaceElevated,
                child: widget.fallbackIcon,
              );
            },
          )
        : Container(
            color: clay.surfaceElevated,
            child: widget.fallbackIcon,
          );

    return Container(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(widget.radius),
        color: Colors.transparent,
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(widget.radius),
        child: widget.overlay == null
            ? imageChild
            : Stack(
                fit: StackFit.expand,
                children: [
                  imageChild,
                  widget.overlay!,
                ],
              ),
      ),
    );
  }
}

class ClayPortraitMovieCard extends StatelessWidget {
  const ClayPortraitMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 128,
    this.posterHeight = 192,
    this.rank,
    this.isCollectionTile = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? posterHeight;
  final int? rank;
  final bool isCollectionTile;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final hasTitle = movie.title.trim().isNotEmpty;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              if (posterHeight != null)
                SizedBox(
                  height: posterHeight,
                  width: double.infinity,
                  child: _buildPosterFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 2 / 3,
                  child: _buildPosterFrame(clay),
                ),
              if (hasTitle) ...[
                const SizedBox(height: 6),
                SizedBox(
                  width: double.infinity,
                  child: Text(
                    movie.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: (width != null && width! <= 105) ? 11.5 : 12.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPosterFrame(ClayColors clay) {
    final isStaff = movie.source.toLowerCase() == 'staff';
    final languageBadge =
        (isCollectionTile || isStaff) ? null : movie.movieLanguageBadge;
    final hasLanguageBadge =
        languageBadge != null && languageBadge.isNotEmpty;
    final rawTitleImg = movie.titleImageUrl.trim();
    final showTitleImage =
        rawTitleImg.isNotEmpty && !isCollectionTile && !isStaff;
    final imageUrl =
        movie.coverUrl.isNotEmpty ? movie.coverUrl : movie.backdropUrl;
    final kukuRawFallback = KukuTvApiService.fallbackRawImageUrl(imageUrl);
    final fallbackUrl = kukuRawFallback.isNotEmpty
        ? kukuRawFallback
        : (movie.backdropUrl.isNotEmpty && movie.backdropUrl != imageUrl)
            ? movie.backdropUrl
            : '';
    final effectiveHeaders = movie.customHeaders.isNotEmpty
        ? movie.customHeaders
        : KukuTvApiService.imageHeadersForUrl(imageUrl);
    final decodeW = (width != null && width! <= 105) ? 180 : 260;

    Widget? overlayWidget;
    if (hasLanguageBadge || showTitleImage) {
      overlayWidget = Stack(
        fit: StackFit.expand,
        children: [
          if (hasLanguageBadge)
            Positioned(
              top: 6,
              left: 6,
              child: _MovieLanguageTag(language: languageBadge),
            ),
          if (showTitleImage)
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              height: (width != null && width! <= 105) ? 42 : 54,
              child: CachedNetworkImage(
                imageUrl: rawTitleImg,
                httpHeaders: movie.customHeaders.isNotEmpty
                    ? movie.customHeaders
                    : KukuTvApiService.imageHeadersForUrl(rawTitleImg),
                memCacheWidth: decodeW,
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
                      horizontal: 8,
                      vertical: 6,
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
      );
    }

    return _TransparentPosterFrame(
      imageUrl: imageUrl,
      fallbackImageUrl: fallbackUrl,
      httpHeaders: effectiveHeaders,
      memCacheWidth: decodeW,
      radius: 6,
      fallbackIcon: Icon(
        isStaff ? Icons.person_rounded : Icons.movie_creation_outlined,
        color: clay.textMuted,
      ),
      overlay: overlayWidget,
    );
  }
}

class ClayLandscapeMovieCard extends StatelessWidget {
  const ClayLandscapeMovieCard({
    super.key,
    required this.movie,
    required this.onTap,
    this.width = 210,
    this.frameHeight = 118,
    this.isCollectionTile = false,
  });

  final MovieItem movie;
  final VoidCallback onTap;
  final double? width;
  final double? frameHeight;
  final bool isCollectionTile;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final hasTitle = movie.title.trim().isNotEmpty;

    return RepaintBoundary(
      child: ClayTapScale(
        onTap: onTap,
        child: SizedBox(
          width: width,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              if (frameHeight != null)
                SizedBox(
                  height: frameHeight,
                  width: width ?? double.infinity,
                  child: _buildLandscapeFrame(clay),
                )
              else
                AspectRatio(
                  aspectRatio: 16 / 9,
                  child: _buildLandscapeFrame(clay),
                ),
              if (hasTitle) ...[
                const SizedBox(height: 6),
                SizedBox(
                  width: double.infinity,
                  child: Text(
                    movie.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: (width != null && width! <= 190) ? 12.0 : 12.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildLandscapeFrame(ClayColors clay) {
    final languageBadge = isCollectionTile ? null : movie.movieLanguageBadge;
    final imageUrl =
        movie.backdropUrl.isNotEmpty ? movie.backdropUrl : movie.coverUrl;
    final decodeW = (width != null && width! <= 190) ? 350 : 420;

    final fallbackUrl =
        (movie.coverUrl.isNotEmpty && movie.coverUrl != imageUrl)
            ? movie.coverUrl
            : '';

    return _TransparentPosterFrame(
      imageUrl: imageUrl,
      fallbackImageUrl: fallbackUrl,
      httpHeaders: movie.customHeaders,
      memCacheWidth: decodeW,
      radius: 6,
      fallbackIcon: const SizedBox.shrink(),
      overlay: (languageBadge != null && languageBadge.isNotEmpty)
          ? Positioned(
              top: 6,
              left: 6,
              child: _MovieLanguageTag(language: languageBadge),
            )
          : null,
    );
  }
}

class _MovieLanguageTag extends StatelessWidget {
  const _MovieLanguageTag({required this.language});

  final String language;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(5),
      ),
      child: Text(
        language,
        style: const TextStyle(
          color: ClayPalette.movieBoxRed,
          fontSize: 9.5,
          fontWeight: FontWeight.w800,
          shadows: [
            Shadow(color: Colors.black54, blurRadius: 3),
          ],
        ),
      ),
    );
  }
}
