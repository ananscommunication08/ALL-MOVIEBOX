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

      return SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(12, 0, 12, 14),
          child: ClayContainer(
            radius: 10,
            depth: 1.2,
            color: clay.surface,
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 18),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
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
              const SizedBox(height: 12),
              Text(
                'Choose Server',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 17.5,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.2,
                ),
              ),
              const SizedBox(height: 14),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: AppServer.values.length,
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: columns,
                  crossAxisSpacing: 10,
                  mainAxisSpacing: 10,
                  childAspectRatio: 0.96,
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
        radius: 8,
        depth: selected ? 1.05 : 0.72,
        color: selected ? selectedBg : clay.surfaceElevated,
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 10),
        child: Center(
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              ClayServerBadgeIcon(server: server, size: 42),
              const SizedBox(height: 10),
              Text(
                server.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: clay.textPrimary,
                  fontSize: 12.5,
                  fontWeight: selected ? FontWeight.w800 : FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
