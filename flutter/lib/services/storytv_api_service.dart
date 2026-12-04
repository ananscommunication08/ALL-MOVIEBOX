import 'dart:convert';
import 'package:http/http.dart' as http;
import '../models/movie_models.dart';

class StoryTvApiService {
  StoryTvApiService._();

  static const String _baseUrl = 'https://elitemods-tv.onrender.com';
  static const String _authToken =
      'Bearer eyJhbGciOiJIUzI1NiJ9.eyJjcmVhdGVkRGF0ZSI6IkZyaSBKdW4gMTIgMDc6MDQ6MTAgVVRDIDIwMjYiLCJzZXNzaW9uSWQiOiIxNTI0MDExNDMiLCJkZXZpY2VJZCI6IjI4MDhkNDliN2UwOGI3MTYiLCJzdWIiOiIxMTYwMDQ2NDciLCJleHAiOjE3ODE1MDcwNTB9._GKqF_5WtYkgAIJVhkt3L27t9fvgLkFtfgaOLSPsrOA';

  static int activeLanguageId = 2;

  static Map<String, String> _headers() {
    final ts = (DateTime.now().millisecondsSinceEpoch ~/ 1000).toString();
    return {
      'Authorization': _authToken,
      'appVersion': '62',
      'os': 'Android 13 (API 33)',
      'deviceId': 'a6229bad5c179d51',
      'platform': '0',
      'iamsinu': 'iamsinu',
      'network_type': 'WIFI',
      'Accept': 'application/json',
      'Content-Type': 'application/json',
      'User-Agent': 'ktor-client',
      'ts': ts,
    };
  }

  static Future<List<StoryTvLanguage>> fetchLanguages() async {
    try {
      final resp = await http
          .get(Uri.parse('$_baseUrl/userservice/v1/languages'),
              headers: _headers())
          .timeout(const Duration(seconds: 12));
      if (resp.statusCode != 200 || resp.body.isEmpty) return [];
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return [];
      final data = root['data'];
      final langArr =
          data is Map<String, dynamic> ? data['languages'] : null;
      if (langArr is! List) return [];
      final list = <StoryTvLanguage>[];
      for (final item in langArr) {
        if (item is Map<String, dynamic>) {
          final id = item['langId'] is int ? item['langId'] as int : 0;
          final title = (item['title'] ?? '').toString();
          if (id > 0 && title.isNotEmpty) {
            list.add(
              StoryTvLanguage(
                langId: id,
                title: title,
                thumbnailUrl: (item['thumbnailUrl'] ?? '').toString(),
                isPreSelected: item['isPreSelected'] == true,
              ),
            );
          }
        }
      }
      return list;
    } catch (_) {
      return [];
    }
  }

  static Future<bool> selectLanguage(int langId) async {
    activeLanguageId = langId;
    try {
      final resp = await http
          .post(
            Uri.parse('$_baseUrl/userservice/v1/language/select?langId=$langId'),
            headers: _headers(),
            body: jsonEncode({'langId': langId}),
          )
          .timeout(const Duration(seconds: 10));
      return resp.statusCode >= 200 && resp.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  static Future<(List<MovieItem>, bool)> fetchExploreShows({
    int page = 0,
    int size = 30,
  }) async {
    if (page == 0 && activeLanguageId > 0) {
      await selectLanguage(activeLanguageId);
    }
    final url =
        '$_baseUrl/feedservice/v2/explore/shows?page=$page&size=$size&intCount=0';
    try {
      final resp = await http
          .get(Uri.parse(url), headers: _headers())
          .timeout(const Duration(seconds: 15));
      if (resp.statusCode != 200 || resp.body.isEmpty) {
        return (<MovieItem>[], false);
      }
      final root = jsonDecode(resp.body);
      if (root is! Map<String, dynamic>) return (<MovieItem>[], false);
      final data = root['data'];
      final contentArr =
          data is Map<String, dynamic> ? data['content'] : null;
      if (contentArr is! List) return (<MovieItem>[], false);

      final items = <MovieItem>[];
      for (var i = 0; i < contentArr.length; i++) {
        final wrapper = contentArr[i];
        if (wrapper is! Map<String, dynamic>) continue;
        final inner = wrapper['data'];
        if (inner is! Map<String, dynamic>) continue;
        final showInfo = inner['showInfo'];
        if (showInfo is! Map<String, dynamic>) continue;

        final showId = (showInfo['id'] ?? '').toString();
        final title = (showInfo['title'] ?? '').toString();
        if (showId.isEmpty && title.isEmpty) continue;

        final imageUrl = (showInfo['imageUrl'] ?? '').toString();
        final numEps = showInfo['numOfEpisodes'] is int
            ? showInfo['numOfEpisodes'] as int
            : 0;
        final meta = showInfo['metadata'];
        final genre =
            meta is Map<String, dynamic> ? (meta['genre'] ?? '').toString() : '';
        final tagsList = <String>[];
        if (meta is Map<String, dynamic> && meta['tags'] is List) {
          for (final t in meta['tags'] as List) {
            final clean = t.toString().trim();
            if (clean.isNotEmpty) tagsList.add(clean);
          }
        }
        final realTag = genre.isNotEmpty
            ? genre
            : (tagsList.isNotEmpty ? tagsList.first : 'Drama');

        items.add(
          MovieItem(
            id: showId.isNotEmpty ? showId : 'storytv_$i',
            title: title,
            description: tagsList.join(' • '),
            coverUrl: imageUrl,
            backdropUrl: imageUrl,
            genre: realTag,
            country: 'Story TV',
            corner: numEps > 0 ? '$numEps Eps' : realTag,
            isShort: true,
            detailPath: showId,
            source: 'storytv',
            uploadBy: 'StoryTV',
            totalEpisodes: numEps,
            isStoryTvServer: true,
            subjectType: 7,
          ),
        );
      }

      return (items, items.length >= size);
    } catch (_) {
      return (<MovieItem>[], false);
    }
  }
}
