import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:uuid/uuid.dart';

import '../../core/config.dart';
import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

const _methodCard = 'MEMBERSHIP_CARD';
const _methodQr = 'QR';

/// Pays an order with a MORI card (instant) or a QR payment (confirmed by the payment gateway, never by this app).
/// The screen only watches the order; the order becomes PAID when the backend has verified the payment.
class PaymentScreen extends ConsumerStatefulWidget {
  const PaymentScreen({super.key, required this.orderId});

  final String orderId;

  @override
  ConsumerState<PaymentScreen> createState() => _PaymentScreenState();
}

class _PaymentScreenState extends ConsumerState<PaymentScreen> {
  String _method = _methodQr;
  String? _cardId;
  Payment? _payment;
  Payment? _failedPayment;
  bool _busy = false;
  bool _leaving = false;
  Timer? _poll;
  final Map<String, String> _keys = {};

  @override
  void dispose() {
    _poll?.cancel();
    super.dispose();
  }

  String _keyFor(String method) => _keys.putIfAbsent(method, () => const Uuid().v4());

  void _startPolling() {
    _poll?.cancel();
    _poll = Timer.periodic(const Duration(seconds: 3), (_) {
      ref.invalidate(orderProvider(widget.orderId));
      _checkPayment();
    });
  }

  /// Watches the payment itself so a payment the gateway rejected shows an error instead of waiting forever.
  Future<void> _checkPayment() async {
    final current = _payment;
    if (current == null || _leaving) return;
    try {
      final latest = await ref.read(apiServiceProvider).payment(current.id);
      if (!mounted || _payment?.id != current.id) return;
      if (latest.failed) {
        _poll?.cancel();
        setState(() => _failedPayment = latest);
      }
    } catch (_) {
      // A network blip is not a failed payment: the next tick checks again.
    }
  }

  /// Back to choosing a method after a failed payment. The next attempt uses a fresh idempotency key.
  void _tryAgain() {
    _poll?.cancel();
    setState(() {
      _failedPayment = null;
      _payment = null;
    });
  }

  /// Leaves the QR screen without cancelling the order, so the customer can pick a different method.
  void _changeMethod() => setState(() => _payment = null);

  void _finish() {
    if (_leaving || !mounted) return;
    _leaving = true;
    _poll?.cancel();
    ref.invalidate(ordersProvider);
    ref.invalidate(homeProvider);
    ref.invalidate(loyaltySummaryProvider);
    context.pushReplacement('/orders/${widget.orderId}');
  }

