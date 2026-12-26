import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

enum VideoAspectMode {
  fit(label: 'Fit', icon: Icons.fit_screen_rounded),
  fill(label: 'Fill', icon: Icons.open_in_full_rounded),
  stretch(label: 'Stretch', icon: Icons.swap_horiz_rounded),
  zoom(label: 'Zoom', icon: Icons.zoom_in_rounded),
  ratio16x9(label: '16:9', icon: Icons.crop_16_9_rounded),
  ratio4x3(label: '4:3', icon: Icons.crop_landscape_rounded);

  const VideoAspectMode({required this.label, required this.icon});
  final String label;
  final IconData icon;
}

class ClayPlayerCircleButton extends StatelessWidget {
  const ClayPlayerCircleButton({
    super.key,
    required this.icon,
    required this.onTap,
    this.tooltip,
    this.size = 44,
    this.iconSize = 21,
    this.isActive = false,
  });

  final IconData icon;
  final VoidCallback onTap;
  final String? tooltip;
  final double size;
  final double iconSize;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final btn = ClayTapScale(
      onTap: onTap,
      pressedScale: 0.90,
      child: SizedBox(
        width: size < 48 ? 48 : size,
        height: size < 48 ? 48 : size,
        child: Center(
          child: Container(
            width: size,
            height: size,
            decoration: isActive
                ? ClayDecorations.coralOrb(radius: 999, depth: 0.85)
                : (clay.isDark
                    ? ClayDecorations.puffy(
                        clay,
                        color: clay.surfaceElevated,
                        radius: 999,
                        depth: 0.85,
                      )
                    : ClayDecorations.playerWhiteTile(
                        radius: 999,
                        depth: 0.85,
                      )),
            child: Icon(
              icon,
              size: iconSize,
              color: isActive
                  ? ClayPalette.playerPlum
                  : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum),
            ),
          ),
        ),
      ),
    );
    if (tooltip != null) {
      return Tooltip(message: tooltip!, child: btn);
    }
    return btn;
  }
}

