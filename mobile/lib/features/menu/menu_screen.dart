import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import '../cart/cart_button.dart';

class MenuScreen extends ConsumerStatefulWidget {
  const MenuScreen({super.key});

  @override
  ConsumerState<MenuScreen> createState() => _MenuScreenState();
}

class _MenuScreenState extends ConsumerState<MenuScreen> {
  String _query = '';
  String? _categoryId;

  @override
  Widget build(BuildContext context) {
    final menu = ref.watch(menuProvider);
    final outlet = ref.watch(selectedOutletProvider);
    return Scaffold(
      appBar: AppBar(
        title: Text(context.t('menu')),
        actions: const [CartButton()],
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(56),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
            child: Row(
              children: [
                const Icon(Icons.storefront_outlined, size: 20),
                const SizedBox(width: 8),
                Expanded(child: Text(outlet?.name ?? context.t('chooseOutlet'), overflow: TextOverflow.ellipsis)),
                TextButton(
                  onPressed: () => context.push<Outlet>('/outlets?select=1'),
                  child: Text(outlet == null ? context.t('choose') : context.t('change')),
                ),
              ],
            ),
          ),
        ),
      ),
      body: AsyncView<List<CategoryMenu>>(
        value: menu,
        onRetry: () => ref.invalidate(menuProvider),
        builder: (categories) {
          final query = _query.trim().toLowerCase();
          final visible = categories
              .where((c) => _categoryId == null || c.id == _categoryId)
              .map((c) => CategoryMenu(
                    id: c.id,
                    name: c.name,
                    products: c.products.where((p) => query.isEmpty || p.name.toLowerCase().contains(query)).toList(),
                  ))
              .where((c) => c.products.isNotEmpty)
              .toList();
          return RefreshIndicator(
            onRefresh: () async {
              ref.invalidate(menuProvider);
              await ref.read(menuProvider.future);
            },
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              children: [
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: TextField(
                    decoration: InputDecoration(
                      prefixIcon: const Icon(Icons.search),
                      hintText: context.t('searchDrinks'),
                      border: const OutlineInputBorder(),
                      isDense: true,
                    ),
                    onChanged: (v) => setState(() => _query = v),
                  ),
                ),
                SizedBox(
                  height: 44,
                  child: ListView(
                    scrollDirection: Axis.horizontal,
                    padding: const EdgeInsets.symmetric(horizontal: 12),
                    children: [
                      Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 4),
                        child: ChoiceChip(label: Text(context.t('all')), selected: _categoryId == null, onSelected: (_) => setState(() => _categoryId = null)),
                      ),
                      for (final c in categories)
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 4),
                          child: ChoiceChip(label: Text(c.name), selected: _categoryId == c.id, onSelected: (_) => setState(() => _categoryId = c.id)),
                        ),
                    ],
                  ),
                ),
                if (visible.isEmpty)
                  Padding(padding: const EdgeInsets.all(32), child: Center(child: Text(context.t('noDrinksFound'))))
                else
                  for (final category in visible) ...[
                    SectionTitle(category.name),
                    for (final product in category.products) _ProductTile(product: product),
                  ],
                const SizedBox(height: 24),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _ProductTile extends StatelessWidget {
  const _ProductTile({required this.product});

  final ProductSummary product;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      leading: RemoteImage(url: product.imageUrl, width: 64, height: 64),
      title: Text(product.name, style: const TextStyle(fontWeight: FontWeight.w600)),
      subtitle: product.description == null || product.description!.isEmpty
          ? null
          : Text(product.description!, maxLines: 2, overflow: TextOverflow.ellipsis),
      trailing: Text(money(product.basePrice), style: const TextStyle(fontWeight: FontWeight.w700)),
      onTap: () => context.push('/product/${product.id}'),
    );
  }
}
