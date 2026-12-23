import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/data_providers.dart';
import '../../core/format.dart';
import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';
import '../../shared/widgets.dart';

class EditProfileScreen extends ConsumerWidget {
  const EditProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(profileProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t('editProfile'))),
      body: AsyncView<AuthUser>(
        value: profile,
        onRetry: () => ref.invalidate(profileProvider),
        builder: (user) => _EditForm(user: user),
      ),
    );
  }
}

class _EditForm extends ConsumerStatefulWidget {
  const _EditForm({required this.user});

  final AuthUser user;

  @override
  ConsumerState<_EditForm> createState() => _EditFormState();
}

class _EditFormState extends ConsumerState<_EditForm> {
  late final TextEditingController _name = TextEditingController(text: widget.user.fullName ?? '');
  late final TextEditingController _email = TextEditingController(text: widget.user.email ?? '');
  DateTime? _birthday;
  String? _gender;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _birthday = widget.user.dateOfBirth;
    _gender = widget.user.gender;
  }

  @override
  void dispose() {
    _name.dispose();
    _email.dispose();
    super.dispose();
  }

  Future<void> _pickBirthday() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: _birthday ?? DateTime(now.year - 25),
      firstDate: DateTime(1920),
      lastDate: now.subtract(const Duration(days: 1)),
    );
    if (picked != null) setState(() => _birthday = picked);
  }

  Future<void> _save() async {
    final changes = <String, dynamic>{};
    final name = _name.text.trim();
    final email = _email.text.trim();
    if (name.isNotEmpty) changes['fullName'] = name;
    if (email.isNotEmpty) changes['email'] = email;
    if (_birthday != null) changes['dateOfBirth'] = _birthday!.toIso8601String().substring(0, 10);
    if (_gender != null) changes['gender'] = _gender;
    setState(() => _busy = true);
    try {
      final updated = await ref.read(apiServiceProvider).updateProfile(changes);
      ref.read(authControllerProvider).updateUser(updated);
      ref.invalidate(profileProvider);
      ref.invalidate(homeProvider);
      if (mounted) {
        showSnack(context, context.t('profileSaved'));
        context.pop();
      }
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        TextField(controller: _name, textCapitalization: TextCapitalization.words, decoration: InputDecoration(labelText: context.t('fullName'), border: const OutlineInputBorder())),
        const SizedBox(height: 16),
        TextField(controller: _email, keyboardType: TextInputType.emailAddress, decoration: InputDecoration(labelText: context.t('email'), border: const OutlineInputBorder())),
        const SizedBox(height: 16),
        ListTile(
          shape: RoundedRectangleBorder(side: BorderSide(color: Theme.of(context).colorScheme.outline), borderRadius: BorderRadius.circular(4)),
          title: Text(context.t('dateOfBirth')),
          subtitle: Text(_birthday == null ? '—' : formatDate(_birthday)),
          trailing: const Icon(Icons.calendar_today_outlined),
          onTap: _pickBirthday,
        ),
        const SizedBox(height: 16),
        DropdownButtonFormField<String>(
          value: _gender,
          decoration: InputDecoration(labelText: context.t('gender'), border: const OutlineInputBorder()),
          items: [
            DropdownMenuItem(value: 'FEMALE', child: Text(context.t('female'))),
            DropdownMenuItem(value: 'MALE', child: Text(context.t('male'))),
            DropdownMenuItem(value: 'OTHER', child: Text(context.t('other'))),
          ],
          onChanged: (v) => setState(() => _gender = v),
        ),
        const SizedBox(height: 24),
        BusyButton(label: context.t('save'), busy: _busy, onPressed: _save),
      ],
    );
  }
}
