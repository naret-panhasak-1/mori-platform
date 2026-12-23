import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import 'tier_card.dart';

class RewardsScreen extends ConsumerWidget {
  const RewardsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final summary = ref.watch(loyaltySummaryProvider);
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          title: Text(context.t('rewards')),
          bottom: TabBar(tabs: [
            Tab(text: context.t('redeem')),
            Tab(text: context.t('myVouchers')),
            Tab(text: context.t('history')),
          ]),
        ),
        body: Column(
          children: [
            summary.when(
              data: (s) => _Balances(summary: s),
              loading: () => const LinearProgressIndicator(),
              error: (e, _) => ErrorView(message: errorText(e), onRetry: () => ref.invalidate(loyaltySummaryProvider)),
            ),
            const TierCard(),
            const Expanded(
              child: TabBarView(children: [_CatalogTab(), _VouchersTab(), _HistoryTab()]),
            ),
          ],
        ),
      ),
    );
  }
}

class _Balances extends StatelessWidget {
  const _Balances({required this.summary});

  final LoyaltySummary summary;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    Widget stat(String value, String label, String hint) => Expanded(
          child: Column(
            children: [
              Text(value, style: Theme.of(context).textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w800, color: scheme.onPrimaryContainer)),
              Text(label, style: TextStyle(color: scheme.onPrimaryContainer, fontWeight: FontWeight.w600)),
              Text(hint, style: TextStyle(color: scheme.onPrimaryContainer, fontSize: 12), textAlign: TextAlign.center),
            ],
          ),
        );
    return Container(
      margin: const EdgeInsets.all(16),
      padding: const EdgeInsets.symmetric(vertical: 16, horizontal: 8),
      decoration: BoxDecoration(color: scheme.primaryContainer, borderRadius: BorderRadius.circular(16)),
      child: Row(
        children: [
          stat('${summary.points}', context.t('points'), '${summary.redeemPointsPerUnit} = ${money(1)}'),
          stat('${summary.bubbles}', context.t('bubbles'), context.t('bubblesHint')),
        ],
      ),
    );
  }
}

class _CatalogTab extends ConsumerWidget {
  const _CatalogTab();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final catalog = ref.watch(rewardCatalogProvider);
    final bubbles = ref.watch(loyaltySummaryProvider).valueOrNull?.bubbles ?? 0;
    return AsyncView<List<Reward>>(
      value: catalog,
      onRetry: () => ref.invalidate(rewardCatalogProvider),
      builder: (rewards) {
        if (rewards.isEmpty) return EmptyState(icon: Icons.card_giftcard, message: context.t('noRewards'));
        return ListView.separated(
          itemCount: rewards.length,
          separatorBuilder: (_, __) => const Divider(height: 1),
          itemBuilder: (context, index) {
            final reward = rewards[index];
            final affordable = bubbles >= reward.costBubbles;
            return ListTile(
              leading: const Icon(Icons.card_giftcard),
              title: Text(reward.name, style: const TextStyle(fontWeight: FontWeight.w600)),
              subtitle: Text(reward.description ?? '${reward.costBubbles} ${context.t('bubbles')}'),
              trailing: FilledButton(
                onPressed: affordable ? () => _redeem(context, ref, reward) : null,
                child: Text('${reward.costBubbles}'),
              ),
            );
          },
        );
      },
    );
  }

  Future<void> _redeem(BuildContext context, WidgetRef ref, Reward reward) async {
    final ok = await confirm(
      context,
      title: reward.name,
      message: '${context.t('redeemFor')} ${reward.costBubbles} ${context.t('bubbles')}?',
      confirmLabel: context.t('redeem'),
    );
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).redeemReward(reward.id);
      ref.invalidate(loyaltySummaryProvider);
      ref.invalidate(myRewardsProvider);
      ref.invalidate(ledgerProvider('BUBBLES'));
      ref.invalidate(homeProvider);
      if (context.mounted) showSnack(context, context.t('rewardRedeemed'));
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
    }
  }
}

class _VouchersTab extends ConsumerWidget {
  const _VouchersTab();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final vouchers = ref.watch(myRewardsProvider);
    return AsyncView<List<UserReward>>(
      value: vouchers,
      onRetry: () => ref.invalidate(myRewardsProvider),
      builder: (list) {
        if (list.isEmpty) return EmptyState(icon: Icons.confirmation_number_outlined, message: context.t('noVouchers'));
        return ListView.separated(
          itemCount: list.length,
          separatorBuilder: (_, __) => const Divider(height: 1),
          itemBuilder: (context, index) {
            final voucher = list[index];
            return ListTile(
              leading: Icon(Icons.confirmation_number_outlined, color: voucher.usable ? null : Theme.of(context).colorScheme.outline),
              title: Text(voucher.name),
              subtitle: Text(voucher.usable ? '${context.t('validUntil')} ${formatDate(voucher.expiresAt)}' : humanize(voucher.status)),
              trailing: voucher.usable ? Chip(label: Text(context.t('available'))) : null,
            );
          },
        );
      },
    );
  }
}

class _HistoryTab extends ConsumerStatefulWidget {
  const _HistoryTab();

  @override
  ConsumerState<_HistoryTab> createState() => _HistoryTabState();
}

class _HistoryTabState extends ConsumerState<_HistoryTab> {
  String _type = 'POINTS';

  @override
  Widget build(BuildContext context) {
    final ledger = ref.watch(ledgerProvider(_type));
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.all(8),
          child: SegmentedButton<String>(
            segments: [
              ButtonSegment(value: 'POINTS', label: Text(context.t('points'))),
              ButtonSegment(value: 'BUBBLES', label: Text(context.t('bubbles'))),
            ],
            selected: {_type},
            onSelectionChanged: (s) => setState(() => _type = s.first),
          ),
        ),
        Expanded(
          child: AsyncView<List<LedgerEntry>>(
            value: ledger,
            onRetry: () => ref.invalidate(ledgerProvider(_type)),
            builder: (entries) {
              if (entries.isEmpty) return EmptyState(icon: Icons.history, message: context.t('noActivity'));
              return ListView.separated(
                itemCount: entries.length,
                separatorBuilder: (_, __) => const Divider(height: 1),
                itemBuilder: (context, index) {
                  final entry = entries[index];
                  final positive = entry.amount > 0;
                  return ListTile(
                    title: Text(entry.note ?? humanize(entry.type)),
                    subtitle: Text('${humanize(entry.type)} · ${formatDateTime(entry.createdAt)}'),
                    trailing: Text(
                      '${positive ? '+' : ''}${entry.amount}',
                      style: TextStyle(fontWeight: FontWeight.w700, color: positive ? Colors.green : Theme.of(context).colorScheme.error),
                    ),
                  );
                },
              );
            },
          ),
        ),
      ],
    );
  }
}
