import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../shared/widgets.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _phone = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _phone.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final phone = normalizeKhPhone(_phone.text);
    if (phone == null) {
      setState(() => _error = context.t('invalidPhone'));
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref.read(authControllerProvider).requestOtp(phone);
      if (!mounted) return;
      context.push('/otp?phone=${Uri.encodeQueryComponent(phone)}');
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final locale = ref.watch(localeProvider);
    return Scaffold(
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            Align(
              alignment: Alignment.centerRight,
              child: SegmentedButton<String>(
                showSelectedIcon: false,
                segments: const [
                  ButtonSegment(value: 'en', label: Text('EN')),
                  ButtonSegment(value: 'km', label: Text('ខ្មែរ')),
                ],
                selected: {locale.languageCode},
                onSelectionChanged: (s) => ref.read(localeProvider.notifier).setLanguage(s.first),
              ),
            ),
            const SizedBox(height: 40),
            Text('MORI', style: Theme.of(context).textTheme.displayMedium?.copyWith(color: scheme.primary, fontWeight: FontWeight.w800)),
            const SizedBox(height: 8),
            Text(context.t('loginTagline'), style: Theme.of(context).textTheme.bodyLarge),
            const SizedBox(height: 32),
            TextField(
              controller: _phone,
              keyboardType: TextInputType.phone,
              autofillHints: const [AutofillHints.telephoneNumberNational],
              decoration: InputDecoration(
                labelText: context.t('phoneNumber'),
                prefixText: '+855 ',
                errorText: _error,
                border: const OutlineInputBorder(),
              ),
              onSubmitted: (_) => _submit(),
            ),
            const SizedBox(height: 16),
            BusyButton(label: context.t('continue'), busy: _busy, onPressed: _submit),
            const SizedBox(height: 16),
            Text(context.t('otpExplain'), style: Theme.of(context).textTheme.bodySmall, textAlign: TextAlign.center),
          ],
        ),
      ),
    );
  }
}
