import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/navigation.dart';
import '../../shared/widgets.dart';
import '../cart/cart_button.dart';
import '../orders/reorder.dart';
import '../scan/self_order_flow.dart';

class HomeScreen extends ConsumerWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final home = ref.watch(homeProvider);
    final outlet = ref.watch(selectedOutletProvider);
    final unread = home.valueOrNull?.unreadNotifications ?? 0;
    return Scaffold(
      appBar: AppBar(
        title: Text(context.t('appName')),
        actions: [
          IconButton(
            tooltip: context.t('notifications'),
            onPressed: () => context.push('/notifications'),
            icon: Badge(isLabelVisible: unread > 0, label: Text('$unread'), child: const Icon(Icons.notifications_none)),
          ),
          const CartButton(),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          ref.invalidate(homeProvider);
          await ref.read(homeProvider.future);
        },
        child: AsyncView<HomeData>(
          value: home,
          onRetry: () => ref.invalidate(homeProvider),
          builder: (data) => ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: Text(
                  data.greetingName == null || data.greetingName!.isEmpty
                      ? context.t('welcome')
                      : '${context.t('hello')}, ${data.greetingName}',
                  style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: Align(
                  alignment: Alignment.centerLeft,
                  child: ActionChip(
                    avatar: const Icon(Icons.storefront_outlined, size: 18),
                    label: Text(outlet?.name ?? context.t('chooseOutlet')),
                    onPressed: () => context.push<Outlet>('/outlets?select=1'),
                  ),
                ),
              ),
              _LoyaltyCard(data: data),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Row(
                  children: [
                    Expanded(
                      child: FilledButton.icon(
                        onPressed: () => context.go('/menu'),
                        icon: const Icon(Icons.local_cafe_outlined),
                        label: Text(context.t('pickup')),
                        style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: FilledButton.tonalIcon(
                        onPressed: () => startSelfOrder(context, ref),
                        icon: const Icon(Icons.qr_code_scanner),
                        label: Text(context.t('selfOrder')),
                        style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                      ),
                    ),
                  ],
                ),
              ),
              _QuickOrder(recentOrder: data.recentOrder),
              if (data.banners.isNotEmpty) _Banners(banners: data.banners),
              if (data.recentOrder != null) ...[
                SectionTitle(context.t('recentOrder')),
                _RecentOrder(order: data.recentOrder!),
              ],
              if (data.featuredProducts.isNotEmpty) ...[
                SectionTitle(context.t('popularDrinks'), trailing: TextButton(onPressed: () => context.go('/menu'), child: Text(context.t('seeAll')))),
                SizedBox(
                  height: 190,
                  child: ListView.separated(
                    scrollDirection: Axis.horizontal,
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    itemCount: data.featuredProducts.length,
                    separatorBuilder: (_, __) => const SizedBox(width: 12),
                    itemBuilder: (context, index) => _FeaturedTile(product: data.featuredProducts[index]),
                  ),
                ),
              ],
              if (data.promotions.isNotEmpty) ...[
                SectionTitle(context.t('promotions'), trailing: TextButton(onPressed: () => context.push('/promotions'), child: Text(context.t('seeAll')))),
                for (final promo in data.promotions.take(3))
                  ListTile(
                    leading: const Icon(Icons.local_offer_outlined),
                    title: Text(promo.title),
                    subtitle: promo.description == null ? null : Text(promo.description!, maxLines: 2, overflow: TextOverflow.ellipsis),
                    onTap: () => context.push('/promotions'),
                  ),
              ],
              const SizedBox(height: 24),
            ],
          ),
        ),
      ),
    );
  }
}

class _LoyaltyCard extends StatelessWidget {
  const _LoyaltyCard({required this.data});

