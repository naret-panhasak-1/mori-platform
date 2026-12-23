import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

class CardsScreen extends ConsumerWidget {
  const CardsScreen({super.key});

  Future<void> _link(BuildContext context, WidgetRef ref) async {
    final number = TextEditingController();
    final pin = TextEditingController();
    final submitted = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(ctx.t('linkCard')),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: number,
              keyboardType: TextInputType.number,
              inputFormatters: [FilteringTextInputFormatter.allow(RegExp(r'[0-9 ]'))],
              decoration: InputDecoration(labelText: ctx.t('cardNumber'), border: const OutlineInputBorder()),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: pin,
              keyboardType: TextInputType.number,
              obscureText: true,
              maxLength: 6,
              inputFormatters: [FilteringTextInputFormatter.digitsOnly],
              decoration: InputDecoration(labelText: ctx.t('pin'), border: const OutlineInputBorder()),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.of(ctx).pop(false), child: Text(ctx.t('cancel'))),
          FilledButton(onPressed: () => Navigator.of(ctx).pop(true), child: Text(ctx.t('linkCard'))),
        ],
      ),
    );
    final numberText = number.text;
    final pinText = pin.text;
    number.dispose();
    pin.dispose();
    if (submitted != true) return;
    try {
      await ref.read(apiServiceProvider).linkCard(numberText, pinText);
      ref.invalidate(cardsProvider);
      ref.invalidate(homeProvider);
      if (context.mounted) showSnack(context, context.t('cardLinked'));
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
    }
  }

  Future<void> _history(BuildContext context, MemberCard card) async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (ctx) => _TransactionsSheet(card: card),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final cards = ref.watch(cardsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('cards'))),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _link(context, ref),
        icon: const Icon(Icons.add_card),
        label: Text(context.t('linkCard')),
      ),
      body: AsyncView<List<MemberCard>>(
        value: cards,
        onRetry: () => ref.invalidate(cardsProvider),
        builder: (list) {
          if (list.isEmpty) return EmptyState(icon: Icons.credit_card_outlined, message: context.t('noCardsLinked'));
          return ListView.builder(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 96),
            itemCount: list.length,
            itemBuilder: (context, index) {
              final card = list[index];
              return Card(
                child: ListTile(
                  leading: const Icon(Icons.credit_card),
                  title: Text('•••• ${card.last4}', style: const TextStyle(fontWeight: FontWeight.w700)),
                  subtitle: Text('${money(card.balance)}${card.active ? '' : ' · ${humanize(card.status)}'}'),
                  trailing: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (card.defaultCard) Chip(label: Text(context.t('defaultCard'))),
                      PopupMenuButton<String>(
                        onSelected: (action) async {
                          final api = ref.read(apiServiceProvider);
                          try {
                            if (action == 'default') {
                              await api.setDefaultCard(card.id);
                            } else if (action == 'history') {
                              await _history(context, card);
                              return;
                            } else if (action == 'unlink') {
                              final ok = await confirm(context, title: context.t('unlinkCard'), message: context.t('unlinkCardMessage'), danger: true);
                              if (!ok) return;
                              await api.unlinkCard(card.id);
                            }
                            ref.invalidate(cardsProvider);
                            ref.invalidate(homeProvider);
                          } catch (e) {
                            if (context.mounted) showSnack(context, errorText(e), error: true);
                          }
                        },
                        itemBuilder: (ctx) => [
                          if (!card.defaultCard) PopupMenuItem(value: 'default', child: Text(ctx.t('makeDefault'))),
                          PopupMenuItem(value: 'history', child: Text(ctx.t('history'))),
                          PopupMenuItem(value: 'unlink', child: Text(ctx.t('unlinkCard'))),
                        ],
                      ),
                    ],
                  ),
                ),
              );
            },
          );
        },
      ),
    );
  }
}

class _TransactionsSheet extends ConsumerWidget {
  const _TransactionsSheet({required this.card});

  final MemberCard card;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final transactions = ref.watch(cardTransactionsProvider(card.id));
    return SizedBox(
      height: MediaQuery.of(context).size.height * 0.6,
      child: Column(
        children: [
          Text('•••• ${card.last4}', style: Theme.of(context).textTheme.titleLarge),
          const SizedBox(height: 8),
          Expanded(
            child: AsyncView<List<CardTransaction>>(
              value: transactions,
              onRetry: () => ref.invalidate(cardTransactionsProvider(card.id)),
              builder: (list) {
                if (list.isEmpty) return EmptyState(icon: Icons.history, message: context.t('noActivity'));
                return ListView.separated(
                  itemCount: list.length,
                  separatorBuilder: (_, __) => const Divider(height: 1),
                  itemBuilder: (context, index) {
                    final tx = list[index];
                    return ListTile(
                      title: Text(tx.note ?? humanize(tx.type)),
                      subtitle: Text('${humanize(tx.type)} · ${formatDateTime(tx.createdAt)}'),
                      trailing: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          Text('${tx.amount > 0 ? '+' : ''}${money(tx.amount)}', style: TextStyle(fontWeight: FontWeight.w700, color: tx.amount > 0 ? Colors.green : null)),
                          Text(money(tx.balanceAfter), style: Theme.of(context).textTheme.bodySmall),
                        ],
                      ),
                    );
                  },
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
