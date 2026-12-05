import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:moviebox_clay/main.dart';
import 'package:moviebox_clay/models/movie_models.dart';
import 'package:moviebox_clay/screens/download_picker_screen.dart';
import 'package:moviebox_clay/screens/downloads_screen.dart';
import 'package:moviebox_clay/screens/music_player_screen.dart';
import 'package:moviebox_clay/screens/player_detail_screen.dart';
import 'package:moviebox_clay/screens/search_screen.dart';
import 'package:moviebox_clay/screens/watch_history_screen.dart';
import 'package:moviebox_clay/services/app_storage_service.dart';
import 'package:moviebox_clay/services/download_manager.dart';
import 'package:moviebox_clay/services/jiosaavn_api_service.dart';
import 'package:moviebox_clay/theme/clay_theme.dart';
import 'package:moviebox_clay/widgets/clay_hero_carousel.dart';
import 'package:moviebox_clay/widgets/clay_movie_grid.dart';
import 'package:moviebox_clay/widgets/clay_movie_row.dart';
import 'package:moviebox_clay/widgets/clay_player_overlays.dart';
import 'package:moviebox_clay/widgets/clay_widgets.dart';

void main() {
  testWidgets(
      'MovieBox Claymorphism homepage defaults to light theme, toggles theme, opens bottom server sheet, and opens clean Search without filter chips',
      (WidgetTester tester) async {
    await tester.pumpWidget(const MovieBoxClayApp(autoLoadOnInit: false));
    await tester.pumpAndSettle();

    // Default theme is Light
    final scaffoldContext = tester.element(find.byType(Scaffold));
    expect(Theme.of(scaffoldContext).brightness, Brightness.light);

    // Header removed; floating bottom nav shows ONLY circular server icon in center (no text, no arrow)
    expect(find.byTooltip('Switch Server'), findsOneWidget);
    expect(find.byType(ClayServerBadgeIcon), findsOneWidget);
    expect(find.text('MovieBox'), findsNothing);
    expect(find.byIcon(Icons.keyboard_arrow_up_rounded), findsNothing);
    expect(find.text('All'), findsNothing);
    expect(find.text('Movies'), findsNothing);
    expect(find.text('Series'), findsNothing);

    // All 4 floating bottom nav action icons exist (Search & History left, Downloads & Theme right)
    expect(find.byTooltip('Search'), findsOneWidget);
    expect(find.byTooltip('Watch History'), findsOneWidget);
    expect(find.byTooltip('Downloads'), findsOneWidget);
    expect(find.byTooltip('Toggle Theme'), findsOneWidget);

    // Tap Theme icon to switch to Dark theme
    await tester.tap(find.byTooltip('Toggle Theme'));
    await tester.pumpAndSettle();
    final darkContext = tester.element(find.byType(Scaffold));
    expect(Theme.of(darkContext).brightness, Brightness.dark);

    // Tap center Server icon to open bottom sheet without subtitle, close button, VSKit, tags, or check tick
    await tester.tap(find.byTooltip('Switch Server'));
    await tester.pumpAndSettle();
    final chooseServerFinder = find.text('Choose Server');
    expect(chooseServerFinder, findsOneWidget);
    expect(
      tester.widget<Text>(chooseServerFinder).textAlign,
      TextAlign.center,
    );
    expect(find.text('Select streaming source for homepage'), findsNothing);
    expect(find.byTooltip('Close'), findsNothing);
    expect(find.text('MovieBox'), findsOneWidget);
    expect(find.text('Lookr'), findsWidgets);
    expect(find.text('Story TV'), findsOneWidget);
    expect(find.text('FreeReels'), findsOneWidget);
    expect(find.text('JioSaavn'), findsOneWidget);
    expect(find.text('VSKit'), findsNothing);
    expect(find.text('Shorts'), findsNothing);
    expect(find.text('Music'), findsNothing);
    expect(find.byIcon(Icons.check_rounded), findsNothing);

    // Dismiss bottom sheet by tapping outside barrier
    await tester.tapAt(const Offset(20, 20));
    await tester.pumpAndSettle();
    expect(find.text('Choose Server'), findsNothing);

    // Tap Search icon opens SearchScreen WITHOUT search icon in bar, Popular Searches, or server filter chips
    await tester.tap(find.byTooltip('Search'));
    await tester.pumpAndSettle();
    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('Recent Searches'), findsOneWidget);
    expect(find.text('Clear All'), findsOneWidget);
    expect(find.text('Popular Searches'), findsNothing);
    expect(find.byIcon(Icons.search_rounded), findsNothing);
    expect(find.text('Go'), findsOneWidget);
    expect(find.text('Lookr'), findsNothing);
    expect(find.text('Story TV'), findsNothing);
    expect(find.text('FreeReels'), findsNothing);
    expect(find.text('JioSaavn'), findsNothing);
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

  testWidgets(
      'Clay player panels render Quality/Audio without Auto, Aspect Ratio 6 tiles, and MusicPlayerScreen full screen',
      (WidgetTester tester) async {
    const streams = [
      MovieStream(id: '1', resolution: '1080', url: 'https://a.mp4'),
      MovieStream(id: '2', resolution: '720', url: 'https://b.mp4'),
      MovieStream(id: '3', resolution: '480', url: 'https://c.mp4'),
    ];
    const dubs = [
      DubLanguage(subjectId: '1', lanName: 'Hindi'),
      DubLanguage(subjectId: '2', lanName: 'English'),
    ];

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: SizedBox(
            height: 360,
            child: ClayLandscapeSettingsPanel(
              streams: streams,
              selectedStream: streams.first,
              onSelectStream: (_) {},
              dubs: dubs,
              selectedDubIndex: 0,
              onSelectDub: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Quality'), findsOneWidget);
    expect(find.text('Audio'), findsOneWidget);
    expect(find.text('1080p'), findsOneWidget);
    expect(find.text('720p'), findsOneWidget);
    expect(find.text('Auto'), findsNothing);

    await tester.tap(find.text('Audio'));
    await tester.pumpAndSettle();
    expect(find.text('Hindi'), findsOneWidget);
    expect(find.text('English'), findsOneWidget);

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: SizedBox(
            height: 360,
            child: ClayLandscapeAspectPanel(
              activeMode: VideoAspectMode.fit,
              onSelectMode: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    expect(find.text('Aspect ratio'), findsOneWidget);
    expect(find.text('Fit'), findsOneWidget);
    expect(find.text('Fill'), findsOneWidget);
    expect(find.text('Stretch'), findsOneWidget);
    expect(find.text('Zoom'), findsOneWidget);
    expect(find.text('16:9'), findsOneWidget);
    expect(find.text('4:3'), findsOneWidget);

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const MusicPlayerScreen(
          autoStart: false,
          initialTracks: [
            SaavnSongTrack(
              id: 't1',
              title: 'Shaam Ki Hawa',
              artist: 'Arijit Singh',
              durationSec: 222,
            ),
          ],
        ),
      ),
    );
    await tester.pump();
    expect(find.text('Now playing'), findsOneWidget);
    expect(find.text('Shaam Ki Hawa'), findsOneWidget);
    expect(find.text('Arijit Singh'), findsOneWidget);
    expect(find.byTooltip('Shuffle'), findsOneWidget);
    expect(find.byTooltip('Previous'), findsOneWidget);
    expect(find.byTooltip('Next'), findsOneWidget);
    expect(find.byTooltip('Repeat'), findsOneWidget);
  });

  test('JioSaavnApiService.decryptMediaUrl handles invalid inputs gracefully',
      () {
    expect(JioSaavnApiService.decryptMediaUrl(''), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('not_valid_base64!!'), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('AQID'), isNull);
  });

  testWidgets(
      'Player buttons have no glow shadows, Hero carousel uses BackdropFilter full width, and Grid header shows View More',
      (WidgetTester tester) async {
    final coralDeco = ClayDecorations.coralOrb();
    final whiteTileDeco = ClayDecorations.playerWhiteTile();
    final crimsonDeco = ClayDecorations.crimsonOrb();
    expect(coralDeco.boxShadow, isNull);
    expect(whiteTileDeco.boxShadow, isNull);
    expect(crimsonDeco.boxShadow, isNull);

    var viewMoreTapped = false;
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: CustomScrollView(
            cacheExtent: 450,
            slivers: [
              const SliverToBoxAdapter(
                child: ClayHeroCarousel(
                  banners: [
                    HeroBanner(id: 'h1', title: 'Featured Film'),
                  ],
                  onBannerTap: _noopBanner,
                  onPlayTap: _noopBanner,
                ),
              ),
              SliverToBoxAdapter(
                child: ClaySectionHeader(
                  title: 'Trending Movies',
                  onViewMoreTap: () => viewMoreTapped = true,
                ),
              ),
              const ClayMovieSliverGrid(
                items: [
                  MovieItem(id: 'm1', title: 'Movie One'),
                  MovieItem(id: 'm2', title: 'Movie Two'),
                ],
                onMovieTap: _noopMovie,
              ),
            ],
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.byType(BackdropFilter), findsOneWidget);
    expect(find.text('Featured Film'), findsOneWidget);

    // Hero tab PageView uses 78% viewportFraction so next tab peeks
    final heroPageView =
        tester.widget<PageView>(find.byType(PageView).first);
    expect(heroPageView.controller?.viewportFraction, closeTo(0.78, 0.01));

    await tester.ensureVisible(find.text('View More'));
    expect(find.text('Trending Movies'), findsOneWidget);
    expect(find.text('View More'), findsOneWidget);

    // View More is pure text with no pill ClayContainer around it
    final viewMoreClayAncestors = find.ancestor(
      of: find.text('View More'),
      matching: find.byType(ClayContainer),
    );
    expect(viewMoreClayAncestors, findsNothing);

    await tester.tap(find.text('View More'));
    expect(viewMoreTapped, isTrue);

    await tester.drag(find.byType(CustomScrollView), const Offset(0, -350));
    await tester.pump();
    final movieOneText = tester.widget<Text>(find.text('Movie One'));
    expect(movieOneText.textAlign, TextAlign.center);
  });

  testWidgets(
      'ClayShortsHeroCarousel renders peek coverflow cards without dots and MovieBox/Lookr opens Detail Page with Mini-Player',
      (WidgetTester tester) async {
    MovieItem? tappedShort;
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayShortsHeroCarousel(
            items: const [
              MovieItem(id: 's1', title: 'Short One', isStoryTvServer: true),
              MovieItem(id: 's2', title: 'Short Two', isStoryTvServer: true),
              MovieItem(id: 's3', title: 'Short Three', isStoryTvServer: true),
            ],
            onItemTap: (m) => tappedShort = m,
          ),
        ),
      ),
    );
    await tester.pump();

    // No play icon on shorts hero carousel; starts on first card (s1) with s3 before it and loops infinitely
    expect(find.byIcon(Icons.play_arrow_rounded), findsNothing);
    await tester.tap(find.byType(ClayShortsHeroCarousel));
    expect(tappedShort?.id, 's1');

    // Drag right from start card wraps smoothly to last card (s3), drag left wraps forward back to s1
    await tester.drag(
      find.byType(ClayShortsHeroCarousel),
      const Offset(432, 0),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(ClayShortsHeroCarousel));
    expect(tappedShort?.id, 's3');

    await tester.drag(
      find.byType(ClayShortsHeroCarousel),
      const Offset(-432, 0),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(ClayShortsHeroCarousel));
    expect(tappedShort?.id, 's1');

    // MovieBox ClayHeroCarousel continuously loops (b1 <-> b3) without reversing
    HeroBanner? tappedBanner;
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayHeroCarousel(
            banners: const [
              HeroBanner(id: 'b1', title: 'Banner One'),
              HeroBanner(id: 'b2', title: 'Banner Two'),
              HeroBanner(id: 'b3', title: 'Banner Three'),
            ],
            onBannerTap: (b) => tappedBanner = b,
            onPlayTap: _noopBanner,
          ),
        ),
      ),
    );
    await tester.pump();

    await tester.tap(find.text('Banner One').first);
    expect(tappedBanner?.id, 'b1');

    await tester.drag(find.byType(PageView), const Offset(600, 0));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Banner Three').first);
    expect(tappedBanner?.id, 'b3');

    await tester.drag(find.byType(PageView), const Offset(-600, 0));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Banner One').first);
    expect(tappedBanner?.id, 'b1');

    // MovieBox & Lookr Movie opens Portrait Detail Page with Full-Width Mini-Player (no rounded ClayContainer),
    // split genre tags, Download button only (no Episodes button), Languages chips, and Cast Grid (no ClipOval)
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const PlayerDetailScreen(
          autoLoad: false,
          server: AppServer.server1,
          movie: MovieItem(
            id: 'mb1',
            title: 'Inception',
            description: 'A dream heist thriller.',
            genre: 'Comedy, Drama, Thriller',
            rating: '8.8',
            releaseYear: '2010',
            subjectType: 1,
            dubs: [
              DubLanguage(subjectId: 'mb1', lanName: 'Hindi'),
              DubLanguage(subjectId: 'mb2', lanName: 'English'),
            ],
          ),
          initialCast: [
            CastActor(name: 'Tom'),
            CastActor(name: 'Leonardo Wilhelm DiCaprio'),
          ],
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Inception'), findsOneWidget);
    // Mini-player AspectRatio must NOT have a ClayContainer wrapper
    expect(
      find.ancestor(
        of: find.byType(AspectRatio).first,
        matching: find.byType(ClayContainer),
      ),
      findsNothing,
    );
    // Genre split into separate tags
    expect(find.text('Comedy'), findsOneWidget);
    expect(find.text('Drama'), findsOneWidget);
    expect(find.text('Thriller'), findsOneWidget);
    expect(find.text('Comedy, Drama, Thriller'), findsNothing);
    // Movie shows ONLY Download on the left 50% width, not Episodes
    expect(find.text('Download'), findsOneWidget);
    expect(find.text('Episodes'), findsNothing);
    final downloadRect = tester.getRect(find.text('Download'));
    final titleRect = tester.getRect(find.text('Inception'));
    expect(downloadRect.left, lessThan(titleRect.center.dx));
    expect(find.byTooltip('Fullscreen'), findsOneWidget);
    expect(find.byTooltip('Exit Fullscreen'), findsNothing);

    // Scroll ListView to inspect Languages, Overview, and uniform rectangular Cast Grid
    await tester.drag(find.byType(ListView), const Offset(0, -120));
    await tester.pump();
    expect(find.text('Languages'), findsOneWidget);
    expect(find.text('Hindi'), findsOneWidget);
    expect(find.text('English'), findsOneWidget);

    await tester.drag(find.byType(ListView), const Offset(0, -180));
    await tester.pump();
    expect(find.text('Overview'), findsOneWidget);
    expect(find.text('A dream heist thriller.'), findsOneWidget);
    expect(find.text('Cast'), findsOneWidget);
    expect(find.text('Tom'), findsOneWidget);
    expect(find.text('Leonardo Wilhelm DiCaprio'), findsOneWidget);
    expect(find.byType(GridView), findsOneWidget);
    expect(find.byType(ClipOval), findsNothing);
    final castImages = find.descendant(
      of: find.byType(GridView),
      matching: find.byType(ClipRRect),
    );
    expect(castImages, findsNWidgets(2));
    expect(
      tester.getSize(castImages.at(0)),
      tester.getSize(castImages.at(1)),
    );

    // Tapping Fullscreen switches to Landscape Fullscreen overlay
    await tester.tap(find.byTooltip('Fullscreen'));
    await tester.pump();
    expect(find.byTooltip('Exit Fullscreen'), findsWidgets);

    // Tapping Exit Fullscreen returns seamlessly to Portrait Detail Page
    await tester.tap(find.byTooltip('Exit Fullscreen').first);
    await tester.pump();
    expect(find.byTooltip('Fullscreen'), findsOneWidget);
  });

  testWidgets(
      'Series Detail shows Episodes + Download and opens non-scrollable 25-episode grid with Season tabs',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const PlayerDetailScreen(
          autoLoad: false,
          server: AppServer.server1,
          movie: MovieItem(
            id: 'ser1',
            title: 'Long Drama',
            isSeries: true,
            subjectType: 2,
          ),
          initialSeasons: [
            SeasonInfo(seasonNumber: 1, maxEp: 60),
            SeasonInfo(seasonNumber: 2, maxEp: 12),
          ],
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Episodes'), findsOneWidget);
    expect(find.text('Download'), findsOneWidget);

    await tester.tap(find.text('Episodes'));
    await tester.pumpAndSettle();

    expect(find.text('Season 1'), findsOneWidget);
    expect(find.text('Season 2'), findsOneWidget);
    expect(find.text('01-25'), findsOneWidget);
    expect(find.text('26-50'), findsOneWidget);
    expect(find.text('51-60'), findsOneWidget);
    expect(find.text('1'), findsOneWidget);
    expect(find.text('25'), findsOneWidget);
    expect(find.text('26'), findsNothing);

    final epGrid = tester.widget<GridView>(find.byType(GridView));
    expect(epGrid.childrenDelegate.estimatedChildCount, 25);
    expect(epGrid.physics, isA<NeverScrollableScrollPhysics>());
    expect(tester.widget<Text>(find.text('1')).style?.fontSize, 18);

    // Tap 26-50 range tab to switch visible 25 episodes without scrolling
    await tester.tap(find.text('26-50'));
    await tester.pumpAndSettle();

    final epGridSecond = tester.widget<GridView>(find.byType(GridView));
    expect(epGridSecond.childrenDelegate.estimatedChildCount, 25);
    expect(find.text('1'), findsNothing);
    expect(find.text('26'), findsOneWidget);
    expect(find.text('50'), findsOneWidget);
  });

  testWidgets('Story TV logo URL and Lookr tab normal borderRadius 10',
      (WidgetTester tester) async {
    expect(
      AppServer.server4.logoUrl,
      'https://th.bing.com/th/id/OIP.377J0ugZWaO9W5fXv5A7pAHaHa?w=108&h=108&c=1&bgcl=bde66a&r=0&o=7&dpr=2&pid=ImgRC&rm=3',
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayPillChip(
            label: 'Movies',
            selected: true,
            borderRadius: 10,
            onTap: () {},
          ),
        ),
      ),
    );
    await tester.pump();
    final container = tester.widget<AnimatedContainer>(
      find.byType(AnimatedContainer),
    );
    final decoration = container.decoration as BoxDecoration;
    expect(decoration.borderRadius, BorderRadius.circular(10));

    // Verify authentic Claymorphism Nunito typography & lavender canvas
    final lightTheme = buildMovieBoxClayLightTheme();
    expect(lightTheme.textTheme.headlineSmall?.fontFamily, 'Nunito');
    expect(ClayColors.light.canvas, const Color(0xFFEFEAFF));

    // Verify HomeScreen enforces solid opaque statusBarColor & top SafeArea
    await tester.pumpWidget(const MovieBoxClayApp(autoLoadOnInit: false));
    await tester.pumpAndSettle();
    final annotatedRegions = tester
        .widgetList<AnnotatedRegion<SystemUiOverlayStyle>>(
          find.byType(AnnotatedRegion<SystemUiOverlayStyle>),
        )
        .toList();
    expect(
      annotatedRegions.any(
        (r) => r.value.statusBarColor == ClayColors.light.canvas,
      ),
      isTrue,
    );
    final safeAreas =
        tester.widgetList<SafeArea>(find.byType(SafeArea)).toList();
    expect(safeAreas.any((s) => s.top && s.bottom), isTrue);
  });

  testWidgets(
      'DownloadPickerScreen supports All-in-One & Custom episodes, and DownloadsScreen shows progress & menu',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          title: 'Jua Ka Master',
          server: AppServer.server1,
          subjectId: 'j1',
          isSeries: true,
          seasons: [SeasonInfo(seasonNumber: 1, maxEp: 61)],
          initialStreams: [
            MovieStream(id: '1', resolution: '1080', url: 'https://x/1080.mp4'),
            MovieStream(id: '2', resolution: '720', url: 'https://x/720.mp4'),
          ],
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Download'), findsNWidgets(2));
    expect(find.text('1080P'), findsOneWidget);
    expect(find.text('720P'), findsOneWidget);
    expect(find.text('All episodes • 61 episodes'), findsOneWidget);
    expect(find.text('Will be merged into one video'), findsOneWidget);
    expect(find.text('All in One Download'), findsOneWidget);
    expect(find.text('Custom Download'), findsOneWidget);

    await tester.tap(find.text('Custom Download'));
    await tester.pumpAndSettle();

    expect(find.text('001'), findsOneWidget);
    expect(find.text('Select All'), findsOneWidget);
    expect(find.text('0 selected'), findsOneWidget);
    expect(find.text('Custom Range'), findsOneWidget);

    await tester.tap(find.text('001'));
    await tester.pump();
    expect(find.text('1 selected'), findsOneWidget);

    await tester.tap(find.text('Select All'));
    await tester.pump();
    expect(find.text('61 selected'), findsOneWidget);
    expect(find.text('Clear All'), findsOneWidget);

    // Movie mode
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          key: ValueKey('movie_download_picker'),
          title: 'Scene',
          server: AppServer.server1,
          subjectId: 'm1',
          dubs: [DubLanguage(subjectId: 'm1', lanName: 'Hindi')],
          initialStreams: [
            MovieStream(
              id: 's480',
              resolution: '480',
              url: 'https://x/480.mp4',
              size: 766194483,
            ),
          ],
        ),
      ),
    );
    await tester.pump();
    expect(find.text('Hindi dub'), findsOneWidget);
    expect(find.text('480P'), findsOneWidget);
    expect(find.text('Scene [Hindi] • 480p'), findsOneWidget);

    // DownloadsScreen active & completed progress
    DownloadManager.instance.clearForTest();
    DownloadManager.instance.addTaskForTest(
      DownloadTask(
        id: 't_series',
        title: 'Jua Ka Master • 2 episodes',
        server: AppServer.server1,
        subjectId: 'j1',
        resolution: '720p',
        isSeries: true,
        episodes: const [
          DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
          DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
        ],
        completedEpisodes: 1,
        progress: 0.5,
        status: DownloadTaskStatus.downloading,
      ),
    );
    DownloadManager.instance.addTaskForTest(
      DownloadTask(
        id: 't_movie',
        title: 'Scene [Hindi] • 480p',
        server: AppServer.server1,
        subjectId: 'm1',
        resolution: '480p',
        totalBytes: 766194483,
        progress: 0.1,
        status: DownloadTaskStatus.downloading,
      ),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadsScreen(),
      ),
    );
    await tester.pump();

    expect(find.text('Downloads'), findsOneWidget);
    expect(find.text('Scene [Hindi] • 480p'), findsOneWidget);
    expect(find.text('10% • 730.7 MB'), findsOneWidget);
    expect(find.text('Jua Ka Master • 2 episodes'), findsOneWidget);
    expect(find.text('Downloaded 1/2 episodes'), findsOneWidget);
    expect(find.text('1/2 episodes • 50%'), findsOneWidget);
    expect(find.byType(LinearProgressIndicator), findsNWidgets(2));

    await tester.tap(find.byTooltip('More options').first);
    await tester.pumpAndSettle();
    expect(find.text('Pause'), findsOneWidget);
    expect(find.text('Delete'), findsOneWidget);

    await tester.tap(find.text('Delete'));
    await tester.pumpAndSettle();
    expect(find.text('Scene [Hindi] • 480p'), findsNothing);
    expect(find.text('Jua Ka Master • 2 episodes'), findsOneWidget);

    DownloadManager.instance.clearForTest();
  });

  testWidgets(
      'AppStorageService persists per-server recent searches across restarts and SearchScreen Clear All clears active server only',
      (WidgetTester tester) async {
    final tempDir =
        Directory.systemTemp.createTempSync('clay_recent_search_test_');
    try {
      await tester.runAsync(() async {
        AppStorageService.instance.configureForTest(tempDir);
        await AppStorageService.instance
            .addRecentSearch(AppServer.server1, 'Avatar');
        await AppStorageService.instance
            .addRecentSearch(AppServer.server3, 'Pushpa');
        await AppStorageService.instance.reloadFromDiskForTest();
      });

      expect(
        AppStorageService.instance.recentSearchesFor(AppServer.server1),
        ['Avatar'],
      );
      expect(
        AppStorageService.instance.recentSearchesFor(AppServer.server3),
        ['Pushpa'],
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const SearchScreen(initialServer: AppServer.server1),
        ),
      );
      await tester.pump();

      expect(find.text('Recent Searches'), findsOneWidget);
      expect(find.text('Clear All'), findsOneWidget);
      expect(find.text('Avatar'), findsOneWidget);
      expect(find.text('Pushpa'), findsNothing);

      final titleRect = tester.getRect(find.text('Recent Searches'));
      final clearRect = tester.getRect(find.text('Clear All'));
      expect(clearRect.left, greaterThan(titleRect.left));

      await tester.tap(find.text('Clear All'));
      await tester.pump();

      expect(find.text('Avatar'), findsNothing);
      expect(find.text('No recent searches yet.'), findsOneWidget);
      expect(
        AppStorageService.instance.recentSearchesFor(AppServer.server3),
        ['Pushpa'],
      );
    } finally {
      AppStorageService.instance.configureForTest(null);
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  testWidgets(
      'Lookr single-result search auto-opens PlayerDetailScreen, Lookr matches default language chip, and JioSaavn uses unified card grid',
      (WidgetTester tester) async {
    AppStorageService.instance.configureForTest(null);

    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('lookr_search_app'),
        theme: buildMovieBoxClayLightTheme(),
        home: SearchScreen(
          initialServer: AppServer.server3,
          lookrSearchOverride: (q, p) async => (
            const [
              MovieItem(
                id: 'lk_hi',
                title: 'Lookr Single Hit',
                source: 'lookr',
                detailPath: 'lookr-single-hit',
                dubs: [
                  DubLanguage(subjectId: 'lk_en', lanName: 'English'),
                  DubLanguage(subjectId: 'lk_hi', lanName: 'Hindi Dub'),
                ],
              ),
            ],
            false,
          ),
        ),
      ),
    );
    await tester.pump();

    await tester.enterText(find.byType(TextField), 'Single');
    await tester.tap(find.text('Go'));
    await tester.pumpAndSettle();

    expect(find.byType(PlayerDetailScreen), findsOneWidget);
    expect(find.text('Lookr Single Hit'), findsOneWidget);

    await tester.drag(find.byType(ListView), const Offset(0, -140));
    await tester.pump();
    expect(find.text('Languages'), findsOneWidget);
    expect(find.text('English'), findsOneWidget);
    expect(find.text('Hindi Dub'), findsOneWidget);

    // Selected language matches lk_hi (Hindi Dub -> white text inside selected pill)
    final hindiStyle = tester.widget<Text>(find.text('Hindi Dub')).style;
    final englishStyle = tester.widget<Text>(find.text('English')).style;
    expect(hindiStyle?.color, Colors.white);
    expect(englishStyle?.color, isNot(Colors.white));

    // JioSaavn search uses ClayMovieSliverGrid and NOT SliverList
    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('saavn_search_app'),
        theme: buildMovieBoxClayLightTheme(),
        home: SearchScreen(
          key: const ValueKey('saavn_search'),
          initialServer: AppServer.server6,
          saavnSearchOverride: (q, p) async => const [
            SaavnSongTrack(id: 's1', title: 'Kesariya'),
            SaavnSongTrack(id: 's2', title: 'Apna Bana Le'),
          ],
        ),
      ),
    );
    await tester.pump();

    await tester.enterText(find.byType(TextField), 'Arijit');
    await tester.tap(find.text('Go'));
    await tester.pumpAndSettle();

    expect(find.byType(ClayMovieSliverGrid), findsOneWidget);
    expect(find.byType(SliverList), findsNothing);
    expect(find.text('Kesariya'), findsOneWidget);
    expect(find.text('Apna Bana Le'), findsOneWidget);
  });

  testWidgets(
      'WatchHistoryScreen persists played video/audio and Shorts player renders clean right-rail controls and thin seekbar without back icon',
      (WidgetTester tester) async {
    final tempDir =
        Directory.systemTemp.createTempSync('clay_watch_history_test_');
    try {
      await tester.runAsync(() async {
        AppStorageService.instance.configureForTest(tempDir);
        await AppStorageService.instance.recordVideoHistory(
          const MovieItem(id: 'vh1', title: 'History Film'),
          AppServer.server1,
        );
        await AppStorageService.instance.recordAudioHistory(
          const SaavnSongTrack(id: 'ah1', title: 'History Song'),
        );
        await AppStorageService.instance.reloadFromDiskForTest();
      });

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const WatchHistoryScreen(),
        ),
      );
      await tester.pump();

      expect(find.text('Watch History'), findsOneWidget);
      expect(find.text('Clear All'), findsOneWidget);
      expect(find.text('History Film'), findsOneWidget);
      expect(find.text('History Song'), findsOneWidget);
      expect(find.byType(GridView), findsOneWidget);

      await tester.tap(find.text('Clear All'));
      await tester.pump();
      expect(find.text('No watch history yet'), findsOneWidget);

      // Shorts player layout: no back button, plain play icon, centered right rail with Save/Episodes/Download/Aspect/Settings, thin Slider seekbar
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const PlayerDetailScreen(
            autoLoad: false,
            server: AppServer.server4,
            movie: MovieItem(
              id: 'st_short',
              title: 'Shorts Hero',
              description: 'Short description.',
              isShort: true,
              isSeries: true,
              isStoryTvServer: true,
            ),
          ),
        ),
      );
      await tester.pump();

      expect(find.byIcon(Icons.arrow_back_ios_new_rounded), findsNothing);
      expect(find.byTooltip('Back'), findsNothing);
      expect(find.byType(ClayPlayPauseSquircle), findsNothing);
      expect(find.byIcon(Icons.play_arrow_rounded), findsOneWidget);
      expect(find.byType(ClayThinSeekBar), findsOneWidget);
      expect(find.byType(Slider), findsOneWidget);
      expect(find.byType(ClayPlayerProgressBar), findsNothing);
      expect(find.byType(ClayShortsActionButton), findsNWidgets(5));
      expect(find.text('Save'), findsOneWidget);
      expect(find.text('Episodes'), findsOneWidget);
      expect(find.text('Download'), findsOneWidget);
      expect(find.text('Aspect'), findsOneWidget);
      expect(find.text('Settings'), findsOneWidget);

      // Center-aligned vertically on the right edge
      final saveRect = tester.getRect(find.text('Save'));
      final settingsRect = tester.getRect(find.text('Settings'));
      final screenRect = tester.getRect(find.byType(PlayerDetailScreen));
      expect(saveRect.left, greaterThan(screenRect.center.dx));
      expect(
        (saveRect.top + settingsRect.bottom) / 2,
        closeTo(screenRect.center.dy, 80),
      );

      await tester.tap(find.text('Aspect'));
      await tester.pumpAndSettle();
      expect(find.byType(ClayShortsAspectSheet), findsOneWidget);
      expect(find.text('Aspect ratio'), findsOneWidget);
    } finally {
      AppStorageService.instance.configureForTest(null);
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });
}

void _noopBanner(HeroBanner _) {}
void _noopMovie(MovieItem _) {}
