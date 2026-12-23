import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// Help and support: how to reach MORI, the customer's requests, and the FAQ.
class HelpScreen extends ConsumerWidget {
  const HelpScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final faq = ref.watch(faqProvider);
    final contact = ref.watch(supportContactProvider).valueOrNull;
    return Scaffold(
      appBar: AppBar(title: Text(context.t('helpAndSupport'))),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Row(
            children: [
              Expanded(
                child: FilledButton.icon(
                  onPressed: () => context.push('/support/new'),
                  icon: const Icon(Icons.edit_outlined),
                  label: Text(context.t('newRequest')),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: () => context.push('/support/tickets'),
                  icon: const Icon(Icons.forum_outlined),
                  label: Text(context.t('myRequests')),
                ),
              ),
            ],
          ),
          if (contact != null && !contact.isEmpty) ...[
            const SizedBox(height: 16),
            _ContactCard(contact: contact),
          ],
          const SizedBox(height: 16),
          SectionTitle(context.t('faq')),
          faq.when(
            loading: () => const Padding(padding: EdgeInsets.all(24), child: Center(child: CircularProgressIndicator())),
            error: (e, _) => ErrorView(message: errorText(e), onRetry: () => ref.invalidate(faqProvider)),
            data: (items) {
              if (items.isEmpty) return Padding(padding: const EdgeInsets.all(16), child: Text(context.t('noFaq')));
              return Column(
                children: [
                  for (final item in items)
                    Card(
                      child: ExpansionTile(
                        title: Text(item.question, style: const TextStyle(fontWeight: FontWeight.w600)),
                        childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                        expandedCrossAxisAlignment: CrossAxisAlignment.start,
                        children: [Text(item.answer)],
                      ),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}

class _ContactCard extends StatelessWidget {
  const _ContactCard({required this.contact});

  final SupportContact contact;

  @override
  Widget build(BuildContext context) {
    Widget row(IconData icon, String label, String value) => value.isEmpty
        ? const SizedBox.shrink()
        : Padding(
            padding: const EdgeInsets.symmetric(vertical: 4),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(icon, size: 20),
                const SizedBox(width: 12),
                Expanded(child: Text('$label: $value')),
              ],
            ),
          );
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(context.t('contactDetails'), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
            const SizedBox(height: 4),
            row(Icons.phone_outlined, context.t('supportPhone'), contact.phone),
            row(Icons.email_outlined, context.t('supportEmail'), contact.email),
            row(Icons.schedule_outlined, context.t('supportHours'), contact.hours),
          ],
        ),
      ),
    );
  }
}
