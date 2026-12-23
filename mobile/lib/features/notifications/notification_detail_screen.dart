import 'package:flutter/material.dart';

import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/navigation.dart';
import 'notifications_screen.dart';

/// The full text of one inbox message, with a button to the screen it refers to (order, rewards, promotion...).
class NotificationDetailScreen extends StatelessWidget {
  const NotificationDetailScreen({super.key, required this.notification});

  final AppNotification notification;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final route = routeForDeepLink(notification.deepLink);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('notificationDetails'))),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Row(
            children: [
              Icon(notificationIcon(notification.category), color: theme.colorScheme.primary),
              const SizedBox(width: 8),
              Text(humanize(notification.category), style: theme.textTheme.labelLarge),
            ],
          ),
          const SizedBox(height: 12),
          Text(notification.title, style: theme.textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 4),
          Text(
            '${context.t('receivedAt')} ${formatDateTime(notification.createdAt)}',
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 16),
          SelectableText(notification.body, style: theme.textTheme.bodyLarge),
          if (route != null) ...[
            const SizedBox(height: 24),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () => openRoute(context, route),
                child: Text(context.t('openRelated')),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
