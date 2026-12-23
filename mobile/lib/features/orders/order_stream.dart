import 'dart:async';
import 'dart:convert';

import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../../core/api_client.dart';
import '../../core/config.dart';

/// Live status updates for one order over STOMP/WebSocket. It reconnects by itself with a fresh access token.
/// The order screen also polls, so a dropped connection only delays updates, it never hides them.
class OrderStream {
  OrderStream({required this.client, required this.orderId, required this.onEvent});

  final ApiClient client;
  final String orderId;
  final void Function(Map<String, dynamic> event) onEvent;

  StompClient? _stomp;
  Timer? _retry;
  bool _stopped = false;

  Future<void> start() => _connect();

  void stop() {
    _stopped = true;
    _retry?.cancel();
    _stomp?.deactivate();
    _stomp = null;
  }

  Future<void> _connect() async {
    if (_stopped) return;
    String? token;
    try {
      token = await client.freshAccessToken();
    } catch (_) {
      token = null;
    }
    if (_stopped) return;
    if (token == null) {
      _scheduleRetry();
      return;
    }
    final stomp = StompClient(
      config: StompConfig(
        url: AppEnv.wsUrl,
        reconnectDelay: Duration.zero,
        stompConnectHeaders: {'Authorization': 'Bearer $token'},
        webSocketConnectHeaders: {'Authorization': 'Bearer $token'},
        onConnect: (StompFrame frame) {
          _stomp?.subscribe(destination: '/topic/orders/$orderId', callback: _onMessage);
        },
        onWebSocketError: (dynamic error) => _scheduleRetry(),
        onStompError: (StompFrame frame) => _scheduleRetry(),
        onWebSocketDone: _scheduleRetry,
      ),
    );
    _stomp = stomp;
    stomp.activate();
  }

  void _onMessage(StompFrame frame) {
    final body = frame.body;
    if (body == null) return;
    try {
      final decoded = jsonDecode(body);
      if (decoded is Map<String, dynamic>) onEvent(decoded);
    } catch (_) {
      // Ignore malformed events; polling keeps the screen correct.
    }
  }

  void _scheduleRetry() {
    if (_stopped) return;
    _retry?.cancel();
    _stomp?.deactivate();
    _stomp = null;
    _retry = Timer(const Duration(seconds: 4), _connect);
  }
}
