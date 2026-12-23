import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/core/jwt.dart';
import 'package:mori_app/features/auth/auth_controller.dart';
import 'package:mori_app/features/orders/order_status.dart';
import 'package:mori_app/router.dart';

String token(int exp) {
  final payload = base64Url.encode(utf8.encode(jsonEncode({'sub': 'u', 'exp': exp}))).replaceAll('=', '');
  return 'header.$payload.signature';
}

void main() {
  group('jwt', () {
    test('reads the expiry', () {
      expect(jwtExpiry(token(2000000000)), 2000000000);
    });

    test('unreadable tokens count as expired', () {
      expect(jwtExpiry('garbage'), 0);
      expect(jwtIsExpiring('garbage'), isTrue);
    });

    test('flags tokens expiring inside the skew window', () {
      final now = DateTime.fromMillisecondsSinceEpoch(1000000000000);
      expect(jwtIsExpiring(token(1000000010), now: now), isTrue);
      expect(jwtIsExpiring(token(1000000600), now: now), isFalse);
    });
  });

  group('router redirects', () {
    test('everything waits on the splash screen while booting', () {
      expect(redirectFor(status: AuthStatus.booting, location: '/home'), '/splash');
      expect(redirectFor(status: AuthStatus.booting, location: '/splash'), isNull);
    });

    test('signed-out users can only see the login flow', () {
      expect(redirectFor(status: AuthStatus.signedOut, location: '/home'), '/login');
      expect(redirectFor(status: AuthStatus.signedOut, location: '/orders/1'), '/login');
      expect(redirectFor(status: AuthStatus.signedOut, location: '/login'), isNull);
      expect(redirectFor(status: AuthStatus.signedOut, location: '/otp'), isNull);
    });

    test('signed-in users are moved off the login screens', () {
      expect(redirectFor(status: AuthStatus.signedIn, location: '/login'), '/home');
      expect(redirectFor(status: AuthStatus.signedIn, location: '/otp'), '/home');
      expect(redirectFor(status: AuthStatus.signedIn, location: '/splash'), '/home');
      expect(redirectFor(status: AuthStatus.signedIn, location: '/orders/1'), isNull);
    });
  });

  group('order status', () {
    test('only the happy path has progress steps', () {
      expect(orderStepIndex('PAID'), 0);
      expect(orderStepIndex('READY'), 3);
      expect(orderStepIndex('COMPLETED'), 4);
      expect(orderStepIndex('CANCELLED'), -1);
      expect(orderStepIndex('PENDING_PAYMENT'), -1);
    });

    test('every status has a headline key', () {
      for (final status in ['PENDING_PAYMENT', 'PAID', 'ACCEPTED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED', 'REFUNDED']) {
        expect(orderStatusKey(status), startsWith('status'));
      }
    });
  });
}
