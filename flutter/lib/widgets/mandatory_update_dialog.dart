import 'dart:math' as math;
import 'package:flutter/material.dart';

class MandatoryUpdateDialog extends StatelessWidget {
  const MandatoryUpdateDialog({
    super.key,
    required this.onOpenUpdateLink,
  });

  final VoidCallback onOpenUpdateLink;

  // Signature palette matched to the rocket upgrade illustration
  static const Color _nightSkyColor = Color(0xFF1A1B4B);
  static const Color _inkOutlineColor = Color(0xFF0C0E2B);
  static const Color _rocketTealColor = Color(0xFF68C5BC);
  static const Color _rocketCreamColor = Color(0xFFFDF6C8);
  static const Color _portholeAmberColor = Color(0xFFE79A36);
  static const Color _starCreamColor = Color(0xFFFAF2BD);
  static const Color _cloudShadowColor = Color(0xFF3E3A3C);
  static const Color _titleColor = Color(0xFF3E3E42);
  static const Color _bodyColor = Color(0xFF8C8C93);
  static const Color _dividerColor = Color(0xFFE8E8EC);
  static const Color _upgradeButtonGreen = Color(0xFF28B98B);

  static const double _cardCornerRadius = 10.0;
  static const double _rocketTopOverflow = 56.0;
  static const double _rocketEndOverflow = 28.0;
  static const double _skyHeaderHeight = 200.0;

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return PopScope(
      canPop: false,
      child: Material(
        color: Colors.black.withValues(alpha: isDark ? 0.78 : 0.58),
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: () {},
          child: Center(
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 24),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 336),
                  child: Stack(
                    clipBehavior: Clip.none,
                    children: [
                      // White rounded card body shifted to leave overflow room for the rocket
                      Padding(
                        padding: const EdgeInsets.only(
                          top: _rocketTopOverflow,
                          right: _rocketEndOverflow,
                        ),
                        child: Material(
                          key: const Key('mandatory_update_card'),
                          color: Colors.white,
                          elevation: 18,
                          shadowColor: Colors.black.withValues(alpha: 0.35),
                          borderRadius:
                              BorderRadius.circular(_cardCornerRadius),
                          clipBehavior: Clip.antiAlias,
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const SizedBox(height: _skyHeaderHeight),
                              Padding(
                                padding: const EdgeInsets.fromLTRB(
                                  26,
                                  6,
                                  26,
                                  26,
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    const Text(
                                      'Dear User',
                                      style: TextStyle(
                                        fontFamily: 'Nunito',
                                        fontSize: 24,
                                        fontWeight: FontWeight.w800,
                                        color: _titleColor,
                                        letterSpacing: -0.2,
                                      ),
                                    ),
                                    const SizedBox(height: 10),
                                    const Text(
                                      'For more features and a better user experience, please upgrade this app.',
                                      style: TextStyle(
                                        fontFamily: 'Nunito',
                                        fontSize: 15,
                                        fontWeight: FontWeight.w500,
                                        color: _bodyColor,
                                        height: 1.46,
                                      ),
                                    ),
                                    const SizedBox(height: 22),
                                    const Divider(
                                      height: 1,
                                      thickness: 1,
                                      color: _dividerColor,
                                    ),
                                    const SizedBox(height: 22),
                                    Center(
                                      child: Semantics(
                                        button: true,
                                        label: 'Upgrade app',
                                        child: Material(
                                          color: _upgradeButtonGreen,
                                          borderRadius:
                                              BorderRadius.circular(999),
                                          child: InkWell(
                                            key: const Key('update_now_button'),
                                            borderRadius:
                                                BorderRadius.circular(999),
                                            splashColor: Colors.white
                                                .withValues(alpha: 0.25),
                                            highlightColor: Colors.white
                                                .withValues(alpha: 0.12),
                                            onTap: onOpenUpdateLink,
                                            child: Container(
                                              constraints: const BoxConstraints(
                                                minWidth: 172,
                                                minHeight: 48,
                                              ),
                                              padding:
                                                  const EdgeInsets.symmetric(
                                                horizontal: 34,
                                              ),
                                              alignment: Alignment.center,
                                              child: const Text(
                                                'UPGRADE',
                                                style: TextStyle(
                                                  fontFamily: 'Nunito',
                                                  fontSize: 16,
                                                  fontWeight: FontWeight.w800,
                                                  color: Colors.white,
                                                  letterSpacing: 0.6,
                                                ),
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
                      // Unclipped rocket + sky + billowing clouds drawn in a shared coordinate space
                      Positioned(
                        top: 0,
                        left: 0,
                        right: 0,
                        height: _rocketTopOverflow + _skyHeaderHeight + 14,
                        child: IgnorePointer(
                          child: Semantics(
                            image: true,
                            label: 'Rocket illustration representing app upgrade',
                            child: CustomPaint(
                              painter: _RocketUpgradePainter(),
                            ),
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
  }
}

class _RocketUpgradePainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    const topPx = MandatoryUpdateDialog._rocketTopOverflow;
    const endPx = MandatoryUpdateDialog._rocketEndOverflow;
    final cardW = size.width - endPx;
    if (cardW <= 0) return;

    const cornerPx = MandatoryUpdateDialog._cardCornerRadius;
    const skyBottomPx = topPx + MandatoryUpdateDialog._skyHeaderHeight;
    final u = cardW / 280.0;

    // 1) Night sky + stars + shooting star + clouds clipped to the top of the card
    final headerClip = Path()
      ..addRRect(
        RRect.fromRectAndCorners(
          Rect.fromLTRB(0, topPx, cardW, skyBottomPx + cornerPx),
          topLeft: const Radius.circular(cornerPx),
          topRight: const Radius.circular(cornerPx),
        ),
      );

    canvas.save();
    canvas.clipPath(headerClip);

    canvas.drawRect(
      Rect.fromLTWH(0, topPx, cardW, skyBottomPx - topPx + 6),
      Paint()..color = MandatoryUpdateDialog._nightSkyColor,
    );

    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.16, topPx + cardW * 0.09),
      cardW * 0.017,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.22, topPx + cardW * 0.19),
      cardW * 0.022,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.13, topPx + cardW * 0.26),
      cardW * 0.014,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.31, topPx + cardW * 0.39),
      cardW * 0.013,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.50, topPx + cardW * 0.20),
      cardW * 0.014,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.56, topPx + cardW * 0.41),
      cardW * 0.018,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.67, topPx + cardW * 0.06),
      cardW * 0.016,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.94, topPx + cardW * 0.47),
      cardW * 0.016,
    );
    _drawFourPointStar(
      canvas,
      Offset(cardW * 0.91, topPx + cardW * 0.57),
      cardW * 0.027,
    );

    _drawShootingStar(
      canvas,
      Offset(cardW * 0.39, topPx + cardW * 0.14),
      Offset(cardW * 0.45, topPx + cardW * 0.08),
      u,
    );

    _drawExhaustBlast(
      canvas,
      Offset(cardW * 0.76, topPx + cardW * 0.30),
      Offset(cardW * 0.65, topPx + cardW * 0.56),
      u,
    );

    const cBottom = skyBottomPx + 8;
    final clouds = <(double, double, double)>[
      (cardW * 0.07, topPx + cardW * 0.45, cardW * 0.13),
      (cardW * 0.18, topPx + cardW * 0.49, cardW * 0.12),
      (cardW * 0.29, topPx + cardW * 0.53, cardW * 0.12),
      (cardW * 0.40, topPx + cardW * 0.51, cardW * 0.11),
      (cardW * 0.50, topPx + cardW * 0.55, cardW * 0.11),
      (cardW * 0.60, topPx + cardW * 0.59, cardW * 0.11),
      (cardW * 0.71, topPx + cardW * 0.61, cardW * 0.11),
      (cardW * 0.81, topPx + cardW * 0.64, cardW * 0.09),
      (cardW * 0.99, topPx + cardW * 0.68, cardW * 0.12),
    ];

    final cloudFillPath = Path()
      ..moveTo(-10, cBottom)
      ..lineTo(-10, topPx + cardW * 0.41)
      ..lineTo(cardW * 0.12, topPx + cardW * 0.43)
      ..lineTo(cardW * 0.34, topPx + cardW * 0.48)
      ..lineTo(cardW * 0.64, topPx + cardW * 0.55)
      ..lineTo(cardW * 0.88, topPx + cardW * 0.65)
      ..lineTo(cardW + 10, topPx + cardW * 0.62)
      ..lineTo(cardW + 10, cBottom)
      ..close();

    final whitePaint = Paint()..color = Colors.white;
    canvas.drawPath(cloudFillPath, whitePaint);
    for (final (cx, cy, r) in clouds) {
      canvas.drawCircle(Offset(cx, cy), r, whitePaint);
    }

    _drawCloudArc(
      canvas,
      Offset(cardW * 0.34, topPx + cardW * 0.51),
      Offset(cardW * 0.42, topPx + cardW * 0.49),
      Offset(cardW * 0.47, topPx + cardW * 0.54),
      3.2 * u,
    );
    _drawCloudArc(
      canvas,
      Offset(cardW * 0.49, topPx + cardW * 0.55),
      Offset(cardW * 0.56, topPx + cardW * 0.54),
      Offset(cardW * 0.61, topPx + cardW * 0.59),
      3.0 * u,
    );
    _drawCloudArc(
      canvas,
      Offset(cardW * 0.58, topPx + cardW * 0.62),
      Offset(cardW * 0.64, topPx + cardW * 0.61),
      Offset(cardW * 0.68, topPx + cardW * 0.66),
      2.6 * u,
    );
    _drawCloudArc(
      canvas,
      Offset(cardW * 0.68, topPx + cardW * 0.63),
      Offset(cardW * 0.76, topPx + cardW * 0.63),
      Offset(cardW * 0.80, topPx + cardW * 0.67),
      3.1 * u,
    );
    _drawCloudArc(
      canvas,
      Offset(cardW * 0.45, topPx + cardW * 0.46),
      Offset(cardW * 0.48, topPx + cardW * 0.40),
      Offset(cardW * 0.53, topPx + cardW * 0.43),
      2.4 * u,
    );

    canvas.restore();

    // 2) Unclipped overflowing rocket angled up-right past the card corner
    canvas.save();
    canvas.translate(cardW * 0.88, topPx + cardW * 0.13);
    canvas.rotate(33 * math.pi / 180);
    canvas.scale(u, u);
    _drawStylizedRocket(canvas);
    canvas.restore();
  }

  void _drawFourPointStar(Canvas canvas, Offset center, double radius) {
    final inner = radius * 0.28;
    final path = Path()
      ..moveTo(center.dx, center.dy - radius)
      ..quadraticBezierTo(
        center.dx + inner * 0.35,
        center.dy - inner * 0.35,
        center.dx + radius,
        center.dy,
      )
      ..quadraticBezierTo(
        center.dx + inner * 0.35,
        center.dy + inner * 0.35,
        center.dx,
        center.dy + radius,
      )
      ..quadraticBezierTo(
        center.dx - inner * 0.35,
        center.dy + inner * 0.35,
        center.dx - radius,
        center.dy,
      )
      ..quadraticBezierTo(
        center.dx - inner * 0.35,
        center.dy - inner * 0.35,
        center.dx,
        center.dy - radius,
      )
      ..close();
    canvas.drawPath(path, Paint()..color = MandatoryUpdateDialog._starCreamColor);
  }

  void _drawShootingStar(
    Canvas canvas,
    Offset head,
    Offset tail,
    double unit,
  ) {
    final linePaint = Paint()
      ..shader = LinearGradient(
        colors: [
          Colors.white,
          MandatoryUpdateDialog._starCreamColor.withValues(alpha: 0.7),
          Colors.transparent,
        ],
      ).createShader(Rect.fromPoints(head, tail))
      ..strokeWidth = 3.0 * unit
      ..strokeCap = StrokeCap.round;
    canvas.drawLine(head, tail, linePaint);
    canvas.drawCircle(
      head,
      6.2 * unit,
      Paint()
        ..color =
            MandatoryUpdateDialog._starCreamColor.withValues(alpha: 0.32),
    );
    canvas.drawCircle(head, 2.5 * unit, Paint()..color = Colors.white);
  }

  void _drawCloudArc(
    Canvas canvas,
    Offset start,
    Offset ctrl,
    Offset end,
    double strokePx,
  ) {
    final path = Path()
      ..moveTo(start.dx, start.dy)
      ..quadraticBezierTo(ctrl.dx, ctrl.dy, end.dx, end.dy);
    canvas.drawPath(
      path,
      Paint()
        ..color = MandatoryUpdateDialog._cloudShadowColor
        ..style = PaintingStyle.stroke
        ..strokeWidth = strokePx
        ..strokeCap = StrokeCap.round
        ..strokeJoin = StrokeJoin.round,
    );
  }

  void _drawExhaustBlast(
    Canvas canvas,
    Offset nozzleCenter,
    Offset cloudBase,
    double scale,
  ) {
    final blast = Path()
      ..moveTo(nozzleCenter.dx - 10 * scale, nozzleCenter.dy - 4 * scale)
      ..lineTo(cloudBase.dx - 18 * scale, cloudBase.dy + 8 * scale)
      ..lineTo(cloudBase.dx - 5 * scale, cloudBase.dy + 4 * scale)
      ..lineTo(nozzleCenter.dx - 1 * scale, nozzleCenter.dy + 12 * scale)
      ..lineTo(cloudBase.dx + 8 * scale, cloudBase.dy + 6 * scale)
      ..lineTo(cloudBase.dx + 22 * scale, cloudBase.dy + 14 * scale)
      ..lineTo(nozzleCenter.dx + 11 * scale, nozzleCenter.dy + 6 * scale)
      ..close();
    canvas.drawPath(blast, Paint()..color = Colors.white);
  }

  void _drawStylizedRocket(Canvas canvas) {
    final tealPaint = Paint()..color = MandatoryUpdateDialog._rocketTealColor;
    final creamPaint = Paint()..color = MandatoryUpdateDialog._rocketCreamColor;
    final inkFill = Paint()..color = MandatoryUpdateDialog._inkOutlineColor;
    final outlinePaint = Paint()
      ..color = MandatoryUpdateDialog._inkOutlineColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = 6.2
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;

    // Left swept fin
    final leftFin = Path()
      ..moveTo(-24, 18)
      ..quadraticBezierTo(-58, 34, -66, 80)
      ..quadraticBezierTo(-42, 64, -20, 58)
      ..close();
    canvas.drawPath(leftFin, tealPaint);
    final leftFinHighlight = Path()
      ..moveTo(-26, 24)
      ..quadraticBezierTo(-52, 38, -59, 70)
      ..quadraticBezierTo(-48, 55, -34, 44)
      ..quadraticBezierTo(-28, 38, -23, 34)
      ..close();
    canvas.drawPath(leftFinHighlight, creamPaint);
    canvas.drawPath(leftFin, outlinePaint);
    canvas.drawCircle(const Offset(-36, 52), 2.6, inkFill);

    // Right swept fin
    final rightFin = Path()
      ..moveTo(24, 18)
      ..quadraticBezierTo(58, 34, 66, 80)
      ..quadraticBezierTo(42, 64, 20, 58)
      ..close();
    canvas.drawPath(rightFin, tealPaint);
    final rightFinHighlight = Path()
      ..moveTo(26, 24)
      ..quadraticBezierTo(52, 38, 59, 70)
      ..quadraticBezierTo(48, 55, 34, 44)
      ..quadraticBezierTo(28, 38, 23, 34)
      ..close();
    canvas.drawPath(rightFinHighlight, creamPaint);
    canvas.drawPath(rightFin, outlinePaint);
    canvas.drawCircle(const Offset(36, 52), 2.6, inkFill);

    // Fuselage body
    final body = Path()
      ..moveTo(0, -92)
      ..cubicTo(32, -58, 42, 2, 26, 58)
      ..lineTo(-26, 58)
      ..cubicTo(-42, 2, -32, -58, 0, -92)
      ..close();
    canvas.drawPath(body, tealPaint);

    // Cream highlight along right side of fuselage
    final bodyHighlight = Path()
      ..moveTo(2, -84)
      ..cubicTo(28, -50, 36, 4, 22, 54)
      ..lineTo(8, 54)
      ..cubicTo(20, 6, 16, -44, 2, -84)
      ..close();
    canvas.drawPath(bodyHighlight, creamPaint);
    canvas.drawPath(body, outlinePaint);

    // Bottom engine bell
    final nozzle = Path()
      ..moveTo(-18, 58)
      ..lineTo(18, 58)
      ..lineTo(14, 66)
      ..lineTo(-14, 66)
      ..close();
    canvas.drawPath(nozzle, creamPaint);
    canvas.drawPath(
      nozzle,
      Paint()
        ..color = MandatoryUpdateDialog._inkOutlineColor
        ..style = PaintingStyle.stroke
        ..strokeWidth = 4.5
        ..strokeJoin = StrokeJoin.round,
    );

    // Center dorsal tail fin
    final centerFin = Path()
      ..moveTo(0, 16)
      ..quadraticBezierTo(10, 38, 7, 66)
      ..lineTo(-7, 66)
      ..quadraticBezierTo(-10, 38, 0, 16)
      ..close();
    canvas.drawPath(centerFin, inkFill);

    // Porthole windows
    _drawPorthole(canvas, const Offset(0, -18), 14.5);
    _drawPorthole(canvas, const Offset(0, 5), 7.5);

    // Decorative rivets
    canvas.drawCircle(const Offset(-6, -66), 2.0, inkFill);
    canvas.drawCircle(const Offset(-24, 26), 2.0, inkFill);
    canvas.drawCircle(const Offset(22, -10), 2.0, inkFill);
    canvas.drawCircle(const Offset(22, 18), 2.0, inkFill);
  }

  void _drawPorthole(Canvas canvas, Offset center, double radius) {
    canvas.drawCircle(
      center,
      radius,
      Paint()..color = MandatoryUpdateDialog._portholeAmberColor,
    );
    final circleClip = Path()
      ..addOval(Rect.fromCircle(center: center, radius: radius));
    canvas.save();
    canvas.clipPath(circleClip);
    canvas.translate(center.dx, center.dy);
    canvas.rotate(26 * math.pi / 180);
    canvas.drawRect(
      Rect.fromLTWH(-radius * 0.16, -radius * 1.2, radius * 0.34, radius * 2.4),
      Paint()..color = MandatoryUpdateDialog._inkOutlineColor,
    );
    canvas.drawRect(
      Rect.fromLTWH(radius * 0.32, -radius * 1.2, radius * 0.22, radius * 2.4),
      Paint()
        ..color =
            MandatoryUpdateDialog._rocketCreamColor.withValues(alpha: 0.72),
    );
    canvas.restore();
    canvas.drawCircle(
      center,
      radius,
      Paint()
        ..color = MandatoryUpdateDialog._inkOutlineColor
        ..style = PaintingStyle.stroke
        ..strokeWidth = 4.2,
    );
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}
