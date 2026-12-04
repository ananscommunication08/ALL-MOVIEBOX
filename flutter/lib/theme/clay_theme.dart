import 'package:flutter/material.dart';

class ClayPalette {
  ClayPalette._();

  // Base Matte Velvet Slate Canvas
  static const Color canvas = Color(0xFF161724);
  static const Color canvasDeep = Color(0xFF10111B);

  // Soft Inflated Clay Surfaces
  static const Color claySurface = Color(0xFF212336);
  static const Color claySurfaceElevated = Color(0xFF292C44);
  static const Color claySurfaceBright = Color(0xFF323654);

  // Clay Shadow & Specular Highlight Colors
  static const Color highlightShadow = Color(0x5E3E4266);
  static const Color deepShadow = Color(0xD9080910);
  static const Color specularBorder = Color(0x1FFFFFFF);

  // Brand & Subject Accents
  static const Color movieBoxRed = Color(0xFFE50914);
  static const Color movieBoxRedLight = Color(0xFFFF4D58);
  static const Color movieBoxRedDark = Color(0xFF8C030A);

  static const Color gold = Color(0xFFFFB800);
  static const Color purple = Color(0xFF7C3AED);
  static const Color cyan = Color(0xFF06B6D4);
  static const Color emerald = Color(0xFF10B981);
  static const Color blue = Color(0xFF3B82F6);
  static const Color amber = Color(0xFFF59E0B);
  static const Color rose = Color(0xFFFF4757);

  // Typography Colors
  static const Color textPrimary = Color(0xFFF7F8FC);
  static const Color textSecondary = Color(0xFFA7ABC2);
  static const Color textMuted = Color(0xFF6E738E);
}

class ClayDecorations {
  ClayDecorations._();

  /// Sculpted puffed Claymorphism decoration with top-left highlight,
  /// bottom-right deep ambient shadow, gradient fill, and soft bevel edge.
  static BoxDecoration puffy({
    Color color = ClayPalette.claySurface,
    double radius = 20,
    double depth = 1.0,
    Color? borderColor,
    double borderWidth = 1.1,
    Color? glowColor,
  }) {
    final topLeftTint = Color.lerp(color, Colors.white, 0.08)!;
    final bottomRightTint = Color.lerp(color, Colors.black, 0.14)!;

    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [topLeftTint, color, bottomRightTint],
      ),
      border: Border.all(
        color: borderColor ?? ClayPalette.specularBorder,
        width: borderWidth,
      ),
      boxShadow: [
        BoxShadow(
          color: ClayPalette.highlightShadow,
          offset: Offset(-4 * depth, -4 * depth),
          blurRadius: 10 * depth,
          spreadRadius: 0.5,
        ),
        BoxShadow(
          color: glowColor ?? ClayPalette.deepShadow,
          offset: Offset(6 * depth, 7 * depth),
          blurRadius: 15 * depth,
          spreadRadius: 0.5,
        ),
      ],
    );
  }

  /// Pressed / Concave Claymorphism recessed well
  static BoxDecoration inset({
    Color color = ClayPalette.canvasDeep,
    double radius = 16,
  }) {
    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      color: color,
      border: Border.all(
        color: Colors.white.withValues(alpha: 0.06),
        width: 1,
      ),
      boxShadow: [
        BoxShadow(
          color: Colors.black.withValues(alpha: 0.55),
          offset: const Offset(2, 2),
          blurRadius: 6,
        ),
        BoxShadow(
          color: ClayPalette.highlightShadow.withValues(alpha: 0.25),
          offset: const Offset(-2, -2),
          blurRadius: 6,
        ),
      ],
    );
  }

  /// Glossy crimson clay orb / accent pill
  static BoxDecoration crimsonOrb({
    double radius = 999,
    double depth = 1.0,
  }) {
    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [
          ClayPalette.movieBoxRedLight,
          ClayPalette.movieBoxRed,
          ClayPalette.movieBoxRedDark,
        ],
      ),
      border: Border.all(
        color: Colors.white.withValues(alpha: 0.28),
        width: 1.1,
      ),
      boxShadow: [
        BoxShadow(
          color: ClayPalette.movieBoxRedLight.withValues(alpha: 0.35),
          offset: Offset(-2 * depth, -2 * depth),
          blurRadius: 8 * depth,
        ),
        BoxShadow(
          color: ClayPalette.movieBoxRed.withValues(alpha: 0.48),
          offset: Offset(4 * depth, 5 * depth),
          blurRadius: 12 * depth,
        ),
      ],
    );
  }
}

ThemeData buildMovieBoxClayTheme() {
  return ThemeData(
    useMaterial3: true,
    brightness: Brightness.dark,
    scaffoldBackgroundColor: ClayPalette.canvas,
    colorScheme: const ColorScheme.dark(
      primary: ClayPalette.movieBoxRed,
      secondary: ClayPalette.purple,
      tertiary: ClayPalette.cyan,
      surface: ClayPalette.claySurface,
      onPrimary: Colors.white,
      onSurface: ClayPalette.textPrimary,
    ),
    textTheme: const TextTheme(
      headlineSmall: TextStyle(
        fontWeight: FontWeight.w800,
        letterSpacing: -0.4,
        color: ClayPalette.textPrimary,
      ),
      titleMedium: TextStyle(
        fontWeight: FontWeight.w700,
        letterSpacing: -0.2,
        color: ClayPalette.textPrimary,
      ),
      bodyMedium: TextStyle(
        color: ClayPalette.textSecondary,
      ),
    ),
  );
}
