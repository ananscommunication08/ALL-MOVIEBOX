import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

enum VideoAspectMode {
  fit(label: 'Fit', icon: Icons.fit_screen_rounded),
  fill(label: 'Fill', icon: Icons.open_in_full_rounded),
  stretch(label: 'Stretch', icon: Icons.swap_horiz_rounded),
  zoom(label: 'Zoom', icon: Icons.zoom_in_rounded),
  ratio16x9(label: '16:9', icon: Icons.crop_16_9_rounded),
  ratio4x3(label: '4:3', icon: Icons.crop_landscape_rounded);

  const VideoAspectMode({required this.label, required this.icon});
  final String label;
  final IconData icon;
}

class ClayPlayerCircleButton extends StatelessWidget {
  const ClayPlayerCircleButton({
    super.key,
    required this.icon,
    required this.onTap,
    this.tooltip,
    this.size = 44,
    this.iconSize = 21,
    this.isActive = false,
  });

  final IconData icon;
  final VoidCallback onTap;
  final String? tooltip;
  final double size;
  final double iconSize;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    final btn = ClayTapScale(
      onTap: onTap,
      pressedScale: 0.90,
      child: SizedBox(
        width: size < 48 ? 48 : size,
        height: size < 48 ? 48 : size,
        child: Center(
          child: Container(
            width: size,
            height: size,
            decoration: isActive
                ? ClayDecorations.coralOrb(radius: 999, depth: 0.85)
                : ClayDecorations.playerWhiteTile(radius: 999, depth: 0.85),
            child: Icon(
              icon,
              size: iconSize,
              color: ClayPalette.playerPlum,
            ),
          ),
        ),
      ),
    );
    if (tooltip != null) {
      return Tooltip(message: tooltip!, child: btn);
    }
    return btn;
  }
}

