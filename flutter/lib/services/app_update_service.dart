import 'dart:convert';
import 'package:http/http.dart' as http;

class AppUpdateInfo {
  const AppUpdateInfo({
    required this.hasUpdate,
    required this.currentVersion,
    required this.latestVersion,
    required this.downloadUrl,
    required this.fileName,
    required this.fileSize,
    required this.releaseNotes,
  });

  final bool hasUpdate;
  final String currentVersion;
  final String latestVersion;
  final String downloadUrl;
  final String fileName;
  final int fileSize;
  final String releaseNotes;
}

class AppUpdateService {
  AppUpdateService._();

  // Internal version baseline for update comparison only (never displayed in UI).
  static const String _currentVersion = '1.6';

  static const String githubReleaseApi =
      'https://api.github.com/repos/ananscommunication08/ALL-MOVIEBOX/releases/tags/release';

  static const String fallbackReleasePage =
      'https://github.com/ananscommunication08/ALL-MOVIEBOX/releases/tag/release';

  static List<int> parseVersionNumbers(String versionStr) {
    final clean = versionStr.replaceAll(RegExp(r'[^0-9.]'), '');
    if (clean.isEmpty) return const [0];
    final parts = clean
        .split('.')
        .map((p) => int.tryParse(p))
        .whereType<int>()
        .toList();
    return parts.isEmpty ? const [0] : parts;
  }

  static int compareVersions(String v1, String v2) {
    final v1Parts = parseVersionNumbers(v1);
    final v2Parts = parseVersionNumbers(v2);
    final maxLen = v1Parts.length > v2Parts.length ? v1Parts.length : v2Parts.length;
    for (var i = 0; i < maxLen; i++) {
      final p1 = i < v1Parts.length ? v1Parts[i] : 0;
      final p2 = i < v2Parts.length ? v2Parts[i] : 0;
      if (p1 != p2) return p1.compareTo(p2);
    }
    return 0;
  }

  static String? extractVersionFromText(String text) {
    final labeled = RegExp(
      r'(?:v|v-|v_|version)[-_ ]*([0-9]+(?:\.[0-9]+)+)',
      caseSensitive: false,
    ).firstMatch(text);
    if (labeled != null) return labeled.group(1);

    final fallback = RegExp(r'([0-9]+\.[0-9]+(?:\.[0-9]+)?)').firstMatch(text);
    return fallback?.group(1);
  }

  static Future<AppUpdateInfo> checkForUpdates() async {
    const noUpdate = AppUpdateInfo(
      hasUpdate: false,
      currentVersion: _currentVersion,
      latestVersion: _currentVersion,
      downloadUrl: '',
      fileName: '',
      fileSize: 0,
      releaseNotes: '',
    );

    try {
      final response = await http
          .get(
            Uri.parse(githubReleaseApi),
            headers: const {
              'User-Agent': 'MovieBoxFlutterApp',
              'Accept': 'application/vnd.github.v3+json',
            },
          )
          .timeout(const Duration(seconds: 15));

      if (response.statusCode < 200 || response.statusCode >= 300) {
        return noUpdate;
      }
      if (response.body.trim().isEmpty) return noUpdate;

      final decoded = jsonDecode(response.body);
      if (decoded is! Map<String, dynamic>) return noUpdate;

      final releaseNotes = (decoded['body'] ?? '').toString();
      final assetsRaw = decoded['assets'];
      if (assetsRaw is! List || assetsRaw.isEmpty) return noUpdate;

      var bestApkUrl = '';
      var bestFileName = '';
      var bestFileSize = 0;
      var bestVersion = _currentVersion;

      for (final assetRaw in assetsRaw) {
        if (assetRaw is! Map<String, dynamic>) continue;
        final name = (assetRaw['name'] ?? '').toString();
        final downloadUrl = (assetRaw['browser_download_url'] ?? '').toString();
        final sizeRaw = assetRaw['size'];
        final size = sizeRaw is int
            ? sizeRaw
            : (sizeRaw is num ? sizeRaw.toInt() : 0);

        if (name.toLowerCase().endsWith('.apk') && downloadUrl.isNotEmpty) {
          final extractedVer = extractVersionFromText(name) ?? '';
          if (extractedVer.isNotEmpty) {
            if (compareVersions(extractedVer, bestVersion) > 0) {
              bestVersion = extractedVer;
              bestApkUrl = downloadUrl;
              bestFileName = name;
              bestFileSize = size;
            }
          } else if (bestApkUrl.isEmpty) {
            bestApkUrl = downloadUrl;
            bestFileName = name;
            bestFileSize = size;
          }
        }
      }

      final hasUpdate = compareVersions(bestVersion, _currentVersion) > 0;
      return AppUpdateInfo(
        hasUpdate: hasUpdate,
        currentVersion: _currentVersion,
        latestVersion: bestVersion,
        downloadUrl: bestApkUrl,
        fileName: bestFileName,
        fileSize: bestFileSize,
        releaseNotes: releaseNotes,
      );
    } catch (_) {
      return noUpdate;
    }
  }
}
