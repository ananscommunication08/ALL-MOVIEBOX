import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';
import '../models/movie_models.dart';
import 'freereels_api_service.dart';
import 'jiosaavn_api_service.dart';
import 'kukutv_api_service.dart';
import 'lookr_api_service.dart';
import 'moviebox_api_service.dart';
import 'storytv_api_service.dart';

enum DownloadTaskStatus {
  queued,
  downloading,
  paused,
  completed,
  failed,
}

class DownloadEpisodeTarget {
  const DownloadEpisodeTarget({
    required this.seasonNumber,
    required this.episodeNumber,
    this.directUrl = '',
    this.headers = const {},
  });

  final int seasonNumber;
  final int episodeNumber;
  final String directUrl;
  final Map<String, String> headers;

  DownloadEpisodeTarget copyWith({
    String? directUrl,
    Map<String, String>? headers,
  }) {
    return DownloadEpisodeTarget(
      seasonNumber: seasonNumber,
      episodeNumber: episodeNumber,
      directUrl: directUrl ?? this.directUrl,
      headers: headers ?? this.headers,
    );
  }

  Map<String, dynamic> toJson() => {
        'seasonNumber': seasonNumber,
        'episodeNumber': episodeNumber,
        'directUrl': directUrl,
        'headers': headers,
      };

  factory DownloadEpisodeTarget.fromJson(Map<String, dynamic> json) {
    final rawHeaders = json['headers'];
    final hdrs = <String, String>{};
    if (rawHeaders is Map) {
      rawHeaders.forEach((k, v) {
        final key = k.toString().trim();
        final val = v.toString().trim();
        if (key.isNotEmpty && val.isNotEmpty) hdrs[key] = val;
      });
    }
    return DownloadEpisodeTarget(
      seasonNumber: (json['seasonNumber'] as num?)?.toInt() ?? 1,
      episodeNumber: (json['episodeNumber'] as num?)?.toInt() ?? 1,
      directUrl: (json['directUrl'] ?? '').toString(),
      headers: hdrs,
    );
  }
}

class DownloadTask {
  DownloadTask({
    required this.id,
    required this.title,
    required this.server,
    required this.subjectId,
    this.detailPath = '',
    this.resolution = '720p',
    this.posterUrl = '',
    this.directUrl = '',
    this.headers = const {},
    this.isSeries = false,
    this.isShort = false,
    this.allInOne = false,
    this.episodes = const [],
    this.totalBytes = 0,
    this.downloadedBytes = 0,
    this.completedEpisodes = 0,
    this.progress = 0.0,
    this.status = DownloadTaskStatus.queued,
    this.errorMessage = '',
    List<String>? savedFilePaths,
  }) : savedFilePaths = savedFilePaths ?? [];

  final String id;
  final String title;
  final AppServer server;
  final String subjectId;
  final String detailPath;
  final String resolution;
  final String posterUrl;
  final String directUrl;
  final Map<String, String> headers;
  final bool isSeries;
  final bool isShort;
  final bool allInOne;
  final List<DownloadEpisodeTarget> episodes;

  int totalBytes;
  int downloadedBytes;
  int completedEpisodes;
  double progress;
  DownloadTaskStatus status;
  String errorMessage;
  final List<String> savedFilePaths;

  bool get isMultiEpisode => isSeries && episodes.isNotEmpty;
  int get totalEpisodes => episodes.length;

  int get percent => (progress.clamp(0.0, 1.0) * 100).round();

  String get statusHeadline {
    switch (status) {
      case DownloadTaskStatus.queued:
        return 'Queued';
      case DownloadTaskStatus.downloading:
        if (isMultiEpisode && completedEpisodes > 0) {
          return 'Downloaded $completedEpisodes/$totalEpisodes episodes';
        }
        if (progress >= 0.945 &&
            totalBytes > 0 &&
            downloadedBytes >= (totalBytes * 0.99).round()) {
          return 'Finalizing video...';
        }
        return 'Downloading';
      case DownloadTaskStatus.paused:
        return 'Paused';
      case DownloadTaskStatus.completed:
        return isMultiEpisode
            ? 'Downloaded $totalEpisodes/$totalEpisodes episodes'
            : 'Downloaded';
      case DownloadTaskStatus.failed:
        return errorMessage.isNotEmpty ? errorMessage : 'Download failed';
    }
  }

  int get effectiveTotalBytes {
    if (totalBytes > 0) return totalBytes;
    if (downloadedBytes > 0) return downloadedBytes;
    if (status == DownloadTaskStatus.completed && savedFilePaths.isNotEmpty) {
      var sum = 0;
      for (final p in savedFilePaths) {
        try {
          final f = File(p);
          if (f.existsSync()) sum += f.lengthSync();
        } catch (_) {}
      }
      return sum;
    }
    return 0;
  }

  String get subStatsText {
    final total = effectiveTotalBytes;
    if (isMultiEpisode) {
      final base = '$completedEpisodes/$totalEpisodes episodes • $percent%';
      if (status == DownloadTaskStatus.completed) {
        return total > 0 ? '$base • ${formatBytes(total)}' : base;
      }
      if (downloadedBytes > 0 && total > downloadedBytes) {
        return '$base • ${formatBytes(downloadedBytes)} / ${formatBytes(total)}';
      }
      if (total > 0) {
        return '$base • ${formatBytes(total)}';
      }
      return base;
    }
    if (status == DownloadTaskStatus.downloading &&
        downloadedBytes > 0 &&
        totalBytes > downloadedBytes) {
      return '$percent% • ${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}';
    }
    final sizeLabel = total > 0 ? formatBytes(total) : resolution;
    return '$percent% • $sizeLabel';
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'serverId': server.id,
        'subjectId': subjectId,
        'detailPath': detailPath,
        'resolution': resolution,
        'posterUrl': posterUrl,
        'directUrl': directUrl,
        'headers': headers,
        'isSeries': isSeries,
        'isShort': isShort,
        'allInOne': allInOne,
        'episodes': episodes.map((e) => e.toJson()).toList(),
        'totalBytes': totalBytes,
        'downloadedBytes': downloadedBytes,
        'completedEpisodes': completedEpisodes,
        'progress': progress,
        'status': status.name,
        'errorMessage': errorMessage,
        'savedFilePaths': savedFilePaths,
      };

