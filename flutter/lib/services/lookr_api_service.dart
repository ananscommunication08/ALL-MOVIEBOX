import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class LookrApiService {
  LookrApiService._();

  static const String _recommendUrl =
      'https://api.lookr.cloud/wefeed-gogo-bff/recommend';
  static const String _authBearer =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTc5NzA0OTI1NiwiaWF0IjoxNzg5MjcyOTU2fQ.9lDW-RX6eRIdW0GYGIn-Q9HvHRASck7WC8SlTJC0yE0';
  static const String _clientInfo =
      '{"package_name":"com.wecloud.lookr","version_name":"3.0.16.0706.03","version_code":316,"os":"android","os_version":"14","install_ch":"google-play","device_id":"45fc9f58647307f975f5c2e70048a08e","install_store":"ps","gaid":"ad74fab5dc9bf1f9","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia/Kolkata","sp_code":"405872"}';

  static const List<LookrCategory> categories = [
    LookrCategory(
      tagName: 'Movies',
      tagDisplayName: 'Movies',
      order: 1,
      subTags: [
        LookrSubTag(
            tagName: 'Popular Movies',
            tagDisplayName: 'Popular Movies',
            opId: '0'),
        LookrSubTag(
            tagName: 'Hollywood Movies',
            tagDisplayName: 'Hollywood Movies',
            opId: '4674513975244114264'),
        LookrSubTag(
            tagName: 'Bollywood Movies',
            tagDisplayName: 'Bollywood Movies',
            opId: '6017853301595819040'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Series',
      tagDisplayName: 'Series',
      order: 2,
      subTags: [
        LookrSubTag(
            tagName: 'Trending drama',
            tagDisplayName: 'Trending drama',
            opId: '0'),
        LookrSubTag(
            tagName: 'Indian Drama',
            tagDisplayName: 'Indian Drama',
            opId: '933386079317675808'),
        LookrSubTag(
            tagName: 'Western Drama',
            tagDisplayName: 'Western Drama',
            opId: '8398270291826328248'),
        LookrSubTag(
            tagName: 'Korean Drama',
            tagDisplayName: 'Korean Drama',
            opId: '4736632688541585768'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Anime',
      tagDisplayName: 'Anime',
      order: 3,
      subTags: [
        LookrSubTag(
            tagName: 'Trending Anime',
            tagDisplayName: 'Trending Anime',
            opId: '9019462595941650792'),
        LookrSubTag(
            tagName: 'Burning with Ardour',
            tagDisplayName: 'Burning with Ardour',
            opId: '4503689175828416400'),
        LookrSubTag(
            tagName: "Adventurers' Saga",
            tagDisplayName: "Adventurers' Saga",
            opId: '3134335833860375240'),
        LookrSubTag(tagName: 'For you', tagDisplayName: 'For you', opId: '0'),
      ],
    ),
    LookrCategory(
      tagName: 'Short TV',
      tagDisplayName: 'Short TV',
      order: 4,
      subTags: [],
    ),
  ];

  static Future<(List<MovieItem>, bool)> fetchRecommend({
    required String tag,
    String subTag = '',
    String opId = '0',
    int page = 1,
    int pageSize = 18,
  }) async {
    final effectiveSubTag =
        tag.toLowerCase() == 'short tv' ? '' : subTag;
    final effectiveOpId = opId.isNotEmpty ? opId : '0';
    final uri = Uri.parse(_recommendUrl).replace(queryParameters: {
      'tag': tag,
      'subTag': effectiveSubTag,
      'opId': effectiveOpId,
      'page': page.toString(),
      'pageSize': pageSize.toString(),
    });
    final ts = DateTime.now().millisecondsSinceEpoch;

    try {
      final resp = await http
          .get(
            uri,
            headers: {
              'User-Agent': 'okhttp/4.12.0',
              'x-client-info': _clientInfo,
              'x-client-status': '0',
              'x-tr-signature': '$ts|2|',
              'authorization': _authBearer,
            },
          )
          .timeout(const Duration(seconds: 12));

      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }

      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      if (data is! Map<String, dynamic>) return (<MovieItem>[], false);
      final itemsArr = data['items'] ?? data['movieItems'];
      if (itemsArr is! List) return (<MovieItem>[], false);

      final results = <MovieItem>[];
      for (final raw in itemsArr) {
        if (raw is! Map<String, dynamic>) continue;
        final id = (raw['id'] ?? raw['subjectId'] ?? '').toString();
        final name = (raw['name'] ?? raw['title'] ?? '').toString();
        final describe =
            (raw['describe'] ?? raw['description'] ?? '').toString();
        var cover = '';
        if (raw['cover'] is String) {
          cover = raw['cover'] as String;
        } else if (raw['cover'] is Map<String, dynamic>) {
          cover = ((raw['cover'] as Map<String, dynamic>)['url'] ?? '')
              .toString();
        }
        final tagStr = (raw['tag'] ?? '').toString();
        final itemUrl = (raw['itemUrl'] ?? '').toString();
        final classification = (raw['classification'] ?? '').toString();
        final rawCorner = (raw['corner'] ?? '').toString();
        var detailPath = (raw['detailPath'] ?? '').toString();
        if (detailPath.isEmpty && itemUrl.isNotEmpty) {
          final m = RegExp(r'[?&]detailPath=([^&]+)').firstMatch(itemUrl);
          if (m != null) {
            detailPath = Uri.decodeComponent(m.group(1) ?? '');
          }
        }
        var effectiveId = id;
        if (effectiveId.isEmpty && itemUrl.isNotEmpty) {
          final m = RegExp(r'[?&]subjectId=([^&]+)').firstMatch(itemUrl);
          if (m != null) effectiveId = m.group(1) ?? '';
        }

        final isShortTv = tag.toLowerCase() == 'short tv' ||
            classification.toLowerCase() == 'short tv';
        final rawSubjectType = raw['subjectType'] is int
            ? raw['subjectType'] as int
            : (raw['subjectType'].toString().toLowerCase() == 'series'
                ? 2
                : (raw['subjectType'].toString().toLowerCase() == 'movie'
                    ? 1
                    : 0));
        final effectiveSubjectType = rawSubjectType > 0
            ? rawSubjectType
            : (isShortTv ? 7 : (tag.toLowerCase() == 'series' ? 2 : 1));
        final parts = tagStr.split('·');
        final year = parts.isNotEmpty ? parts.first.trim() : '';
        final country = parts.length > 1 ? parts[1].trim() : '';
        final genre = parts.length > 2 ? parts[2].trim() : tagStr;

        if (name.isNotEmpty && cover.isNotEmpty) {
          results.add(
            MovieItem(
              id: effectiveId,
              title: name,
              description: describe,
              coverUrl: cover,
              backdropUrl: cover,
              releaseYear: year,
              country: country,
              genre: genre,
              detailPath: detailPath,
              source: 'lookr',
              isShort: isShortTv || effectiveSubjectType == 7,
              isSeries: effectiveSubjectType == 2 || effectiveSubjectType == 7,
              corner: rawCorner.isNotEmpty
                  ? rawCorner
                  : (effectiveSubjectType == 2 ? 'Series' : 'Lookr'),
              subjectType: effectiveSubjectType,
            ),
          );
        }
      }

      final pager = data['pager'];
      final hasMore = pager is Map<String, dynamic>
          ? (pager['hasMore'] == true)
          : results.length >= pageSize;
      return (results, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }
}
