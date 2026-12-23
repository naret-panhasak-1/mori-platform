import 'api_client.dart';
import 'config.dart';
import '../models/models.dart';

/// Typed access to the MORI REST API. Every method throws [ApiException] on failure.
class ApiService {
  ApiService(this._client);

  final ApiClient _client;

  Map<String, dynamic> _map(dynamic data) => data as Map<String, dynamic>;
  List<Map<String, dynamic>> _maps(dynamic data) =>
      (data as List<dynamic>).map((e) => e as Map<String, dynamic>).toList();

  // ---------------------------------------------------------------- auth
  Future<void> requestOtp(String phone) async {
    await _client.send('POST', '/auth/otp/request', data: {'phone': phone});
  }

  Future<TokenPair> verifyOtp({
    required String phone,
    required String code,
    required String deviceId,
    required String deviceName,
    String? fullName,
    required bool acceptTerms,
  }) async {
    final data = await _client.send('POST', '/auth/otp/verify', data: {
      'phone': phone,
      'code': code,
      'deviceId': deviceId,
      'deviceName': deviceName,
      if (fullName != null && fullName.trim().isNotEmpty) 'fullName': fullName.trim(),
      'acceptTerms': acceptTerms,
    });
    return TokenPair.fromJson(_map(data));
  }

  Future<void> logout(String refreshToken) async {
    await _client.send('POST', '/auth/logout', data: {'refreshToken': refreshToken});
  }

  Future<RemoteConfig> appConfig() async {
    final data = await _client.send('GET', '/app/config', query: {'version': AppEnv.appVersion});
    return RemoteConfig.fromJson(_map(data));
  }

  // ------------------------------------------------------------- profile
  Future<AuthUser> profile() async => AuthUser.fromJson(_map(await _client.send('GET', '/me')));

  Future<AuthUser> updateProfile(Map<String, dynamic> changes) async =>
      AuthUser.fromJson(_map(await _client.send('PUT', '/me', data: changes)));

  Future<void> deleteAccount() async {
    await _client.send('DELETE', '/me');
  }

  Future<List<DeviceSession>> sessions() async =>
      _maps(await _client.send('GET', '/me/sessions')).map(DeviceSession.fromJson).toList();

  Future<void> revokeSession(String id) async {
    await _client.send('DELETE', '/me/sessions/$id');
  }

  // ---------------------------------------------------------------- home
  Future<HomeData> home({String? outletId}) async => HomeData.fromJson(
      _map(await _client.send('GET', '/home', query: {if (outletId != null) 'outletId': outletId})));

  // ---------------------------------------------------------------- menu
  Future<List<CategoryMenu>> menu({String? outletId}) async => _maps(
          await _client.send('GET', '/menu', query: {if (outletId != null) 'outletId': outletId}))
      .map(CategoryMenu.fromJson)
      .toList();

  Future<ProductDetail> product(String id) async =>
      ProductDetail.fromJson(_map(await _client.send('GET', '/menu/products/$id')));

  // ------------------------------------------------------------- outlets
  Future<List<Outlet>> outlets({double? lat, double? lng}) async => _maps(await _client.send('GET', '/outlets',
          query: {if (lat != null && lng != null) 'lat': lat, if (lat != null && lng != null) 'lng': lng}))
      .map(Outlet.fromJson)
      .toList();

  Future<Outlet> outlet(String id) async => Outlet.fromJson(_map(await _client.send('GET', '/outlets/$id')));

  Future<TableInfo> resolveTable(String qrToken) async =>
      TableInfo.fromJson(_map(await _client.send('GET', '/outlets/tables/$qrToken')));

  // ---------------------------------------------------------- promotions
  Future<List<Promotion>> promotions({String? outletId}) async => _maps(await _client
          .send('GET', '/promotions', query: {if (outletId != null) 'outletId': outletId}))
      .map(Promotion.fromJson)
      .toList();

  Future<Promotion> promotion(String id) async => Promotion.fromJson(_map(await _client.send('GET', '/promotions/$id')));

  // -------------------------------------------------------------- orders
  Map<String, dynamic> _orderBody({
    required String outletId,
    required String type,
    required List<Map<String, dynamic>> items,
    String? promotionId,
    String? userRewardId,
    String? userCouponId,
    int pointsToRedeem = 0,
  }) =>
      {
        'outletId': outletId,
        'type': type,
        'items': items,
        if (promotionId != null) 'promotionId': promotionId,
        if (userRewardId != null) 'userRewardId': userRewardId,
        if (userCouponId != null) 'userCouponId': userCouponId,
        'pointsToRedeem': pointsToRedeem,
      };

