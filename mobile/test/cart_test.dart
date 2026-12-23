import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/core/providers.dart';
import 'package:mori_app/features/cart/cart_controller.dart';
import 'package:shared_preferences/shared_preferences.dart';

CartItem item({String product = 'p1', List<String> options = const ['a', 'b'], int quantity = 1, String? note}) {
  return CartItem(
    productId: product,
    name: 'Milk Tea',
    unitPrice: 3.5,
    quantity: quantity,
    optionIds: options,
    optionLabels: options,
    note: note,
  );
}

Future<ProviderContainer> makeContainer([Map<String, Object> initial = const {}]) async {
  SharedPreferences.setMockInitialValues(initial);
  final prefs = await SharedPreferences.getInstance();
  return ProviderContainer(overrides: [sharedPrefsProvider.overrideWithValue(prefs)]);
}

void main() {
  test('the same drink with the same options merges into one line', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item());
    cart.add(item(options: const ['b', 'a'])); // option order does not matter
    final state = container.read(cartProvider);
    expect(state.items.length, 1);
    expect(state.items.single.quantity, 2);
    expect(state.count, 2);
  });

  test('different options or notes stay separate lines', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item());
    cart.add(item(options: const ['a']));
    cart.add(item(note: 'less ice'));
    expect(container.read(cartProvider).items.length, 3);
  });

  test('setting a quantity of zero removes the line and the total follows', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item(quantity: 2));
    final key = container.read(cartProvider).items.single.key;
    expect(container.read(cartProvider).estimatedTotal, 7.0);
    cart.setQuantity(key, 0);
    expect(container.read(cartProvider).isEmpty, isTrue);
  });

  test('quantities are capped per line', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item(quantity: 49));
    cart.add(item(quantity: 10));
    expect(container.read(cartProvider).items.single.quantity, CartController.maxPerLine);
  });

  test('the cart survives a restart', () async {
    final container = await makeContainer();
    container.read(cartProvider.notifier).add(item(quantity: 3, note: 'no pearls'));
    final prefs = container.read(sharedPrefsProvider);

    final restarted = ProviderContainer(overrides: [sharedPrefsProvider.overrideWithValue(prefs)]);
    final restored = restarted.read(cartProvider);
    expect(restored.items.single.quantity, 3);
    expect(restored.items.single.note, 'no pearls');
    expect(restored.items.single.optionIds, ['a', 'b']);
  });

  test('a corrupted stored cart is ignored instead of crashing', () async {
    final container = await makeContainer({'cart_v1': 'not json'});
    expect(container.read(cartProvider).isEmpty, isTrue);
  });

  test('request bodies carry ids and quantities but never prices', () {
    final json = item(quantity: 2, note: 'x').toRequestJson();
    expect(json.keys.toSet(), {'productId', 'quantity', 'optionIds', 'note'});
    expect(json.containsKey('unitPrice'), isFalse);
  });

  test('editing a line swaps its options and keeps its place', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item(product: 'p1', options: const ['a']));
    cart.add(item(product: 'p2', options: const ['a']));
    final oldKey = container.read(cartProvider).items.first.key;
    cart.replace(oldKey, item(product: 'p1', options: const ['b'], quantity: 3));
    final state = container.read(cartProvider);
    expect(state.items.length, 2);
    expect(state.items.first.optionIds, ['b']);
    expect(state.items.first.quantity, 3);
    expect(state.items.last.productId, 'p2');
  });

  test('editing a line into an identical one merges the two', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.add(item(options: const ['a'], quantity: 2));
    cart.add(item(options: const ['b'], quantity: 1));
    final firstKey = container.read(cartProvider).items.first.key;
    cart.replace(firstKey, item(options: const ['b'], quantity: 2));
    final state = container.read(cartProvider);
    expect(state.items.length, 1);
    expect(state.items.single.optionIds, ['b']);
    expect(state.items.single.quantity, 3);
  });

  test('replacing an unknown line just adds the new one', () async {
    final container = await makeContainer();
    final cart = container.read(cartProvider.notifier);
    cart.replace('missing', item());
    expect(container.read(cartProvider).items.length, 1);
  });
}