  factory DownloadTask.fromJson(Map<String, dynamic> json) {
    final srvId = (json['serverId'] ?? 'server1').toString();
    final srv = AppServer.values.firstWhere(
      (s) => s.id == srvId,
      orElse: () => AppServer.server1,
    );
    final rawStatus = (json['status'] ?? 'queued').toString();
    final st = DownloadTaskStatus.values.firstWhere(
      (e) => e.name == rawStatus,
      orElse: () => DownloadTaskStatus.queued,
    );
    final hdrRaw = json['headers'];
    final hdrs = <String, String>{};
    if (hdrRaw is Map) {
      hdrRaw.forEach((k, v) {
        hdrs[k.toString()] = v.toString();
      });
    }
    final epRaw = json['episodes'];
    final eps = <DownloadEpisodeTarget>[];
    if (epRaw is List) {
      for (final item in epRaw) {
        if (item is Map) {
          eps.add(
            DownloadEpisodeTarget.fromJson(Map<String, dynamic>.from(item)),
          );
        }
      }
    }
    final savedRaw = json['savedFilePaths'];
    final saved = <String>[];
    if (savedRaw is List) {
      for (final p in savedRaw) {
        final s = p.toString();
        if (s.isNotEmpty) saved.add(s);
      }
    }

    return DownloadTask(
      id: (json['id'] ?? '').toString(),
      title: (json['title'] ?? '').toString(),
      server: srv,
      subjectId: (json['subjectId'] ?? '').toString(),
      detailPath: (json['detailPath'] ?? '').toString(),
      resolution: (json['resolution'] ?? '720p').toString(),
      posterUrl: (json['posterUrl'] ?? '').toString(),
      directUrl: (json['directUrl'] ?? '').toString(),
      headers: hdrs,
      isSeries: json['isSeries'] == true,
      isShort: json['isShort'] == true,
      allInOne: json['allInOne'] == true,
      episodes: eps,
      totalBytes: (json['totalBytes'] as num?)?.toInt() ?? 0,
      downloadedBytes: (json['downloadedBytes'] as num?)?.toInt() ?? 0,
      completedEpisodes: (json['completedEpisodes'] as num?)?.toInt() ?? 0,
      progress: (json['progress'] as num?)?.toDouble() ?? 0.0,
      status: st,
      errorMessage: (json['errorMessage'] ?? '').toString(),
      savedFilePaths: saved,
    );
  }

  static String formatBytes(int bytes) {
    if (bytes <= 0) return '0 MB';
    const kb = 1024.0;
    const mb = kb * 1024.0;
    const gb = mb * 1024.0;
    if (bytes >= gb) {
      return '${(bytes / gb).toStringAsFixed(2)} GB';
    }
    if (bytes >= mb) {
      return '${(bytes / mb).toStringAsFixed(1)} MB';
    }
    return '${(bytes / kb).toStringAsFixed(0)} KB';
  }
}

class DownloadManager extends ChangeNotifier {
  DownloadManager._() {
    _channel.setMethodCallHandler(_handleNativeCall);
  }

  static final DownloadManager instance = DownloadManager._();
  static const MethodChannel _channel =
      MethodChannel('com.aistudio.moviebox.clay/download_service');

  final List<DownloadTask> _tasks = [];
  final Set<String> _cancelledIds = {};
  final Map<String, HttpClient> _activeClients = {};
  bool _loaded = false;
  bool _nativeAvailable = false;

  List<DownloadTask> get tasks => List.unmodifiable(_tasks);

  Future<void> ensureLoaded() async {
    if (_loaded) return;
    _loaded = true;
    try {
      final list = await _channel.invokeMethod<List<dynamic>>('getTasks');
      _nativeAvailable = true;
      if (list != null) {
        _applyNativeTaskList(list);
        return;
      }
    } on MissingPluginException {
      _nativeAvailable = false;
    } catch (_) {}

    await _loadFromFallbackDisk();
  }

  Future<dynamic> _handleNativeCall(MethodCall call) async {
    if (call.method == 'onTasksChanged' && call.arguments is List) {
      _nativeAvailable = true;
      _applyNativeTaskList(call.arguments as List<dynamic>);
    }
    return null;
  }

  void _applyNativeTaskList(List<dynamic> rawList) {
    final parsed = <DownloadTask>[];
    for (final item in rawList) {
      if (item is Map) {
        parsed.add(DownloadTask.fromJson(Map<String, dynamic>.from(item)));
      }
    }
    _tasks
      ..clear()
      ..addAll(parsed);
    notifyListeners();
  }

  Future<Directory> _resolveStorageRoot() async {
    try {
      final dir = await getApplicationSupportDirectory();
      if (!await dir.exists()) await dir.create(recursive: true);
      return dir;
    } catch (_) {
      return Directory.systemTemp;
    }
  }

  Future<void> _loadFromFallbackDisk() async {
    try {
      final root = await _resolveStorageRoot();
      final idxFile = File('${root.path}/moviebox_downloads_index.json');
      if (!await idxFile.exists()) return;
      final raw = await idxFile.readAsString();
      final arr = jsonDecode(raw);
      if (arr is! List) return;
      _tasks.clear();
      for (final item in arr) {
        if (item is Map<String, dynamic>) {
          final task = DownloadTask.fromJson(item);
          if (task.status == DownloadTaskStatus.downloading ||
              task.status == DownloadTaskStatus.queued) {
            task.status = DownloadTaskStatus.paused;
          }
          _tasks.add(task);
        }
      }
      notifyListeners();
    } catch (_) {}
  }

  Future<void> _saveToFallbackDisk() async {
    if (_nativeAvailable) return;
    try {
      final root = await _resolveStorageRoot();
      final idxFile = File('${root.path}/moviebox_downloads_index.json');
      final encoded = jsonEncode(_tasks.map((t) => t.toJson()).toList());
      await idxFile.writeAsString(encoded);
    } catch (_) {}
  }

  @visibleForTesting
  void addTaskForTest(DownloadTask task) {
    _tasks.insert(0, task);
    notifyListeners();
  }

  @visibleForTesting
  void clearForTest() {
    for (final client in _activeClients.values) {
      client.close(force: true);
    }
    _activeClients.clear();
    _cancelledIds.clear();
    _tasks.clear();
    notifyListeners();
  }

