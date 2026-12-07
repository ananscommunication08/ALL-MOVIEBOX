import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';
import 'storytv_api_service.dart';

class FreeReelsApiService {
  FreeReelsApiService._();

  static final http.Client _http = http.Client();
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
      final resp = await _http
          .get(Uri.parse(url), headers: _headers)
          .timeout(const Duration(seconds: 12));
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
      final resp = await _http
          .post(
            Uri.parse(url),
            headers: _headers,
            body: jsonEncode({
              'next': nextCursor,
              'module_key': activeModuleKey.isNotEmpty ? activeModuleKey : '1063',
              'user_new_theater': false,
            }),
          )
          .timeout(const Duration(seconds: 12));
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

  static Future<List<DramaEpisodeItem>> fetchEpisodes(String seriesId) async {
    final cleanId = seriesId.trim();
    if (cleanId.isEmpty) return [];
    final url =
        '$_baseUrl/frv2-api/drama/info_v2?series_id=${Uri.encodeQueryComponent(cleanId)}&clip_content=';
    try {
      final resp = await _http
          .get(Uri.parse(url), headers: _headers)
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      return parseEpisodeListResponse(resp.body);
    } catch (_) {
      return [];
    }
  }

  /// Fetches a fresh live DramaEpisodeItem for the exact requested episode index.
  static Future<DramaEpisodeItem?> fetchFreshEpisode(
    String seriesId,
    int episodeIndex,
  ) async {
    final episodes = await fetchEpisodes(seriesId);
    if (episodes.isEmpty) return null;
    final exact = episodes.where((e) => e.index == episodeIndex).firstOrNull;
    if (exact != null) return exact;
    if (episodeIndex >= 1 && episodeIndex <= episodes.length) {
      return episodes[episodeIndex - 1];
    }
    return episodes.first;
  }

