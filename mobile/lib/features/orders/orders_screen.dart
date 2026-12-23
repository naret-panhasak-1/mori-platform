import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

class OrdersScreen extends ConsumerWidget {
  const OrdersScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final orders = ref.watch(ordersProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('orders'))),
      body: RefreshIndicator(
        onRefresh: () async {
          ref.invalidate(ordersProvider);
          await ref.read(ordersProvider.future);
        },
        child: AsyncView<List<OrderSummary>>(
          value: orders,
          onRetry: () => ref.invalidate(ordersProvider),
          builder: (list) {
            if (list.isEmpty) {
              return ListView(children: [
                SizedBox(
                  height: 400,
                  child: EmptyState(
                    icon: Icons.receipt_long_outlined,
                    message: context.t('noOrdersYet'),
                    action: FilledButton(onPressed: () => context.go('/menu'), child: Text(context.t('browseMenu'))),
                  ),
                ),
              ]);
            }
            return ListView.separated(
              physics: const AlwaysScrollableScrollPhysics(),
              itemCount: list.length,
              separatorBuilder: (_, __) => const Divider(height: 1),
              itemBuilder: (context, index) {
                final order = list[index];
                return ListTile(
                  leading: _StatusIcon(status: order.status),
                  title: Text('${context.t('order')} ${order.orderNumber}'),
                  subtitle: Text('${humanize(order.status)} · ${formatDateTime(order.createdAt)}'),
                  trailing: Text(money(order.total, order.currency), style: const TextStyle(fontWeight: FontWeight.w700)),
                  onTap: () => context.push('/orders/${order.id}'),
                );
              },
            );
          },
        ),
      ),
    );
  }
}

class _StatusIcon extends StatelessWidget {
  const _StatusIcon({required this.status});

  final String status;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    switch (status) {
      case 'READY':
        return Icon(Icons.notifications_active_outlined, color: scheme.primary);
      case 'COMPLETED':
        return const Icon(Icons.check_circle_outline, color: Colors.green);
      case 'CANCELLED':
      case 'REFUNDED':
        return Icon(Icons.cancel_outlined, color: scheme.outline);
      case 'PENDING_PAYMENT':
        return const Icon(Icons.payments_outlined, color: Colors.orange);
      default:
        return Icon(Icons.local_cafe_outlined, color: scheme.primary);
    }
  }
}