  static String _sanitizeRemoteUrl(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return '';
    final lower = trimmed.toLowerCase();
    if (lower.startsWith('http://127.0.0.1') ||
        lower.startsWith('http://localhost')) {
      return '';
    }
    return trimmed;
  }

  static bool _isDashUrl(String raw) {
    final lower = raw.trim().toLowerCase();
    return lower.contains('.mpd') ||
        lower.contains('/dash/') ||
        lower.contains('format=dash');
  }

  Future<void> enqueueMovieDownload({
    required String title,
    required AppServer server,
    required String subjectId,
    String detailPath = '',
    required MovieStream stream,
    bool isShort = false,
    String posterUrl = '',
    Map<String, String> headers = const {},
  }) async {
    await ensureLoaded();
    final id = 'dl_${DateTime.now().microsecondsSinceEpoch}';
    final cleanTitle = '$title • ${stream.displayLabel}';
    var resolvedStreamUrl = _sanitizeRemoteUrl(stream.effectiveDownloadUrl);
    var resolvedBytes = stream.size;
    final shortFlag = isShort ||
        server == AppServer.server4 ||
        server == AppServer.server5 ||
        server == AppServer.server7;

    final seedTask = DownloadTask(
      id: id,
      title: cleanTitle,
      server: server,
      subjectId: subjectId,
      detailPath: detailPath,
      resolution: stream.displayLabel,
      posterUrl: posterUrl,
      directUrl: resolvedStreamUrl,
      headers: headers,
      isSeries: false,
      isShort: shortFlag,
      totalBytes: resolvedBytes,
      status: DownloadTaskStatus.downloading,
    );
    _tasks.insert(0, seedTask);
    notifyListeners();

    var resolvedStreamHeaders = <String, String>{...stream.headers};
    if (resolvedStreamUrl.isEmpty || _isDashUrl(resolvedStreamUrl)) {
      final resolved = await _resolveMovieDownloadStream(seedTask);
      if (resolved != null) {
        final candidateUrl = _sanitizeRemoteUrl(resolved.effectiveDownloadUrl);
        if (candidateUrl.isNotEmpty &&
            (resolvedStreamUrl.isEmpty || !_isDashUrl(candidateUrl))) {
          resolvedStreamUrl = candidateUrl;
          if (resolved.headers.isNotEmpty) {
            resolvedStreamHeaders = {
              ...resolvedStreamHeaders,
              ...resolved.headers,
            };
          }
          if (resolved.size > 0 && resolvedBytes == 0) {
            resolvedBytes = resolved.size;
          }
        }
      }
    }

    final mergedHeaders = MovieBoxApiService.sanitizePlaybackHeaders(
      resolvedStreamUrl,
      headers.isNotEmpty ? headers : _effectiveHeaders(seedTask),
      streamHeaders: resolvedStreamHeaders,
    );

    final finalTask = DownloadTask(
      id: id,
      title: cleanTitle,
      server: server,
      subjectId: subjectId,
      detailPath: detailPath,
      resolution: stream.displayLabel,
      posterUrl: posterUrl,
      directUrl: resolvedStreamUrl,
      headers: mergedHeaders,
      isSeries: false,
      isShort: shortFlag,
      totalBytes: resolvedBytes,
      status: DownloadTaskStatus.downloading,
    );
    final idx = _tasks.indexWhere((t) => t.id == id);
    if (idx >= 0) _tasks[idx] = finalTask;
    notifyListeners();

    if (await _tryNativeEnqueue(finalTask)) return;
    unawaited(_saveToFallbackDisk());
    unawaited(_runTask(finalTask));
  }

  Future<void> enqueueAudioDownload(SaavnSongTrack track) async {
    await ensureLoaded();
    var streamUrl = track.streamUrl;
    if (streamUrl.isEmpty && track.encryptedMediaUrl.isNotEmpty) {
      streamUrl =
          JioSaavnApiService.decryptMediaUrl(track.encryptedMediaUrl) ?? '';
    }
    final id = 'dl_${DateTime.now().microsecondsSinceEpoch}';
    final label = track.artist.isNotEmpty
        ? '${track.title} - ${track.artist} • 320kbps'
        : '${track.title} • 320kbps';
    final task = DownloadTask(
      id: id,
      title: label,
      server: AppServer.server6,
      subjectId: track.id,
      resolution: '320kbps',
      posterUrl: track.imageUrl,
      directUrl: streamUrl,
      isSeries: false,
      status: DownloadTaskStatus.downloading,
    );
    _tasks.insert(0, task);
    notifyListeners();

    if (task.directUrl.isEmpty && task.subjectId.isNotEmpty) {
      final fetched = await JioSaavnApiService.getSongDetails(task.subjectId);
      if (fetched != null && fetched.streamUrl.isNotEmpty) {
        streamUrl = fetched.streamUrl;
      }
    }

    final readyTask = DownloadTask(
      id: id,
      title: label,
      server: AppServer.server6,
      subjectId: track.id,
      resolution: '320kbps',
      posterUrl: track.imageUrl,
      directUrl: streamUrl,
      isSeries: false,
      status: DownloadTaskStatus.downloading,
    );
    final idx = _tasks.indexWhere((t) => t.id == id);
    if (idx >= 0) _tasks[idx] = readyTask;
    notifyListeners();

    if (await _tryNativeEnqueue(readyTask)) return;
    unawaited(_saveToFallbackDisk());
    unawaited(_runTask(readyTask));
  }

