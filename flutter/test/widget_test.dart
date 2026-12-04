import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:moviebox_clay/main.dart';
import 'package:moviebox_clay/models/movie_models.dart';
import 'package:moviebox_clay/services/jiosaavn_api_service.dart';
import 'package:moviebox_clay/theme/clay_theme.dart';
import 'package:moviebox_clay/widgets/clay_movie_row.dart';

void main() {
  testWidgets(
      'MovieBox Claymorphism homepage defaults to light theme, toggles theme, opens bottom server sheet, and opens Search',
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

    // Tap Search icon opens SearchScreen with server pills and text input
    await tester.tap(find.byTooltip('Search'));
    await tester.pumpAndSettle();
    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('Popular Searches'), findsOneWidget);
    expect(find.text('Go'), findsOneWidget);
  });

  test('movieLanguageBadge only returns language for Movies and null otherwise',
      () {
    const hindiMovie = MovieItem(
      id: 'm1',
      title: 'Action Hero',
      genre: 'Action, Thriller',
      country: 'India',
      subjectType: 1,
      dubs: [DubLanguage(subjectId: 'm1', lanName: 'Hindi Dub')],
    );
    expect(hindiMovie.movieLanguageBadge, 'Hindi');

    const englishMovie = MovieItem(
      id: 'm2',
      title: 'Night Pursuit',
      genre: 'Action',
      country: 'United States',
      subjectType: 1,
    );
    expect(englishMovie.movieLanguageBadge, 'English');

    const seriesItem = MovieItem(
      id: 's1',
      title: 'Modern Drama Series',
      genre: 'Drama',
      country: 'Korea',
      isSeries: true,
      subjectType: 2,
      dubs: [DubLanguage(subjectId: 's1', lanName: 'Hindi')],
    );
    expect(seriesItem.movieLanguageBadge, isNull);

    const storyTvItem = MovieItem(
      id: 'st1',
      title: 'Billionaire Return',
      genre: 'Modern Drama',
      corner: '24 Eps',
      isShort: true,
      isSeries: true,
      isStoryTvServer: true,
      subjectType: 7,
    );
    expect(storyTvItem.movieLanguageBadge, isNull);

    const freeReelsItem = MovieItem(
      id: 'fr1',
      title: 'CEO Secret Wife',
      genre: 'Romance',
      isShort: true,
      isSeries: true,
      isFreeReelsServer: true,
      subjectType: 7,
    );
    expect(freeReelsItem.movieLanguageBadge, isNull);
  });

  testWidgets(
      'Portrait cards show only title under poster, language tag only on movies, and no extra/EP/Shorts tags',
      (WidgetTester tester) async {
    const movie = MovieItem(
      id: 'm10',
      title: 'Jawan',
      genre: 'Action, Drama',
      releaseYear: '2023',
      rating: '8.5',
      corner: 'HD Dubbed',
      country: 'India',
      subjectType: 1,
    );

    const shortDrama = MovieItem(
      id: 'sd10',
      title: 'Secret Boss',
      genre: 'Modern Drama',
      releaseYear: '2026',
      corner: '12 Eps',
      isShort: true,
      isSeries: true,
      isFreeReelsServer: true,
      subjectType: 7,
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: Row(
            children: [
              ClayPortraitMovieCard(movie: movie, onTap: () {}),
              ClayPortraitMovieCard(movie: shortDrama, onTap: () {}),
            ],
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Jawan'), findsOneWidget);
    expect(find.text('Hindi'), findsOneWidget);
    expect(find.text('Secret Boss'), findsOneWidget);

    expect(find.text('Shorts'), findsNothing);
    expect(find.text('12 Eps'), findsNothing);
    expect(find.text('HD Dubbed'), findsNothing);
    expect(find.text('Modern Drama'), findsNothing);
    expect(find.text('Action, Drama'), findsNothing);
    expect(find.text('8.5'), findsNothing);
    expect(find.text('2023'), findsNothing);
  });

  test('JioSaavnApiService.decryptMediaUrl handles invalid inputs gracefully',
      () {
    expect(JioSaavnApiService.decryptMediaUrl(''), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('not_valid_base64!!'), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('AQID'), isNull);
  });
}