class ClayLabeledPlayerButton extends StatelessWidget {
  const ClayLabeledPlayerButton({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.isActive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        ClayPlayerCircleButton(
          icon: icon,
          onTap: onTap,
          tooltip: label,
          size: 46,
          iconSize: 22,
          isActive: isActive,
        ),
        const SizedBox(height: 3),
        Text(
          label,
          style: const TextStyle(
            color: Colors.white,
            fontSize: 11,
            fontWeight: FontWeight.w700,
            shadows: [
              Shadow(
                color: Colors.black54,
                blurRadius: 4,
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// Normal crisp labeled icon button (no puffy clay container) for Shorts Player.
class ClayShortsActionButton extends StatelessWidget {
  const ClayShortsActionButton({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.isActive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: label,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(8),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                icon,
                size: 27,
                color: isActive ? ClayPalette.coralPink : Colors.white,
                shadows: const [
                  Shadow(color: Colors.black54, blurRadius: 6),
                ],
              ),
              const SizedBox(height: 2),
              Text(
                label,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 10.5,
                  fontWeight: FontWeight.w700,
                  shadows: [
                    Shadow(color: Colors.black54, blurRadius: 4),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Custom seek forward / backward vector icon matching the sharp two-step + bar silhouette.
class ClayFastDirectionIcon extends StatelessWidget {
  const ClayFastDirectionIcon({
    super.key,
    required this.isForward,
    this.size = 28,
    this.color = Colors.white,
  });

  final bool isForward;
  final double size;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: size,
      height: size,
      child: CustomPaint(
        painter: _ClayFastDirectionPainter(
          isForward: isForward,
          color: color,
        ),
      ),
    );
  }
}

class _ClayFastDirectionPainter extends CustomPainter {
  const _ClayFastDirectionPainter({
    required this.isForward,
    required this.color,
  });

  final bool isForward;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    if (!isForward) {
      canvas.translate(size.width, 0);
      canvas.scale(-1, 1);
    }

    final w = size.width;
    final h = size.height;
    final paint = Paint()
      ..color = color
      ..style = PaintingStyle.fill
      ..isAntiAlias = true;

    // 1. Left solid rounded triangle
    final tri1 = Path()
      ..moveTo(w * 0.08, h * 0.19)
      ..quadraticBezierTo(w * 0.00, h * 0.19, w * 0.00, h * 0.28)
      ..lineTo(w * 0.00, h * 0.72)
      ..quadraticBezierTo(w * 0.00, h * 0.81, w * 0.08, h * 0.81)
      ..quadraticBezierTo(w * 0.11, h * 0.81, w * 0.15, h * 0.79)
      ..lineTo(w * 0.51, h * 0.56)
      ..quadraticBezierTo(w * 0.58, h * 0.50, w * 0.51, h * 0.44)
      ..lineTo(w * 0.15, h * 0.21)
      ..quadraticBezierTo(w * 0.11, h * 0.19, w * 0.08, h * 0.19)
      ..close();

    // 2. Right chevron triangle (with curved crescent gap separating from left triangle)
    final tri2 = Path()
      ..moveTo(w * 0.41, h * 0.19)
      ..quadraticBezierTo(w * 0.34, h * 0.19, w * 0.35, h * 0.27)
      ..lineTo(w * 0.56, h * 0.41)
      ..quadraticBezierTo(w * 0.67, h * 0.50, w * 0.56, h * 0.59)
      ..lineTo(w * 0.35, h * 0.73)
      ..quadraticBezierTo(w * 0.34, h * 0.81, w * 0.41, h * 0.81)
      ..quadraticBezierTo(w * 0.45, h * 0.81, w * 0.49, h * 0.78)
      ..lineTo(w * 0.84, h * 0.57)
      ..lineTo(w * 0.84, h * 0.43)
      ..lineTo(w * 0.49, h * 0.22)
      ..quadraticBezierTo(w * 0.45, h * 0.19, w * 0.41, h * 0.19)
      ..close();

    // 3. Tall vertical rounded pill bar on the right
    final bar = RRect.fromLTRBR(
      w * 0.81,
      h * 0.15,
      w * 1.00,
      h * 0.85,
      Radius.circular(w * 0.095),
    );

    canvas.drawPath(tri1, paint);
    canvas.drawPath(tri2, paint);
    canvas.drawRRect(bar, paint);
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _ClayFastDirectionPainter oldDelegate) =>
      oldDelegate.isForward != isForward || oldDelegate.color != color;
}

class ClayCleanDirectionButton extends StatelessWidget {
  const ClayCleanDirectionButton({
    super.key,
    required this.isForward,
    required this.onTap,
    required this.tooltip,
    this.iconSize = 28,
  });

  final bool isForward;
  final VoidCallback onTap;
  final String tooltip;
  final double iconSize;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(999),
        child: SizedBox(
          width: 48,
          height: 48,
          child: Center(
            child: ClayFastDirectionIcon(
              isForward: isForward,
              size: iconSize,
              color: Colors.white,
            ),
          ),
        ),
      ),
    );
  }
}

/// Normal crisp icon button without clay circle background for Mini-Player & Fullscreen.
class ClayCleanPlayerIconButton extends StatelessWidget {
  const ClayCleanPlayerIconButton({
    super.key,
    required this.icon,
    required this.onTap,
    required this.tooltip,
    this.iconSize = 24,
    this.isActive = false,
  });

  final IconData icon;
  final VoidCallback onTap;
  final String tooltip;
  final double iconSize;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(999),
        child: SizedBox(
          width: 48,
          height: 48,
          child: Center(
            child: Icon(
              icon,
              size: iconSize,
              color: isActive ? ClayPalette.coralPink : Colors.white,
              shadows: const [
                Shadow(color: Colors.black54, blurRadius: 6),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Normal thin video seekbar for Mini-Player, Shorts Player, and Fullscreen Player.
class ClayThinSeekBar extends StatelessWidget {
  const ClayThinSeekBar({
    super.key,
    required this.position,
    required this.duration,
    required this.onSeek,
    this.compact = false,
    this.showThumb = true,
    this.activeColor,
    this.inactiveColor,
  });

  final Duration position;
  final Duration duration;
  final ValueChanged<Duration> onSeek;
  final bool compact;
  final bool showThumb;
  final Color? activeColor;
  final Color? inactiveColor;

  @override
  Widget build(BuildContext context) {
    final totalMs = duration.inMilliseconds;
    final posMs = totalMs > 0
        ? position.inMilliseconds.clamp(0, totalMs).toDouble()
        : 0.0;
    final effectiveActive = activeColor ?? ClayPalette.coralPink;

    if (Overlay.maybeOf(context) == null) {
      final clay = context.clay;
      final fraction =
          totalMs > 0 ? (posMs / totalMs).clamp(0.0, 1.0) : 0.0;
      final trackHeight = compact ? 3.5 : 2.5;
      final barHeight = compact ? 14.0 : 24.0;
      final thumbRadius = showThumb ? 5.0 : 0.0;
      final effectiveInactive = inactiveColor ??
          (clay.isDark
              ? Colors.white.withValues(alpha: 0.24)
              : Colors.black.withValues(alpha: 0.14));

      return Semantics(
        slider: true,
        label: 'Playback progress',
        child: LayoutBuilder(
          builder: (context, constraints) {
            final maxWidth =
                constraints.maxWidth.isFinite && constraints.maxWidth > 0
                    ? constraints.maxWidth
                    : 1.0;
            final safeSpan = (maxWidth - thumbRadius * 2) > 0
                ? (maxWidth - thumbRadius * 2)
                : 0.0;
            final thumbLeft = (safeSpan * fraction).clamp(0.0, safeSpan);

            void seekAt(Offset localPos) {
              if (totalMs <= 0) return;
              final pct = (localPos.dx / maxWidth).clamp(0.0, 1.0);
              onSeek(Duration(milliseconds: (totalMs * pct).round()));
            }

            return GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTapDown: (d) => seekAt(d.localPosition),
              onHorizontalDragUpdate: (d) => seekAt(d.localPosition),
              child: SizedBox(
                width: double.infinity,
                height: barHeight,
                child: Stack(
                  alignment: Alignment.centerLeft,
                  children: [
                    Container(
                      height: trackHeight,
                      decoration: BoxDecoration(
                        color: effectiveInactive,
                        borderRadius: BorderRadius.circular(999),
                      ),
                    ),
                    FractionallySizedBox(
                      widthFactor: fraction,
                      child: Container(
                        height: trackHeight,
                        decoration: BoxDecoration(
                          color: effectiveActive,
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                    ),
                    if (showThumb)
                      Positioned(
                        left: thumbLeft,
                        child: Container(
                          width: thumbRadius * 2,
                          height: thumbRadius * 2,
                          decoration: BoxDecoration(
                            color: effectiveActive,
                            shape: BoxShape.circle,
                            boxShadow: [
                              BoxShadow(
                                color: Colors.black.withValues(alpha: 0.22),
                                blurRadius: 3,
                              ),
                            ],
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            );
          },
        ),
      );
    }

    final slider = SliderTheme(
      data: SliderTheme.of(context).copyWith(
        trackHeight: compact ? 3.5 : 2.5,
        trackShape: compact ? const RectangularSliderTrackShape() : null,
        thumbShape: showThumb
            ? RoundSliderThumbShape(
                enabledThumbRadius: compact ? 5.5 : 5.5,
              )
            : SliderComponentShape.noThumb,
        overlayShape: (compact || !showThumb)
            ? SliderComponentShape.noOverlay
            : const RoundSliderOverlayShape(overlayRadius: 12),
        activeTrackColor: effectiveActive,
        inactiveTrackColor:
            inactiveColor ?? Colors.white.withValues(alpha: 0.35),
        thumbColor: Colors.white,
        overlayColor: effectiveActive.withValues(alpha: 0.2),
      ),
      child: Slider(
        min: 0,
        max: totalMs > 0 ? totalMs.toDouble() : 1.0,
        value: posMs,
        onChanged: totalMs > 0
            ? (v) => onSeek(Duration(milliseconds: v.round()))
            : null,
      ),
    );

    if (compact) {
      return SizedBox(
        height: 14,
        child: slider,
      );
    }
    return slider;
  }
}

class ClayPlayPauseSquircle extends StatelessWidget {
  const ClayPlayPauseSquircle({
    super.key,
    required this.isPlaying,
    required this.onTap,
    this.size = 66,
    this.radius = 22,
  });

  final bool isPlaying;
  final VoidCallback onTap;
  final double size;
  final double radius;

  @override
  Widget build(BuildContext context) {
    return ClayTapScale(
      onTap: onTap,
      pressedScale: 0.90,
      child: Container(
        width: size,
        height: size,
        decoration: ClayDecorations.coralOrb(radius: radius, depth: 1.05),
        child: Icon(
          isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded,
          color: ClayPalette.playerPlum,
          size: size * 0.52,
        ),
      ),
    );
  }
}

class ClayPlayerProgressBar extends StatelessWidget {
  const ClayPlayerProgressBar({
    super.key,
    required this.position,
    required this.duration,
    required this.onSeek,
    this.height = 9,
  });

  final Duration position;
  final Duration duration;
  final ValueChanged<Duration> onSeek;
  final double height;

  @override
  Widget build(BuildContext context) {
    final totalMs = duration.inMilliseconds;
    final fraction = totalMs > 0
        ? (position.inMilliseconds / totalMs).clamp(0.0, 1.0)
        : 0.0;

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxWidth = constraints.maxWidth > 0 ? constraints.maxWidth : 1.0;

        void seekAt(Offset localPos) {
          if (totalMs <= 0) return;
          final pct = (localPos.dx / maxWidth).clamp(0.0, 1.0);
          onSeek(Duration(milliseconds: (totalMs * pct).round()));
        }

        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTapDown: (d) => seekAt(d.localPosition),
          onHorizontalDragUpdate: (d) => seekAt(d.localPosition),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 10),
            child: Container(
              height: height,
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.85),
                borderRadius: BorderRadius.circular(999),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.25),
                    offset: const Offset(0, 2),
                    blurRadius: 4,
                  ),
                ],
              ),
              child: Align(
                alignment: Alignment.centerLeft,
                child: FractionallySizedBox(
                  widthFactor: fraction,
                  child: Container(
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(999),
                      gradient: const LinearGradient(
                        colors: [
                          ClayPalette.coralPinkLight,
                          ClayPalette.coralPink,
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

/// Bottom Clay Settings Sheet for Portrait Shorts Player (Screenshot 5)
class ClayShortsSettingsSheet extends StatefulWidget {
  const ClayShortsSettingsSheet({
    super.key,
    required this.streams,
    required this.selectedStream,
    required this.onSelectStream,
    required this.dubs,
    required this.selectedDubIndex,
    required this.onSelectDub,
  });

  final List<MovieStream> streams;
  final MovieStream? selectedStream;
  final ValueChanged<MovieStream> onSelectStream;
  final List<DubLanguage> dubs;
  final int selectedDubIndex;
  final ValueChanged<int> onSelectDub;

  @override
  State<ClayShortsSettingsSheet> createState() =>
      _ClayShortsSettingsSheetState();
}

class _ClayShortsSettingsSheetState extends State<ClayShortsSettingsSheet> {
  int _tabIndex = 0;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final sheetBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final wellBg = clay.isDark ? clay.canvasDeep : ClayPalette.playerLavenderDeep;
    final handleColor = clay.isDark
        ? clay.textMuted.withValues(alpha: 0.45)
        : const Color(0xFFB7AEDF);
    final dubLabels = widget.dubs.isNotEmpty
        ? widget.dubs.map((d) => d.displayName).toList()
        : const ['Original'];

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: Container(
          decoration: BoxDecoration(
            color: sheetBg,
            borderRadius: BorderRadius.circular(10),
            boxShadow: [
              BoxShadow(
                color: clay.isDark
                    ? Colors.black.withValues(alpha: 0.45)
                    : ClayPalette.playerPlum.withValues(alpha: 0.28),
                offset: const Offset(0, 10),
                blurRadius: 24,
              ),
            ],
          ),
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 44,
                height: 5,
                decoration: BoxDecoration(
                  color: handleColor,
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
              const SizedBox(height: 16),
              _ClayInsetTabPair(
                leftLabel: 'Quality',
                leftIcon: Icons.hd_outlined,
                rightLabel: 'Audio',
                rightIcon: Icons.volume_up_rounded,
                activeIndex: _tabIndex,
                onChanged: (idx) => setState(() => _tabIndex = idx),
              ),
              const SizedBox(height: 14),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(6),
                decoration: BoxDecoration(
                  color: wellBg,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: _tabIndex == 0
                    ? (() {
                        final realStreams = widget.streams
                            .where((s) =>
                                s.url.trim().isNotEmpty() &&
                                s.numericResolution > 0)
                            .toList();
                        if (realStreams.isEmpty) {
                          final emptyFg = clay.isDark
                              ? clay.textSecondary
                              : ClayPalette.playerPlum.withValues(alpha: 0.7);
                          return SizedBox(
                            height: 44,
                            child: Center(
                              child: Text(
                                'No qualities available',
                                style: TextStyle(
                                  color: emptyFg,
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ),
                          );
                        }
                        final selIdx = realStreams
                            .indexWhere(
                              (s) =>
                                  s.url == widget.selectedStream?.url &&
                                  s.numericResolution ==
                                      widget.selectedStream?.numericResolution,
                            )
                            .clamp(0, realStreams.length - 1);
                        return _ClayMultiRowEqualGrid(
                          labels:
                              realStreams.map((s) => s.displayLabel).toList(),
                          selectedIndex: selIdx,
                          maxSingleRow: 4,
                          itemHeight: 44,
                          fontSize: 13.5,
                          onTapIndex: (idx) {
                            if (idx < realStreams.length) {
                              widget.onSelectStream(realStreams[idx]);
                            }
                            Navigator.of(context).pop();
                          },
                        );
                      })()
                    : _ClayMultiRowEqualGrid(
                        labels: dubLabels,
                        selectedIndex: widget.selectedDubIndex
                            .clamp(0, dubLabels.length - 1),
                        onTapIndex: (idx) {
                          if (widget.dubs.isNotEmpty) {
                            widget.onSelectDub(idx);
                          }
                          Navigator.of(context).pop();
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

/// Bottom Aspect Ratio Sheet for Shorts Player.
class ClayShortsAspectSheet extends StatelessWidget {
  const ClayShortsAspectSheet({
    super.key,
    required this.activeMode,
    required this.onSelectMode,
  });

  final VideoAspectMode activeMode;
  final ValueChanged<VideoAspectMode> onSelectMode;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final sheetBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final handleColor = clay.isDark
        ? clay.textMuted.withValues(alpha: 0.45)
        : const Color(0xFFB7AEDF);
    final titleColor =
        clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: Container(
          decoration: BoxDecoration(
            color: sheetBg,
            borderRadius: BorderRadius.circular(10),
          ),
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 44,
                height: 5,
                decoration: BoxDecoration(
                  color: handleColor,
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
              const SizedBox(height: 12),
              Text(
                'Aspect ratio',
                style: TextStyle(
                  color: titleColor,
                  fontSize: 15.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 14),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: VideoAspectMode.values.length,
                gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: 3,
                  mainAxisSpacing: 10,
                  crossAxisSpacing: 10,
                  childAspectRatio: 1.15,
                ),
                itemBuilder: (context, idx) {
                  final mode = VideoAspectMode.values[idx];
                  final selected = mode == activeMode;
                  final fg = selected
                      ? ClayPalette.playerPlum
                      : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
                  return ClayTapScale(
                    onTap: () {
                      onSelectMode(mode);
                      Navigator.of(context).pop();
                    },
                    child: Container(
                      decoration: selected
                          ? ClayDecorations.coralOrb(radius: 8, depth: 0.85)
                          : (clay.isDark
                              ? ClayDecorations.puffy(
                                  clay,
                                  color: clay.surface,
                                  radius: 8,
                                  depth: 0.75,
                                )
                              : ClayDecorations.playerWhiteTile(
                                  radius: 8,
                                  depth: 0.75,
                                )),
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(
                            mode.icon,
                            size: 20,
                            color: fg,
                          ),
                          const SizedBox(height: 5),
                          Text(
                            mode.label,
                            style: TextStyle(
                              color: fg,
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Full-Width Bottom Clay Settings Panel for Landscape Movie & Series Player.
class ClayLandscapeSettingsPanel extends StatefulWidget {
  const ClayLandscapeSettingsPanel({
    super.key,
    required this.streams,
    required this.selectedStream,
    required this.onSelectStream,
    required this.dubs,
    required this.selectedDubIndex,
    required this.onSelectDub,
  });

  final List<MovieStream> streams;
  final MovieStream? selectedStream;
  final ValueChanged<MovieStream> onSelectStream;
  final List<DubLanguage> dubs;
  final int selectedDubIndex;
  final ValueChanged<int> onSelectDub;

  @override
  State<ClayLandscapeSettingsPanel> createState() =>
      _ClayLandscapeSettingsPanelState();
}

class _ClayLandscapeSettingsPanelState
    extends State<ClayLandscapeSettingsPanel> {
  int _tabIndex = 0;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final sheetBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final wellBg = clay.isDark ? clay.canvasDeep : ClayPalette.playerLavenderDeep;
    final qualityList = widget.streams
        .where((s) => s.url.trim().isNotEmpty && s.numericResolution > 0)
        .toList();
    final qualityLabels = qualityList.map((s) => s.displayLabel).toList();
    final selectedQualityIdx = qualityList.isNotEmpty
        ? qualityList
            .indexWhere(
              (s) =>
                  s.url == widget.selectedStream?.url &&
                  s.numericResolution ==
                      widget.selectedStream?.numericResolution,
            )
            .clamp(0, qualityList.length - 1)
        : 0;
    final dubLabels = widget.dubs.isNotEmpty
        ? widget.dubs.map((d) => d.displayName).toList()
        : const ['Original'];

    return Container(
      width: double.infinity,
      margin: const EdgeInsets.fromLTRB(12, 0, 12, 10),
      padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
      decoration: BoxDecoration(
        color: sheetBg,
        borderRadius: BorderRadius.circular(10),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.34),
            offset: const Offset(0, -4),
            blurRadius: 18,
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          _ClayInsetTabPair(
            leftLabel: 'Quality',
            rightLabel: 'Audio',
            activeIndex: _tabIndex,
            onChanged: (idx) => setState(() => _tabIndex = idx),
          ),
          const SizedBox(height: 10),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(5),
            decoration: BoxDecoration(
              color: wellBg,
              borderRadius: BorderRadius.circular(8),
            ),
            child: _tabIndex == 0
                ? (qualityLabels.isEmpty
                    ? SizedBox(
                        height: 42,
                        child: Center(
                          child: Text(
                            'No qualities available',
                            style: TextStyle(
                              color: clay.isDark
                                  ? clay.textSecondary
                                  : ClayPalette.playerPlum
                                      .withValues(alpha: 0.7),
                              fontSize: 13,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                      )
                    : _ClayMultiRowEqualGrid(
                        labels: qualityLabels,
                        selectedIndex: selectedQualityIdx,
                        maxSingleRow: 6,
                        itemHeight: 42,
                        fontSize: 13.5,
                        onTapIndex: (idx) {
                          if (idx < qualityList.length) {
                            widget.onSelectStream(qualityList[idx]);
                          }
                        },
                      ))
                : _ClayMultiRowEqualGrid(
                    labels: dubLabels,
                    selectedIndex:
                        widget.selectedDubIndex.clamp(0, dubLabels.length - 1),
                    onTapIndex: (idx) {
                      if (widget.dubs.isNotEmpty) {
                        widget.onSelectDub(idx);
                      }
                    },
                  ),
          ),
        ],
      ),
    );
  }
}

/// Full-Width Bottom Clay Aspect Ratio Panel for Landscape Player (Single justified text row, no icons).
class ClayLandscapeAspectPanel extends StatelessWidget {
  const ClayLandscapeAspectPanel({
    super.key,
    required this.activeMode,
    required this.onSelectMode,
  });

  final VideoAspectMode activeMode;
  final ValueChanged<VideoAspectMode> onSelectMode;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final sheetBg =
        clay.isDark ? clay.surfaceElevated : ClayPalette.playerLavender;
    final wellBg = clay.isDark ? clay.canvasDeep : ClayPalette.playerLavenderDeep;
    final titleColor =
        clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;

    return Container(
      width: double.infinity,
      margin: const EdgeInsets.fromLTRB(12, 0, 12, 10),
      padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
      decoration: BoxDecoration(
        color: sheetBg,
        borderRadius: BorderRadius.circular(10),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.34),
            offset: const Offset(0, -4),
            blurRadius: 18,
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Text(
              'Aspect ratio',
              style: TextStyle(
                color: titleColor,
                fontSize: 15,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(5),
            decoration: BoxDecoration(
              color: wellBg,
              borderRadius: BorderRadius.circular(8),
            ),
            child: Row(
              children: List.generate(VideoAspectMode.values.length, (idx) {
                final mode = VideoAspectMode.values[idx];
                final selected = mode == activeMode;
                final textColor = selected
                    ? ClayPalette.playerPlum
                    : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
                return Expanded(
                  child: ClayTapScale(
                    onTap: () => onSelectMode(mode),
                    child: AnimatedContainer(
                      duration: const Duration(milliseconds: 160),
                      height: 42,
                      alignment: Alignment.center,
                      decoration: selected
                          ? ClayDecorations.coralOrb(radius: 6, depth: 0.75)
                          : null,
                      child: Text(
                        mode.label,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: textColor,
                          fontSize: 13,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                );
              }),
            ),
          ),
        ],
      ),
    );
  }
}

/// Episodes Picker (Used in Bottom Landscape Panel 1-50/25cols & Portrait Bottom Sheet 1-25/5cols)
class ClayEpisodesPickerContent extends StatefulWidget {
  const ClayEpisodesPickerContent({
    super.key,
    required this.seasons,
    required this.selectedSeason,
    required this.onSelectSeason,
    required this.episodeNumbers,
    required this.selectedEpisode,
    required this.onSelectEpisode,
    this.crossAxisCount = 5,
    this.pageSize = 25,
  });

  final List<SeasonInfo> seasons;
  final int selectedSeason;
  final ValueChanged<int> onSelectSeason;
  final List<int> episodeNumbers;
  final int selectedEpisode;
  final ValueChanged<int> onSelectEpisode;
  final int crossAxisCount;
  final int pageSize;

  @override
  State<ClayEpisodesPickerContent> createState() =>
      _ClayEpisodesPickerContentState();
}

class _ClayEpisodesPickerContentState extends State<ClayEpisodesPickerContent> {
  int _selectedRangeIndex = 0;

  @override
  void initState() {
    super.initState();
    _syncRangeWithSelectedEpisode();
  }

  @override
  void didUpdateWidget(covariant ClayEpisodesPickerContent oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.selectedSeason != widget.selectedSeason ||
        !listEquals(oldWidget.episodeNumbers, widget.episodeNumbers) ||
        oldWidget.pageSize != widget.pageSize) {
      _syncRangeWithSelectedEpisode();
    }
  }

  void _syncRangeWithSelectedEpisode() {
    if (widget.episodeNumbers.length <= widget.pageSize) {
      _selectedRangeIndex = 0;
      return;
    }
    final idx = widget.episodeNumbers.indexOf(widget.selectedEpisode);
    _selectedRangeIndex = idx >= 0 ? idx ~/ widget.pageSize : 0;
  }

  String _rangeLabel(int startIdx, int endIdx) {
    final firstEp = widget.episodeNumbers[startIdx].toString().padLeft(2, '0');
    final lastEp = widget.episodeNumbers[endIdx - 1].toString().padLeft(2, '0');
    return '$firstEp-$lastEp';
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final titleColor =
        clay.isDark ? clay.textPrimary : ClayPalette.playerPlum;
    final total = widget.episodeNumbers.length;
    final pageSize = widget.pageSize;
    final showRangeTabs = total > pageSize;
    final totalChunks = showRangeTabs ? (total / pageSize).ceil() : 1;
    final safeChunk = _selectedRangeIndex.clamp(0, totalChunks - 1);

    final List<int> visibleEpisodes;
    if (showRangeTabs) {
      final start = safeChunk * pageSize;
      final end = (start + pageSize).clamp(0, total);
      visibleEpisodes = widget.episodeNumbers.sublist(start, end);
    } else {
      visibleEpisodes = widget.episodeNumbers;
    }

    final isDenseRow = widget.crossAxisCount >= 20;

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Center(
          child: Text(
            'Episodes',
            style: TextStyle(
              color: titleColor,
              fontSize: 15.5,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        if (widget.seasons.length > 1) ...[
          const SizedBox(height: 8),
          SizedBox(
            height: 32,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: widget.seasons.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, idx) {
                final s = widget.seasons[idx];
                final active = s.seasonNumber == widget.selectedSeason;
                final fg = active
                    ? ClayPalette.playerPlum
                    : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
                return ClayTapScale(
                  onTap: () => widget.onSelectSeason(s.seasonNumber),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    alignment: Alignment.center,
                    decoration: active
                        ? ClayDecorations.coralOrb(radius: 6, depth: 0.6)
                        : (clay.isDark
                            ? ClayDecorations.puffy(
                                clay,
                                color: clay.surface,
                                radius: 6,
                                depth: 0.6,
                              )
                            : ClayDecorations.playerWhiteTile(
                                radius: 6,
                                depth: 0.6,
                              )),
                    child: Text(
                      'Season ${s.seasonNumber}',
                      style: TextStyle(
                        color: fg,
                        fontSize: 12.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
        if (showRangeTabs) ...[
          const SizedBox(height: 8),
          SizedBox(
            height: 30,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: totalChunks,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, chunkIdx) {
                final start = chunkIdx * pageSize;
                final end = (start + pageSize).clamp(0, total);
                final active = chunkIdx == safeChunk;
                final fg = active
                    ? ClayPalette.playerPlum
                    : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
                return ClayTapScale(
                  onTap: () => setState(() => _selectedRangeIndex = chunkIdx),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12),
                    alignment: Alignment.center,
                    decoration: active
                        ? ClayDecorations.coralOrb(radius: 6, depth: 0.6)
                        : (clay.isDark
                            ? ClayDecorations.puffy(
                                clay,
                                color: clay.surface,
                                radius: 6,
                                depth: 0.6,
                              )
                            : ClayDecorations.playerWhiteTile(
                                radius: 6,
                                depth: 0.6,
                              )),
                    child: Text(
                      _rangeLabel(start, end),
                      style: TextStyle(
                        color: fg,
                        fontSize: 12,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
        const SizedBox(height: 8),
        if (visibleEpisodes.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 22),
            child: Center(
              child: Text(
                'No episodes available',
                style: TextStyle(
                  color: titleColor.withValues(alpha: 0.72),
                  fontSize: 13.5,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          )
        else
        Flexible(
          fit: FlexFit.loose,
          child: LayoutBuilder(
            builder: (context, constraints) {
              final spacing = isDenseRow ? 4.0 : 6.0;
              final gridW =
                  constraints.maxWidth > 0 ? constraints.maxWidth : 320.0;
              final tileW =
                  (gridW - (spacing * (widget.crossAxisCount - 1))) /
                      widget.crossAxisCount;
              final fixedRows = widget.crossAxisCount == 5
                  ? 5
                  : (visibleEpisodes.length / widget.crossAxisCount)
                      .ceil()
                      .clamp(1, isDenseRow ? 2 : 7);
              final defaultRowH = isDenseRow ? 34.0 : 44.0;
              final availH = constraints.maxHeight.isFinite
                  ? constraints.maxHeight
                  : (fixedRows * defaultRowH + spacing * (fixedRows - 1));
              final rowH =
                  ((availH - spacing * (fixedRows - 1)) / fixedRows)
                      .clamp(isDenseRow ? 28.0 : 34.0, isDenseRow ? 38.0 : 46.0);
              final totalGridHeight =
                  (rowH * fixedRows) + (spacing * (fixedRows - 1));
              final childRatio = (tileW / rowH).clamp(0.45, 3.2);
              final fitsWithoutScroll = totalGridHeight <= availH + 0.5;

              return SizedBox(
                height: fitsWithoutScroll ? totalGridHeight : availH,
                child: GridView.builder(
                  physics: fitsWithoutScroll
                      ? const NeverScrollableScrollPhysics()
                      : const ClampingScrollPhysics(),
                  padding: EdgeInsets.zero,
                  itemCount: visibleEpisodes.length,
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: widget.crossAxisCount,
                    mainAxisSpacing: spacing,
                    crossAxisSpacing: spacing,
                    childAspectRatio: childRatio,
                  ),
                  itemBuilder: (context, idx) {
                    final ep = visibleEpisodes[idx];
                    final active = ep == widget.selectedEpisode;
                    final fg = active
                        ? ClayPalette.playerPlum
                        : (clay.isDark
                            ? clay.textPrimary
                            : ClayPalette.playerPlum);
                    return ClayTapScale(
                      onTap: () => widget.onSelectEpisode(ep),
                      child: Container(
                        alignment: Alignment.center,
                        decoration: active
                            ? ClayDecorations.coralOrb(
                                radius: isDenseRow ? 4 : 6,
                                depth: 0.7,
                              )
                            : (clay.isDark
                                ? ClayDecorations.puffy(
                                    clay,
                                    color: clay.surface,
                                    radius: isDenseRow ? 4 : 6,
                                    depth: 0.65,
                                  )
                                : ClayDecorations.playerWhiteTile(
                                    radius: isDenseRow ? 4 : 6,
                                    depth: 0.65,
                                  )),
                        child: Text(
                          '$ep',
                          style: TextStyle(
                            color: fg,
                            fontSize: isDenseRow ? 12 : 18,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ),
                    );
                  },
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

class _ClayInsetTabPair extends StatelessWidget {
  const _ClayInsetTabPair({
    required this.leftLabel,
    required this.rightLabel,
    required this.activeIndex,
    required this.onChanged,
    this.leftIcon,
    this.rightIcon,
  });

  final String leftLabel;
  final String rightLabel;
  final int activeIndex;
  final ValueChanged<int> onChanged;
  final IconData? leftIcon;
  final IconData? rightIcon;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final wellBg = clay.isDark ? clay.canvasDeep : ClayPalette.playerLavenderDeep;
    return Container(
      padding: const EdgeInsets.all(5),
      decoration: BoxDecoration(
        color: wellBg,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        children: [
          Expanded(
            child: _TabPill(
              label: leftLabel,
              icon: leftIcon,
              active: activeIndex == 0,
              onTap: () => onChanged(0),
            ),
          ),
          Expanded(
            child: _TabPill(
              label: rightLabel,
              icon: rightIcon,
              active: activeIndex == 1,
              onTap: () => onChanged(1),
            ),
          ),
        ],
      ),
    );
  }
}

class _TabPill extends StatelessWidget {
  const _TabPill({
    required this.label,
    required this.active,
    required this.onTap,
    this.icon,
  });

  final String label;
  final bool active;
  final VoidCallback onTap;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final fg = active
        ? ClayPalette.playerPlum
        : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
    return ClayTapScale(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 160),
        height: 40,
        alignment: Alignment.center,
        decoration: active
            ? ClayDecorations.coralOrb(radius: 6, depth: 0.75)
            : null,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (icon != null) ...[
              Icon(icon, size: 16, color: fg),
              const SizedBox(width: 6),
            ],
            Text(
              label,
              style: TextStyle(
                color: fg,
                fontSize: 13.5,
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ClayMultiRowEqualGrid extends StatelessWidget {
  const _ClayMultiRowEqualGrid({
    required this.labels,
    required this.selectedIndex,
    required this.onTapIndex,
    this.maxSingleRow = 4,
    this.itemHeight = 40,
    this.fontSize = 13,
  });

  final List<String> labels;
  final int selectedIndex;
  final ValueChanged<int> onTapIndex;
  final int maxSingleRow;
  final double itemHeight;
  final double fontSize;

  @override
  Widget build(BuildContext context) {
    if (labels.isEmpty) return const SizedBox.shrink();
    final clay = context.clay;
    final perRow = labels.length <= maxSingleRow
        ? labels.length
        : (labels.length / 2).ceil().clamp(3, maxSingleRow);
    final rows = <List<int>>[];
    for (var i = 0; i < labels.length; i += perRow) {
      final end = (i + perRow).clamp(0, labels.length);
      rows.add(List.generate(end - i, (j) => i + j));
    }

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var r = 0; r < rows.length; r++) ...[
          if (r > 0) const SizedBox(height: 6),
          Row(
            children: rows[r].map((idx) {
              final active = idx == selectedIndex;
              final fg = active
                  ? ClayPalette.playerPlum
                  : (clay.isDark ? clay.textPrimary : ClayPalette.playerPlum);
              return Expanded(
                child: ClayTapScale(
                  onTap: () => onTapIndex(idx),
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 160),
                    height: itemHeight,
                    alignment: Alignment.center,
                    decoration: active
                        ? ClayDecorations.coralOrb(radius: 6, depth: 0.75)
                        : null,
                    child: Text(
                      labels[idx],
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: fg,
                        fontSize: fontSize,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ),
              );
            }).toList(),
          ),
        ],
      ],
    );
  }
}
