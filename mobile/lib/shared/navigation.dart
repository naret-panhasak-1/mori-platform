import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

/// Routes that are tabs of the bottom navigation; everything else opens on top of them.
const shellRoutes = <String>{'/home', '/menu', '/orders', '/rewards', '/profile'};

void openRoute(BuildContext context, String route) {
  if (shellRoutes.contains(route)) {
    context.go(route);
  } else {
    context.push(route);
  }
}
