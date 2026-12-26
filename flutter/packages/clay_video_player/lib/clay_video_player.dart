import 'dart:async';
import 'dart:io';
import 'package:flutter/foundation.dart'
    show Factory, kIsWeb, visibleForTesting;
import 'package:flutter/gestures.dart' show OneSequenceGestureRecognizer;
import 'package:flutter/rendering.dart' show PlatformViewHitTestBehavior;
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

class ClayPlaybackException implements Exception {
  const ClayPlaybackException({
    required this.message,
    this.errorCodeName = '',
    this.isDecoderError = false,
  });

  final String message;
  final String errorCodeName;
  final bool isDecoderError;

  @override
  String toString() =>
      'ClayPlaybackException($errorCodeName, decoder=$isDecoderError): $message';
}

class ClayVideoValue {
  const ClayVideoValue({
    this.duration = Duration.zero,
    this.position = Duration.zero,
    this.size = Size.zero,
    this.isInitialized = false,
    this.isPlaying = false,
    this.isBuffering = false,
    this.hasEnded = false,
    this.hasVideoTrack = true,
    this.hasSelectedVideoTrack = true,
    this.playbackSpeed = 1.0,
    this.volume = 1.0,
    this.keepScreenOn = false,
    this.errorDescription,
    this.isDecoderError = false,
    this.availableVideoHeights = const [],
    this.hardwareLagReason,
  });

  final Duration duration;
  final Duration position;
  final Size size;
  final bool isInitialized;
  final bool isPlaying;
  final bool isBuffering;
  final bool hasEnded;
  final bool hasVideoTrack;
  final bool hasSelectedVideoTrack;
  final double playbackSpeed;
  final double volume;
  final bool keepScreenOn;
  final String? errorDescription;
  final bool isDecoderError;
  final List<int> availableVideoHeights;
  final String? hardwareLagReason;

  bool get hasError =>
      errorDescription != null && errorDescription!.isNotEmpty;

  double get aspectRatio {
    if (!isInitialized || size.height <= 0 || size.width <= 0) {
      return 16 / 9;
    }
    return size.width / size.height;
  }

  ClayVideoValue copyWith({
    Duration? duration,
    Duration? position,
    Size? size,
    bool? isInitialized,
    bool? isPlaying,
    bool? isBuffering,
    bool? hasEnded,
    bool? hasVideoTrack,
    bool? hasSelectedVideoTrack,
    double? playbackSpeed,
    double? volume,
    bool? keepScreenOn,
    String? errorDescription,
    bool clearError = false,
    bool? isDecoderError,
    List<int>? availableVideoHeights,
    String? hardwareLagReason,
  }) {
    return ClayVideoValue(
      duration: duration ?? this.duration,
      position: position ?? this.position,
      size: size ?? this.size,
      isInitialized: isInitialized ?? this.isInitialized,
      isPlaying: isPlaying ?? this.isPlaying,
      isBuffering: isBuffering ?? this.isBuffering,
      hasEnded: hasEnded ?? this.hasEnded,
      hasVideoTrack: hasVideoTrack ?? this.hasVideoTrack,
      hasSelectedVideoTrack:
          hasSelectedVideoTrack ?? this.hasSelectedVideoTrack,
      playbackSpeed: playbackSpeed ?? this.playbackSpeed,
      volume: volume ?? this.volume,
      keepScreenOn: keepScreenOn ?? this.keepScreenOn,
      errorDescription:
          clearError ? null : (errorDescription ?? this.errorDescription),
      isDecoderError:
          clearError ? false : (isDecoderError ?? this.isDecoderError),
      availableVideoHeights:
          availableVideoHeights ?? this.availableVideoHeights,
      hardwareLagReason:
          clearError ? null : (hardwareLagReason ?? this.hardwareLagReason),
    );
  }
}

