import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

class DeviceControlsBridge {
  DeviceControlsBridge._() {
    _channel.setMethodCallHandler(_handleCall);
  }

  static final DeviceControlsBridge instance = DeviceControlsBridge._();
  static const MethodChannel _channel =
      MethodChannel('com.aistudio.moviebox.clay/device_controls');

  final ObserverList<ValueChanged<double>> _volumeListeners =
      ObserverList<ValueChanged<double>>();
  ValueChanged<String>? onNavigateIntent;

  void addVolumeListener(ValueChanged<double> listener) {
    _volumeListeners.add(listener);
  }

  void removeVolumeListener(ValueChanged<double> listener) {
    _volumeListeners.remove(listener);
  }

  Future<dynamic> _handleCall(MethodCall call) async {
    if (call.method == 'onSystemVolumeChanged' && call.arguments is num) {
      final v = (call.arguments as num).toDouble().clamp(0.0, 1.0);
      for (final listener in List<ValueChanged<double>>.of(_volumeListeners)) {
        listener(v);
      }
    } else if (call.method == 'onNavigateIntent' && call.arguments is String) {
      onNavigateIntent?.call(call.arguments as String);
    }
    return null;
  }

  Future<double?> getBrightness() async {
    try {
      return await _channel.invokeMethod<double>('getBrightness');
    } catch (_) {
      return null;
    }
  }

  Future<void> setBrightness(double value) async {
    try {
      await _channel.invokeMethod<bool>('setBrightness', {'value': value});
    } catch (_) {}
  }

  Future<double?> getVolume() async {
    try {
      return await _channel.invokeMethod<double>('getVolume');
    } catch (_) {
      return null;
    }
  }

  Future<void> setVolume(double value) async {
    try {
      await _channel.invokeMethod<bool>('setVolume', {'value': value});
    } catch (_) {}
  }

  Future<void> moveTaskToBack() async {
    try {
      await _channel.invokeMethod<bool>('moveTaskToBack');
    } catch (_) {}
  }

  Future<String?> consumePendingNavigation() async {
    try {
      return await _channel.invokeMethod<String>('consumePendingNavigation');
    } catch (_) {
      return null;
    }
  }

  Future<bool> openExternalUrl(String url) async {
    try {
      final ok = await _channel.invokeMethod<bool>(
        'openExternalUrl',
        {'url': url},
      );
      return ok ?? false;
    } catch (_) {
      return false;
    }
  }
}
