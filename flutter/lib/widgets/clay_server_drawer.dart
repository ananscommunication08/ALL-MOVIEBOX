import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayServerDrawer extends StatefulWidget {
  const ClayServerDrawer({
    super.key,
    required this.isOpen,
    required this.activeServer,
    required this.onSelectServer,
    required this.onDismiss,
  });

  final bool isOpen;
  final AppServer activeServer;
  final ValueChanged<AppServer> onSelectServer;
  final VoidCallback onDismiss;

  @override
  State<ClayServerDrawer> createState() => _ClayServerDrawerState();
}

class _ClayServerDrawerState extends State<ClayServerDrawer>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 240),
    value: widget.isOpen ? 1.0 : 0.0,
  );

  late final Animation<double> _curve = CurvedAnimation(
    parent: _controller,
    curve: Curves.easeOutCubic,
    reverseCurve: Curves.easeInCubic,
  );

  @override
  void didUpdateWidget(covariant ClayServerDrawer oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.isOpen != oldWidget.isOpen) {
      if (widget.isOpen) {
        _controller.forward();
      } else {
        _controller.reverse();
      }
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: _curve,
      builder: (context, _) {
        if (_curve.value == 0.0 && !widget.isOpen) {
          return const SizedBox.shrink();
        }

        final drawerWidth =
            (MediaQuery.sizeOf(context).width * 0.34).clamp(112.0, 152.0);
        final t = _curve.value;
        final rightOffset = (1.0 - t) * (-drawerWidth - 24);

        return IgnorePointer(
          ignoring: !widget.isOpen,
          child: Stack(
            children: [
              Opacity(
                opacity: t,
                child: GestureDetector(
                  onTap: widget.onDismiss,
                  child: Container(
                    color: Colors.black.withValues(alpha: 0.48),
                  ),
                ),
              ),
              Positioned(
                top: 0,
                bottom: 0,
                right: rightOffset,
                width: drawerWidth,
                child: SafeArea(
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(0, 12, 10, 12),
                    child: ClayContainer(
                      radius: 26,
                      depth: 1.1,
                      color: ClayPalette.claySurface.withValues(alpha: 0.94),
                      padding: const EdgeInsets.symmetric(
                          horizontal: 10, vertical: 14),
                      child: Column(
                        children: [
                          const Text(
                            'SERVERS',
                            style: TextStyle(
                              color: ClayPalette.textSecondary,
                              fontSize: 10.5,
                              fontWeight: FontWeight.w800,
                              letterSpacing: 1.2,
                            ),
                          ),
                          const SizedBox(height: 10),
                          Expanded(
                            child: ListView.separated(
                              itemCount: AppServer.values.length,
                              separatorBuilder: (_, __) =>
                                  const SizedBox(height: 12),
                              itemBuilder: (context, index) {
                                final server = AppServer.values[index];
                                final selected = server == widget.activeServer;
                                return _ClayServerSquareTile(
                                  server: server,
                                  selected: selected,
                                  onTap: () => widget.onSelectServer(server),
                                );
                              },
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _ClayServerSquareTile extends StatelessWidget {
  const _ClayServerSquareTile({
    required this.server,
    required this.selected,
    required this.onTap,
  });

  final AppServer server;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ClayTapScale(
      onTap: onTap,
      pressedScale: 0.93,
      child: AspectRatio(
        aspectRatio: 1,
        child: ClayContainer(
          radius: 18,
          depth: selected ? 1.0 : 0.65,
          color: selected
              ? Color.lerp(ClayPalette.claySurfaceElevated,
                  server.accentColor, 0.24)!
              : ClayPalette.claySurfaceElevated,
          borderColor: selected
              ? server.accentColor.withValues(alpha: 0.85)
              : ClayPalette.specularBorder,
          glowColor: selected
              ? server.accentColor.withValues(alpha: 0.36)
              : ClayPalette.deepShadow,
          padding: const EdgeInsets.all(6),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              ClayServerBadgeIcon(server: server, size: 36),
              const SizedBox(height: 6),
              Text(
                server.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: selected
                      ? Colors.white
                      : ClayPalette.textSecondary,
                  fontSize: 11,
                  fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
