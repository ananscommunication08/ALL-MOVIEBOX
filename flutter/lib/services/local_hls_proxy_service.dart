import 'dart:async';
import 'dart:io';

/// Lightweight loopback HTTP server that serves single-quality HLS master
/// playlists while keeping `#EXT-X-MEDIA:TYPE=AUDIO` external audio tracks
/// intact so ExoPlayer plays audio cleanly for demuxed HLS streams.
class LocalHlsProxyService {
  LocalHlsProxyService._();

  static final LocalHlsProxyService instance = LocalHlsProxyService._();

  HttpServer? _server;
  Future<int>? _startingFuture;
  int _counter = 0;
  final Map<String, String> _playlists = {};

  Future<int> _ensureStarted() {
    if (_server != null) return Future.value(_server!.port);
    if (_startingFuture != null) return _startingFuture!;

    _startingFuture = () async {
      final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      _server = server;
      unawaited(_serveRequests(server));
      return server.port;
    }();
    return _startingFuture!;
  }

  Future<void> _serveRequests(HttpServer server) async {
    await for (final req in server) {
      final key = req.uri.path.replaceFirst(RegExp(r'^/'), '');
      final body = _playlists[key];
      if (body == null) {
        req.response
          ..statusCode = HttpStatus.notFound
          ..write('Not found');
        await req.response.close();
        continue;
      }
      req.response
        ..statusCode = HttpStatus.ok
        ..headers.contentType =
            ContentType('application', 'vnd.apple.mpegurl', charset: 'utf-8')
        ..write(body);
      await req.response.close();
    }
  }

  Future<String> registerPlaylist(String m3u8Content) async {
    final port = await _ensureStarted();
    final key = 'hls_${++_counter}.m3u8';
    _playlists[key] = m3u8Content;
    if (_playlists.length > 160) {
      final oldestKey = _playlists.keys.first;
      _playlists.remove(oldestKey);
    }
    return 'http://127.0.0.1:$port/$key';
  }
}
