import 'dart:async';
import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/downloads_screen.dart';
import 'screens/home_screen.dart';
import 'screens/music_player_screen.dart';
import 'screens/splash_screen.dart';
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
      ..maxConnectionsPerHost = 24
      ..connectionTimeout = const Duration(seconds: 12)
      ..idleTimeout = const Duration(seconds: 25);
  }
}

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  HttpOverrides.global = _MovieBoxHttpOverrides();
  PaintingBinding.instance.imageCache.maximumSize = 1000;
  PaintingBinding.instance.imageCache.maximumSizeBytes = 250 * 1024 * 1024;
  try {
    await AppStorageService.instance
        .ensureLoaded()
        .timeout(const Duration(seconds: 2));
  } catch (_) {}
  DownloadManager.instance.ensureLoaded();
  MusicPlaybackController.instance.syncFromNative();
  runApp(
    MovieBoxClayApp(
      initialThemeMode: AppStorageService.instance.themeMode,
    ),
  );
}

class MovieBoxClayApp extends StatefulWidget {
  const MovieBoxClayApp({
    super.key,
    this.autoLoadOnInit = true,
    this.initialThemeMode = ThemeMode.light,
    this.showSplash,
    this.splashDuration = const Duration(milliseconds: 3200),
  });

  final bool autoLoadOnInit;
  final ThemeMode initialThemeMode;
  final bool? showSplash;
  final Duration splashDuration;

  @override
  State<MovieBoxClayApp> createState() => _MovieBoxClayAppState();
}

class _MovieBoxClayAppState extends State<MovieBoxClayApp> {
  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey<NavigatorState>();
  late final ValueNotifier<ThemeMode> _themeModeNotifier =
      ValueNotifier<ThemeMode>(widget.initialThemeMode);
  late final ValueNotifier<bool> _showingSplashNotifier =
      ValueNotifier<bool>(widget.showSplash ?? widget.autoLoadOnInit);
  bool _userToggledTheme = false;

  @override
  void initState() {
    super.initState();
    _applySystemUiOverlay(_themeModeNotifier.value);
    if (widget.autoLoadOnInit) {
      unawaited(_syncSavedThemeIfNeeded());
      DeviceControlsBridge.instance.onNavigateIntent = _handleNavigationAction;
      unawaited(DownloadManager.instance.ensureLoaded());
      unawaited(MusicPlaybackController.instance.syncFromNative());
      unawaited(_checkPendingNotificationNavigation());
    }
  }

  Future<void> _syncSavedThemeIfNeeded() async {
    await AppStorageService.instance.ensureLoaded();
    if (!mounted || _userToggledTheme) return;
    final saved = AppStorageService.instance.themeMode;
    if (saved != _themeModeNotifier.value) {
      _themeModeNotifier.value = saved;
      _applySystemUiOverlay(saved);
    }
  }

  @override
  void dispose() {
    if (DeviceControlsBridge.instance.onNavigateIntent ==
        _handleNavigationAction) {
      DeviceControlsBridge.instance.onNavigateIntent = null;
    }
    _themeModeNotifier.dispose();
    _showingSplashNotifier.dispose();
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
    _userToggledTheme = true;
    final nextMode = _themeModeNotifier.value == ThemeMode.dark
        ? ThemeMode.light
        : ThemeMode.dark;
    _themeModeNotifier.value = nextMode;
    _applySystemUiOverlay(nextMode);
    unawaited(AppStorageService.instance.setThemeMode(nextMode));
  }

  void _dismissSplash() {
    if (mounted && _showingSplashNotifier.value) {
      _showingSplashNotifier.value = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<ThemeMode>(
      valueListenable: _themeModeNotifier,
      builder: (context, themeMode, _) {
        return MaterialApp(
          title: 'MovieBox',
          navigatorKey: _navigatorKey,
          debugShowCheckedModeBanner: false,
          theme: buildMovieBoxClayLightTheme(),
          darkTheme: buildMovieBoxClayDarkTheme(),
          themeMode: themeMode,
          builder: (context, child) {
            final ctrl = MusicPlaybackController.instance;
            return ListenableBuilder(
              listenable: Listenable.merge([
                ctrl,
                ctrl.suppressMiniPlayerCount,
                _showingSplashNotifier,
              ]),
              builder: (ctx, _) {
                final showMini = !_showingSplashNotifier.value &&
                    ctrl.isActive &&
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
                    if (!_showingSplashNotifier.value)
                      GlobalMusicMiniPlayer(navigatorKey: _navigatorKey),
                    Expanded(child: content),
                  ],
                );
              },
            );
          },
          home: _MovieBoxRootShell(
            autoLoadOnInit: widget.autoLoadOnInit,
            themeModeListenable: _themeModeNotifier,
            showSplashListenable: _showingSplashNotifier,
            splashDuration: widget.splashDuration,
            onToggleTheme: _toggleTheme,
            onSplashComplete: _dismissSplash,
          ),
        );
      },
    );
  }
}

class _MovieBoxRootShell extends StatelessWidget {
  const _MovieBoxRootShell({
    required this.autoLoadOnInit,
    required this.themeModeListenable,
    required this.showSplashListenable,
    required this.splashDuration,
    required this.onToggleTheme,
    required this.onSplashComplete,
  });

  final bool autoLoadOnInit;
  final ValueNotifier<ThemeMode> themeModeListenable;
  final ValueNotifier<bool> showSplashListenable;
  final Duration splashDuration;
  final VoidCallback onToggleTheme;
  final VoidCallback onSplashComplete;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([themeModeListenable, showSplashListenable]),
      builder: (context, _) {
        final showSplash = showSplashListenable.value;
        final isDarkMode = themeModeListenable.value == ThemeMode.dark;
        return Stack(
          fit: StackFit.expand,
          children: [
            HomeScreen(
              autoLoadOnInit: autoLoadOnInit,
              isDarkMode: isDarkMode,
              onToggleTheme: onToggleTheme,
            ),
            if (showSplash)
              ClayAnimatedSplashScreen(
                duration: splashDuration,
                onComplete: onSplashComplete,
              ),
          ],
        );
      },
    );
  }
}
