import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/download_manager.dart';
import '../services/freereels_api_service.dart';
import '../services/kukutv_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_widgets.dart';
import 'downloads_screen.dart';

class PlayerDownloadSnapshot {
  const PlayerDownloadSnapshot({
    required this.title,
    required this.subjectId,
    required this.detailPath,
    required this.posterUrl,
    required this.isSeries,
    this.isShort = false,
    required this.seasons,
    required this.totalEpisodes,
    required this.dramaEpisodes,
    required this.dubs,
    required this.selectedDubIndex,
    required this.streams,
    required this.headers,
  });

  final String title;
  final String subjectId;
  final String detailPath;
  final String posterUrl;
  final bool isSeries;
  final bool isShort;
  final List<SeasonInfo> seasons;
  final int totalEpisodes;
  final List<DramaEpisodeItem> dramaEpisodes;
  final List<DubLanguage> dubs;
  final int selectedDubIndex;
  final List<MovieStream> streams;
  final Map<String, String> headers;
}

class DownloadPickerScreen extends StatefulWidget {
  const DownloadPickerScreen({
    super.key,
    required this.title,
    required this.server,
    required this.subjectId,
    this.detailPath = '',
    this.posterUrl = '',
    this.isSeries = false,
    this.isShort = false,
    this.seasons = const [],
    this.initialSeason = 1,
    this.initialEpisode = 1,
    this.totalEpisodes = 0,
    this.dramaEpisodes = const [],
    this.dubs = const [],
    this.initialDubIndex = 0,
    this.initialStreams = const [],
    this.initialEpisodeStreams = const {},
    this.headers = const {},
    this.liveSnapshotListenable,
  });

  final String title;
  final AppServer server;
  final String subjectId;
  final String detailPath;
  final String posterUrl;
  final bool isSeries;
  final bool isShort;
  final List<SeasonInfo> seasons;
  final int initialSeason;
  final int initialEpisode;
  final int totalEpisodes;
  final List<DramaEpisodeItem> dramaEpisodes;
  final List<DubLanguage> dubs;
  final int initialDubIndex;
  final List<MovieStream> initialStreams;
  final Map<int, List<MovieStream>> initialEpisodeStreams;
  final Map<String, String> headers;
  final ValueListenable<PlayerDownloadSnapshot>? liveSnapshotListenable;

  @override
  State<DownloadPickerScreen> createState() => _DownloadPickerScreenState();
}

class _DownloadPickerScreenState extends State<DownloadPickerScreen> {
  late String _activeTitle = widget.title;
  late String _activeSubjectId = widget.subjectId;
  late String _activeDetailPath = widget.detailPath;
  late String _activePosterUrl = widget.posterUrl;
  late bool _activeIsSeries = widget.isSeries;
  late bool _activeIsShort = widget.isShort ||
      widget.server == AppServer.server4 ||
      widget.server == AppServer.server5 ||
      widget.server == AppServer.server7;
  late List<SeasonInfo> _activeSeasons = List<SeasonInfo>.of(widget.seasons);
  late int _activeTotalEpisodes = widget.totalEpisodes;
  late List<DramaEpisodeItem> _activeDramaEpisodes =
      List<DramaEpisodeItem>.of(widget.dramaEpisodes);
  late List<DubLanguage> _activeDubs = List<DubLanguage>.of(widget.dubs);
  late Map<String, String> _activeHeaders =
      Map<String, String>.of(widget.headers);

  late int _selectedDubIndex = _activeDubs.isNotEmpty
      ? widget.initialDubIndex.clamp(0, _activeDubs.length - 1)
      : 0;
  late int _selectedSeason = widget.initialSeason;
  late List<MovieStream> _streams = List<MovieStream>.of(widget.initialStreams)
    ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
  int _selectedQualityIndex = 0;

  final Map<int, Set<int>> _selectedBySeason = {};
  bool _isLoadingStreams = false;

  final Map<String, List<MovieStream>> _episodeStreamsCache = {};
  final Set<String> _loadingEpisodes = {};
  final Map<String, int> _resolvedByteSizes = {};
  final Set<String> _probedSizeUrls = {};
  HttpClient? _probeClient;
  int _fetchGeneration = 0;

  HttpClient _getProbeClient() {
    return _probeClient ??= (HttpClient()
      ..connectionTimeout = const Duration(seconds: 6)
      ..idleTimeout = const Duration(seconds: 15)
      ..maxConnectionsPerHost = 8);
  }

  String _epKey(int season, int ep) => '$season:$ep';

  @override
  void initState() {
    super.initState();
    widget.liveSnapshotListenable?.addListener(_onLiveSnapshotUpdated);
    if (widget.liveSnapshotListenable != null) {
      _applyLiveSnapshot(
        widget.liveSnapshotListenable!.value,
        notify: false,
      );
    }
    _seedInitialCaches();
    _kickoffBackgroundLoading();
  }

  @override
  void didUpdateWidget(covariant DownloadPickerScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.liveSnapshotListenable != widget.liveSnapshotListenable) {
      oldWidget.liveSnapshotListenable?.removeListener(_onLiveSnapshotUpdated);
      widget.liveSnapshotListenable?.addListener(_onLiveSnapshotUpdated);
    }
    if (oldWidget.subjectId != widget.subjectId ||
        oldWidget.initialStreams != widget.initialStreams ||
        oldWidget.initialEpisodeStreams != widget.initialEpisodeStreams) {
      _fetchGeneration++;
      _activeTitle = widget.title;
      _activeSubjectId = widget.subjectId;
      _activeDetailPath = widget.detailPath;
      _activePosterUrl = widget.posterUrl;
      _activeIsSeries = widget.isSeries;
      _activeIsShort = widget.isShort ||
          widget.server == AppServer.server4 ||
          widget.server == AppServer.server5 ||
          widget.server == AppServer.server7;
      _activeSeasons = List<SeasonInfo>.of(widget.seasons);
      _activeTotalEpisodes = widget.totalEpisodes;
      _activeDramaEpisodes = List<DramaEpisodeItem>.of(widget.dramaEpisodes);
      _activeDubs = List<DubLanguage>.of(widget.dubs);
      _activeHeaders = Map<String, String>.of(widget.headers);
      _streams = List<MovieStream>.of(widget.initialStreams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _selectedQualityIndex = 0;
      _selectedDubIndex = _activeDubs.isNotEmpty
          ? widget.initialDubIndex.clamp(0, _activeDubs.length - 1)
          : 0;
      _selectedSeason = widget.initialSeason;
      _selectedBySeason.clear();
      _episodeStreamsCache.clear();
      _loadingEpisodes.clear();
      _seedInitialCaches();
      _kickoffBackgroundLoading();
    }
  }