  Future<void> enqueueEpisodesDownload({
    required String title,
    required AppServer server,
    required String subjectId,
    String detailPath = '',
    required String resolution,
    required List<DownloadEpisodeTarget> episodes,
    bool isShort = false,
    bool allInOne = false,
    String posterUrl = '',
    Map<String, String> headers = const {},
  }) async {
    if (episodes.isEmpty) return;
    await ensureLoaded();
    final id = 'dl_${DateTime.now().microsecondsSinceEpoch}';
    final cleanTitle = '$title • ${episodes.length} episodes';
    final mutableEps = episodes
        .map((e) => e.copyWith(directUrl: _sanitizeRemoteUrl(e.directUrl)))
        .toList();
    final shortFlag = isShort ||
        server == AppServer.server4 ||
        server == AppServer.server5 ||
        server == AppServer.server7;
    final task = DownloadTask(
      id: id,
      title: cleanTitle,
      server: server,
      subjectId: subjectId,
      detailPath: detailPath,
      resolution: resolution,
      posterUrl: posterUrl,
      headers: headers.isNotEmpty
          ? headers
          : _effectiveHeadersForServer(server),
      isSeries: true,
      isShort: shortFlag,
      allInOne: allInOne,
      episodes: mutableEps,
      status: DownloadTaskStatus.downloading,
    );
    _tasks.insert(0, task);
    notifyListeners();

    final sentNative = await _tryNativeEnqueue(task);
    if (sentNative) {
      // Concurrently pre-resolve any missing episode URLs in fast batches and stream them to native service
      unawaited(_preResolveMissingEpisodesForNative(task));
      return;
    }
    unawaited(_saveToFallbackDisk());
    unawaited(_runTask(task));
  }

  Future<void> _preResolveMissingEpisodesForNative(DownloadTask task) async {
    final missingIndices = <int>[];
    for (var i = 0; i < task.episodes.length; i++) {
      final u = _sanitizeRemoteUrl(task.episodes[i].directUrl);
      if (u.isEmpty) {
        missingIndices.add(i);
      }
    }
    if (missingIndices.isEmpty) return;

    List<DramaEpisodeItem>? cachedFreeReelsEps;
    List<DramaEpisodeItem>? cachedStoryTvList;
    if (task.server == AppServer.server5) {
      cachedFreeReelsEps =
          await FreeReelsApiService.fetchEpisodes(task.subjectId);
    } else if (task.server == AppServer.server4) {
      final (_, list) = await StoryTvApiService.fetchEpisodeList(task.subjectId);
      cachedStoryTvList = list;
    }

    const batchSize = 5;
    for (var offset = 0; offset < missingIndices.length; offset += batchSize) {
      if (_cancelledIds.contains(task.id)) return;
      final batch = missingIndices.skip(offset).take(batchSize).toList();
      final updatedBatch = <DownloadEpisodeTarget>[];
      await Future.wait(
        batch.map((idx) async {
          final target = task.episodes[idx];
          final resolvedStream = await _resolveEpisodeDownloadStream(
            task: task,
            season: target.seasonNumber,
            episode: target.episodeNumber,
            cachedFreeReelsEpisodes: cachedFreeReelsEps,
            cachedStoryTvEpisodes: cachedStoryTvList,
          );
          final safeUrl =
              _sanitizeRemoteUrl(resolvedStream?.effectiveDownloadUrl ?? '');
          if (safeUrl.isNotEmpty) {
            final sanitizedHdrs = MovieBoxApiService.sanitizePlaybackHeaders(
              safeUrl,
              _effectiveHeaders(task),
              streamHeaders: resolvedStream?.headers ?? target.headers,
            );
            final resolved = target.copyWith(
              directUrl: safeUrl,
              headers: sanitizedHdrs,
            );
            task.episodes[idx] = resolved;
            updatedBatch.add(resolved);
          } else {
            updatedBatch.add(target.copyWith(directUrl: '__UNAVAILABLE__'));
          }
        }),
      );
      if (updatedBatch.isNotEmpty) {
        try {
          await _channel.invokeMethod<bool>('updateEpisodeUrls', {
            'taskId': task.id,
            'episodesJson':
                jsonEncode(updatedBatch.map((e) => e.toJson()).toList()),
          });
        } catch (_) {}
      }
    }
  }

  Future<bool> _tryNativeEnqueue(DownloadTask task) async {
    try {
      await _channel.invokeMethod<bool>('enqueueTask', {
        'taskJson': jsonEncode(task.toJson()),
      });
      _nativeAvailable = true;
      return true;
    } on MissingPluginException {
      _nativeAvailable = false;
      return false;
    } catch (_) {
      return false;
    }
  }

  void pauseTask(String taskId) {
    final task = _tasks.where((t) => t.id == taskId).firstOrNull;
    if (task != null) {
      task.status = DownloadTaskStatus.paused;
      notifyListeners();
    }
    _cancelledIds.add(taskId);
    _activeClients.remove(taskId)?.close(force: true);
    if (_nativeAvailable) {
      unawaited(
        _channel.invokeMethod<bool>('pauseTask', {'taskId': taskId}),
      );
    } else {
      unawaited(_saveToFallbackDisk());
    }
  }

  void resumeTask(String taskId) {
    _cancelledIds.remove(taskId);
    final task = _tasks.where((t) => t.id == taskId).firstOrNull;
    if (task != null) {
      task.status = DownloadTaskStatus.downloading;
      task.errorMessage = '';
      notifyListeners();
    }
    if (_nativeAvailable) {
      unawaited(
        _channel.invokeMethod<bool>('resumeTask', {'taskId': taskId}),
      );
    } else if (task != null) {
      unawaited(_saveToFallbackDisk());
      unawaited(_runTask(task));
    }
  }

  void removeTask(String taskId) {
    _cancelledIds.add(taskId);
    _activeClients.remove(taskId)?.close(force: true);
    final removed = _tasks.where((t) => t.id == taskId).firstOrNull;
    _tasks.removeWhere((t) => t.id == taskId);
    notifyListeners();
    if (_nativeAvailable) {
      unawaited(
        _channel.invokeMethod<bool>('removeTask', {'taskId': taskId}),
      );
    } else {
      if (removed != null) {
        for (final path in removed.savedFilePaths) {
          try {
            final f = File(path);
            if (f.existsSync()) f.deleteSync();
          } catch (_) {}
        }
      }
      unawaited(_saveToFallbackDisk());
    }
  }

  Future<Directory> _resolveDownloadDirectory() async {
    final root = await _resolveStorageRoot();
    final dir = Directory('${root.path}/moviebox_downloads');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return dir;
  }

