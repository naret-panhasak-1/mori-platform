import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/config.dart';
import '../../core/data_providers.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});

  Future<void> _changeLanguage(BuildContext context, WidgetRef ref, String code) async {
    await ref.read(localeProvider.notifier).setLanguage(code);
    try {
      await ref.read(apiServiceProvider).updateProfile({'preferredLanguage': code});
    } catch (_) {
      // The language is already applied on this device; syncing it is best effort.
    }
  }

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final ok = await confirm(context, title: context.t('logout'), message: context.t('logoutMessage'));
    if (ok) await ref.read(authControllerProvider).logout();
  }

  Future<void> _deleteAccount(BuildContext context, WidgetRef ref) async {
    final ok = await confirm(
      context,
      title: context.t('deleteAccount'),
      message: context.t('deleteAccountMessage'),
      confirmLabel: context.t('delete'),
      danger: true,
    );
    if (!ok) return;
    try {
      await ref.read(apiServiceProvider).deleteAccount();
      await ref.read(authControllerProvider).signOutLocally();
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(profileProvider);
    final locale = ref.watch(localeProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('profile'))),
      body: AsyncView<AuthUser>(
        value: profile,
        onRetry: () => ref.invalidate(profileProvider),
        builder: (user) => ListView(
          children: [
            ListTile(
              leading: const CircleAvatar(radius: 26, child: Icon(Icons.person_outline)),
              title: Text(user.fullName == null || user.fullName!.isEmpty ? context.t('welcome') : user.fullName!, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 18)),
              subtitle: Text(user.phone ?? user.email ?? ''),
              trailing: IconButton(icon: const Icon(Icons.edit_outlined), onPressed: () => context.push('/profile/edit')),
            ),
            const Divider(),
            ListTile(leading: const Icon(Icons.credit_card_outlined), title: Text(context.t('cards')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/cards')),
            ListTile(leading: const Icon(Icons.favorite_border), title: Text(context.t('favorites')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/favorites')),
            ListTile(leading: const Icon(Icons.bookmark_border), title: Text(context.t('savedDrinks')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/saved-drinks')),
            ListTile(leading: const Icon(Icons.confirmation_number_outlined), title: Text(context.t('coupons')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/coupons')),
            ListTile(leading: const Icon(Icons.local_offer_outlined), title: Text(context.t('promotions')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/promotions')),
            ListTile(leading: const Icon(Icons.storefront_outlined), title: Text(context.t('outlets')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/outlets')),
            ListTile(leading: const Icon(Icons.notifications_none), title: Text(context.t('notifications')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/notifications')),
            ListTile(leading: const Icon(Icons.support_agent_outlined), title: Text(context.t('helpAndSupport')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/support')),
            ListTile(leading: const Icon(Icons.devices_outlined), title: Text(context.t('sessions')), trailing: const Icon(Icons.chevron_right), onTap: () => context.push('/sessions')),
            ListTile(
              leading: const Icon(Icons.language),
              title: Text(context.t('language')),
              trailing: SegmentedButton<String>(
                showSelectedIcon: false,
                segments: const [
                  ButtonSegment(value: 'en', label: Text('EN')),
                  ButtonSegment(value: 'km', label: Text('ខ្មែរ')),
                ],
                selected: {locale.languageCode},
                onSelectionChanged: (s) => _changeLanguage(context, ref, s.first),
              ),
            ),
            const Divider(),
            ListTile(leading: const Icon(Icons.logout), title: Text(context.t('logout')), onTap: () => _logout(context, ref)),
            ListTile(
              leading: Icon(Icons.delete_outline, color: Theme.of(context).colorScheme.error),
              title: Text(context.t('deleteAccount'), style: TextStyle(color: Theme.of(context).colorScheme.error)),
              onTap: () => _deleteAccount(context, ref),
            ),
            Padding(
              padding: const EdgeInsets.all(16),
              child: Center(child: Text('MORI ${AppEnv.appVersion}', style: Theme.of(context).textTheme.bodySmall)),
            ),
          ],
        ),
      ),
    );
  }
}