  Future<void> _pay(Order order, {String? cardId}) async {
    final method = _method;
    setState(() => _busy = true);
    try {
      final payment = await ref.read(apiServiceProvider).initiatePayment(
            orderId: order.id,
            method: method,
            idempotencyKey: _keyFor(method),
            cardId: method == _methodCard ? cardId : null,
          );
      // The server answered, so this attempt is settled. The next tap must be a new attempt with a new key,
      // otherwise the server would hand back this same (possibly failed or cancelled) payment.
      _keys.remove(method);
      if (!mounted) return;
      if (payment.status == 'SUCCESS') {
        ref.invalidate(cardsProvider);
        _finish();
        return;
      }
      if (payment.failed) {
        setState(() => _failedPayment = payment);
        return;
      }
      setState(() => _payment = payment);
      _startPolling();
    } catch (e) {
      // No answer (for example a network error): keep the key so tapping Pay again cannot charge twice.
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _simulate(Payment payment, {bool success = true}) async {
    try {
      await ref.read(apiServiceProvider).simulatePayment(payment.id, success: success);
      ref.invalidate(orderProvider(widget.orderId));
      if (!success) _checkPayment();
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  Future<void> _cancel(Order order) async {
    final ok = await confirm(context, title: context.t('cancelOrder'), message: context.t('cancelOrderMessage'), danger: true);
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).cancelOrder(order.id);
      ref.invalidate(ordersProvider);
      if (mounted) context.go('/orders');
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<AsyncValue<Order>>(orderProvider(widget.orderId), (previous, next) {
      final order = next.valueOrNull;
      if (order != null && !order.awaitingPayment) _finish();
    });
    final orderValue = ref.watch(orderProvider(widget.orderId));
    final cards = (ref.watch(cardsProvider).valueOrNull ?? const <MemberCard>[]).where((c) => c.active).toList();
    return Scaffold(
      appBar: AppBar(title: Text(context.t('payment'))),
      body: AsyncView<Order>(
        value: orderValue,
        onRetry: () => ref.invalidate(orderProvider(widget.orderId)),
        builder: (order) {
          if (_failedPayment != null) return _failedView(order);
          final payment = _payment;
          if (payment != null && payment.method == _methodQr) return _qrView(order, payment);
          final selectedCard = cards.where((c) => c.id == _cardId).firstOrNull ?? cards.where((c) => c.defaultCard).firstOrNull ?? cards.firstOrNull;
          final cardCovers = selectedCard != null && selectedCard.balance >= order.total;
          final canPay = _method == _methodQr || (selectedCard != null && cardCovers);
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Card(
                child: ListTile(
                  title: Text('${context.t('order')} ${order.orderNumber}'),
                  subtitle: Text(order.outletName ?? ''),
                  trailing: Text(money(order.total, order.currency), style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 18)),
                ),
              ),
              const SizedBox(height: 8),
              RadioListTile<String>(
                value: _methodQr,
                groupValue: _method,
                onChanged: (v) => setState(() => _method = v!),
                title: Text(context.t('payByQr')),
                subtitle: Text(context.t('payByQrHint')),
              ),
              RadioListTile<String>(
                value: _methodCard,
                groupValue: _method,
                onChanged: cards.isEmpty ? null : (v) => setState(() => _method = v!),
                title: Text(context.t('payWithCard')),
                subtitle: Text(cards.isEmpty ? context.t('noCardsLinked') : context.t('payWithCardHint')),
              ),
              if (_method == _methodCard && cards.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
                  child: DropdownButtonFormField<String>(
                    value: selectedCard?.id,
                    decoration: InputDecoration(labelText: context.t('card'), border: const OutlineInputBorder()),
                    items: [
                      for (final card in cards) DropdownMenuItem(value: card.id, child: Text('•••• ${card.last4} · ${money(card.balance)}')),
                    ],
                    onChanged: (id) => setState(() => _cardId = id),
                  ),
                ),
              if (_method == _methodCard && selectedCard != null && !cardCovers)
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                  child: Text(context.t('cardBalanceTooLow'), style: TextStyle(color: Theme.of(context).colorScheme.error)),
                ),
              const SizedBox(height: 16),
              BusyButton(
                busy: _busy,
                label: '${context.t('pay')} ${money(order.total, order.currency)}',
                onPressed: canPay ? () => _pay(order, cardId: selectedCard?.id) : null,
              ),
              const SizedBox(height: 8),
              TextButton(onPressed: () => _cancel(order), child: Text(context.t('cancelOrder'))),
            ],
          );
        },
      ),
    );
  }

  Widget _qrView(Order order, Payment payment) {
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        Text(context.t('scanToPay'), textAlign: TextAlign.center, style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 16),
        Center(
          child: Container(
            color: Colors.white,
            padding: const EdgeInsets.all(12),
            child: QrImageView(data: payment.qrPayload ?? payment.id, size: 240),
          ),
        ),
        const SizedBox(height: 16),
        Text(money(order.total, order.currency), textAlign: TextAlign.center, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800)),
        const SizedBox(height: 16),
        Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)),
            const SizedBox(width: 12),
            Text(context.t('waitingForPayment')),
          ],
        ),
        if (AppEnv.devTools) ...[
          const SizedBox(height: 24),
          OutlinedButton.icon(
            onPressed: () => _simulate(payment),
            icon: const Icon(Icons.bug_report_outlined),
            label: const Text('Simulate successful payment (dev)'),
          ),
          OutlinedButton.icon(
            onPressed: () => _simulate(payment, success: false),
            icon: const Icon(Icons.error_outline),
            label: const Text('Simulate failed payment (dev)'),
          ),
        ],
        const SizedBox(height: 16),
        TextButton(onPressed: _changeMethod, child: Text(context.t('changeMethod'))),
        TextButton(onPressed: () => _cancel(order), child: Text(context.t('cancelOrder'))),
      ],
    );
  }

  Widget _failedView(Order order) {
    final scheme = Theme.of(context).colorScheme;
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        const SizedBox(height: 24),
        Icon(Icons.error_outline, size: 64, color: scheme.error),
        const SizedBox(height: 16),
        Text(context.t('paymentFailed'), textAlign: TextAlign.center, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800)),
        const SizedBox(height: 8),
        Text(context.t('paymentFailedMessage'), textAlign: TextAlign.center),
        const SizedBox(height: 8),
        Text('${context.t('order')} ${order.orderNumber} · ${money(order.total, order.currency)}', textAlign: TextAlign.center),
        const SizedBox(height: 24),
        FilledButton(
          onPressed: _tryAgain,
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
          child: Text(context.t('retry')),
        ),
        const SizedBox(height: 8),
        TextButton(onPressed: () => _cancel(order), child: Text(context.t('cancelOrder'))),
      ],
    );
  }
}
