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

class ProductScreen extends ConsumerStatefulWidget {
  const ProductScreen({super.key, required this.productId, this.editing});

  final String productId;

  /// When set, the screen edits this cart line instead of adding a new one.
  final CartItem? editing;

  @override
  ConsumerState<ProductScreen> createState() => _ProductScreenState();
}

class _ProductScreenState extends ConsumerState<ProductScreen> {
  final Map<String, Set<String>> _selected = {};
  final _note = TextEditingController();
  int _quantity = 1;
  bool _initialized = false;

  @override
  void dispose() {
    _note.dispose();
    super.dispose();
  }

  /// Required single-choice groups (size, sugar, ice) start on their first option so the common case is one tap.
  void _initDefaults(ProductDetail product) {
    if (_initialized) return;
    _initialized = true;
    final editing = widget.editing;
    for (final group in product.optionGroups) {
      _selected[group.id] = <String>{};
      // When editing, start from what is in the cart. Options that no longer exist are dropped.
      final previous = editing == null
          ? <String>[]
          : group.options.where((o) => editing.optionIds.contains(o.id)).map((o) => o.id).toList();
      if (previous.isNotEmpty) {
        _selected[group.id]!.addAll(previous);
      } else if (group.minSelect >= 1 && group.isSingleChoice && group.options.isNotEmpty) {
        _selected[group.id]!.add(group.options.first.id);
      }
    }
    if (editing != null) {
      _quantity = editing.quantity;
      _note.text = editing.note ?? '';
    }
  }

  void _toggle(OptionGroup group, ProductOption option) {
    final current = _selected.putIfAbsent(group.id, () => <String>{});
    setState(() {
      if (group.isSingleChoice) {
        if (current.contains(option.id) && group.minSelect == 0) {
          current.clear();
        } else {
          current
            ..clear()
            ..add(option.id);
        }
      } else if (current.contains(option.id)) {
        current.remove(option.id);
      } else if (current.length < group.maxSelect) {
        current.add(option.id);
      }
    });
  }

  bool _valid(ProductDetail product) {
    for (final group in product.optionGroups) {
      final count = _selected[group.id]?.length ?? 0;
      if (count < group.minSelect || count > group.maxSelect) return false;
    }
    return true;
  }

  double _unitPrice(ProductDetail product) {
    var price = product.basePrice;
    for (final group in product.optionGroups) {
      for (final option in group.options) {
        if (_selected[group.id]?.contains(option.id) ?? false) price += option.priceDelta;
      }
    }
    return price;
  }

  void _add(ProductDetail product) {
    final ids = <String>[];
    final labels = <String>[];
    for (final group in product.optionGroups) {
      for (final option in group.options) {
        if (_selected[group.id]?.contains(option.id) ?? false) {
          ids.add(option.id);
          labels.add(option.name);
        }
      }
    }
    final note = _note.text.trim();
    final item = CartItem(
      productId: product.id,
      name: product.name,
      imageUrl: product.imageUrl,
      unitPrice: _unitPrice(product),
      quantity: _quantity,
      optionIds: ids,
      optionLabels: labels,
      note: note.isEmpty ? null : note,
    );
    final editing = widget.editing;
    if (editing == null) {
      ref.read(cartProvider.notifier).add(item);
      showSnack(context, '${product.name} ${context.t('addedToCart')}');
    } else {
      ref.read(cartProvider.notifier).replace(editing.key, item);
      showSnack(context, context.t('itemUpdated'));
    }
    context.pop();
  }

