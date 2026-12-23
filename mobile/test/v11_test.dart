import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/features/rewards/tier_card.dart';
import 'package:mori_app/features/saved/saved_drinks_screen.dart';
import 'package:mori_app/models/models.dart';

void main() {
  test('fills the placeholders of a translated sentence', () {
    expect(
      fillPlaceholders('Spend {amount} more to reach {tier}', {'amount': '\$5.00', 'tier': 'Gold'}),
      'Spend \$5.00 more to reach Gold',
    );
    expect(fillPlaceholders('No placeholders', {'amount': '1'}), 'No placeholders');
  });

  test('a saved drink becomes a cart line with the same choices', () {
    const drink = SavedDrink(
      id: 's1',
      productId: 'p1',
      productName: 'Brown Sugar Milk Tea',
      name: 'My usual',
      optionIds: ['o1', 'o2'],
      optionLabels: ['Large', 'Pearl'],
      quantity: 2,
      unitPrice: 4.5,
      available: true,
      note: 'Less ice',
    );
    final item = cartItemFromSavedDrink(drink);
    expect(item.productId, 'p1');
    expect(item.name, 'Brown Sugar Milk Tea');
    expect(item.optionIds, ['o1', 'o2']);
    expect(item.optionLabels, ['Large', 'Pearl']);
    expect(item.quantity, 2);
    expect(item.unitPrice, 4.5);
    expect(item.note, 'Less ice');
    expect(item.lineTotal, 9.0);
    // Prices are never sent: the server prices the order.
    expect(item.toRequestJson().containsKey('unitPrice'), isFalse);
    expect(item.toRequestJson()['optionIds'], ['o1', 'o2']);
  });
}
