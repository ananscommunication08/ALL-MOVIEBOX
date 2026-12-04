import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

class ClayServerDrawer extends StatelessWidget {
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
  Widget build(BuildContext context) {
    final drawerWidth =
        (MediaQuery.sizeOf(context).width * 0.34).clamp(112.0, 152.0);

    return IgnorePointer(
      ignoring: !isOpen,
      child: Stack(
        children: [
          AnimatedOpacity(
            opacity: isOpen ? 1 : 0,
            duration: const Duration(milliseconds: 220),
            child: GestureDetector(
              onTap: onDismiss,
              child: Container(
                color: Colors.black.withValues(alpha: 0.48),
              ),
            ),
          ),
          AnimatedPositioned(
            duration: const Duration(milliseconds: 260),
            curve: Curves.easeOutCubic,
            top: 0,
            bottom: 0,
            right: isOpen ? 0 : -drawerWidth - 24,
            width: drawerWidth,
            child: SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(0, 12, 10, 12),
                child: ClayContainer(
                  radius: 26,
                  depth: 1.1,
                  color: ClayPalette.claySurface.withValues(alpha: 0.94),
                  padding:
                      const EdgeInsets.symmetric(horizontal: 10, vertical: 14),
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
                            final selected = server == activeServer;
                            return _ClayServerSquareTile(
                              server: server,
                              selected: selected,
                              onTap: () => onSelectServer(server),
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