class ClayLabeledPlayerButton extends StatelessWidget {
  const ClayLabeledPlayerButton({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.isActive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        ClayPlayerCircleButton(
          icon: icon,
          onTap: onTap,
          tooltip: label,
          size: 46,
          iconSize: 22,
          isActive: isActive,
        ),
        const SizedBox(height: 3),
        Text(
          label,
          style: const TextStyle(
            color: Colors.white,
            fontSize: 11,
            fontWeight: FontWeight.w700,
            shadows: [
              Shadow(
                color: Colors.black54,
                blurRadius: 4,
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// Normal crisp labeled icon button (no puffy clay container) for Shorts Player.
class ClayShortsActionButton extends StatelessWidget {
  const ClayShortsActionButton({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.isActive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: label,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(8),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                icon,
                size: 27,
                color: isActive ? ClayPalette.coralPink : Colors.white,
                shadows: const [
                  Shadow(color: Colors.black54, blurRadius: 6),
                ],
              ),
              const SizedBox(height: 2),
              Text(
                label,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 10.5,
                  fontWeight: FontWeight.w700,
                  shadows: [
                    Shadow(color: Colors.black54, blurRadius: 4),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Normal crisp icon button without clay circle background for Mini-Player & Fullscreen.
class ClayCleanPlayerIconButton extends StatelessWidget {
  const ClayCleanPlayerIconButton({
    super.key,
    required this.icon,
    required this.onTap,
    required this.tooltip,
    this.iconSize = 24,
    this.isActive = false,
  });

  final IconData icon;
  final VoidCallback onTap;
  final String tooltip;
  final double iconSize;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(999),
        child: SizedBox(
          width: 48,
          height: 48,
          child: Center(
            child: Icon(
              icon,
              size: iconSize,
              color: isActive ? ClayPalette.coralPink : Colors.white,
              shadows: const [
                Shadow(color: Colors.black54, blurRadius: 6),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Normal thin video seekbar for Shorts Player.
class ClayThinSeekBar extends StatelessWidget {
  const ClayThinSeekBar({
    super.key,
    required this.position,
    required this.duration,
    required this.onSeek,
  });

  final Duration position;
  final Duration duration;
  final ValueChanged<Duration> onSeek;

  @override
  Widget build(BuildContext context) {
    final totalMs = duration.inMilliseconds;
    final posMs = totalMs > 0
        ? position.inMilliseconds.clamp(0, totalMs).toDouble()
        : 0.0;

    return SliderTheme(
      data: SliderTheme.of(context).copyWith(
        trackHeight: 2.5,
        thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 5.5),
        overlayShape: const RoundSliderOverlayShape(overlayRadius: 12),
        activeTrackColor: ClayPalette.coralPink,
        inactiveTrackColor: Colors.white.withValues(alpha: 0.35),
        thumbColor: Colors.white,
        overlayColor: ClayPalette.coralPink.withValues(alpha: 0.2),
      ),
      child: Slider(
        min: 0,
        max: totalMs > 0 ? totalMs.toDouble() : 1.0,
        value: posMs,
        onChanged: totalMs > 0
            ? (v) => onSeek(Duration(milliseconds: v.round()))
            : null,
      ),
    );
  }
}

class ClayPlayPauseSquircle extends StatelessWidget {
  const ClayPlayPauseSquircle({
    super.key,
    required this.isPlaying,
    required this.onTap,
    this.size = 66,
    this.radius = 22,
  });

  final bool isPlaying;
  final VoidCallback onTap;
  final double size;
  final double radius;

  @override
  Widget build(BuildContext context) {
    return ClayTapScale(
      onTap: onTap,
      pressedScale: 0.90,
      child: Container(
        width: size,
        height: size,
        decoration: ClayDecorations.coralOrb(radius: radius, depth: 1.05),
        child: Icon(
          isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded,
          color: ClayPalette.playerPlum,
          size: size * 0.52,
        ),
      ),
    );
  }
}

class ClayPlayerProgressBar extends StatelessWidget {
  const ClayPlayerProgressBar({
    super.key,
    required this.position,
    required this.duration,
    required this.onSeek,
    this.height = 9,
  });

  final Duration position;
  final Duration duration;
  final ValueChanged<Duration> onSeek;
  final double height;

  @override
  Widget build(BuildContext context) {
    final totalMs = duration.inMilliseconds;
    final fraction = totalMs > 0
        ? (position.inMilliseconds / totalMs).clamp(0.0, 1.0)
        : 0.0;

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxWidth = constraints.maxWidth > 0 ? constraints.maxWidth : 1.0;

        void seekAt(Offset localPos) {
          if (totalMs <= 0) return;
          final pct = (localPos.dx / maxWidth).clamp(0.0, 1.0);
          onSeek(Duration(milliseconds: (totalMs * pct).round()));
        }

        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTapDown: (d) => seekAt(d.localPosition),
          onHorizontalDragUpdate: (d) => seekAt(d.localPosition),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 10),
            child: Container(
              height: height,
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.85),
                borderRadius: BorderRadius.circular(999),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.25),
                    offset: const Offset(0, 2),
                    blurRadius: 4,
                  ),
                ],
              ),
              child: Align(
                alignment: Alignment.centerLeft,
                child: FractionallySizedBox(
                  widthFactor: fraction,
                  child: Container(
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(999),
                      gradient: const LinearGradient(
                        colors: [
                          ClayPalette.coralPinkLight,
                          ClayPalette.coralPink,
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

/// Bottom Clay Settings Sheet for Portrait Shorts Player (Screenshot 5)
class ClayShortsSettingsSheet extends StatefulWidget {
  const ClayShortsSettingsSheet({
    super.key,
    required this.streams,
    required this.selectedStream,
    required this.onSelectStream,
    required this.dubs,
    required this.selectedDubIndex,
    required this.onSelectDub,
  });

  final List<MovieStream> streams;
  final MovieStream? selectedStream;
  final ValueChanged<MovieStream> onSelectStream;
  final List<DubLanguage> dubs;
  final int selectedDubIndex;
  final ValueChanged<int> onSelectDub;

  @override
  State<ClayShortsSettingsSheet> createState() =>
      _ClayShortsSettingsSheetState();
}

class _ClayShortsSettingsSheetState extends State<ClayShortsSettingsSheet> {
  int _tabIndex = 0;

  @override
  Widget build(BuildContext context) {
    final dubLabels = widget.dubs.isNotEmpty
        ? widget.dubs.map((d) => d.displayName).toList()
        : const ['Original'];

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: Container(
          decoration: BoxDecoration(
            color: ClayPalette.playerLavender,
            borderRadius: BorderRadius.circular(10),
            boxShadow: [
              BoxShadow(
                color: ClayPalette.playerPlum.withValues(alpha: 0.28),
                offset: const Offset(0, 10),
                blurRadius: 24,
              ),
            ],
          ),
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 44,
                height: 5,
                decoration: BoxDecoration(
                  color: const Color(0xFFB7AEDF),
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
              const SizedBox(height: 16),
              _ClayInsetTabPair(
                leftLabel: 'Quality',
                leftIcon: Icons.hd_outlined,
                rightLabel: 'Audio',
                rightIcon: Icons.volume_up_rounded,
                activeIndex: _tabIndex,
                onChanged: (idx) => setState(() => _tabIndex = idx),
              ),
              const SizedBox(height: 14),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(6),
                decoration: BoxDecoration(
                  color: ClayPalette.playerLavenderDeep,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: _tabIndex == 0
                    ? _buildOptionsPillRow(
                        labels: widget.streams.isNotEmpty
                            ? widget.streams.map((s) => s.displayLabel).toList()
                            : const ['720p'],
                        selectedIndex: widget.streams.isNotEmpty
                            ? widget.streams
                                .indexWhere(
                                    (s) => s.url == widget.selectedStream?.url)
                                .clamp(0, widget.streams.length - 1)
                            : 0,
                        onTapIndex: (idx) {
                          if (idx < widget.streams.length) {
                            widget.onSelectStream(widget.streams[idx]);
                          }
                          Navigator.of(context).pop();
                        },
                      )
                    : _buildOptionsPillRow(
                        labels: dubLabels,
                        selectedIndex: widget.selectedDubIndex
                            .clamp(0, dubLabels.length - 1),
                        onTapIndex: (idx) {
                          if (widget.dubs.isNotEmpty) {
                            widget.onSelectDub(idx);
                          }
                          Navigator.of(context).pop();
                        },
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildOptionsPillRow({
    required List<String> labels,
    required int selectedIndex,
    required ValueChanged<int> onTapIndex,
  }) {
    return Row(
      children: List.generate(labels.length, (i) {
        final active = i == selectedIndex;
        return Expanded(
          child: ClayTapScale(
            onTap: () => onTapIndex(i),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 160),
              height: 44,
              alignment: Alignment.center,
              decoration: active
                  ? ClayDecorations.coralOrb(radius: 6, depth: 0.75)
                  : null,
              child: Text(
                labels[i],
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(
                  color: ClayPalette.playerPlum,
                  fontSize: 13.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ),
        );
      }),
    );
  }
}

/// Bottom Aspect Ratio Sheet for Shorts Player.
class ClayShortsAspectSheet extends StatelessWidget {
  const ClayShortsAspectSheet({
    super.key,
    required this.activeMode,
    required this.onSelectMode,
  });

  final VideoAspectMode activeMode;
  final ValueChanged<VideoAspectMode> onSelectMode;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
        child: Container(
          decoration: BoxDecoration(
            color: ClayPalette.playerLavender,
            borderRadius: BorderRadius.circular(10),
          ),
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 44,
                height: 5,
                decoration: BoxDecoration(
                  color: const Color(0xFFB7AEDF),
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
              const SizedBox(height: 12),
              const Text(
                'Aspect ratio',
                style: TextStyle(
                  color: ClayPalette.playerPlum,
                  fontSize: 15.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 14),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: VideoAspectMode.values.length,
                gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: 3,
                  mainAxisSpacing: 10,
                  crossAxisSpacing: 10,
                  childAspectRatio: 1.15,
                ),
                itemBuilder: (context, idx) {
                  final mode = VideoAspectMode.values[idx];
                  final selected = mode == activeMode;
                  return ClayTapScale(
                    onTap: () {
                      onSelectMode(mode);
                      Navigator.of(context).pop();
                    },
                    child: Container(
                      decoration: selected
                          ? ClayDecorations.coralOrb(radius: 8, depth: 0.85)
                          : ClayDecorations.playerWhiteTile(
                              radius: 8,
                              depth: 0.75,
                            ),
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(
                            mode.icon,
                            size: 20,
                            color: ClayPalette.playerPlum,
                          ),
                          const SizedBox(height: 5),
                          Text(
                            mode.label,
                            style: const TextStyle(
                              color: ClayPalette.playerPlum,
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Right-Side Clay Settings Panel for Landscape Movie & Series Player (Screenshot 2)
class ClayLandscapeSettingsPanel extends StatefulWidget {
  const ClayLandscapeSettingsPanel({
    super.key,
    required this.streams,
    required this.selectedStream,
    required this.onSelectStream,
    required this.dubs,
    required this.selectedDubIndex,
    required this.onSelectDub,
  });

  final List<MovieStream> streams;
  final MovieStream? selectedStream;
  final ValueChanged<MovieStream> onSelectStream;
  final List<DubLanguage> dubs;
  final int selectedDubIndex;
  final ValueChanged<int> onSelectDub;

  @override
  State<ClayLandscapeSettingsPanel> createState() =>
      _ClayLandscapeSettingsPanelState();
}

class _ClayLandscapeSettingsPanelState
    extends State<ClayLandscapeSettingsPanel> {
  int _tabIndex = 0;

  @override
  Widget build(BuildContext context) {
    final qualityList = widget.streams;
    final dubLabels = widget.dubs.isNotEmpty
        ? widget.dubs.map((d) => d.displayName).toList()
        : const ['Original'];

    return Container(
      width: 274,
      margin: const EdgeInsets.fromLTRB(0, 12, 12, 12),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: ClayPalette.playerLavender,
        borderRadius: BorderRadius.circular(10),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.32),
            offset: const Offset(-4, 6),
            blurRadius: 20,
          ),
        ],
      ),
      child: Column(
        children: [
          _ClayInsetTabPair(
            leftLabel: 'Quality',
            rightLabel: 'Audio',
            activeIndex: _tabIndex,
            onChanged: (idx) => setState(() => _tabIndex = idx),
          ),
          const SizedBox(height: 14),
          Expanded(
            child: _tabIndex == 0
                ? GridView.builder(
                    itemCount: qualityList.isNotEmpty ? qualityList.length : 1,
                    gridDelegate:
                        const SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: 2,
                      mainAxisSpacing: 12,
                      crossAxisSpacing: 12,
                      childAspectRatio: 1.15,
                    ),
                    itemBuilder: (context, idx) {
                      if (qualityList.isEmpty) {
                        return const _SquareClayTile(
                          label: '720p',
                          selected: true,
                        );
                      }
                      final s = qualityList[idx];
                      final active = widget.selectedStream?.url == s.url;
                      return ClayTapScale(
                        onTap: () => widget.onSelectStream(s),
                        child: _SquareClayTile(
                          label: s.displayLabel,
                          selected: active,
                        ),
                      );
                    },
                  )
                : GridView.builder(
                    itemCount: dubLabels.length,
                    gridDelegate:
                        const SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: 2,
                      mainAxisSpacing: 12,
                      crossAxisSpacing: 12,
                      childAspectRatio: 1.15,
                    ),
                    itemBuilder: (context, idx) {
                      final active = idx == widget.selectedDubIndex;
                      return ClayTapScale(
                        onTap: () {
                          if (widget.dubs.isNotEmpty) {
                            widget.onSelectDub(idx);
                          }
                        },
                        child: _SquareClayTile(
                          label: dubLabels[idx],
                          selected: active,
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}

/// Right-Side Clay Aspect Ratio Panel for Landscape Player (Screenshot 4)
class ClayLandscapeAspectPanel extends StatelessWidget {
  const ClayLandscapeAspectPanel({
    super.key,
    required this.activeMode,
    required this.onSelectMode,
  });

  final VideoAspectMode activeMode;
  final ValueChanged<VideoAspectMode> onSelectMode;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 288,
      constraints: const BoxConstraints(maxHeight: 288),
      margin: const EdgeInsets.fromLTRB(0, 12, 12, 12),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: ClayPalette.playerLavender,
        borderRadius: BorderRadius.circular(10),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.32),
            offset: const Offset(-4, 6),
            blurRadius: 20,
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Padding(
            padding: EdgeInsets.only(top: 2, bottom: 14),
            child: Text(
              'Aspect ratio',
              style: TextStyle(
                color: ClayPalette.playerPlum,
                fontSize: 15,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
          Expanded(
            child: GridView.builder(
              itemCount: VideoAspectMode.values.length,
              gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                crossAxisCount: 3,
                mainAxisSpacing: 10,
                crossAxisSpacing: 10,
                childAspectRatio: 0.96,
              ),
              itemBuilder: (context, idx) {
                final mode = VideoAspectMode.values[idx];
                final selected = mode == activeMode;
                return ClayTapScale(
                  onTap: () => onSelectMode(mode),
                  child: Container(
                    decoration: selected
                        ? ClayDecorations.coralOrb(radius: 8, depth: 0.85)
                        : ClayDecorations.playerWhiteTile(
                            radius: 8,
                            depth: 0.75,
                          ),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Icon(
                          mode.icon,
                          size: 21,
                          color: ClayPalette.playerPlum,
                        ),
                        const SizedBox(height: 6),
                        Text(
                          mode.label,
                          style: const TextStyle(
                            color: ClayPalette.playerPlum,
                            fontSize: 12,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

/// Episodes Picker (Used in Right Panel for Series & Bottom Sheet for Shorts/Detail)
class ClayEpisodesPickerContent extends StatefulWidget {
  const ClayEpisodesPickerContent({
    super.key,
    required this.seasons,
    required this.selectedSeason,
    required this.onSelectSeason,
    required this.episodeNumbers,
    required this.selectedEpisode,
    required this.onSelectEpisode,
    this.crossAxisCount = 5,
  });

  final List<SeasonInfo> seasons;
  final int selectedSeason;
  final ValueChanged<int> onSelectSeason;
  final List<int> episodeNumbers;
  final int selectedEpisode;
  final ValueChanged<int> onSelectEpisode;
  final int crossAxisCount;

  @override
  State<ClayEpisodesPickerContent> createState() =>
      _ClayEpisodesPickerContentState();
}

class _ClayEpisodesPickerContentState extends State<ClayEpisodesPickerContent> {
  static const int _pageSize = 25;
  int _selectedRangeIndex = 0;

  @override
  void initState() {
    super.initState();
    _syncRangeWithSelectedEpisode();
  }

  @override
  void didUpdateWidget(covariant ClayEpisodesPickerContent oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.selectedSeason != widget.selectedSeason ||
        oldWidget.episodeNumbers.length != widget.episodeNumbers.length) {
      _syncRangeWithSelectedEpisode();
    }
  }

  void _syncRangeWithSelectedEpisode() {
    if (widget.episodeNumbers.length <= _pageSize) {
      _selectedRangeIndex = 0;
      return;
    }
    final idx = widget.episodeNumbers.indexOf(widget.selectedEpisode);
    _selectedRangeIndex = idx >= 0 ? idx ~/ _pageSize : 0;
  }

  String _rangeLabel(int startIdx, int endIdx) {
    final firstEp = widget.episodeNumbers[startIdx].toString().padLeft(2, '0');
    final lastEp = widget.episodeNumbers[endIdx - 1].toString().padLeft(2, '0');
    return '$firstEp-$lastEp';
  }

  @override
  Widget build(BuildContext context) {
    final total = widget.episodeNumbers.length;
    final showRangeTabs = total > _pageSize;
    final totalChunks = showRangeTabs ? (total / _pageSize).ceil() : 1;
    final safeChunk = _selectedRangeIndex.clamp(0, totalChunks - 1);

    final List<int> visibleEpisodes;
    if (showRangeTabs) {
      final start = safeChunk * _pageSize;
      final end = (start + _pageSize).clamp(0, total);
      visibleEpisodes = widget.episodeNumbers.sublist(start, end);
    } else {
      visibleEpisodes = widget.episodeNumbers;
    }

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Center(
          child: Text(
            'Episodes',
            style: TextStyle(
              color: ClayPalette.playerPlum,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        if (widget.seasons.length > 1) ...[
          const SizedBox(height: 10),
          SizedBox(
            height: 34,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: widget.seasons.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, idx) {
                final s = widget.seasons[idx];
                final active = s.seasonNumber == widget.selectedSeason;
                return ClayTapScale(
                  onTap: () => widget.onSelectSeason(s.seasonNumber),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    alignment: Alignment.center,
                    decoration: active
                        ? ClayDecorations.coralOrb(radius: 6, depth: 0.6)
                        : ClayDecorations.playerWhiteTile(
                            radius: 6,
                            depth: 0.6,
                          ),
                    child: Text(
                      'Season ${s.seasonNumber}',
                      style: const TextStyle(
                        color: ClayPalette.playerPlum,
                        fontSize: 12.5,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
        if (showRangeTabs) ...[
          const SizedBox(height: 8),
          SizedBox(
            height: 32,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: totalChunks,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (context, chunkIdx) {
                final start = chunkIdx * _pageSize;
                final end = (start + _pageSize).clamp(0, total);
                final active = chunkIdx == safeChunk;
                return ClayTapScale(
                  onTap: () => setState(() => _selectedRangeIndex = chunkIdx),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12),
                    alignment: Alignment.center,
                    decoration: active
                        ? ClayDecorations.coralOrb(radius: 6, depth: 0.6)
                        : ClayDecorations.playerWhiteTile(
                            radius: 6,
                            depth: 0.6,
                          ),
                    child: Text(
                      _rangeLabel(start, end),
                      style: const TextStyle(
                        color: ClayPalette.playerPlum,
                        fontSize: 12,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
        const SizedBox(height: 10),
        Flexible(
          fit: FlexFit.loose,
          child: LayoutBuilder(
            builder: (context, constraints) {
              const spacing = 6.0;
              final gridW =
                  constraints.maxWidth > 0 ? constraints.maxWidth : 320.0;
              final tileW =
                  (gridW - (spacing * (widget.crossAxisCount - 1))) /
                      widget.crossAxisCount;
              final fixedRows = widget.crossAxisCount == 5
                  ? 5
                  : (visibleEpisodes.length / widget.crossAxisCount)
                      .ceil()
                      .clamp(1, 7);
              final availH = constraints.maxHeight.isFinite
                  ? constraints.maxHeight
                  : (fixedRows * 46.0 + spacing * (fixedRows - 1));
              final rowH =
                  ((availH - spacing * (fixedRows - 1)) / fixedRows)
                      .clamp(34.0, 46.0);
              final totalGridHeight =
                  (rowH * fixedRows) + (spacing * (fixedRows - 1));
              final childRatio = (tileW / rowH).clamp(0.75, 3.2);
              final fitsWithoutScroll = totalGridHeight <= availH + 0.5;

              return SizedBox(
                height: fitsWithoutScroll ? totalGridHeight : availH,
                child: GridView.builder(
                  physics: fitsWithoutScroll
                      ? const NeverScrollableScrollPhysics()
                      : const ClampingScrollPhysics(),
                  padding: EdgeInsets.zero,
                  itemCount: visibleEpisodes.length,
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: widget.crossAxisCount,
                    mainAxisSpacing: spacing,
                    crossAxisSpacing: spacing,
                    childAspectRatio: childRatio,
                  ),
                  itemBuilder: (context, idx) {
                    final ep = visibleEpisodes[idx];
                    final active = ep == widget.selectedEpisode;
                    return ClayTapScale(
                      onTap: () => widget.onSelectEpisode(ep),
                      child: Container(
                        alignment: Alignment.center,
                        decoration: active
                            ? ClayDecorations.coralOrb(radius: 6, depth: 0.7)
                            : ClayDecorations.playerWhiteTile(
                                radius: 6,
                                depth: 0.65,
                              ),
                        child: Text(
                          '$ep',
                          style: const TextStyle(
                            color: ClayPalette.playerPlum,
                            fontSize: 18,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ),
                    );
                  },
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

class _ClayInsetTabPair extends StatelessWidget {
  const _ClayInsetTabPair({
    required this.leftLabel,
    required this.rightLabel,
    required this.activeIndex,
    required this.onChanged,
    this.leftIcon,
    this.rightIcon,
  });

  final String leftLabel;
  final String rightLabel;
  final int activeIndex;
  final ValueChanged<int> onChanged;
  final IconData? leftIcon;
  final IconData? rightIcon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(5),
      decoration: BoxDecoration(
        color: ClayPalette.playerLavenderDeep,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        children: [
          Expanded(
            child: _TabPill(
              label: leftLabel,
              icon: leftIcon,
              active: activeIndex == 0,
              onTap: () => onChanged(0),
            ),
          ),
          Expanded(
            child: _TabPill(
              label: rightLabel,
              icon: rightIcon,
              active: activeIndex == 1,
              onTap: () => onChanged(1),
            ),
          ),
        ],
      ),
    );
  }
}

class _TabPill extends StatelessWidget {
  const _TabPill({
    required this.label,
    required this.active,
    required this.onTap,
    this.icon,
  });

  final String label;
  final bool active;
  final VoidCallback onTap;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    return ClayTapScale(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 160),
        height: 40,
        alignment: Alignment.center,
        decoration: active
            ? ClayDecorations.coralOrb(radius: 6, depth: 0.75)
            : null,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (icon != null) ...[
              Icon(icon, size: 16, color: ClayPalette.playerPlum),
              const SizedBox(width: 6),
            ],
            Text(
              label,
              style: const TextStyle(
                color: ClayPalette.playerPlum,
                fontSize: 13.5,
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _SquareClayTile extends StatelessWidget {
  const _SquareClayTile({
    required this.label,
    required this.selected,
  });

  final String label;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8),
      alignment: Alignment.center,
      decoration: selected
          ? ClayDecorations.coralOrb(radius: 8, depth: 0.85)
          : ClayDecorations.playerWhiteTile(radius: 8, depth: 0.75),
      child: Text(
        label,
        maxLines: 2,
        textAlign: TextAlign.center,
        overflow: TextOverflow.ellipsis,
        style: const TextStyle(
          color: ClayPalette.playerPlum,
          fontSize: 14,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }
}
