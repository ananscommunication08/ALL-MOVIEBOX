import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class FreeReelsApiService {
  FreeReelsApiService._();

  static const String _baseUrl = 'https://apiv2.free-reels.com';
  static const String _authHeader =
      'oauth_signature=bf505aa6bb04c96350296bed13d0a920,oauth_token=fyqFvwztTYc5x8v8egEYrfa88WfQCL5D,ts=1789800192295';

  static String activeModuleKey = '1063';

  static const Map<String, String> _headers = {
    'authorization': _authHeader,
    'content-type': 'application/json; charset=UTF-8',
    'accept': 'application/json',
    'country': 'IN',
    'timezone': '+5',
    'language': 'en-US',
    'device-country': 'US',
    'app-display-lang': 'en-US',
    'device-language': 'en-US',
    'device-id': 'BC7C2318F4322CFFE00CBDE5043E5644',
    'android-id': 'bc29b75f90824a5c',
    'appsflyer-id': '1789721594808-3992160409787450647',
    'x-appsflyer_id': '1789721594808-3992160409787450647',
    'gaid': 'dfa2b45c-0134-49be-87b0-47203e73a707',
    'firebase-id': 'a2ec25128fa6336d28b449c28a2943a9',
    'session-id': '58cfafdd-6bb0-409c-8391-df9687441d82',
    'app-name': 'com.freereels.app',
    'app-version': '2.4.80',
    'device': 'android',
    'x-device-brand': 'Infinix',
    'x-device-manufacturer': 'INFINIX',
    'x-device-model': 'Infinix X6711',
    'x-device-product': 'X6711-GL',
    'device-version': '34',
    'user-agent': 'okhttp/4.12.0',
  };

  static Future<(List<MovieItem>, String?)> fetchHomeTab({
    String tabKey = '514',
    String positionIndex = '10003',
  }) async {
    final url =
        '$_baseUrl/frv2-api/homepage/v2/tab/index?tab_key=$tabKey&position_index=$positionIndex&rec_trigger=1&user_new_theater=false&is_app_coldstart=false';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _headers)
          .timeout(const Duration(seconds: 15));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], null);
      }

      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], null);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (<MovieItem>[], null);

      final modules = data['items'];
      final pageInfo = data['page_info'];
      final nextCursor = pageInfo is Map<String, dynamic>
          ? _nonEmpty(pageInfo['next'])
          : null;

      final list = <MovieItem>[];
      if (modules is List) {
        for (final mod in modules) {
          if (mod is! Map<String, dynamic>) continue;
          final modKey = (mod['module_key'] ?? '').toString().trim();
          if (modKey.isNotEmpty) activeModuleKey = modKey;
          final items = mod['items'];
          if (items is List) {
            for (final item in items) {
              if (item is Map<String, dynamic>) {
                final parsed = _parseDramaItem(item);
                if (parsed != null) list.add(parsed);
              }
            }
          }
        }
      }
      return (list, nextCursor);
    } catch (_) {
      return (<MovieItem>[], null);
    }
  }

  static Future<(List<MovieItem>, String?, bool)> fetchFeed({
    required String nextCursor,
  }) async {
    if (nextCursor.isEmpty) return (<MovieItem>[], null, false);
    const url = '$_baseUrl/frv2-api/homepage/v2/tab/feed';
    try {
      final resp = await http
          .post(
            Uri.parse(url),
            headers: _headers,
            body: jsonEncode({
              'next': nextCursor,
              'module_key': activeModuleKey.isNotEmpty ? activeModuleKey : '1063',
              'user_new_theater': false,
            }),
          )
          .timeout(const Duration(seconds: 15));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], null, false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) {
        return (<MovieItem>[], null, false);
      }
      final data = root['data'];
      if (data is! Map<String, dynamic>) {
        return (<MovieItem>[], null, false);
      }
      final items = data['items'];
      final pageInfo = data['page_info'];
      final newNext = pageInfo is Map<String, dynamic>
          ? _nonEmpty(pageInfo['next'])
          : null;
      final hasMore = pageInfo is Map<String, dynamic>
          ? pageInfo['has_more'] == true
          : false;

      final list = <MovieItem>[];
      if (items is List) {
        for (final item in items) {
          if (item is Map<String, dynamic>) {
            final parsed = _parseDramaItem(item);
            if (parsed != null) list.add(parsed);
          }
        }
      }
      return (list, newNext, hasMore);
    } catch (_) {
      return (<MovieItem>[], null, false);
    }
  }

  static MovieItem? _parseDramaItem(Map<String, dynamic> item) {
    final key = [
      item['key'],
      item['series_id'],
      item['id'],
      item['drama_id'],
    ]
        .map((e) => (e ?? '').toString().trim())
        .firstWhere((e) => e.isNotEmpty, orElse: () => '');
    final title =
        (item['title'] ?? item['name'] ?? '').toString().trim();
    if (key.isEmpty && title.isEmpty) return null;

    final cover = (item['cover'] ?? '').toString();
    final desc = (item['desc'] ?? '').toString();
    final epCount =
        item['episode_count'] is int ? item['episode_count'] as int : 0;

    final tags = <String>[];
    final tagArr = item['tag'] ?? item['series_tag'];
    if (tagArr is List) {
      for (final t in tagArr) {
        final s = t.toString().trim();
        if (s.isNotEmpty) tags.add(s);
      }
    }

    return MovieItem(
      id: key,
      title: title,
      description: desc,
      coverUrl: cover,
      backdropUrl: cover,
      genre: tags.isNotEmpty ? tags.join(' • ') : 'Short Drama',
      totalEpisodes: epCount,
      isShort: true,
      isSeries: true,
      isFreeReelsServer: true,
      source: 'freereels',
      corner: epCount > 0 ? '$epCount Eps' : 'FreeReels',
      subjectType: 7,
    );
  }

  static String? _nonEmpty(dynamic v) {
    final s = (v ?? '').toString().trim();
    return s.isEmpty ? null : s;
  }
}
