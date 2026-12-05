import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/home_screen.dart';
import 'services/app_storage_service.dart';
import 'theme/clay_theme.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  AppStorageService.instance.ensureLoaded();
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
    final barColor = isDark ? ClayColors.dark.canvas : ClayColors.light.canvas;
    SystemChrome.setSystemUIOverlayStyle(
      SystemUiOverlayStyle(
        statusBarColor: barColor,
        statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        statusBarBrightness: isDark ? Brightness.dark : Brightness.light,
        systemNavigationBarColor: barColor,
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
