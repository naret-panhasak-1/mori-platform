import 'package:flutter/widgets.dart';

import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';

/// Short label for what a promotion gives, such as "10% off" or "+50 Points".
String promotionSummary(BuildContext context, Promotion p) {
  switch (p.type) {
    case 'PERCENT_DISCOUNT':
      return '${p.value.toStringAsFixed(p.value % 1 == 0 ? 0 : 1)}% ${context.t('off')}';
    case 'FIXED_DISCOUNT':
      return '${money(p.value)} ${context.t('off')}';
    case 'FREE_TOPPING':
      return context.t('freeTopping');
    case 'BONUS_POINTS':
      return '+${p.value.toInt()} ${context.t('points')}';
    default:
      return '';
  }
}
