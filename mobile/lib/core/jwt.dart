import 'dart:convert';

/// Expiry of a JWT in seconds since the epoch, or 0 when it cannot be read.
int jwtExpiry(String token) {
  try {
    final parts = token.split('.');
    if (parts.length < 2) return 0;
    final payload = utf8.decode(base64Url.decode(base64.normalize(parts[1])));
    final exp = (jsonDecode(payload) as Map<String, dynamic>)['exp'];
    return exp is num ? exp.toInt() : 0;
  } catch (_) {
    return 0;
  }
}

bool jwtIsExpiring(String token, {int skewSeconds = 30, DateTime? now}) {
  final nowMs = (now ?? DateTime.now()).millisecondsSinceEpoch;
  return jwtExpiry(token) * 1000 - nowMs < skewSeconds * 1000;
}
