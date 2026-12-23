import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import '../cart/cart_controller.dart';
import '../scan/self_order_flow.dart';
import 'checkout_controller.dart';

class CheckoutScreen extends ConsumerStatefulWidget {
  const CheckoutScreen({super.key});

  @override
  ConsumerState<CheckoutScreen> createState() => _CheckoutScreenState();
}

class _CheckoutScreenState extends ConsumerState<CheckoutScreen> {
  final _note = TextEditingController();
  List<DateTime> _slots = const [];
  String? _slotsOutletId;
  bool _busy = false;

  @override
  void dispose() {
    _note.dispose();
    super.dispose();
  }

  void _refreshSlots(Outlet outlet) {
    if (_slotsOutletId == outlet.id && _slots.isNotEmpty) return;
    _slotsOutletId = outlet.id;
    _slots = pickupSlots(prepMinutes: outlet.prepMinutes);
  }

  DateTime _effectivePickup(CheckoutState state) {
    final chosen = state.pickupTime;
    if (chosen != null && _slots.contains(chosen)) return chosen;
    return _slots.first;
  }

  Future<void> _placeOrder(Outlet outlet) async {
    final checkout = ref.read(checkoutProvider);
    final controller = ref.read(checkoutProvider.notifier);
    final cart = ref.read(cartProvider);
    if (checkout.isSelfOrder && checkout.tableToken == null) {
      showSnack(context, context.t('scanTableFirst'), error: true);
      return;
    }
    setState(() => _busy = true);
    try {
      final order = await ref.read(apiServiceProvider).createOrder(
            idempotencyKey: controller.ensureIdempotencyKey(),
            outletId: outlet.id,
            type: checkout.type,
            items: cart.items.map((i) => i.toRequestJson()).toList(),
            promotionId: checkout.promotionId,
            userRewardId: checkout.userRewardId,
            userCouponId: checkout.userCouponId,
            pointsToRedeem: checkout.pointsToRedeem,
            pickupTime: checkout.isSelfOrder ? null : _effectivePickup(checkout),
            tableToken: checkout.isSelfOrder ? checkout.tableToken : null,
            note: _note.text,
          );
      ref.read(cartProvider.notifier).clear();
      controller.reset();
      ref.invalidate(ordersProvider);
      ref.invalidate(homeProvider);
      ref.invalidate(myCouponsProvider);
      if (mounted) context.pushReplacement('/payment/${order.id}');
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final cart = ref.watch(cartProvider);
    final checkout = ref.watch(checkoutProvider);
    final controller = ref.read(checkoutProvider.notifier);
    final outlet = ref.watch(selectedOutletProvider);
    final quote = ref.watch(quoteProvider);
    final promotions = ref.watch(promotionsProvider).valueOrNull ?? const <Promotion>[];
    final vouchers = (ref.watch(myRewardsProvider).valueOrNull ?? const <UserReward>[]).where((r) => r.usable).toList();
    final coupons = (ref.watch(myCouponsProvider).valueOrNull ?? const <UserCoupon>[]).where((c) => c.usable).toList();
    final loyalty = ref.watch(loyaltySummaryProvider).valueOrNull;

    if (cart.isEmpty) {
      return Scaffold(
        appBar: AppBar(title: Text(context.t('checkout'))),
        body: EmptyState(icon: Icons.shopping_bag_outlined, message: context.t('cartEmpty')),
      );
    }
    if (outlet == null) {
      return Scaffold(
        appBar: AppBar(title: Text(context.t('checkout'))),
        body: EmptyState(
          icon: Icons.storefront_outlined,
          message: context.t('chooseOutletToContinue'),
          action: FilledButton(onPressed: () => context.push<Outlet>('/outlets?select=1'), child: Text(context.t('chooseOutlet'))),
        ),
      );
    }
    _refreshSlots(outlet);

    final rate = loyalty?.redeemPointsPerUnit ?? 100;
    final maxSteps = loyalty == null ? 0 : loyalty.points ~/ rate;
    final redeemSteps = (checkout.pointsToRedeem / rate).round().clamp(0, maxSteps);

    return Scaffold(
      appBar: AppBar(title: Text(context.t('checkout'))),
      body: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.storefront_outlined),
                  title: Text(outlet.name),
                  subtitle: Text(outlet.address),
                  trailing: TextButton(onPressed: () => context.push<Outlet>('/outlets?select=1'), child: Text(context.t('change'))),
                ),
                const SizedBox(height: 8),
                SegmentedButton<String>(
                  segments: [
                    ButtonSegment(value: orderTypePickup, label: Text(context.t('pickup')), icon: const Icon(Icons.local_cafe_outlined), enabled: outlet.pickupEnabled),
                    ButtonSegment(value: orderTypeSelf, label: Text(context.t('selfOrder')), icon: const Icon(Icons.table_restaurant_outlined), enabled: outlet.selfOrderEnabled),
                  ],
                  selected: {checkout.type},
                  onSelectionChanged: (s) => controller.setType(s.first),
                ),
                const SizedBox(height: 16),
                if (checkout.isSelfOrder)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: const Icon(Icons.qr_code_2),
                    title: Text(checkout.tableLabel == null ? context.t('noTableSelected') : '${context.t('table')} ${checkout.tableLabel}'),
                    trailing: FilledButton.tonal(
                      onPressed: () async {
                        final raw = await context.push<String>('/scan');
                        if (raw != null && mounted) await applyTableCode(context, ref, raw, goToMenu: false);
                      },
                      child: Text(context.t('scanTableQr')),
                    ),
                  )
                else
                  DropdownButtonFormField<DateTime>(
                    value: _effectivePickup(checkout),
                    decoration: InputDecoration(labelText: context.t('pickupTime'), border: const OutlineInputBorder()),
                    items: [
                      for (final slot in _slots) DropdownMenuItem(value: slot, child: Text(formatTime(slot))),
                    ],
                    onChanged: (slot) => controller.setPickupTime(slot),
                  ),
                const SizedBox(height: 16),
                DropdownButtonFormField<String?>(
                  value: promotions.any((p) => p.id == checkout.promotionId) ? checkout.promotionId : null,
                  decoration: InputDecoration(labelText: context.t('promotion'), border: const OutlineInputBorder()),
                  isExpanded: true,
                  items: [
                    DropdownMenuItem<String?>(value: null, child: Text(context.t('noPromotion'))),
                    for (final promo in promotions) DropdownMenuItem<String?>(value: promo.id, child: Text(promo.title, overflow: TextOverflow.ellipsis)),
                  ],
                  onChanged: controller.setPromotion,
                ),
                if (vouchers.isNotEmpty) ...[
                  const SizedBox(height: 16),
                  DropdownButtonFormField<String?>(
                    value: vouchers.any((v) => v.id == checkout.userRewardId) ? checkout.userRewardId : null,
                    decoration: InputDecoration(labelText: context.t('rewardVoucher'), border: const OutlineInputBorder()),
                    isExpanded: true,
                    items: [
                      DropdownMenuItem<String?>(value: null, child: Text(context.t('noReward'))),
                      for (final v in vouchers) DropdownMenuItem<String?>(value: v.id, child: Text(v.name, overflow: TextOverflow.ellipsis)),
                    ],
                    onChanged: controller.setReward,
                  ),
                ],
                if (coupons.isNotEmpty) ...[
                  const SizedBox(height: 16),
                  DropdownButtonFormField<String?>(
                    value: coupons.any((c) => c.id == checkout.userCouponId) ? checkout.userCouponId : null,
                    decoration: InputDecoration(labelText: context.t('coupon'), border: const OutlineInputBorder()),
                    isExpanded: true,
                    items: [
                      DropdownMenuItem<String?>(value: null, child: Text(context.t('noCoupon'))),
                      for (final c in coupons) DropdownMenuItem<String?>(value: c.id, child: Text('${c.title} · ${couponDiscountLabel(c.type, c.value)}', overflow: TextOverflow.ellipsis)),
                    ],
                    onChanged: controller.setCoupon,
                  ),
                ],
                if (maxSteps > 0) ...[
                  const SizedBox(height: 16),
                  Text('${context.t('usePoints')}: ${redeemSteps * rate} (−${money(redeemSteps.toDouble())})'),
                  Slider(
                    value: redeemSteps.toDouble(),
                    min: 0,
                    max: maxSteps.toDouble(),
                    divisions: maxSteps,
                    label: '${redeemSteps * rate}',
                    onChanged: (v) => controller.setPoints(v.round() * rate),
                  ),
                ],
                const SizedBox(height: 8),
                TextField(
                  controller: _note,
                  maxLength: 500,
                  onChanged: controller.setNote,
                  decoration: InputDecoration(labelText: context.t('noteForOutlet'), border: const OutlineInputBorder()),
                ),
                const SizedBox(height: 8),
                _QuoteSummary(quote: quote, onRetry: () => ref.invalidate(quoteProvider)),
              ],
            ),
          ),
          SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
              child: BusyButton(
                busy: _busy,
                label: quote.valueOrNull == null ? context.t('placeOrder') : '${context.t('placeOrder')} · ${money(quote.valueOrNull!.total, quote.valueOrNull!.currency)}',
                onPressed: quote.valueOrNull == null || quote.isLoading ? null : () => _placeOrder(outlet),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _QuoteSummary extends StatelessWidget {
  const _QuoteSummary({required this.quote, required this.onRetry});

  final AsyncValue<Quote?> quote;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return quote.when(
      loading: () => const Padding(padding: EdgeInsets.all(24), child: Center(child: CircularProgressIndicator())),
      error: (error, _) => Card(
        color: Theme.of(context).colorScheme.errorContainer,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(errorText(error), style: TextStyle(color: Theme.of(context).colorScheme.onErrorContainer)),
              const SizedBox(height: 8),
              OutlinedButton(onPressed: onRetry, child: Text(context.t('retry'))),
            ],
          ),
        ),
      ),
      data: (q) {
        if (q == null) return const SizedBox.shrink();
        Widget line(String label, String value, {bool bold = false}) => Padding(
              padding: const EdgeInsets.symmetric(vertical: 3),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Expanded(child: Text(label, style: TextStyle(fontWeight: bold ? FontWeight.w700 : null))),
                  Text(value, style: TextStyle(fontWeight: bold ? FontWeight.w700 : null, fontSize: bold ? 18 : null)),
                ],
              ),
            );
        return Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              children: [
                for (final item in q.items) line('${item.quantity} × ${item.productName}', money(item.lineTotal, q.currency)),
                const Divider(),
                line(context.t('subtotal'), money(q.subtotal, q.currency)),
                if (q.discountTotal > 0) line(_discountLabel(context, q), '−${money(q.discountTotal, q.currency)}'),
                if (q.pointsDiscount > 0) line('${context.t('points')} (${q.pointsRedeemed})', '−${money(q.pointsDiscount, q.currency)}'),
                if (q.bonusPoints > 0) line(context.t('bonusPoints'), '+${q.bonusPoints}'),
                const Divider(),
                line(context.t('total'), money(q.total, q.currency), bold: true),
              ],
            ),
          ),
        );
      },
    );
  }
}

/// Names what the discount came from: every applied discount, or a generic label when the server named none.
String _discountLabel(BuildContext context, Quote q) {
  final names = <String>[
    if (q.promotionTitle != null) q.promotionTitle!,
    if (q.rewardTitle != null) q.rewardTitle!,
    if (q.couponTitle != null) q.couponTitle!,
  ];
  return names.isEmpty ? context.t('discount') : names.join(' + ');
}