  Future<void> _toggleFavorite(String productId, bool isFavorite) async {
    final api = ref.read(apiServiceProvider);
    try {
      if (isFavorite) {
        await api.removeFavorite(productId);
      } else {
        await api.addFavorite(productId);
      }
      ref.invalidate(favoriteIdsProvider);
      ref.invalidate(favoritesProvider);
      if (mounted) showSnack(context, context.t(isFavorite ? 'removedFromFavorites' : 'addedToFavorites'));
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  /// Asks for a name and saves the current choices (options, quantity, note) as a reusable drink.
  Future<void> _saveDrink(ProductDetail product) async {
    final nameController = TextEditingController(text: product.name);
    final name = await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(ctx.t('saveThisDrink')),
        content: TextField(
          controller: nameController,
          maxLength: 100,
          autofocus: true,
          decoration: InputDecoration(labelText: ctx.t('drinkName'), border: const OutlineInputBorder()),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.of(ctx).pop(), child: Text(ctx.t('cancel'))),
          FilledButton(onPressed: () => Navigator.of(ctx).pop(nameController.text.trim()), child: Text(ctx.t('save'))),
        ],
      ),
    );
    nameController.dispose();
    if (name == null || name.isEmpty) return;
    final ids = <String>[];
    for (final group in product.optionGroups) {
      for (final option in group.options) {
        if (_selected[group.id]?.contains(option.id) ?? false) ids.add(option.id);
      }
    }
    try {
      await ref.read(apiServiceProvider).saveDrink(
            productId: product.id,
            name: name,
            optionIds: ids,
            quantity: _quantity,
            note: _note.text,
          );
      ref.invalidate(savedDrinksProvider);
      if (mounted) showSnack(context, context.t('drinkSaved'));
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  String _hint(OptionGroup group) {
    if (group.isSingleChoice) return group.minSelect >= 1 ? context.t('chooseOne') : context.t('optional');
    return '${context.t('chooseUpTo')} ${group.maxSelect}';
  }

  @override
  Widget build(BuildContext context) {
    final product = ref.watch(productProvider(widget.productId));
    final isFavorite = ref.watch(favoriteIdsProvider).valueOrNull?.contains(widget.productId) ?? false;
    return Scaffold(
      appBar: AppBar(
        title: widget.editing == null ? null : Text(context.t('editItemTitle')),
        actions: [
          if (widget.editing == null)
            IconButton(
              tooltip: context.t(isFavorite ? 'removeFromFavorites' : 'addToFavorites'),
              icon: Icon(isFavorite ? Icons.favorite : Icons.favorite_border, color: isFavorite ? Colors.redAccent : null),
              onPressed: () => _toggleFavorite(widget.productId, isFavorite),
            ),
        ],
      ),
      body: AsyncView<ProductDetail>(
        value: product,
        onRetry: () => ref.invalidate(productProvider(widget.productId)),
        builder: (p) {
          _initDefaults(p);
          final unit = _unitPrice(p);
          final valid = _valid(p);
          return Column(
            children: [
              Expanded(
                child: ListView(
                  children: [
                    RemoteImage(url: p.imageUrl, height: 220, width: double.infinity, radius: 0),
                    Padding(
                      padding: const EdgeInsets.all(16),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(p.name, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
                          if (p.description != null && p.description!.isNotEmpty) ...[
                            const SizedBox(height: 6),
                            Text(p.description!),
                          ],
                        ],
                      ),
                    ),
                    for (final group in p.optionGroups)
                      Padding(
                        padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Text(group.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                                const SizedBox(width: 8),
                                Text(_hint(group), style: Theme.of(context).textTheme.bodySmall),
                              ],
                            ),
                            const SizedBox(height: 8),
                            Wrap(
                              spacing: 8,
                              runSpacing: 4,
                              children: [
                                for (final option in group.options)
                                  FilterChip(
                                    label: Text(option.priceDelta > 0 ? '${option.name} +${money(option.priceDelta)}' : option.name),
                                    selected: _selected[group.id]?.contains(option.id) ?? false,
                                    onSelected: (_) => _toggle(group, option),
                                  ),
                              ],
                            ),
                          ],
                        ),
                      ),
                    Padding(
                      padding: const EdgeInsets.all(16),
                      child: TextField(
                        controller: _note,
                        maxLength: 255,
                        decoration: InputDecoration(labelText: context.t('noteForDrink'), border: const OutlineInputBorder()),
                      ),
                    ),
                    if (widget.editing == null)
                      Padding(
                        padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                        child: OutlinedButton.icon(
                          onPressed: valid ? () => _saveDrink(p) : null,
                          icon: const Icon(Icons.bookmark_add_outlined),
                          label: Text(context.t('saveThisDrink')),
                        ),
                      ),
                  ],
                ),
              ),
              SafeArea(
                top: false,
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                  child: Row(
                    children: [
                      IconButton.outlined(
                        onPressed: _quantity > 1 ? () => setState(() => _quantity--) : null,
                        icon: const Icon(Icons.remove),
                      ),
                      Padding(padding: const EdgeInsets.symmetric(horizontal: 14), child: Text('$_quantity', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w700))),
                      IconButton.outlined(
                        onPressed: _quantity < CartController.maxPerLine ? () => setState(() => _quantity++) : null,
                        icon: const Icon(Icons.add),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: FilledButton(
                          onPressed: valid ? () => _add(p) : null,
                          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
                          child: Text('${context.t(widget.editing == null ? 'addToCart' : 'saveChanges')} · ${money(unit * _quantity)}'),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}
