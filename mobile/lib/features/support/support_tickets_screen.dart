import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// Label of a ticket status in the customer's language.
String ticketStatusLabel(BuildContext context, String status) => context.t('ticket$status');

/// The customer's support requests, most recently active first.
class SupportTicketsScreen extends ConsumerWidget {
  const SupportTicketsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final tickets = ref.watch(supportTicketsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('myRequests'))),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => context.push('/support/new'),
        icon: const Icon(Icons.edit_outlined),
        label: Text(context.t('newRequest')),
      ),
      body: AsyncView<List<SupportTicketSummary>>(
        value: tickets,
        onRetry: () => ref.invalidate(supportTicketsProvider),
        builder: (list) {
          if (list.isEmpty) {
            return EmptyState(icon: Icons.forum_outlined, message: '${context.t('noRequests')}\n${context.t('noRequestsHint')}');
          }
          return RefreshIndicator(
            onRefresh: () async {
            ref.invalidate(supportTicketsProvider);
            await ref.read(supportTicketsProvider.future);
          },
            child: ListView.builder(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 96),
              itemCount: list.length,
              itemBuilder: (context, index) {
                final t = list[index];
                return Card(
                  child: ListTile(
                    title: Text(t.subject, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.w700)),
                    subtitle: Text('${t.ticketNumber} · ${context.t('cat_${t.category}')} · ${formatDateTime(t.updatedAt)}'),
                    trailing: Chip(label: Text(ticketStatusLabel(context, t.status))),
                    onTap: () => context.push('/support/tickets/${t.id}'),
                  ),
                );
              },
            ),
          );
        },
      ),
    );
  }
}
