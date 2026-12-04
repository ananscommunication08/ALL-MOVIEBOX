import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:moviebox_clay/main.dart';

void main() {
  testWidgets(
      'MovieBox Claymorphism homepage defaults to light theme, toggles theme, and opens bottom server sheet',
      (WidgetTester tester) async {
    await tester.pumpWidget(const MovieBoxClayApp(autoLoadOnInit: false));
    await tester.pumpAndSettle();

    // Default theme is Light
    final scaffoldContext = tester.element(find.byType(Scaffold));
    expect(Theme.of(scaffoldContext).brightness, Brightness.light);

    // Header brand + server switcher present; MovieBox filter chips absent
    expect(find.text('MovieBox'), findsOneWidget);
    expect(find.text('Switch Server'), findsOneWidget);
    expect(find.text('All'), findsNothing);
    expect(find.text('Movies'), findsNothing);
    expect(find.text('Series'), findsNothing);

    // All 4 top header action icons exist
    expect(find.byTooltip('Search'), findsOneWidget);
    expect(find.byTooltip('Downloads'), findsOneWidget);
    expect(find.byTooltip('Watch History'), findsOneWidget);
    expect(find.byTooltip('Toggle Theme'), findsOneWidget);

    // Tap 4th icon to switch to Dark theme
    await tester.tap(find.byTooltip('Toggle Theme'));
    await tester.pumpAndSettle();
    final darkContext = tester.element(find.byType(Scaffold));
    expect(Theme.of(darkContext).brightness, Brightness.dark);

    // Tap Server pill to open bottom sheet without VSKit
    await tester.tap(find.text('Switch Server'));
    await tester.pumpAndSettle();
    expect(find.text('Choose Server'), findsOneWidget);
    expect(find.text('Lookr'), findsWidgets);
    expect(find.text('Story TV'), findsOneWidget);
    expect(find.text('FreeReels'), findsOneWidget);
    expect(find.text('JioSaavn'), findsOneWidget);
    expect(find.text('VSKit'), findsNothing);

    // Close bottom sheet cleanly
    await tester.tap(find.byTooltip('Close'));
    await tester.pumpAndSettle();
    expect(find.text('Choose Server'), findsNothing);
  });
}
