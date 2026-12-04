import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../services/download_manager.dart';
import '../services/lookr_api_service.dart';
import '../services/moviebox_api_service.dart';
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
    this.totalEpisodes = 0,
    this.dramaEpisodes = const [],
    this.dubs = const [],
    this.initialDubIndex = 0,
    this.initialStreams = const [],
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
  final int totalEpisodes;
  final List<DramaEpisodeItem> dramaEpisodes;
  final List<DubLanguage> dubs;
  final int initialDubIndex;
  final List<MovieStream> initialStreams;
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

  @override
  void didUpdateWidget(covariant DownloadPickerScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.subjectId != widget.subjectId ||
        oldWidget.initialStreams != widget.initialStreams) {
      _streams = List<MovieStream>.of(widget.initialStreams)
        ..sort((a, b) => b.numericResolution.compareTo(a.numericResolution));
      _selectedQualityIndex = 0;
      _selectedDubIndex = widget.dubs.isNotEmpty
          ? widget.initialDubIndex.clamp(0, widget.dubs.length - 1)
          : 0;
      _selectedSeason = widget.initialSeason;
      _selectedEpisodes.clear();
      _isAllInOne = true;
    }
  }

  List<String> get _qualityLabels {
    if (_streams.isNotEmpty) {
      return _streams.map((s) => s.displayLabel).toList();
    }
    return const ['1080p', '720p', '540p', '480p'];
  }

  String get _activeQualityLabel {
    final labels = _qualityLabels;
    return labels[_selectedQualityIndex.clamp(0, labels.length - 1)];
  }

  MovieStream? get _activeStream {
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

  Future<void> _switchDub(int index) async {
    if (index < 0 || index >= widget.dubs.length) return;
    setState(() {
      _selectedDubIndex = index;
      _isLoadingStreams = true;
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
        _selectedQualityIndex = 0;
      }
      _isLoadingStreams = false;
    });
  }

  void _toggleSelectAll() {
    final all = _episodeNumbers;
    setState(() {
      if (_selectedEpisodes.length >= all.length) {
        _selectedEpisodes.clear();
      } else {
        _selectedEpisodes
          ..clear()
          ..addAll(all);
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
          ..addAll(all.where((e) => e >= fromVal && e <= toVal));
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
      final stream = _activeStream;
      if (stream == null) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Stream quality is loading. Please wait a moment.'),
            behavior: SnackBarBehavior.floating,
          ),
        );
        return;
      }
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
      final allEps = _episodeNumbers;
      final chosenNums = _isAllInOne
          ? allEps
          : (allEps.where(_selectedEpisodes.contains).toList());
      if (chosenNums.isEmpty) return;

      final targets = chosenNums.map((epNum) {
        final dramaMatch =
            widget.dramaEpisodes.where((d) => d.index == epNum).firstOrNull;
        return DownloadEpisodeTarget(
          seasonNumber: _selectedSeason,
          episodeNumber: epNum,
          directUrl: dramaMatch?.url ?? '',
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
    final canDownload = widget.isSeries
        ? (_isAllInOne || _selectedEpisodes.isNotEmpty)
        : _activeStream != null;

    return Scaffold(
      backgroundColor: clay.canvas,
      body: SafeArea(
        child: Column(
          children: [
            // Top Bar: Back + Download Title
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

            // Dub Language Chips Row (when dubs available)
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

            // Season Tabs (when multiple seasons)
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
                          setState(() {
                            _selectedSeason = s.seasonNumber;
                            _selectedEpisodes.clear();
                          });
                        },
                      ),
                    );
                  },
                ),
              ),
            ],

            // Quality Chips Row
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
                      onTap: () => setState(() => _selectedQualityIndex = i),
                    ),
                  );
                },
              ),
            ),

            // Middle Body: Movie Single Row vs All-in-One vs 5-Col Custom Episodes Grid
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
                          ? _buildAllInOneCenter(clay, epNumbers.length)
                          : _buildCustomEpisodesGrid(clay, epNumbers)),
            ),

            // Bottom Action Bar
            _buildBottomBar(clay, epNumbers.length, canDownload),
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
    final sizeText = stream != null && stream.size > 0
        ? DownloadTask.formatBytes(stream.size)
        : (stream != null ? '${stream.format} Ready' : 'Waiting for stream');

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 16),
      children: [
        ClayTapScale(
          onTap: stream != null ? _startDownload : null,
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

  Widget _buildAllInOneCenter(ClayColors clay, int totalEp) {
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
              'All episodes • $totalEp episodes',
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
        final selected = _selectedEpisodes.contains(ep);
        final epText = ep.toString().padLeft(3, '0');

        return ClayTapScale(
          onTap: () {
            setState(() {
              if (selected) {
                _selectedEpisodes.remove(ep);
              } else {
                _selectedEpisodes.add(ep);
              }
            });
          },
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
                  'Episode',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: selected
                        ? Colors.white.withValues(alpha: 0.88)
                        : clay.textSecondary,
                    fontSize: 10.5,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _buildBottomBar(
    ClayColors clay,
    int totalEp,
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
                    onTap: () => setState(() => _isAllInOne = false),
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
                    onTap: _toggleSelectAll,
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 4,
                        vertical: 6,
                      ),
                      child: Text(
                        _selectedEpisodes.length >= totalEp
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
            mainAxisAlignment:
                widget.isSeries && _isAllInOne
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
