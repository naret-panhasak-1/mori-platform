import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/format.dart';
import '../../core/strings.dart';
import '../../shared/widgets.dart';
import 'cart_controller.dart';

class CartScreen extends ConsumerWidget {
  const CartScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final cart = ref.watch(cartProvider);
    final controller = ref.read(cartProvider.notifier);
    return Scaffold(
      appBar: AppBar(
        title: Text(context.t('cart')),
        actions: [
          if (!cart.isEmpty)
            TextButton(
              onPressed: () async {
                final ok = await confirm(context, title: context.t('clearCart'), message: context.t('clearCartMessage'), danger: true);
                if (ok) controller.clear();
              },
              child: Text(context.t('clear')),
            ),
        ],
      ),
      body: cart.isEmpty
          ? EmptyState(
              icon: Icons.shopping_bag_outlined,
              message: context.t('cartEmpty'),
              action: FilledButton(onPressed: () => context.go('/menu'), child: Text(context.t('browseMenu'))),
            )
          : Column(
              children: [
                Expanded(
                  child: ListView.separated(
                    padding: const EdgeInsets.all(16),
                    itemCount: cart.items.length,
                    separatorBuilder: (_, __) => const Divider(height: 24),
                    itemBuilder: (context, index) {
                      final item = cart.items[index];
                      return Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          RemoteImage(url: item.imageUrl, width: 56, height: 56),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(item.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                                if (item.optionLabels.isNotEmpty) Text(item.optionLabels.join(' · '), style: Theme.of(context).textTheme.bodySmall),
                                if (item.note != null) Text('${context.t('note')}: ${item.note}', style: Theme.of(context).textTheme.bodySmall),
                                const SizedBox(height: 6),
                                Row(
                                  children: [
                                    IconButton.outlined(
                                      visualDensity: VisualDensity.compact,
                                      onPressed: () => controller.setQuantity(item.key, item.quantity - 1),
                                      icon: Icon(item.quantity == 1 ? Icons.delete_outline : Icons.remove),
                                    ),
                                    Padding(padding: const EdgeInsets.symmetric(horizontal: 12), child: Text('${item.quantity}')),
                                    IconButton.outlined(
                                      visualDensity: VisualDensity.compact,
                                      onPressed: () => controller.setQuantity(item.key, item.quantity + 1),
                                      icon: const Icon(Icons.add),
                                    ),
                                    const Spacer(),
                                    TextButton.icon(
                                      onPressed: () => context.push('/product/${item.productId}', extra: item),
                                      icon: const Icon(Icons.edit_outlined, size: 18),
                                      label: Text(context.t('editItem')),
                                    ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                          Text(money(item.lineTotal), style: const TextStyle(fontWeight: FontWeight.w700)),
                        ],
                      );
                    },
                  ),
                ),
                SafeArea(
                  top: false,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Text(context.t('estimatedTotal')),
                            Text(money(cart.estimatedTotal), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 18)),
                          ],
                        ),
                        Align(alignment: Alignment.centerLeft, child: Text(context.t('priceConfirmedAtCheckout'), style: Theme.of(context).textTheme.bodySmall)),
                        const SizedBox(height: 8),
                        FilledButton(
                          onPressed: () => context.push('/checkout'),
                          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
                          child: Text(context.t('checkout')),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}
