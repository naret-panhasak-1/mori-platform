import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

IconData notificationIcon(String category) {
  switch (category) {
    case 'ORDER':
      return Icons.local_cafe_outlined;
    case 'PAYMENT':
      return Icons.payments_outlined;
    case 'LOYALTY':
      return Icons.card_giftcard;
    case 'PROMOTION':
      return Icons.local_offer_outlined;
    case 'MEMBERSHIP':
      return Icons.credit_card;
    default:
      return Icons.notifications_none;
  }
}

class NotificationsScreen extends ConsumerWidget {
  const NotificationsScreen({super.key});

  Future<void> _open(BuildContext context, WidgetRef ref, AppNotification n) async {
    if (!n.read) {
      try {
        await ref.read(apiServiceProvider).markNotificationRead(n.id);
        ref.invalidate(notificationsProvider);
        ref.invalidate(homeProvider);
      } catch (_) {
        // Opening the target matters more than the read flag.
      }
    }
    if (context.mounted) context.push('/notifications/detail', extra: n);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final notifications = ref.watch(notificationsProvider);
    return Scaffold(
      appBar: AppBar(
        title: Text(context.t('notifications')),
        actions: [
          TextButton(
            onPressed: () async {
              try {
                await ref.read(apiServiceProvider).markAllNotificationsRead();
                ref.invalidate(notificationsProvider);
                ref.invalidate(homeProvider);
              } catch (e) {
                if (context.mounted) showSnack(context, errorText(e), error: true);
              }
            },
            child: Text(context.t('markAllRead')),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          ref.invalidate(notificationsProvider);
          await ref.read(notificationsProvider.future);
        },
        child: AsyncView<List<AppNotification>>(
          value: notifications,
          onRetry: () => ref.invalidate(notificationsProvider),
          builder: (list) {
            if (list.isEmpty) {
              return ListView(children: [SizedBox(height: 400, child: EmptyState(icon: Icons.notifications_none, message: context.t('noNotifications')))]);
            }
            return ListView.separated(
              physics: const AlwaysScrollableScrollPhysics(),
              itemCount: list.length,
              separatorBuilder: (_, __) => const Divider(height: 1),
              itemBuilder: (context, index) {
                final n = list[index];
                return ListTile(
                  leading: Icon(notificationIcon(n.category)),
                  title: Text(n.title, style: TextStyle(fontWeight: n.read ? FontWeight.w400 : FontWeight.w700)),
                  subtitle: Text('${n.body}\n${formatDateTime(n.createdAt)}'),
                  isThreeLine: true,
                  trailing: n.read ? null : const Icon(Icons.circle, size: 10, color: Colors.redAccent),
                  onTap: () => _open(context, ref, n),
                );
              },
            );
          },
        ),
      ),
    );
  }
}
