import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/models/models.dart';

void main() {
  test('parses an order with options, discounts and timeline', () {
    final order = Order.fromJson({
      'id': 'o1',
      'orderNumber': 'M1001',
      'outletId': 'out1',
      'outletName': 'MORI BKK1',
      'type': 'PICKUP',
      'status': 'PENDING_PAYMENT',
      'pickupTime': '2026-10-09T10:30:00Z',
      'items': [
        {
          'productId': 'p1',
          'productName': 'Brown Sugar Milk Tea',
          'quantity': 2,
          'unitPrice': 4.25,
          'lineTotal': 8.5,
          'options': [
            {'id': 'op1', 'group': 'Size', 'name': 'Large'},
          ],
          'note': null,
        },
      ],
      'subtotal': 8.5,
      'discountTotal': 0.85,
      'pointsDiscount': 1,
      'total': 6.65,
      'currency': 'USD',
      'createdAt': '2026-10-09T10:00:00.123456Z',
      'timeline': [
        {'status': 'PENDING_PAYMENT', 'at': '2026-10-09T10:00:00Z'},
      ],
    });
    expect(order.orderNumber, 'M1001');
    expect(order.awaitingPayment, isTrue);
    expect(order.isFinished, isFalse);
    expect(order.items.single.options.single.id, 'op1');
    expect(order.items.single.note, isNull);
    expect(order.total, 6.65);
    expect(order.timeline.single.status, 'PENDING_PAYMENT');
    expect(order.pickupTime, isNotNull);
  });

  test('numbers may arrive as ints or doubles', () {
    final quote = Quote.fromJson({
      'items': <dynamic>[],
      'subtotal': 7,
      'discountTotal': 0,
      'pointsDiscount': 0,
      'total': 7.0,
      'currency': 'USD',
      'bonusPoints': 0,
      'pointsRedeemed': 0,
    });
    expect(quote.subtotal, 7.0);
    expect(quote.total, 7.0);
  });

  test('parses the home aggregate with an optional card and recent order', () {
    final home = HomeData.fromJson({
      'greetingName': 'Dara',
      'loyalty': {'points': 450, 'bubbles': 30, 'redeemPointsPerUnit': 100},
      'defaultCard': {'id': 'c1', 'last4': '0001', 'status': 'ACTIVE', 'balance': 25, 'defaultCard': true},
      'unreadNotifications': 2,
      'banners': [
        {'id': 'b1', 'title': 'Welcome', 'imageUrl': 'https://x/y.png'},
      ],
      'featuredProducts': [
        {'id': 'p1', 'name': 'Matcha Latte', 'basePrice': 4, 'featured': true},
      ],
      'promotions': <dynamic>[],
    });
    expect(home.greetingName, 'Dara');
    expect(home.loyalty.points, 450);
    expect(home.defaultCard!.active, isTrue);
    expect(home.recentOrder, isNull);
    expect(home.banners.single.title, 'Welcome');
    expect(home.featuredProducts.single.basePrice, 4.0);
  });

  test('option groups know whether they are single choice', () {
    final group = OptionGroup.fromJson({
      'id': 'g1',
      'name': 'Size',
      'type': 'SIZE',
      'minSelect': 1,
      'maxSelect': 1,
      'options': [
        {'id': 'o1', 'name': 'Regular', 'priceDelta': 0},
        {'id': 'o2', 'name': 'Large', 'priceDelta': 0.75},
      ],
    });
    expect(group.isSingleChoice, isTrue);
    expect(group.options.last.priceDelta, 0.75);
  });

  test('remote config reads feature flags', () {
    final config = RemoteConfig.fromJson({
      'supported': true,
      'maintenance': false,
      'forceUpdate': false,
      'updateAvailable': true,
      'features': {'pickup': true, 'selfOrder': false},
    });
    expect(config.feature('pickup'), isTrue);
    expect(config.feature('selfOrder'), isFalse);
    expect(config.feature('unknown'), isFalse);
  });

  group('Payment', () {
    Payment payment(String status) => Payment.fromJson({
          'id': 'p1',
          'orderId': 'o1',
          'method': 'QR',
          'status': status,
          'amount': 4.5,
          'currency': 'USD',
          'providerRef': 'MOCK-123',
          'createdAt': '2026-10-12T03:00:00Z',
        });

    test('reads the receipt fields', () {
      final p = payment('SUCCESS');
      expect(p.providerRef, 'MOCK-123');
      expect(p.currency, 'USD');
      expect(p.createdAt, isNotNull);
      expect(p.amount, 4.5);
    });

    test('knows when a payment failed and when it went through', () {
      expect(payment('FAILED').failed, isTrue);
      expect(payment('CANCELLED').failed, isTrue);
      expect(payment('PENDING').failed, isFalse);
      expect(payment('SUCCESS').succeeded, isTrue);
      expect(payment('REFUNDED').succeeded, isTrue);
      expect(payment('FAILED').succeeded, isFalse);
    });

    test('a payment without a reference or date still parses', () {
      final p = Payment.fromJson({'id': 'p2', 'orderId': 'o1', 'method': 'MEMBERSHIP_CARD', 'status': 'SUCCESS', 'amount': 2});
      expect(p.providerRef, isNull);
      expect(p.createdAt, isNull);
      expect(p.currency, 'USD');
    });
  });

  test('PickupCode reads the server response', () {
    final code = PickupCode.fromJson({'code': 'MORI1.abc.def', 'orderNumber': 'MORI-0042', 'status': 'READY'});
    expect(code.code, 'MORI1.abc.def');
    expect(code.orderNumber, 'MORI-0042');
  });

  group('V1.1 models', () {
    test('parses a tier standing and its progress', () {
      final standing = TierStanding.fromJson({
        'current': {'id': 'a', 'name': 'Silver', 'minSpend': 50, 'bonusPointsPercent': 5, 'benefits': 'Extra points'},
        'next': {'id': 'b', 'name': 'Gold', 'minSpend': 150, 'bonusPointsPercent': 10},
        'spend': 100.0,
        'remainingToNext': 50.0,
        'tiers': [
          {'id': 'a', 'name': 'Silver', 'minSpend': 50, 'bonusPointsPercent': 5},
        ],
      });
      expect(standing.current!.name, 'Silver');
      expect(standing.next!.name, 'Gold');
      expect(standing.remainingToNext, 50.0);
      expect(standing.progressToNext, closeTo(0.5, 1e-9));
    });

    test('the top tier has no next tier and full progress', () {
      final standing = TierStanding.fromJson({
        'current': {'id': 'b', 'name': 'Gold', 'minSpend': 150, 'bonusPointsPercent': 10},
        'spend': 200,
        'tiers': <dynamic>[],
      });
      expect(standing.next, isNull);
      expect(standing.remainingToNext, isNull);
      expect(standing.progressToNext, 1);
    });

    test('parses wallet coupons and tells usable ones apart', () {
      final coupon = UserCoupon.fromJson({
        'id': '1',
        'couponId': '2',
        'code': 'WELCOME',
        'title': 'Welcome',
        'type': 'PERCENT_DISCOUNT',
        'value': 15.0,
        'minOrder': 0,
        'endsAt': '2026-12-01T00:00:00Z',
        'memberOnly': false,
        'status': 'AVAILABLE',
        'products': ['Milk Tea'],
        'outlets': <dynamic>[],
      });
      expect(coupon.usable, isTrue);
      expect(coupon.isPercent, isTrue);
      expect(coupon.products, ['Milk Tea']);
      expect(UserCoupon.fromJson({'id': '1', 'status': 'USED'}).usable, isFalse);
      expect(UserCoupon.fromJson({'id': '1', 'status': 'EXPIRED'}).usable, isFalse);
    });

    test('parses a coupon on offer', () {
      final info = CouponInfo.fromJson({'id': 'x', 'code': 'A', 'title': 'T', 'type': 'FIXED_DISCOUNT', 'value': 1, 'minOrder': 3, 'memberOnly': true});
      expect(info.isPercent, isFalse);
      expect(info.memberOnly, isTrue);
      expect(info.minOrder, 3);
      expect(info.products, isEmpty);
    });

    test('parses a saved drink', () {
      final drink = SavedDrink.fromJson({
        'id': 's',
        'productId': 'p',
        'productName': 'Tea',
        'name': 'My usual',
        'optionIds': ['o1', 'o2'],
        'optionLabels': ['Large', 'Pearl'],
        'quantity': 2,
        'unitPrice': 4.5,
        'available': true,
      });
      expect(drink.optionIds, ['o1', 'o2']);
      expect(drink.quantity, 2);
      expect(drink.unitPrice, 4.5);
      expect(drink.available, isTrue);
      expect(SavedDrink.fromJson({'id': 's', 'quantity': 0}).quantity, 1);
    });

    test('parses a support conversation', () {
      final ticket = SupportTicket.fromJson({
        'id': 't',
        'ticketNumber': 'T1001',
        'category': 'ORDER',
        'subject': 'Missing item',
        'status': 'CLOSED',
        'orderNumber': 'M1001',
        'createdAt': '2026-11-01T00:00:00Z',
        'updatedAt': '2026-11-02T00:00:00Z',
        'messages': [
          {'id': 'm1', 'authorType': 'CUSTOMER', 'body': 'Hello', 'createdAt': '2026-11-01T00:00:00Z'},
          {'id': 'm2', 'authorType': 'STAFF', 'body': 'Hi there'},
        ],
      });
      expect(ticket.summary.closed, isTrue);
      expect(ticket.summary.orderNumber, 'M1001');
      expect(ticket.messages.length, 2);
      expect(ticket.messages.first.fromStaff, isFalse);
      expect(ticket.messages.last.fromStaff, isTrue);
    });

    test('support contact is empty only when every field is', () {
      expect(SupportContact.fromJson({}).isEmpty, isTrue);
      expect(SupportContact.fromJson({'phone': '012'}).isEmpty, isFalse);
    });

    test('a quote carries the coupon that was applied', () {
      final quote = Quote.fromJson({
        'items': <dynamic>[],
        'subtotal': 10,
        'discountTotal': 2,
        'pointsDiscount': 0,
        'total': 8,
        'currency': 'USD',
        'bonusPoints': 0,
        'pointsRedeemed': 0,
        'couponTitle': 'Welcome',
      });
      expect(quote.couponTitle, 'Welcome');
      expect(quote.rewardTitle, isNull);
    });
  });
}
