import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class JioSaavnApiService {
  JioSaavnApiService._();

  static const List<String> _baseUrls = [
    'https://www.jiosaavn.com/api.php',
    'https://saavn.com/api.php',
    'https://www.saavn.com/api.php',
  ];

  static const List<String> _contexts = [
    'ctx=web6dot0&api_version=4',
    'ctx=android&api_version=4',
    'ctx=wap6dot0&api_version=4',
  ];

  static int _serverIdx = 0;

  static Future<String?> _executeWithFailover(String callQuery) async {
    for (var i = 0; i < _baseUrls.length; i++) {
      final base = _baseUrls[(_serverIdx + i) % _baseUrls.length];
      final ctx = _contexts[(_serverIdx + i) % _contexts.length];
      final sep = callQuery.contains('?') ? '&' : '?';
      final hasCtx = callQuery.contains('ctx=');
      final hasFmt = callQuery.contains('_format=');
      final url =
          '$base$sep$callQuery${hasCtx ? '' : '&$ctx'}${hasFmt ? '' : '&_format=json&_marker=0'}';

      try {
        final resp = await http.get(
          Uri.parse(url),
          headers: const {
            'User-Agent':
                'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36',
            'Accept': 'application/json, text/plain, */*',
            'Accept-Language': 'en-US,en;q=0.9,hi;q=0.8',
            'Cookie': 'L=hindi%2Cenglish; gdpr_acceptance=true; DL=english',
          },
        ).timeout(const Duration(seconds: 12));

        if (resp.statusCode == 200 &&
            resp.body.isNotEmpty &&
            !resp.body.contains('"error":"API_EXPIRED"')) {
          _serverIdx = (_serverIdx + i) % _baseUrls.length;
          return resp.body;
        }
      } catch (_) {}
    }
    return null;
  }

  static Future<SaavnHomeData> fetchHomeFeed() async {
    try {
      final results = await Future.wait([
        _executeWithFailover(
            '__call=webapi.getLaunchData&api_version=4&_format=json&_marker=0&ctx=web6dot0'),
        _executeWithFailover(
            '__call=content.getCharts&_format=json&_marker=0&ctx=web6dot0&api_version=4'),
      ]);

      final launchBody = results[0];
      final chartsBody = results[1];

      final trendingNow = <SaavnMediaItem>[];
      final editorialPicks = <SaavnMediaItem>[];
      final newTrendingAlbums = <SaavnMediaItem>[];
      final topCharts = <SaavnMediaItem>[];
      final genresAndMoods = <SaavnMediaItem>[];

      if (launchBody != null && launchBody.trim().startsWith('{')) {
        final root = jsonDecode(launchBody);
        if (root is Map<String, dynamic>) {
          _parseMediaArray(
            _extractArray(root, 'new_trending'),
            trendingNow,
          );
          _parseMediaArray(
            _extractArray(root, 'top_playlists'),
            editorialPicks,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'new_albums'),
            newTrendingAlbums,
            defaultType: SaavnMediaType.album,
            badge: 'ALBUM',
          );
          _parseMediaArray(
            _extractArray(root, 'charts'),
            topCharts,
            defaultType: SaavnMediaType.playlist,
          );
          _parseMediaArray(
            _extractArray(root, 'browse_discover'),
            genresAndMoods,
            defaultType: SaavnMediaType.playlist,
            badge: 'GENRE',
          );
        }
      }

      if (chartsBody != null && chartsBody.isNotEmpty) {
        final decoded = jsonDecode(chartsBody);
        List<dynamic>? arr;
        if (decoded is List) {
          arr = decoded;
        } else if (decoded is Map<String, dynamic>) {
          arr = decoded['data'] as List? ??
              decoded['charts'] as List? ??
              decoded['list'] as List?;
        }
        _parseMediaArray(
          arr,
          topCharts,
          defaultType: SaavnMediaType.playlist,
          badge: 'CHART',
        );
      }

      return SaavnHomeData(
        trendingNow: trendingNow,
        editorialPicks: editorialPicks,
        newTrendingAlbums: newTrendingAlbums,
        topCharts: topCharts,
        genresAndMoods: genresAndMoods,
      );
    } catch (_) {
      return const SaavnHomeData();
    }
  }

  static List<dynamic>? _extractArray(Map<String, dynamic> root, String key) {
    final direct = root[key];
    if (direct is List) return direct;
    final modules = root['modules'];
    if (modules is Map<String, dynamic>) {
      final inMod = modules[key];
      if (inMod is List) return inMod;
      if (inMod is Map<String, dynamic>) {
        return inMod['data'] as List? ??
            inMod['list'] as List? ??
            inMod['items'] as List?;
      }
    }
    return null;
  }

  static void _parseMediaArray(
    List<dynamic>? arr,
    List<SaavnMediaItem> target, {
    SaavnMediaType? defaultType,
    String badge = '',
  }) {
    if (arr == null) return;
    for (final raw in arr) {
      if (raw is! Map<String, dynamic>) continue;
      final parsed = _parseMediaItem(raw, defaultType: defaultType, badge: badge);
      if (parsed.title.isNotEmpty &&
          !target.any((e) =>
              e.id == parsed.id ||
              e.title.toLowerCase() == parsed.title.toLowerCase())) {
        target.add(parsed);
      }
    }
  }

  static SaavnMediaItem _parseMediaItem(
    Map<String, dynamic> obj, {
    SaavnMediaType? defaultType,
    String badge = '',
  }) {
    final rawType = (obj['type'] ?? '').toString().toLowerCase().trim();
    final moreInfo =
        obj['more_info'] is Map<String, dynamic> ? obj['more_info'] as Map<String, dynamic> : null;
    final encrypted = (moreInfo?['encrypted_media_url'] ??
            obj['encrypted_media_url'] ??
            '')
        .toString();

    SaavnMediaType type;
    if (encrypted.isNotEmpty || rawType == 'song' || rawType == 'track') {
      type = SaavnMediaType.song;
    } else if (rawType == 'album') {
      type = SaavnMediaType.album;
    } else if (rawType == 'playlist' ||
        rawType == 'chart' ||
        rawType == 'channel') {
      type = SaavnMediaType.playlist;
    } else if (rawType == 'artist') {
      type = SaavnMediaType.artist;
    } else {
      type = defaultType ?? SaavnMediaType.song;
    }

    final id = (obj['id'] ??
            obj['listid'] ??
            obj['songid'] ??
            obj['albumid'] ??
            obj['perma_url'] ??
            '')
        .toString();
    final title = _cleanText((obj['title'] ?? obj['name'] ?? '').toString());
    final subtitle = _cleanText(
      (obj['subtitle'] ??
              moreInfo?['subtitle'] ??
              moreInfo?['music'] ??
              moreInfo?['singers'] ??
              obj['header_desc'] ??
              '')
          .toString(),
    );
    final rawImg =
        (obj['image'] ?? moreInfo?['image'] ?? '').toString();
    final hdImg = rawImg
        .replaceAll('150x150', '500x500')
        .replaceAll('50x50', '500x500')
        .replaceFirst('http://', 'https://');

    return SaavnMediaItem(
      id: id,
      title: title,
      subtitle: subtitle,
      imageUrl: hdImg,
      type: type,
      language: _cleanText((obj['language'] ?? 'hindi').toString()),
      badge: badge,
    );
  }

  static String _cleanText(String input) {
    if (input.trim().isEmpty) return '';
    var s = input.trim();
    if (s == '{}' || s == '[]' || s == 'null') return '';
    if (s.startsWith('{') || s.startsWith('[')) return '';
    return s
        .replaceAll('&quot;', '"')
        .replaceAll('&amp;', '&')
        .replaceAll('&#039;', "'")
        .replaceAll('&lt;', '<')
        .replaceAll('&gt;', '>')
        .replaceAll('&nbsp;', ' ')
        .replaceAll(RegExp(r'<.*?>'), '')
        .replaceAll(RegExp(r'\s+'), ' ')
        .trim();
  }
}
