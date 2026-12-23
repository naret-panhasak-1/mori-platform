import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'core/providers.dart';
import 'models/models.dart';
import 'features/auth/auth_controller.dart';
import 'features/auth/login_screen.dart';
import 'features/auth/otp_screen.dart';
import 'features/cards/cards_screen.dart';
import 'features/cart/cart_controller.dart';
import 'features/cart/cart_screen.dart';
import 'features/coupons/coupons_screen.dart';
import 'features/favorites/favorites_screen.dart';
import 'features/checkout/checkout_screen.dart';
import 'features/checkout/payment_screen.dart';
import 'features/home/home_screen.dart';
import 'features/menu/menu_screen.dart';
import 'features/menu/product_screen.dart';
import 'features/notifications/notification_detail_screen.dart';
import 'features/notifications/notifications_screen.dart';
import 'features/orders/order_detail_screen.dart';
import 'features/orders/orders_screen.dart';
import 'features/outlets/outlets_screen.dart';
import 'features/profile/edit_profile_screen.dart';
import 'features/profile/profile_screen.dart';
import 'features/profile/sessions_screen.dart';
import 'features/promotions/promotion_detail_screen.dart';
import 'features/promotions/promotions_screen.dart';
import 'features/rewards/rewards_screen.dart';
import 'features/saved/saved_drinks_screen.dart';
import 'features/scan/qr_scan_screen.dart';
import 'features/shell/main_shell.dart';
import 'features/splash/splash_screen.dart';
import 'features/support/help_screen.dart';
import 'features/support/new_ticket_screen.dart';
import 'features/support/support_tickets_screen.dart';
import 'features/support/ticket_detail_screen.dart';

/// Decides where the user may be, given the auth state. Pure so it can be unit tested.
String? redirectFor({required AuthStatus status, required String location}) {
  if (status == AuthStatus.booting) return location == '/splash' ? null : '/splash';
  final onAuthScreen = location == '/login' || location.startsWith('/otp');
  if (status == AuthStatus.signedOut) return onAuthScreen ? null : '/login';
  if (onAuthScreen || location == '/splash') return '/home';
  return null;
}

GoRouter buildRouter(AuthController auth) {
  return GoRouter(
    initialLocation: '/splash',
    refreshListenable: auth,
    redirect: (context, state) => redirectFor(status: auth.status, location: state.matchedLocation),
    routes: [
      GoRoute(path: '/splash', builder: (context, state) => const SplashScreen()),
      GoRoute(path: '/login', builder: (context, state) => const LoginScreen()),
      GoRoute(
        path: '/otp',
        builder: (context, state) => OtpScreen(phone: state.uri.queryParameters['phone'] ?? ''),
      ),
      StatefulShellRoute.indexedStack(
        builder: (context, state, navigationShell) => MainShell(navigationShell: navigationShell),
        branches: [
          StatefulShellBranch(routes: [GoRoute(path: '/home', builder: (context, state) => const HomeScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/menu', builder: (context, state) => const MenuScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/orders', builder: (context, state) => const OrdersScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/rewards', builder: (context, state) => const RewardsScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/profile', builder: (context, state) => const ProfileScreen())]),
        ],
      ),
      GoRoute(
        path: '/product/:id',
        builder: (context, state) => ProductScreen(
          productId: state.pathParameters['id']!,
          editing: state.extra is CartItem ? state.extra as CartItem : null,
        ),
      ),
      GoRoute(path: '/cart', builder: (context, state) => const CartScreen()),
      GoRoute(path: '/checkout', builder: (context, state) => const CheckoutScreen()),
      GoRoute(path: '/payment/:orderId', builder: (context, state) => PaymentScreen(orderId: state.pathParameters['orderId']!)),
      GoRoute(path: '/orders/:id', builder: (context, state) => OrderDetailScreen(orderId: state.pathParameters['id']!)),
      GoRoute(path: '/promotions', builder: (context, state) => const PromotionsScreen()),
      GoRoute(path: '/promotions/:id', builder: (context, state) => PromotionDetailScreen(promotionId: state.pathParameters['id']!)),
      GoRoute(
        path: '/outlets',
        builder: (context, state) => OutletsScreen(selecting: state.uri.queryParameters['select'] == '1'),
      ),
      GoRoute(path: '/notifications', builder: (context, state) => const NotificationsScreen()),
      GoRoute(
        path: '/notifications/detail',
        redirect: (context, state) => state.extra is AppNotification ? null : '/notifications',
        builder: (context, state) => NotificationDetailScreen(notification: state.extra as AppNotification),
      ),
      GoRoute(path: '/cards', builder: (context, state) => const CardsScreen()),
      GoRoute(path: '/scan', builder: (context, state) => const QrScanScreen()),
      GoRoute(path: '/profile/edit', builder: (context, state) => const EditProfileScreen()),
      GoRoute(path: '/sessions', builder: (context, state) => const SessionsScreen()),
      GoRoute(path: '/favorites', builder: (context, state) => const FavoritesScreen()),
      GoRoute(path: '/saved-drinks', builder: (context, state) => const SavedDrinksScreen()),
      GoRoute(path: '/coupons', builder: (context, state) => const CouponsScreen()),
      GoRoute(path: '/support', builder: (context, state) => const HelpScreen()),
      GoRoute(path: '/support/tickets', builder: (context, state) => const SupportTicketsScreen()),
      GoRoute(path: '/support/new', builder: (context, state) => NewTicketScreen(orderId: state.uri.queryParameters['order'])),
      GoRoute(path: '/support/tickets/:id', builder: (context, state) => TicketDetailScreen(ticketId: state.pathParameters['id']!)),
    ],
    errorBuilder: (context, state) => Scaffold(body: Center(child: Text('Page not found: ${state.uri}'))),
  );
}

final routerProvider = Provider<GoRouter>((ref) => buildRouter(ref.watch(authControllerProvider)));
