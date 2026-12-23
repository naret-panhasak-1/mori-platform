import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// The customer's favourite drinks. Tapping one opens it to customise and order; the heart removes it.
class FavoritesScreen extends ConsumerWidget {
  const FavoritesScreen({super.key});

  Future<void> _remove(BuildContext context, WidgetRef ref, ProductSummary product) async {
    try {
      await ref.read(apiServiceProvider).removeFavorite(product.id);
      ref.invalidate(favoritesProvider);
      ref.invalidate(favoriteIdsProvider);
      if (context.mounted) showSnack(context, context.t('removedFromFavorites'));
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final favorites = ref.watch(favoritesProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('favorites'))),
      body: AsyncView<List<ProductSummary>>(
        value: favorites,
        onRetry: () => ref.invalidate(favoritesProvider),
        builder: (list) {
          if (list.isEmpty) {
            return EmptyState(
              icon: Icons.favorite_border,
              message: '${context.t('noFavorites')}\n${context.t('noFavoritesHint')}',
              action: FilledButton(onPressed: () => context.go('/menu'), child: Text(context.t('browseMenu'))),
            );
          }
          return RefreshIndicator(
            onRefresh: () async {
            ref.invalidate(favoritesProvider);
            await ref.read(favoritesProvider.future);
          },
            child: ListView.builder(
              padding: const EdgeInsets.all(16),
              itemCount: list.length,
              itemBuilder: (context, index) {
                final product = list[index];
                return Card(
                  clipBehavior: Clip.antiAlias,
                  child: ListTile(
                    leading: RemoteImage(url: product.imageUrl, width: 56, height: 56),
                    title: Text(product.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                    subtitle: Text(money(product.basePrice)),
                    trailing: IconButton(
                      tooltip: context.t('removeFromFavorites'),
                      icon: const Icon(Icons.favorite, color: Colors.redAccent),
                      onPressed: () => _remove(context, ref, product),
                    ),
                    onTap: () => context.push('/product/${product.id}'),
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
