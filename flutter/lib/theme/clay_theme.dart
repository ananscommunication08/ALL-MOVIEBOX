import 'package:flutter/material.dart';

class ClayPalette {
  ClayPalette._();

  // Brand & Subject Accents (shared across light & dark clay)
  static const Color movieBoxRed = Color(0xFFE50914);
  static const Color movieBoxRedLight = Color(0xFFFF4D58);
  static const Color movieBoxRedDark = Color(0xFF9E040D);

  static const Color gold = Color(0xFFF59E0B);
  static const Color purple = Color(0xFF7C3AED);
  static const Color cyan = Color(0xFF06B6D4);
  static const Color emerald = Color(0xFF10B981);
  static const Color blue = Color(0xFF3B82F6);
  static const Color amber = Color(0xFFF59E0B);
  static const Color rose = Color(0xFFFF4757);

  // Claymorphism Player Coral Pink & Pastel Lavender Tokens
  static const Color coralPinkLight = Color(0xFFFFB4C6);
  static const Color coralPink = Color(0xFFFF88A7);
  static const Color coralPinkDark = Color(0xFFE86086);
  static const Color playerPlum = Color(0xFF2B2152);
  static const Color playerLavender = Color(0xFFEDE9FC);
  static const Color playerLavenderDeep = Color(0xFFDDD7F6);
  static const Color playerTileWhite = Color(0xFFF8F7FE);

  // Authentic Pastel Clay Pill Tokens (matching Claymorphism reference)
  static const Color pastelPink = Color(0xFFFF9FB6);
  static const Color pastelBlue = Color(0xFF96C8FF);
  static const Color pastelYellow = Color(0xFFFEDB7F);
  static const Color pastelMint = Color(0xFF90E8C0);
}

@immutable
class ClayColors extends ThemeExtension<ClayColors> {
  const ClayColors({
    required this.isDark,
    required this.canvas,
    required this.canvasDeep,
    required this.surface,
    required this.surfaceElevated,
    required this.surfaceBright,
    required this.highlightShadow,
    required this.deepShadow,
    required this.specularBorder,
    required this.insetBorder,
    required this.insetHighlight,
    required this.insetShadow,
    required this.textPrimary,
    required this.textSecondary,
    required this.textMuted,
    required this.badgeFill,
    required this.badgeText,
  });

  final bool isDark;
  final Color canvas;
  final Color canvasDeep;
  final Color surface;
  final Color surfaceElevated;
  final Color surfaceBright;
  final Color highlightShadow;
  final Color deepShadow;
  final Color specularBorder;
  final Color insetBorder;
  final Color insetHighlight;
  final Color insetShadow;
  final Color textPrimary;
  final Color textSecondary;
  final Color textMuted;
  final Color badgeFill;
  final Color badgeText;

  static const light = ClayColors(
    isDark: false,
    canvas: Color(0xFFEFEAFF),
    canvasDeep: Color(0xFFE2DAF8),
    surface: Color(0xFFF6F3FF),
    surfaceElevated: Color(0xFFFAF8FF),
    surfaceBright: Color(0xFFFFFFFF),
    highlightShadow: Color(0xF5FFFFFF),
    deepShadow: Color(0x479B8CC2),
    specularBorder: Color(0xD9FFFFFF),
    insetBorder: Color(0x2E9B8CC2),
    insetHighlight: Color(0xE0FFFFFF),
    insetShadow: Color(0x3D9B8CC2),
    textPrimary: Color(0xFF2B2152),
    textSecondary: Color(0xFF564B7A),
    textMuted: Color(0xFF887EAC),
    badgeFill: Color(0xF0FFFFFF),
    badgeText: Color(0xFF2B2152),
  );

  static const dark = ClayColors(
    isDark: true,
    canvas: Color(0xFF161724),
    canvasDeep: Color(0xFF10111B),
    surface: Color(0xFF212336),
    surfaceElevated: Color(0xFF292C44),
    surfaceBright: Color(0xFF323654),
    highlightShadow: Color(0x5E3E4266),
    deepShadow: Color(0xD9080910),
    specularBorder: Color(0x1FFFFFFF),
    insetBorder: Color(0x12FFFFFF),
    insetHighlight: Color(0x283E4266),
    insetShadow: Color(0x8C000000),
    textPrimary: Color(0xFFF7F8FC),
    textSecondary: Color(0xFFA7ABC2),
    textMuted: Color(0xFF6E738E),
    badgeFill: Color(0xD910111B),
    badgeText: Color(0xFFF7F8FC),
  );

  static ClayColors of(BuildContext context) {
    return Theme.of(context).extension<ClayColors>() ?? light;
  }

