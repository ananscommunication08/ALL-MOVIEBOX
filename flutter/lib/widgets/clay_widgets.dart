import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter_svg/flutter_svg.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';

class ClayTapScale extends StatefulWidget {
  const ClayTapScale({
    super.key,
    required this.child,
    this.onTap,
    this.onLongPress,
    this.pressedScale = 0.95,
  });

  final Widget child;
  final VoidCallback? onTap;
  final VoidCallback? onLongPress;
  final double pressedScale;

  @override
  State<ClayTapScale> createState() => _ClayTapScaleState();
}

class _ClayTapScaleState extends State<ClayTapScale> {
  bool _pressed = false;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTapDown: (_) => setState(() => _pressed = true),
      onTapUp: (_) => setState(() => _pressed = false),
      onTapCancel: () => setState(() => _pressed = false),
      onTap: widget.onTap,
      onLongPress: widget.onLongPress,
      child: AnimatedScale(
        scale: _pressed ? widget.pressedScale : 1.0,
        duration: const Duration(milliseconds: 110),
        curve: Curves.easeOutCubic,
        child: widget.child,
      ),
    );
  }
}

class ClayContainer extends StatelessWidget {
  const ClayContainer({
    super.key,
    required this.child,
    this.color,
    this.radius = 20,
    this.depth = 1.0,
    this.padding,
    this.borderColor,
    this.width,
    this.height,
  });

  final Widget child;
  final Color? color;
  final double radius;
  final double depth;
  final EdgeInsetsGeometry? padding;
  final Color? borderColor;
  final double? width;
  final double? height;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Container(
      width: width,
      height: height,
      padding: padding,
      decoration: ClayDecorations.puffy(
        clay,
        color: color ?? clay.surface,
        radius: radius,
        depth: depth,
        borderColor: borderColor,
      ),
      child: child,
    );
  }
}

class ClayIconButton extends StatelessWidget {
  const ClayIconButton({
    super.key,
    required this.icon,
    required this.tooltip,
    required this.onTap,
    this.size = 40,
    this.badgeCount = 0,
    this.iconColor,
  });