  Future<void> _runTask(DownloadTask task) async {
    _cancelledIds.remove(task.id);
    try {
      final dir = await _resolveDownloadDirectory();
      if (!task.isMultiEpisode) {
        var movieUrl = _sanitizeRemoteUrl(task.directUrl);
        var movieHeaders = <String, String>{...task.headers};
        if (movieUrl.isEmpty || _isDashUrl(movieUrl)) {
          final resolved = await _resolveMovieDownloadStream(task);
          final candidateUrl =
              _sanitizeRemoteUrl(resolved?.effectiveDownloadUrl ?? '');
          if (candidateUrl.isNotEmpty) {
            movieUrl = candidateUrl;
            movieHeaders = {...movieHeaders, ...?resolved?.headers};
          }
          if (resolved != null && resolved.size > 0 && task.totalBytes == 0) {
            task.totalBytes = resolved.size;
          }
        }
        if (movieUrl.isEmpty || _isDashUrl(movieUrl)) {
          throw Exception('Stream unavailable');
        }
        final rawSafeName =
            task.title.replaceAll(RegExp(r'[^a-zA-Z0-9._-]'), '_');
        final safeName = rawSafeName.length > 80
            ? rawSafeName.substring(0, 80)
            : rawSafeName;
        final ext = task.server == AppServer.server6 ? 'm4a' : 'mp4';
        final outFile = File('${dir.path}/${task.id}_$safeName.$ext');
        await _downloadSingleUrl(
          task: task,
          url: movieUrl,
          extraHeaders: movieHeaders,
          targetFile: outFile,
          onFractionProgress: (frac) {
            task.progress = frac;
            notifyListeners();
          },
        );
        if (_cancelledIds.contains(task.id)) return;
        if (!task.savedFilePaths.contains(outFile.path)) {
          task.savedFilePaths.add(outFile.path);
        }
        task.progress = 1.0;
        task.status = DownloadTaskStatus.completed;
        unawaited(_saveToFallbackDisk());
        notifyListeners();
        return;
      }

      List<DramaEpisodeItem>? cachedFreeReelsEps;
      List<DramaEpisodeItem>? cachedStoryTvList;
      if (task.server == AppServer.server5) {
        cachedFreeReelsEps =
            await FreeReelsApiService.fetchEpisodes(task.subjectId);
      } else if (task.server == AppServer.server4) {
        final (_, list) =
            await StoryTvApiService.fetchEpisodeList(task.subjectId);
        cachedStoryTvList = list;
      }

      final totalEps = task.episodes.length;
      final startIdx = task.completedEpisodes.clamp(0, totalEps);
      var accumulatedBytes = 0;
      for (final prevPath in task.savedFilePaths) {
        try {
          final f = File(prevPath);
          if (f.existsSync()) accumulatedBytes += f.lengthSync();
        } catch (_) {}
      }
      for (var i = startIdx; i < totalEps; i++) {
        if (_cancelledIds.contains(task.id)) return;
        final target = task.episodes[i];
        var streamUrl = _sanitizeRemoteUrl(target.directUrl);
        var streamHeaders = <String, String>{...target.headers};
        if (streamUrl.isEmpty || _isDashUrl(streamUrl)) {
          final resolvedStream = await _resolveEpisodeDownloadStream(
            task: task,
            season: target.seasonNumber,
            episode: target.episodeNumber,
            cachedFreeReelsEpisodes: cachedFreeReelsEps,
            cachedStoryTvEpisodes: cachedStoryTvList,
          );
          final candidateUrl =
              _sanitizeRemoteUrl(resolvedStream?.effectiveDownloadUrl ?? '');
          if (candidateUrl.isNotEmpty) {
            streamUrl = candidateUrl;
            streamHeaders = {...streamHeaders, ...?resolvedStream?.headers};
          }
        }
        if (streamUrl.isEmpty || _isDashUrl(streamUrl)) {
          throw Exception(
              'Stream unavailable for Episode ${target.episodeNumber}');
        }

        final safeBase = task.id;
        final outFile = task.allInOne
            ? File('${dir.path}/${safeBase}_all_in_one.mp4')
            : File(
                '${dir.path}/${safeBase}_S${target.seasonNumber}E${target.episodeNumber}.mp4',
              );

        final epBytes = await _downloadSingleUrl(
          task: task,
          url: streamUrl,
          extraHeaders: streamHeaders,
          targetFile: outFile,
          append: task.allInOne && i > 0,
          baseBytes: accumulatedBytes,
          completedEpIndex: i,
          totalEpisodesCount: totalEps,
          onFractionProgress: (epFrac) {
            task.progress = ((i + epFrac) / totalEps).clamp(0.0, 1.0);
            notifyListeners();
          },
        );
        accumulatedBytes += epBytes;
        task.downloadedBytes = accumulatedBytes;

        if (_cancelledIds.contains(task.id)) return;
        if (!task.savedFilePaths.contains(outFile.path)) {
          task.savedFilePaths.add(outFile.path);
        }
        task.completedEpisodes = i + 1;
        task.progress = (task.completedEpisodes / totalEps).clamp(0.0, 1.0);
        if (i == totalEps - 1) {
          task.totalBytes = accumulatedBytes;
        }
        unawaited(_saveToFallbackDisk());
        notifyListeners();
      }

      task.status = DownloadTaskStatus.completed;
      task.progress = 1.0;
      if (accumulatedBytes > 0) {
        task.downloadedBytes = accumulatedBytes;
        task.totalBytes = accumulatedBytes;
      }
      unawaited(_saveToFallbackDisk());
      notifyListeners();
    } catch (e) {
      if (_cancelledIds.contains(task.id)) return;
      task.status = DownloadTaskStatus.failed;
      final msg = e.toString().replaceFirst('Exception: ', '').trim();
      task.errorMessage =
          msg.isNotEmpty && msg.length <= 72 ? msg : 'Download failed';
      unawaited(_saveToFallbackDisk());
      notifyListeners();
    }
  }

