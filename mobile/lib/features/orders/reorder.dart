import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../models/models.dart';
import '../cart/cart_controller.dart';

/// Puts the items of a past order into the cart. The prices carried over are the old ones, shown only as an
/// estimate; the server re-prices everything at checkout, so a changed price or a drink that is no longer sold
/// is caught there.
void addOrderToCart(WidgetRef ref, Order order) {
  final cart = ref.read(cartProvider.notifier);
  for (final item in order.items) {
    cart.add(CartItem(
      productId: item.productId,
      name: item.productName,
      unitPrice: item.unitPrice,
      quantity: item.quantity,
      optionIds: item.options.map((o) => o.id).toList(),
      optionLabels: item.options.map((o) => o.name).toList(),
      note: item.note,
    ));
  }
}
