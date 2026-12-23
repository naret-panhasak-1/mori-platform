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

/// A saved drink as a cart line. The price is today's estimate; the server re-prices at checkout, so an option
/// that has since changed cost or been switched off is caught there.
CartItem cartItemFromSavedDrink(SavedDrink drink) => CartItem(
      productId: drink.productId,
      name: drink.productName,
      imageUrl: drink.imageUrl,
      unitPrice: drink.unitPrice,
      quantity: drink.quantity,
      optionIds: drink.optionIds,
      optionLabels: drink.optionLabels,
      note: drink.note,
    );

/// Customised drinks the customer saved, ready to drop back into the cart.
class SavedDrinksScreen extends ConsumerWidget {
  const SavedDrinksScreen({super.key});

  Future<void> _delete(BuildContext context, WidgetRef ref, SavedDrink drink) async {
    final ok = await confirm(
      context,
      title: context.t('deleteSavedDrink'),
      message: context.t('deleteSavedDrinkMessage'),
      confirmLabel: context.t('delete'),
      danger: true,
    );
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).deleteSavedDrink(drink.id);
      ref.invalidate(savedDrinksProvider);
      if (context.mounted) showSnack(context, context.t('savedDrinkDeleted'));
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
    }
  }

  void _addToCart(BuildContext context, WidgetRef ref, SavedDrink drink) {
    ref.read(cartProvider.notifier).add(cartItemFromSavedDrink(drink));
    showSnack(context, '${drink.name} ${context.t('addedToCart')}');
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final drinks = ref.watch(savedDrinksProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('savedDrinks'))),
      body: AsyncView<List<SavedDrink>>(
        value: drinks,
        onRetry: () => ref.invalidate(savedDrinksProvider),
        builder: (list) {
          if (list.isEmpty) {
            return EmptyState(
              icon: Icons.bookmark_border,
              message: '${context.t('noSavedDrinks')}\n${context.t('noSavedDrinksHint')}',
              action: FilledButton(onPressed: () => context.go('/menu'), child: Text(context.t('browseMenu'))),
            );
          }
          return RefreshIndicator(
            onRefresh: () async {
            ref.invalidate(savedDrinksProvider);
            await ref.read(savedDrinksProvider.future);
          },
            child: ListView.builder(
              padding: const EdgeInsets.all(16),
              itemCount: list.length,
              itemBuilder: (context, index) {
                final drink = list[index];
                final details = [drink.productName, ...drink.optionLabels].join(' · ');
                return Card(
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            RemoteImage(url: drink.imageUrl, width: 56, height: 56),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(drink.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                                  Text(details, style: Theme.of(context).textTheme.bodySmall),
                                  if (drink.note != null && drink.note!.isNotEmpty) Text(drink.note!, style: Theme.of(context).textTheme.bodySmall),
                                ],
                              ),
                            ),
                            IconButton(
                              tooltip: context.t('delete'),
                              icon: const Icon(Icons.delete_outline),
                              onPressed: () => _delete(context, ref, drink),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        Row(
                          children: [
                            Text('${drink.quantity} × ${money(drink.unitPrice)}', style: const TextStyle(fontWeight: FontWeight.w600)),
                            const Spacer(),
                            if (drink.available)
                              FilledButton.tonalIcon(
                                onPressed: () => _addToCart(context, ref, drink),
                                icon: const Icon(Icons.add_shopping_cart),
                                label: Text(context.t('addToCart')),
                              )
                            else
                              Text(context.t('unavailableNow'), style: TextStyle(color: Theme.of(context).colorScheme.error)),
                          ],
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          );
        },
      ),
    );
  }
}
