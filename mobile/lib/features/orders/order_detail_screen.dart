import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import 'order_status.dart';
import 'order_stream.dart';
import 'reorder.dart';

/// Order tracking: live status over WebSocket plus a 20 second refresh as a safety net.
class OrderDetailScreen extends ConsumerStatefulWidget {
  const OrderDetailScreen({super.key, required this.orderId});

  final String orderId;

  @override
  ConsumerState<OrderDetailScreen> createState() => _OrderDetailScreenState();
}

class _OrderDetailScreenState extends ConsumerState<OrderDetailScreen> {
  OrderStream? _stream;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    final stream = OrderStream(
      client: ref.read(apiClientProvider),
      orderId: widget.orderId,
      onEvent: (_) {
        if (!mounted) return;
        ref.invalidate(orderProvider(widget.orderId));
        ref.invalidate(ordersProvider);
      },
    );
    _stream = stream;
    stream.start();
    _timer = Timer.periodic(const Duration(seconds: 20), (_) {
      final order = ref.read(orderProvider(widget.orderId)).valueOrNull;
      if (order == null || !order.isFinished) ref.invalidate(orderProvider(widget.orderId));
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _stream?.stop();
    super.dispose();
  }

  Future<void> _cancel(Order order) async {
    final ok = await confirm(context, title: context.t('cancelOrder'), message: context.t('cancelOrderMessage'), danger: true);
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).cancelOrder(order.id);
      ref.invalidate(orderProvider(order.id));
      ref.invalidate(ordersProvider);
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  /// Rebuilds the cart from a past order. Prices shown are the old ones; the server re-prices at checkout.
  void _reorder(Order order) {
    addOrderToCart(ref, order);
    context.push('/cart');
  }

  @override
  Widget build(BuildContext context) {
    final order = ref.watch(orderProvider(widget.orderId));
    return Scaffold(
      appBar: AppBar(title: Text(context.t('orderDetails'))),
      body: RefreshIndicator(
        onRefresh: () async {
          ref.invalidate(orderProvider(widget.orderId));
          await ref.read(orderProvider(widget.orderId).future);
        },
        child: AsyncView<Order>(
          value: order,
          onRetry: () => ref.invalidate(orderProvider(widget.orderId)),
          builder: (o) => ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: [
              _Header(order: o),
              const SizedBox(height: 16),
              _Progress(order: o),
              const SizedBox(height: 16),
              Text(context.t('items'), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700)),
              const SizedBox(height: 8),
              for (final item in o.items)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text('${item.quantity} × ${item.productName}'),
                  subtitle: item.options.isEmpty ? null : Text(item.options.map((x) => x.name).join(' · ')),
                  trailing: Text(money(item.lineTotal, o.currency)),
                ),
              const Divider(),
              _line(context, context.t('subtotal'), money(o.subtotal, o.currency)),
              if (o.discountTotal > 0) _line(context, context.t('discount'), '−${money(o.discountTotal, o.currency)}'),
              if (o.pointsDiscount > 0) _line(context, context.t('points'), '−${money(o.pointsDiscount, o.currency)}'),
              _line(context, context.t('total'), money(o.total, o.currency), bold: true),
              const SizedBox(height: 16),
              if (o.type == 'PICKUP' && const ['PAID', 'ACCEPTED', 'PREPARING', 'READY'].contains(o.status))
                _PickupQr(orderId: o.id, ready: o.status == 'READY'),
              if (!o.awaitingPayment) _PaymentReceipt(orderId: o.id),
              if (o.awaitingPayment) ...[
                FilledButton(onPressed: () => context.push('/payment/${o.id}'), style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)), child: Text(context.t('payNow'))),
                const SizedBox(height: 8),
                OutlinedButton(onPressed: () => _cancel(o), child: Text(context.t('cancelOrder'))),
              ] else
                OutlinedButton.icon(onPressed: () => _reorder(o), icon: const Icon(Icons.replay), label: Text(context.t('reorder'))),
              const SizedBox(height: 8),
              TextButton.icon(
                onPressed: () => context.push('/support/new?order=${o.id}'),
                icon: const Icon(Icons.support_agent_outlined),
                label: Text(context.t('cat_ORDER')),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _line(BuildContext context, String label, String value, {bool bold = false}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text(label, style: TextStyle(fontWeight: bold ? FontWeight.w700 : null)),
            Text(value, style: TextStyle(fontWeight: bold ? FontWeight.w700 : null, fontSize: bold ? 18 : null)),
          ],
        ),
      );
}

/// The QR the staff scan at handover. The code comes from the server, so it cannot be made or changed in the app.
class _PickupQr extends ConsumerWidget {
  const _PickupQr({required this.orderId, required this.ready});