class ClayVideoController extends ValueNotifier<ClayVideoValue> {
  ClayVideoController.networkUrl(
    Uri url, {
    this.httpHeaders = const {},
    this.formatHint = '',
    this.usePlatformView = false,
    this.preferSoftwareDecoder = false,
    this.preferredMaxHeight = 0,
  })  : dataSource = url.toString(),
        super(const ClayVideoValue());

  ClayVideoController.file(
    File file, {
    this.usePlatformView = false,
    this.preferSoftwareDecoder = false,
    this.preferredMaxHeight = 0,
  })  : dataSource = file.uri.toString(),
        httpHeaders = const {},
        formatHint = '',
        super(const ClayVideoValue());

  static const String methodChannelName =
      'com.aistudio.moviebox.clayplayer/methods';
  static const String surfaceViewType =
      'com.aistudio.moviebox.clayplayer/surface_view';
  static const MethodChannel _channel = MethodChannel(methodChannelName);

  final String dataSource;
  final Map<String, String> httpHeaders;
  final String formatHint;
  final bool usePlatformView;
  final bool preferSoftwareDecoder;
  final int preferredMaxHeight;

  @visibleForTesting
  static bool debugForceChannelOnUnsupportedPlatform = false;

  int _playerId = -1;
  int _textureId = -1;
  bool _isDisposed = false;
  Completer<void>? _initCompleter;
  StreamSubscription<dynamic>? _eventSub;

  int get playerId => _playerId;
  int get textureId => _textureId;