  @visibleForTesting
  static List<DramaEpisodeItem> parseEpisodeListResponse(String body) {
    try {
      final root = jsonDecode(body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      if (data is! Map<String, dynamic>) return [];
      final info = data['info'];
      if (info is! Map<String, dynamic>) return [];
      final epArr = info['episode_list'];
      if (epArr is! List) return [];

      final firstMap = epArr.whereType<Map<String, dynamic>>().firstOrNull;
      final zeroBased = firstMap != null && firstMap['index'] == 0;

      final episodes = <DramaEpisodeItem>[];
      for (var i = 0; i < epArr.length; i++) {
        final ep = epArr[i];
        if (ep is! Map<String, dynamic>) continue;
        final rawIdx = ep['index'] is int ? ep['index'] as int : null;
        final idx = rawIdx != null
            ? (zeroBased ? rawIdx + 1 : rawIdx)
            : (i + 1);
        final rawName = (ep['name'] ?? '').toString().trim();
        final vUrl = (ep['video_url'] ?? '').toString().trim();
        final h264 = (ep['external_audio_h264_m3u8'] ?? '').toString().trim();
        final m3u8 = (ep['m3u8_url'] ?? '').toString().trim();
        final h265 = (ep['external_audio_h265_m3u8'] ?? '').toString().trim();
        final playUrl = [vUrl, h264, m3u8, h265]
            .firstWhere((u) => u.isNotEmpty, orElse: () => '');

        final qualities = <MovieStream>[];
        // Parse explicit nested stream/quality arrays if API returns them
        final rawList = ep['streams'] ??
            ep['qualities'] ??
            ep['play_urls'] ??
            ep['definitions'] ??
            ep['video_list'];
        if (rawList is List) {
          for (var j = 0; j < rawList.length; j++) {
            final q = rawList[j];
            if (q is! Map<String, dynamic>) continue;
            final qUrl = (q['url'] ?? q['play_url'] ?? q['m3u8_url'] ?? '')
                .toString()
                .trim();
            if (qUrl.isEmpty) continue;
            final rawRes = (q['resolution'] ??
                    q['definition'] ??
                    q['quality'] ??
                    q['label'] ??
                    '')
                .toString();
            final norm = MovieStream.normalizeResolutionDigits(rawRes);
            qualities.add(
              MovieStream(
                id: 'fr_list_${idx}_$j',
                resolution: norm.isNotEmpty ? norm : '720',
                format: qUrl.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
                url: qUrl,
              ),
            );
          }
        }

        if (m3u8.isNotEmpty) {
          qualities.add(
            MovieStream(
              id: 'fr_hls_$idx',
              resolution: '1080',
              format: 'HLS',
              url: m3u8,
            ),
          );
        }
        if (h264.isNotEmpty && h264 != m3u8) {
          qualities.add(
            MovieStream(
              id: 'fr_h264_$idx',
              resolution: '1080',
              format: 'HLS',
              url: h264,
            ),
          );
        }
        if (vUrl.isNotEmpty) {
          qualities.add(
            MovieStream(
              id: 'fr_mp4_$idx',
              resolution: '720',
              format: 'MP4',
              url: vUrl,
            ),
          );
        }
        if (qualities.isEmpty && h265.isNotEmpty) {
          qualities.add(
            MovieStream(
              id: 'fr_h265_$idx',
              resolution: '1080',
              format: 'HEVC',
              url: h265,
            ),
          );
        }

        episodes.add(
          DramaEpisodeItem(
            index: idx,
            id: (ep['id'] ?? '').toString(),
            title: rawName.isNotEmpty ? rawName : 'Episode $idx',
            url: playUrl,
            durationSec: ep['duration'] is int ? ep['duration'] as int : 0,
            qualities: qualities,
          ),
        );
      }
      episodes.sort((a, b) => a.index.compareTo(b.index));
      return episodes;
    } catch (_) {
      return [];
    }
  }

  static bool _isHlsUrl(String url) => url.toLowerCase().contains('m3u8');

  /// Expands FreeReels `.m3u8` master playlists into normalized top-3 quality options (1080p, 720p, 540p...).
  static Future<List<MovieStream>> expandEpisodeQualities(
    DramaEpisodeItem ep, {
    bool useLocalAudioProxy = true,
  }) async {
    final seed = List<MovieStream>.of(ep.qualities);
    if (seed.isEmpty && ep.url.isNotEmpty) {
      seed.add(
        MovieStream(
          id: 'fr_ep_${ep.index}',
          resolution: '720',
          format: _isHlsUrl(ep.url) ? 'HLS' : 'MP4',
          url: ep.url,
          downloadUrl: ep.url,
        ),
      );
    }

    final hlsUrls = <String>[];
    for (final s in seed) {
      final candidate = s.effectiveDownloadUrl;
      if (_isHlsUrl(candidate) && !hlsUrls.contains(candidate)) {
        hlsUrls.add(candidate);
      }
    }
    if (_isHlsUrl(ep.url) && !hlsUrls.contains(ep.url)) {
      hlsUrls.add(ep.url);
    }

    final expanded = <MovieStream>[];
    for (final s in seed) {
      if (!_isHlsUrl(s.effectiveDownloadUrl)) {
        expanded.add(s);
      }
    }

    for (final masterUrl in hlsUrls) {
      var hlsVariants = await StoryTvApiService.fetchHlsStreamQualities(
        masterUrl,
        headers: const {
          'User-Agent': 'okhttp/4.12.0',
          'Accept': '*/*',
        },
        useLocalAudioProxy: useLocalAudioProxy,
      );
      if (hlsVariants.length <= 1) {
        final withAuth = await StoryTvApiService.fetchHlsStreamQualities(
          masterUrl,
          headers: _headers,
          useLocalAudioProxy: useLocalAudioProxy,
        );
        if (withAuth.length > hlsVariants.length) {
          hlsVariants = withAuth;
        }
      }
      if (hlsVariants.length > 1) {
        expanded.addAll(hlsVariants);
      } else {
        final matchingSeeds = seed
            .where((s) => s.effectiveDownloadUrl == masterUrl || s.url == masterUrl)
            .toList();
        if (matchingSeeds.isNotEmpty) {
          expanded.addAll(matchingSeeds);
        } else if (hlsVariants.isNotEmpty) {
          expanded.addAll(hlsVariants);
        }
      }
    }

    final targetList = expanded.isNotEmpty ? expanded : seed;
    return MovieStream.normalizeTopQualities(targetList, maxCount: 3);
  }

  static Future<List<String>> fetchSearchKeywords(String keyword) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return [];
    const url = '$_baseUrl/frv2-api/search/keywords';
    try {
      final resp = await _http
          .post(
            Uri.parse(url),
            headers: _headers,
            body: jsonEncode({'keyword': trimmed}),
          )
          .timeout(const Duration(seconds: 8));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      if (data is! Map<String, dynamic>) return [];
      final arr = data['keywords'] ?? data['items'];
      if (arr is! List) return [];
      final out = <String>[];
      for (final item in arr) {
        final kw = item is Map<String, dynamic>
            ? (item['keyword'] ?? item['word'] ?? '').toString().trim()
            : item.toString().trim();
        if (kw.isNotEmpty && !out.contains(kw)) out.add(kw);
      }
      return out;
    } catch (_) {
      return [];
    }
  }