  @override
  ClayColors copyWith({
    bool? isDark,
    Color? canvas,
    Color? canvasDeep,
    Color? surface,
    Color? surfaceElevated,
    Color? surfaceBright,
    Color? highlightShadow,
    Color? deepShadow,
    Color? specularBorder,
    Color? insetBorder,
    Color? insetHighlight,
    Color? insetShadow,
    Color? textPrimary,
    Color? textSecondary,
    Color? textMuted,
    Color? badgeFill,
    Color? badgeText,
  }) {
    return ClayColors(
      isDark: isDark ?? this.isDark,
      canvas: canvas ?? this.canvas,
      canvasDeep: canvasDeep ?? this.canvasDeep,
      surface: surface ?? this.surface,
      surfaceElevated: surfaceElevated ?? this.surfaceElevated,
      surfaceBright: surfaceBright ?? this.surfaceBright,
      highlightShadow: highlightShadow ?? this.highlightShadow,
      deepShadow: deepShadow ?? this.deepShadow,
      specularBorder: specularBorder ?? this.specularBorder,
      insetBorder: insetBorder ?? this.insetBorder,
      insetHighlight: insetHighlight ?? this.insetHighlight,
      insetShadow: insetShadow ?? this.insetShadow,
      textPrimary: textPrimary ?? this.textPrimary,
      textSecondary: textSecondary ?? this.textSecondary,
      textMuted: textMuted ?? this.textMuted,
      badgeFill: badgeFill ?? this.badgeFill,
      badgeText: badgeText ?? this.badgeText,
    );
  }

  @override
  ClayColors lerp(ThemeExtension<ClayColors>? other, double t) {
    if (other is! ClayColors) return this;
    return ClayColors(
      isDark: t < 0.5 ? isDark : other.isDark,
      canvas: Color.lerp(canvas, other.canvas, t)!,
      canvasDeep: Color.lerp(canvasDeep, other.canvasDeep, t)!,
      surface: Color.lerp(surface, other.surface, t)!,
      surfaceElevated: Color.lerp(surfaceElevated, other.surfaceElevated, t)!,
      surfaceBright: Color.lerp(surfaceBright, other.surfaceBright, t)!,
      highlightShadow: Color.lerp(highlightShadow, other.highlightShadow, t)!,
      deepShadow: Color.lerp(deepShadow, other.deepShadow, t)!,
      specularBorder: Color.lerp(specularBorder, other.specularBorder, t)!,
      insetBorder: Color.lerp(insetBorder, other.insetBorder, t)!,
      insetHighlight: Color.lerp(insetHighlight, other.insetHighlight, t)!,
      insetShadow: Color.lerp(insetShadow, other.insetShadow, t)!,
      textPrimary: Color.lerp(textPrimary, other.textPrimary, t)!,
      textSecondary: Color.lerp(textSecondary, other.textSecondary, t)!,
      textMuted: Color.lerp(textMuted, other.textMuted, t)!,
      badgeFill: Color.lerp(badgeFill, other.badgeFill, t)!,
      badgeText: Color.lerp(badgeText, other.badgeText, t)!,
    );
  }
}

extension ClayContextX on BuildContext {
  ClayColors get clay => ClayColors.of(this);
}

class ClayDecorations {
  ClayDecorations._();