  MovieStream? _pickBestMatchingStream(
    List<MovieStream> streams,
    String resolutionLabel,
  ) {
    if (streams.isEmpty) return null;
    final lower = resolutionLabel.trim().toLowerCase();
    final preferHighest = lower.isEmpty ||
        lower == 'auto' ||
        lower == 'best' ||
        lower == 'highest';
    final targetDigits = MovieStream.normalizeResolutionDigits(resolutionLabel);
    final desiredRes = int.tryParse(targetDigits) ?? 1080;
    final sorted = List<MovieStream>.of(streams)
      ..sort((a, b) {
        final aDash = _isDashUrl(a.effectiveDownloadUrl) ||
            a.format.toUpperCase() == 'DASH';
        final bDash = _isDashUrl(b.effectiveDownloadUrl) ||
            b.format.toUpperCase() == 'DASH';
        if (aDash != bDash) return aDash ? 1 : -1;
        if (preferHighest) {
          final resCmp = b.numericResolution.compareTo(a.numericResolution);
          if (resCmp != 0) return resCmp;
          final aHls = a.effectiveDownloadUrl.toLowerCase().contains('.m3u8');
          final bHls = b.effectiveDownloadUrl.toLowerCase().contains('.m3u8');
          if (aHls != bHls) return aHls ? 1 : -1;
          return b.bandwidth.compareTo(a.bandwidth);
        }
        final diffA = (a.numericResolution - desiredRes).abs();
        final diffB = (b.numericResolution - desiredRes).abs();
        if (diffA != diffB) return diffA.compareTo(diffB);
        final aHls = a.effectiveDownloadUrl.toLowerCase().contains('.m3u8');
        final bHls = b.effectiveDownloadUrl.toLowerCase().contains('.m3u8');
        if (aHls != bHls) return aHls ? 1 : -1;
        return b.numericResolution.compareTo(a.numericResolution);
      });
    return sorted.first;
  }

