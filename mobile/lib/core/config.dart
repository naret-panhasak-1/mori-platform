/// Build-time configuration. Override with --dart-define, for example:
///   flutter run --dart-define=API_BASE=http://192.168.1.20:8080 --dart-define=DEV_TOOLS=true
class AppEnv {
  AppEnv._();

  /// 10.0.2.2 reaches the host machine from the Android emulator. Use your LAN IP on a real phone,
  /// or the production https URL in release builds.
  static const String apiBase = String.fromEnvironment('API_BASE', defaultValue: 'http://10.0.2.2:8080');

  /// Shows the "simulate payment" button (needs PAYMENT_MOCK_ENABLED=true on the backend). Never enable in release.
  static const bool devTools = bool.fromEnvironment('DEV_TOOLS', defaultValue: false);

  static const String appVersion = String.fromEnvironment('APP_VERSION', defaultValue: '1.0.0');

  static String get apiUrl => '$apiBase/api/v1';

  /// http -> ws, https -> wss
  static String get wsUrl => '${apiBase.replaceFirst(RegExp(r'^http'), 'ws')}/ws';
}
