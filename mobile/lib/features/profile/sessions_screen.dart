import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

/// Devices signed in to this account. Ending a session signs that device out.
class SessionsScreen extends ConsumerWidget {
  const SessionsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final sessions = ref.watch(sessionsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('sessions'))),
      body: AsyncView<List<DeviceSession>>(
        value: sessions,
        onRetry: () => ref.invalidate(sessionsProvider),
        builder: (list) {
          if (list.isEmpty) return EmptyState(icon: Icons.devices_outlined, message: context.t('noSessions'));
          return ListView.separated(
            itemCount: list.length,
            separatorBuilder: (_, __) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final session = list[index];
              return ListTile(
                leading: const Icon(Icons.smartphone),
                title: Text(session.deviceName),
                subtitle: Text('${context.t('signedInOn')} ${formatDateTime(session.createdAt)}'),
                trailing: TextButton(
                  onPressed: () async {
                    final ok = await confirm(context, title: context.t('endSession'), message: context.t('endSessionMessage'), danger: true);
                    if (!ok) return;
                    try {
                      await ref.read(apiServiceProvider).revokeSession(session.id);
                      ref.invalidate(sessionsProvider);
                    } catch (e) {
                      if (context.mounted) showSnack(context, errorText(e), error: true);
                    }
                  },
                  child: Text(context.t('endSession')),
                ),
              );
            },
          );
        },
      ),
    );
  }
}
