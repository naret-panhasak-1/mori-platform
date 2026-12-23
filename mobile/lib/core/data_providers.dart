import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';

import '../models/models.dart';
import 'providers.dart';

/// Best-effort current location; null when the user declines or location is off. Never throws.
final locationProvider = FutureProvider<GeoPoint?>((ref) async {
  try {
    if (!await Geolocator.isLocationServiceEnabled()) return null;
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied || permission == LocationPermission.deniedForever) return null;
    final position = await Geolocator.getCurrentPosition();
    return GeoPoint(position.latitude, position.longitude);
  } catch (_) {
    return null;
  }
});

final homeProvider = FutureProvider.autoDispose<HomeData>((ref) {
  final outlet = ref.watch(selectedOutletProvider);
  return ref.watch(apiServiceProvider).home(outletId: outlet?.id);
});

final menuProvider = FutureProvider.autoDispose<List<CategoryMenu>>((ref) {
  final outlet = ref.watch(selectedOutletProvider);
  return ref.watch(apiServiceProvider).menu(outletId: outlet?.id);
});

final productProvider = FutureProvider.autoDispose.family<ProductDetail, String>(
  (ref, id) => ref.watch(apiServiceProvider).product(id),
);

final outletsProvider = FutureProvider.autoDispose<List<Outlet>>((ref) async {
  final location = await ref.watch(locationProvider.future);
  return ref.watch(apiServiceProvider).outlets(lat: location?.lat, lng: location?.lng);
});

final promotionsProvider = FutureProvider.autoDispose<List<Promotion>>((ref) {
  final outlet = ref.watch(selectedOutletProvider);
  return ref.watch(apiServiceProvider).promotions(outletId: outlet?.id);
});

final promotionProvider = FutureProvider.autoDispose.family<Promotion, String>(
  (ref, id) => ref.watch(apiServiceProvider).promotion(id),
);

final ordersProvider = FutureProvider.autoDispose<List<OrderSummary>>(
  (ref) => ref.watch(apiServiceProvider).orders(),
);

final orderProvider = FutureProvider.autoDispose.family<Order, String>(
  (ref, id) => ref.watch(apiServiceProvider).order(id),
);

final loyaltySummaryProvider = FutureProvider.autoDispose<LoyaltySummary>(
  (ref) => ref.watch(apiServiceProvider).loyaltySummary(),
);

/// [type] is POINTS or BUBBLES.
final ledgerProvider = FutureProvider.autoDispose.family<List<LedgerEntry>, String>(
  (ref, type) => ref.watch(apiServiceProvider).ledger(type),
);

final rewardCatalogProvider = FutureProvider.autoDispose<List<Reward>>(
  (ref) => ref.watch(apiServiceProvider).rewardCatalog(),
);

final myRewardsProvider = FutureProvider.autoDispose<List<UserReward>>(
  (ref) => ref.watch(apiServiceProvider).myRewards(),
);

final cardsProvider = FutureProvider.autoDispose<List<MemberCard>>(
  (ref) => ref.watch(apiServiceProvider).cards(),
);

final cardTransactionsProvider = FutureProvider.autoDispose.family<List<CardTransaction>, String>(
  (ref, id) => ref.watch(apiServiceProvider).cardTransactions(id),
);

final pickupCodeProvider = FutureProvider.autoDispose.family<PickupCode, String>(
  (ref, orderId) => ref.watch(apiServiceProvider).pickupCode(orderId),
);

final orderPaymentsProvider = FutureProvider.autoDispose.family<List<Payment>, String>(
  (ref, orderId) => ref.watch(apiServiceProvider).orderPayments(orderId),
);

final notificationsProvider = FutureProvider.autoDispose<List<AppNotification>>(
  (ref) => ref.watch(apiServiceProvider).notifications(),
);

final profileProvider = FutureProvider.autoDispose<AuthUser>(
  (ref) => ref.watch(apiServiceProvider).profile(),
);

final sessionsProvider = FutureProvider.autoDispose<List<DeviceSession>>(
  (ref) => ref.watch(apiServiceProvider).sessions(),
);

/// Favourite drinks that are on sale at the selected outlet.
final favoritesProvider = FutureProvider.autoDispose<List<ProductSummary>>((ref) {
  final outlet = ref.watch(selectedOutletProvider);
  return ref.watch(apiServiceProvider).favorites(outletId: outlet?.id);
});

/// Ids of every favourite, for the heart on product screens.
final favoriteIdsProvider = FutureProvider.autoDispose<Set<String>>(
  (ref) => ref.watch(apiServiceProvider).favoriteIds(),
);

final savedDrinksProvider = FutureProvider.autoDispose<List<SavedDrink>>(
  (ref) => ref.watch(apiServiceProvider).savedDrinks(),
);

final availableCouponsProvider = FutureProvider.autoDispose<List<CouponInfo>>(
  (ref) => ref.watch(apiServiceProvider).availableCoupons(),
);

final myCouponsProvider = FutureProvider.autoDispose<List<UserCoupon>>(
  (ref) => ref.watch(apiServiceProvider).myCoupons(),
);

final tierProvider = FutureProvider.autoDispose<TierStanding>(
  (ref) => ref.watch(apiServiceProvider).tierStanding(),
);

final faqProvider = FutureProvider.autoDispose<List<FaqItem>>(
  (ref) => ref.watch(apiServiceProvider).faq(),
);

final supportContactProvider = FutureProvider.autoDispose<SupportContact>(
  (ref) => ref.watch(apiServiceProvider).supportContact(),
);

final supportTicketsProvider = FutureProvider.autoDispose<List<SupportTicketSummary>>(
  (ref) => ref.watch(apiServiceProvider).supportTickets(),
);

final supportTicketProvider = FutureProvider.autoDispose.family<SupportTicket, String>(
  (ref, id) => ref.watch(apiServiceProvider).supportTicket(id),
);

