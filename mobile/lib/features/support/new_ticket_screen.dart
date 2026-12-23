import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// Send a new support request: pick what it is about, optionally link an order, and describe the problem.
class NewTicketScreen extends ConsumerStatefulWidget {
  const NewTicketScreen({super.key, this.orderId});

  /// Pre-selects an order, for example when opened from an order's "report a problem" action.
  final String? orderId;

  @override
  ConsumerState<NewTicketScreen> createState() => _NewTicketScreenState();
}

class _NewTicketScreenState extends ConsumerState<NewTicketScreen> {
  final _formKey = GlobalKey<FormState>();
  final _subject = TextEditingController();
  final _message = TextEditingController();
  late String _category = widget.orderId == null ? supportCategories.last : supportCategories.first;
  String? _orderId;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _orderId = widget.orderId;
  }

  @override
  void dispose() {
    _subject.dispose();
    _message.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    setState(() => _busy = true);
    try {
      final ticket = await ref.read(apiServiceProvider).createSupportTicket(
            category: _category,
            subject: _subject.text,
            message: _message.text,
            orderId: _orderId,
          );
      ref.invalidate(supportTicketsProvider);
      if (!mounted) return;
      showSnack(context, context.t('requestSent'));
      context.pushReplacement('/support/tickets/${ticket.summary.id}');
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final orders = ref.watch(ordersProvider).valueOrNull ?? const <OrderSummary>[];
    return Scaffold(
      appBar: AppBar(title: Text(context.t('newRequest'))),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            DropdownButtonFormField<String>(
              value: _category,
              decoration: InputDecoration(labelText: context.t('category'), border: const OutlineInputBorder()),
              isExpanded: true,
              items: [
                for (final c in supportCategories) DropdownMenuItem(value: c, child: Text(context.t('cat_$c'))),
              ],
              onChanged: (v) => setState(() => _category = v ?? _category),
            ),
            const SizedBox(height: 16),
            if (orders.isNotEmpty) ...[
              DropdownButtonFormField<String?>(
                value: orders.any((o) => o.id == _orderId) ? _orderId : null,
                decoration: InputDecoration(labelText: context.t('relatedOrder'), border: const OutlineInputBorder()),
                isExpanded: true,
                items: [
                  DropdownMenuItem<String?>(value: null, child: Text(context.t('noRelatedOrder'))),
                  for (final o in orders) DropdownMenuItem<String?>(value: o.id, child: Text(o.orderNumber)),
                ],
                onChanged: (v) => setState(() => _orderId = v),
              ),
              const SizedBox(height: 16),
            ],
            TextFormField(
              controller: _subject,
              maxLength: 150,
              textCapitalization: TextCapitalization.sentences,
              decoration: InputDecoration(labelText: context.t('subject'), border: const OutlineInputBorder()),
              validator: (v) => (v == null || v.trim().isEmpty) ? context.t('subjectRequired') : null,
            ),
            const SizedBox(height: 8),
            TextFormField(
              controller: _message,
              maxLength: 2000,
              minLines: 5,
              maxLines: 10,
              textCapitalization: TextCapitalization.sentences,
              decoration: InputDecoration(labelText: context.t('message'), alignLabelWithHint: true, border: const OutlineInputBorder()),
              validator: (v) => (v == null || v.trim().isEmpty) ? context.t('messageRequired') : null,
            ),
            const SizedBox(height: 16),
            BusyButton(label: context.t('sendRequest'), busy: _busy, icon: Icons.send, onPressed: _submit),
          ],
        ),
      ),
    );
  }
}
