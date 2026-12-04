import 'package:flutter_test/flutter_test.dart';
import 'package:moviebox_clay/main.dart';

void main() {
  testWidgets('MovieBox Claymorphism homepage renders header and filter chips',
      (WidgetTester tester) async {
    await tester.pumpWidget(const MovieBoxClayApp(autoLoadOnInit: false));
    await tester.pumpAndSettle();

    expect(find.text('MovieBox'), findsOneWidget);
    expect(find.text('Switch Server'), findsOneWidget);
    expect(find.text('All'), findsOneWidget);
    expect(find.text('Movies'), findsOneWidget);
    expect(find.text('Series'), findsOneWidget);
  });
}
