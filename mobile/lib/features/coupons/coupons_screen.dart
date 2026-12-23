import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// The coupon wallet: coupons the customer holds, a field to claim one by code, and coupons on offer.
class CouponsScreen extends ConsumerStatefulWidget {
  const CouponsScreen({super.key});

  @override
  ConsumerState<CouponsScreen> createState() => _CouponsScreenState();
}

class _CouponsScreenState extends ConsumerState<CouponsScreen> {
  final _code = TextEditingController();
  bool _busy = false;

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  Future<void> _claim(String code) async {
    final trimmed = code.trim();
    if (trimmed.isEmpty || _busy) return;
    setState(() => _busy = true);
    try {
      await ref.read(apiServiceProvider).claimCoupon(trimmed);
      ref.invalidate(myCouponsProvider);
      ref.invalidate(availableCouponsProvider);
      if (mounted) {
        _code.clear();
        FocusScope.of(context).unfocus();
        showSnack(context, context.t('couponClaimed'));
      }
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(context.t('coupons')),
          bottom: TabBar(tabs: [Tab(text: context.t('myCoupons')), Tab(text: context.t('getCoupons'))]),
        ),
        body: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _code,
                      textCapitalization: TextCapitalization.characters,
                      maxLength: 40,
                      onSubmitted: _claim,
                      decoration: InputDecoration(
                        labelText: context.t('couponCode'),
                        counterText: '',
                        border: const OutlineInputBorder(),
                        prefixIcon: const Icon(Icons.confirmation_number_outlined),
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  FilledButton(
                    onPressed: _busy ? null : () => _claim(_code.text),
                    style: FilledButton.styleFrom(minimumSize: const Size(88, 56)),
                    child: _busy
                        ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2.5))
                        : Text(context.t('claim')),
                  ),
                ],
              ),
            ),
            const Expanded(child: TabBarView(children: [_MyCouponsTab(), _AvailableTab()])),
          ],
        ),
      ),
    );
  }
}

/// Plain-language conditions of a coupon, one per line.
List<String> _conditions(
  BuildContext context, {
  required double minOrder,
  required bool memberOnly,
  required DateTime? endsAt,
  required List<String> products,
  required List<String> outlets,
}) {
  return [
    if (minOrder > 0) '${context.t('minOrderLabel')}: ${money(minOrder)}',
    if (memberOnly) context.t('membersOnlyCoupon'),
    if (products.isNotEmpty) '${context.t('appliesTo')}: ${products.join(', ')}',
    if (outlets.isNotEmpty) '${context.t('availableAtOutlets')}: ${outlets.join(', ')}',
    if (endsAt != null) '${context.t('validUntil')} ${formatDate(endsAt)}',
  ];
}

class _CouponCard extends StatelessWidget {
  const _CouponCard({
    required this.title,
    required this.discount,
    required this.code,
    required this.conditions,
    this.description,
    this.trailing,
    this.muted = false,
  });

  final String title;
  final String discount;
  final String code;
  final String? description;
  final List<String> conditions;
  final Widget? trailing;
  final bool muted;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textStyle = TextStyle(color: muted ? scheme.outline : null);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(child: Text(title, style: textStyle.copyWith(fontWeight: FontWeight.w700, fontSize: 16))),
                Chip(label: Text(discount), backgroundColor: muted ? scheme.surfaceContainerHighest : scheme.primaryContainer),
              ],
            ),
            if (description != null && description!.isNotEmpty) Text(description!, style: textStyle),
            const SizedBox(height: 4),
            Text(code, style: textStyle.copyWith(fontWeight: FontWeight.w600, letterSpacing: 1.2)),
            for (final line in conditions) Text(line, style: Theme.of(context).textTheme.bodySmall?.copyWith(color: muted ? scheme.outline : null)),
            if (trailing != null) ...[const SizedBox(height: 8), Align(alignment: Alignment.centerRight, child: trailing)],
          ],
        ),
      ),
    );
  }
}

class _MyCouponsTab extends ConsumerWidget {
  const _MyCouponsTab();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final coupons = ref.watch(myCouponsProvider);
    return AsyncView<List<UserCoupon>>(
      value: coupons,
      onRetry: () => ref.invalidate(myCouponsProvider),
      builder: (list) {
        if (list.isEmpty) {
          return EmptyState(icon: Icons.confirmation_number_outlined, message: '${context.t('noCoupons')}\n${context.t('noCouponsHint')}');
        }
        return RefreshIndicator(
          onRefresh: () async {
            ref.invalidate(myCouponsProvider);
            await ref.read(myCouponsProvider.future);
          },
          child: ListView.builder(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
            itemCount: list.length,
            itemBuilder: (context, index) {
              final c = list[index];
              return _CouponCard(
                title: c.title,
                discount: couponDiscountLabel(c.type, c.value),
                code: c.code,
                description: c.description,
                muted: !c.usable,
                conditions: _conditions(context, minOrder: c.minOrder, memberOnly: c.memberOnly, endsAt: c.endsAt, products: c.products, outlets: c.outlets),
                trailing: c.usable
                    ? Column(
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          Text(context.t('applyAtCheckout'), style: Theme.of(context).textTheme.bodySmall),
                          TextButton(onPressed: () => context.push('/cart'), child: Text(context.t('cart'))),
                        ],
                      )
                    : Text(c.status == 'USED' ? context.t('couponUsed') : context.t('couponExpired')),
              );
            },
          ),
        );
      },
    );
  }
}

class _AvailableTab extends ConsumerStatefulWidget {
  const _AvailableTab();

  @override
  ConsumerState<_AvailableTab> createState() => _AvailableTabState();
}

class _AvailableTabState extends ConsumerState<_AvailableTab> {
  String? _claiming;

  Future<void> _claim(CouponInfo coupon) async {
    setState(() => _claiming = coupon.id);
    try {
      await ref.read(apiServiceProvider).claimCoupon(coupon.code);
      ref.invalidate(myCouponsProvider);
      ref.invalidate(availableCouponsProvider);
      if (mounted) showSnack(context, context.t('couponClaimed'));
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _claiming = null);
    }
  }

  @override
  Widget build(BuildContext context) {
    final coupons = ref.watch(availableCouponsProvider);
    return AsyncView<List<CouponInfo>>(
      value: coupons,
      onRetry: () => ref.invalidate(availableCouponsProvider),
      builder: (list) {
        if (list.isEmpty) {
          return EmptyState(icon: Icons.local_offer_outlined, message: context.t('noCouponsToClaim'));
        }
        return RefreshIndicator(
          onRefresh: () async {
            ref.invalidate(availableCouponsProvider);
            await ref.read(availableCouponsProvider.future);
          },
          child: ListView.builder(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
            itemCount: list.length,
            itemBuilder: (context, index) {
              final c = list[index];
              return _CouponCard(
                title: c.title,
                discount: couponDiscountLabel(c.type, c.value),
                code: c.code,
                description: c.description,
                conditions: _conditions(context, minOrder: c.minOrder, memberOnly: c.memberOnly, endsAt: c.endsAt, products: c.products, outlets: c.outlets),
                trailing: FilledButton.tonal(
                  onPressed: _claiming == null ? () => _claim(c) : null,
                  child: _claiming == c.id
                      ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2.5))
                      : Text(context.t('claim')),
                ),
              );
            },
          ),
        );
      },
    );
  }
}