  @override
  void dispose() {
    widget.liveSnapshotListenable?.removeListener(_onLiveSnapshotUpdated);
    _fetchGeneration++;
    _probeClient?.close(force: true);
    _probeClient = null;
    super.dispose();
  }

  void _onLiveSnapshotUpdated() {
    if (!mounted || widget.liveSnapshotListenable == null) return;
    _applyLiveSnapshot(widget.liveSnapshotListenable!.value, notify: true);
  }

  void _applyLiveSnapshot(PlayerDownloadSnapshot snap, {required bool notify}) {
    final prevEpLen = _activeDramaEpisodes.length;
    final prevSeasonSig = _activeSeasons
        .map((s) => '${s.seasonNumber}:${s.maxEp}:${s.resolvedEpisodeNumbers.join(",")}')
        .join('|');
    final prevDubLen = _activeDubs.length;
    final prevStreamsLen = _streams.length;
    final prevIsSeries = _activeIsSeries;
    final prevTotalEps = _activeTotalEpisodes;

    if (snap.title.isNotEmpty) _activeTitle = snap.title;
    if (snap.subjectId.isNotEmpty) _activeSubjectId = snap.subjectId;
    if (snap.detailPath.isNotEmpty) _activeDetailPath = snap.detailPath;
    if (snap.posterUrl.isNotEmpty) _activePosterUrl = snap.posterUrl;
    if (snap.isSeries) _activeIsSeries = true;
    if (snap.isShort) _activeIsShort = true;
    if (snap.seasons.isNotEmpty) {
      _activeSeasons = List<SeasonInfo>.of(snap.seasons);
      if (!_activeSeasons.any((s) => s.seasonNumber == _selectedSeason)) {
        _selectedSeason = _activeSeasons.first.seasonNumber;
      }
      final validEps = _episodeNumbers;
      if (validEps.isNotEmpty) {
        final curSel = _selectedBySeason[_selectedSeason];
        if (curSel != null && curSel.isNotEmpty) {
          final filtered = curSel.where((e) => validEps.contains(e)).toSet();
          if (filtered.length != curSel.length) {
            curSel
              ..clear()
              ..addAll(filtered.isNotEmpty ? filtered : [validEps.first]);
          }
        }
      }
    }
    if (snap.totalEpisodes > _activeTotalEpisodes) {
      _activeTotalEpisodes = snap.totalEpisodes;
    }
    if (snap.dramaEpisodes.length > _activeDramaEpisodes.length) {
      _activeDramaEpisodes = List<DramaEpisodeItem>.of(snap.dramaEpisodes);
    }
    if (snap.dubs.length > _activeDubs.length) {
      _activeDubs = List<DubLanguage>.of(snap.dubs);
      _selectedDubIndex = snap.selectedDubIndex.clamp(0, _activeDubs.length - 1);
    }
    if (snap.headers.isNotEmpty) {
      _activeHeaders = Map<String, String>.of(snap.headers);
    }
    if (snap.streams.isNotEmpty && _streams.isEmpty) {
      _streams = List<MovieStream>.of(snap.streams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _selectedQualityIndex = 0;
    }

    _seedInitialCaches();

    final newSeasonSig = _activeSeasons
        .map((s) => '${s.seasonNumber}:${s.maxEp}:${s.resolvedEpisodeNumbers.join(",")}')
        .join('|');
    final expandedEpisodes = _activeDramaEpisodes.length != prevEpLen ||
        newSeasonSig != prevSeasonSig ||
        _activeTotalEpisodes != prevTotalEps ||
        _activeIsSeries != prevIsSeries;
    final expandedStreams = _streams.length != prevStreamsLen;
    final expandedDubs = _activeDubs.length != prevDubLen;

    if (notify && (expandedEpisodes || expandedStreams || expandedDubs)) {
      if (mounted) setState(() {});
      if (expandedEpisodes || (_activeIsSeries && expandedStreams)) {
        _probeSelectedQualitySizes();
        unawaited(_loadSeriesEpisodeStreamsBatch());
      } else if (!_activeIsSeries && expandedStreams) {
        _probeStreamSizes(_streams);
      }
    }
  }

  void _seedInitialCaches() {
    if (widget.initialStreams.isNotEmpty && _activeIsSeries) {
      final sorted = List<MovieStream>.of(widget.initialStreams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _episodeStreamsCache[_epKey(widget.initialSeason, widget.initialEpisode)] ??=
          sorted;
    }

    for (final ep in _activeDramaEpisodes) {
      final list = <MovieStream>[];
      if (ep.qualities.isNotEmpty) {
        list.addAll(ep.qualities);
      } else if (ep.url.isNotEmpty) {
        list.add(
          MovieStream(
            id: 'drama_${ep.index}',
            resolution: '720',
            format: ep.url.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
            url: ep.url,
          ),
        );
      }
      if (list.isNotEmpty) {
        list.sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
        _episodeStreamsCache[_epKey(_selectedSeason, ep.index)] ??= list;
        if (_streams.isEmpty) {
          _streams = List<MovieStream>.of(list);
        }
      }
    }

    widget.initialEpisodeStreams.forEach((epNum, streams) {
      final sorted = List<MovieStream>.of(streams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _episodeStreamsCache[_epKey(_selectedSeason, epNum)] = sorted;
      if (_streams.isEmpty && sorted.isNotEmpty) {
        _streams = List<MovieStream>.of(sorted);
      }
    });
  }

  void _kickoffBackgroundLoading() {
    if (!_activeIsSeries) {
      if (_streams.isEmpty) {
        unawaited(_loadMovieStreamsBackground());
      } else {
        _probeStreamSizes(_streams);
      }
      return;
    }

    if (widget.initialEpisodeStreams.isNotEmpty) {
      _probeSelectedQualitySizes();
      return;
    }

    unawaited(_loadSeriesEpisodeStreamsBatch());
  }

  (String subjectId, String detailPath) _activeSourceIds() {
    if (_activeDubs.isNotEmpty) {
      final dub =
          _activeDubs[_selectedDubIndex.clamp(0, _activeDubs.length - 1)];
      return (
        dub.subjectId.isNotEmpty ? dub.subjectId : _activeSubjectId,
        dub.detailPath.isNotEmpty ? dub.detailPath : _activeDetailPath,
      );
    }
    return (_activeSubjectId, _activeDetailPath);
  }

  Future<void> _loadMovieStreamsBackground() async {
    final gen = _fetchGeneration;
    final (sid, path) = _activeSourceIds();
    if (sid.isEmpty && path.isEmpty) return;

    List<MovieStream> fetched = [];
    if (widget.server == AppServer.server3) {
      fetched = await LookrApiService.fetchStreams(
        subjectId: sid,
        detailPath: path,
        se: 0,
        ep: 0,
      );
    } else if (widget.server == AppServer.server1) {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: sid,
        detailPath: path,
        isShort: false,
        season: 0,
        episode: 0,
      );
      fetched = res.streams;
    }

    if (!mounted || gen != _fetchGeneration || fetched.isEmpty) return;
    fetched.sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
    setState(() {
      _streams = fetched;
      _selectedQualityIndex = 0;
    });
    _probeStreamSizes(fetched);
  }

  Future<void> _loadSeriesEpisodeStreamsBatch() async {
    final gen = _fetchGeneration;
    final season = _selectedSeason;
    final (sid, path) = _activeSourceIds();
    if (sid.isEmpty && path.isEmpty) return;

    final eps = List<int>.of(_episodeNumbers);
    if (eps.isEmpty) return;

    // FreeReels episodes use HLS master playlists; expand them like Story TV
    if (widget.server == AppServer.server5) {
      var epsList = List<DramaEpisodeItem>.of(_activeDramaEpisodes);
      if (epsList.isEmpty) {
        epsList = await FreeReelsApiService.fetchEpisodes(sid);
        if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
          return;
        }
        if (epsList.isNotEmpty) {
          setState(() {
            _activeDramaEpisodes = epsList;
            _activeTotalEpisodes = epsList.length;
          });
        }
      }
      const frBatchSize = 5;
      for (var i = 0; i < epsList.length; i += frBatchSize) {
        if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
          return;
        }
        final batch = epsList.sublist(
          i,
          (i + frBatchSize).clamp(0, epsList.length),
        );
        setState(() {
          for (final ep in batch) {
            _loadingEpisodes.add(_epKey(season, ep.index));
          }
        });
        final expanded = await Future.wait(
          batch.map(
            (ep) => FreeReelsApiService.expandEpisodeQualities(
              ep,
              useLocalAudioProxy: false,
            ),
          ),
        );
        if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
          return;
        }
        var changed = false;
        for (var j = 0; j < batch.length; j++) {
          final ep = batch[j];
          final key = _epKey(season, ep.index);
          _loadingEpisodes.remove(key);
          final q = expanded[j];
          if (q.isNotEmpty) {
            _episodeStreamsCache[key] = q;
            changed = true;
            if (_streams.length < q.length) {
              _streams = List<MovieStream>.of(q);
            }
          }
        }
        if (changed) {
          _pruneUnavailableSelections();
          _probeSelectedQualitySizes();
        }
        setState(() {});
      }
      return;
    }

