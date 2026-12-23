import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import '../checkout/checkout_controller.dart';

/// Self Order: scan (or type) the table code, resolve it to its outlet, then start ordering from the menu.
Future<void> startSelfOrder(BuildContext context, WidgetRef ref) async {
  final raw = await context.push<String>('/scan');
  if (raw == null || !context.mounted) return;
  await applyTableCode(context, ref, raw);
}

Future<bool> applyTableCode(BuildContext context, WidgetRef ref, String raw, {bool goToMenu = true}) async {
  final token = extractTableToken(raw);
  try {
    final api = ref.read(apiServiceProvider);
    final TableInfo table = await api.resolveTable(token);
    final Outlet outlet = await api.outlet(table.outletId);
    await ref.read(selectedOutletProvider.notifier).select(outlet);
    final checkout = ref.read(checkoutProvider.notifier);
    checkout.setType(orderTypeSelf);
    checkout.setTable(token, table.label);
    if (context.mounted) {
      showSnack(context, '${context.t('tableConfirmed')}: ${table.outletName} · ${table.label}');
      if (goToMenu) context.go('/menu');
    }
    return true;
  } catch (e) {
    if (context.mounted) showSnack(context, errorText(e), error: true);
    return false;
  }
}
