import 'package:flutter/material.dart';
import '../models/movie_models.dart';
import '../theme/clay_theme.dart';
import 'clay_widgets.dart';

Future<void> showClayServerBottomSheet(
  BuildContext context, {
  required AppServer activeServer,
  required ValueChanged<AppServer> onSelectServer,
}) {
  return showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    useSafeArea: true,
    builder: (ctx) {
      final clay = ctx.clay;
      final width = MediaQuery.sizeOf(ctx).width;
      final columns = width >= 680 ? 5 : 3;

      return Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 14),
        child: ClayContainer(
          radius: 30,
          depth: 1.2,
          color: clay.surface,
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // Soft Clay Drag Handle
              Center(
                child: Container(
                  width: 46,
                  height: 5,
                  decoration: ClayDecorations.inset(
                    clay,
                    color: clay.canvasDeep,
                    radius: 99,
                  ),
                ),
              ),
              const SizedBox(height: 14),
              Row(
                children: [
                  Container(
                    width: 5,
                    height: 20,
                    decoration:
                        ClayDecorations.crimsonOrb(radius: 99, depth: 0.4),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Choose Server',
                          style: TextStyle(
                            color: clay.textPrimary,
                            fontSize: 17,
                            fontWeight: FontWeight.w800,
                            letterSpacing: -0.2,
                          ),
                        ),
                        Text(
                          'Select streaming source for homepage',
                          style: TextStyle(
                            color: clay.textSecondary,
                            fontSize: 11.5,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                    ),
                  ),
                  ClayIconButton(
                    icon: Icons.close_rounded,
                    tooltip: 'Close',
                    size: 36,
                    onTap: () => Navigator.of(ctx).pop(),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: AppServer.values.length,
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: columns,
                  crossAxisSpacing: 12,
                  mainAxisSpacing: 12,
                  childAspectRatio: 0.94,
                ),
                itemBuilder: (_, index) {
                  final server = AppServer.values[index];
                  final selected = server == activeServer;
                  return _ClayServerGridTile(
                    server: server,
                    selected: selected,
                    onTap: () {
                      Navigator.of(ctx).pop();
                      onSelectServer(server);
                    },
                  );
                },
              ),
            ],
          ),
        ),
      );
    },
  );
}

class _ClayServerGridTile extends StatelessWidget {
  const _ClayServerGridTile({
    required this.server,
    required this.selected,
    required this.onTap,
  });

  final AppServer server;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final clay = context.clay;
    final selectedBg = Color.lerp(
      clay.surfaceElevated,
      server.accentColor,
      clay.isDark ? 0.24 : 0.14,
    )!;

    return ClayTapScale(
      onTap: onTap,
      pressedScale: 0.93,
      child: ClayContainer(
        radius: 20,
        depth: selected ? 1.05 : 0.72,
        color: selected ? selectedBg : clay.surfaceElevated,
        borderColor: selected
            ? server.accentColor.withValues(alpha: 0.85)
            : clay.specularBorder,
        glowColor: selected
            ? server.accentColor.withValues(alpha: 0.30)
            : clay.deepShadow,
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 10),
        child: Stack(
          children: [
            Center(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  ClayServerBadgeIcon(server: server, size: 40),
                  const SizedBox(height: 8),
                  Text(
                    server.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: clay.textPrimary,
                      fontSize: 12,
                      fontWeight: selected ? FontWeight.w800 : FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    server.badge,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: selected ? server.accentColor : clay.textMuted,
                      fontSize: 9.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            ),
            if (selected)
              Positioned(
                top: 0,
                right: 0,
                child: Container(
                  width: 16,
                  height: 16,
                  decoration: BoxDecoration(
                    color: server.accentColor,
                    shape: BoxShape.circle,
                    boxShadow: [
                      BoxShadow(
                        color: server.accentColor.withValues(alpha: 0.45),
                        blurRadius: 6,
                      ),
                    ],
                  ),
                  child: const Icon(
                    Icons.check_rounded,
                    size: 11,
                    color: Colors.white,
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
