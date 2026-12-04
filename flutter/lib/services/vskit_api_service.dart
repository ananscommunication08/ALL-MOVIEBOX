import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class VskitApiService {
  VskitApiService._();

  static const String _fmOperatingUrl =
      'https://api.fmonline.app/wefeed-fm-bff/shorts/operating?tabId=3&version=';
  static const String _baseUrl = 'https://h5-api.aoneroom.com/wefeed-h5api-bff';

  static const String _fmAuth =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjY2MjE1MzIxNTUwMDcwOTI5ODQsImV4cCI6MTc5MjA4NTQyNywiaWF0IjoxNzg0MzA5MTI3fQ.tnk6Dd4Zf0AGywV95jtSEblaRusY7Hm2XY9btBpmGBg';
  static const String _fmClientInfo =
      '{"package_name":"com.funbase.xradio","version_name":"5.2.03.0911.01","version_code":51000002,"os":"android","os_version":"14","install_ch":"google-play","device_id":"07c89fc911f2d7013e746f1a5c9cb2b8","install_store":"gp","gaid":"dfa2b45c-0134-49be-87b0-47203e73a707","brand":"Infinix","model":"Infinix X6711","system_language":"en","net":"NETWORK_WIFI","region":"IN","timezone":"Asia/Kolkata","sp_code":"405872","X-Client-Vpn":"true"}';
  static const String _fmSignature = '1790279918871|2|GKLc1w8s/tf4UVqiUHsozA==';
  static const String _fmUserAgent =
      'com.funbase.xradio/51000002 (Linux; U; Android 14; en_IN; Infinix X6711; Build/UP1A.231005.007; Cronet/151.0.7922.83)';

  static const String _legacyAuth =
      'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjc5MTY5NjY1MDE2OTIyMDQ4NDgsImF0cCI6MywiZXh0IjoiMTc4OTAxNDE4OSIsImV4cCI6MTc5Njc5MDE4OSwiaWF0IjoxNzg5MDEzODg5fQ.9-OmrTY-your3sdzcSvH-YjFc-WgmhJL7YmtiaDY42k';
  static const String _webUserAgent =
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36';

  static Map<String, String> get _fmHeaders => const {
        'User-Agent': _fmUserAgent,
        'x-client-vpn': 'true',
        'x-client-info': _fmClientInfo,
        'x-client-status': '1',
        'x-tr-signature': _fmSignature,
        'authorization': _fmAuth,
        'priority': 'u=1, i',
        'Accept': 'application/json, text/plain, */*',
      };

  static Map<String, String> get _webHeaders => const {
        'authorization': _legacyAuth,
        'X-Site-Domain': 'https://vskit.online',
        'X-Site-Type': 'VskitWeb',
        'X-PM-Level': '3',
        'X-PM-Active': 'true',
        'x-client-info': '{"timezone":"Asia/Calcutta"}',
        'x-request-lang': 'en',
        'origin': 'https://movieboxph.org',
        'referer': 'https://movieboxph.org/quick-shorts',
        'User-Agent': _webUserAgent,
        'Accept': 'application/json, text/plain, */*',
      };

  static Future<HomeFeedData> fetchHomepage() async {
    try {
      final resp = await http
          .get(Uri.parse(_fmOperatingUrl), headers: _fmHeaders)
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode == 200 && resp.body.isNotEmpty) {
        final root = jsonDecode(resp.body);
        if (root is Map<String, dynamic>) {
          final data = root['data'];
          if (data is Map<String, dynamic> && data['items'] is List) {
            final items = data['items'] as List;
            final heroBanners = <HeroBanner>[];
            final sections = <CategorySection>[];

            for (var i = 0; i < items.length; i++) {
              final itemObj = items[i];
              if (itemObj is! Map<String, dynamic>) continue;
              final itemType = (itemObj['type'] ?? '').toString().toUpperCase();
              final itemTitle = (itemObj['title'] ?? '').toString();
              final opId = (itemObj['opId'] ?? '$i').toString();

              if (itemType == 'BANNER') {
                final banner = itemObj['banner'];
                final bannersList =
                    banner is Map<String, dynamic> ? banner['banners'] : null;
                if (bannersList is List) {
                  for (var b = 0; b < bannersList.length; b++) {
                    final bObj = bannersList[b];
                    if (bObj is! Map<String, dynamic>) continue;
                    final imgObj = bObj['image'];
                    final imgUrl =
                        imgObj is Map ? (imgObj['url'] ?? '').toString() : '';
                    final subj = bObj['subject'];
                    final subjMap =
                        subj is Map<String, dynamic> ? subj : null;
                    final subId =
                        (subjMap?['subjectId'] ?? '$b').toString();
                    final subTitle = (subjMap?['title'] ?? '').toString().isNotEmpty
                        ? subjMap!['title'].toString()
                        : (bObj['title'] ?? 'Featured Drama').toString();
                    final genre =
                        (subjMap?['genre'] ?? 'Short Drama').toString();
                    final coverObj = subjMap?['cover'];
                    final coverUrl =
                        coverObj is Map && (coverObj['url'] ?? '').toString().isNotEmpty
                            ? coverObj['url'].toString()
                            : imgUrl;
                    if (imgUrl.isNotEmpty || coverUrl.isNotEmpty) {
                      heroBanners.add(
                        HeroBanner(
                          id: subId,
                          title: subTitle,
                          description: genre,
                          backdropUrl: imgUrl.isNotEmpty ? imgUrl : coverUrl,
                          posterUrl: coverUrl.isNotEmpty ? coverUrl : imgUrl,
                          subjectId: subId,
                          corner: 'Shorts',
                          genre: genre,
                          detailPath: (subjMap?['detailUrl'] ?? '').toString(),
                          isSeries: true,
                          subjectType: 7,
                        ),
                      );
                    }
                  }
                }
              } else if (itemType == 'PLAY_LIST' ||
                  itemObj.containsKey('subjects')) {
                final subjects = itemObj['subjects'];
                final movies = <MovieItem>[];
                if (subjects is List) {
                  for (final s in subjects) {
                    if (s is! Map<String, dynamic>) continue;
                    final subId = (s['subjectId'] ?? '').toString();
                    final title = (s['title'] ?? 'Drama').toString();
                    if (subId.isEmpty || title.isEmpty) continue;
                    final coverObj = s['cover'];
                    final coverUrl = coverObj is Map
                        ? (coverObj['url'] ?? '').toString()
                        : '';
                    final cornerRaw = (s['corner'] ?? s['tag'] ?? '').toString();
                    movies.add(
                      MovieItem(
                        id: subId,
                        title: title,
                        description: (s['description'] ?? '').toString(),
                        coverUrl: coverUrl,
                        backdropUrl: coverUrl,
                        rating: (s['imdbRatingValue'] ?? s['imdbRate'] ?? '')
                            .toString(),
                        releaseDate: (s['releaseDate'] ?? '').toString(),
                        genre: (s['genre'] ?? 'Short Drama').toString(),
                        country:
                            (s['countryName'] ?? 'Short Drama').toString(),
                        corner: cornerRaw.isNotEmpty ? cornerRaw : 'Shorts',
                        isShort: true,
                        detailPath: (s['detailUrl'] ?? '').toString(),
                        source: 'vskit',
                        uploadBy: 'ShortsTV',
                        isVskitServer: true,
                        subjectType: 7,
                      ),
                    );
                  }
                }
                if (movies.isNotEmpty) {
                  sections.add(
                    CategorySection(
                      id: 'vskit_$opId',
                      title: itemTitle.isNotEmpty ? itemTitle : 'Curated Shorts',
                      type: 'VSKIT_SHORTS',
                      items: movies,
                      opId: opId,
                      isVskitSection: true,
                    ),
                  );
                }
              }
            }

            if (heroBanners.isEmpty && sections.isNotEmpty) {
              for (final m in sections.first.items.take(5)) {
                heroBanners.add(
                  HeroBanner(
                    id: m.id,
                    title: m.title,
                    description: m.description,
                    backdropUrl: m.coverUrl,
                    posterUrl: m.coverUrl,
                    subjectId: m.id,
                    corner: m.corner,
                    genre: m.genre,
                    detailPath: m.detailPath,
                    isSeries: true,
                    subjectType: 7,
                  ),
                );
              }
            }

            if (heroBanners.isNotEmpty || sections.isNotEmpty) {
              return HomeFeedData(
                heroBanners: heroBanners,
                sections: sections,
              );
            }
          }
        }
      }
    } catch (_) {}

    return _fetchLegacyHomepage();
  }

  static Future<HomeFeedData> _fetchLegacyHomepage() async {
    try {
      final resp = await http
          .get(
            Uri.parse('$_baseUrl/vskit/tab-operation-list'),
            headers: _webHeaders,
          )
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return const HomeFeedData();
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic> || root['code'] != 0) {
        return const HomeFeedData();
      }
      final data = root['data'];
      final list = data is Map<String, dynamic> ? data['list'] : null;
      if (list is! List) return const HomeFeedData();

      final heroBanners = <HeroBanner>[];
      final sections = <CategorySection>[];
      for (var i = 0; i < list.length; i++) {
        final secObj = list[i];
        if (secObj is! Map<String, dynamic>) continue;
        final opConfId = (secObj['opConfId'] ?? '$i').toString();
        final title = (secObj['title'] ?? 'Shorts Section $i').toString();
        final novelItems = secObj['novelItems'];
        final items = <MovieItem>[];
        if (novelItems is List) {
          for (final it in novelItems) {
            if (it is Map<String, dynamic>) {
              items.add(_parseNovelItem(it));
            }
          }
        }
        if (i == 0) {
          for (final b in items.take(5)) {
            heroBanners.add(
              HeroBanner(
                id: b.id,
                title: b.title,
                description: b.description,
                backdropUrl: b.coverUrl,
                posterUrl: b.coverUrl,
                subjectId: b.id,
                corner: b.corner,
                genre: b.genre,
                detailPath: b.detailPath,
                isSeries: true,
                subjectType: 7,
              ),
            );
          }
        }
        if (items.isNotEmpty) {
          sections.add(
            CategorySection(
              id: 'vskit_$opConfId',
              title: title,
              type: 'VSKIT_SHORTS',
              items: items,
              isVskitSection: true,
            ),
          );
        }
      }
      return HomeFeedData(heroBanners: heroBanners, sections: sections);
    } catch (_) {
      return const HomeFeedData();
    }
  }

  static Future<(List<MovieItem>, bool)> fetchFilterShortsList({
    int page = 1,
    int perPage = 24,
    int channelId = 1012,
  }) async {
    final url =
        '$_baseUrl/filter?page=$page&perPage=$perPage&channelId=$channelId';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _webHeaders)
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      final subjectList =
          data is Map<String, dynamic> ? data['subjectList'] : null;
      if (subjectList is! Map<String, dynamic>) return (<MovieItem>[], false);
      final itemsArr = subjectList['items'];
      final pager = subjectList['pager'];
      final hasMore = pager is Map<String, dynamic>
          ? (pager['hasMore'] == true)
          : false;

      final items = <MovieItem>[];
      if (itemsArr is List) {
        for (final it in itemsArr) {
          if (it is Map<String, dynamic>) {
            final coverObj = it['cover'];
            final coverUrl =
                coverObj is Map ? (coverObj['url'] ?? '').toString() : '';
            items.add(
              MovieItem(
                id: (it['subjectId'] ?? '').toString(),
                title: (it['title'] ?? 'Short Drama').toString(),
                description: (it['description'] ?? '').toString(),
                coverUrl: coverUrl,
                backdropUrl: coverUrl,
                rating: (it['imdbRatingValue'] ?? '').toString(),
                releaseDate: (it['releaseDate'] ?? '').toString(),
                genre: (it['genre'] ?? 'Modern Drama').toString(),
                country: (it['countryName'] ?? 'Short Drama').toString(),
                corner: (it['corner'] ?? 'Shorts').toString(),
                isShort: true,
                detailPath: (it['detailPath'] ?? '').toString(),
                source: 'vskit',
                uploadBy: 'ShortsTV',
                isVskitServer: true,
                subjectType: 7,
              ),
            );
          }
        }
      }
      return (items, hasMore);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }

  static MovieItem _parseNovelItem(Map<String, dynamic> it) {
    final coverObj = it['cover'];
    final coverUrl = coverObj is Map ? (coverObj['url'] ?? '').toString() : '';
    final totalEp = it['totalEpisode'] is int ? it['totalEpisode'] as int : 0;
    final tags = <String>[];
    if (it['tags'] is List) {
      for (final t in it['tags'] as List) {
        final s = t.toString().trim();
        if (s.isNotEmpty) tags.add(s);
      }
    }
    return MovieItem(
      id: (it['subjectId'] ?? '').toString(),
      title: (it['title'] ?? 'Short Drama').toString(),
      description: (it['description'] ?? '').toString(),
      coverUrl: coverUrl,
      backdropUrl: coverUrl,
      genre: tags.join(' • '),
      country: 'Short Drama',
      corner: totalEp > 0 ? '$totalEp EP' : 'Shorts',
      isShort: true,
      detailPath: (it['subjectSeoKey'] ?? '').toString(),
      source: 'vskit',
      uploadBy: 'ShortsTV',
      totalEpisodes: totalEp,
      isVskitServer: true,
      subjectType: 7,
    );
  }
}
