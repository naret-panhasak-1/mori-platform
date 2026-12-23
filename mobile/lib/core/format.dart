import 'package:intl/intl.dart';

String money(num? value, [String currency = 'USD']) {
  if (value == null) return '';
  return NumberFormat.simpleCurrency(name: currency).format(value);
}

String formatDateTime(DateTime? value) {
  if (value == null) return '';
  return DateFormat('d MMM, HH:mm').format(value);
}

String formatDate(DateTime? value) {
  if (value == null) return '';
  return DateFormat('d MMM yyyy').format(value);
}

String formatTime(DateTime value) => DateFormat('HH:mm').format(value);

/// PENDING_PAYMENT -> "Pending payment"
String humanize(String? value) {
  if (value == null || value.isEmpty) return '';
  final text = value.replaceAll('_', ' ').toLowerCase();
  return text[0].toUpperCase() + text.substring(1);
}

String distanceLabel(double? km) {
  if (km == null) return '';
  if (km < 1) return '${(km * 1000).round()} m';
  return '${km.toStringAsFixed(1)} km';
}

/// Table QR codes may contain the bare token or a URL ending in it.
String extractTableToken(String raw) {
  final trimmed = raw.trim();
  final queryless = trimmed.split('?').first;
  if (queryless.contains('/')) {
    final last = queryless.split('/').where((s) => s.isNotEmpty).toList();
    if (last.isNotEmpty) return last.last;
  }
  return trimmed;
}

/// "15% off" or "$1.00 off" for a coupon of [type] (PERCENT_DISCOUNT or FIXED_DISCOUNT) worth [value].
String couponDiscountLabel(String type, double value, [String currency = 'USD']) {
  if (type == 'PERCENT_DISCOUNT') {
    final text = value == value.roundToDouble() ? value.toStringAsFixed(0) : value.toStringAsFixed(1);
    return '$text% off';
  }
  return '${money(value, currency)} off';
}

/// Maps a notification / banner deep link to an app route, or null when it is not understood.
String? routeForDeepLink(String? link) {
  if (link == null || link.isEmpty) return null;
  final uri = Uri.tryParse(link);
  if (uri == null || uri.scheme != 'mori') return null;
  final host = uri.host;
  final segments = uri.pathSegments.where((s) => s.isNotEmpty).toList();
  switch (host) {
    case 'orders':
      return segments.isNotEmpty ? '/orders/${segments.first}' : '/orders';
    case 'rewards':
      return '/rewards';
    case 'membership':
      return '/cards';
    case 'menu':
      return '/menu';
    case 'promotions':
      return segments.isNotEmpty ? '/promotions/${segments.first}' : '/promotions';
    case 'coupons':
      return '/coupons';
    case 'support':
      return segments.isNotEmpty ? '/support/tickets/${segments.first}' : '/support';
    default:
      return null;
  }
}

/// The app route a tapped push notification should open. FCM delivers the backend's deep link in the data payload.
String? routeFromPushData(Map<String, dynamic> data) {
  final link = data['deepLink'];
  return link is String ? routeForDeepLink(link) : null;
}

/// Pickup time options: every 15 minutes starting at least [prepMinutes] from [now], rounded up.
List<DateTime> pickupSlots({required int prepMinutes, DateTime? now, int count = 12}) {
  final base = (now ?? DateTime.now()).add(Duration(minutes: prepMinutes + 1));
  final minute = ((base.minute + 14) ~/ 15) * 15;
  final start = DateTime(base.year, base.month, base.day, base.hour).add(Duration(minutes: minute));
  return List<DateTime>.generate(count, (i) => start.add(Duration(minutes: 15 * i)));
}

/// Turns what a customer types ("012 345 678", "12345678", "+855 12 345 678") into E.164, or null when it
/// cannot be a Cambodian mobile number.
String? normalizeKhPhone(String input) {
  var digits = input.replaceAll(RegExp(r'[^0-9]'), '');
  if (digits.isEmpty) return null;
  if (digits.startsWith('855')) {
    digits = digits.substring(3);
  } else if (digits.startsWith('0')) {
    digits = digits.substring(1);
  }
  final e164 = '+855$digits';
  return RegExp(r'^\+855[1-9]\d{7,8}$').hasMatch(e164) ? e164 : null;
}