  final IconData icon;
  final String tooltip;
  final VoidCallback onTap;
  final double size;
  final int badgeCount;
  final Color? iconColor;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Tooltip(
      message: tooltip,
      child: ClayTapScale(
        onTap: onTap,
        pressedScale: 0.90,
        child: SizedBox(
          width: 44,
          height: 46,
          child: Center(
            child: Stack(
              clipBehavior: Clip.none,
              children: [
                ClayContainer(
                  width: size,
                  height: size,
                  radius: 14,
                  depth: 0.72,
                  color: clay.surfaceElevated,
                  child: Icon(
                    icon,
                    color: iconColor ?? clay.textPrimary,
                    size: 19,
                  ),
                ),
                if (badgeCount > 0)
                  Positioned(
                    right: -2,
                    top: -2,
                    child: Container(
                      width: 11,
                      height: 11,
                      decoration: ClayDecorations.crimsonOrb(
                        radius: 99,
                        depth: 0.4,
                      ),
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

class ClayPillChip extends StatelessWidget {
  const ClayPillChip({
    super.key,
    required this.label,
    required this.selected,
    required this.onTap,
    this.icon,
    this.accentColor = ClayPalette.movieBoxRed,
    this.borderRadius = 999,
    this.expand = false,
    this.padding,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;
  final IconData? icon;
  final Color accentColor;
  final double borderRadius;
  final bool expand;
  final EdgeInsetsGeometry? padding;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return ClayTapScale(
      onTap: onTap,
      pressedScale: 0.94,
      child: AnimatedContainer(
        width: expand ? double.infinity : null,
        duration: const Duration(milliseconds: 180),
        padding: padding ??
            EdgeInsets.symmetric(
              horizontal: expand ? 6 : 15,
              vertical: 9,
            ),
        decoration: selected
            ? ClayDecorations.pastelPill(
                clay,
                accentColor,
                radius: borderRadius,
                depth: 0.9,
              )
            : ClayDecorations.puffy(
                clay,
                color: clay.surface,
                radius: borderRadius,
                depth: 0.8,
              ),
        child: Row(
          mainAxisSize: expand ? MainAxisSize.max : MainAxisSize.min,
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            if (icon != null) ...[
              Icon(
                icon,
                size: 14,
                color: selected ? Colors.white : clay.textSecondary,
              ),
              const SizedBox(width: 6),
            ],
            Flexible(
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: selected ? Colors.white : clay.textPrimary,
                  fontSize: 12.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class ClaySubjectBadge extends StatelessWidget {
  const ClaySubjectBadge({
    super.key,
    required this.info,
  });

  final SubjectTypeInfo info;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(9),
        color: clay.badgeFill,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(
            info.icon,
            size: 10.5,
            color: info.primaryColor,
          ),
          const SizedBox(width: 3),
          Text(
            info.shortBadge,
            style: TextStyle(
              color: clay.badgeText,
              fontSize: 9.5,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}

class ClayMovieBoxLogo extends StatelessWidget {
  const ClayMovieBoxLogo({super.key, this.size = 36});

  final double size;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: ClayDecorations.crimsonOrb(radius: size * 0.34, depth: 0.8),
      child: CustomPaint(
        painter: _PlayTrianglePainter(),
      ),
    );
  }
}

class _PlayTrianglePainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = Colors.white
      ..style = PaintingStyle.fill;
    final path = Path();
    final cx = size.width * 0.53;
    final cy = size.height * 0.5;
    final r = size.width * 0.24;
    path.moveTo(cx - r * 0.65, cy - r * 0.9);
    path.lineTo(cx + r * 0.95, cy);
    path.lineTo(cx - r * 0.65, cy + r * 0.9);
    path.close();
    canvas.drawPath(path, paint);
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

class ClayServerBadgeIcon extends StatelessWidget {
  const ClayServerBadgeIcon({
    super.key,
    required this.server,
    this.size = 36,
    this.circular = false,
  });

  final AppServer server;
  final double size;
  final bool circular;

  @override
  Widget build(BuildContext context) {
    if (server.logoUrl.isEmpty) {
      if (circular) {
        return Container(
          width: size,
          height: size,
          decoration: ClayDecorations.crimsonOrb(radius: 999, depth: 0.8),
          child: CustomPaint(
            painter: _PlayTrianglePainter(),
          ),
        );
      }
      return ClayMovieBoxLogo(size: size);
    }

    final clay = context.clay;
    final boxRadius = circular ? 999.0 : size * 0.32;
    final innerRadius = circular ? 999.0 : size * 0.2;
    return ClayContainer(
      width: size,
      height: size,
      radius: boxRadius,
      depth: 0.7,
      color: clay.surfaceElevated,
      padding: circular ? const EdgeInsets.all(2) : const EdgeInsets.all(5),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(innerRadius),
        child: server.logoUrl.endsWith('.svg')
            ? SvgPicture.network(
                server.logoUrl,
                fit: BoxFit.contain,
                placeholderBuilder: (_) => Icon(
                  Icons.bolt_rounded,
                  color: server.accentColor,
                  size: size * 0.52,
                ),
              )
            : CachedNetworkImage(
                imageUrl: server.logoUrl,
                memCacheWidth: 160,
                fit: circular ? BoxFit.cover : BoxFit.contain,
                errorWidget: (_, __, ___) => server == AppServer.server1
                    ? ClayMovieBoxLogo(size: size * 0.72)
                    : Icon(
                        Icons.dns_rounded,
                        color: server.accentColor,
                        size: size * 0.52,
                      ),
              ),
      ),
    );
  }
}

class ClayShimmerBox extends StatefulWidget {
  const ClayShimmerBox({
    super.key,
    this.width,
    this.height,
    this.radius = 18,
  });

  final double? width;
  final double? height;
  final double radius;

  @override
  State<ClayShimmerBox> createState() => _ClayShimmerBoxState();
}

class _ClayShimmerBoxState extends State<ClayShimmerBox>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1100),
  )..repeat(reverse: true);

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    return RepaintBoundary(
      child: AnimatedBuilder(
        animation: _controller,
        builder: (_, __) {
          final color = Color.lerp(
            clay.surface,
            clay.surfaceBright,
            _controller.value * 0.7,
          )!;
          return Container(
            width: widget.width,
            height: widget.height,
            decoration: ClayDecorations.puffy(
              clay,
              color: color,
              radius: widget.radius,
              depth: 0.75,
            ),
          );
        },
      ),
    );
  }
}
