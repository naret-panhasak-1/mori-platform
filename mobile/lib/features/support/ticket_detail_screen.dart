import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import 'support_tickets_screen.dart';

/// One support request as a conversation, with a box to reply while it is still open.
class TicketDetailScreen extends ConsumerStatefulWidget {
  const TicketDetailScreen({super.key, required this.ticketId});

  final String ticketId;

  @override
  ConsumerState<TicketDetailScreen> createState() => _TicketDetailScreenState();
}

class _TicketDetailScreenState extends ConsumerState<TicketDetailScreen> {
  final _reply = TextEditingController();
  bool _busy = false;

  @override
  void dispose() {
    _reply.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    final text = _reply.text.trim();
    if (text.isEmpty || _busy) return;
    setState(() => _busy = true);
    try {
      await ref.read(apiServiceProvider).replyToTicket(widget.ticketId, text);
      _reply.clear();
      ref.invalidate(supportTicketProvider(widget.ticketId));
      ref.invalidate(supportTicketsProvider);
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _close() async {
    final ok = await confirm(context, title: context.t('closeRequest'), message: context.t('closeRequestMessage'));
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).closeTicket(widget.ticketId);
      ref.invalidate(supportTicketProvider(widget.ticketId));
      ref.invalidate(supportTicketsProvider);
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final ticket = ref.watch(supportTicketProvider(widget.ticketId));
    final closed = ticket.valueOrNull?.summary.closed ?? false;
    return Scaffold(
      appBar: AppBar(
        title: Text(ticket.valueOrNull?.summary.ticketNumber ?? context.t('myRequests')),
        actions: [
          IconButton(
            tooltip: context.t('retry'),
            icon: const Icon(Icons.refresh),
            onPressed: () => ref.invalidate(supportTicketProvider(widget.ticketId)),
          ),
          if (ticket.hasValue && !closed) IconButton(tooltip: context.t('closeRequest'), icon: const Icon(Icons.check_circle_outline), onPressed: _close),
        ],
      ),
      body: AsyncView<SupportTicket>(
        value: ticket,
        onRetry: () => ref.invalidate(supportTicketProvider(widget.ticketId)),
        builder: (t) => Column(
          children: [
            Expanded(
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  Text(t.summary.subject, style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700)),
                  const SizedBox(height: 4),
                  Wrap(
                    spacing: 8,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      Chip(label: Text(ticketStatusLabel(context, t.summary.status))),
                      Text(context.t('cat_${t.summary.category}')),
                      if (t.summary.orderNumber != null) Text('· ${t.summary.orderNumber}'),
                    ],
                  ),
                  const SizedBox(height: 12),
                  for (final message in t.messages) _Bubble(message: message),
                  if (closed)
                    Padding(
                      padding: const EdgeInsets.only(top: 16),
                      child: Text('${context.t('requestClosed')}. ${context.t('requestClosedHint')}', style: Theme.of(context).textTheme.bodySmall),
                    ),
                ],
              ),
            ),
            if (!closed)
              SafeArea(
                top: false,
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      Expanded(
                        child: TextField(
                          controller: _reply,
                          minLines: 1,
                          maxLines: 5,
                          maxLength: 2000,
                          textCapitalization: TextCapitalization.sentences,
                          decoration: InputDecoration(hintText: context.t('writeReply'), counterText: '', border: const OutlineInputBorder()),
                        ),
                      ),
                      const SizedBox(width: 8),
                      IconButton.filled(
                        tooltip: context.t('send'),
                        onPressed: _busy ? null : _send,
                        icon: _busy ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2.5)) : const Icon(Icons.send),
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _Bubble extends StatelessWidget {
  const _Bubble({required this.message});

  final SupportMessage message;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final staff = message.fromStaff;
    return Align(
      alignment: staff ? Alignment.centerLeft : Alignment.centerRight,
      child: Container(
        margin: const EdgeInsets.symmetric(vertical: 4),
        padding: const EdgeInsets.all(12),
        constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.8),
        decoration: BoxDecoration(
          color: staff ? scheme.surfaceContainerHighest : scheme.primaryContainer,
          borderRadius: BorderRadius.circular(14),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('${context.t(staff ? 'staffLabel' : 'youLabel')} · ${formatDateTime(message.createdAt)}', style: Theme.of(context).textTheme.bodySmall),
            const SizedBox(height: 2),
            Text(message.body),
          ],
        ),
      ),
    );
  }
}