  static Future<(List<MovieItem>, String?, bool)> searchDramasPage(
    String keyword, {
    String nextCursor = '',
  }) async {
    final trimmed = keyword.trim();
    if (trimmed.isEmpty) return (<MovieItem>[], null, false);
    const url = '$_baseUrl/frv2-api/search/drama';
    try {
      final resp = await _http
          .post(
            Uri.parse(url),
            headers: _headers,
            body: jsonEncode({
              'keyword': trimmed,
              'audio_tab_key': 'mix',
              'next': nextCursor,
            }),
          )
          .timeout(const Duration(seconds: 12));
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
      final arr =
          data['items'] ?? data['drama_list'] ?? data['search_items'];
      final pageInfo = data['page_info'];
      final newNext = pageInfo is Map<String, dynamic>
          ? _nonEmpty(pageInfo['next'])
          : null;
      final explicitHasMore = pageInfo is Map<String, dynamic>
          ? pageInfo['has_more'] == true
          : false;

      final list = <MovieItem>[];
      if (arr is List) {
        for (final item in arr) {
          if (item is Map<String, dynamic>) {
            final parsed = _parseDramaItem(item);
            if (parsed != null) list.add(parsed);
          }
        }
      }
      final canContinue = newNext != null &&
          newNext.isNotEmpty &&
          newNext != nextCursor &&
          (explicitHasMore || list.isNotEmpty);
      return (list, newNext, canContinue);
    } catch (_) {
      return (<MovieItem>[], null, false);
    }
  }

  static Future<List<MovieItem>> searchDramas(String keyword) async {
    final (list, _, _) = await searchDramasPage(keyword);
    return list;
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

    var directStream = '';
    final epInfo = item['episode_info'] ?? item['episode'];
    if (epInfo is Map<String, dynamic>) {
      final epIdx = epInfo['index'] is int ? epInfo['index'] as int : 1;
      if (epIdx == 1) {
        directStream = [
          (epInfo['video_url'] ?? '').toString().trim(),
          (epInfo['external_audio_h264_m3u8'] ?? '').toString().trim(),
          (epInfo['m3u8_url'] ?? '').toString().trim(),
          (epInfo['external_audio_h265_m3u8'] ?? '').toString().trim(),
        ].firstWhere((u) => u.isNotEmpty, orElse: () => '');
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
      directUrl: directStream,
      isShort: true,
      isSeries: true,
      isFreeReelsServer: true,
      source: 'freereels',
      corner: '',
      subjectType: 7,
    );
  }

  static String? _nonEmpty(dynamic v) {
    final s = (v ?? '').toString().trim();
    return s.isEmpty ? null : s;
  }
}
