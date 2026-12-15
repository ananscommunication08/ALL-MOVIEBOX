import 'dart:async';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_widgets.dart';

class ClayAnimatedSplashScreen extends StatefulWidget {
  const ClayAnimatedSplashScreen({
    super.key,
    required this.onComplete,
    this.duration = const Duration(milliseconds: 2200),
    this.exitDuration = const Duration(milliseconds: 420),
  });

  final VoidCallback onComplete;
  final Duration duration;
  final Duration exitDuration;

  @override
  State<ClayAnimatedSplashScreen> createState() =>
      _ClayAnimatedSplashScreenState();
}

class _ClayAnimatedSplashScreenState extends State<ClayAnimatedSplashScreen>
    with TickerProviderStateMixin {
  late final AnimationController _introController;
  late final AnimationController _ambientController;
  late final AnimationController _exitController;
  Timer? _finishTimer;
  bool _hasCompleted = false;

  late final Animation<double> _logoScale;
  late final Animation<double> _logoOpacity;
  late final Animation<double> _logoTilt;
  late final Animation<double> _shimmerProgress;
  late final Animation<double> _brandOpacity;
  late final Animation<Offset> _brandSlide;
  late final Animation<double> _subtitleOpacity;
  late final Animation<Offset> _subtitleSlide;
  late final Animation<double> _barProgress;
  late final Animation<double> _exitOpacity;
  late final Animation<double> _exitScale;

  @override
  void initState() {
    super.initState();

    _introController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 1650),
    );
    _ambientController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 2600),
    )..repeat();
    _exitController = AnimationController(
      vsync: this,
      duration: widget.exitDuration,
    );

    _logoScale = TweenSequence<double>([
      TweenSequenceItem(
        tween: Tween(begin: 0.42, end: 1.07)
            .chain(CurveTween(curve: Curves.easeOutCubic)),
        weight: 65,
      ),
      TweenSequenceItem(
        tween: Tween(begin: 1.07, end: 1.0)
            .chain(CurveTween(curve: Curves.easeInOut)),
        weight: 35,
      ),
    ]).animate(
      CurvedAnimation(
        parent: _introController,
        curve: const Interval(0.0, 0.56),
      ),
    );

    _logoOpacity = CurvedAnimation(
      parent: _introController,
      curve: const Interval(0.0, 0.34, curve: Curves.easeOut),
    );

    _logoTilt = Tween<double>(begin: -0.10, end: 0.0).animate(
      CurvedAnimation(
        parent: _introController,
        curve: const Interval(0.0, 0.54, curve: Curves.easeOutBack),
      ),
    );

    _shimmerProgress = Tween<double>(begin: -0.6, end: 1.6).animate(
      CurvedAnimation(
        parent: _introController,
        curve: const Interval(0.32, 0.88, curve: Curves.easeInOutSine),
      ),
    );

    _brandOpacity = CurvedAnimation(
      parent: _introController,
      curve: const Interval(0.24, 0.62, curve: Curves.easeOut),
    );
    _brandSlide = Tween<Offset>(
      begin: const Offset(0, 24),
      end: Offset.zero,
    ).animate(
      CurvedAnimation(
        parent: _introController,
        curve: const Interval(0.24, 0.65, curve: Curves.easeOutCubic),
      ),
    );

    _subtitleOpacity = CurvedAnimation(
      parent: _introController,
      curve: const Interval(0.40, 0.78, curve: Curves.easeOut),
    );
    _subtitleSlide = Tween<Offset>(
      begin: const Offset(0, 18),
      end: Offset.zero,
    ).animate(
      CurvedAnimation(
        parent: _introController,
        curve: const Interval(0.40, 0.80, curve: Curves.easeOutCubic),
      ),
    );

    _barProgress = CurvedAnimation(
      parent: _introController,
      curve: const Interval(0.45, 1.0, curve: Curves.easeInOutCubic),
    );

    _exitOpacity = Tween<double>(begin: 1.0, end: 0.0).animate(
      CurvedAnimation(parent: _exitController, curve: Curves.easeInOut),
    );
    _exitScale = Tween<double>(begin: 1.0, end: 1.06).animate(
      CurvedAnimation(parent: _exitController, curve: Curves.easeInOut),
    );

    _introController.forward();
    _finishTimer = Timer(widget.duration, _beginExit);
  }

  Future<void> _beginExit() async {
    if (!mounted || _hasCompleted) return;
    _hasCompleted = true;
    await _exitController.forward();
    if (mounted) {
      _ambientController.stop();
      widget.onComplete();
    }
  }

  @override
  void dispose() {
    _finishTimer?.cancel();
    _introController.dispose();
    _ambientController.dispose();
    _exitController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final isDark = clay.isDark;
    final bgColor = clay.canvas;
    final brandColor = isDark
        ? clay.textSecondary.withValues(alpha: 0.85)
        : clay.textPrimary.withValues(alpha: 0.88);
    final subtitleColor = isDark
        ? clay.textMuted.withValues(alpha: 0.92)
        : clay.textSecondary.withValues(alpha: 0.86);

    final overlayStyle = SystemUiOverlayStyle(
      statusBarColor: bgColor,
      statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
      statusBarBrightness: isDark ? Brightness.dark : Brightness.light,
      systemNavigationBarColor: bgColor,
      systemNavigationBarIconBrightness:
          isDark ? Brightness.light : Brightness.dark,
    );

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: overlayStyle,
      child: AnimatedBuilder(
        animation: Listenable.merge([
          _introController,
          _ambientController,
          _exitController,
        ]),
        builder: (context, _) {
          final ambientT = _ambientController.value;
          final floatDy = math.sin(ambientT * math.pi * 2) * 5.0;
          final pulseScale = 1.0 + math.sin(ambientT * math.pi * 2) * 0.035;

          return Opacity(
            opacity: _exitOpacity.value,
            child: Transform.scale(
              scale: _exitScale.value,
              child: Material(
                color: bgColor,
                child: SafeArea(
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      RepaintBoundary(
                        child: CustomPaint(
                          painter: _SplashAmbientPainter(
                            progress: ambientT,
                            introProgress: _logoOpacity.value,
                            isDark: isDark,
                            canvasColor: bgColor,
                          ),
                        ),
                      ),
                      Center(
                        child: Transform.translate(
                          offset: Offset(0, floatDy),
                          child: Opacity(
                            opacity: _logoOpacity.value,
                            child: Transform.rotate(
                              angle: _logoTilt.value,
                              child: Transform.scale(
                                scale: _logoScale.value * pulseScale,
                                child: SizedBox(
                                  width: 126,
                                  height: 126,
                                  child: ShaderMask(
                                    blendMode: BlendMode.srcATop,
                                    shaderCallback: (bounds) {
                                      final p = _shimmerProgress.value;
                                      return LinearGradient(
                                        begin: Alignment(p - 0.65, -0.8),
                                        end: Alignment(p + 0.35, 0.8),
                                        colors: [
                                          Colors.transparent,
                                          Colors.white.withValues(
                                            alpha: isDark ? 0.34 : 0.48,
                                          ),
                                          Colors.transparent,
                                        ],
                                        stops: const [0.0, 0.5, 1.0],
                                      ).createShader(bounds);
                                    },
                                    child: Image.asset(
                                      'assets/images/logo.png',
                                      fit: BoxFit.contain,
                                      errorBuilder: (_, __, ___) =>
                                          const ClayMovieBoxLogo(size: 112),
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                      Positioned(
                        left: 24,
                        right: 24,
                        bottom: 30,
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Opacity(
                              opacity: _brandOpacity.value,
                              child: Transform.translate(
                                offset: _brandSlide.value,
                                child: ShaderMask(
                                  blendMode: BlendMode.srcIn,
                                  shaderCallback: (bounds) {
                                    final shift = (ambientT * 2.0) - 0.5;
                                    final peak = isDark
                                        ? Colors.white.withValues(alpha: 0.92)
                                        : ClayPalette.blue;
                                    return LinearGradient(
                                      begin: Alignment(shift - 0.6, 0),
                                      end: Alignment(shift + 0.6, 0),
                                      colors: [brandColor, peak, brandColor],
                                      stops: const [0.0, 0.5, 1.0],
                                    ).createShader(bounds);
                                  },
                                  child: Text(
                                    'MovieBox',
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                      fontFamily: 'Nunito',
                                      color: brandColor,
                                      fontSize: 27,
                                      fontWeight: FontWeight.w800,
                                      letterSpacing: 0.4,
                                      height: 1.15,
                                    ),
                                  ),
                                ),
                              ),
                            ),
                            const SizedBox(height: 5),
                            Opacity(
                              opacity: _subtitleOpacity.value,
                              child: Transform.translate(
                                offset: _subtitleSlide.value,
                                child: Text(
                                  'Box of Movies, TV Shows, Shorts and Music',
                                  textAlign: TextAlign.center,
                                  style: TextStyle(
                                    fontFamily: 'Nunito',
                                    color: subtitleColor,
                                    fontSize: 13,
                                    fontWeight: FontWeight.w600,
                                    letterSpacing: 0.15,
                                  ),
                                ),
                              ),
                            ),
                            const SizedBox(height: 14),
                            Opacity(
                              opacity: _subtitleOpacity.value,
                              child: Container(
                                width: 108,
                                height: 3.5,
                                decoration: BoxDecoration(
                                  color: isDark
                                      ? clay.surface.withValues(alpha: 0.65)
                                      : clay.canvasDeep,
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                alignment: Alignment.centerLeft,
                                child: FractionallySizedBox(
                                  widthFactor:
                                      _barProgress.value.clamp(0.08, 1.0),
                                  child: Container(
                                    decoration: BoxDecoration(
                                      borderRadius: BorderRadius.circular(999),
                                      gradient: const LinearGradient(
                                        colors: [
                                          Color(0xFF00E5C3),
                                          Color(0xFF19A8FF),
                                          Color(0xFF4ADE80),
                                        ],
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}

class _SplashAmbientPainter extends CustomPainter {
  const _SplashAmbientPainter({
    required this.progress,
    required this.introProgress,
    required this.isDark,
    required this.canvasColor,
  });

  final double progress;
  final double introProgress;
  final bool isDark;
  final Color canvasColor;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final minDim = math.min(size.width, size.height);

    // Subtle radial glow behind the center icon matching theme brightness
    final glowRadius = minDim * (0.42 + 0.04 * math.sin(progress * math.pi * 2));
    final glowPaint = Paint()
      ..shader = RadialGradient(
        colors: [
          (isDark ? const Color(0xFF06B6D4) : const Color(0xFF3B82F6))
              .withValues(alpha: (isDark ? 0.14 : 0.10) * introProgress),
          (isDark ? const Color(0xFF10B981) : const Color(0xFF7C3AED))
              .withValues(alpha: (isDark ? 0.06 : 0.05) * introProgress),
          canvasColor.withValues(alpha: 0.0),
        ],
        stops: const [0.0, 0.48, 1.0],
      ).createShader(Rect.fromCircle(center: center, radius: glowRadius));
    canvas.drawCircle(center, glowRadius, glowPaint);

    // Two smooth staggered expanding ripple rings around the logo
    for (var i = 0; i < 2; i++) {
      final phase = (progress + i * 0.5) % 1.0;
      final radius = minDim * (0.17 + phase * 0.24);
      final fade = (1.0 - phase) * introProgress;
      final ringColor =
          (i == 0 ? const Color(0xFF00D4FF) : const Color(0xFF34D399))
              .withValues(alpha: (isDark ? 0.20 : 0.16) * fade);
      final ringPaint = Paint()
        ..color = ringColor
        ..style = PaintingStyle.stroke
        ..strokeWidth = 1.6;
      canvas.drawCircle(center, radius, ringPaint);
    }
  }

  @override
  bool shouldRepaint(covariant _SplashAmbientPainter oldDelegate) {
    return oldDelegate.progress != progress ||
        oldDelegate.introProgress != introProgress ||
        oldDelegate.isDark != isDark ||
        oldDelegate.canvasColor != canvasColor;
  }
}
