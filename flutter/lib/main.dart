import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/home_screen.dart';
import 'theme/clay_theme.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: ClayPalette.canvas,
      systemNavigationBarIconBrightness: Brightness.light,
    ),
  );
  runApp(const MovieBoxClayApp());
}

class MovieBoxClayApp extends StatelessWidget {
  const MovieBoxClayApp({super.key, this.autoLoadOnInit = true});

  final bool autoLoadOnInit;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'MovieBox',
      debugShowCheckedModeBanner: false,
      theme: buildMovieBoxClayTheme(),
      home: HomeScreen(autoLoadOnInit: autoLoadOnInit),
    );
  }
}