  Future<MovieStream?> _resolveMovieDownloadStream(DownloadTask task) async {
    List<MovieStream> streams = [];
    if (task.server == AppServer.server3) {
      streams = await LookrApiService.fetchStreams(
        subjectId: task.subjectId,
        detailPath: task.detailPath,
        se: 0,
        ep: 0,
      );
    } else if (task.server == AppServer.server6) {
      final details = await JioSaavnApiService.getSongDetails(task.subjectId);
      if (details != null && details.streamUrl.isNotEmpty) {
        return MovieStream(
          id: details.id,
          resolution: '320kbps',
          format: 'M4A',
          url: details.streamUrl,
        );
      }
      return null;
    } else {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: task.subjectId,
        detailPath: task.detailPath,
        isShort: false,
        season: 0,
        episode: 0,
      );
      streams = res.streams;
    }
    return _pickBestMatchingStream(streams, task.resolution);
  }

  Future<MovieStream?> _resolveEpisodeDownloadStream({
    required DownloadTask task,
    required int season,
    required int episode,
    List<DramaEpisodeItem>? cachedFreeReelsEpisodes,
    List<DramaEpisodeItem>? cachedStoryTvEpisodes,
  }) async {
    List<MovieStream> streams = [];
    if (task.server == AppServer.server3) {
      streams = await LookrApiService.fetchStreams(
        subjectId: task.subjectId,
        detailPath: task.detailPath,
        se: season,
        ep: episode,
      );
    } else if (task.server == AppServer.server4) {
      var rawUrl = await StoryTvApiService.fetchEpisodeStream(
        task.subjectId,
        episode,
        forceRefresh: true,
      );
      if ((rawUrl == null || rawUrl.isEmpty) && cachedStoryTvEpisodes != null) {
        final fromCached = cachedStoryTvEpisodes
            .where((e) => e.index == episode && e.url.isNotEmpty)
            .firstOrNull;
        rawUrl = fromCached?.url;
      }
      if (rawUrl != null && rawUrl.isNotEmpty) {
        final hls = await StoryTvApiService.fetchHlsStreamQualities(
          rawUrl,
          useLocalAudioProxy: false,
        );
        if (hls.isNotEmpty) {
          streams = hls;
        } else {
          final safe = _sanitizeRemoteUrl(rawUrl);
          if (safe.isEmpty) return null;
          return MovieStream(
            id: 'story_$episode',
            resolution: task.resolution,
            format: safe.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
            url: safe,
          );
        }
      }
    } else if (task.server == AppServer.server5) {
      final eps = cachedFreeReelsEpisodes ??
          await FreeReelsApiService.fetchEpisodes(task.subjectId);
      final ep = eps.where((e) => e.index == episode).firstOrNull;
      if (ep != null) {
        final expanded = await FreeReelsApiService.expandEpisodeQualities(
          ep,
          useLocalAudioProxy: false,
        );
        if (expanded.isNotEmpty) {
          streams = expanded;
        } else if (ep.qualities.isNotEmpty) {
          streams = ep.qualities;
        } else if (ep.url.isNotEmpty) {
          final safe = _sanitizeRemoteUrl(ep.url);
          if (safe.isEmpty) return null;
          return MovieStream(
            id: 'freereels_$episode',
            resolution: task.resolution,
            format: safe.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
            url: safe,
          );
        }
      }
    } else if (task.server == AppServer.server7) {
      final slug =
          task.detailPath.isNotEmpty ? task.detailPath : task.subjectId;
      final rawUrl = await KukuTvApiService.fetchEpisodeStream(slug, episode);
      if (rawUrl != null && rawUrl.isNotEmpty) {
        final hls = await KukuTvApiService.fetchHlsStreamQualities(rawUrl);
        if (hls.isNotEmpty) {
          streams = hls;
        } else {
          final safe = _sanitizeRemoteUrl(rawUrl);
          if (safe.isEmpty) return null;
          return MovieStream(
            id: 'kukutv_$episode',
            resolution: task.resolution,
            format: safe.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
            url: safe,
          );
        }
      }
    } else {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: task.subjectId,
        detailPath: task.detailPath,
        isShort: task.isShort,
        season: season,
        episode: episode,
      );
      streams = res.streams;
    }

    return _pickBestMatchingStream(streams, task.resolution);
  }

  Map<String, String> _effectiveHeadersForServer(AppServer server) {
    return switch (server) {
      AppServer.server1 => MovieBoxApiService.streamPlaybackHeaders,
      AppServer.server3 => LookrApiService.videoHeaders,
      AppServer.server4 => const {
          'User-Agent': 'okhttp/4.12.0',
          'Accept': '*/*',
        },
      AppServer.server5 => const {
          'User-Agent': 'okhttp/4.12.0',
          'Accept': '*/*',
        },
      AppServer.server7 => KukuTvApiService.streamHeaders,
      _ => const {},
    };
  }

  Map<String, String> _effectiveHeaders(DownloadTask task) {
    if (task.headers.isNotEmpty) return task.headers;
    return _effectiveHeadersForServer(task.server);
  }

  Future<int> _downloadSingleUrl({
    required DownloadTask task,
    required String url,
    required File targetFile,
    required ValueChanged<double> onFractionProgress,
    Map<String, String> extraHeaders = const {},
    bool append = false,
    int baseBytes = 0,
    int completedEpIndex = 0,
    int totalEpisodesCount = 1,
  }) async {
    final safeUrl = _sanitizeRemoteUrl(url);
    if (safeUrl.isEmpty || _isDashUrl(safeUrl)) {
      throw const HttpException('Direct downloadable stream unavailable');
    }
    final uri = Uri.parse(safeUrl);
    final client = HttpClient();
    _activeClients[task.id] = client;
    IOSink? sink;

    try {
      if (safeUrl.toLowerCase().contains('m3u8')) {
        return await _downloadHlsAsMp4(
          client: client,
          task: task,
          playlistUri: uri,
          extraHeaders: extraHeaders,
          targetFile: targetFile,
          append: append,
          baseBytes: baseBytes,
          completedEpIndex: completedEpIndex,
          totalEpisodesCount: totalEpisodesCount,
          onFractionProgress: onFractionProgress,
        );
      }

      var currentUri = uri;
      HttpClientResponse? resp;
      for (var hop = 0; hop < 6; hop++) {
        final req = await client.getUrl(currentUri);
        req.followRedirects = false;
        MovieBoxApiService.sanitizePlaybackHeaders(
          currentUri.toString(),
          _effectiveHeaders(task),
          streamHeaders: extraHeaders,
        ).forEach((k, v) => req.headers.set(k, v));
        final candidate = await req.close();
        final code = candidate.statusCode;
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          final loc = candidate.headers.value(HttpHeaders.locationHeader);
          await candidate.drain<void>();
          if (loc == null || loc.trim().isEmpty) {
            throw HttpException('Redirect without Location (HTTP $code)');
          }
          currentUri = currentUri.resolve(loc.trim());
          continue;
        }
        resp = candidate;
        break;
      }
      if (resp == null || resp.statusCode < 200 || resp.statusCode >= 400) {
        final status = resp?.statusCode ?? 0;
        await resp?.drain<void>();
        throw HttpException('HTTP $status');
      }
      final contentType = resp.headers.contentType?.mimeType.toLowerCase() ?? '';
      if (contentType.contains('dash+xml') || contentType.contains('text/html')) {
        await resp.drain<void>();
        throw HttpException('Unsupported content-type: $contentType');
      }
      if (contentType.contains('mpegurl') || contentType.contains('m3u')) {
        await resp.drain<void>();
        return await _downloadHlsAsMp4(
          client: client,
          task: task,
          playlistUri: currentUri,
          extraHeaders: extraHeaders,
          targetFile: targetFile,
          append: append,
          baseBytes: baseBytes,
          completedEpIndex: completedEpIndex,
          totalEpisodesCount: totalEpisodesCount,
          onFractionProgress: onFractionProgress,
        );
      }

      final totalLen = resp.contentLength > 0 ? resp.contentLength : 0;
      if (totalLen > 0) {
        if (!task.isMultiEpisode || totalEpisodesCount <= 1) {
          task.totalBytes = totalLen;
        } else {
          final remaining = (totalEpisodesCount - completedEpIndex - 1).clamp(0, 9999);
          final avg = completedEpIndex > 0 ? (baseBytes ~/ completedEpIndex) : totalLen;
          task.totalBytes = baseBytes + totalLen + (avg * remaining);
        }
      }

      sink = targetFile.openWrite(
        mode: append ? FileMode.append : FileMode.write,
      );

      var received = 0;
      var lastNotifyMs = 0;

      await for (final chunk in resp) {
        if (_cancelledIds.contains(task.id)) break;
        sink.add(chunk);
        received += chunk.length;
        task.downloadedBytes = baseBytes + received;
        final now = DateTime.now().millisecondsSinceEpoch;
        if (now - lastNotifyMs >= 200) {
          lastNotifyMs = now;
          if (totalLen > 0) {
            onFractionProgress((received / totalLen).clamp(0.0, 0.99));
          } else {
            onFractionProgress(0.25);
          }
        }
      }
      await sink.flush();
      await sink.close();
      sink = null;
      return received;
    } finally {
      await sink?.close();
      _activeClients.remove(task.id);
      client.close();
    }
  }

  Future<String> _fetchHlsPlaylistBody(
    HttpClient client,
    Uri uri,
    Map<String, String> headers,
  ) async {
    Object? lastErr;
    for (var attempt = 0; attempt < 3; attempt++) {
      try {
        final req = await client.getUrl(uri);
        headers.forEach((k, v) => req.headers.set(k, v));
        final resp = await req.close().timeout(const Duration(seconds: 12));
        if (resp.statusCode < 200 || resp.statusCode >= 400) {
          await resp.drain<void>();
          throw HttpException('HTTP ${resp.statusCode}');
        }
        return await utf8.decodeStream(resp).timeout(const Duration(seconds: 12));
      } catch (e) {
        lastErr = e;
        if (attempt < 2) {
          await Future<void>.delayed(const Duration(milliseconds: 300));
        }
      }
    }
    throw lastErr ?? const HttpException('Failed to load playlist');
  }

  Future<int> _downloadHlsAsMp4({
    required HttpClient client,
    required DownloadTask task,
    required Uri playlistUri,
    required File targetFile,
    required bool append,
    required ValueChanged<double> onFractionProgress,
    Map<String, String> extraHeaders = const {},
    int baseBytes = 0,
    int completedEpIndex = 0,
    int totalEpisodesCount = 1,
  }) async {
    final headers = MovieBoxApiService.sanitizePlaybackHeaders(
      playlistUri.toString(),
      _effectiveHeaders(task),
      streamHeaders: extraHeaders,
    );
    var activeUri = playlistUri;
    var body = await _fetchHlsPlaylistBody(client, activeUri, headers);
    var selectedBw = 0;

    if (body.contains('#EXT-X-STREAM-INF')) {
      final lowerRes = task.resolution.trim().toLowerCase();
      final preferHighest = lowerRes.isEmpty ||
          lowerRes == 'auto' ||
          lowerRes == 'best' ||
          lowerRes == 'highest';
      final targetRes = int.tryParse(
            MovieStream.normalizeResolutionDigits(task.resolution),
          ) ??
          1080;
      Uri? bestUri;
      var bestScore = preferHighest ? -1 : (1 << 30);
      var bestBw = 0;
      var curRes = 0;
      var curBw = 0;

      for (final rawLine in body.split('\n')) {
        final line = rawLine.trim();
        if (line.startsWith('#EXT-X-STREAM-INF:')) {
          final resM = RegExp(r'RESOLUTION=(\d+)[xX×](\d+)').firstMatch(line);
          if (resM != null) {
            curRes = int.tryParse(
                  MovieStream.normalizeResolutionDigits(
                    '${resM.group(1)}x${resM.group(2)}',
                  ),
                ) ??
                0;
          } else {
            final nameM = RegExp(r'NAME="([^"]+)"', caseSensitive: false)
                .firstMatch(line);
            curRes = nameM != null
                ? (int.tryParse(
                      MovieStream.normalizeResolutionDigits(
                        nameM.group(1) ?? '',
                      ),
                    ) ??
                    0)
                : 0;
          }
          final bwM = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
          curBw = int.tryParse(bwM?.group(1) ?? '') ?? 0;
          if (curRes == 0 && curBw > 0) {
            curRes = curBw >= 18000000
                ? 4320
                : (curBw >= 8000000
                    ? 2160
                    : (curBw >= 5000000
                        ? 1440
                        : (curBw >= 2500000
                            ? 1080
                            : (curBw >= 1200000
                                ? 720
                                : (curBw >= 750000
                                    ? 540
                                    : (curBw >= 450000
                                        ? 480
                                        : (curBw >= 220000 ? 360 : 240)))))));
          }
        } else if (line.isNotEmpty && !line.startsWith('#')) {
          var cand = (line.startsWith('http://') || line.startsWith('https://'))
              ? Uri.parse(line)
              : activeUri.resolve(line);
          if (activeUri.hasQuery && !cand.hasQuery) {
            cand = cand.replace(query: activeUri.query);
          }
          if (preferHighest) {
            if (bestUri == null ||
                curRes > bestScore ||
                (curRes == bestScore && curBw > bestBw)) {
              bestScore = curRes;
              bestBw = curBw;
              bestUri = cand;
            }
          } else {
            final diff = curRes > 0 ? (curRes - targetRes).abs() : 5000;
            if (bestUri == null ||
                diff < bestScore ||
                (diff == bestScore && curBw > bestBw)) {
              bestScore = diff;
              bestBw = curBw;
              bestUri = cand;
            }
          }
          curRes = 0;
          curBw = 0;
        }
      }
      if (bestUri != null) {
        activeUri = bestUri;
        selectedBw = bestBw;
        body = await _fetchHlsPlaylistBody(client, activeUri, headers);
      }
    }

    final segmentUris = <Uri>[];
    var totalSeconds = 0.0;
    for (final rawLine in body.split('\n')) {
      final line = rawLine.trim();
      if (line.startsWith('#EXT-X-MAP:')) {
        final mapM = RegExp(r'URI="([^"]+)"').firstMatch(line);
        if (mapM != null) {
          final rawMap = mapM.group(1) ?? '';
          if (rawMap.isNotEmpty) {
            var mapUri = (rawMap.startsWith('http://') ||
                    rawMap.startsWith('https://'))
                ? Uri.parse(rawMap)
                : activeUri.resolve(rawMap);
            if (activeUri.hasQuery && !mapUri.hasQuery) {
              mapUri = mapUri.replace(query: activeUri.query);
            }
            segmentUris.add(mapUri);
          }
        }
      } else if (line.startsWith('#EXTINF:')) {
        final durStr =
            line.substring('#EXTINF:'.length).split(',').first.trim();
        totalSeconds += double.tryParse(durStr) ?? 0.0;
      } else if (line.isNotEmpty && !line.startsWith('#')) {
        var seg = (line.startsWith('http://') || line.startsWith('https://'))
            ? Uri.parse(line)
            : activeUri.resolve(line);
        if (activeUri.hasQuery && !seg.hasQuery) {
          seg = seg.replace(query: activeUri.query);
        }
        segmentUris.add(seg);
      }
    }

    if (segmentUris.isEmpty) {
      throw const HttpException('Empty HLS segment playlist');
    }

    if (totalSeconds > 0) {
      final bw = selectedBw > 0 ? selectedBw : 1200000;
      final estEpBytes = (totalSeconds * bw / 8.0).round();
      if (!task.isMultiEpisode || totalEpisodesCount <= 1) {
        if (task.totalBytes <= 0) task.totalBytes = estEpBytes;
      } else {
        final remaining = (totalEpisodesCount - completedEpIndex - 1).clamp(0, 9999);
        final avg = completedEpIndex > 0 ? (baseBytes ~/ completedEpIndex) : estEpBytes;
        final estTotal = baseBytes + estEpBytes + (avg * remaining);
        if (estTotal > task.totalBytes) task.totalBytes = estTotal;
      }
    }

    IOSink? sink = targetFile.openWrite(
      mode: append ? FileMode.append : FileMode.write,
    );
    var received = 0;
    try {
      for (var i = 0; i < segmentUris.length; i++) {
        if (_cancelledIds.contains(task.id)) break;
        final segReq = await client.getUrl(segmentUris[i]);
        headers.forEach((k, v) => segReq.headers.set(k, v));
        final segResp =
            await segReq.close().timeout(const Duration(seconds: 15));
        if (segResp.statusCode < 200 || segResp.statusCode >= 400) {
          await segResp.drain<void>();
          throw HttpException('HTTP ${segResp.statusCode}');
        }
        await for (final chunk in segResp) {
          if (_cancelledIds.contains(task.id)) break;
          sink.add(chunk);
          received += chunk.length;
        }
        task.downloadedBytes = baseBytes + received;
        onFractionProgress(((i + 1) / segmentUris.length).clamp(0.0, 0.99));
      }
      await sink.flush();
      await sink.close();
      sink = null;
      if ((!task.isMultiEpisode || totalEpisodesCount <= 1) && received > 0) {
        task.totalBytes = received;
      }
      return received;
    } finally {
      await sink?.close();
    }
  }
}