  Future<void> initialize() async {
    if (_isDisposed) return;
    if (!debugForceChannelOnUnsupportedPlatform &&
        (kIsWeb || !Platform.isAndroid)) {
      throw MissingPluginException(
        'clay_video_player is only supported on Android.',
      );
    }

    final created = await _channel.invokeMapMethod<String, dynamic>(
      'create',
      <String, dynamic>{
        'url': dataSource,
        'formatHint': formatHint,
        'headers': httpHeaders,
        'usePlatformView': usePlatformView,
        'preferSoftwareDecoder': preferSoftwareDecoder,
        'preferredMaxHeight': preferredMaxHeight,
      },
    );

    if (_isDisposed) {
      final staleId = (created?['playerId'] as num?)?.toInt();
      if (staleId != null) {
        unawaited(_channel.invokeMethod<void>('dispose', {'playerId': staleId}));
      }
      return;
    }

    final pid = (created?['playerId'] as num?)?.toInt() ?? -1;
    final tid = (created?['textureId'] as num?)?.toInt() ?? -1;
    if (pid < 0) {
      throw const ClayPlaybackException(
        message: 'Native video player could not be created.',
      );
    }

    _playerId = pid;
    _textureId = tid;

    final initCompleter = Completer<void>();
    _initCompleter = initCompleter;
    final eventChannel = EventChannel(
      'com.aistudio.moviebox.clayplayer/events_$_playerId',
    );
    _eventSub = eventChannel.receiveBroadcastStream().listen(
      (dynamic rawEvent) {
        if (_isDisposed || rawEvent is! Map) return;
        final evt = Map<String, dynamic>.from(rawEvent);
        final type = (evt['event'] ?? '').toString();
        if (type == 'initialized') {
          final w = (evt['width'] as num?)?.toDouble() ?? 0.0;
          final h = (evt['height'] as num?)?.toDouble() ?? 0.0;
          final durMs = (evt['durationMs'] as num?)?.toInt() ?? 0;
          final hasVideoTrack = evt['hasVideoTrack'] as bool? ?? true;
          final hasSelectedVideoTrack =
              evt['hasSelectedVideoTrack'] as bool? ?? true;
          final rawTracks = evt['videoTracks'];
          final parsedHeights = <int>[];
          if (rawTracks is List) {
            for (final item in rawTracks) {
              final h = (item as num?)?.toInt() ?? 0;
              if (h >= 144 && h <= 4320 && !parsedHeights.contains(h)) {
                parsedHeights.add(h);
              }
            }
            parsedHeights.sort((a, b) => b.compareTo(a));
          }
          value = value.copyWith(
            isInitialized: true,
            size: Size(w, h),
            duration: Duration(milliseconds: durMs < 0 ? 0 : durMs),
            hasVideoTrack: hasVideoTrack,
            hasSelectedVideoTrack: hasSelectedVideoTrack,
            availableVideoHeights: parsedHeights,
            clearError: true,
          );
          if (!initCompleter.isCompleted) {
            initCompleter.complete();
          }
        } else if (type == 'videoSize') {
          final w = (evt['width'] as num?)?.toDouble() ?? 0.0;
          final h = (evt['height'] as num?)?.toDouble() ?? 0.0;
          if (w > 0 && h > 0) {
            value = value.copyWith(size: Size(w, h));
          }
        } else if (type == 'videoTracks') {
          final rawTracks = evt['heights'];
          if (rawTracks is List) {
            final parsedHeights = <int>[];
            for (final item in rawTracks) {
              final h = (item as num?)?.toInt() ?? 0;
              if (h >= 144 && h <= 4320 && !parsedHeights.contains(h)) {
                parsedHeights.add(h);
              }
            }
            parsedHeights.sort((a, b) => b.compareTo(a));
            if (parsedHeights.isNotEmpty) {
              value = value.copyWith(availableVideoHeights: parsedHeights);
            }
          }
        } else if (type == 'hardwareLag') {
          final reason = (evt['reason'] ?? 'hardware_lag').toString();
          value = value.copyWith(hardwareLagReason: reason);
        } else if (type == 'state') {
          final posMs = (evt['positionMs'] as num?)?.toInt() ?? 0;
          final durMs = (evt['durationMs'] as num?)?.toInt() ?? 0;
          final playing = evt['isPlaying'] as bool? ?? value.isPlaying;
          final buffering = evt['isBuffering'] as bool? ?? value.isBuffering;
          final ended = evt['hasEnded'] as bool? ?? value.hasEnded;
          final keepScreenOn =
              evt['keepScreenOn'] as bool? ?? (!ended && (playing || buffering));
          final dur = durMs > 0
              ? Duration(milliseconds: durMs)
              : value.duration;
          value = value.copyWith(
            position: Duration(milliseconds: posMs < 0 ? 0 : posMs),
            duration: dur,
            isPlaying: playing,
            isBuffering: buffering,
            hasEnded: ended,
            keepScreenOn: keepScreenOn,
          );
        } else if (type == 'error') {
          final msg = (evt['message'] ?? 'Playback failed').toString();
          final codeName = (evt['errorCodeName'] ?? '').toString();
          final isDecoder = evt['isDecoderError'] as bool? ?? false;
          value = value.copyWith(
            isBuffering: false,
            isPlaying: false,
            keepScreenOn: false,
            errorDescription: msg,
            isDecoderError: isDecoder,
          );
          if (!initCompleter.isCompleted) {
            initCompleter.completeError(
              ClayPlaybackException(
                message: msg,
                errorCodeName: codeName,
                isDecoderError: isDecoder,
              ),
            );
          }
        }
      },
      onError: (Object err) {
        if (_isDisposed) return;
        value = value.copyWith(
          isBuffering: false,
          isPlaying: false,
          keepScreenOn: false,
          errorDescription: err.toString(),
        );
        if (!initCompleter.isCompleted) {
          initCompleter.completeError(err);
        }
      },
    );

    if (_isDisposed) return;
    await _channel.invokeMethod<void>('prepare', {'playerId': _playerId});
    if (_isDisposed) return;
    try {
      await initCompleter.future;
    } finally {
      if (identical(_initCompleter, initCompleter)) {
        _initCompleter = null;
      }
    }
  }

  Future<void> play() async {
    if (_isDisposed || _playerId < 0) return;
    value = value.copyWith(isPlaying: true, keepScreenOn: true);
    try {
      await _channel.invokeMethod<void>('play', {'playerId': _playerId});
    } catch (_) {}
  }

