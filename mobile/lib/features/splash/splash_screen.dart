import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/providers.dart';
import '../../core/strings.dart';
import '../../models/models.dart';

/// Loads the stored session and the remote configuration (maintenance mode, forced update) before the app
/// shows anything else. If the server cannot be reached the app continues so cached sessions still work.
class SplashScreen extends ConsumerStatefulWidget {
  const SplashScreen({super.key});

  @override
  ConsumerState<SplashScreen> createState() => _SplashScreenState();
}

class _SplashScreenState extends ConsumerState<SplashScreen> {
  RemoteConfig? _blocking;

  @override
  void initState() {
    super.initState();
    _boot();
  }

  Future<void> _boot() async {
    final auth = ref.read(authControllerProvider);
    await auth.loadSession();
    try {
      final config = await ref.read(apiServiceProvider).appConfig();
      if (config.maintenance || config.forceUpdate) {
        if (mounted) setState(() => _blocking = config);
        return;
      }
    } catch (_) {
      // Offline or the server is starting: continue with the stored session.
    }
    if (mounted) auth.finishBoot();
  }

  @override
  Widget build(BuildContext context) {
    final blocking = _blocking;
    final scheme = Theme.of(context).colorScheme;
    return Scaffold(
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text('MORI', style: Theme.of(context).textTheme.displayMedium?.copyWith(color: scheme.primary, fontWeight: FontWeight.w800)),
              const SizedBox(height: 24),
              if (blocking == null)
                const CircularProgressIndicator()
              else ...[
                Icon(blocking.maintenance ? Icons.construction_outlined : Icons.system_update_outlined, size: 48),
                const SizedBox(height: 12),
                Text(
                  blocking.maintenance ? context.t('maintenanceMessage') : context.t('updateRequiredMessage'),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 16),
                if (blocking.maintenance)
                  OutlinedButton(
                    onPressed: () {
                      setState(() => _blocking = null);
                      _boot();
                    },
                    child: Text(context.t('retry')),
                  ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
