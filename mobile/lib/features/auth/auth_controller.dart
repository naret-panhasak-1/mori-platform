import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';

import '../../core/api_client.dart';
import '../../core/api_service.dart';
import '../../core/token_store.dart';
import '../../models/models.dart';

enum AuthStatus { booting, signedOut, signedIn }

/// Owns the signed-in state. The router listens to it, so signing in or out (or the session expiring)
/// moves the user to the right screen automatically.
class AuthController extends ChangeNotifier {
  AuthController({required ApiClient client, required ApiService api, required String deviceId})
      : _client = client,
        _api = api,
        _deviceId = deviceId;

  final ApiClient _client;
  final ApiService _api;
  final String _deviceId;

  AuthStatus status = AuthStatus.booting;
  AuthUser? user;

  void attach() {
    _client.onSessionExpired = handleSessionExpired;
  }

  /// Reads the stored session. The router keeps showing the splash screen until [finishBoot] is called.
  Future<void> loadSession() async {
    final stored = await _client.loadSession();
    if (stored != null) user = AuthUser.fromJson(stored.user);
  }

  void finishBoot() {
    status = user != null ? AuthStatus.signedIn : AuthStatus.signedOut;
    notifyListeners();
  }

  Future<void> requestOtp(String phone) => _api.requestOtp(phone);

  Future<void> verifyOtp({
    required String phone,
    required String code,
    String? fullName,
    required bool acceptTerms,
  }) async {
    final result = await _api.verifyOtp(
      phone: phone,
      code: code,
      deviceId: _deviceId,
      deviceName: 'MORI app (${_platformName()})',
      fullName: fullName,
      acceptTerms: acceptTerms,
    );
    await _client.setSession(StoredSession(
      accessToken: result.accessToken,
      refreshToken: result.refreshToken,
      user: result.user.raw,
    ));
    user = result.user;
    status = AuthStatus.signedIn;
    notifyListeners();
  }

  Future<void> logout() async {
    final refresh = _client.refreshToken;
    try {
      if (refresh != null) await _api.logout(refresh);
    } catch (_) {
      // The local session is removed either way.
    }
    await _clear();
  }

  /// Called after the account was deleted on the server.
  Future<void> signOutLocally() => _clear();

  void handleSessionExpired() {
    user = null;
    status = AuthStatus.signedOut;
    notifyListeners();
  }

  void updateUser(AuthUser updated) {
    user = updated;
    notifyListeners();
  }

  Future<void> _clear() async {
    await _client.clearSession();
    user = null;
    status = AuthStatus.signedOut;
    notifyListeners();
  }

  String _platformName() {
    try {
      return Platform.operatingSystem;
    } catch (_) {
      return 'unknown';
    }
  }
}
