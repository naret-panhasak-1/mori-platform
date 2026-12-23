import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/navigation.dart';
import '../../shared/widgets.dart';
import 'promotion_summary.dart';

class PromotionDetailScreen extends ConsumerWidget {
  const PromotionDetailScreen({super.key, required this.promotionId});

  final String promotionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final promotion = ref.watch(promotionProvider(promotionId));
    return Scaffold(
      appBar: AppBar(title: Text(context.t('promotionDetails'))),
      body: AsyncView<Promotion>(
        value: promotion,
        onRetry: () => ref.invalidate(promotionProvider(promotionId)),
        builder: (promo) => _Body(promo: promo),
      ),
    );
  }
}

class _Body extends StatelessWidget {
  const _Body({required this.promo});

  final Promotion promo;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final hasBanner = promo.bannerUrl != null && promo.bannerUrl!.isNotEmpty;
    return ListView(
      children: [
        if (hasBanner) RemoteImage(url: promo.bannerUrl, height: 180, width: double.infinity, radius: 0),
        Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(child: Text(promo.title, style: theme.textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700))),
                  const SizedBox(width: 8),
                  Chip(label: Text(promotionSummary(context, promo))),
                ],
              ),
              if (promo.description != null && promo.description!.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(promo.description!),
              ],
              const SizedBox(height: 16),
              _Section(
                title: context.t('validFrom'),
                child: Text('${formatDate(promo.startsAt)} - ${formatDate(promo.endsAt)}'),
              ),
              _Section(
                title: context.t('eligibility'),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(promo.memberOnly ? context.t('membersOnlyDetail') : context.t('everyone')),
                    if (promo.minOrder > 0) Text('${context.t('minOrder')} ${money(promo.minOrder)}'),
                  ],
                ),
              ),
              _Section(
                title: context.t('appliesTo'),
                child: promo.products.isEmpty
                    ? Text(context.t('allDrinks'))
                    : Wrap(
                        spacing: 8,
                        runSpacing: 4,
                        children: [for (final product in promo.products) Chip(label: Text(product.name))],
                      ),
              ),
              _Section(
                title: context.t('availableAtOutlets'),
                child: promo.outlets.isEmpty
                    ? Text(context.t('allOutlets'))
                    : Wrap(
                        spacing: 8,
                        runSpacing: 4,
                        children: [for (final outlet in promo.outlets) Chip(label: Text(outlet.name))],
                      ),
              ),
              Text(context.t('applyAtCheckout'), style: theme.textTheme.bodySmall),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton(
                  onPressed: () => openRoute(context, '/menu'),
                  child: Text(context.t('orderNow')),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title, required this.child});

  final String title;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(title, style: Theme.of(context).textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 4),
          child,
        ],
      ),
    );
  }
}
