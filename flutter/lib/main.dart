import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/home_screen.dart';
import 'theme/clay_theme.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const MovieBoxClayApp());
}

class MovieBoxClayApp extends StatefulWidget {
  const MovieBoxClayApp({
    super.key,
    this.autoLoadOnInit = true,
    this.initialThemeMode = ThemeMode.light,
  });

  final bool autoLoadOnInit;
  final ThemeMode initialThemeMode;

  @override
  State<MovieBoxClayApp> createState() => _MovieBoxClayAppState();
}

class _MovieBoxClayAppState extends State<MovieBoxClayApp> {
  late ThemeMode _themeMode = widget.initialThemeMode;

  @override
  void initState() {
    super.initState();
    _applySystemUiOverlay(_themeMode);
  }

  void _applySystemUiOverlay(ThemeMode mode) {
    final isDark = mode == ThemeMode.dark;
    SystemChrome.setSystemUIOverlayStyle(
      SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        systemNavigationBarColor:
            isDark ? ClayColors.dark.canvas : ClayColors.light.canvas,
        systemNavigationBarIconBrightness:
            isDark ? Brightness.light : Brightness.dark,
      ),
    );
  }

  void _toggleTheme() {
    setState(() {
      _themeMode =
          _themeMode == ThemeMode.dark ? ThemeMode.light : ThemeMode.dark;
      _applySystemUiOverlay(_themeMode);
    });
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'MovieBox',
      debugShowCheckedModeBanner: false,
      theme: buildMovieBoxClayLightTheme(),
      darkTheme: buildMovieBoxClayDarkTheme(),
      themeMode: _themeMode,
      home: HomeScreen(
        autoLoadOnInit: widget.autoLoadOnInit,
        isDarkMode: _themeMode == ThemeMode.dark,
        onToggleTheme: _toggleTheme,
      ),
    );
  }
}
