import 'package:flutter_test/flutter_test.dart';
import 'package:mori_app/core/strings.dart';

void main() {
  test('Khmer has every key English has, so nothing falls back by accident', () {
    expect(AppStrings.khmerKeys, AppStrings.englishKeys);
  });

  test('lookup falls back to English and then to the key itself', () {
    expect(AppStrings.lookup('en', 'checkout'), 'Checkout');
    expect(AppStrings.lookup('km', 'checkout'), isNot('Checkout'));
    expect(AppStrings.lookup('fr', 'checkout'), 'Checkout');
    expect(AppStrings.lookup('en', 'doesNotExist'), 'doesNotExist');
  });
}
