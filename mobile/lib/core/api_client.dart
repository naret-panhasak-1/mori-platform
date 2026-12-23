import 'dart:async';
import 'dart:ui' show VoidCallback;

import 'package:dio/dio.dart';

import 'config.dart';
import 'jwt.dart';
import 'token_store.dart';

/// Error returned by the MORI backend (or a network failure), already worded for the user.
class ApiException implements Exception {
  const ApiException({required this.code, required this.message, this.status});

  final String code;
  final String message;
  final int? status;

  factory ApiException.fromDio(DioException e) {
    final data = e.response?.data;
    if (data is Map<String, dynamic> && data['message'] is String) {
      final fields = data['fieldErrors'];
      var message = data['message'] as String;
      if (fields is Map<String, dynamic> && fields.isNotEmpty) {
        message = fields.values.first.toString();
      }
      return ApiException(
        code: (data['code'] as String?) ?? 'ERROR',
        message: message,
        status: e.response?.statusCode,
      );
    }
    final isNetwork = e.type == DioExceptionType.connectionError ||
        e.type == DioExceptionType.connectionTimeout ||
        e.type == DioExceptionType.receiveTimeout ||
        e.type == DioExceptionType.sendTimeout;
    if (isNetwork) {
      return const ApiException(code: 'NETWORK', message: 'Cannot reach MORI. Check your connection and try again.');
    }
    return ApiException(
      code: 'ERROR',
      message: 'Something went wrong. Please try again.',
      status: e.response?.statusCode,
    );
  }

  @override
  String toString() => 'ApiException($code, $message)';
}

/// Dio wrapper that attaches the access token and, on a 401, refreshes it once (shared between concurrent
/// requests) and retries. If the refresh fails the session is cleared and [onSessionExpired] is called.
class ApiClient {
  ApiClient({required TokenStore tokens}) : _tokens = tokens {
    dio = Dio(BaseOptions(
      baseUrl: AppEnv.apiUrl,
      connectTimeout: const Duration(seconds: 15),
      receiveTimeout: const Duration(seconds: 20),
      headers: const {'Accept': 'application/json'},
    ));
    _refreshDio = Dio(BaseOptions(
      baseUrl: AppEnv.apiUrl,
      connectTimeout: const Duration(seconds: 15),
      receiveTimeout: const Duration(seconds: 20),
    ));
    dio.interceptors.add(InterceptorsWrapper(onRequest: _onRequest, onError: _onError));
  }

  final TokenStore _tokens;
  late final Dio dio;
  late final Dio _refreshDio;
  StoredSession? _session;
  Future<String>? _refreshing;

  /// Set by the auth controller so the UI can return to the login screen when the session dies.
  VoidCallback? onSessionExpired;

  String? get refreshToken => _session?.refreshToken;
  bool get hasSession => _session != null;

  Future<StoredSession?> loadSession() async {
    _session = await _tokens.read();
    return _session;
  }

  Future<void> setSession(StoredSession session) async {
    _session = session;
    await _tokens.save(session);
  }

  Future<void> clearSession() async {
    _session = null;
    await _tokens.clear();
  }

  /// A token valid for at least the next 30 seconds (used before opening the WebSocket).
  Future<String?> freshAccessToken() async {
    final session = _session;
    if (session == null) return null;
    return jwtIsExpiring(session.accessToken) ? _refresh() : session.accessToken;
  }

  void _onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    final session = _session;
    if (session != null && !options.headers.containsKey('Authorization')) {
      options.headers['Authorization'] = 'Bearer ${session.accessToken}';
    }
    handler.next(options);
  }

  Future<void> _onError(DioException error, ErrorInterceptorHandler handler) async {
    final request = error.requestOptions;
    final isAuthCall = request.path.startsWith('/auth/');
    final canRetry = error.response?.statusCode == 401 &&
        !isAuthCall &&
        request.extra['retried'] != true &&
        _session != null;
    if (!canRetry) {
      handler.next(error);
      return;
    }
    String token;
    try {
      token = await _refresh();
    } catch (_) {
      await clearSession();
      onSessionExpired?.call();
      handler.next(error);
      return;
    }
    request.extra['retried'] = true;
    request.headers['Authorization'] = 'Bearer $token';
    try {
      final response = await dio.fetch<dynamic>(request);
      handler.resolve(response);
    } on DioException catch (retryError) {
      handler.next(retryError);
    }
  }

  Future<String> _refresh() {
    return _refreshing ??= _doRefresh().whenComplete(() => _refreshing = null);
  }

  Future<String> _doRefresh() async {
    final session = _session;
    if (session == null) throw StateError('No session');
    final response = await _refreshDio.post<dynamic>('/auth/refresh', data: {'refreshToken': session.refreshToken});
    final data = response.data as Map<String, dynamic>;
    final next = StoredSession(
      accessToken: data['accessToken'] as String,
      refreshToken: data['refreshToken'] as String,
      user: data['user'] as Map<String, dynamic>,
    );
    await setSession(next);
    return next.accessToken;
  }

  /// Sends a request and converts failures into [ApiException].
  Future<dynamic> send(
    String method,
    String path, {
    Object? data,
    Map<String, dynamic>? query,
    Map<String, String>? headers,
  }) async {
    try {
      final response = await dio.request<dynamic>(
        path,
        data: data,
        queryParameters: query,
        options: Options(method: method, headers: headers),
      );
      return response.data;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }
}
