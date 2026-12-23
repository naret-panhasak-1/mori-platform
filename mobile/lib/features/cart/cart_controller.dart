import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/providers.dart';

class CartItem {
  const CartItem({
    required this.productId,
    required this.name,
    required this.unitPrice,
    required this.quantity,
    required this.optionIds,
    required this.optionLabels,
    this.imageUrl,
    this.note,
  });

  final String productId;
  final String name;
  final String? imageUrl;

  /// Estimate shown in the cart. The server always recalculates the real price when quoting.
  final double unitPrice;
  final int quantity;
  final List<String> optionIds;
  final List<String> optionLabels;
  final String? note;

  /// Same drink + same options + same note = same line (quantities merge).
  String get key {
    final ids = [...optionIds]..sort();
    return '$productId|${ids.join(',')}|${note ?? ''}';
  }

  double get lineTotal => unitPrice * quantity;

  CartItem copyWith({int? quantity}) => CartItem(
        productId: productId,
        name: name,
        imageUrl: imageUrl,
        unitPrice: unitPrice,
        quantity: quantity ?? this.quantity,
        optionIds: optionIds,
        optionLabels: optionLabels,
        note: note,
      );

  /// Body for POST /orders/quote and POST /orders. Prices are deliberately not sent.
  Map<String, dynamic> toRequestJson() => {
        'productId': productId,
        'quantity': quantity,
        'optionIds': optionIds,
        if (note != null && note!.isNotEmpty) 'note': note,
      };

  Map<String, dynamic> toJson() => {
        'productId': productId,
        'name': name,
        'imageUrl': imageUrl,
        'unitPrice': unitPrice,
        'quantity': quantity,
        'optionIds': optionIds,
        'optionLabels': optionLabels,
        'note': note,
      };

  factory CartItem.fromJson(Map<String, dynamic> j) => CartItem(
        productId: j['productId'] as String,
        name: j['name'] as String,
        imageUrl: j['imageUrl'] as String?,
        unitPrice: (j['unitPrice'] as num).toDouble(),
        quantity: (j['quantity'] as num).toInt(),
        optionIds: (j['optionIds'] as List<dynamic>).map((e) => e as String).toList(),
        optionLabels: (j['optionLabels'] as List<dynamic>).map((e) => e as String).toList(),
        note: j['note'] as String?,
      );
}

class CartState {
  const CartState(this.items);

  final List<CartItem> items;

  bool get isEmpty => items.isEmpty;
  int get count => items.fold<int>(0, (sum, item) => sum + item.quantity);
  double get estimatedTotal => items.fold<double>(0, (sum, item) => sum + item.lineTotal);
}

/// The shopping cart, stored on the device so it survives restarts.
class CartController extends Notifier<CartState> {
  static const _key = 'cart_v1';
  static const maxPerLine = 50;

  @override
  CartState build() {
    final raw = ref.read(sharedPrefsProvider).getString(_key);
    if (raw == null) return const CartState([]);
    try {
      final list = jsonDecode(raw) as List<dynamic>;
      return CartState(list.map((e) => CartItem.fromJson(e as Map<String, dynamic>)).toList());
    } catch (_) {
      return const CartState([]);
    }
  }

  void add(CartItem item) {
    final items = [...state.items];
    final index = items.indexWhere((i) => i.key == item.key);
    if (index >= 0) {
      final merged = (items[index].quantity + item.quantity).clamp(1, maxPerLine);
      items[index] = items[index].copyWith(quantity: merged);
    } else {
      items.add(item);
    }
    _set(items);
  }

  /// A quantity of 0 or less removes the line.
  void setQuantity(String key, int quantity) {
    final items = [...state.items];
    final index = items.indexWhere((i) => i.key == key);
    if (index < 0) return;
    if (quantity <= 0) {
      items.removeAt(index);
    } else {
      items[index] = items[index].copyWith(quantity: quantity.clamp(1, maxPerLine));
    }
    _set(items);
  }

  /// Swaps the line [oldKey] for [item] (an edited version of it). If the edit makes it identical to another line,
  /// the two merge into one. An unknown [oldKey] simply adds [item].
  void replace(String oldKey, CartItem item) {
    final items = [...state.items];
    final index = items.indexWhere((i) => i.key == oldKey);
    if (index < 0) {
      add(item);
      return;
    }
    final other = items.indexWhere((i) => i.key == item.key);
    if (other >= 0 && other != index) {
      final merged = (items[other].quantity + item.quantity).clamp(1, maxPerLine);
      items[other] = items[other].copyWith(quantity: merged);
      items.removeAt(index);
    } else {
      items[index] = item;
    }
    _set(items);
  }

  void remove(String key) => setQuantity(key, 0);

  void clear() => _set(const []);

  void _set(List<CartItem> items) {
    state = CartState(List.unmodifiable(items));
    ref.read(sharedPrefsProvider).setString(_key, jsonEncode(items.map((i) => i.toJson()).toList()));
  }
}

final cartProvider = NotifierProvider<CartController, CartState>(CartController.new);