  final String orderId;
  final bool ready;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final code = ref.watch(pickupCodeProvider(orderId));
    return code.when(
      loading: () => const SizedBox.shrink(),
      error: (_, __) => const SizedBox.shrink(),
      data: (pickup) => Card(
        margin: const EdgeInsets.only(bottom: 16),
        color: ready ? Theme.of(context).colorScheme.primaryContainer : null,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            children: [
              Text(context.t('pickupQrTitle'), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700)),
              const SizedBox(height: 12),
              Container(
                color: Colors.white,
                padding: const EdgeInsets.all(12),
                child: QrImageView(data: pickup.code, size: 220, backgroundColor: Colors.white),
              ),
              const SizedBox(height: 12),
              Text(pickup.orderNumber, style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800)),
              const SizedBox(height: 4),
              Text(context.t(ready ? 'pickupQrReady' : 'pickupQrHint'), textAlign: TextAlign.center),
            ],
          ),
        ),
      ),
    );
  }
}

/// The payment receipt: method, status, transaction id, date and amount of the payment for this order.
class _PaymentReceipt extends ConsumerWidget {
  const _PaymentReceipt({required this.orderId});

  final String orderId;

  String _method(BuildContext context, String method) {
    switch (method) {
      case 'MEMBERSHIP_CARD':
        return context.t('methodCard');
      case 'QR':
        return context.t('methodQr');
      default:
        return humanize(method);
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final payments = ref.watch(orderPaymentsProvider(orderId)).valueOrNull;
    if (payments == null || payments.isEmpty) return const SizedBox.shrink();
    final payment = payments.where((p) => p.succeeded).firstOrNull ?? payments.first;
    final transactionId = payment.providerRef;
    Widget row(String label, Widget value) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 4),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(flex: 4, child: Text(label)),
              Expanded(flex: 6, child: Align(alignment: Alignment.centerRight, child: value)),
            ],
          ),
        );
    return Card(
      margin: const EdgeInsets.only(bottom: 16),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(context.t('paymentReceipt'), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700)),
            const SizedBox(height: 8),
            row(context.t('paymentMethod'), Text(_method(context, payment.method))),
            row(context.t('paymentStatus'), Text(context.t('paymentStatus${payment.status}'))),
            if (payment.createdAt != null) row(context.t('paymentDate'), Text(formatDateTime(payment.createdAt))),
            row(context.t('amountPaid'), Text(money(payment.amount, payment.currency), style: const TextStyle(fontWeight: FontWeight.w700))),
            if (transactionId != null && transactionId.isNotEmpty)
              row(
                context.t('transactionId'),
                Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Flexible(child: SelectableText(transactionId, textAlign: TextAlign.end)),
                    IconButton(
                      tooltip: context.t('copied'),
                      visualDensity: VisualDensity.compact,
                      icon: const Icon(Icons.copy, size: 18),
                      onPressed: () async {
                        await Clipboard.setData(ClipboardData(text: transactionId));
                        if (context.mounted) showSnack(context, context.t('copied'));
                      },
                    ),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _Header extends StatelessWidget {
  const _Header({required this.order});

  final Order order;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final ready = order.status == 'READY';
    return Card(
      color: ready ? scheme.primaryContainer : null,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('${context.t('order')} ${order.orderNumber}', style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800)),
            const SizedBox(height: 4),
            Text(context.t(orderStatusKey(order.status)), style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            if (order.outletName != null) Text(order.outletName!),
            if (order.pickupTime != null) Text('${context.t('pickupTime')}: ${formatDateTime(order.pickupTime)}'),
          ],
        ),
      ),
    );
  }
}

class _Progress extends StatelessWidget {
  const _Progress({required this.order});

  final Order order;

  @override
  Widget build(BuildContext context) {
    if (order.status == 'CANCELLED' || order.status == 'REFUNDED' || order.awaitingPayment) {
      return const SizedBox.shrink();
    }
    final current = orderStepIndex(order.status);
    final scheme = Theme.of(context).colorScheme;
    final times = {for (final t in order.timeline) t.status: t.at};
    return Column(
      children: [
        for (var i = 0; i < orderSteps.length; i++)
          Row(
            children: [
              Column(
                children: [
                  Icon(i <= current ? Icons.check_circle : Icons.radio_button_unchecked, color: i <= current ? scheme.primary : scheme.outline),
                  if (i < orderSteps.length - 1) Container(width: 2, height: 22, color: i < current ? scheme.primary : scheme.outlineVariant),
                ],
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.only(bottom: 22),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(context.t(orderStatusKey(orderSteps[i])), style: TextStyle(fontWeight: i == current ? FontWeight.w700 : null)),
                      Text(formatTime0(times[orderSteps[i]])),
                    ],
                  ),
                ),
              ),
            ],
          ),
      ],
    );
  }

  String formatTime0(DateTime? at) => at == null ? '' : formatTime(at);
}