  /// Sculpted puffed Claymorphism decoration with top-left highlight,
  /// bottom-right soft ambient shadow, gradient fill, and soft bevel rim.
  static BoxDecoration puffy(
    ClayColors clay, {
    Color? color,
    double radius = 20,
    double depth = 1.0,
    Color? borderColor,
    double borderWidth = 1.2,
    Color? glowColor,
  }) {
    final base = color ?? clay.surface;
    final topLeftTint = Color.lerp(
      base,
      Colors.white,
      clay.isDark ? 0.10 : 0.52,
    )!;
    final bottomRightTint = Color.lerp(
      base,
      clay.isDark ? Colors.black : const Color(0xFF9C8DC4),
      clay.isDark ? 0.16 : 0.13,
    )!;

    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [topLeftTint, base, bottomRightTint],
      ),
      border: Border.all(
        color: borderColor ?? clay.specularBorder,
        width: borderWidth,
      ),
      boxShadow: [
        BoxShadow(
          color: clay.highlightShadow,
          offset: Offset(-4.5 * depth, -4.5 * depth),
          blurRadius: 11 * depth,
          spreadRadius: 0.5,
        ),
        BoxShadow(
          color: glowColor ?? clay.deepShadow,
          offset: Offset(6.5 * depth, 8 * depth),
          blurRadius: 17 * depth,
          spreadRadius: 0.5,
        ),
      ],
    );
  }

  /// Inflated 3D pastel clay pill (for metadata chips, ratings, genre tags & soft CTAs)
  static BoxDecoration pastelPill(
    ClayColors clay,
    Color pastelColor, {
    double radius = 999,
    double depth = 0.85,
  }) {
    final base = clay.isDark
        ? Color.lerp(pastelColor, const Color(0xFF211E38), 0.34)!
        : pastelColor;
    final topLeftTint = Color.lerp(
      base,
      Colors.white,
      clay.isDark ? 0.18 : 0.46,
    )!;
    final bottomRightTint = Color.lerp(
      base,
      clay.isDark ? Colors.black : const Color(0xFF6B5B95),
      clay.isDark ? 0.22 : 0.14,
    )!;

    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [topLeftTint, base, bottomRightTint],
      ),
      border: Border.all(
        color: Colors.white.withValues(alpha: clay.isDark ? 0.20 : 0.58),
        width: 1.0,
      ),
      boxShadow: [
        BoxShadow(
          color: clay.isDark
              ? Colors.white.withValues(alpha: 0.06)
              : Colors.white.withValues(alpha: 0.88),
          offset: Offset(-2.5 * depth, -2.5 * depth),
          blurRadius: 6 * depth,
        ),
        BoxShadow(
          color: pastelColor.withValues(alpha: clay.isDark ? 0.28 : 0.36),
          offset: Offset(3.5 * depth, 5 * depth),
          blurRadius: 11 * depth,
        ),
      ],
    );
  }

  /// Concave Claymorphism recessed well
  static BoxDecoration inset(
    ClayColors clay, {
    Color? color,
    double radius = 16,
  }) {
    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      color: color ?? clay.canvasDeep,
      border: Border.all(
        color: clay.insetBorder,
        width: 1,
      ),
      boxShadow: [
        BoxShadow(
          color: clay.insetShadow,
          offset: const Offset(2, 2),
          blurRadius: 6,
        ),
        BoxShadow(
          color: clay.insetHighlight,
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
        color: Colors.white.withValues(alpha: 0.32),
        width: 1.1,
      ),
      boxShadow: [
        BoxShadow(
          color: ClayPalette.movieBoxRedLight.withValues(alpha: 0.34),
          offset: Offset(-2 * depth, -2 * depth),
          blurRadius: 8 * depth,
        ),
        BoxShadow(
          color: ClayPalette.movieBoxRed.withValues(alpha: 0.42),
          offset: Offset(4 * depth, 5 * depth),
          blurRadius: 12 * depth,
        ),
      ],
    );
  }

  /// Coral-pink sculpted clay orb / squircle for player active controls & play button (no glow)
  static BoxDecoration coralOrb({
    double radius = 22,
    double depth = 1.0,
  }) {
    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [
          ClayPalette.coralPinkLight,
          ClayPalette.coralPink,
          ClayPalette.coralPinkDark,
        ],
      ),
      border: Border.all(
        color: Colors.white.withValues(alpha: 0.35),
        width: 1.0,
      ),
    );
  }

  /// Crisp white-lavender clay button used on video & music players (no glow)
  static BoxDecoration playerWhiteTile({
    double radius = 16,
    double depth = 0.85,
  }) {
    return BoxDecoration(
      borderRadius: BorderRadius.circular(radius),
      gradient: const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [
          Color(0xFFFFFFFF),
          ClayPalette.playerTileWhite,
          Color(0xFFE7E2F9),
        ],
      ),
      border: Border.all(
        color: Colors.white.withValues(alpha: 0.8),
        width: 1.0,
      ),
    );
  }
}

ThemeData buildMovieBoxClayLightTheme() {
  const c = ClayColors.light;
  return ThemeData(
    useMaterial3: true,
    brightness: Brightness.light,
    fontFamily: 'Nunito',
    scaffoldBackgroundColor: c.canvas,
    colorScheme: ColorScheme.light(
      primary: ClayPalette.movieBoxRed,
      secondary: ClayPalette.purple,
      tertiary: ClayPalette.cyan,
      surface: c.surface,
      onPrimary: Colors.white,
      onSurface: c.textPrimary,
    ),
    extensions: const [ClayColors.light],
    textTheme: TextTheme(
      headlineSmall: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w900,
        letterSpacing: -0.3,
        color: c.textPrimary,
      ),
      titleLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        letterSpacing: -0.2,
        color: c.textPrimary,
      ),
      titleMedium: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        letterSpacing: -0.1,
        color: c.textPrimary,
      ),
      bodyLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w600,
        color: c.textSecondary,
      ),
      bodyMedium: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w600,
        color: c.textSecondary,
      ),
      labelLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        color: c.textPrimary,
      ),
    ),
  );
}

ThemeData buildMovieBoxClayDarkTheme() {
  const c = ClayColors.dark;
  return ThemeData(
    useMaterial3: true,
    brightness: Brightness.dark,
    fontFamily: 'Nunito',
    scaffoldBackgroundColor: c.canvas,
    colorScheme: ColorScheme.dark(
      primary: ClayPalette.movieBoxRed,
      secondary: ClayPalette.purple,
      tertiary: ClayPalette.cyan,
      surface: c.surface,
      onPrimary: Colors.white,
      onSurface: c.textPrimary,
    ),
    extensions: const [ClayColors.dark],
    textTheme: TextTheme(
      headlineSmall: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w900,
        letterSpacing: -0.3,
        color: c.textPrimary,
      ),
      titleLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        letterSpacing: -0.2,
        color: c.textPrimary,
      ),
      titleMedium: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        letterSpacing: -0.1,
        color: c.textPrimary,
      ),
      bodyLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w600,
        color: c.textSecondary,
      ),
      bodyMedium: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w600,
        color: c.textSecondary,
      ),
      labelLarge: TextStyle(
        fontFamily: 'Nunito',
        fontWeight: FontWeight.w800,
        color: c.textPrimary,
      ),
    ),
  );
}
