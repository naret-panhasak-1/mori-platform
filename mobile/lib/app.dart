import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/providers.dart';
import 'core/push_service.dart';
import 'router.dart';

ThemeData buildTheme() {
  return ThemeData(
    useMaterial3: true,
    colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF7A4E2D)),
    appBarTheme: const AppBarTheme(centerTitle: false),
    inputDecorationTheme: const InputDecorationTheme(border: OutlineInputBorder()),
  );
}

class MoriApp extends ConsumerStatefulWidget {
  const MoriApp({super.key});

  @override
  ConsumerState<MoriApp> createState() => _MoriAppState();
}

class _MoriAppState extends ConsumerState<MoriApp> {
  @override
  void initState() {
    super.initState();
    // Starts push notifications. Does nothing when Firebase is not configured for this build.
    ref.read(pushServiceProvider).start();
  }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(routerProvider);
    final locale = ref.watch(localeProvider);
    return MaterialApp.router(
      title: 'MORI',
      theme: buildTheme(),
      locale: locale,
      supportedLocales: const [Locale('en'), Locale('km')],
      localizationsDelegates: const [
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      scaffoldMessengerKey: rootMessengerKey,
      routerConfig: router,
    );
  }
}
