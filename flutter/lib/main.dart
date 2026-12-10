import 'dart:async';
import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/downloads_screen.dart';
import 'screens/home_screen.dart';
import 'screens/music_player_screen.dart';
import 'services/app_storage_service.dart';
import 'services/device_controls_bridge.dart';
import 'services/download_manager.dart';
import 'services/music_playback_controller.dart';
import 'theme/clay_theme.dart';
import 'widgets/global_music_mini_player.dart';

class _MovieBoxHttpOverrides extends HttpOverrides {
  @override
  HttpClient createHttpClient(SecurityContext? context) {
    return super.createHttpClient(context)
      ..maxConnectionsPerHost = 32
      ..connectionTimeout = const Duration(seconds: 6)
      ..idleTimeout = const Duration(seconds: 25);
  }
}

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  HttpOverrides.global = _MovieBoxHttpOverrides();
  PaintingBinding.instance.imageCache.maximumSize = 1000;
  PaintingBinding.instance.imageCache.maximumSizeBytes = 250 * 1024 * 1024;
  AppStorageService.instance.ensureLoaded();
  DownloadManager.instance.ensureLoaded();
  MusicPlaybackController.instance.syncFromNative();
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
  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey<NavigatorState>();
  late ThemeMode _themeMode = widget.initialThemeMode;

  @override
  void initState() {
    super.initState();
    _applySystemUiOverlay(_themeMode);
    if (widget.autoLoadOnInit) {
      DeviceControlsBridge.instance.onNavigateIntent = _handleNavigationAction;
      unawaited(DownloadManager.instance.ensureLoaded());
      unawaited(MusicPlaybackController.instance.syncFromNative());
      unawaited(_checkPendingNotificationNavigation());
    }
  }

  @override
  void dispose() {
    if (DeviceControlsBridge.instance.onNavigateIntent ==
        _handleNavigationAction) {
      DeviceControlsBridge.instance.onNavigateIntent = null;
    }
    super.dispose();
  }

  Future<void> _checkPendingNotificationNavigation() async {
    final pending =
        await DeviceControlsBridge.instance.consumePendingNavigation();
    if (pending != null && mounted) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        _handleNavigationAction(pending);
      });
    }
  }

  void _handleNavigationAction(String action) {
    final nav = _navigatorKey.currentState;
    if (nav == null) return;
    if (action == 'openMusicPlayer') {
      if (MusicPlaybackController.instance.isActive) {
        nav.push(
          MaterialPageRoute<void>(
            builder: (_) => const MusicPlayerScreen(attachToController: true),
          ),
        );
      }
    } else if (action == 'openDownloads') {
      nav.push(
        MaterialPageRoute<void>(
          builder: (_) => const DownloadsScreen(),
        ),
      );
    }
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
      navigatorKey: _navigatorKey,
      debugShowCheckedModeBanner: false,
      theme: buildMovieBoxClayLightTheme(),
      darkTheme: buildMovieBoxClayDarkTheme(),
      themeMode: _themeMode,
      builder: (context, child) {
        final ctrl = MusicPlaybackController.instance;
        return ListenableBuilder(
          listenable: Listenable.merge([ctrl, ctrl.suppressMiniPlayerCount]),
          builder: (ctx, _) {
            final showMini = ctrl.isActive &&
                !ctrl.isMiniPlayerSuppressed &&
                ctrl.currentTrack != null;
            final content = showMini
                ? MediaQuery.removePadding(
                    context: ctx,
                    removeTop: true,
                    child: child ?? const SizedBox.shrink(),
                  )
                : (child ?? const SizedBox.shrink());
            return Column(
              children: [
                GlobalMusicMiniPlayer(navigatorKey: _navigatorKey),
                Expanded(child: content),
              ],
            );
          },
        );
      },
      home: HomeScreen(
        autoLoadOnInit: widget.autoLoadOnInit,
        isDarkMode: _themeMode == ThemeMode.dark,
        onToggleTheme: _toggleTheme,
      ),
    );
  }
}