  Future<Quote> quote({
    required String outletId,
    required String type,
    required List<Map<String, dynamic>> items,
    String? promotionId,
    String? userRewardId,
    String? userCouponId,
    int pointsToRedeem = 0,
  }) async {
    final body = _orderBody(
      outletId: outletId,
      type: type,
      items: items,
      promotionId: promotionId,
      userRewardId: userRewardId,
      userCouponId: userCouponId,
      pointsToRedeem: pointsToRedeem,
    );
    return Quote.fromJson(_map(await _client.send('POST', '/orders/quote', data: body)));
  }

  /// [idempotencyKey] must stay the same when retrying the same checkout, so a double tap or a flaky
  /// connection can never create two orders.
  Future<Order> createOrder({
    required String idempotencyKey,
    required String outletId,
    required String type,
    required List<Map<String, dynamic>> items,
    String? promotionId,
    String? userRewardId,
    String? userCouponId,
    int pointsToRedeem = 0,
    DateTime? pickupTime,
    String? tableToken,
    String? note,
  }) async {
    final body = _orderBody(
      outletId: outletId,
      type: type,
      items: items,
      promotionId: promotionId,
      userRewardId: userRewardId,
      userCouponId: userCouponId,
      pointsToRedeem: pointsToRedeem,
    )
      ..addAll({
        if (pickupTime != null) 'pickupTime': pickupTime.toUtc().toIso8601String(),
        if (tableToken != null) 'tableToken': tableToken,
        if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
      });
    final data = await _client.send('POST', '/orders',
        data: body, headers: {'Idempotency-Key': idempotencyKey});
    return Order.fromJson(_map(data));
  }

  Future<List<OrderSummary>> orders({int page = 0, int size = 30}) async => _maps(
          await _client.send('GET', '/orders', query: {'page': page, 'size': size}))
      .map(OrderSummary.fromJson)
      .toList();

  Future<Order> order(String id) async => Order.fromJson(_map(await _client.send('GET', '/orders/$id')));

  Future<Order> cancelOrder(String id) async =>
      Order.fromJson(_map(await _client.send('POST', '/orders/$id/cancel')));

  // ------------------------------------------------------------ payments
  Future<Payment> initiatePayment({
    required String orderId,
    required String method,
    required String idempotencyKey,
    String? cardId,
  }) async {
    final data = await _client.send('POST', '/orders/$orderId/payments',
        data: {'method': method, if (cardId != null) 'cardId': cardId},
        headers: {'Idempotency-Key': idempotencyKey});
    return Payment.fromJson(_map(data));
  }

  Future<PickupCode> pickupCode(String orderId) async =>
      PickupCode.fromJson(_map(await _client.send('GET', '/orders/$orderId/pickup-code')));

  Future<Payment> payment(String paymentId) async =>
      Payment.fromJson(_map(await _client.send('GET', '/payments/$paymentId')));

  /// Every payment attempt for an order, newest first (used for the receipt).
  Future<List<Payment>> orderPayments(String orderId) async =>
      _maps(await _client.send('GET', '/orders/$orderId/payments')).map(Payment.fromJson).toList();

  /// Development only: plays the payment gateway (needs PAYMENT_MOCK_ENABLED on the backend).
  Future<Payment> simulatePayment(String paymentId, {bool success = true}) async => Payment.fromJson(_map(
      await _client.send('POST', '/dev/payments/$paymentId/simulate', query: {'status': success ? 'SUCCESS' : 'FAILED'})));

  // ------------------------------------------------------------- loyalty
  Future<LoyaltySummary> loyaltySummary() async =>
      LoyaltySummary.fromJson(_map(await _client.send('GET', '/loyalty/summary')));

  Future<List<LedgerEntry>> ledger(String type, {int page = 0}) async => _maps(
          await _client.send('GET', '/loyalty/history', query: {'type': type, 'page': page, 'size': 30}))
      .map(LedgerEntry.fromJson)
      .toList();

  Future<List<Reward>> rewardCatalog() async =>
      _maps(await _client.send('GET', '/rewards')).map(Reward.fromJson).toList();

  Future<UserReward> redeemReward(String rewardId) async =>
      UserReward.fromJson(_map(await _client.send('POST', '/rewards/$rewardId/redeem')));

  Future<List<UserReward>> myRewards() async =>
      _maps(await _client.send('GET', '/rewards/mine')).map(UserReward.fromJson).toList();

  // --------------------------------------------------------------- cards
  Future<List<MemberCard>> cards() async =>
      _maps(await _client.send('GET', '/membership/cards')).map(MemberCard.fromJson).toList();

  Future<MemberCard> linkCard(String cardNumber, String pin) async => MemberCard.fromJson(
      _map(await _client.send('POST', '/membership/cards', data: {'cardNumber': cardNumber, 'pin': pin})));

