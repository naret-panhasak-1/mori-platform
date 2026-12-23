import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';
import 'outlets_map.dart';

/// Outlet list with distance. When opened with `?select=1` tapping an outlet chooses it and returns it.
class OutletsScreen extends ConsumerStatefulWidget {
  const OutletsScreen({super.key, this.selecting = false});

  final bool selecting;

  @override
  ConsumerState<OutletsScreen> createState() => _OutletsScreenState();
}

class _OutletsScreenState extends ConsumerState<OutletsScreen> {
  bool _showMap = false;
  bool get selecting => widget.selecting;

  Future<void> _choose(Outlet outlet) async {
    await ref.read(selectedOutletProvider.notifier).select(outlet);
    ref.invalidate(menuProvider);
    ref.invalidate(homeProvider);
    if (mounted) context.pop(outlet);
  }

  Future<void> _directions(Outlet outlet) async {
    final uri = Uri.parse('https://www.google.com/maps/search/?api=1&query=${outlet.latitude},${outlet.longitude}');
    await launchUrl(uri, mode: LaunchMode.externalApplication);
  }

  Future<void> _call(Outlet outlet) async {
    final phone = outlet.phone;
    if (phone == null || phone.isEmpty) return;
    await launchUrl(Uri(scheme: 'tel', path: phone));
  }

  @override
  Widget build(BuildContext context) {
    final outlets = ref.watch(outletsProvider);
    final selected = ref.watch(selectedOutletProvider);
    return Scaffold(
      appBar: AppBar(
        title: Text(selecting ? context.t('chooseOutlet') : context.t('outlets')),
        actions: [
          TextButton.icon(
            onPressed: () => setState(() => _showMap = !_showMap),
            icon: Icon(_showMap ? Icons.list : Icons.map_outlined),
            label: Text(_showMap ? context.t('showList') : context.t('showMap')),
          ),
        ],
      ),
      body: AsyncView<List<Outlet>>(
        value: outlets,
        onRetry: () => ref.invalidate(outletsProvider),
        builder: (list) {
          if (list.isEmpty) return EmptyState(icon: Icons.storefront_outlined, message: context.t('noOutlets'));
          if (_showMap) {
            return OutletsMap(
              outlets: list,
              selectedId: selected?.id,
              selecting: selecting,
              onDirections: _directions,
              onChoose: _choose,
            );
          }
          return ListView.separated(
            itemCount: list.length,
            separatorBuilder: (_, __) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final outlet = list[index];
              return ListTile(
                isThreeLine: true,
                leading: Icon(selected?.id == outlet.id ? Icons.check_circle : Icons.storefront_outlined),
                title: Text(outlet.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text([
                  outlet.address,
                  if (outlet.hoursText.isNotEmpty) outlet.hoursText,
                  [
                    if (outlet.pickupEnabled) context.t('pickup'),
                    if (outlet.selfOrderEnabled) context.t('selfOrder'),
                  ].join(' · '),
                ].join('\n')),
                trailing: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: [
                    if (outlet.distanceKm != null) Text(distanceLabel(outlet.distanceKm), style: const TextStyle(fontWeight: FontWeight.w600)),
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        if (outlet.phone != null && outlet.phone!.isNotEmpty)
                          InkWell(onTap: () => _call(outlet), child: const Padding(padding: EdgeInsets.all(4), child: Icon(Icons.call_outlined, size: 20))),
                        InkWell(onTap: () => _directions(outlet), child: const Padding(padding: EdgeInsets.all(4), child: Icon(Icons.directions_outlined, size: 20))),
                      ],
                    ),
                  ],
                ),
                onTap: () {
                  if (selecting) _choose(outlet);
                },
              );
            },
          );
        },
      ),
    );
  }
}
