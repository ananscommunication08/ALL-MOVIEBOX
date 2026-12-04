import 'package:flutter/material.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

void showClayHomepageNoticeSheet(
  BuildContext context, {
  required String title,
  required String message,
  required IconData icon,
  Color accentColor = ClayPalette.movieBoxRed,
}) {
  showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    useSafeArea: true,
    builder: (ctx) {
      final clay = ctx.clay;
      return Padding(
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 18),
        child: ClayContainer(
          radius: 28,
          depth: 1.15,
          color: clay.surfaceElevated,
          padding: const EdgeInsets.all(20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 54,
                height: 54,
                decoration: ClayDecorations.puffy(
                  clay,
                  color: Color.lerp(
                    clay.surface,
                    accentColor,
                    clay.isDark ? 0.28 : 0.16,
                  )!,
                  radius: 18,
                  depth: 0.8,
                ),
                child: Icon(icon, color: accentColor, size: 26),
              ),
              const SizedBox(height: 14),
              Text(
                title,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 17,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                message,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textSecondary,
                  fontSize: 13.5,
                  height: 1.4,
                ),
              ),
              const SizedBox(height: 18),
              SizedBox(
                width: double.infinity,
                child: ClayTapScale(
                  onTap: () => Navigator.of(ctx).pop(),
                  child: Container(
                    height: 46,
                    alignment: Alignment.center,
                    decoration: ClayDecorations.crimsonOrb(radius: 15),
                    child: const Text(
                      'Got It',
                      style: TextStyle(
                        color: Colors.white,
                        fontSize: 14,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      );
    },
  );
}