  Future<void> pause() async {
    if (_isDisposed || _playerId < 0) return;
    value = value.copyWith(isPlaying: false, keepScreenOn: false);
    try {
      await _channel.invokeMethod<void>('pause', {'playerId': _playerId});
    } catch (_) {}
  }

  Future<void> seekTo(Duration position) async {
    if (_isDisposed || _playerId < 0) return;
    final clamped = position < Duration.zero ? Duration.zero : position;
    value = value.copyWith(position: clamped);
    try {
      await _channel.invokeMethod<void>(
        'seekTo',
        {
          'playerId': _playerId,
          'positionMs': clamped.inMilliseconds,
        },
      );
    } catch (_) {}
  }

  Future<void> setVolume(double volume) async {
    if (_isDisposed || _playerId < 0) return;
    final clamped = volume.clamp(0.0, 1.0);
    value = value.copyWith(volume: clamped);
    try {
      await _channel.invokeMethod<void>(
        'setVolume',
        {'playerId': _playerId, 'volume': clamped},
      );
    } catch (_) {}
  }

  Future<void> setPlaybackSpeed(double speed) async {
    if (_isDisposed || _playerId < 0) return;
    final clamped = speed.clamp(0.25, 4.0);
    value = value.copyWith(playbackSpeed: clamped);
    try {
      await _channel.invokeMethod<void>(
        'setPlaybackSpeed',
        {'playerId': _playerId, 'speed': clamped},
      );
    } catch (_) {}
  }

  Future<void> setMaxVideoHeight(int maxHeight) async {
    if (_isDisposed || _playerId < 0) return;
    try {
      await _channel.invokeMethod<void>(
        'setMaxVideoHeight',
        {'playerId': _playerId, 'maxHeight': maxHeight < 0 ? 0 : maxHeight},
      );
    } catch (_) {}
  }

  @override
  Future<void> dispose() async {
    if (_isDisposed) return;
    _isDisposed = true;
    final pendingInit = _initCompleter;
    _initCompleter = null;
    if (pendingInit != null && !pendingInit.isCompleted) {
      pendingInit.complete();
    }
    final pid = _playerId;
    _playerId = -1;
    _textureId = -1;
    final sub = _eventSub;
    _eventSub = null;
    await sub?.cancel();
    if (pid >= 0) {
      try {
        await _channel.invokeMethod<void>('dispose', {'playerId': pid});
      } catch (_) {}
    }
    super.dispose();
  }
}

class ClayVideoView extends StatelessWidget {
  const ClayVideoView(this.controller, {super.key});

  final ClayVideoController controller;

  @override
  Widget build(BuildContext context) {
    if (!controller.value.isInitialized || controller.playerId < 0) {
      return const SizedBox.shrink();
    }
    if (controller.usePlatformView) {
      return PlatformViewLink(
        viewType: ClayVideoController.surfaceViewType,
        surfaceFactory: (context, platformController) {
          return AndroidViewSurface(
            controller: platformController as AndroidViewController,
            gestureRecognizers: const <Factory<OneSequenceGestureRecognizer>>{},
            hitTestBehavior: PlatformViewHitTestBehavior.transparent,
          );
        },
        onCreatePlatformView: (params) {
          return PlatformViewsService.initExpensiveAndroidView(
            id: params.id,
            viewType: ClayVideoController.surfaceViewType,
            layoutDirection: TextDirection.ltr,
            creationParams: <String, dynamic>{
              'playerId': controller.playerId,
            },
            creationParamsCodec: const StandardMessageCodec(),
            onFocus: () => params.onFocusChanged(true),
          )
            ..addOnPlatformViewCreatedListener(params.onPlatformViewCreated)
            ..create();
        },
      );
    }
    if (controller.textureId < 0) {
      return const SizedBox.shrink();
    }
    return Texture(textureId: controller.textureId);
  }
}
