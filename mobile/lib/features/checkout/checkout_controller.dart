import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:uuid/uuid.dart';

import '../../core/providers.dart';
import '../../models/models.dart';
import '../cart/cart_controller.dart';

const orderTypePickup = 'PICKUP';
const orderTypeSelf = 'SELF_ORDER';

class CheckoutState {
  const CheckoutState({
    this.type = orderTypePickup,
    this.pickupTime,
    this.tableToken,
    this.tableLabel,
    this.promotionId,
    this.userRewardId,
    this.userCouponId,
    this.pointsToRedeem = 0,
    this.note = '',
    this.idempotencyKey,
  });

  final String type;
  final DateTime? pickupTime;
  final String? tableToken;
  final String? tableLabel;
  final String? promotionId;
  final String? userRewardId;
  final String? userCouponId;
  final int pointsToRedeem;
  final String note;

  /// Created on the first submit and reused for retries of the same order.
  final String? idempotencyKey;

  bool get isSelfOrder => type == orderTypeSelf;

  CheckoutState copyWith({
    String? type,
    DateTime? pickupTime,
    String? tableToken,
    String? tableLabel,
    String? promotionId,
    String? userRewardId,
    String? userCouponId,
    int? pointsToRedeem,
    String? note,
    String? idempotencyKey,
    bool clearPromotion = false,
    bool clearReward = false,
    bool clearCoupon = false,
    bool clearTable = false,
    bool clearKey = false,
  }) =>
      CheckoutState(
        type: type ?? this.type,
        pickupTime: pickupTime ?? this.pickupTime,
        tableToken: clearTable ? null : (tableToken ?? this.tableToken),
        tableLabel: clearTable ? null : (tableLabel ?? this.tableLabel),
        promotionId: clearPromotion ? null : (promotionId ?? this.promotionId),
        userRewardId: clearReward ? null : (userRewardId ?? this.userRewardId),
        userCouponId: clearCoupon ? null : (userCouponId ?? this.userCouponId),
        pointsToRedeem: pointsToRedeem ?? this.pointsToRedeem,
        note: note ?? this.note,
        idempotencyKey: clearKey ? null : (idempotencyKey ?? this.idempotencyKey),
      );
}

class CheckoutController extends Notifier<CheckoutState> {
  @override
  CheckoutState build() => const CheckoutState();

  void setType(String type) {
    // Changing the order type invalidates any earlier submit attempt.
    state = state.copyWith(type: type, clearKey: true);
  }

  void setPickupTime(DateTime? time) {
    state = CheckoutState(
      type: state.type,
      pickupTime: time,
      tableToken: state.tableToken,
      tableLabel: state.tableLabel,
      promotionId: state.promotionId,
      userRewardId: state.userRewardId,
      userCouponId: state.userCouponId,
      pointsToRedeem: state.pointsToRedeem,
      note: state.note,
      idempotencyKey: null,
    );
  }

  void setTable(String token, String label) => state = state.copyWith(tableToken: token, tableLabel: label, clearKey: true);

  void setPromotion(String? id) => state = id == null
      ? state.copyWith(clearPromotion: true, clearKey: true)
      : state.copyWith(promotionId: id, clearKey: true);

  void setReward(String? id) => state = id == null
      ? state.copyWith(clearReward: true, clearKey: true)
      : state.copyWith(userRewardId: id, clearKey: true);

  void setCoupon(String? id) => state = id == null
      ? state.copyWith(clearCoupon: true, clearKey: true)
      : state.copyWith(userCouponId: id, clearKey: true);

  void setPoints(int points) => state = state.copyWith(pointsToRedeem: points, clearKey: true);

  void setNote(String note) => state = state.copyWith(note: note);

  /// Returns the key for this checkout, creating it on first use.
  String ensureIdempotencyKey() {
    final existing = state.idempotencyKey;
    if (existing != null) return existing;
    final created = const Uuid().v4();
    state = state.copyWith(idempotencyKey: created);
    return created;
  }

  void reset() => state = const CheckoutState();
}

final checkoutProvider = NotifierProvider<CheckoutController, CheckoutState>(CheckoutController.new);

/// Server-priced quote for the current cart and choices; null until an outlet is chosen and the cart has items.
final quoteProvider = FutureProvider.autoDispose<Quote?>((ref) async {
  final cart = ref.watch(cartProvider);
  final checkout = ref.watch(checkoutProvider);
  final outlet = ref.watch(selectedOutletProvider);
  if (cart.isEmpty || outlet == null) return null;
  return ref.watch(apiServiceProvider).quote(
        outletId: outlet.id,
        type: checkout.type,
        items: cart.items.map((i) => i.toRequestJson()).toList(),
        promotionId: checkout.promotionId,
        userRewardId: checkout.userRewardId,
        userCouponId: checkout.userCouponId,
        pointsToRedeem: checkout.pointsToRedeem,
      );
});