  Future<MemberCard> setDefaultCard(String id) async =>
      MemberCard.fromJson(_map(await _client.send('POST', '/membership/cards/$id/default')));

  Future<void> unlinkCard(String id) async {
    await _client.send('DELETE', '/membership/cards/$id');
  }

  Future<List<CardTransaction>> cardTransactions(String id) async =>
      _maps(await _client.send('GET', '/membership/cards/$id/transactions', query: {'size': 50}))
          .map(CardTransaction.fromJson)
          .toList();

  // ------------------------------------------------------- notifications
  Future<List<AppNotification>> notifications({int page = 0}) async => _maps(
          await _client.send('GET', '/notifications', query: {'page': page, 'size': 30}))
      .map(AppNotification.fromJson)
      .toList();

  Future<int> unreadCount() async =>
      ((_map(await _client.send('GET', '/notifications/unread-count')))['unread'] as num).toInt();

  Future<void> markNotificationRead(String id) async {
    await _client.send('POST', '/notifications/$id/read');
  }

  Future<void> markAllNotificationsRead() async {
    await _client.send('POST', '/notifications/read-all');
  }

  Future<void> registerDevice({required String deviceId, required String fcmToken, required String platform}) async {
    await _client.send('POST', '/notifications/devices',
        data: {'deviceId': deviceId, 'fcmToken': fcmToken, 'platform': platform});
  }

  // ------------------------------------------------------ favorites and saved drinks
  Future<List<ProductSummary>> favorites({String? outletId}) async => _maps(
          await _client.send('GET', '/favorites', query: {if (outletId != null) 'outletId': outletId}))
      .map(ProductSummary.fromJson)
      .toList();

  Future<Set<String>> favoriteIds() async =>
      ((await _client.send('GET', '/favorites/ids')) as List<dynamic>).map((e) => e.toString()).toSet();

  Future<void> addFavorite(String productId) async {
    await _client.send('PUT', '/favorites/$productId');
  }

  Future<void> removeFavorite(String productId) async {
    await _client.send('DELETE', '/favorites/$productId');
  }

  Future<List<SavedDrink>> savedDrinks() async =>
      _maps(await _client.send('GET', '/saved-drinks')).map(SavedDrink.fromJson).toList();

  Future<SavedDrink> saveDrink({
    required String productId,
    required String name,
    required List<String> optionIds,
    required int quantity,
    String? note,
  }) async =>
      SavedDrink.fromJson(_map(await _client.send('POST', '/saved-drinks', data: {
        'productId': productId,
        'name': name.trim(),
        'optionIds': optionIds,
        'quantity': quantity,
        if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
      })));

  Future<void> deleteSavedDrink(String id) async {
    await _client.send('DELETE', '/saved-drinks/$id');
  }

  // ---------------------------------------------------------- coupons and tiers
  Future<List<CouponInfo>> availableCoupons() async =>
      _maps(await _client.send('GET', '/coupons/available')).map(CouponInfo.fromJson).toList();

  Future<List<UserCoupon>> myCoupons() async =>
      _maps(await _client.send('GET', '/coupons/mine')).map(UserCoupon.fromJson).toList();

  Future<UserCoupon> claimCoupon(String code) async =>
      UserCoupon.fromJson(_map(await _client.send('POST', '/coupons/claim', data: {'code': code.trim()})));

  Future<TierStanding> tierStanding() async =>
      TierStanding.fromJson(_map(await _client.send('GET', '/membership/tier')));

  // ----------------------------------------------------------------- support
  Future<List<FaqItem>> faq() async => _maps(await _client.send('GET', '/support/faq')).map(FaqItem.fromJson).toList();

  Future<SupportContact> supportContact() async =>
      SupportContact.fromJson(_map(await _client.send('GET', '/support/contact')));

  Future<List<SupportTicketSummary>> supportTickets() async =>
      _maps(await _client.send('GET', '/support/tickets')).map(SupportTicketSummary.fromJson).toList();

  Future<SupportTicket> supportTicket(String id) async =>
      SupportTicket.fromJson(_map(await _client.send('GET', '/support/tickets/$id')));

  Future<SupportTicket> createSupportTicket({
    required String category,
    required String subject,
    required String message,
    String? orderId,
  }) async =>
      SupportTicket.fromJson(_map(await _client.send('POST', '/support/tickets', data: {
        'category': category,
        'subject': subject.trim(),
        'message': message.trim(),
        if (orderId != null) 'orderId': orderId,
      })));

  Future<SupportTicket> replyToTicket(String id, String body) async => SupportTicket.fromJson(
      _map(await _client.send('POST', '/support/tickets/$id/messages', data: {'body': body.trim()})));

  Future<SupportTicket> closeTicket(String id) async =>
      SupportTicket.fromJson(_map(await _client.send('POST', '/support/tickets/$id/close')));
}
