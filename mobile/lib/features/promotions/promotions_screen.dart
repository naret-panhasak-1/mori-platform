import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/navigation.dart';
import '../../shared/widgets.dart';
import 'promotion_summary.dart';

class PromotionsScreen extends ConsumerWidget {
  const PromotionsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final promotions = ref.watch(promotionsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('promotions'))),
      body: AsyncView<List<Promotion>>(
        value: promotions,
        onRetry: () => ref.invalidate(promotionsProvider),
        builder: (list) {
          if (list.isEmpty) return EmptyState(icon: Icons.local_offer_outlined, message: context.t('noPromotions'));
          return ListView.builder(
            padding: const EdgeInsets.all(16),
            itemCount: list.length,
            itemBuilder: (context, index) {
              final promo = list[index];
              return Card(
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  onTap: () => openRoute(context, '/promotions/${promo.id}'),
                  child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (promo.bannerUrl != null && promo.bannerUrl!.isNotEmpty) RemoteImage(url: promo.bannerUrl, height: 130, width: double.infinity, radius: 0),
                    Padding(
                      padding: const EdgeInsets.all(16),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(child: Text(promo.title, style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700))),
                              Chip(label: Text(promotionSummary(context, promo))),
                            ],
                          ),
                          if (promo.description != null) Text(promo.description!),
                          const SizedBox(height: 8),
                          Wrap(
                            spacing: 8,
                            children: [
                              if (promo.minOrder > 0) Chip(label: Text('${context.t('minOrder')} ${money(promo.minOrder)}')),
                              if (promo.memberOnly) Chip(label: Text(context.t('membersOnly'))),
                              if (promo.endsAt != null) Chip(label: Text('${context.t('until')} ${formatDate(promo.endsAt)}')),
                            ],
                          ),
                          Text(context.t('applyAtCheckout'), style: Theme.of(context).textTheme.bodySmall),
                        ],
                      ),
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
