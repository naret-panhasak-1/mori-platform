import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/core/format.dart';

void main() {
  group('money and labels', () {
    test('formats money', () {
      expect(money(3.5), '\$3.50');
      expect(money(null), '');
    });

    test('humanizes enum values', () {
      expect(humanize('PENDING_PAYMENT'), 'Pending payment');
      expect(humanize(null), '');
    });

    test('labels coupon discounts', () {
      expect(couponDiscountLabel('PERCENT_DISCOUNT', 15), '15% off');
      expect(couponDiscountLabel('PERCENT_DISCOUNT', 12.5), '12.5% off');
      expect(couponDiscountLabel('FIXED_DISCOUNT', 1), '\$1.00 off');
    });

    test('formats distances', () {
      expect(distanceLabel(0.45), '450 m');
      expect(distanceLabel(1.234), '1.2 km');
      expect(distanceLabel(null), '');
    });
  });

  group('normalizeKhPhone', () {
    test('accepts the formats customers type', () {
      expect(normalizeKhPhone('012 345 678'), '+85512345678');
      expect(normalizeKhPhone('12345678'), '+85512345678');
      expect(normalizeKhPhone('+855 12 345 678'), '+85512345678');
      expect(normalizeKhPhone('85512345678'), '+85512345678');
    });

    test('rejects numbers that cannot be Cambodian mobiles', () {
      expect(normalizeKhPhone(''), isNull);
      expect(normalizeKhPhone('0123'), isNull);
      expect(normalizeKhPhone('+14155550100'), isNull);
    });
  });

  group('table QR codes', () {
    test('keeps a bare token', () {
      expect(extractTableToken('demo-bkk1-t1'), 'demo-bkk1-t1');
      expect(extractTableToken('  abc  '), 'abc');
    });

    test('takes the last path segment of a URL and drops the query', () {
      expect(extractTableToken('https://mori.example/t/abc123?x=1'), 'abc123');
    });
  });

  group('deep links', () {
    test('maps known links to routes', () {
      expect(routeForDeepLink('mori://orders/abc'), '/orders/abc');
      expect(routeForDeepLink('mori://orders'), '/orders');
      expect(routeForDeepLink('mori://rewards'), '/rewards');
      expect(routeForDeepLink('mori://coupons'), '/coupons');
      expect(routeForDeepLink('mori://support'), '/support');
      expect(routeForDeepLink('mori://support/t1'), '/support/tickets/t1');
      expect(routeForDeepLink('mori://membership'), '/cards');
      expect(routeForDeepLink('mori://menu'), '/menu');
      expect(routeForDeepLink('mori://promotions'), '/promotions');
      expect(routeForDeepLink('mori://promotions/abc-123'), '/promotions/abc-123');
    });

    test('ignores anything else', () {
      expect(routeForDeepLink(null), isNull);
      expect(routeForDeepLink(''), isNull);
      expect(routeForDeepLink('https://example.com/orders/1'), isNull);
      expect(routeForDeepLink('mori://unknown'), isNull);
    });
  });

  group('pickupSlots', () {
    test('starts at the next quarter hour after the preparation time', () {
      final slots = pickupSlots(prepMinutes: 10, now: DateTime(2026, 10, 9, 10, 3));
      expect(slots.first, DateTime(2026, 10, 9, 10, 15));
      expect(slots.length, 12);
      expect(slots[1].difference(slots[0]), const Duration(minutes: 15));
      expect(slots.last, DateTime(2026, 10, 9, 13, 0));
    });

    test('rounds up and never offers a time that is too soon', () {
      final now = DateTime(2026, 10, 9, 10, 7);
      final slots = pickupSlots(prepMinutes: 10, now: now);
      expect(slots.first, DateTime(2026, 10, 9, 10, 30));
      expect(slots.every((s) => !s.isBefore(now.add(const Duration(minutes: 10)))), isTrue);
    });

    test('rolls over the hour', () {
      final slots = pickupSlots(prepMinutes: 15, now: DateTime(2026, 10, 9, 10, 46));
      expect(slots.first, DateTime(2026, 10, 9, 11, 15));
    });
  });

  group('routeFromPushData', () {
    test('opens the screen named by the deep link in the push payload', () {
      expect(routeFromPushData({'deepLink': 'mori://orders/abc'}), '/orders/abc');
      expect(routeFromPushData({'deepLink': 'mori://rewards'}), '/rewards');
    });

    test('ignores payloads without a usable deep link', () {
      expect(routeFromPushData({}), isNull);
      expect(routeFromPushData({'deepLink': 42}), isNull);
      expect(routeFromPushData({'deepLink': 'https://example.com'}), isNull);
    });
  });
}
