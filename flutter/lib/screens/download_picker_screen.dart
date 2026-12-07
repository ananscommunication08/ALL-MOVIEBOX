import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/download_manager.dart';
import '../services/freereels_api_service.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
import '../services/storytv_api_service.dart';
import '../theme/clay_theme.dart';
import '../widgets/clay_widgets.dart';
import 'downloads_screen.dart';

class DownloadPickerScreen extends StatefulWidget {
  const DownloadPickerScreen({
    super.key,
    required this.title,
    required this.server,
    required this.subjectId,
    this.detailPath = '',
    this.posterUrl = '',
    this.isSeries = false,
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
  });

  final String title;
  final AppServer server;
  final String subjectId;
  final String detailPath;
  final String posterUrl;
  final bool isSeries;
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

  @override
  State<DownloadPickerScreen> createState() => _DownloadPickerScreenState();
}

class _DownloadPickerScreenState extends State<DownloadPickerScreen> {
  late int _selectedDubIndex = widget.dubs.isNotEmpty
      ? widget.initialDubIndex.clamp(0, widget.dubs.length - 1)
      : 0;
  late int _selectedSeason = widget.initialSeason;
  late List<MovieStream> _streams = List<MovieStream>.of(widget.initialStreams)
    ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
  int _selectedQualityIndex = 0;

  // Series download mode: true = All in One Download, false = Custom Download
  bool _isAllInOne = true;
  final Set<int> _selectedEpisodes = {};
  bool _isLoadingStreams = false;

  final Map<String, List<MovieStream>> _episodeStreamsCache = {};
  final Set<String> _loadingEpisodes = {};
  final Map<String, int> _resolvedByteSizes = {};
  final Set<String> _probedSizeUrls = {};
  int _fetchGeneration = 0;

  String _epKey(int season, int ep) => '$season:$ep';

  @override
  void initState() {
    super.initState();
    _seedInitialCaches();
    _kickoffBackgroundLoading();
  }

  @override
  void didUpdateWidget(covariant DownloadPickerScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.subjectId != widget.subjectId ||
        oldWidget.initialStreams != widget.initialStreams ||
        oldWidget.initialEpisodeStreams != widget.initialEpisodeStreams) {
      _fetchGeneration++;
      _streams = List<MovieStream>.of(widget.initialStreams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _selectedQualityIndex = 0;
      _selectedDubIndex = widget.dubs.isNotEmpty
          ? widget.initialDubIndex.clamp(0, widget.dubs.length - 1)
          : 0;
      _selectedSeason = widget.initialSeason;
      _selectedEpisodes.clear();
      _isAllInOne = true;
      _episodeStreamsCache.clear();
      _loadingEpisodes.clear();
      _seedInitialCaches();
      _kickoffBackgroundLoading();
    }
  }

  @override
  void dispose() {
    _fetchGeneration++;
    super.dispose();
  }

