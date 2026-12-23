import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:uuid/uuid.dart';

import '../features/auth/auth_controller.dart';
import '../models/models.dart';
import 'api_client.dart';
import 'api_service.dart';
import 'token_store.dart';

/// Overridden in main() once SharedPreferences has been loaded.
final sharedPrefsProvider = Provider<SharedPreferences>((ref) {
  throw UnimplementedError('sharedPrefsProvider must be overridden in main()');
});

final tokenStoreProvider = Provider<TokenStore>((ref) => TokenStore());

final apiClientProvider = Provider<ApiClient>((ref) => ApiClient(tokens: ref.watch(tokenStoreProvider)));

final apiServiceProvider = Provider<ApiService>((ref) => ApiService(ref.watch(apiClientProvider)));

/// A random id created on first launch; the backend uses it to list and revoke this device's session.
final deviceIdProvider = Provider<String>((ref) {
  final prefs = ref.watch(sharedPrefsProvider);
  final existing = prefs.getString('device_id');
  if (existing != null) return existing;
  final created = const Uuid().v4();
  prefs.setString('device_id', created);
  return created;
});

final authControllerProvider = Provider<AuthController>((ref) {
  final controller = AuthController(
    client: ref.watch(apiClientProvider),
    api: ref.watch(apiServiceProvider),
    deviceId: ref.watch(deviceIdProvider),
  );
  controller.attach();
  ref.onDispose(controller.dispose);
  return controller;
});

class LocaleController extends Notifier<Locale> {
  @override
  Locale build() => Locale(ref.read(sharedPrefsProvider).getString('locale') ?? 'en');

  Future<void> setLanguage(String code) async {
    await ref.read(sharedPrefsProvider).setString('locale', code);
    state = Locale(code);
  }
}

final localeProvider = NotifierProvider<LocaleController, Locale>(LocaleController.new);

/// The outlet the customer is ordering from. Persisted so it survives app restarts.
class SelectedOutlet extends Notifier<Outlet?> {
  static const _key = 'selected_outlet';

  @override
  Outlet? build() {
    final raw = ref.read(sharedPrefsProvider).getString(_key);
    if (raw == null) return null;
    try {
      return Outlet.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    } catch (_) {
      return null;
    }
  }

  Future<void> select(Outlet outlet) async {
    await ref.read(sharedPrefsProvider).setString(_key, jsonEncode(outlet.raw));
    state = outlet;
  }

  Future<void> clear() async {
    await ref.read(sharedPrefsProvider).remove(_key);
    state = null;
  }
}

final selectedOutletProvider = NotifierProvider<SelectedOutlet, Outlet?>(SelectedOutlet.new);
