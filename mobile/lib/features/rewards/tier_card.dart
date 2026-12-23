import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';

/// Replaces {amount} and {tier} in a translated sentence such as "Spend {amount} more to reach {tier}".
String fillPlaceholders(String template, Map<String, String> values) {
  var result = template;
  values.forEach((key, value) => result = result.replaceAll('{$key}', value));
  return result;
}

/// The customer's membership tier, what it gives, and how far the next one is. Shows nothing when the business has
/// not set up any tier, or while loading or on error (the tier is a bonus, never something to block the screen).
class TierCard extends ConsumerWidget {
  const TierCard({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final standing = ref.watch(tierProvider).valueOrNull;
    if (standing == null || (standing.current == null && standing.next == null)) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final current = standing.current;
    final next = standing.next;
    return Card(
      margin: const EdgeInsets.fromLTRB(16, 0, 16, 8),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.workspace_premium_outlined, color: scheme.primary),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    current == null ? context.t('membershipTier') : '${context.t('yourTier')}: ${current.name}',
                    style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16),
                  ),
                ),
                if (current != null && current.bonusPointsPercent > 0) Chip(label: Text('+${current.bonusPointsPercent}% ${context.t('bonusPoints')}')),
              ],
            ),
            if (current?.benefits != null && current!.benefits!.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: Text(current.benefits!)),
            const SizedBox(height: 10),
            if (next != null) ...[
              LinearProgressIndicator(value: standing.progressToNext, minHeight: 8, borderRadius: BorderRadius.circular(4)),
              const SizedBox(height: 6),
              Text(
                fillPlaceholders(context.t('spendToReach'), {'amount': money(standing.remainingToNext ?? 0), 'tier': next.name}),
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ] else
              Text(context.t('topTier'), style: Theme.of(context).textTheme.bodySmall),
          ],
        ),
      ),
    );
  }
}