  final HomeData data;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    Widget stat(String value, String label) => Expanded(
          child: Column(
            children: [
              Text(value, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800, color: scheme.onPrimaryContainer)),
              Text(label, style: TextStyle(color: scheme.onPrimaryContainer)),
            ],
          ),
        );
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Material(
        color: scheme.primaryContainer,
        borderRadius: BorderRadius.circular(16),
        child: InkWell(
          borderRadius: BorderRadius.circular(16),
          onTap: () => context.go('/rewards'),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 16),
            child: Row(
              children: [
                stat('${data.loyalty.points}', context.t('points')),
                stat('${data.loyalty.bubbles}', context.t('bubbles')),
                stat(data.defaultCard == null ? '—' : money(data.defaultCard!.balance), context.t('cardBalance')),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// One tap to order the same drinks again; with no previous order it opens the menu instead.
class _QuickOrder extends ConsumerStatefulWidget {
  const _QuickOrder({required this.recentOrder});

  final OrderSummary? recentOrder;

  @override
  ConsumerState<_QuickOrder> createState() => _QuickOrderState();
}

class _QuickOrderState extends ConsumerState<_QuickOrder> {
  bool _busy = false;

  Future<void> _start() async {
    final recent = widget.recentOrder;
    if (recent == null) {
      context.go('/menu');
      return;
    }
    setState(() => _busy = true);
    try {
      final order = await ref.read(apiServiceProvider).order(recent.id);
      addOrderToCart(ref, order);
      if (mounted) context.push('/cart');
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
      child: Card(
        margin: EdgeInsets.zero,
        child: ListTile(
          leading: const Icon(Icons.bolt),
          title: Text(context.t('quickOrder'), style: const TextStyle(fontWeight: FontWeight.w700)),
          subtitle: Text(context.t(widget.recentOrder == null ? 'quickOrderHintNew' : 'quickOrderHint')),
          trailing: _busy
              ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
              : const Icon(Icons.chevron_right),
          onTap: _busy ? null : _start,
        ),
      ),
    );
  }
}

class _Banners extends StatelessWidget {
  const _Banners({required this.banners});

  final List<HomeBanner> banners;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 16),
      child: SizedBox(
        height: 150,
        child: PageView.builder(
          controller: PageController(viewportFraction: 0.92),
          itemCount: banners.length,
          itemBuilder: (context, index) {
            final banner = banners[index];
            return Padding(
              padding: const EdgeInsets.symmetric(horizontal: 4),
              child: InkWell(
                borderRadius: BorderRadius.circular(16),
                onTap: () {
                  final route = routeForDeepLink(banner.destination);
                  if (route != null) openRoute(context, route);
                },
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    RemoteImage(url: banner.imageUrl, radius: 16),
                    Align(
                      alignment: Alignment.bottomLeft,
                      child: Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          borderRadius: const BorderRadius.vertical(bottom: Radius.circular(16)),
                          gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [Colors.transparent, Colors.black.withOpacity(0.65)]),
                        ),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(banner.title, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 16)),
                            if (banner.text != null) Text(banner.text!, style: const TextStyle(color: Colors.white70)),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}

class _FeaturedTile extends StatelessWidget {
  const _FeaturedTile({required this.product});

  final ProductSummary product;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 140,
      child: InkWell(
        borderRadius: BorderRadius.circular(12),
        onTap: () => context.push('/product/${product.id}'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            RemoteImage(url: product.imageUrl, width: 140, height: 110),
            const SizedBox(height: 6),
            Text(product.name, maxLines: 2, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.w600)),
            Text(money(product.basePrice)),
          ],
        ),
      ),
    );
  }
}

class _RecentOrder extends StatelessWidget {
  const _RecentOrder({required this.order});

  final OrderSummary order;

  @override
  Widget build(BuildContext context) {
    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 16),
      child: ListTile(
        leading: const Icon(Icons.receipt_long_outlined),
        title: Text('${context.t('order')} ${order.orderNumber}'),
        subtitle: Text('${humanize(order.status)} · ${money(order.total, order.currency)}'),
        trailing: const Icon(Icons.chevron_right),
        onTap: () => context.push('/orders/${order.id}'),
      ),
    );
  }
}