    if (widget.server == AppServer.server4 && _activeDramaEpisodes.isEmpty) {
      final (epCount, list) = await StoryTvApiService.fetchEpisodeList(sid);
      if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
        return;
      }
      if (list.isNotEmpty || epCount > 0) {
        final effectiveCount =
            epCount > 0 ? epCount : (list.isNotEmpty ? list.length : 1);
        final resolvedList = list.isNotEmpty
            ? list
            : List.generate(
                effectiveCount,
                (i) => DramaEpisodeItem(index: i + 1, title: 'Episode ${i + 1}'),
              );
        setState(() {
          _activeDramaEpisodes = resolvedList;
          _activeTotalEpisodes = effectiveCount;
        });
      }
    }

    final refreshedEps = List<int>.of(_episodeNumbers);
    final pending = refreshedEps.where((e) {
      final cached = _episodeStreamsCache[_epKey(season, e)];
      if (cached == null) return true;
      return !cached.any(
        (s) => _sanitizeRemoteDownloadUrl(s.effectiveDownloadUrl).isNotEmpty,
      );
    }).toList();
    if (pending.isEmpty) {
      _probeSelectedQualitySizes();
      return;
    }

    const batchSize = 8;
    for (var i = 0; i < pending.length; i += batchSize) {
      if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
        return;
      }
      final batch = pending.sublist(
        i,
        (i + batchSize).clamp(0, pending.length),
      );

      setState(() {
        for (final ep in batch) {
          _loadingEpisodes.add(_epKey(season, ep));
        }
      });

      await Future.wait(
        batch.map((ep) async {
          final resolved = await _fetchSingleEpisodeStreams(
            sid: sid,
            path: path,
            season: season,
            episode: ep,
          );
          if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
            return;
          }
          final key = _epKey(season, ep);
          _loadingEpisodes.remove(key);
          if (resolved != null) {
            _episodeStreamsCache[key] = resolved;
            if (_streams.isEmpty && resolved.isNotEmpty) {
              _streams = List<MovieStream>.of(resolved);
            }
            _pruneUnavailableSelections();
            _probeSelectedQualitySizes();
          }
          setState(() {});
        }),
      );
    }
  }

  /// Returns `null` on transport failure (so offline tests remain usable),
  /// or `List<MovieStream>` (possibly empty) when the server responded.
  Future<List<MovieStream>?> _fetchSingleEpisodeStreams({
    required String sid,
    required String path,
    required int season,
    required int episode,
  }) async {
    try {
      if (widget.server == AppServer.server3) {
        final list = await LookrApiService.fetchStreams(
          subjectId: sid,
          detailPath: path,
          se: season,
          ep: episode,
        );
        if (list.isEmpty) return null;
        list.sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
        return list;
      }
      if (widget.server == AppServer.server4) {
        final rawUrl = await StoryTvApiService.fetchEpisodeStream(
          sid,
          episode,
          forceRefresh: true,
        );
        if (rawUrl == null || rawUrl.isEmpty) return null;
        final hls = await StoryTvApiService.fetchHlsStreamQualities(
          rawUrl,
          useLocalAudioProxy: false,
        );
        return hls.isNotEmpty
            ? hls
            : [
                MovieStream(
                  id: 'st_$episode',
                  resolution: '720',
                  format: rawUrl.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
                  url: rawUrl,
                  downloadUrl: rawUrl,
                ),
              ];
      }

      if (widget.server == AppServer.server7) {
        final slug = path.isNotEmpty ? path : sid;
        final rawUrl = await KukuTvApiService.fetchEpisodeStream(slug, episode);
        if (rawUrl == null || rawUrl.isEmpty) return null;
        final hls = await KukuTvApiService.fetchHlsStreamQualities(rawUrl);
        return hls.isNotEmpty
            ? hls
            : [
                MovieStream(
                  id: 'kuku_$episode',
                  resolution: '720',
                  format: rawUrl.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
                  url: rawUrl,
                  downloadUrl: rawUrl,
                ),
              ];
      }

      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: sid,
        detailPath: path,
        isShort: true,
        season: season,
        episode: episode,
      );
      if (res.httpCode != 200) return null;
      final list = List<MovieStream>.of(res.streams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      return list;
    } catch (_) {
      return null;
    }
  }

  String _sanitizeRemoteDownloadUrl(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return '';
    final lower = trimmed.toLowerCase();
    if (lower.startsWith('http://127.0.0.1') ||
        lower.startsWith('http://localhost')) {
      return '';
    }
    return trimmed;
  }

  void _probeSelectedQualitySizes() {
    for (final ep in _episodeNumbers) {
      final st = _matchStreamForEpisode(ep).stream;
      if (st == null) continue;
      final url = _sanitizeRemoteDownloadUrl(st.effectiveDownloadUrl);
      if (_resolvedSizeForStream(st) <= 0 && url.isNotEmpty) {
        _probeSingleSize(
          url,
          bandwidth: st.bandwidth,
          resolution: st.numericResolution,
        );
      }
    }
  }

  void _probeStreamSizes(List<MovieStream> list) {
    for (final st in list) {
      final url = _sanitizeRemoteDownloadUrl(st.effectiveDownloadUrl);
      if (_resolvedSizeForStream(st) <= 0 && url.isNotEmpty) {
        _probeSingleSize(
          url,
          bandwidth: st.bandwidth,
          resolution: st.numericResolution,
        );
      }
    }
  }

  Future<String?> _fetchUrlText(HttpClient client, Uri uri) async {
    final req = await client.getUrl(uri);
    MovieBoxApiService.sanitizePlaybackHeaders(
      uri.toString(),
      _activeHeaders,
    ).forEach((k, v) => req.headers.set(k, v));
    final resp = await req.close().timeout(const Duration(seconds: 7));
    if (resp.statusCode < 200 || resp.statusCode >= 300) {
      await resp.drain<void>();
      return null;
    }
    return utf8.decodeStream(resp).timeout(const Duration(seconds: 7));
  }

  Future<void> _probeSingleSize(
    String url, {
    int bandwidth = 0,
    int resolution = 720,
  }) async {
    if (_probedSizeUrls.contains(url) || _resolvedByteSizes.containsKey(url)) {
      return;
    }
    _probedSizeUrls.add(url);
    final gen = _fetchGeneration;
    final client = _getProbeClient();
    try {
      if (url.toLowerCase().contains('.m3u8')) {
        var mediaUri = Uri.parse(url);
        var body = await _fetchUrlText(client, mediaUri);
        if (body == null || body.isEmpty) return;
        var bw = bandwidth;

        if (body.contains('#EXT-X-STREAM-INF')) {
          final lines = body.split('\n');
          Uri? pickedUri;
          var bestBw = -1;
          var curRes = 0;
          var curBw = 0;
          for (final rawLine in lines) {
            final line = rawLine.trim();
            if (line.startsWith('#EXT-X-STREAM-INF:')) {
              final resM =
                  RegExp(r'RESOLUTION=(\d+)[xX×](\d+)').firstMatch(line);
              if (resM != null) {
                curRes = int.tryParse(
                      MovieStream.normalizeResolutionDigits(
                        '${resM.group(1)}x${resM.group(2)}',
                      ),
                    ) ??
                    0;
              }
              final bwM = RegExp(r'BANDWIDTH=(\d+)').firstMatch(line);
              curBw = int.tryParse(bwM?.group(1) ?? '') ?? 0;
            } else if (line.isNotEmpty && !line.startsWith('#')) {
              var candidate = (line.startsWith('http://') ||
                      line.startsWith('https://'))
                  ? Uri.parse(line)
                  : mediaUri.resolve(line);
              if (mediaUri.hasQuery && !candidate.hasQuery) {
                candidate = candidate.replace(query: mediaUri.query);
              }
              if (resolution > 0 && curRes == resolution) {
                pickedUri = candidate;
                bw = curBw > 0 ? curBw : bw;
                break;
              }
              if (curBw > bestBw) {
                bestBw = curBw;
                pickedUri = candidate;
                if (curBw > 0) bw = curBw;
              }
              curRes = 0;
              curBw = 0;
            }
          }
          if (pickedUri != null) {
            mediaUri = pickedUri;
            final subBody = await _fetchUrlText(client, mediaUri);
            if (subBody != null && subBody.isNotEmpty) {
              body = subBody;
            }
          }
        }

        var totalSeconds = 0.0;
        final segments = <Uri>[];
        for (final rawLine in body.split('\n')) {
          final line = rawLine.trim();
          if (line.startsWith('#EXTINF:')) {
            final durStr = line
                .substring('#EXTINF:'.length)
                .split(',')
                .first
                .trim();
            totalSeconds += double.tryParse(durStr) ?? 0.0;
          } else if (line.isNotEmpty && !line.startsWith('#')) {
            var segUri = (line.startsWith('http://') ||
                    line.startsWith('https://'))
                ? Uri.parse(line)
                : mediaUri.resolve(line);
            if (mediaUri.hasQuery && !segUri.hasQuery) {
              segUri = segUri.replace(query: mediaUri.query);
            }
            segments.add(segUri);
          }
        }

        var estBytes = 0;
        if (bw > 0 && totalSeconds > 0) {
          estBytes = (totalSeconds * bw / 8.0).round();
        } else if (segments.isNotEmpty) {
          try {
            final headReq = await client.headUrl(segments.first);
            MovieBoxApiService.sanitizePlaybackHeaders(
              segments.first.toString(),
              _activeHeaders,
            ).forEach((k, v) => headReq.headers.set(k, v));
            final headResp =
                await headReq.close().timeout(const Duration(seconds: 5));
            final segLen = headResp.contentLength;
            await headResp.drain<void>();
            if (segLen > 0) {
              estBytes = segLen * segments.length;
            }
          } catch (_) {}
        }
        if (estBytes <= 0 && totalSeconds > 0) {
          final fallbackBps = resolution >= 4320
              ? 16000000
              : (resolution >= 2160
                  ? 8500000
                  : (resolution >= 1440
                      ? 4500000
                      : (resolution >= 1080
                          ? 2000000
                          : (resolution >= 720
                              ? 1150000
                              : (resolution >= 540 ? 750000 : 500000)))));
          estBytes = (totalSeconds * fallbackBps / 8.0).round();
        }

        if (estBytes > 0 && mounted && gen == _fetchGeneration) {
          setState(() => _resolvedByteSizes[url] = estBytes);
        }
        return;
      }

      final uri = Uri.parse(url);
      final sanitizedProbeHeaders = MovieBoxApiService.sanitizePlaybackHeaders(
        url,
        _activeHeaders,
      );
      final req = await client.headUrl(uri);
      sanitizedProbeHeaders.forEach((k, v) => req.headers.set(k, v));
      final resp = await req.close().timeout(const Duration(seconds: 6));
      var len = resp.contentLength;
      await resp.drain<void>();
      if (len <= 0) {
        try {
          final rangeReq = await client.getUrl(uri);
          sanitizedProbeHeaders.forEach((k, v) => rangeReq.headers.set(k, v));
          rangeReq.headers.set('Range', 'bytes=0-0');
          final rangeResp =
              await rangeReq.close().timeout(const Duration(seconds: 6));
          final contentRange =
              rangeResp.headers.value(HttpHeaders.contentRangeHeader) ?? '';
          await rangeResp.drain<void>();
          final slashIdx = contentRange.lastIndexOf('/');
          if (slashIdx >= 0 && slashIdx + 1 < contentRange.length) {
            final parsed =
                int.tryParse(contentRange.substring(slashIdx + 1).trim()) ?? 0;
            if (parsed > 0) len = parsed;
          }
          if (len <= 0 && rangeResp.contentLength > 1) {
            len = rangeResp.contentLength;
          }
        } catch (_) {}
      }
      if (len > 0 && mounted && gen == _fetchGeneration) {
        setState(() => _resolvedByteSizes[url] = len);
      }
    } catch (_) {
    }
  }

  List<MovieStream> get _aggregatedQualityStreams {
    final byKey = <String, MovieStream>{};

    void addAll(Iterable<MovieStream> items) {
      for (final s in items) {
        final key = s.numericResolution > 0
            ? '${s.numericResolution}p'
            : s.displayLabel.toLowerCase();
        final existing = byKey[key];
        if (existing == null ||
            (existing.url.toLowerCase().contains('.m3u8') &&
                !s.url.toLowerCase().contains('.m3u8')) ||
            (existing.size == 0 && s.size > 0)) {
          byKey[key] = s;
        }
      }
    }

    addAll(_streams);
    if (_activeIsSeries) {
      for (final ep in _episodeNumbers) {
        final list = _episodeStreamsCache[_epKey(_selectedSeason, ep)];
        if (list != null) addAll(list);
      }
    }

    final result = byKey.values.toList()
      ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
    return result;
  }

  List<String> get _qualityLabels {
    final agg = _aggregatedQualityStreams;
    return agg
        .where((s) => s.numericResolution > 0)
        .map((s) => '${s.numericResolution}p')
        .toList();
  }

  String get _activeQualityLabel {
    final labels = _qualityLabels;
    if (labels.isEmpty) return '';
    return labels[_selectedQualityIndex.clamp(0, labels.length - 1)];
  }

  int get _activeQualityNumeric {
    final lbl = _activeQualityLabel;
    if (lbl.isEmpty) return 0;
    final norm = MovieStream.normalizeResolutionDigits(lbl);
    return int.tryParse(norm) ?? 0;
  }

  MovieStream? get _activeStream {
    final agg = _aggregatedQualityStreams;
    if (agg.isNotEmpty) {
      return agg[_selectedQualityIndex.clamp(0, agg.length - 1)];
    }
    if (_streams.isEmpty) return null;
    return _streams[_selectedQualityIndex.clamp(0, _streams.length - 1)];
  }

  List<int> get _episodeNumbers {
    if (_activeDramaEpisodes.isNotEmpty) {
      return _activeDramaEpisodes.map((e) => e.index).toList();
    }
    if (_activeSeasons.isNotEmpty) {
      final s = _activeSeasons
          .where((e) => e.seasonNumber == _selectedSeason)
          .firstOrNull;
      if (s != null) {
        final eps = s.resolvedEpisodeNumbers;
        if (eps.isNotEmpty) return eps;
      }
    }
    if (_activeTotalEpisodes <= 0) return const [];
    return List.generate(_activeTotalEpisodes, (i) => i + 1);
  }

  Set<int> get _currentSeasonSelected =>
      _selectedBySeason[_selectedSeason] ?? const <int>{};

  Set<int> _editableSelectionForSeason(int season) =>
      _selectedBySeason.putIfAbsent(season, () => <int>{});

  int get _totalSelectedEpisodesCount =>
      _selectedBySeason.values.fold<int>(0, (sum, s) => sum + s.length);

  ({bool resolved, MovieStream? stream}) _matchStreamForEpisode(int ep) =>
      _matchStreamForEpisodeInSeason(_selectedSeason, ep);

  ({bool resolved, MovieStream? stream}) _matchStreamForEpisodeInSeason(
    int season,
    int ep,
  ) {
    final key = _epKey(season, ep);
    final list = _episodeStreamsCache[key];
    if (list == null) return (resolved: false, stream: null);
    if (list.isEmpty) return (resolved: true, stream: null);

    final targetRes = _activeQualityNumeric;
    final targetLabel = _activeQualityLabel.toLowerCase();
    final matches = list
        .where(
          (s) =>
              s.numericResolution == targetRes ||
              s.displayLabel.toLowerCase() == targetLabel,
        )
        .toList();
    if (matches.isEmpty) {
      // Short-drama servers (Story TV & FreeReels) can vary slightly per episode;
      // fall back to nearest available stream instead of failing the episode.
      if (widget.server == AppServer.server4 ||
          widget.server == AppServer.server5 ||
          widget.server == AppServer.server7) {
        final nearest = List<MovieStream>.of(list)
          ..sort((a, b) {
            final diffA = (a.numericResolution - targetRes).abs();
            final diffB = (b.numericResolution - targetRes).abs();
            if (diffA != diffB) return diffA.compareTo(diffB);
            final aHls = a.effectiveDownloadUrl.toLowerCase().contains('m3u8');
            final bHls = b.effectiveDownloadUrl.toLowerCase().contains('m3u8');
            if (aHls != bHls) return aHls ? 1 : -1;
            return b.numericResolution.compareTo(a.numericResolution);
          });
        return (resolved: true, stream: nearest.first);
      }
      return (resolved: true, stream: null);
    }

    matches.sort((a, b) {
      final aHls = a.effectiveDownloadUrl.toLowerCase().contains('m3u8');
      final bHls = b.effectiveDownloadUrl.toLowerCase().contains('m3u8');
      if (aHls != bHls) return aHls ? 1 : -1;
      return b.size.compareTo(a.size);
    });
    return (resolved: true, stream: matches.first);
  }

  bool _isEpisodeAvailable(int ep) {
    final match = _matchStreamForEpisode(ep);
    if (!match.resolved) return true;
    return match.stream != null;
  }

  List<int> get _selectableEpisodeNumbers =>
      _episodeNumbers.where(_isEpisodeAvailable).toList();

  void _pruneUnavailableSelections() {
    _selectedBySeason[_selectedSeason]?.removeWhere(
      (ep) => !_isEpisodeAvailable(ep),
    );
  }

  int _resolvedSizeForStream(MovieStream st) {
    if (st.size > 0) return st.size;
    final remoteUrl = _sanitizeRemoteDownloadUrl(st.effectiveDownloadUrl);
    return _resolvedByteSizes[st.url] ??
        (st.downloadUrl.isNotEmpty
            ? _resolvedByteSizes[st.downloadUrl]
            : null) ??
        (remoteUrl.isNotEmpty ? _resolvedByteSizes[remoteUrl] : null) ??
        0;
  }

  String _episodeSubtitleText(int ep) {
    final key = _epKey(_selectedSeason, ep);
    final match = _matchStreamForEpisode(ep);
    if (!match.resolved) {
      return _loadingEpisodes.contains(key)
          ? '...'
          : _activeQualityLabel.toUpperCase();
    }
    final st = match.stream;
    if (st == null) return 'Unavailable';

    final bytes = _resolvedSizeForStream(st);
    if (bytes > 0) {
      return DownloadTask.formatBytes(bytes);
    }
    final isHls = st.url.toLowerCase().contains('.m3u8') ||
        st.effectiveDownloadUrl.toLowerCase().contains('.m3u8') ||
        st.format.toUpperCase() == 'HLS';
    if (isHls) return 'MP4';
    return st.format.isNotEmpty ? st.format.toUpperCase() : 'MP4';
  }

  Future<void> _switchDub(int index) async {
    if (index < 0 || index >= _activeDubs.length) return;
    _fetchGeneration++;
    setState(() {
      _selectedDubIndex = index;
      _isLoadingStreams = true;
      _selectedBySeason.clear();
      _episodeStreamsCache.clear();
      _loadingEpisodes.clear();
    });
    final dub = _activeDubs[index];
    final sid = dub.subjectId.isNotEmpty ? dub.subjectId : _activeSubjectId;
    final path = dub.detailPath.isNotEmpty ? dub.detailPath : _activeDetailPath;

    List<MovieStream> fetched;
    if (widget.server == AppServer.server3) {
      fetched = await LookrApiService.fetchStreams(
        subjectId: sid,
        detailPath: path,
        se: _activeIsSeries ? _selectedSeason : 0,
        ep: _activeIsSeries ? 1 : 0,
      );
    } else {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: sid,
        detailPath: path,
        isShort: _activeIsSeries,
        season: _activeIsSeries ? _selectedSeason : 0,
        episode: _activeIsSeries ? 1 : 0,
      );
      fetched = res.streams;
    }
    if (!mounted) return;
    fetched.sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
    setState(() {
      if (fetched.isNotEmpty) {
        _streams = fetched;
        if (_activeIsSeries) {
          _episodeStreamsCache[_epKey(_selectedSeason, 1)] = fetched;
        }
        _selectedQualityIndex = 0;
      }
      _isLoadingStreams = false;
    });
    if (_activeIsSeries) {
      unawaited(_loadSeriesEpisodeStreamsBatch());
    } else {
      _probeStreamSizes(fetched);
    }
  }

  void _toggleSelectAll() {
    final selectable = _selectableEpisodeNumbers;
    if (selectable.isEmpty) return;
    setState(() {
      final seasonSet = _editableSelectionForSeason(_selectedSeason);
      if (seasonSet.length >= selectable.length) {
        seasonSet.clear();
      } else {
        seasonSet
          ..clear()
          ..addAll(selectable);
      }
    });
  }

  Future<void> _openCustomRangeDialog() async {
    final all = _episodeNumbers;
    if (all.isEmpty) return;
    final fromController = TextEditingController(text: '${all.first}');
    final toController = TextEditingController(text: '${all.last}');

    final applied = await showDialog<bool>(
      context: context,
      builder: (ctx) {
        final clay = ctx.clay;
        return AlertDialog(
          backgroundColor: clay.surfaceElevated,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(10),
          ),
          title: Text(
            'Custom Range',
            style: TextStyle(
              color: clay.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          content: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: fromController,
                  keyboardType: TextInputType.number,
                  decoration: InputDecoration(
                    labelText: 'From',
                    filled: true,
                    fillColor: clay.surface,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(8),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: TextField(
                  controller: toController,
                  keyboardType: TextInputType.number,
                  decoration: InputDecoration(
                    labelText: 'To',
                    filled: true,
                    fillColor: clay.surface,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(8),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: const Text('Cancel'),
            ),
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(true),
              child: const Text('Apply'),
            ),
          ],
        );
      },
    );

    if (applied == true && mounted) {
      final minEp = all.first;
      final maxEp = all.last;
      final fromVal =
          (int.tryParse(fromController.text.trim()) ?? minEp).clamp(minEp, maxEp);
      final toVal =
          (int.tryParse(toController.text.trim()) ?? maxEp).clamp(fromVal, maxEp);
      setState(() {
        _editableSelectionForSeason(_selectedSeason)
          ..clear()
          ..addAll(
            all.where(
              (e) => e >= fromVal && e <= toVal && _isEpisodeAvailable(e),
            ),
          );
      });
    }
    fromController.dispose();
    toController.dispose();
  }

  void _startDownload() {
    final dub = _activeDubs.isNotEmpty
        ? _activeDubs[_selectedDubIndex.clamp(0, _activeDubs.length - 1)]
        : null;
    final activeSid = (dub != null && dub.subjectId.isNotEmpty)
        ? dub.subjectId
        : _activeSubjectId;
    final activePath = (dub != null && dub.detailPath.isNotEmpty)
        ? dub.detailPath
        : _activeDetailPath;
    final dubSuffix = (dub != null && !dub.original)
        ? ' [${dub.displayName}]'
        : (dub != null && dub.displayName != 'Audio' ? ' [${dub.displayName}]' : '');
    final displayTitle = '$_activeTitle$dubSuffix';

    if (!_activeIsSeries) {
      final rawStream = _activeStream;
      final cleanUrl = rawStream != null
          ? _sanitizeRemoteDownloadUrl(rawStream.effectiveDownloadUrl)
          : '';
      final stream = rawStream != null
          ? MovieStream(
              id: rawStream.id,
              resolution: rawStream.resolution,
              format: rawStream.format,
              url: cleanUrl,
              downloadUrl: cleanUrl,
              size: rawStream.size,
              duration: rawStream.duration,
              codecName: rawStream.codecName,
              bandwidth: rawStream.bandwidth,
              headers: rawStream.headers,
            )
          : MovieStream(
              id: 'auto_$_activeQualityLabel',
              resolution: _activeQualityLabel,
              format: 'MP4',
              url: '',
            );
      DownloadManager.instance.enqueueMovieDownload(
        title: displayTitle,
        server: widget.server,
        subjectId: activeSid,
        detailPath: activePath,
        stream: stream,
        isShort: _activeIsShort,
        posterUrl: _activePosterUrl,
        headers: MovieBoxApiService.sanitizePlaybackHeaders(
          cleanUrl,
          _activeHeaders,
          streamHeaders: rawStream?.headers ?? const {},
        ),
      );
    } else {
      final sortedSeasons = _selectedBySeason.keys.toList()..sort();
      final targets = <DownloadEpisodeTarget>[];
      for (final seasonNum in sortedSeasons) {
        final eps = (_selectedBySeason[seasonNum] ?? const <int>{}).toList()
          ..sort();
        for (final epNum in eps) {
          final matched =
              _matchStreamForEpisodeInSeason(seasonNum, epNum).stream;
          final dramaMatch = seasonNum == _selectedSeason
              ? _activeDramaEpisodes.where((d) => d.index == epNum).firstOrNull
              : null;
          var resolvedUrl = matched != null
              ? _sanitizeRemoteDownloadUrl(matched.effectiveDownloadUrl)
              : '';
          if (resolvedUrl.isEmpty && dramaMatch != null) {
            resolvedUrl = dramaMatch.qualities
                .map((q) => _sanitizeRemoteDownloadUrl(q.effectiveDownloadUrl))
                .firstWhere((u) => u.isNotEmpty, orElse: () => '')
                .trim();
            if (resolvedUrl.isEmpty) {
              resolvedUrl = _sanitizeRemoteDownloadUrl(dramaMatch.url);
            }
          }
          targets.add(
            DownloadEpisodeTarget(
              seasonNumber: seasonNum,
              episodeNumber: epNum,
              directUrl: resolvedUrl,
            ),
          );
        }
      }
      if (targets.isEmpty) return;

      DownloadManager.instance.enqueueEpisodesDownload(
        title: displayTitle,
        server: widget.server,
        subjectId: activeSid,
        detailPath: activePath,
        resolution: _activeQualityLabel,
        episodes: targets,
        isShort: _activeIsShort,
        allInOne: false,
        posterUrl: _activePosterUrl,
        headers: _activeHeaders,
      );
    }

    Navigator.of(context).pushReplacement(
      MaterialPageRoute<void>(
        builder: (_) => const DownloadsScreen(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final qualities = _qualityLabels;
    final epNumbers = _episodeNumbers;
    final selectableCount = _selectableEpisodeNumbers.length;
    final totalSelected = _totalSelectedEpisodesCount;
    final canDownload = _activeIsSeries ? totalSelected > 0 : true;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 10, 14, 8),
              child: Row(
                children: [
                  ClayIconButton(
                    icon: Icons.arrow_back_rounded,
                    tooltip: 'Back',
                    onTap: () => Navigator.of(context).pop(),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      'Download',
                      style: TextStyle(
                        color: clay.textPrimary,
                        fontSize: 21,
                        fontWeight: FontWeight.w800,
                        letterSpacing: -0.3,
                      ),
                    ),
                  ),
                ],
              ),
            ),

            if (_activeDubs.isNotEmpty)
              SizedBox(
                height: 44,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  itemCount: _activeDubs.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, i) {
                    final dub = _activeDubs[i];
                    final label = dub.original
                        ? 'Original Audio • ${dub.displayName}'
                        : '${dub.displayName} dub';
                    return Center(
                      child: ClayPillChip(
                        label: label,
                        selected: i == _selectedDubIndex,
                        accentColor: ClayPalette.purple,
                        borderRadius: 8,
                        onTap: () => _switchDub(i),
                      ),
                    );
                  },
                ),
              ),

            if (_activeIsSeries && _activeSeasons.length > 1) ...[
              const SizedBox(height: 6),
              SizedBox(
                height: 40,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  itemCount: _activeSeasons.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, i) {
                    final s = _activeSeasons[i];
                    return Center(
                      child: ClayPillChip(
                        label: 'Season ${s.seasonNumber}',
                        selected: s.seasonNumber == _selectedSeason,
                        accentColor: ClayPalette.coralPinkDark,
                        borderRadius: 8,
                        onTap: () {
                          if (s.seasonNumber == _selectedSeason) return;
                          _fetchGeneration++;
                          setState(() {
                            _selectedSeason = s.seasonNumber;
                            _loadingEpisodes.clear();
                          });
                          if (widget.initialEpisodeStreams.isEmpty) {
                            unawaited(_loadSeriesEpisodeStreamsBatch());
                          } else {
                            _probeSelectedQualitySizes();
                          }
                        },
                      ),
                    );
                  },
                ),
              ),
            ],

            const SizedBox(height: 6),
            SizedBox(
              height: 44,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.symmetric(horizontal: 14),
                itemCount: qualities.length,
                separatorBuilder: (_, __) => const SizedBox(width: 8),
                itemBuilder: (_, i) {
                  final selected = i == _selectedQualityIndex;
                  return Center(
                    child: ClayPillChip(
                      label: qualities[i].toUpperCase(),
                      selected: selected,
                      accentColor: ClayPalette.purple,
                      borderRadius: 8,
                      onTap: () {
                        setState(() {
                          _selectedQualityIndex = i;
                          _pruneUnavailableSelections();
                        });
                        _probeSelectedQualitySizes();
                      },
                    ),
                  );
                },
              ),
            ),

            Expanded(
              child: _isLoadingStreams
                  ? const Center(
                      child: CircularProgressIndicator(
                        color: ClayPalette.coralPinkDark,
                      ),
                    )
                  : !_activeIsSeries
                      ? _buildMovieContent(clay)
                      : _buildCustomEpisodesGrid(clay, epNumbers),
            ),

            _buildBottomBar(clay, selectableCount, totalSelected, canDownload),
          ],
        ),
      ),
    );
  }

  Widget _buildMovieContent(ClayColors clay) {
    final stream = _activeStream;
    final dub = _activeDubs.isNotEmpty
        ? _activeDubs[_selectedDubIndex.clamp(0, _activeDubs.length - 1)]
        : null;
    final langTag = dub != null && dub.displayName.isNotEmpty
        ? ' [${dub.displayName}]'
        : '';
    final bytes = stream != null ? _resolvedSizeForStream(stream) : 0;
    final rawFmt = stream?.format.toUpperCase() ?? 'MP4';
    final safeFmt =
        (rawFmt == 'HLS' || (stream?.url.toLowerCase().contains('.m3u8') ?? false))
            ? 'MP4'
            : (rawFmt.isNotEmpty ? rawFmt : 'MP4');
    final sizeText = bytes > 0
        ? DownloadTask.formatBytes(bytes)
        : (stream != null ? '$safeFmt Ready' : 'MP4 • Ready');

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 16),
      children: [
        ClayTapScale(
          onTap: _startDownload,
          child: ClayContainer(
            radius: 8,
            depth: 0.72,
            color: clay.surfaceElevated,
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
            child: Row(
              children: [
                Icon(
                  Icons.movie_creation_outlined,
                  size: 24,
                  color: clay.textPrimary,
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        _activeQualityLabel.isNotEmpty
                            ? '$_activeTitle$langTag • ${_activeQualityLabel.toLowerCase()}'
                            : '$_activeTitle$langTag',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: clay.textPrimary,
                          fontSize: 15,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        sizeText,
                        style: TextStyle(
                          color: clay.textSecondary,
                          fontSize: 12.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 10),
                Icon(
                  Icons.download_rounded,
                  size: 22,
                  color: clay.textPrimary,
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildCustomEpisodesGrid(ClayColors clay, List<int> epNumbers) {
    if (epNumbers.isEmpty) {
      return Center(
        child: Text(
          'No episodes available',
          style: TextStyle(
            color: clay.textSecondary,
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
        ),
      );
    }
    final currentSelected = _currentSeasonSelected;
    return GridView.builder(
      padding: const EdgeInsets.fromLTRB(14, 10, 14, 10),
      itemCount: epNumbers.length,
      gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: 5,
        mainAxisSpacing: 8,
        crossAxisSpacing: 8,
        childAspectRatio: 0.96,
      ),
      itemBuilder: (context, idx) {
        final ep = epNumbers[idx];
        final available = _isEpisodeAvailable(ep);
        final selected = available && currentSelected.contains(ep);
        final epText = ep.toString().padLeft(3, '0');
        final subtitle = _episodeSubtitleText(ep);

        return Opacity(
          opacity: available ? 1.0 : 0.42,
          child: ClayTapScale(
            onTap: available
                ? () {
                    setState(() {
                      final seasonSet =
                          _editableSelectionForSeason(_selectedSeason);
                      if (selected) {
                        seasonSet.remove(ep);
                      } else {
                        seasonSet.add(ep);
                      }
                    });
                  }
                : null,
            child: ClayContainer(
              radius: 8,
              depth: selected ? 0.9 : 0.65,
              color: selected ? ClayPalette.purple : clay.surfaceElevated,
              padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 6),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    epText,
                    style: TextStyle(
                      color: selected ? Colors.white : clay.textPrimary,
                      fontSize: 15,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    subtitle,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: selected
                          ? Colors.white.withValues(alpha: 0.88)
                          : (available
                              ? clay.textSecondary
                              : clay.textMuted),
                      fontSize: 10,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }

  Widget _buildBottomBar(
    ClayColors clay,
    int selectableEpCount,
    int totalSelectedCount,
    bool canDownload,
  ) {
    final currentSelectedCount = _currentSeasonSelected.length;
    return Padding(
      padding: const EdgeInsets.fromLTRB(14, 8, 14, 14),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (_activeIsSeries) ...[
            Row(
              children: [
                ClayTapScale(
                  onTap: selectableEpCount > 0 ? _toggleSelectAll : null,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 4,
                      vertical: 6,
                    ),
                    child: Text(
                      selectableEpCount > 0 &&
                              currentSelectedCount >= selectableEpCount
                          ? 'Clear All'
                          : 'Select All',
                      style: const TextStyle(
                        color: ClayPalette.purple,
                        fontSize: 13.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    '$totalSelectedCount selected',
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 13.5,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                ClayTapScale(
                  onTap: _openCustomRangeDialog,
                  child: const Padding(
                    padding: EdgeInsets.symmetric(
                      horizontal: 4,
                      vertical: 6,
                    ),
                    child: Text(
                      'Custom Range',
                      style: TextStyle(
                        color: ClayPalette.purple,
                        fontSize: 13.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
          ],
          Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              Opacity(
                opacity: canDownload ? 1.0 : 0.45,
                child: ClayTapScale(
                  onTap: canDownload ? _startDownload : null,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 20,
                      vertical: 12,
                    ),
                    decoration: ClayDecorations.pastelPill(
                      clay,
                      ClayPalette.purple,
                      radius: 8,
                      depth: 0.75,
                    ),
                    child: const Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          Icons.download_rounded,
                          size: 18,
                          color: Colors.white,
                        ),
                        SizedBox(width: 8),
                        Text(
                          'Download',
                          style: TextStyle(
                            color: Colors.white,
                            fontSize: 14,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