  void _seedInitialCaches() {
    if (widget.initialStreams.isNotEmpty && widget.isSeries) {
      final sorted = List<MovieStream>.of(widget.initialStreams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _episodeStreamsCache[_epKey(widget.initialSeason, widget.initialEpisode)] =
          sorted;
    }

    for (final ep in widget.dramaEpisodes) {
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
        _episodeStreamsCache[_epKey(_selectedSeason, ep.index)] = list;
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
    if (!widget.isSeries) {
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
    if (widget.dubs.isNotEmpty) {
      final dub =
          widget.dubs[_selectedDubIndex.clamp(0, widget.dubs.length - 1)];
      return (
        dub.subjectId.isNotEmpty ? dub.subjectId : widget.subjectId,
        dub.detailPath.isNotEmpty ? dub.detailPath : widget.detailPath,
      );
    }
    return (widget.subjectId, widget.detailPath);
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
      var epsList = List<DramaEpisodeItem>.of(widget.dramaEpisodes);
      if (epsList.isEmpty) {
        epsList = await FreeReelsApiService.fetchEpisodes(sid);
        if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
          return;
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
          batch.map((ep) => FreeReelsApiService.expandEpisodeQualities(ep)),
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

    final pending = eps
        .where((e) => !_episodeStreamsCache.containsKey(_epKey(season, e)))
        .toList();
    if (pending.isEmpty) {
      _probeSelectedQualitySizes();
      return;
    }

    const batchSize = 5;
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

      final results = await Future.wait(
        batch.map(
          (ep) => _fetchSingleEpisodeStreams(
            sid: sid,
            path: path,
            season: season,
            episode: ep,
          ),
        ),
      );

      if (!mounted || gen != _fetchGeneration || season != _selectedSeason) {
        return;
      }

      var anyChanged = false;
      for (var j = 0; j < batch.length; j++) {
        final ep = batch[j];
        final key = _epKey(season, ep);
        _loadingEpisodes.remove(key);
        final resolved = results[j];
        if (resolved != null) {
          _episodeStreamsCache[key] = resolved;
          anyChanged = true;
          if (_streams.isEmpty && resolved.isNotEmpty) {
            _streams = List<MovieStream>.of(resolved);
          }
        }
      }

      if (anyChanged) {
        _pruneUnavailableSelections();
        _probeSelectedQualitySizes();
      }
      setState(() {});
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
        final rawUrl =
            await StoryTvApiService.fetchEpisodeStream(sid, episode);
        if (rawUrl == null || rawUrl.isEmpty) return null;
        final hls = await StoryTvApiService.fetchHlsStreamQualities(rawUrl);
        return hls.isNotEmpty
            ? hls
            : [
                MovieStream(
                  id: 'st_$episode',
                  resolution: '720',
                  format: rawUrl.toLowerCase().contains('.m3u8') ? 'HLS' : 'MP4',
                  url: rawUrl,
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

  void _probeSelectedQualitySizes() {
    for (final ep in _episodeNumbers) {
      final st = _matchStreamForEpisode(ep).stream;
      if (st != null && st.size <= 0 && st.url.isNotEmpty) {
        _probeSingleSize(
          st.url,
          bandwidth: st.bandwidth,
          resolution: st.numericResolution,
        );
      }
    }
  }

  void _probeStreamSizes(List<MovieStream> list) {
    for (final st in list) {
      if (st.size <= 0 && st.url.isNotEmpty) {
        _probeSingleSize(
          st.url,
          bandwidth: st.bandwidth,
          resolution: st.numericResolution,
        );
      }
    }
  }

  Future<String?> _fetchUrlText(HttpClient client, Uri uri) async {
    final req = await client.getUrl(uri);
    widget.headers.forEach((k, v) => req.headers.set(k, v));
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
    final client = HttpClient()..connectionTimeout = const Duration(seconds: 6);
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
            widget.headers.forEach((k, v) => headReq.headers.set(k, v));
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
          final fallbackBps = resolution >= 1080
              ? 2000000
              : (resolution >= 720
                  ? 1150000
                  : (resolution >= 540 ? 750000 : 500000));
          estBytes = (totalSeconds * fallbackBps / 8.0).round();
        }

        if (estBytes > 0 && mounted && gen == _fetchGeneration) {
          setState(() => _resolvedByteSizes[url] = estBytes);
        }
        return;
      }

      final req = await client.headUrl(Uri.parse(url));
      widget.headers.forEach((k, v) => req.headers.set(k, v));
      final resp = await req.close().timeout(const Duration(seconds: 6));
      final len = resp.contentLength;
      await resp.drain<void>();
      if (len > 0 && mounted && gen == _fetchGeneration) {
        setState(() => _resolvedByteSizes[url] = len);
      }
    } catch (_) {
    } finally {
      client.close(force: true);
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
    if (widget.isSeries) {
      for (final ep in _episodeNumbers) {
        final list = _episodeStreamsCache[_epKey(_selectedSeason, ep)];
        if (list != null) addAll(list);
      }
    }

    final result = byKey.values.toList()
      ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
    if (result.length > 3) {
      return result.sublist(0, 3);
    }
    return result;
  }

  List<String> get _qualityLabels {
    final agg = _aggregatedQualityStreams;
    if (agg.isNotEmpty) {
      return agg.map((s) {
        final n = s.numericResolution;
        return n > 0 ? '${n}p' : s.displayLabel;
      }).toList();
    }
    return const ['1080p', '720p', '540p', '480p'];
  }

  String get _activeQualityLabel {
    final labels = _qualityLabels;
    return labels[_selectedQualityIndex.clamp(0, labels.length - 1)];
  }

  int get _activeQualityNumeric {
    final m = RegExp(r'\d+').firstMatch(_activeQualityLabel);
    return int.tryParse(m?.group(0) ?? '') ?? 720;
  }

  MovieStream? get _activeStream {
    final agg = _aggregatedQualityStreams;
    if (agg.isNotEmpty) {
      return agg[_selectedQualityIndex.clamp(0, agg.length - 1)];
    }
    if (_streams.isEmpty) return null;
    return _streams[_selectedQualityIndex.clamp(0, _streams.length - 1)];
  }

  int get _effectiveTotalEpisodes {
    if (widget.dramaEpisodes.isNotEmpty) return widget.dramaEpisodes.length;
    if (widget.seasons.isNotEmpty) {
      final s = widget.seasons
          .where((e) => e.seasonNumber == _selectedSeason)
          .firstOrNull;
      if (s != null && s.maxEp > 0) return s.maxEp;
    }
    return widget.totalEpisodes > 0 ? widget.totalEpisodes : 1;
  }

  List<int> get _episodeNumbers {
    if (widget.dramaEpisodes.isNotEmpty) {
      return widget.dramaEpisodes.map((e) => e.index).toList();
    }
    return List.generate(_effectiveTotalEpisodes, (i) => i + 1);
  }

  ({bool resolved, MovieStream? stream}) _matchStreamForEpisode(int ep) {
    final key = _epKey(_selectedSeason, ep);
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
    if (matches.isEmpty) return (resolved: true, stream: null);

    matches.sort((a, b) {
      final aHls = a.url.toLowerCase().contains('.m3u8');
      final bHls = b.url.toLowerCase().contains('.m3u8');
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
    _selectedEpisodes.removeWhere((ep) => !_isEpisodeAvailable(ep));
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

    final bytes = st.size > 0 ? st.size : (_resolvedByteSizes[st.url] ?? 0);
    if (bytes > 0) {
      return DownloadTask.formatBytes(bytes);
    }
    final isHls = st.url.toLowerCase().contains('.m3u8') ||
        st.format.toUpperCase() == 'HLS';
    if (isHls) return 'MP4';
    return st.format.isNotEmpty ? st.format.toUpperCase() : 'MP4';
  }

  Future<void> _switchDub(int index) async {
    if (index < 0 || index >= widget.dubs.length) return;
    _fetchGeneration++;
    setState(() {
      _selectedDubIndex = index;
      _isLoadingStreams = true;
      _selectedEpisodes.clear();
      _episodeStreamsCache.clear();
      _loadingEpisodes.clear();
    });
    final dub = widget.dubs[index];
    final sid = dub.subjectId.isNotEmpty ? dub.subjectId : widget.subjectId;
    final path = dub.detailPath.isNotEmpty ? dub.detailPath : widget.detailPath;

    List<MovieStream> fetched;
    if (widget.server == AppServer.server3) {
      fetched = await LookrApiService.fetchStreams(
        subjectId: sid,
        detailPath: path,
        se: widget.isSeries ? _selectedSeason : 0,
        ep: widget.isSeries ? 1 : 0,
      );
    } else {
      final res = await MovieBoxApiService.fetchPlayStreams(
        subjectId: sid,
        detailPath: path,
        isShort: widget.isSeries,
        season: widget.isSeries ? _selectedSeason : 0,
        episode: widget.isSeries ? 1 : 0,
      );
      fetched = res.streams;
    }
    if (!mounted) return;
    fetched.sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
    setState(() {
      if (fetched.isNotEmpty) {
        _streams = fetched;
        if (widget.isSeries) {
          _episodeStreamsCache[_epKey(_selectedSeason, 1)] = fetched;
        }
        _selectedQualityIndex = 0;
      }
      _isLoadingStreams = false;
    });
    if (widget.isSeries) {
      unawaited(_loadSeriesEpisodeStreamsBatch());
    } else {
      _probeStreamSizes(fetched);
    }
  }

  void _toggleSelectAll() {
    final selectable = _selectableEpisodeNumbers;
    if (selectable.isEmpty) return;
    setState(() {
      if (_selectedEpisodes.length >= selectable.length) {
        _selectedEpisodes.clear();
      } else {
        _selectedEpisodes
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
        _selectedEpisodes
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
    final dub = widget.dubs.isNotEmpty
        ? widget.dubs[_selectedDubIndex.clamp(0, widget.dubs.length - 1)]
        : null;
    final activeSid = (dub != null && dub.subjectId.isNotEmpty)
        ? dub.subjectId
        : widget.subjectId;
    final activePath = (dub != null && dub.detailPath.isNotEmpty)
        ? dub.detailPath
        : widget.detailPath;
    final dubSuffix = (dub != null && !dub.original)
        ? ' [${dub.displayName}]'
        : (dub != null && dub.displayName != 'Audio' ? ' [${dub.displayName}]' : '');
    final displayTitle = '${widget.title}$dubSuffix';

    if (!widget.isSeries) {
      final stream = _activeStream ??
          MovieStream(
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
        posterUrl: widget.posterUrl,
        headers: widget.headers,
      );
    } else {
      final selectable = _selectableEpisodeNumbers;
      final chosenNums = _isAllInOne
          ? selectable
          : (selectable.where(_selectedEpisodes.contains).toList());
      if (chosenNums.isEmpty) return;

      final targets = chosenNums.map((epNum) {
        final matched = _matchStreamForEpisode(epNum).stream;
        final dramaMatch =
            widget.dramaEpisodes.where((d) => d.index == epNum).firstOrNull;
        return DownloadEpisodeTarget(
          seasonNumber: _selectedSeason,
          episodeNumber: epNum,
          directUrl: matched?.url.isNotEmpty == true
              ? matched!.url
              : (dramaMatch?.url ?? ''),
        );
      }).toList();

      DownloadManager.instance.enqueueEpisodesDownload(
        title: displayTitle,
        server: widget.server,
        subjectId: activeSid,
        detailPath: activePath,
        resolution: _activeQualityLabel,
        episodes: targets,
        allInOne: _isAllInOne,
        posterUrl: widget.posterUrl,
        headers: widget.headers,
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
    final canDownload = widget.isSeries
        ? (selectableCount > 0 && (_isAllInOne || _selectedEpisodes.isNotEmpty))
        : true;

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

            if (widget.dubs.isNotEmpty)
              SizedBox(
                height: 44,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  itemCount: widget.dubs.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, i) {
                    final dub = widget.dubs[i];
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

            if (widget.isSeries && widget.seasons.length > 1) ...[
              const SizedBox(height: 6),
              SizedBox(
                height: 40,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  itemCount: widget.seasons.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 8),
                  itemBuilder: (_, i) {
                    final s = widget.seasons[i];
                    return Center(
                      child: ClayPillChip(
                        label: 'Season ${s.seasonNumber}',
                        selected: s.seasonNumber == _selectedSeason,
                        accentColor: ClayPalette.coralPinkDark,
                        borderRadius: 8,
                        onTap: () {
                          _fetchGeneration++;
                          setState(() {
                            _selectedSeason = s.seasonNumber;
                            _selectedEpisodes.clear();
                            _loadingEpisodes.clear();
                          });
                          if (widget.initialEpisodeStreams.isEmpty) {
                            unawaited(_loadSeriesEpisodeStreamsBatch());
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
                  : !widget.isSeries
                      ? _buildMovieContent(clay)
                      : (_isAllInOne
                          ? _buildAllInOneCenter(clay, selectableCount)
                          : _buildCustomEpisodesGrid(clay, epNumbers)),
            ),

            _buildBottomBar(clay, selectableCount, canDownload),
          ],
        ),
      ),
    );
  }

  Widget _buildMovieContent(ClayColors clay) {
    final stream = _activeStream;
    final dub = widget.dubs.isNotEmpty
        ? widget.dubs[_selectedDubIndex.clamp(0, widget.dubs.length - 1)]
        : null;
    final langTag = dub != null && dub.displayName.isNotEmpty
        ? ' [${dub.displayName}]'
        : '';
    final bytes = stream != null
        ? (stream.size > 0
            ? stream.size
            : (_resolvedByteSizes[stream.url] ?? 0))
        : 0;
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
                        '${widget.title}$langTag • ${_activeQualityLabel.toLowerCase()}',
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

  Widget _buildAllInOneCenter(ClayColors clay, int availableCount) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              Icons.video_library_outlined,
              size: 46,
              color: clay.textPrimary,
            ),
            const SizedBox(height: 12),
            Text(
              'All episodes • $availableCount episodes',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: clay.textPrimary,
                fontSize: 15.5,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              'Will be merged into one video',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: clay.textSecondary,
                fontSize: 13,
                fontWeight: FontWeight.w600,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCustomEpisodesGrid(ClayColors clay, List<int> epNumbers) {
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
        final selected = available && _selectedEpisodes.contains(ep);
        final epText = ep.toString().padLeft(3, '0');
        final subtitle = _episodeSubtitleText(ep);

        return Opacity(
          opacity: available ? 1.0 : 0.42,
          child: ClayTapScale(
            onTap: available
                ? () {
                    setState(() {
                      if (selected) {
                        _selectedEpisodes.remove(ep);
                      } else {
                        _selectedEpisodes.add(ep);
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
    bool canDownload,
  ) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(14, 8, 14, 14),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (widget.isSeries) ...[
            Row(
              children: [
                Expanded(
                  child: ClayTapScale(
                    onTap: () => setState(() => _isAllInOne = true),
                    child: ClayContainer(
                      radius: 8,
                      depth: _isAllInOne ? 0.85 : 0.6,
                      color: _isAllInOne
                          ? ClayPalette.purple.withValues(
                              alpha: clay.isDark ? 0.45 : 0.18,
                            )
                          : clay.surfaceElevated,
                      padding: const EdgeInsets.symmetric(vertical: 12),
                      child: Center(
                        child: Text(
                          'All in One Download',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: clay.textPrimary,
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: ClayTapScale(
                    onTap: () {
                      setState(() => _isAllInOne = false);
                      if (widget.initialEpisodeStreams.isEmpty) {
                        unawaited(_loadSeriesEpisodeStreamsBatch());
                      }
                    },
                    child: ClayContainer(
                      radius: 8,
                      depth: !_isAllInOne ? 0.85 : 0.6,
                      color: !_isAllInOne
                          ? ClayPalette.purple.withValues(
                              alpha: clay.isDark ? 0.45 : 0.18,
                            )
                          : clay.surfaceElevated,
                      padding: const EdgeInsets.symmetric(vertical: 12),
                      child: Center(
                        child: Text(
                          'Custom Download',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: clay.textPrimary,
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
            if (!_isAllInOne) ...[
              const SizedBox(height: 10),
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
                                _selectedEpisodes.length >= selectableEpCount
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
                      '${_selectedEpisodes.length} selected',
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
            ],
            const SizedBox(height: 10),
          ],
          Row(
            mainAxisAlignment: widget.isSeries && _isAllInOne
                ? MainAxisAlignment.start
                : MainAxisAlignment.end,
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
