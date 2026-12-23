import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/auth/auth_controller.dart';
import '../router.dart';
import '../shared/navigation.dart';
import 'api_service.dart';
import 'data_providers.dart';
import 'format.dart';
import 'providers.dart';
import 'strings.dart';

/// Lets the push service show a banner from outside the widget tree.
final GlobalKey<ScaffoldMessengerState> rootMessengerKey = GlobalKey<ScaffoldMessengerState>();

/// Receives Firebase Cloud Messaging push notifications.
///
/// Push is optional: if the Firebase project files (google-services.json / GoogleService-Info.plist) are not
/// part of the build, [start] logs that and the app keeps working with the in-app notification inbox and the
/// live order tracking connection.
class PushService {
  PushService({
    required this.api,
    required this.auth,
    required this.deviceId,
    required this.router,
    required this.onForegroundMessage,
  });

  final ApiService api;
  final AuthController auth;
  final String deviceId;
  final GoRouter router;
  final void Function(RemoteMessage message) onForegroundMessage;

  final List<StreamSubscription<dynamic>> _subscriptions = [];
  bool _ready = false;
  bool _wasSignedIn = false;
  String? _pendingRoute;

  Future<void> start() async {
    try {
      await Firebase.initializeApp();
    } catch (e) {
      debugPrint('Push disabled: Firebase is not configured for this build ($e)');
      return;
    }
    final messaging = FirebaseMessaging.instance;
    try {
      await messaging.requestPermission();
    } catch (e) {
      debugPrint('Push permission request failed: $e');
    }
    _ready = true;

    _subscriptions
      ..add(messaging.onTokenRefresh.listen((_) => _registerToken()))
      ..add(FirebaseMessaging.onMessage.listen(onForegroundMessage))
      ..add(FirebaseMessaging.onMessageOpenedApp.listen(_handleTap));

    final launchedBy = await messaging.getInitialMessage();
    if (launchedBy != null) _handleTap(launchedBy);

    auth.addListener(_onAuthChanged);
    _onAuthChanged();
  }

  void _onAuthChanged() {
    final signedIn = auth.status == AuthStatus.signedIn;
    if (signedIn && !_wasSignedIn) {
      _registerToken();
      _openPending();
    }
    _wasSignedIn = signedIn;
  }

  Future<void> _registerToken() async {
    if (!_ready || auth.status != AuthStatus.signedIn) return;
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null) return;
      await api.registerDevice(
        deviceId: deviceId,
        fcmToken: token,
        platform: defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID',
      );
    } catch (e) {
      // The inbox and live tracking still work without push, so a failed registration is not an error screen.
      debugPrint('Could not register this device for push: $e');
    }
  }

  void _handleTap(RemoteMessage message) {
    final route = routeFromPushData(message.data);
    if (route == null) return;
    if (auth.status == AuthStatus.signedIn) {
      _open(route);
    } else {
      // The app was opened from the notification before the session was restored: go there after sign-in.
      _pendingRoute = route;
    }
  }

  void _openPending() {
    final route = _pendingRoute;
    if (route == null) return;
    _pendingRoute = null;
    _open(route);
  }

  void _open(String route) {
    if (shellRoutes.contains(route)) {
      router.go(route);
    } else {
      router.push(route);
    }
  }

  /// Opens the target of a notification that arrived while the app was open (used by the banner's button).
  void openFromMessage(RemoteMessage message) {
    final route = routeFromPushData(message.data);
    if (route != null) _open(route);
  }

  void dispose() {
    auth.removeListener(_onAuthChanged);
    for (final subscription in _subscriptions) {
      subscription.cancel();
    }
    _subscriptions.clear();
  }
}

final pushServiceProvider = Provider<PushService>((ref) {
  late final PushService service;
  service = PushService(
    api: ref.watch(apiServiceProvider),
    auth: ref.watch(authControllerProvider),
    deviceId: ref.watch(deviceIdProvider),
    router: ref.watch(routerProvider),
    onForegroundMessage: (message) {
      // Refresh the inbox badge and list, then show a banner the customer can tap.
      ref.invalidate(notificationsProvider);
      ref.invalidate(homeProvider);
      final notification = message.notification;
      if (notification == null) return;
      final hasTarget = routeFromPushData(message.data) != null;
      rootMessengerKey.currentState
        ?..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(
          content: Text([notification.title, notification.body].whereType<String>().join('\n')),
          duration: const Duration(seconds: 5),
          action: hasTarget
              ? SnackBarAction(label: AppStrings.lookup(ref.read(localeProvider).languageCode, 'viewNotification'), onPressed: () => service.openFromMessage(message))
              : null,
        ));
    },
  );
  ref.onDispose(service.dispose);
  return service;
});
