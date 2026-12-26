import 'dart:async';
import 'dart:io';
import 'package:cached_network_image/cached_network_image.dart';
import 'package:clay_video_player/clay_video_player.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:moviebox_clay/main.dart';
import 'package:moviebox_clay/models/movie_models.dart';
import 'package:moviebox_clay/models/moviebox_bff_models.dart';
import 'package:moviebox_clay/screens/download_picker_screen.dart';
import 'package:moviebox_clay/screens/downloads_screen.dart';
import 'package:moviebox_clay/screens/home_screen.dart';
import 'package:moviebox_clay/screens/mobile_bff_pages.dart';
import 'package:moviebox_clay/screens/music_player_screen.dart';
import 'package:moviebox_clay/screens/player_detail_screen.dart';
import 'package:moviebox_clay/screens/saavn_collection_screen.dart';
import 'package:moviebox_clay/screens/search_screen.dart';
import 'package:moviebox_clay/screens/splash_screen.dart';
import 'package:moviebox_clay/screens/view_more_screen.dart';
import 'package:moviebox_clay/screens/watch_history_screen.dart';
import 'package:moviebox_clay/services/app_storage_service.dart';
import 'package:moviebox_clay/services/download_manager.dart';
import 'package:moviebox_clay/services/freereels_api_service.dart';
import 'package:moviebox_clay/services/jiosaavn_api_service.dart';
import 'package:moviebox_clay/services/lookr_api_service.dart';
import 'package:moviebox_clay/services/moviebox_api_service.dart';
import 'package:moviebox_clay/services/moviebox_bff_service.dart';
import 'package:moviebox_clay/services/music_playback_controller.dart';
import 'package:moviebox_clay/services/storytv_api_service.dart';
import 'package:moviebox_clay/theme/clay_theme.dart';
import 'package:moviebox_clay/widgets/clay_hero_carousel.dart';
import 'package:moviebox_clay/widgets/clay_movie_grid.dart';
import 'package:moviebox_clay/widgets/clay_movie_row.dart';
import 'package:moviebox_clay/widgets/clay_moviebox_bff_sections.dart';
import 'package:moviebox_clay/widgets/clay_player_overlays.dart';
import 'package:moviebox_clay/widgets/clay_widgets.dart';
import 'package:moviebox_clay/widgets/global_music_mini_player.dart';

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

  test(
      'movieLanguageBadge returns language only from API corner tag for MovieBox & Lookr and null otherwise',
      () {
    const movieBoxCornerMovie = MovieItem(
      id: 'm0',
      title: 'Corner Tagged Movie',
      source: 'moviebox',
      corner: 'Hindi Dubbed',
      subjectType: 1,
    );
    expect(movieBoxCornerMovie.movieLanguageBadge, 'Hindi');

    const hindiMovieNoCorner = MovieItem(
      id: 'm1',
      title: 'Action Hero',
      genre: 'Action, Thriller',
      country: 'India',
      subjectType: 1,
      dubs: [DubLanguage(subjectId: 'm1', lanName: 'Hindi Dub')],
    );
    expect(hindiMovieNoCorner.movieLanguageBadge, isNull);

    const englishMovieNoCorner = MovieItem(
      id: 'm2',
      title: 'Night Pursuit',
      genre: 'Action',
      country: 'United States',
      subjectType: 1,
    );
    expect(englishMovieNoCorner.movieLanguageBadge, isNull);

    const dubbedSeriesNoCorner = MovieItem(
      id: 's1',
      title: 'Modern Drama Series',
      genre: 'Drama',
      country: 'Korea',
      isSeries: true,
      subjectType: 2,
      dubs: [DubLanguage(subjectId: 's1', lanName: 'Hindi')],
    );
    expect(dubbedSeriesNoCorner.movieLanguageBadge, isNull);

    const cornerSeriesItem = MovieItem(
      id: 's1b',
      title: 'Lookr Series',
      source: 'lookr',
      corner: 'Tamil',
      isSeries: true,
      subjectType: 2,
    );
    expect(cornerSeriesItem.movieLanguageBadge, 'Tamil');

    const plainSeriesItem = MovieItem(
      id: 's2',
      title: 'Seoul Chronicles',
      genre: 'Drama',
      country: 'Korea',
      corner: 'HD',
      isSeries: true,
      subjectType: 2,
    );
    expect(plainSeriesItem.movieLanguageBadge, isNull);

    const storyTvItem = MovieItem(
      id: 'st1',
      title: 'Billionaire Return',
      genre: 'Modern Drama',
      language: 'Hindi',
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
      language: 'English',
      isShort: true,
      isSeries: true,
      isFreeReelsServer: true,
      subjectType: 7,
    );
    expect(freeReelsItem.movieLanguageBadge, isNull);
  });

  testWidgets(
      'Portrait cards show only title under poster, language tag only from API corner tag, and no extra/EP/Shorts tags',
      (WidgetTester tester) async {
    const movie = MovieItem(
      id: 'm10',
      title: 'Jawan',
      genre: 'Action, Drama',
      releaseYear: '2023',
      rating: '8.5',
      corner: 'Hindi Dubbed',
      country: 'India',
      subjectType: 1,
    );

    const movieWithoutCornerLanguage = MovieItem(
      id: 'm11',
      title: 'Night Pursuit',
      genre: 'Action',
      releaseYear: '2025',
      corner: 'HD Dubbed',
      country: 'United States',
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
              ClayPortraitMovieCard(
                movie: movieWithoutCornerLanguage,
                onTap: () {},
              ),
              ClayPortraitMovieCard(movie: shortDrama, onTap: () {}),
            ],
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Jawan'), findsOneWidget);
    expect(find.text('Hindi'), findsOneWidget);
    final tagContainer = tester.widget<Container>(
      find
          .ancestor(
            of: find.text('Hindi'),
            matching: find.byType(Container),
          )
          .first,
    );
    final tagDecoration = tagContainer.decoration as BoxDecoration?;
    expect(tagDecoration?.color, Colors.white.withValues(alpha: 0.10));
    expect(find.text('Night Pursuit'), findsOneWidget);
    expect(find.text('English'), findsNothing);
    expect(find.text('Secret Boss'), findsOneWidget);

    expect(find.text('Shorts'), findsNothing);
    expect(find.text('12 Eps'), findsNothing);
    expect(find.text('HD Dubbed'), findsNothing);
    expect(find.text('Hindi Dubbed'), findsNothing);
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
      DubLanguage(subjectId: '3', lanName: 'Tamil'),
      DubLanguage(subjectId: '4', lanName: 'Telugu'),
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
    expect(find.text('Tamil'), findsOneWidget);
    expect(find.text('Telugu'), findsOneWidget);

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
    expect(
      find.descendant(
        of: find.byType(ClayLandscapeAspectPanel),
        matching: find.byType(Icon),
      ),
      findsNothing,
    );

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
              imageUrl: 'https://example.com/art1.jpg',
              durationSec: 222,
            ),
            SaavnSongTrack(
              id: 't2',
              title: 'Tum Hi Ho',
              artist: 'Arijit Singh',
              durationSec: 262,
            ),
          ],
        ),
      ),
    );
    await tester.pump();
    expect(find.byType(ImageFiltered), findsOneWidget);
    expect(find.text('Playing'), findsOneWidget);
    expect(find.text('Now playing'), findsNothing);
    expect(find.byIcon(Icons.arrow_back_rounded), findsNothing);
    expect(find.byIcon(Icons.more_vert_rounded), findsNothing);
    expect(find.byTooltip('Replay 10s'), findsNothing);
    expect(find.byTooltip('Forward 10s'), findsNothing);
    expect(find.text('Shaam Ki Hawa'), findsOneWidget);
    expect(find.text('Arijit Singh'), findsOneWidget);
    expect(find.byTooltip('Shuffle'), findsOneWidget);
    expect(find.byTooltip('Repeat'), findsOneWidget);
    expect(find.byTooltip('Download'), findsOneWidget);
    expect(find.byTooltip('Previous'), findsOneWidget);
    expect(find.byTooltip('Play'), findsOneWidget);
    expect(find.byTooltip('Next'), findsOneWidget);
    expect(find.byTooltip('Queue'), findsOneWidget);

    await tester.tap(find.byTooltip('Queue'));
    await tester.pumpAndSettle();
    expect(find.text('Up Next Queue'), findsOneWidget);
    expect(find.byType(GridView), findsOneWidget);
    expect(find.text('Tum Hi Ho'), findsOneWidget);
  });

  test('MovieStream normalizes WxH dimensions and returns all unique qualities by default', () {
    const sample = [
      MovieStream(id: '1', resolution: '1080x1920', url: 'https://v/1080.m3u8'),
      MovieStream(id: '2', resolution: '720x1280', url: 'https://v/720.m3u8'),
      MovieStream(id: '3', resolution: '540x960', url: 'https://v/540.m3u8'),
      MovieStream(id: '4', resolution: '480x854', url: 'https://v/480.m3u8'),
      MovieStream(id: '5', resolution: '360x640', url: 'https://v/360.m3u8'),
      MovieStream(id: '6', resolution: '720', url: 'https://v/720b.m3u8'),
    ];
    final allNormalized = MovieStream.normalizeTopQualities(sample);
    expect(
      allNormalized.map((e) => e.displayLabel).toList(),
      ['1080p', '720p', '540p', '480p', '360p'],
    );
    final capped = MovieStream.normalizeTopQualities(sample, maxCount: 3);
    expect(capped.map((e) => e.displayLabel).toList(), ['1080p', '720p', '540p']);
  });

  test('JioSaavnApiService.decryptMediaUrl handles invalid inputs gracefully',
      () {
    expect(JioSaavnApiService.decryptMediaUrl(''), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('not_valid_base64!!'), isNull);
    expect(JioSaavnApiService.decryptMediaUrl('AQID'), isNull);
  });

  testWidgets(
      'Player buttons have no glow shadows, Hero carousel renders fast frosted overlay without BackdropFilter, and Grid header shows View More',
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

    expect(find.byType(BackdropFilter), findsNothing);
    expect(find.text('Featured Film'), findsOneWidget);
    expect(find.byIcon(Icons.play_arrow_rounded), findsNothing);

    final heroOverlayContainer = tester.widgetList<Container>(
      find.descendant(
        of: find.byType(ClayHeroCarousel),
        matching: find.byType(Container),
      ),
    ).firstWhere((c) {
      final dec = c.decoration;
      return dec is BoxDecoration &&
          dec.borderRadius == BorderRadius.circular(10);
    });
    final heroDec = heroOverlayContainer.decoration as BoxDecoration;
    expect(heroDec.color, Colors.white.withValues(alpha: 0.10));
    expect(
      tester.getSize(find.byWidget(heroOverlayContainer)).height,
      closeTo(32, 0.5),
    );
    expect(
      find.byWidgetPredicate(
        (w) => w is SizedBox && w.width == 44 && w.height == 66,
      ),
      findsOneWidget,
    );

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

    // Updating banners with same length (e.g. tab switch) after scrolling resets to index 0
    await tester.drag(find.byType(PageView), const Offset(600, 0));
    await tester.pumpAndSettle();
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayHeroCarousel(
            banners: const [
              HeroBanner(id: 'm1', title: 'Movie Tab First'),
              HeroBanner(id: 'm2', title: 'Movie Tab Second'),
              HeroBanner(id: 'm3', title: 'Movie Tab Third'),
            ],
            onBannerTap: (b) => tappedBanner = b,
            onPlayTap: _noopBanner,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    tappedBanner = null;
    await tester.tap(find.byType(ClayHeroCarousel));
    expect(tappedBanner?.id, 'm1');
    tappedBanner = null;
    await tester.tap(find.text('Movie Tab First').first);
    expect(tappedBanner?.id, 'm1');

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
    // Movie shows ONLY Download on the left 50% width, not Episodes or Save
    expect(find.text('Download'), findsOneWidget);
    expect(find.text('Episodes'), findsNothing);
    expect(find.text('Save'), findsNothing);
    final downloadBtnFinder = find.ancestor(
      of: find.text('Download'),
      matching: find.byType(ClayTapScale),
    );
    final downloadRect = tester.getRect(downloadBtnFinder);
    final titleRect = tester.getRect(find.text('Inception'));
    final screenWidth = tester.getSize(find.byType(PlayerDetailScreen)).width;
    expect(downloadRect.left, closeTo(titleRect.left, 2.0));
    expect(downloadRect.width, lessThan(screenWidth * 0.45));
    expect(find.byTooltip('Back'), findsNothing);
    expect(find.byTooltip('Fullscreen'), findsNothing);
    expect(find.byTooltip('Exit Fullscreen'), findsNothing);
    expect(find.byType(ClayCleanDirectionButton), findsNothing);

    // Uniform Mini-Player center control icon sizes (34.0)
    final miniPlayBtn = tester.widget<ClayCleanPlayerIconButton>(
      find.ancestor(
        of: find.byTooltip('Play'),
        matching: find.byType(ClayCleanPlayerIconButton),
      ),
    );
    expect(miniPlayBtn.iconSize, 34);

    final miniPlayerRect = tester.getRect(find.byType(AspectRatio).first);
    final seekBarRect = tester.getRect(find.byType(ClayThinSeekBar).first);
    expect(seekBarRect.left, closeTo(miniPlayerRect.left, 1.0));
    expect(seekBarRect.right, closeTo(miniPlayerRect.right, 1.0));
    expect(seekBarRect.center.dy, closeTo(miniPlayerRect.bottom, 1.5));
    expect(seekBarRect.top, lessThan(miniPlayerRect.bottom));
    expect(seekBarRect.bottom, greaterThan(miniPlayerRect.bottom));

    // Mini-Player YouTube-style progressive multi-tap seek (-10s -> -20s -> -30s, +10s -> +20s -> +30s)
    await tester.tapAt(
      Offset(miniPlayerRect.left + 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    await tester.tapAt(
      Offset(miniPlayerRect.left + 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('-10s'), findsOneWidget);
    await tester.tapAt(
      Offset(miniPlayerRect.left + 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('-20s'), findsOneWidget);
    await tester.tapAt(
      Offset(miniPlayerRect.left + 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('-30s'), findsOneWidget);
    expect(find.byTooltip('Play'), findsOneWidget);
    await tester.pump(const Duration(seconds: 1));

    await tester.tapAt(
      Offset(miniPlayerRect.right - 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    await tester.tapAt(
      Offset(miniPlayerRect.right - 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('+10s'), findsOneWidget);
    await tester.tapAt(
      Offset(miniPlayerRect.right - 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('+20s'), findsOneWidget);
    await tester.tapAt(
      Offset(miniPlayerRect.right - 20, miniPlayerRect.center.dy),
    );
    await tester.pump(const Duration(milliseconds: 50));
    expect(find.text('+30s'), findsOneWidget);
    expect(find.byTooltip('Play'), findsOneWidget);
    await tester.pump(const Duration(seconds: 1));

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

    // Swiping UP on Mini-Player enters Fullscreen without back icon or SafeArea notch margins
    await tester.drag(find.byType(AspectRatio).first, const Offset(0, -100));
    await tester.pump();
    expect(find.byTooltip('Exit Fullscreen'), findsWidgets);
    expect(find.byTooltip('Back'), findsNothing);
    final fullPlayBtn = tester.widget<ClayCleanPlayerIconButton>(
      find.ancestor(
        of: find.byTooltip('Play'),
        matching: find.byType(ClayCleanPlayerIconButton),
      ),
    );
    expect(find.byType(ClayCleanDirectionButton), findsNothing);
    expect(fullPlayBtn.iconSize, 36);

    // Fullscreen gesture: left vertical drag triggers Brightness HUD
    final fullScreenSize = tester.getSize(find.byType(PlayerDetailScreen));
    await tester.dragFrom(
      Offset(fullScreenSize.width * 0.12, fullScreenSize.height * 0.65),
      const Offset(0, -90),
    );
    await tester.pump();
    expect(find.textContaining('Brightness'), findsOneWidget);
    await tester.pump(const Duration(seconds: 1));

    // Tapping Exit Fullscreen returns seamlessly to Portrait Detail Page
    await tester.tap(find.byTooltip('Exit Fullscreen').first);
    await tester.pump();
    expect(find.byTooltip('Exit Fullscreen'), findsNothing);
    expect(find.text('Inception'), findsOneWidget);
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

  testWidgets('Server logo URLs and Lookr tab normal borderRadius 10',
      (WidgetTester tester) async {
    expect(
      AppServer.server1.logoUrl,
      'https://h5-static.aoneroom.com/ssrStatic/mbOfficial/public/_nuxt/qr-logo.C4FQ4H7K.png',
    );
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
      'DownloadPickerScreen opens directly to custom episode grid, preserves cross-season selections, and DownloadsScreen shows progress & menu',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          title: 'Jua Ka Master',
          server: AppServer.server1,
          subjectId: 'j1',
          isSeries: true,
          seasons: [
            SeasonInfo(seasonNumber: 1, maxEp: 61),
            SeasonInfo(seasonNumber: 2, maxEp: 12),
          ],
          initialStreams: [
            MovieStream(id: '1', resolution: '1080', url: 'https://x/1080.mp4'),
            MovieStream(id: '2', resolution: '720', url: 'https://x/720.mp4'),
          ],
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Download'), findsNWidgets(2));
    expect(find.widgetWithText(ClayPillChip, '1080P'), findsOneWidget);
    expect(find.widgetWithText(ClayPillChip, '720P'), findsOneWidget);
    expect(find.text('All in One Download'), findsNothing);
    expect(find.text('Custom Download'), findsNothing);

    expect(find.text('001'), findsOneWidget);
    expect(find.text('Select All'), findsOneWidget);
    expect(find.text('0 selected'), findsOneWidget);
    expect(find.text('Custom Range'), findsOneWidget);

    await tester.tap(find.text('001'));
    await tester.pump();
    expect(find.text('1 selected'), findsOneWidget);

    // Switch to Season 2 and verify Season 1 selection is preserved
    await tester.tap(find.text('Season 2'));
    await tester.pump();
    expect(find.text('1 selected'), findsOneWidget);
    expect(find.text('Select All'), findsOneWidget);

    await tester.tap(find.text('002'));
    await tester.pump();
    expect(find.text('2 selected'), findsOneWidget);

    await tester.tap(find.text('Season 1'));
    await tester.pump();
    expect(find.text('2 selected'), findsOneWidget);

    await tester.tap(find.text('Select All'));
    await tester.pump();
    expect(find.text('62 selected'), findsOneWidget);
    expect(find.text('Clear All'), findsOneWidget);

    // Movie mode (immediate download even before stream loads, never "Waiting for stream")
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          key: ValueKey('movie_download_picker_empty'),
          title: 'Instant Film',
          server: AppServer.server1,
          subjectId: 'm_instant',
        ),
      ),
    );
    await tester.pump();
    expect(find.text('Waiting for stream'), findsNothing);
    expect(find.text('MP4 • Ready'), findsOneWidget);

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

    // Custom Download episode grid shows file size instead of "Episode" and disables unavailable EPs
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          key: ValueKey('series_size_availability'),
          title: 'Size Check Series',
          server: AppServer.server1,
          subjectId: 'sz1',
          isSeries: true,
          seasons: [SeasonInfo(seasonNumber: 1, maxEp: 2)],
          initialEpisodeStreams: {
            1: [
              MovieStream(
                id: 'e1_1080',
                resolution: '1080',
                url: 'https://x/e1_1080.mp4',
                size: 44564480,
              ),
              MovieStream(
                id: 'e1_720',
                resolution: '720',
                url: 'https://x/e1_720.mp4',
                size: 20971520,
              ),
            ],
            2: [
              MovieStream(
                id: 'e2_720',
                resolution: '720',
                url: 'https://x/e2_720.mp4',
                size: 22020096,
              ),
            ],
          },
        ),
      ),
    );
    await tester.pump();
    expect(find.text('All in One Download'), findsNothing);

    expect(find.text('Episode'), findsNothing);
    expect(find.text('42.5 MB'), findsOneWidget);
    expect(find.text('Unavailable'), findsOneWidget);

    await tester.tap(find.text('002'));
    await tester.pump();
    expect(find.text('0 selected'), findsOneWidget);

    await tester.tap(find.text('Select All'));
    await tester.pump();
    expect(find.text('1 selected'), findsOneWidget);

    await tester.tap(find.text('720P'));
    await tester.pump();
    await tester.tap(find.text('Select All'));
    await tester.pump();
    expect(find.text('2 selected'), findsOneWidget);

    // Live reactive snapshot updates DownloadPickerScreen immediately while open
    final liveNotifier = ValueNotifier<PlayerDownloadSnapshot>(
      const PlayerDownloadSnapshot(
        title: 'Live Film',
        subjectId: 'lv1',
        detailPath: '',
        posterUrl: '',
        isSeries: false,
        seasons: [],
        totalEpisodes: 0,
        dramaEpisodes: [],
        dubs: [],
        selectedDubIndex: 0,
        streams: [],
        headers: {},
      ),
    );
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: DownloadPickerScreen(
          key: const ValueKey('live_snapshot_picker'),
          title: 'Live Film',
          server: AppServer.server1,
          subjectId: 'lv1',
          liveSnapshotListenable: liveNotifier,
        ),
      ),
    );
    await tester.pump();
    expect(find.text('MP4 • Ready'), findsOneWidget);

    liveNotifier.value = const PlayerDownloadSnapshot(
      title: 'Live Film',
      subjectId: 'lv1',
      detailPath: '',
      posterUrl: '',
      isSeries: false,
      seasons: [],
      totalEpisodes: 0,
      dramaEpisodes: [],
      dubs: [],
      selectedDubIndex: 0,
      streams: [
        MovieStream(
          id: 'lv_1080',
          resolution: '1080',
          url: 'https://x/lv1080.mp4',
          size: 524288000,
        ),
      ],
      headers: {},
    );
    await tester.pump();
    expect(find.text('1080P'), findsOneWidget);
    liveNotifier.dispose();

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
      await tester.pumpAndSettle();
      expect(find.text('Clear Recent Searches'), findsOneWidget);
      await tester.tap(find.text('No'));
      await tester.pumpAndSettle();
      expect(find.text('Avatar'), findsOneWidget);

      await tester.tap(find.text('Clear All'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Yes'));
      await tester.pumpAndSettle();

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

    // Lookr homepage Hindi card pre-selects Hindi chip over Original even on same subjectId
    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('lookr_home_hindi_app'),
        theme: buildMovieBoxClayLightTheme(),
        home: const PlayerDetailScreen(
          autoLoad: false,
          server: AppServer.server3,
          movie: MovieItem(
            id: 'lk_shared',
            title: 'Lookr Hindi Home Card',
            source: 'lookr',
            corner: 'Hindi',
            genre: 'Action, Drama',
            detailPath: 'lookr-hindi-home',
            dubs: [
              DubLanguage(subjectId: 'lk_shared', lanName: 'Original'),
              DubLanguage(subjectId: 'lk_hi_dub', lanName: 'Hindi'),
            ],
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.drag(find.byType(ListView), const Offset(0, -140));
    await tester.pump();
    expect(find.text('Hindi'), findsOneWidget);
    final lookrHindiStyle = tester.widget<Text>(find.text('Hindi')).style;
    final lookrOrigStyle = tester.widget<Text>(find.text('Original')).style;
    expect(lookrHindiStyle?.color, Colors.white);
    expect(lookrOrigStyle?.color, isNot(Colors.white));

    // Story TV / Lookr SearchScreen must NOT show filter tabs even after searching
    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('story_search_app'),
        theme: buildMovieBoxClayLightTheme(),
        home: SearchScreen(
          initialServer: AppServer.server4,
          storyTvSearchOverride: (q, p) async => const (
            [
              MovieItem(
                id: 'st_res_1',
                title: 'Story Hit One',
                isShort: true,
                isSeries: true,
                isStoryTvServer: true,
              ),
              MovieItem(
                id: 'st_res_2',
                title: 'Story Hit Two',
                isShort: true,
                isSeries: true,
                isStoryTvServer: true,
              ),
            ],
            false,
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.enterText(find.byType(TextField), 'Story');
    await tester.tap(find.text('Go'));
    await tester.pumpAndSettle();
    expect(find.text('Story Hit One'), findsOneWidget);
    expect(find.text('All'), findsNothing);
    expect(find.text('Movies'), findsNothing);
    expect(find.text('Series'), findsNothing);
    expect(find.text('Music'), findsNothing);

    // JioSaavn search uses ClayMovieSliverGrid and shows 4 equal-width tabs (Music, Album, Playlist, Artist)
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
          saavnMediaSearchOverride: (q, type, p) async => [
            SaavnMediaItem(
              id: 'alb1',
              title: 'Aashiqui 2',
              type: type,
            ),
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
    expect(find.text('Music'), findsOneWidget);
    expect(find.text('Album'), findsOneWidget);
    expect(find.text('Playlist'), findsOneWidget);
    expect(find.text('Artist'), findsOneWidget);
    expect(find.text('Kesariya'), findsOneWidget);
    expect(find.text('Apna Bana Le'), findsOneWidget);

    await tester.tap(find.text('Album'));
    await tester.pumpAndSettle();
    expect(find.text('Aashiqui 2'), findsOneWidget);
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
      expect(find.byIcon(Icons.close_rounded), findsNothing);
      expect(find.byType(GridView), findsOneWidget);

      // Long-press card opens confirmation dialog to remove entry
      await tester.longPress(find.text('History Film'));
      await tester.pumpAndSettle();
      expect(find.text('Remove from Watch History'), findsOneWidget);
      await tester.tap(find.text('Remove'));
      await tester.pumpAndSettle();
      expect(find.text('History Film'), findsNothing);
      expect(find.text('History Song'), findsOneWidget);

      // Clear All opens Yes/No confirmation dialog
      await tester.tap(find.text('Clear All'));
      await tester.pumpAndSettle();
      expect(find.text('Clear Watch History'), findsOneWidget);
      await tester.tap(find.text('No'));
      await tester.pumpAndSettle();
      expect(find.text('History Song'), findsOneWidget);

      await tester.tap(find.text('Clear All'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Yes'));
      await tester.pumpAndSettle();
      expect(find.text('No watch history yet'), findsOneWidget);

      // Shorts player layout: no back button, no Save button, plain play icon, centered right rail with 4 buttons, thin Slider seekbar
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
      expect(find.text('Save'), findsNothing);
      expect(find.byType(ClayShortsActionButton), findsNWidgets(4));
      expect(find.text('Episodes'), findsOneWidget);
      expect(find.text('Download'), findsOneWidget);
      expect(find.text('Aspect'), findsOneWidget);
      expect(find.text('Settings'), findsOneWidget);

      // Center-aligned vertically on the right edge: Settings at top -> Episodes at bottom
      final settingsRect = tester.getRect(find.text('Settings'));
      final episodesRect = tester.getRect(find.text('Episodes'));
      final screenRect = tester.getRect(find.byType(PlayerDetailScreen));
      expect(settingsRect.bottom, lessThan(episodesRect.top));
      expect(episodesRect.left, greaterThan(screenRect.center.dx));
      expect(
        (settingsRect.top + episodesRect.bottom) / 2,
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

  testWidgets(
      'HomeScreen JioSaavn renders all 10 sections and SaavnCollectionScreen opens Album/Playlist tracks',
      (WidgetTester tester) async {
    const sampleData = SaavnHomeData(
      trendingNow: [
        SaavnMediaItem(id: 'tr1', title: 'Trending Track', type: SaavnMediaType.song),
      ],
      editorialPicks: [
        SaavnMediaItem(id: 'ed1', title: 'Editorial Playlist', type: SaavnMediaType.playlist),
      ],
      newReleasesPopHindi: [
        SaavnMediaItem(id: 'nr1', title: 'Pop Release', type: SaavnMediaType.song),
      ],
      newTrendingAlbums: [
        SaavnMediaItem(id: 'na1', title: 'New Album', type: SaavnMediaType.album),
      ],
      popHindiAlbums: [
        SaavnMediaItem(id: 'pa1', title: 'Pop Hindi Album', type: SaavnMediaType.album),
      ],
      topCharts: [
        SaavnMediaItem(id: 'tc1', title: 'Chart Top 50', type: SaavnMediaType.playlist),
      ],
      genresAndMoods: [
        SaavnMediaItem(id: 'gm1', title: 'Chill Mood', type: SaavnMediaType.playlist),
      ],
      topArtists: [
        SaavnMediaItem(id: 'ar1', title: 'Arijit Artist', type: SaavnMediaType.artist),
      ],
      freeHits: [
        SaavnMediaItem(id: 'fh1', title: 'Free Hit Mix', type: SaavnMediaType.playlist),
      ],
      bestOf90s: [
        SaavnMediaItem(id: 'b90', title: '90s Classic Mix', type: SaavnMediaType.playlist),
      ],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const HomeScreen(
          autoLoadOnInit: false,
          initialSaavnData: sampleData,
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Switch Server'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('JioSaavn'));
    await tester.pumpAndSettle();

    final expectedHeaders = [
      'Trending Now',
      'Editorial Picks',
      'New Releases: Pop Hindi',
      'New & Trending Albums',
      'Pop Hindi Albums',
      'Top Charts',
      'Genres & Moods',
      'Top Artists',
      'Free Hits',
      'Best of 90s',
    ];

    for (final header in expectedHeaders) {
      await tester.scrollUntilVisible(
        find.text(header),
        250,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text(header), findsOneWidget);
    }

    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('saavn_collection_test'),
        theme: buildMovieBoxClayLightTheme(),
        home: const SaavnCollectionScreen(
          autoLoad: false,
          mediaItem: SaavnMediaItem(
            id: 'col1',
            title: '90s Evergreen',
            subtitle: 'Hindi Collection',
            type: SaavnMediaType.playlist,
          ),
          initialTracks: [
            SaavnSongTrack(id: 't1', title: 'Pehla Nasha', artist: 'Udit Narayan'),
            SaavnSongTrack(id: 't2', title: 'Tujhe Dekha', artist: 'Kumar Sanu'),
          ],
        ),
      ),
    );
    await tester.pump();

    expect(find.text('90s Evergreen'), findsNWidgets(2));
    expect(find.text('Play All'), findsOneWidget);
    expect(find.text('Tracks'), findsOneWidget);
    expect(find.text('Pehla Nasha'), findsOneWidget);
    expect(find.text('Tujhe Dekha'), findsOneWidget);

    // SaavnCollectionScreen top-left thumbnail is compact portrait (58x88), not square
    final bannerArtFinder = find
        .descendant(
          of: find.byType(CustomScrollView),
          matching: find.byType(ClipRRect),
        )
        .first;
    final bannerArtSize = tester.getSize(bannerArtFinder);
    expect(bannerArtSize.width, 58);
    expect(bannerArtSize.height, 88);

    // ViewMoreScreen enables scroll load-more for JioSaavn sections
    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('saavn_view_more_test'),
        theme: buildMovieBoxClayLightTheme(),
        home: const ViewMoreScreen(
          server: AppServer.server6,
          section: CategorySection(
            id: 'saavn_trending',
            title: 'Trending Now',
            type: 'MUSIC',
            items: [
              MovieItem(id: 'tr1', title: 'Trending Track'),
            ],
          ),
        ),
      ),
    );
    await tester.pump();
    expect(find.byType(ClayGridLoadMoreSliver), findsOneWidget);
  });

  test('JioSaavnApiService parses lrclib plainLyrics and strips LRC timestamps',
      () {
    const lrc = '[ti:Tum Hi Ho]\n[00:12.40]Hum tere bin ab reh nahi sakte\n[00:17.85]Tere bina kya wajood mera';
    expect(
      JioSaavnApiService.stripLrcTimestamps(lrc),
      'Hum tere bin ab reh nahi sakte\nTere bina kya wajood mera',
    );
    const jsonList = '[{"id":1,"plainLyrics":"","syncedLyrics":"[00:05.10]First line\\n[00:10.00]Second line"}]';
    expect(
      JioSaavnApiService.parseLrclibLyrics(jsonList),
      'First line\nSecond line',
    );
    const jsonObj = '{"id":2,"plainLyrics":"Line A\\r\\nLine B","syncedLyrics":""}';
    expect(
      JioSaavnApiService.parseLrclibLyrics(jsonObj),
      'Line A\nLine B',
    );
  });

  testWidgets(
      'Shorts loading background renders pure black without cover thumbnail, and Up Next Queue cards match Cast-Grid uniform sizing',
      (WidgetTester tester) async {
    // Shorts loading background must NOT render CachedNetworkImage cover thumbnail
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const PlayerDetailScreen(
          autoLoad: false,
          server: AppServer.server4,
          movie: MovieItem(
            id: 'sh_blk',
            title: 'Black Load Short',
            coverUrl: 'https://example.com/short_cover.jpg',
            backdropUrl: 'https://example.com/short_backdrop.jpg',
            isShort: true,
            isSeries: true,
            isStoryTvServer: true,
          ),
        ),
      ),
    );
    await tester.pump();
    final shortsPageView = find.byType(PageView);
    expect(shortsPageView, findsOneWidget);
    expect(
      find.descendant(
        of: shortsPageView,
        matching: find.byType(CachedNetworkImage),
      ),
      findsNothing,
    );

    // MusicPlayerScreen Up Next Queue grid renders equal uniform cards even with very different title lengths
    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('uniform_queue_grid'),
        theme: buildMovieBoxClayLightTheme(),
        home: const MusicPlayerScreen(
          autoStart: false,
          initialTracks: [
            SaavnSongTrack(id: 'q1', title: 'Short'),
            SaavnSongTrack(
              id: 'q2',
              title: 'Extremely Long Bollywood Duet Track Title That Spans Two Lines Easily',
            ),
          ],
        ),
      ),
    );
    await tester.pump();
    await tester.tap(find.byTooltip('Queue'));
    await tester.pumpAndSettle();

    final queueArts = find.descendant(
      of: find.byType(GridView),
      matching: find.byType(ClipRRect),
    );
    expect(queueArts, findsNWidgets(2));
    expect(tester.getSize(queueArts.at(0)), tester.getSize(queueArts.at(1)));
  });

  testWidgets(
      'GlobalMusicMiniPlayer uses pill clay layout with spinning circular art, dismisses on Close or server switch, and DownloadsScreen launches offline movie/series/shorts/music playback',
      (WidgetTester tester) async {
    MusicPlaybackController.instance.resetForTest();
    MusicPlaybackController.instance.setStateForTest(
      tracks: const [
        SaavnSongTrack(
          id: 'bg1',
          title: 'Kesariya',
          artist: 'Arijit Singh',
          durationSec: 268,
        ),
        SaavnSongTrack(
          id: 'bg2',
          title: 'Chaleya',
          artist: 'Arijit Singh',
          durationSec: 200,
        ),
      ],
      isActive: true,
      isPlaying: true,
      position: const Duration(seconds: 30),
      duration: const Duration(seconds: 268),
    );

    final navKey = GlobalKey<NavigatorState>();
    await tester.pumpWidget(
      MaterialApp(
        navigatorKey: navKey,
        theme: buildMovieBoxClayLightTheme(),
        builder: (context, child) => Column(
          children: [
            GlobalMusicMiniPlayer(navigatorKey: navKey),
            Expanded(child: child ?? const SizedBox.shrink()),
          ],
        ),
        home: const HomeScreen(autoLoadOnInit: false),
      ),
    );
    await tester.pump();

    expect(find.byType(GlobalMusicMiniPlayer), findsOneWidget);
    expect(find.text('Kesariya'), findsOneWidget);
    expect(find.text('Arijit Singh'), findsOneWidget);
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byType(ClipOval),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byType(RotationTransition),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.close_rounded),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.skip_previous_rounded),
      ),
      findsNothing,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.pause_rounded),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.skip_next_rounded),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byWidgetPredicate(
          (w) => w is Semantics && w.properties.label == 'Close Mini Player',
        ),
      ),
      findsOneWidget,
    );
    final seekFinder = find.descendant(
      of: find.byType(GlobalMusicMiniPlayer),
      matching: find.byType(ClayThinSeekBar),
    );
    expect(seekFinder, findsOneWidget);
    expect(tester.widget<ClayThinSeekBar>(seekFinder).showThumb, isFalse);

    // Pausing stops circular rotation cleanly so animations settle
    MusicPlaybackController.instance.setStateForTest(
      tracks: const [
        SaavnSongTrack(
          id: 'bg1',
          title: 'Kesariya',
          artist: 'Arijit Singh',
          durationSec: 268,
        ),
      ],
      isActive: true,
      isPlaying: false,
      position: const Duration(seconds: 30),
      duration: const Duration(seconds: 268),
    );
    await tester.pumpAndSettle();
    expect(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.play_arrow_rounded),
      ),
      findsOneWidget,
    );

    // Switching server on HomeScreen stops & dismisses background music mini-player
    await tester.tap(find.byTooltip('Switch Server'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Lookr'));
    await tester.pumpAndSettle();
    expect(MusicPlaybackController.instance.isActive, isFalse);
    expect(find.text('Kesariya'), findsNothing);

    // Test Close button directly
    MusicPlaybackController.instance.setStateForTest(
      tracks: const [
        SaavnSongTrack(id: 'bg3', title: 'Apna Bana Le', artist: 'Sachin-Jigar'),
      ],
      isPlaying: false,
    );
    await tester.pump();
    expect(find.text('Apna Bana Le'), findsOneWidget);
    await tester.tap(
      find.descendant(
        of: find.byType(GlobalMusicMiniPlayer),
        matching: find.byIcon(Icons.close_rounded),
      ),
    );
    await tester.pump();
    expect(MusicPlaybackController.instance.isActive, isFalse);
    expect(find.text('Apna Bana Le'), findsNothing);
    MusicPlaybackController.instance.resetForTest();

    // Offline playback routing from DownloadsScreen (Movie, TV Series, Shorts, JioSaavn Music)
    final tempDir = Directory.systemTemp.createTempSync('clay_offline_play_');
    try {
      final movieFile = File('${tempDir.path}/offline_movie.mp4')
        ..writeAsBytesSync(const [0, 0, 0]);
      final ep1File = File('${tempDir.path}/ep1.mp4')
        ..writeAsBytesSync(const [0, 0, 0]);
      final ep2File = File('${tempDir.path}/ep2.mp4')
        ..writeAsBytesSync(const [0, 0, 0]);
      final audioFile = File('${tempDir.path}/song.m4a')
        ..writeAsBytesSync(const [0, 0, 0]);

      DownloadManager.instance.clearForTest();
      DownloadManager.instance.addTaskForTest(
        DownloadTask(
          id: 'dl_mov',
          title: 'Offline Film • 720p',
          server: AppServer.server1,
          subjectId: 'om1',
          resolution: '720p',
          status: DownloadTaskStatus.completed,
          progress: 1.0,
          savedFilePaths: [movieFile.path],
        ),
      );
      DownloadManager.instance.addTaskForTest(
        DownloadTask(
          id: 'dl_ser',
          title: 'Offline Drama • 2 episodes',
          server: AppServer.server1,
          subjectId: 'os1',
          resolution: '720p',
          isSeries: true,
          episodes: const [
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
          ],
          completedEpisodes: 2,
          status: DownloadTaskStatus.completed,
          progress: 1.0,
          savedFilePaths: [ep1File.path, ep2File.path],
        ),
      );
      DownloadManager.instance.addTaskForTest(
        DownloadTask(
          id: 'dl_short',
          title: 'Offline Short Reel • 2 episodes',
          server: AppServer.server5,
          subjectId: 'oshort1',
          resolution: '720p',
          isSeries: true,
          isShort: true,
          episodes: const [
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
          ],
          completedEpisodes: 2,
          status: DownloadTaskStatus.completed,
          progress: 1.0,
          savedFilePaths: [ep1File.path, ep2File.path],
        ),
      );
      DownloadManager.instance.addTaskForTest(
        DownloadTask(
          id: 'dl_aud',
          title: 'Offline Song - Singer',
          server: AppServer.server6,
          subjectId: 'oa1',
          resolution: '320k',
          status: DownloadTaskStatus.completed,
          progress: 1.0,
          savedFilePaths: [audioFile.path],
        ),
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const DownloadsScreen(),
        ),
      );
      await tester.pump();

      // Tap Movie download -> opens fullscreen PlayerDetailScreen
      await tester.tap(find.text('Offline Film • 720p'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump();
      expect(find.byType(PlayerDetailScreen), findsOneWidget);
      expect(find.byTooltip('Exit Fullscreen'), findsOneWidget);
      await tester.tap(find.byTooltip('Exit Fullscreen'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.byType(DownloadsScreen), findsOneWidget);

      // Tap TV Series download -> opens fullscreen PlayerDetailScreen with Episodes controls
      await tester.tap(find.text('Offline Drama • 2 episodes'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump();
      expect(find.byType(PlayerDetailScreen), findsOneWidget);
      expect(find.byTooltip('Exit Fullscreen'), findsOneWidget);
      expect(find.byTooltip('Episodes'), findsOneWidget);
      await tester.tap(find.byTooltip('Exit Fullscreen'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.byType(DownloadsScreen), findsOneWidget);

      // Tap Shorts download -> opens PlayerDetailScreen in vertical Shorts player mode
      await tester.tap(find.text('Offline Short Reel • 2 episodes'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump();
      expect(find.byType(PlayerDetailScreen), findsOneWidget);
      expect(find.byType(PageView), findsOneWidget);
      expect(find.byTooltip('Exit Fullscreen'), findsNothing);
      expect(find.byTooltip('Episodes'), findsOneWidget);
      expect(find.byTooltip('Back'), findsNothing);
      Navigator.of(tester.element(find.byType(PlayerDetailScreen))).pop();
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.byType(DownloadsScreen), findsOneWidget);

      // Tap Music download -> opens MusicPlayerScreen without Download or Queue buttons
      await tester.tap(find.text('Offline Song - Singer'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump();
      expect(find.byType(MusicPlayerScreen), findsOneWidget);
      expect(find.text('Offline Song'), findsOneWidget);
      expect(find.byTooltip('Download'), findsNothing);
      expect(find.byTooltip('Queue'), findsNothing);
    } finally {
      MusicPlaybackController.instance.resetForTest();
      DownloadManager.instance.clearForTest();
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  testWidgets(
      'MovieBoxClayApp removes duplicate top status-bar padding below GlobalMusicMiniPlayer when active',
      (WidgetTester tester) async {
    tester.view.padding = const FakeViewPadding(top: 132.0);
    addTearDown(tester.view.resetPadding);

    MusicPlaybackController.instance.resetForTest();
    addTearDown(MusicPlaybackController.instance.resetForTest);

    await tester.pumpWidget(const MovieBoxClayApp(autoLoadOnInit: false));
    await tester.pump();

    final scaffoldElWithoutMini = tester.element(find.byType(HomeScreen));
    expect(MediaQuery.paddingOf(scaffoldElWithoutMini).top, greaterThan(0.0));

    MusicPlaybackController.instance.setStateForTest(
      tracks: const [
        SaavnSongTrack(
          id: 'bg_gap',
          title: 'Daddy Cool',
          artist: 'Sachin-Jigar',
          durationSec: 210,
        ),
      ],
      isActive: true,
      isPlaying: true,
      position: const Duration(seconds: 25),
      duration: const Duration(seconds: 210),
    );
    await tester.pump();

    expect(find.byType(GlobalMusicMiniPlayer), findsOneWidget);
    final miniOuterCard = tester.widget<ClayContainer>(
      find
          .descendant(
            of: find.byType(GlobalMusicMiniPlayer),
            matching: find.byType(ClayContainer),
          )
          .first,
    );
    expect(miniOuterCard.radius, 8);
    final homeWithMini = tester.element(find.byType(HomeScreen));
    expect(MediaQuery.paddingOf(homeWithMini).top, equals(0.0));
  });

  test('DownloadTask multi-episode subStatsText shows MB during download, completion, and file-size fallback',
      () {
    const mb25 = 25 * 1024 * 1024;
    const mb10 = 10 * 1024 * 1024;

    final activeMulti = DownloadTask(
      id: 'ep_multi_active',
      title: 'Series • 2 episodes',
      server: AppServer.server4,
      subjectId: 's_multi',
      isSeries: true,
      episodes: const [
        DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
        DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
      ],
      completedEpisodes: 1,
      downloadedBytes: mb10,
      totalBytes: mb25,
      progress: 0.4,
      status: DownloadTaskStatus.downloading,
    );
    expect(activeMulti.subStatsText, '1/2 episodes • 40% • 10.0 MB / 25.0 MB');

    final tempDir = Directory.systemTemp.createTempSync('clay_mb_fallback_');
    try {
      final f1 = File('${tempDir.path}/ep1.mp4')
        ..writeAsBytesSync(List<int>.filled(1024 * 1024, 1));
      final f2 = File('${tempDir.path}/ep2.mp4')
        ..writeAsBytesSync(List<int>.filled(2 * 1024 * 1024, 2));
      final completedZeroBytes = DownloadTask(
        id: 'ep_multi_done',
        title: 'Series Done • 2 episodes',
        server: AppServer.server5,
        subjectId: 's_done',
        isSeries: true,
        episodes: const [
          DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
          DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
        ],
        completedEpisodes: 2,
        totalBytes: 0,
        downloadedBytes: 0,
        progress: 1.0,
        status: DownloadTaskStatus.completed,
        savedFilePaths: [f1.path, f2.path],
      );
      expect(completedZeroBytes.subStatsText, '2/2 episodes • 100% • 3.0 MB');
    } finally {
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  test('StoryTvApiService and FreeReelsApiService normalize zero-based episodes across cursors',
      () {
    const storyPage0 = '''
    {
      "data": {
        "content": [
          {"index": 0, "epsUrl": "https://cdn.example.com/ep1.m3u8"},
          {"index": 4, "epsUrl": "https://cdn.example.com/ep5.m3u8"}
        ]
      }
    }
    ''';
    const storyPage5 = '''
    {
      "data": {
        "content": [
          {"index": 5, "epsUrl": "https://cdn.example.com/ep6.m3u8"},
          {"index": 6, "epsUrl": "https://cdn.example.com/ep7.m3u8"}
        ]
      }
    }
    ''';
    final p0 = StoryTvApiService.parseEpisodeMetadataResponse('9988', storyPage0, cursor: 0);
    expect(p0.map((e) => e.index).toList(), [1, 5]);
    final p5 = StoryTvApiService.parseEpisodeMetadataResponse('9988', storyPage5, cursor: 5);
    expect(p5.map((e) => e.index).toList(), [6, 7]);
    expect(p5.first.url, 'https://cdn.example.com/ep6.m3u8');

    const freeReelsJson = '''
    {
      "data": {
        "info": {
          "episode_list": [
            {"id": "e1", "index": 0, "video_url": "https://fr.example.com/1.mp4"},
            {"id": "e2", "index": 1, "video_url": "https://fr.example.com/2.mp4"}
          ]
        }
      }
    }
    ''';
    final frEps = FreeReelsApiService.parseEpisodeListResponse(freeReelsJson);
    expect(frEps.map((e) => e.index).toList(), [1, 2]);
    expect(frEps[1].url, 'https://fr.example.com/2.mp4');
  });

  testWidgets(
      'Offline downloaded video players hide Settings button while MusicPlayerScreen lyrics popup maintains fixed width',
      (WidgetTester tester) async {
    final tempDir = Directory.systemTemp.createTempSync('clay_offline_ui_');
    try {
      final f1 = File('${tempDir.path}/movie.mp4')
        ..writeAsBytesSync(const [0, 1, 2, 3]);

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: PlayerDetailScreen(
            movie: const MovieItem(
              id: 'off_m1',
              title: 'Downloaded Film',
              subjectType: 1,
            ),
            server: AppServer.server1,
            autoLoad: false,
            startFullscreen: true,
            localFilePaths: [f1.path],
          ),
        ),
      );
      await tester.pump();
      expect(find.byTooltip('Settings'), findsNothing);
      expect(find.byIcon(Icons.settings_outlined), findsNothing);

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: PlayerDetailScreen(
            movie: const MovieItem(
              id: 'off_s1',
              title: 'Downloaded Short',
              isShort: true,
              isStoryTvServer: true,
              subjectType: 7,
            ),
            server: AppServer.server4,
            autoLoad: false,
            startFullscreen: false,
            localFilePaths: [f1.path],
            initialDownloadEpisodes: const [
              DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
            ],
          ),
        ),
      );
      await tester.pump();
      expect(find.text('Settings'), findsNothing);
      expect(find.byIcon(Icons.settings_outlined), findsNothing);

      // MusicPlayerScreen lyrics popup uses full fixed width regardless of short lyric text
      MusicPlaybackController.instance.setStateForTest(
        tracks: const [
          SaavnSongTrack(
            id: 'lyr1',
            title: 'Hi',
            artist: 'A',
            durationSec: 120,
          ),
        ],
        isActive: true,
        lyrics: 'Short line',
      );
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const MusicPlayerScreen(attachToController: true),
        ),
      );
      await tester.pump();
      await tester.tap(find.text('Swipe up for lyrics'));
      await tester.pumpAndSettle();

      final sheetTextFinder = find.text('Short line');
      expect(sheetTextFinder, findsOneWidget);
      final sheetBoxFinder = find.ancestor(
        of: sheetTextFinder,
        matching: find.byType(Container),
      );
      final sheetWidth = tester.getSize(sheetBoxFinder.first).width;
      final screenWidth = tester.getSize(find.byType(Scaffold).first).width;
      final expectedWidth = (screenWidth - 24).clamp(260.0, 600.0);
      expect(sheetWidth, closeTo(expectedWidth, 1.0));
    } finally {
      MusicPlaybackController.instance.resetForTest();
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  test(
      'JioSaavnApiService filters sample dummy tracks and parses WebRadio station songs',
      () {
    expect(
      JioSaavnApiService.isJunkSampleTrack(
        const SaavnSongTrack(id: 'x', title: 'This is a sample track'),
      ),
      isTrue,
    );
    expect(
      JioSaavnApiService.isJunkSampleTrack(
        const SaavnSongTrack(
          id: 'ok1',
          title: 'Kesariya',
          streamUrl: 'https://aac.saavncdn.com/test.mp4',
        ),
      ),
      isFalse,
    );

    const webRadioJson = '''
    {
      "0": {
        "song": {
          "id": "bad1",
          "title": "This is a sample track",
          "more_info": {
            "encrypted_media_url": "dummy",
            "singers": "Unknown"
          }
        }
      },
      "1": {
        "song": {
          "id": "raga1",
          "title": "Raag Yaman",
          "more_info": {
            "encrypted_media_url": "ID2ieOjCrwfgWvL5sXl4B1ImC5QfbsDy0n1l8bW2X6g=",
            "singers": "Pt. Bhimsen Joshi",
            "duration": "320"
          }
        }
      },
      "stationid": "st_123"
    }
    ''';
    final parsed = JioSaavnApiService.parseWebRadioSongsBody(webRadioJson);
    expect(parsed.length, 1);
    expect(parsed.first.title, 'Raag Yaman');
    expect(parsed.first.artist, 'Pt. Bhimsen Joshi');
  });

  testWidgets(
      'Shorts player overlay spans 100% height including punch-hole cutout area and has no dark gradient filter',
      (WidgetTester tester) async {
    tester.view.padding = const FakeViewPadding(top: 120.0, bottom: 72.0);
    tester.view.viewPadding = const FakeViewPadding(top: 120.0, bottom: 72.0);
    addTearDown(() {
      tester.view.resetPadding();
      tester.view.resetViewPadding();
    });

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const PlayerDetailScreen(
          autoLoad: false,
          server: AppServer.server4,
          movie: MovieItem(
            id: 'sh_100_pct',
            title: 'Full Height Short',
            description: 'Testing 100% overlay height',
            isShort: true,
            isSeries: true,
            isStoryTvServer: true,
            subjectType: 7,
          ),
        ),
      ),
    );
    await tester.pump();

    final screenSize = tester.getSize(find.byType(Scaffold).first);
    final overlayStackFinder = find
        .ancestor(
          of: find.byTooltip('Episodes'),
          matching: find.byType(Stack),
        )
        .first;
    final overlayRect = tester.getRect(overlayStackFinder);
    expect(overlayRect.top, equals(0.0));
    expect(overlayRect.height, equals(screenSize.height));

    // Must not use SafeArea around Shorts controls overlay or a dark gradient filter DecoratedBox
    expect(
      find.ancestor(
        of: overlayStackFinder,
        matching: find.byType(SafeArea),
      ),
      findsNothing,
    );
    final darkGradientFinder = find.descendant(
      of: overlayStackFinder,
      matching: find.byWidgetPredicate(
        (w) =>
            w is DecoratedBox &&
            w.decoration is BoxDecoration &&
            (w.decoration as BoxDecoration).gradient != null,
      ),
    );
    expect(darkGradientFinder, findsNothing);
  });

  testWidgets(
      'Offline multi-season series player builds per-season tabs and filters episodes cleanly while offline MusicPlayerScreen hides Download and Queue',
      (WidgetTester tester) async {
    final tempDir =
        Directory.systemTemp.createTempSync('clay_multi_season_offline_');
    try {
      final paths = List.generate(
        6,
        (i) => (File('${tempDir.path}/ep_$i.mp4')..writeAsBytesSync([0, i]))
            .path,
      );
      const targets = [
        DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
        DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 2),
        DownloadEpisodeTarget(seasonNumber: 2, episodeNumber: 2),
        DownloadEpisodeTarget(seasonNumber: 2, episodeNumber: 3),
        DownloadEpisodeTarget(seasonNumber: 3, episodeNumber: 1),
        DownloadEpisodeTarget(seasonNumber: 3, episodeNumber: 5),
      ];

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: PlayerDetailScreen(
            autoLoad: false,
            startFullscreen: true,
            server: AppServer.server1,
            movie: const MovieItem(
              id: 'cls_elite',
              title: 'Classroom of the Elite',
              isSeries: true,
              subjectType: 2,
            ),
            localFilePaths: paths,
            initialDownloadEpisodes: targets,
          ),
        ),
      );
      await tester.pump();

      expect(find.text('S1 • Ep 1 • Offline'), findsOneWidget);

      await tester.tap(find.byTooltip('Episodes'));
      await tester.pump();

      // Season tabs appear for all downloaded seasons (1, 2, 3)
      expect(find.text('Season 1'), findsOneWidget);
      expect(find.text('Season 2'), findsOneWidget);
      expect(find.text('Season 3'), findsOneWidget);

      // Season 1 shows ONLY its episodes (1, 2) without mixing S2/S3 duplicates
      expect(find.text('1'), findsOneWidget);
      expect(find.text('2'), findsOneWidget);
      expect(find.text('3'), findsNothing);
      expect(find.text('5'), findsNothing);

      // Switching to Season 2 shows S2 episodes (2, 3) without altering active playback
      await tester.tap(find.text('Season 2'));
      await tester.pump();
      expect(find.text('S1 • Ep 1 • Offline'), findsOneWidget);
      expect(find.text('1'), findsNothing);
      expect(find.text('2'), findsOneWidget);
      expect(find.text('3'), findsOneWidget);

      // Tap Ep 3 in Season 2 -> updates playback to S2 Ep 3
      await tester.tap(find.text('3'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.text('S2 • Ep 3 • Offline'), findsOneWidget);

      // Offline MusicPlayerScreen (both explicit isOffline & local path) hides Download and Queue
      final songFile = File('${tempDir.path}/track.m4a')
        ..writeAsBytesSync(const [1, 2, 3]);
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: MusicPlayerScreen(
            autoStart: false,
            isOffline: true,
            initialTracks: [
              SaavnSongTrack(
                id: 'off_song_1',
                title: 'Offline Melody',
                artist: 'Artist',
                streamUrl: songFile.path,
              ),
            ],
          ),
        ),
      );
      await tester.pump();

      expect(find.text('Offline Melody'), findsOneWidget);
      expect(find.byTooltip('Download'), findsNothing);
      expect(find.byTooltip('Queue'), findsNothing);
      expect(find.byTooltip('Shuffle'), findsOneWidget);
      expect(find.byTooltip('Repeat'), findsOneWidget);
      expect(find.byTooltip('Previous'), findsOneWidget);
      expect(find.byTooltip('Play'), findsOneWidget);
      expect(find.byTooltip('Next'), findsOneWidget);
    } finally {
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  testWidgets(
      'AppStorageService isolates watch history by server, DownloadsScreen aligns missing episode files, ViewMore hides unretryable retry chip, and SearchScreen guards stale load-more results',
      (WidgetTester tester) async {
    final tempDir =
        Directory.systemTemp.createTempSync('clay_minor_bugs_regression_');
    try {
      // 1. Cross-server WatchHistory entries sharing same id stay distinct
      await tester.runAsync(() async {
        AppStorageService.instance.configureForTest(tempDir);
        await AppStorageService.instance.recordVideoHistory(
          const MovieItem(id: 'shared_42', title: 'MovieBox Entry'),
          AppServer.server1,
        );
        await AppStorageService.instance.recordVideoHistory(
          const MovieItem(id: 'shared_42', title: 'Lookr Entry'),
          AppServer.server3,
        );
        await AppStorageService.instance.recordVideoHistory(
          const MovieItem(id: 'shared_42', title: 'MovieBox Updated'),
          AppServer.server1,
        );
        await AppStorageService.instance.reloadFromDiskForTest();
      });
      final history = AppStorageService.instance.watchHistory;
      expect(
        history.where((h) => h.id == 'shared_42').length,
        2,
      );
      expect(
        history.any(
          (h) => h.serverId == AppServer.server1.id && h.title == 'MovieBox Updated',
        ),
        isTrue,
      );
      expect(
        history.any(
          (h) => h.serverId == AppServer.server3.id && h.title == 'Lookr Entry',
        ),
        isTrue,
      );

      // 2. Deleted earlier offline episode keeps remaining S2E3 metadata aligned
      final survivingEp = File('${tempDir.path}/ep_s2_e3.mp4')
        ..writeAsBytesSync(const [1, 2, 3]);
      DownloadManager.instance.clearForTest();
      DownloadManager.instance.addTaskForTest(
        DownloadTask(
          id: 'dl_aligned_ser',
          title: 'Aligned Drama • 2 episodes',
          server: AppServer.server1,
          subjectId: 'aligned_ser_1',
          resolution: '720p',
          isSeries: true,
          episodes: const [
            DownloadEpisodeTarget(seasonNumber: 1, episodeNumber: 1),
            DownloadEpisodeTarget(seasonNumber: 2, episodeNumber: 3),
          ],
          completedEpisodes: 2,
          status: DownloadTaskStatus.completed,
          progress: 1.0,
          savedFilePaths: [
            '${tempDir.path}/deleted_ep_1.mp4',
            survivingEp.path,
          ],
        ),
      );
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const DownloadsScreen(),
        ),
      );
      await tester.pump();
      await tester.tap(find.text('Aligned Drama • 2 episodes'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump();
      expect(find.byType(PlayerDetailScreen), findsOneWidget);
      expect(find.text('S2 • Ep 3 • Offline'), findsOneWidget);
      expect(find.text('S1 • Ep 1 • Offline'), findsNothing);
      await tester.tap(find.byTooltip('Exit Fullscreen'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.byType(DownloadsScreen), findsOneWidget);

      // 3. ViewMoreScreen hides Retry chip when no reload endpoint applies
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: const ViewMoreScreen(
            server: AppServer.server1,
            section: CategorySection(
              id: 'static_empty',
              title: 'Empty Static Section',
              type: 'MOVIE',
              items: [],
            ),
          ),
        ),
      );
      await tester.pump();
      expect(find.text('No titles available yet'), findsOneWidget);
      expect(find.text('Retry'), findsNothing);

      // 4. SearchScreen discards stale page-2 load-more response after new query
      final staleAlphaPage2 = Completer<(List<MovieItem>, bool)>();
      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayLightTheme(),
          home: SearchScreen(
            initialServer: AppServer.server3,
            lookrSearchOverride: (query, page) async {
              if (query == 'alpha' && page == 1) {
                return (
                  const [
                    MovieItem(id: 'a1', title: 'Alpha One', source: 'lookr'),
                    MovieItem(id: 'a2', title: 'Alpha Two', source: 'lookr'),
                  ],
                  true,
                );
              }
              if (query == 'alpha' && page == 2) {
                return staleAlphaPage2.future;
              }
              return (
                const [
                  MovieItem(id: 'b1', title: 'Beta One', source: 'lookr'),
                  MovieItem(id: 'b2', title: 'Beta Two', source: 'lookr'),
                ],
                false,
              );
            },
          ),
        ),
      );
      await tester.pump();

      await tester.enterText(find.byType(TextField), 'alpha');
      await tester.tap(find.text('Go'));
      await tester.pumpAndSettle();
      expect(find.text('Alpha One'), findsOneWidget);
      expect(find.text('Load More Titles'), findsOneWidget);

      await tester.tap(find.text('Load More Titles'));
      await tester.pump();

      await tester.enterText(find.byType(TextField), 'beta');
      await tester.tap(find.text('Go'));
      await tester.pumpAndSettle();
      expect(find.text('Beta One'), findsOneWidget);

      staleAlphaPage2.complete((
        const [
          MovieItem(id: 'a3', title: 'Stale Alpha Three', source: 'lookr'),
        ],
        true,
      ));
      await tester.pumpAndSettle();
      expect(find.text('Stale Alpha Three'), findsNothing);
      expect(find.text('Beta One'), findsOneWidget);
    } finally {
      DownloadManager.instance.clearForTest();
      AppStorageService.instance.configureForTest(null);
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  test(
      'MovieBoxBffService signing, operating parsing, ranklistmulti, and deep links honor no-promo and no-forced-title rules',
      () {
    // 1. x-client-build and x-tr-signature signing format
    final clientBuild = MovieBoxBffService.buildClientBuild(
      1796814812570,
      randomPart: 313,
    );
    expect(
      clientBuild,
      '1796814812570000313.8a5ef63e072bb8b59e62df227ddb5dc3',
    );

    final signedPath = MovieBoxBffService.buildSignedUrlPath(
      'tab-operating-ranklistmulti',
      const {'opId': '388125635899703992', 'categoryId': '9167640870324258216'},
    );
    expect(
      signedPath,
      '/wefeed-mobile-bff/tab-operating-ranklistmulti?categoryId=9167640870324258216&opId=388125635899703992',
    );

    final trSig = MovieBoxBffService.buildTrSignature(
      method: 'GET',
      acceptHeader: '',
      contentTypeHeader: '',
      bodyBytes: null,
      timestampMs: 1796814812569,
      endpoint: 'tab-operating-ranklistmulti',
      queryParams: const {
        'opId': '388125635899703992',
        'categoryId': '9167640870324258216',
      },
    );
    expect(trSig, '1796814812569|2|RvN0q3Me2QkXYx8UsljEQw==');

    // 2. Parse operating page response: filter out promos/FILTER/SINGLE_IMAGE & image-less items
    const sampleOperatingJson = '''
{
  "code": 0,
  "data": {
    "hasMore": true,
    "version": "v_next_1",
    "items": [
      {
        "type": "BANNER",
        "opId": "b_op",
        "banner": {
          "banners": [
            {
              "id": "b_valid",
              "title": "",
              "image": {"url": "https://img.example.com/hero.jpg"},
              "subjectId": "sub_1",
              "detailPath": "hero-film"
            },
            {
              "id": "b_promo",
              "title": "Invite Friends Get Free Premium",
              "image": {"url": "https://img.example.com/promo.jpg"},
              "deepLink": "oneroom://web/web?url=https://movieboxhd.net/invite-friends"
            }
          ]
        }
      },
      {
        "type": "FILTER",
        "opId": "f1",
        "title": "All Movies"
      },
      {
        "type": "SINGLE_IMAGE",
        "opId": "si1",
        "title": "Get Free Premium"
      },
      {
        "type": "RANKING_LIST_MULTI_TAB",
        "opId": "388125635899703992",
        "title": "Trending Movies",
        "deepLink": "oneroom://com.community.oneroom?type=/rank/all&tabId=0&rankingListId=rl_1",
        "rankingListData": {
          "rankingListId": "rl_1",
          "items": [
            {
              "title": "South Indian",
              "categoryId": "9167640870324258216",
              "subjects": [
                {
                  "subjectId": "s1",
                  "title": "Scene",
                  "cover": {"url": "https://img.example.com/s1.jpg", "width": 300, "height": 450}
                },
                {
                  "subjectId": "s_no_img",
                  "title": "Missing Poster"
                }
              ]
            },
            {
              "title": "Bollywood",
              "categoryId": "111222"
            }
          ]
        }
      },
      {
        "type": "CUSTOM",
        "opId": "cust_1",
        "title": "",
        "customData": {
          "rowCount": 1,
          "items": [
            {
              "id": "c1",
              "title": "",
              "image": {"url": "https://img.example.com/custom.jpg", "width": 400, "height": 225},
              "subject": {
                "subjectId": "linked_1",
                "title": "Linked Title Should Not Leak"
              }
            }
          ]
        }
      },
      {
        "type": "SUBJECTS_MOVIE",
        "opId": "row_1",
        "title": "Popular Now",
        "subjects": [
          {
            "subjectId": "m_land",
            "title": "Landscape Hit",
            "cover": {"url": "https://img.example.com/land.jpg", "width": 800, "height": 450}
          }
        ]
      },
      {
        "type": "SPORT_LIVE",
        "opId": "sport_live_1",
        "title": "Live Sports",
        "liveList": [
          {
            "id": "lv_1",
            "homeName": "India",
            "awayName": "Australia",
            "image": {"url": "https://img.example.com/live.jpg"}
          }
        ]
      }
    ]
  }
}
''';

    final parsed = MovieBoxBffService.parseOperatingResponse(
      sampleOperatingJson,
      MovieBoxBffTab.home,
    );
    expect(parsed.isSuccess, isTrue);
    expect(parsed.hasMore, isTrue);
    expect(parsed.version, 'v_next_1');
    expect(parsed.banners.length, 1);
    expect(parsed.banners.first.id, 'sub_1');
    expect(parsed.banners.first.subjectId, 'sub_1');
    expect(parsed.banners.first.title, '');

    expect(parsed.blocks.length, 3);
    final rankingBlock = parsed.blocks[0] as MultiTabRankingUiBlock;
    expect(rankingBlock.ranking.tabs.length, 2);
    expect(rankingBlock.ranking.tabs.first.subjects.length, 1);
    expect(rankingBlock.ranking.tabs.first.subjects.first.id, 's1');

    final customBlock = parsed.blocks[1] as CustomGridBlock;
    expect(customBlock.title, '');
    expect(customBlock.hasViewMoreDestination, isFalse);
    expect(customBlock.items.first.title, '');
    expect(
      customBlock.items.first.imageUrl,
      'https://img.example.com/custom.jpg',
    );

    final rowBlock = parsed.blocks[2] as CarouselSectionBlock;
    expect(rowBlock.section.isLandscapeDetected, isTrue);
    expect(rowBlock.section.hasViewMoreDestination, isFalse);
    expect(rowBlock.section.items.length, 1);

    // 3. Parse tab-operating-ranklistmulti response (including trailing untitled more card)
    const rankMultiJson = '''
{
  "code": 0,
  "data": {
    "subjects": [
      {
        "subjectId": "rm_1",
        "title": "Kalki",
        "cover": {"url": "https://img.example.com/kalki.jpg", "width": 300, "height": 450}
      }
    ],
    "more": {
      "image": {"url": "https://img.example.com/more_card.jpg", "width": 300, "height": 450},
      "deepLink": "oneroom://open?type=/rank/all&rankingListId=rl_9"
    }
  }
}
''';
    final rankMulti =
        MovieBoxBffService.parseOperatingRankListMultiResponse(rankMultiJson);
    expect(rankMulti.length, 2);
    expect(rankMulti.first.title, 'Kalki');
    expect(rankMulti.last.id, '__more_card__');
    expect(rankMulti.last.title, '');
    expect(rankMulti.last.coverUrl, 'https://img.example.com/more_card.jpg');

    // 4. Deep-link parser routes
    expect(
      MovieBoxDeepLinkParser.parse(
        'oneroom://com.community.oneroom?type=/rank/all&tabId=2&rankingListId=rl_9&title=Top%20Action',
      ),
      isA<RankAllDeepLinkRoute>()
          .having((r) => r.rankingListId, 'rankingListId', 'rl_9')
          .having((r) => r.tabId, 'tabId', '2'),
    );
    expect(
      MovieBoxDeepLinkParser.parse(
        'oneroom://com.community.oneroom?type=/home/category&categoryType=25909&title=Thriller',
      ),
      isA<HomeCategoryDeepLinkRoute>()
          .having((r) => r.categoryType, 'categoryType', '25909'),
    );
    expect(
      MovieBoxDeepLinkParser.parse(
        'oneroom://com.community.oneroom?type=/movie/staff&staffId=991&name=Actor',
      ),
      isA<StaffProfileDeepLinkRoute>()
          .having((r) => r.staffId, 'staffId', '991'),
    );
    expect(
      MovieBoxDeepLinkParser.parse(
        'oneroom://com.community.oneroom?type=/movie/detail&subjectId=777&detailPath=sample',
      ),
      isA<MovieDetailDeepLinkRoute>()
          .having((r) => r.subjectId, 'subjectId', '777'),
    );
  });

  testWidgets(
      'MovieBox BFF widgets render 6 tabs, multi-tab ranking sub-tabs, and omit empty titles cleanly',
      (WidgetTester tester) async {
    MovieBoxBffTab? selectedTab;
    String? selectedSubCat;
    var allTapped = false;

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: SingleChildScrollView(
            child: Column(
              children: [
                ClayMobileTabSwitcher(
                  activeTab: MovieBoxBffTab.home,
                  onSelectTab: (t) => selectedTab = t,
                ),
                ClayMultiTabRankingSection(
                  ranking: const MultiTabRankingBlock(
                    id: 'op_1',
                    title: 'Trending Movies',
                    rankingListId: 'rl_1',
                    tabs: [
                      MultiTabRankingSubTab(
                        categoryId: 'cat_1',
                        title: 'South Indian',
                        subjects: [
                          MovieItem(
                            id: 'm1',
                            title: 'Pushpa',
                            coverUrl: 'https://img.example.com/pushpa.jpg',
                          ),
                        ],
                      ),
                      MultiTabRankingSubTab(
                        categoryId: 'cat_2',
                        title: 'Bollywood',
                      ),
                    ],
                  ),
                  activeCategoryId: 'cat_1',
                  items: const [
                    MovieItem(
                      id: 'm1',
                      title: 'Pushpa',
                      coverUrl: 'https://img.example.com/pushpa.jpg',
                    ),
                    MovieItem(
                      id: '__more_card__',
                      title: '',
                      coverUrl: 'https://img.example.com/more_card.jpg',
                    ),
                  ],
                  isLoadingSubTab: false,
                  onSelectSubTab: (sub) => selectedSubCat = sub.categoryId,
                  onAllTap: () => allTapped = true,
                  onMovieTap: _noopMovie,
                ),
                ClayCustomCollectionRow(
                  block: const CustomGridBlock(
                    blockId: 'c_1',
                    title: '',
                    deepLink: '',
                    rowCount: 1,
                    items: [
                      CustomCollectionItem(
                        id: 'ci_1',
                        title: '',
                        imageUrl: 'https://img.example.com/artwork.jpg',
                        imageWidth: 400,
                        imageHeight: 225,
                      ),
                    ],
                  ),
                  onItemTap: (_) {},
                ),
                const ClayHeroCarousel(
                  banners: [
                    HeroBanner(
                      id: 'hb_untitled',
                      title: '',
                      backdropUrl: 'https://img.example.com/banner.jpg',
                    ),
                  ],
                  onBannerTap: _noopBanner,
                  onPlayTap: _noopBanner,
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Home'), findsOneWidget);
    expect(find.text('Movies'), findsOneWidget);
    expect(find.text('TV Series'), findsOneWidget);
    expect(find.text('Anime'), findsOneWidget);
    expect(find.text('Indian'), findsOneWidget);
    expect(find.text('Shorts'), findsOneWidget);

    final homeChip = tester.widget<ClayPillChip>(
      find.ancestor(
        of: find.text('Home'),
        matching: find.byType(ClayPillChip),
      ),
    );
    expect(homeChip.borderRadius, 6);

    await tester.tap(find.text('Anime'));
    await tester.pump();
    expect(selectedTab, MovieBoxBffTab.anime);

    expect(find.text('Trending Movies'), findsOneWidget);
    expect(find.text('#1'), findsNothing);
    expect(find.text('#2'), findsNothing);
    expect(find.text('Pushpa'), findsOneWidget);

    await tester.tap(find.text('Bollywood'));
    await tester.pump();
    expect(selectedSubCat, 'cat_2');

    await tester.tap(find.text('All'));
    await tester.pump();
    expect(allTapped, isTrue);

    // Tapping the untitled last card in the ranking row triggers View More / All
    allTapped = false;
    await tester.tap(find.byType(ClayPortraitMovieCard).last);
    await tester.pump();
    expect(allTapped, isTrue);

    // Untitled hero banner omits overlay card & BackdropFilter, and landscape cards have no Play icon
    expect(find.byType(BackdropFilter), findsNothing);
    expect(find.byType(ClayLandscapeMovieCard), findsOneWidget);
    expect(find.byIcon(Icons.play_arrow_rounded), findsNothing);
  });

  testWidgets(
      'ClayMovieRow shows View More only when onViewMoreTap is provided',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: SingleChildScrollView(
            child: Column(
              children: [
                const ClayMovieRow(
                  section: CategorySection(
                    id: 'no_route',
                    title: 'No Route Row',
                    type: 'SUBJECTS_MOVIE',
                    items: [
                      MovieItem(
                        id: 'm1',
                        title: 'Movie One',
                        coverUrl: 'https://img.example.com/1.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                ),
                ClayMovieRow(
                  section: const CategorySection(
                    id: 'with_route',
                    title: 'With Route Row',
                    type: 'SUBJECTS_MOVIE',
                    deepLink: 'oneroom://open?type=/home/category&categoryType=99',
                    items: [
                      MovieItem(
                        id: 'm2',
                        title: 'Movie Two',
                        coverUrl: 'https://img.example.com/2.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                  onViewMoreTap: (_) {},
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('No Route Row'), findsOneWidget);
    expect(find.text('With Route Row'), findsOneWidget);
    expect(find.text('View More'), findsOneWidget);
  });

  testWidgets(
      'Compact MovieBox homepage cards use 90x135 portrait / 176x99 landscape, BoxFit.fill everywhere, and no #1 rank badges',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const Scaffold(
          body: SingleChildScrollView(
            child: Column(
              children: [
                ClayHeroCarousel(
                  banners: [
                    HeroBanner(
                      id: 'hb_fill',
                      title: 'Hero Stretch',
                      backdropUrl: 'https://img.example.com/hero.jpg',
                      posterUrl: 'https://img.example.com/poster.jpg',
                    ),
                  ],
                  onBannerTap: _noopBanner,
                  onPlayTap: _noopBanner,
                ),
                ClayMovieRow(
                  compactCards: true,
                  section: CategorySection(
                    id: 'compact_p',
                    title: 'Compact Portrait',
                    type: 'SUBJECTS_MOVIE',
                    items: [
                      MovieItem(
                        id: 'cp1',
                        title: 'Movie One',
                        coverUrl: 'https://img.example.com/p1.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                ),
                ClayMovieRow(
                  compactCards: true,
                  isLandscape: true,
                  section: CategorySection(
                    id: 'compact_l',
                    title: 'Compact Landscape',
                    type: 'SUBJECTS_MOVIE',
                    items: [
                      MovieItem(
                        id: 'cl1',
                        title: 'Movie Land',
                        backdropUrl: 'https://img.example.com/l1.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                ),
                ClayMovieRow(
                  section: CategorySection(
                    id: 'default_p',
                    title: 'Default Portrait',
                    type: 'SUBJECTS_MOVIE',
                    items: [
                      MovieItem(
                        id: 'dp1',
                        title: 'Other Server',
                        coverUrl: 'https://img.example.com/d1.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    final compactPortrait = tester.widget<ClayPortraitMovieCard>(
      find.byType(ClayPortraitMovieCard).first,
    );
    expect(compactPortrait.width, 90);
    expect(compactPortrait.posterHeight, 135);

    final compactLandscape = tester.widget<ClayLandscapeMovieCard>(
      find.byType(ClayLandscapeMovieCard).first,
    );
    expect(compactLandscape.width, 176);
    expect(compactLandscape.frameHeight, 99);

    final defaultPortrait = tester.widget<ClayPortraitMovieCard>(
      find.byType(ClayPortraitMovieCard).at(1),
    );
    expect(defaultPortrait.width, 128);
    expect(defaultPortrait.posterHeight, 192);

    expect(find.text('#1'), findsNothing);

    final cachedImages = tester
        .widgetList<CachedNetworkImage>(find.byType(CachedNetworkImage))
        .toList();
    expect(cachedImages, isNotEmpty);
    expect(cachedImages.every((img) => img.fit == BoxFit.fill), isTrue);

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const Scaffold(
          body: CustomScrollView(
            slivers: [
              ClayMovieSliverGrid(
                showRank: true,
                compactColumns: true,
                items: [
                  MovieItem(
                    id: 'g1',
                    title: 'Grid Ranked',
                    coverUrl: 'https://img.example.com/g1.jpg',
                  ),
                ],
                onMovieTap: _noopMovie,
              ),
            ],
          ),
        ),
      ),
    );
    await tester.pump();

    expect(find.text('Grid Ranked'), findsOneWidget);
    expect(find.text('#1'), findsNothing);
    final gridImages = tester
        .widgetList<CachedNetworkImage>(find.byType(CachedNetworkImage))
        .toList();
    expect(gridImages, isNotEmpty);
    expect(gridImages.every((img) => img.fit == BoxFit.fill), isTrue);

    // Verify View More / All conditional card sizing:
    // - without View More/All -> compact (90x135 / 176x99)
    // - with View More/All -> default (128x192 / 210x118)
    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: SingleChildScrollView(
            child: Column(
              children: [
                ClayMultiTabRankingSection(
                  ranking: const MultiTabRankingBlock(
                    id: 'rank_no_all',
                    title: 'No All Ranking',
                    tabs: [
                      MultiTabRankingSubTab(
                        categoryId: 'c1',
                        title: 'Top',
                        subjects: [
                          MovieItem(
                            id: 'na1',
                            title: 'Compact Rank Item',
                            coverUrl: 'https://img.example.com/na1.jpg',
                          ),
                        ],
                      ),
                    ],
                  ),
                  activeCategoryId: 'c1',
                  items: const [
                    MovieItem(
                      id: 'na1',
                      title: 'Compact Rank Item',
                      coverUrl: 'https://img.example.com/na1.jpg',
                    ),
                  ],
                  isLoadingSubTab: false,
                  compactCards: true,
                  onSelectSubTab: (_) {},
                  onAllTap: () {},
                  onMovieTap: _noopMovie,
                ),
                ClayMultiTabRankingSection(
                  ranking: const MultiTabRankingBlock(
                    id: 'rank_with_all',
                    title: 'With All Ranking',
                    rankingListId: 'rl_10',
                    tabs: [
                      MultiTabRankingSubTab(
                        categoryId: 'c2',
                        title: 'Hits',
                        subjects: [
                          MovieItem(
                            id: 'wa1',
                            title: 'Normal Rank Item',
                            coverUrl: 'https://img.example.com/wa1.jpg',
                          ),
                        ],
                      ),
                    ],
                  ),
                  activeCategoryId: 'c2',
                  items: const [
                    MovieItem(
                      id: 'wa1',
                      title: 'Normal Rank Item',
                      coverUrl: 'https://img.example.com/wa1.jpg',
                    ),
                  ],
                  isLoadingSubTab: false,
                  compactCards: false,
                  onSelectSubTab: (_) {},
                  onAllTap: () {},
                  onMovieTap: _noopMovie,
                ),
                ClayMovieRow(
                  isLandscape: true,
                  compactCards: false,
                  section: const CategorySection(
                    id: 'vm_land',
                    title: 'Landscape View More',
                    type: 'SUBJECTS_MOVIE',
                    deepLink: 'oneroom://open?type=/home/category&categoryType=1',
                    items: [
                      MovieItem(
                        id: 'vml1',
                        title: 'Normal Land',
                        backdropUrl: 'https://img.example.com/vml1.jpg',
                      ),
                    ],
                  ),
                  onMovieTap: _noopMovie,
                  onViewMoreTap: (_) {},
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    final rankCards = tester
        .widgetList<ClayPortraitMovieCard>(find.byType(ClayPortraitMovieCard))
        .toList();
    expect(rankCards[0].width, 90);
    expect(rankCards[0].posterHeight, 135);
    expect(rankCards[1].width, 128);
    expect(rankCards[1].posterHeight, 192);

    final vmLandCard = tester.widget<ClayLandscapeMovieCard>(
      find.byType(ClayLandscapeMovieCard).first,
    );
    expect(vmLandCard.width, 210);
    expect(vmLandCard.frameHeight, 118);

    // Verify refined compact/normal card decision helper:
    // 1. Has View More/All -> always normal size (false)
    expect(
      shouldUseCompactMovieBoxCards(
        hasDestination: true,
        totalCount: 6,
        titledCount: 0,
      ),
      isFalse,
    );
    // 2. No View More/All, and most/all cards show titles -> normal size (false)
    expect(
      shouldUseCompactMovieBoxCards(
        hasDestination: false,
        totalCount: 6,
        titledCount: 6,
      ),
      isFalse,
    );
    expect(
      shouldUseCompactMovieBoxCards(
        hasDestination: false,
        totalCount: 5,
        titledCount: 4,
      ),
      isFalse,
    );
    // 3. No View More/All, and cards do not have titles -> compact size (true)
    expect(
      shouldUseCompactMovieBoxCards(
        hasDestination: false,
        totalCount: 6,
        titledCount: 0,
      ),
      isTrue,
    );
  });

  test(
      'StoryTvApiService parses struct, handles last=true pagination quirk, mixed grid, episode cursor, and search',
      () {
    const structJson = '''
    {
      "data": {
        "sections": [
          {"id": "79", "lyt": "F1", "text": null, "acttxt": null},
          {"id": "568", "lyt": "TS1", "text": "Trending", "acttxt": "See All"},
          {"id": "120", "lyt": "CW1", "text": "Must Watch", "acttxt": null},
          {"id": "133", "lyt": "AD2", "text": "All Dramas", "acttxt": null}
        ]
      }
    }
    ''';
    final structSections = StoryTvApiService.parseHomepageStruct(structJson);
    expect(structSections.length, 4);
    expect(structSections[0].lyt, 'F1');
    expect(structSections[1].actionText, 'See All');
    expect(structSections[2].actionText, isEmpty);
    expect(structSections[3].id, '133');

    final twentyItems = List.generate(
      20,
      (i) => '''
      {
        "id": "${4500 + i}",
        "title": "Drama ${i + 1}",
        "imageUrl": "https://img.example/${i + 1}.jpg",
        "numOfEpisodes": null,
        "epUrl": "https://cdn.example/${i + 1}.m3u8",
        "watchInfo": {"totalEpisodes": "${30 + i}"},
        "metadata": {"genre": "Romance", "tags": ["Hot"]}
      }
      ''',
    ).join(',');
    final sectionBody =
        '{"data": {"content": [$twentyItems], "last": true, "totalPages": 1}}';
    final (secItems, secHasMore) =
        StoryTvApiService.parseSectionShowsResponse(sectionBody, size: 20);
    expect(secItems.length, 20);
    expect(secHasMore, isTrue);
    expect(secItems.first.totalEpisodes, 30);
    expect(secItems.first.directUrl, 'https://cdn.example/1.m3u8');
    expect(secItems.first.isStoryTvServer, isTrue);

    const mixedJson = '''
    {
      "data": {
        "content": [
          {
            "type": 0,
            "cardDetails": {
              "id": "4593",
              "title": "Adhura Ishq",
              "imageUrl": "https://img.example/adhura.jpg",
              "watchInfo": {"totalEpisodes": "49"}
            }
          },
          {
            "type": 1,
            "cardDetails": {
              "id": "196",
              "title": "Curated Reels",
              "shows": [
                {"id": "7001", "title": "Hidden Truth", "imageUrl": "https://img.example/7001.jpg"},
                {"id": "7002", "title": "Dark Secret", "imageUrl": "https://img.example/7002.jpg"}
              ]
            }
          }
        ]
      }
    }
    ''';
    final (mixedEntries, mixedHasMore) =
        StoryTvApiService.parseMixedGridResponse(mixedJson, size: 20);
    expect(mixedEntries.length, 2);
    expect(mixedHasMore, isFalse);
    expect(mixedEntries[0], isA<StoryTvSingleShowEntry>());
    final single = mixedEntries[0] as StoryTvSingleShowEntry;
    expect(single.movie.id, '4593');
    expect(single.movie.totalEpisodes, 49);
    expect(mixedEntries[1], isA<StoryTvCollectionRowEntry>());
    final row = mixedEntries[1] as StoryTvCollectionRowEntry;
    expect(row.title, 'Curated Reels');
    expect(row.items.length, 2);

    const metaJson = '''
    {
      "data": {
        "content": [
          {"index": 4, "contentId": "c4", "epsTitle": "Ep 4", "epsUrl": "https://cdn.example/ep4.m3u8"},
          {"index": 5, "contentId": "c5", "epsTitle": "Ep 5", "epsUrl": "https://cdn.example/ep5.m3u8"}
        ]
      }
    }
    ''';
    final episodes = StoryTvApiService.parseEpisodeMetadataResponse(
      '4593',
      metaJson,
      cursor: 3,
    );
    expect(episodes.length, 2);
    expect(episodes[0].index, 4);
    expect(episodes[0].url, 'https://cdn.example/ep4.m3u8');

    const searchJson = '''
    {
      "data": {
        "content": [
          {"id": "4593", "title": "Adhura", "imageUrl": "https://img.example/a.jpg"}
        ],
        "last": false,
        "totalPages": 3
      }
    }
    ''';
    final (sItems0, sMore0) =
        StoryTvApiService.parseSearchResponse(searchJson, page: 0, size: 20);
    expect(sItems0.length, 1);
    expect(sMore0, isTrue);
    final (_, sMore2) =
        StoryTvApiService.parseSearchResponse(searchJson, page: 2, size: 20);
    expect(sMore2, isFalse);
    expect(StoryTvApiService.primaryBaseUrl, 'https://storytv.ixadrama.in');
    expect(
      StoryTvApiService.fallbackBaseUrl,
      'https://elitemods-tv.onrender.com',
    );
  });

  testWidgets('ViewMoreScreen renders Story TV STORYTV_SECTION items cleanly',
      (WidgetTester tester) async {
    const section = CategorySection(
      id: 'storytv_sec_568',
      title: 'Story TV Trending',
      type: 'STORYTV_SECTION',
      genreTopId: '568',
      items: [
        MovieItem(
          id: '4593',
          title: 'Adhura Ishq',
          coverUrl: 'https://img.example/adhura.jpg',
          isShort: true,
          isSeries: true,
          isStoryTvServer: true,
        ),
      ],
    );
    expect(section.hasViewMoreDestination, isTrue);

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const ViewMoreScreen(
          section: section,
          server: AppServer.server4,
          accentColor: ClayPalette.rose,
        ),
      ),
    );
    await tester.pump();
    expect(find.text('Story TV Trending'), findsOneWidget);
    expect(find.text('Adhura Ishq'), findsOneWidget);
  });

  test(
      'MovieBox & Lookr strictly gate Shorts to subjectType == 7 while StoryTV/FreeReels remain Shorts',
      () {
    const nonShortsCorner = MovieItem(
      id: 'mb1',
      title: 'Short Film',
      genre: 'Short',
      corner: 'Shorts',
      subjectType: 2,
      isSeries: true,
      source: 'moviebox',
    );
    expect(nonShortsCorner.isShortsContent, isFalse);

    const lookrNonShorts = MovieItem(
      id: 'lk1',
      title: 'Portrait Drama',
      corner: 'ShortTV',
      subjectType: 2,
      isSeries: true,
      source: 'lookr',
    );
    expect(lookrNonShorts.isShortsContent, isFalse);

    const mbShorts = MovieItem(
      id: 'mb7',
      title: 'True Short',
      subjectType: 7,
      source: 'moviebox',
    );
    expect(mbShorts.isShortsContent, isTrue);

    const storyTvItem = MovieItem(
      id: 'st1',
      title: 'Story TV Drama',
      subjectType: 1,
      isStoryTvServer: true,
    );
    const freeReelsItem = MovieItem(
      id: 'fr1',
      title: 'FreeReels Drama',
      subjectType: 2,
      isFreeReelsServer: true,
    );
    expect(storyTvItem.isShortsContent, isTrue);
    expect(freeReelsItem.isShortsContent, isTrue);

    final bannerNonShorts = const HeroBanner(
      id: 'b1',
      title: 'Mini Drama',
      genre: 'Short',
      corner: 'ShortTV',
      subjectType: 1,
    ).toMovieItem();
    expect(bannerNonShorts.isShort, isFalse);
    expect(bannerNonShorts.isShortsContent, isFalse);

    final bannerShorts = const HeroBanner(
      id: 'b2',
      title: 'Vertical Short',
      subjectType: 7,
    ).toMovieItem();
    expect(bannerShorts.isShort, isTrue);
    expect(bannerShorts.isShortsContent, isTrue);

    const bffJson = '''
    {
      "data": {
        "hasMore": false,
        "operatingList": [
          {
            "type": "SUBJECTS_MOVIE",
            "title": "Short TV Picks",
            "opId": "op1",
            "subjects": [
              {
                "subjectId": "101",
                "title": "UGC Anime Series",
                "subjectType": 2,
                "corner": "ShortTV",
                "detailPath": "ugc-anime-101",
                "cover": {"url": "https://img.example/101.jpg"}
              },
              {
                "subjectId": "102",
                "title": "Real Short",
                "subjectType": 7,
                "corner": "Short",
                "detailPath": "minitv-102",
                "cover": {"url": "https://img.example/102.jpg"}
              }
            ]
          }
        ]
      }
    }
    ''';
    final bffParsed =
        MovieBoxBffService.parseOperatingResponse(bffJson, MovieBoxBffTab.shorts);
    final subjects =
        (bffParsed.blocks.first as CarouselSectionBlock).section.items;
    expect(subjects.length, 2);
    expect(subjects[0].subjectType, 2);
    expect(subjects[0].isShort, isFalse);
    expect(subjects[1].subjectType, 7);
    expect(subjects[1].isShort, isTrue);

    const homeFeedJson = '''
    {
      "data": {
        "operatingList": [
          {
            "type": "SUBJECTS_MOVIE",
            "title": "Shorts Spotlight",
            "subjects": [
              {
                "subjectId": "201",
                "title": "Corner Short But Type 1",
                "subjectType": 1,
                "corner": "Short",
                "genre": "Short",
                "detailPath": "ugc-anime-201",
                "cover": {"url": "https://img.example/201.jpg"}
              },
              {
                "subjectId": "202",
                "title": "SubjectType 7 Short",
                "subjectType": 7,
                "detailPath": "short-202",
                "cover": {"url": "https://img.example/202.jpg"}
              }
            ]
          }
        ]
      }
    }
    ''';
    final homeParsed = MovieBoxApiService.parseHomeFeedJson(homeFeedJson);
    final rowItems = homeParsed.sections.first.items;
    expect(rowItems.length, 2);
    expect(rowItems[0].isShort, isFalse);
    expect(rowItems[0].isShortsContent, isFalse);
    expect(rowItems[1].isShort, isTrue);
    expect(rowItems[1].isShortsContent, isTrue);
  });

  testWidgets(
      'Player settings and aspect popups adapt container colors dynamically for Light and Dark themes',
      (WidgetTester tester) async {
    const sampleStream = MovieStream(
      id: 's1',
      resolution: '720p',
      format: 'MP4',
      url: 'https://cdn.example/720.mp4',
    );

    Future<Color?> extractContainerColor(ThemeData theme) async {
      await tester.pumpWidget(
        MaterialApp(
          key: ValueKey('shorts_${theme.brightness.name}'),
          theme: theme,
          home: const Scaffold(
            body: ClayShortsSettingsSheet(
              streams: [sampleStream],
              selectedStream: sampleStream,
              onSelectStream: _noopStream,
              dubs: [],
              selectedDubIndex: 0,
              onSelectDub: _noopInt,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('Quality'), findsOneWidget);
      final sheetFinder = find.byType(ClayShortsSettingsSheet);
      final containers = tester
          .widgetList<Container>(
            find.descendant(of: sheetFinder, matching: find.byType(Container)),
          )
          .where((c) => c.decoration is BoxDecoration);
      return (containers.first.decoration as BoxDecoration).color;
    }

    final lightBg = await extractContainerColor(buildMovieBoxClayLightTheme());
    final darkBg = await extractContainerColor(buildMovieBoxClayDarkTheme());
    expect(lightBg, ClayPalette.playerLavender);
    expect(darkBg, ClayColors.dark.surfaceElevated);
    expect(darkBg, isNot(ClayPalette.playerLavender));

    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('landscape_dark'),
        theme: buildMovieBoxClayDarkTheme(),
        home: const Scaffold(
          body: ClayLandscapeSettingsPanel(
            streams: [sampleStream],
            selectedStream: sampleStream,
            onSelectStream: _noopStream,
            dubs: [],
            selectedDubIndex: 0,
            onSelectDub: _noopInt,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Quality'), findsOneWidget);
    final landscapeContainers = tester
        .widgetList<Container>(
          find.descendant(
            of: find.byType(ClayLandscapeSettingsPanel),
            matching: find.byType(Container),
          ),
        )
        .where((c) => c.decoration is BoxDecoration)
        .toList();
    final darkPanelColors = landscapeContainers
        .map((c) => (c.decoration as BoxDecoration).color)
        .whereType<Color>()
        .toList();
    expect(darkPanelColors, contains(ClayColors.dark.surfaceElevated));
    expect(darkPanelColors, isNot(contains(ClayPalette.playerLavender)));
  });

  test(
      'MovieBoxBffService parses search-suggest, search/v2 results, staff items, detailUrl fallback, and fallback tab filters',
      () {
    expect(
      MovieBoxSearchTab.values.map((t) => t.apiTabId).toList(),
      ['All', 'Movie', 'TV', 'ShortTV', 'Sports', 'Music', 'People', 'Education'],
    );

    const suggestJson = '''
      {
        "code": 0,
        "data": {
          "items": [
            {"type": 0, "word": "Krrish 3", "subject": null, "staff": null},
            {"type": 0, "word": "krrish 3"},
            {"type": 1, "word": null, "subject": {"title": "Koi... Mil Gaya"}},
            {"type": 2, "word": "", "staff": {"name": "Hrithik Roshan"}}
          ]
        }
      }
    ''';
    expect(
      MovieBoxBffService.parseSearchSuggestionsResponse(suggestJson),
      ['Krrish 3', 'Koi... Mil Gaya', 'Hrithik Roshan'],
    );

    const searchV2Json = '''
      {
        "code": 0,
        "data": {
          "pager": {"hasMore": true, "nextPage": "2", "page": "1", "perPage": 10},
          "results": [
            {
              "topicType": "SUBJECT",
              "subjects": [
                {
                  "subjectId": "101",
                  "subjectType": 1,
                  "title": "Krrish",
                  "detailPath": null,
                  "detailUrl": "https://movie-box.co/detail/krrish-hindi-e9jud4zbPK5",
                  "cover": {"url": "https://img.example.com/krrish.jpg"}
                },
                {
                  "subjectId": "707",
                  "subjectType": 7,
                  "title": "Quick Drama Short",
                  "detailUrl": "https://movie-box.co/detail/quick-short-abc123",
                  "cover": {"url": "https://img.example.com/short.jpg"}
                },
                {
                  "subjectId": "505",
                  "subjectType": 5,
                  "title": "Science Lesson",
                  "genre": "Education",
                  "cover": {"url": "https://img.example.com/edu.jpg"}
                }
              ],
              "staffs": []
            },
            {
              "topicType": "STAFF",
              "subjects": [],
              "staffs": [
                {
                  "staffId": "st_1",
                  "name": "Master Hrithik",
                  "avatarUrl": "",
                  "description": "Actor",
                  "subjectNum": 4,
                  "staffTypes": [{"id": 1, "name": "Actor"}]
                }
              ]
            }
          ]
        }
      }
    ''';

    final parsed = MovieBoxBffService.parseSearchV2Response(searchV2Json);
    expect(parsed.isSuccess, isTrue);
    expect(parsed.hasMore, isTrue);
    expect(parsed.items.length, 4);

    expect(parsed.items[0].detailPath, 'krrish-hindi-e9jud4zbPK5');
    expect(parsed.items[0].isShortsContent, isFalse);
    expect(parsed.items[1].subjectType, 7);
    expect(parsed.items[1].isShortsContent, isTrue);
    expect(parsed.items[1].detailPath, 'quick-short-abc123');
    expect(parsed.items[2].subjectType, 5);
    expect(parsed.items[3].source, 'staff');
    expect(parsed.items[3].genre, 'Actor');
    expect(parsed.items[3].corner, '4 works');

    expect(
      MovieBoxBffService.filterFallbackSearchItems(
        parsed.items,
        MovieBoxSearchTab.all,
      ).length,
      4,
    );
    expect(
      MovieBoxBffService.filterFallbackSearchItems(
        parsed.items,
        MovieBoxSearchTab.movies,
      ).map((e) => e.id).toList(),
      ['101'],
    );
    expect(
      MovieBoxBffService.filterFallbackSearchItems(
        parsed.items,
        MovieBoxSearchTab.shorts,
      ).map((e) => e.id).toList(),
      ['707'],
    );
    expect(
      MovieBoxBffService.filterFallbackSearchItems(
        parsed.items,
        MovieBoxSearchTab.education,
      ).map((e) => e.id).toList(),
      ['505'],
    );
    expect(
      MovieBoxBffService.filterFallbackSearchItems(
        parsed.items,
        MovieBoxSearchTab.people,
      ).map((e) => e.id).toList(),
      ['st_1'],
    );

    expect(
      MovieBoxBffService.effectiveFamilyModeForEndpoint(
        'subject-api/search-suggest',
      ),
      '0',
    );
    expect(
      MovieBoxBffService.effectiveFamilyModeForEndpoint(
        'subject-api/search/v2',
      ),
      '0',
    );
    expect(
      MovieBoxBffService.effectiveFamilyModeForEndpoint('tab-operating'),
      '1',
    );
    expect(
      MovieBoxBffService.effectiveFamilyModeForEndpoint(
        'subject-api/trending/v2',
      ),
      '1',
    );
    expect(
      MovieBoxBffService.buildClientInfoJson('b1'),
      contains('"X-Family-Mode":"1"'),
    );
    final searchClientInfo =
        MovieBoxBffService.buildClientInfoJson('b1', familyMode: '0');
    expect(searchClientInfo, contains('"X-Family-Mode":"0"'));
    final searchHeaders = MovieBoxBffService.buildRequestHeaders(
      token: 'Bearer test',
      clientBuild: 'b1',
      clientInfo: searchClientInfo,
      trSignature: 'sig',
      familyMode: '0',
    );
    expect(searchHeaders['x-family-mode'], '0');
    expect(searchHeaders['x-client-info'], contains('"X-Family-Mode":"0"'));
  });

  testWidgets(
      'MovieBox SearchScreen displays all 8 tabs and switches tab queries cleanly including People cards',
      (WidgetTester tester) async {
    AppStorageService.instance.configureForTest(null);
    final requestedTabs = <MovieBoxSearchTab>[];

    await tester.pumpWidget(
      MaterialApp(
        key: const ValueKey('moviebox_8_tabs_search_app'),
        theme: buildMovieBoxClayLightTheme(),
        home: SearchScreen(
          initialServer: AppServer.server1,
          movieBoxSearchOverride: (query, tab, page) async {
            requestedTabs.add(tab);
            switch (tab) {
              case MovieBoxSearchTab.people:
                return (
                  const [
                    MovieItem(
                      id: 'st_99',
                      title: 'Hrithik Roshan',
                      source: 'staff',
                      genre: 'Actor',
                      corner: '18 works',
                    ),
                  ],
                  false,
                );
              case MovieBoxSearchTab.education:
                return (
                  const [
                    MovieItem(
                      id: 'edu_1',
                      title: 'Space Science 101',
                      subjectType: 5,
                      genre: 'Education',
                    ),
                  ],
                  false,
                );
              default:
                return (
                  [
                    MovieItem(
                      id: 'mb_${tab.apiTabId}',
                      title: 'Hit ${tab.label}',
                    ),
                  ],
                  false,
                );
            }
          },
        ),
      ),
    );
    await tester.pump();

    await tester.enterText(find.byType(TextField), 'Krrish');
    await tester.tap(find.text('Go'));
    await tester.pumpAndSettle();

    expect(requestedTabs, [MovieBoxSearchTab.all]);
    expect(find.text('Hit All'), findsOneWidget);
    expect(find.text('All'), findsOneWidget);
    expect(find.text('Movies'), findsOneWidget);
    expect(find.text('Series'), findsOneWidget);
    expect(find.text('Shorts'), findsOneWidget);

    await tester.drag(find.byType(ListView).first, const Offset(-300, 0));
    await tester.pumpAndSettle();
    expect(find.text('Sports'), findsOneWidget);
    expect(find.text('Music'), findsOneWidget);
    expect(find.text('People'), findsOneWidget);
    expect(find.text('Education'), findsOneWidget);

    await tester.tap(find.text('People'));
    await tester.pumpAndSettle();
    expect(requestedTabs, [MovieBoxSearchTab.all, MovieBoxSearchTab.people]);
    expect(find.text('Hrithik Roshan'), findsOneWidget);

    await tester.tap(find.text('Education'));
    await tester.pumpAndSettle();
    expect(find.text('Space Science 101'), findsOneWidget);
  });

  testWidgets(
      'MobileStaffProfileScreen renders tall hero portrait without back or heart icons and shows Filmography',
      (WidgetTester tester) async {
    expect(formatFilmographyTitle(307), 'Filmography (307)');
    expect(formatFilmographyTitle(0), 'Filmography');

    final tempDir =
        Directory.systemTemp.createTempSync('staff_fav_test_');
    try {
      await tester.runAsync(() async {
        AppStorageService.instance.configureForTest(tempDir);
        await AppStorageService.instance.toggleFavoriteStaff('staff_persisted');
        await AppStorageService.instance.reloadFromDiskForTest();
      });
      expect(
        AppStorageService.instance.isFavoriteStaff('staff_persisted'),
        isTrue,
      );

      AppStorageService.instance.configureForTest(null);

      await tester.pumpWidget(
        MaterialApp(
          theme: buildMovieBoxClayDarkTheme(),
          home: MobileStaffProfileScreen(
            staffId: 'staff_307',
            initialName: 'Priyanka Chopra Jonas',
            staffInfoLoader: (_) async => const StaffProfileInfo(
              staffId: 'staff_307',
              name: 'Priyanka Chopra Jonas',
              staffTypes: ['Actor'],
              subjectNum: 317,
            ),
            staffSubjectsLoader: ({
              required String staffId,
              int start = 1,
              int end = 15,
            }) async =>
                const StaffSubjectListResult(
              totalCount: 307,
              hasMore: true,
              isSuccess: true,
              items: [
                MovieItem(
                  id: 'z1',
                  title: 'Zanjeer [Hindi]',
                  subjectType: 1,
                ),
                MovieItem(
                  id: 'z2',
                  title: 'Zanjeer',
                  subjectType: 1,
                ),
              ],
            ),
          ),
        ),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));

      expect(find.text('Priyanka Chopra Jonas'), findsOneWidget);
      expect(find.text('Actor'), findsOneWidget);
      expect(find.text('Filmography (307)'), findsOneWidget);
      expect(find.text('Zanjeer [Hindi]'), findsOneWidget);
      expect(find.text('Zanjeer'), findsOneWidget);
      expect(
        tester.getTopLeft(find.text('Filmography (307)')).dy,
        greaterThanOrEqualTo(460.0),
      );
      expect(find.byTooltip('Back'), findsNothing);
      expect(find.byTooltip('Favorite star'), findsNothing);
      expect(find.byIcon(Icons.arrow_back_rounded), findsNothing);
      expect(find.byIcon(Icons.favorite_border_rounded), findsNothing);
      expect(find.byIcon(Icons.favorite_rounded), findsNothing);
    } finally {
      AppStorageService.instance.configureForTest(null);
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  test('LookrApiService detects expired JWTs and normalizes Bearer tokens', () {
    const expiredBearer =
        'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTc5NzA0OTI1NiwiaWF0IjoxNzg5MjcyOTU2fQ.9lDW-RX6eRIdW0GYGIn-Q9HvHRASck7WC8SlTJC0yE0';
    const freshBearer =
        'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjU2NTI1NDEwNzg2NjMyMTg4MDAsImV4cCI6MTgwNDkxMjExOCwiaWF0IjoxNzk3MTM1ODE4fQ.gI67LOcYWFp3CtHOp0XtWvYl6IhWwZou4B1GpOY5cTs';

    expect(
      LookrApiService.isJwtExpired(expiredBearer, nowSeconds: 1797135906),
      isTrue,
    );
    expect(
      LookrApiService.isJwtExpired(freshBearer, nowSeconds: 1797135906),
      isFalse,
    );
    expect(LookrApiService.isJwtExpired('malformed'), isTrue);
    expect(LookrApiService.normalizeBearerToken('raw.jwt'), 'Bearer raw.jwt');
    expect(
      LookrApiService.normalizeBearerToken('Bearer raw.jwt'),
      'Bearer raw.jwt',
    );
    expect(LookrApiService.normalizeBearerToken('   '), '');
  });

  testWidgets('Player settings and DownloadPickerScreen show all available qualities without a 3-item cap', (WidgetTester tester) async {
    const streams = [
      MovieStream(id: '1', resolution: '1080', url: 'https://v/1080.mp4', size: 1000000),
      MovieStream(id: '2', resolution: '720', url: 'https://v/720.mp4', size: 700000),
      MovieStream(id: '3', resolution: '540', url: 'https://v/540.mp4', size: 500000),
      MovieStream(id: '4', resolution: '480', url: 'https://v/480.mp4', size: 400000),
      MovieStream(id: '5', resolution: '360', url: 'https://v/360.mp4', size: 250000),
      MovieStream(id: '6', resolution: '240', url: 'https://v/240.mp4', size: 150000),
    ];

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayShortsSettingsSheet(
            streams: streams,
            selectedStream: streams.first,
            onSelectStream: _noopStream,
            dubs: const [],
            selectedDubIndex: 0,
            onSelectDub: _noopInt,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    for (final label in ['1080p', '720p', '540p', '480p', '360p', '240p']) {
      expect(find.text(label), findsOneWidget);
    }

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: const DownloadPickerScreen(
          title: 'All Qualities Movie',
          server: AppServer.server1,
          subjectId: '',
          detailPath: '',
          initialStreams: streams,
        ),
      ),
    );
    await tester.pump();

    for (final label in ['1080P', '720P', '540P', '480P', '360P', '240P']) {
      expect(find.text(label), findsOneWidget);
    }
  });

  test('AppStorageService persists themeMode across app restarts', () async {
    final tempDir = Directory.systemTemp.createTempSync('moviebox_theme_test_');
    try {
      AppStorageService.instance.configureForTest(tempDir);
      await AppStorageService.instance.ensureLoaded();
      expect(AppStorageService.instance.themeMode, ThemeMode.light);

      await AppStorageService.instance.setThemeMode(ThemeMode.dark);
      await AppStorageService.instance.reloadFromDiskForTest();
      expect(AppStorageService.instance.themeMode, ThemeMode.dark);

      await AppStorageService.instance.setThemeMode(ThemeMode.light);
      await AppStorageService.instance.reloadFromDiskForTest();
      expect(AppStorageService.instance.themeMode, ThemeMode.light);
    } finally {
      AppStorageService.instance.configureForTest(null);
      if (tempDir.existsSync()) {
        tempDir.deleteSync(recursive: true);
      }
    }
  });

  testWidgets('Animated splash screen adapts to saved theme, shows Movies/TV Shows/Shorts/Music tagline, and transitions to HomeScreen', (WidgetTester tester) async {
    MusicPlaybackController.instance.resetForTest();
    addTearDown(MusicPlaybackController.instance.resetForTest);

    await tester.pumpWidget(
      const MovieBoxClayApp(
        autoLoadOnInit: false,
        initialThemeMode: ThemeMode.dark,
        showSplash: true,
        splashDuration: Duration(milliseconds: 600),
      ),
    );
    await tester.pump(const Duration(milliseconds: 250));

    expect(find.byType(ClayAnimatedSplashScreen), findsOneWidget);
    expect(find.text('MovieBox'), findsOneWidget);
    expect(
      find.text('Box of Movies, TV Shows, Shorts and Music'),
      findsOneWidget,
    );

    final splashMaterial = tester.widget<Material>(
      find.descendant(
        of: find.byType(ClayAnimatedSplashScreen),
        matching: find.byType(Material),
      ).first,
    );
    expect(splashMaterial.color, ClayColors.dark.canvas);

    await tester.pump(const Duration(milliseconds: 450));
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pumpAndSettle();

    expect(find.byType(ClayAnimatedSplashScreen), findsNothing);
    expect(find.byType(HomeScreen), findsOneWidget);
    final homeCtx = tester.element(find.byType(HomeScreen));
    expect(Theme.of(homeCtx).brightness, Brightness.dark);
  });

  test(
      'MovieStream supports >1080p resolutions (2K/1440p, 4K/UHD/2160p, 8K/4320p) and preserves all qualities sorted descending',
      () {
    expect(MovieStream.normalizeResolutionDigits('8K'), '4320');
    expect(MovieStream.normalizeResolutionDigits('7680x4320'), '4320');
    expect(MovieStream.normalizeResolutionDigits('4K'), '2160');
    expect(MovieStream.normalizeResolutionDigits('UHD'), '2160');
    expect(MovieStream.normalizeResolutionDigits('3840x2160'), '2160');
    expect(MovieStream.normalizeResolutionDigits('2K'), '1440');
    expect(MovieStream.normalizeResolutionDigits('WQHD'), '1440');
    expect(MovieStream.normalizeResolutionDigits('2560x1440'), '1440');
    expect(MovieStream.normalizeResolutionDigits('240p x265'), '240');

    const s8k = MovieStream(
      id: '8k',
      resolution: '8K',
      url: 'https://cdn.example.com/8k.mp4',
    );
    const s4k = MovieStream(
      id: '4k',
      resolution: 'UHD',
      format: 'DASH',
      url: 'https://cdn.example.com/4k.mpd',
    );
    const s2k = MovieStream(
      id: '2k',
      resolution: '2560x1440',
      url: 'https://cdn.example.com/2k.mp4',
    );
    const s1080 = MovieStream(
      id: '1080',
      resolution: '1080p',
      url: 'https://cdn.example.com/1080.mp4',
    );
    const s720 = MovieStream(
      id: '720',
      resolution: '720p',
      url: 'https://cdn.example.com/720.mp4',
    );
    const s240 = MovieStream(
      id: '240',
      resolution: '240p x265',
      url: 'https://cdn.example.com/240.mp4',
    );

    expect(s8k.displayLabel, '4320p');
    expect(s4k.displayLabel, '2160p');
    expect(s2k.displayLabel, '1440p');
    expect(s240.displayLabel, '240p');

    final normalized = MovieStream.normalizeTopQualities(const [
      s240,
      s1080,
      s4k,
      s720,
      s2k,
      s8k,
    ]);
    expect(
      normalized.map((s) => s.displayLabel).toList(),
      const ['1080p', '720p', '240p'],
    );
  });

  testWidgets(
      'Player quality panels and DownloadPickerScreen hide >1080p qualities (4320p, 2160p, 1440p)',
      (WidgetTester tester) async {
    final streams = MovieStream.normalizeTopQualities(const [
      MovieStream(id: 'q8k', resolution: '8K', url: 'https://x/4320.mp4'),
      MovieStream(id: 'q4k', resolution: '4K', url: 'https://x/2160.mp4'),
      MovieStream(id: 'q2k', resolution: '2560x1440', url: 'https://x/1440.mp4'),
      MovieStream(id: 'q1080', resolution: '1080p', url: 'https://x/1080.mp4'),
      MovieStream(id: 'q720', resolution: '720p', url: 'https://x/720.mp4'),
      MovieStream(id: 'q480', resolution: '480p', url: 'https://x/480.mp4'),
    ]);

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayLandscapeSettingsPanel(
            streams: streams,
            selectedStream: streams.first,
            onSelectStream: _noopStream,
            dubs: const [],
            selectedDubIndex: 0,
            onSelectDub: _noopInt,
          ),
        ),
      ),
    );
    await tester.pump();
    for (final label in const ['4320p', '2160p', '1440p']) {
      expect(find.text(label), findsNothing);
    }
    for (final label in const ['1080p', '720p', '480p']) {
      expect(find.text(label), findsOneWidget);
    }

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: Scaffold(
          body: ClayShortsSettingsSheet(
            streams: streams,
            selectedStream: streams.first,
            onSelectStream: _noopStream,
            dubs: const [],
            selectedDubIndex: 0,
            onSelectDub: _noopInt,
          ),
        ),
      ),
    );
    await tester.pump();
    for (final label in const ['4320p', '2160p', '1440p']) {
      expect(find.text(label), findsNothing);
    }
    for (final label in const ['1080p', '720p', '480p']) {
      expect(find.text(label), findsOneWidget);
    }

    await tester.pumpWidget(
      MaterialApp(
        theme: buildMovieBoxClayLightTheme(),
        home: DownloadPickerScreen(
          title: 'Ultra HD Film',
          server: AppServer.server1,
          subjectId: 'uhd_1',
          initialStreams: streams,
        ),
      ),
    );
    await tester.pump();
    for (final label in const ['4320P', '2160P', '1440P']) {
      expect(find.text(label), findsNothing);
    }
    for (final label in const ['1080P', '720P', '480P']) {
      expect(find.text(label), findsOneWidget);
    }
  });

  test(
      'ClayVideoController initializes 2160p streams with PlatformView and software-decoder flags and reports 4K video metrics',
      () async {
    TestWidgetsFlutterBinding.ensureInitialized();
    ClayVideoController.debugForceChannelOnUnsupportedPlatform = true;
    addTearDown(
      () => ClayVideoController.debugForceChannelOnUnsupportedPlatform = false,
    );

    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    const methodChannel = MethodChannel(ClayVideoController.methodChannelName);
    final recordedCreates = <Map<String, dynamic>>[];
    final sinks = <int, MockStreamHandlerEventSink>{};
    final preparedIds = <int>{};
    final emittedIds = <int>{};
    final createdEventChannels = <EventChannel>[];
    var nextId = 1;

    void tryEmit(int pid) {
      final sink = sinks[pid];
      if (sink == null ||
          !preparedIds.contains(pid) ||
          !emittedIds.add(pid)) {
        return;
      }
      final createArgs = recordedCreates[pid - 1];
      final isSw = createArgs['preferSoftwareDecoder'] == true;
      Future<void>.microtask(() {
        if (isSw) {
          sink.success(<String, dynamic>{
            'event': 'initialized',
            'width': 3840,
            'height': 2160,
            'durationMs': 180000,
            'hasVideoTrack': true,
            'hasSelectedVideoTrack': true,
          });
        } else {
          sink.success(<String, dynamic>{
            'event': 'error',
            'errorCodeName':
                'ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES',
            'message': 'HW decoder exceeds 4K capabilities',
            'isDecoderError': true,
          });
        }
      });
    }

    messenger.setMockMethodCallHandler(methodChannel, (MethodCall call) async {
      if (call.method == 'create') {
        final args = Map<String, dynamic>.from(call.arguments as Map);
        recordedCreates.add(args);
        final id = nextId++;
        final usePv = args['usePlatformView'] == true;
        final eventChannel = EventChannel(
          'com.aistudio.moviebox.clayplayer/events_$id',
        );
        createdEventChannels.add(eventChannel);
        messenger.setMockStreamHandler(
          eventChannel,
          MockStreamHandler.inline(
            onListen: (Object? arguments, MockStreamHandlerEventSink events) {
              sinks[id] = events;
              tryEmit(id);
            },
            onCancel: (Object? arguments) {
              sinks.remove(id);
            },
          ),
        );
        return <String, dynamic>{
          'playerId': id,
          'textureId': usePv ? -1 : (100 + id),
        };
      }
      if (call.method == 'prepare') {
        final args = Map<String, dynamic>.from(call.arguments as Map);
        final pid = (args['playerId'] as num).toInt();
        preparedIds.add(pid);
        tryEmit(pid);
        return null;
      }
      return null;
    });
    addTearDown(() {
      messenger.setMockMethodCallHandler(methodChannel, null);
      for (final ch in createdEventChannels) {
        messenger.setMockStreamHandler(ch, null);
      }
    });

    final hwAttempt = ClayVideoController.networkUrl(
      Uri.parse('https://example.com/scene_hindi_2160p.mp4'),
      httpHeaders: const {'Referer': 'https://movieboxph.org/'},
      formatHint: 'MP4',
      usePlatformView: true,
      preferSoftwareDecoder: false,
    );
    await expectLater(
      hwAttempt.initialize(),
      throwsA(
        isA<ClayPlaybackException>()
            .having((e) => e.isDecoderError, 'isDecoderError', isTrue),
      ),
    );
    await hwAttempt.dispose();

    final swAttempt = ClayVideoController.networkUrl(
      Uri.parse('https://example.com/scene_hindi_2160p.mp4'),
      httpHeaders: const {'Referer': 'https://movieboxph.org/'},
      formatHint: 'MP4',
      usePlatformView: true,
      preferSoftwareDecoder: true,
    );
    await swAttempt.initialize();
    expect(swAttempt.value.isInitialized, isTrue);
    expect(swAttempt.value.size, const Size(3840, 2160));
    expect(swAttempt.value.duration, const Duration(minutes: 3));
    expect(swAttempt.value.hasSelectedVideoTrack, isTrue);
    expect(recordedCreates.length, 2);
    expect(recordedCreates[0]['usePlatformView'], isTrue);
    expect(recordedCreates[0]['preferSoftwareDecoder'], isFalse);
    expect(recordedCreates[1]['usePlatformView'], isTrue);
    expect(recordedCreates[1]['preferSoftwareDecoder'], isTrue);

    expect(swAttempt.value.keepScreenOn, isFalse);
    await swAttempt.play();
    expect(swAttempt.value.isPlaying, isTrue);
    expect(swAttempt.value.keepScreenOn, isTrue);
    await swAttempt.pause();
    expect(swAttempt.value.isPlaying, isFalse);
    expect(swAttempt.value.keepScreenOn, isFalse);

    await swAttempt.seekTo(const Duration(seconds: 42));
    expect(swAttempt.value.position, const Duration(seconds: 42));
    await swAttempt.dispose();
  });

  test('Default splash duration includes extra 1 second hold (3200ms)', () {
    const app = MovieBoxClayApp(autoLoadOnInit: false);
    const splash = ClayAnimatedSplashScreen(onComplete: _noopVoid);
    expect(app.splashDuration, const Duration(milliseconds: 3200));
    expect(splash.duration, const Duration(milliseconds: 3200));
  });
}

void _noopBanner(HeroBanner _) {}
void _noopMovie(MovieItem _) {}
void _noopStream(MovieStream _) {}
void _noopInt(int _) {}
void _noopVoid() {}
