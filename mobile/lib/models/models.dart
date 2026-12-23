// Plain Dart models for the MORI API. Parsing is hand written (no code generation) so the project builds
// with a stock `flutter pub get`.

double _d(dynamic v) => v == null ? 0 : (v as num).toDouble();
double? _dn(dynamic v) => v == null ? null : (v as num).toDouble();
int _i(dynamic v) => v == null ? 0 : (v as num).toInt();
String _s(dynamic v) => v == null ? '' : v.toString();
String? _sn(dynamic v) => v?.toString();
DateTime? _dt(dynamic v) => v == null ? null : DateTime.parse(v as String).toLocal();

List<String> _strings(dynamic v) => (v as List<dynamic>? ?? const <dynamic>[]).map((e) => e.toString()).toList();

List<T> _list<T>(dynamic v, T Function(Map<String, dynamic>) parse) {
  return (v as List<dynamic>? ?? const <dynamic>[]).map((e) => parse(e as Map<String, dynamic>)).toList();
}

class AuthUser {
  const AuthUser({
    required this.id,
    required this.raw,
    this.phone,
    this.email,
    this.fullName,
    this.dateOfBirth,
    this.gender,
    this.preferredLanguage = 'en',
    this.profileImageUrl,
  });

  final String id;
  final String? phone;
  final String? email;
  final String? fullName;
  final DateTime? dateOfBirth;
  final String? gender;
  final String preferredLanguage;
  final String? profileImageUrl;

  /// The original JSON, kept so the session can be persisted as received.
  final Map<String, dynamic> raw;

  factory AuthUser.fromJson(Map<String, dynamic> j) => AuthUser(
        id: _s(j['id']),
        phone: _sn(j['phone']),
        email: _sn(j['email']),
        fullName: _sn(j['fullName']),
        dateOfBirth: j['dateOfBirth'] == null ? null : DateTime.tryParse(j['dateOfBirth'] as String),
        gender: _sn(j['gender']),
        preferredLanguage: _sn(j['preferredLanguage']) ?? 'en',
        profileImageUrl: _sn(j['profileImageUrl']),
        raw: j,
      );
}

class TokenPair {
  const TokenPair({required this.accessToken, required this.refreshToken, required this.user});

  final String accessToken;
  final String refreshToken;
  final AuthUser user;

  factory TokenPair.fromJson(Map<String, dynamic> j) => TokenPair(
        accessToken: _s(j['accessToken']),
        refreshToken: _s(j['refreshToken']),
        user: AuthUser.fromJson(j['user'] as Map<String, dynamic>),
      );
}

class RemoteConfig {
  const RemoteConfig({
    required this.supported,
    required this.maintenance,
    required this.forceUpdate,
    required this.updateAvailable,
    required this.features,
    this.latestVersion,
  });

  final bool supported;
  final bool maintenance;
  final bool forceUpdate;
  final bool updateAvailable;
  final Map<String, dynamic> features;
  final String? latestVersion;

  bool feature(String name) => features[name] == true;

  factory RemoteConfig.fromJson(Map<String, dynamic> j) => RemoteConfig(
        supported: j['supported'] == true,
        maintenance: j['maintenance'] == true,
        forceUpdate: j['forceUpdate'] == true,
        updateAvailable: j['updateAvailable'] == true,
        features: (j['features'] as Map<String, dynamic>?) ?? const <String, dynamic>{},
        latestVersion: _sn(j['latestVersion']),
      );
}

class ProductSummary {
  const ProductSummary({
    required this.id,
    required this.name,
    required this.basePrice,
    this.description,
    this.imageUrl,
    this.featured = false,
  });

  final String id;
  final String name;
  final String? description;
  final String? imageUrl;
  final double basePrice;
  final bool featured;

  factory ProductSummary.fromJson(Map<String, dynamic> j) => ProductSummary(
        id: _s(j['id']),
        name: _s(j['name']),
        description: _sn(j['description']),
        imageUrl: _sn(j['imageUrl']),
        basePrice: _d(j['basePrice']),
        featured: j['featured'] == true,
      );
}

class CategoryMenu {
  const CategoryMenu({required this.id, required this.name, required this.products});

  final String id;
  final String name;
  final List<ProductSummary> products;

  factory CategoryMenu.fromJson(Map<String, dynamic> j) => CategoryMenu(
        id: _s(j['id']),
        name: _s(j['name']),
        products: _list(j['products'], ProductSummary.fromJson),
      );
}

class ProductOption {
  const ProductOption({required this.id, required this.name, required this.priceDelta});

  final String id;
  final String name;
  final double priceDelta;

  factory ProductOption.fromJson(Map<String, dynamic> j) =>
      ProductOption(id: _s(j['id']), name: _s(j['name']), priceDelta: _d(j['priceDelta']));
}

class OptionGroup {
  const OptionGroup({
    required this.id,
    required this.name,
    required this.type,
    required this.minSelect,
    required this.maxSelect,
    required this.options,
  });

  final String id;
  final String name;
  final String type;
  final int minSelect;
  final int maxSelect;
  final List<ProductOption> options;

  bool get isSingleChoice => maxSelect == 1;

  factory OptionGroup.fromJson(Map<String, dynamic> j) => OptionGroup(
        id: _s(j['id']),
        name: _s(j['name']),
        type: _s(j['type']),
        minSelect: _i(j['minSelect']),
        maxSelect: _i(j['maxSelect']),
        options: _list(j['options'], ProductOption.fromJson),
      );
}

class ProductDetail {
  const ProductDetail({
    required this.id,
    required this.name,
    required this.basePrice,
    required this.optionGroups,
    this.description,
    this.imageUrl,
  });

  final String id;
  final String name;
  final String? description;
  final String? imageUrl;
  final double basePrice;
  final List<OptionGroup> optionGroups;

  factory ProductDetail.fromJson(Map<String, dynamic> j) => ProductDetail(
        id: _s(j['id']),
        name: _s(j['name']),
        description: _sn(j['description']),
        imageUrl: _sn(j['imageUrl']),
        basePrice: _d(j['basePrice']),
        optionGroups: _list(j['optionGroups'], OptionGroup.fromJson),
      );
}

/// What the pickup QR contains. Only the server can create a code that staff will accept.
class PickupCode {
  const PickupCode({required this.code, required this.orderNumber});

  final String code;
  final String orderNumber;

  factory PickupCode.fromJson(Map<String, dynamic> j) =>
      PickupCode(code: _s(j['code']), orderNumber: _s(j['orderNumber']));
}

class Outlet {
  const Outlet({
    required this.id,
    required this.name,
    required this.address,
    required this.latitude,
    required this.longitude,
    required this.pickupEnabled,
    required this.selfOrderEnabled,
    required this.prepMinutes,
    required this.raw,
    this.city,
    this.phone,
    this.distanceKm,
    this.openingHours = const <String, dynamic>{},
  });

  final String id;
  final String name;
  final String address;
  final String? city;
  final String? phone;
  final double latitude;
  final double longitude;
  final bool pickupEnabled;
  final bool selfOrderEnabled;
  final int prepMinutes;
  final double? distanceKm;
  final Map<String, dynamic> openingHours;
  final Map<String, dynamic> raw;

  String get hoursText => openingHours.values.map((v) => v.toString()).join(' · ');

  factory Outlet.fromJson(Map<String, dynamic> j) => Outlet(
        id: _s(j['id']),
        name: _s(j['name']),
        address: _s(j['address']),
        city: _sn(j['city']),
        phone: _sn(j['phone']),
        latitude: _d(j['latitude']),
        longitude: _d(j['longitude']),
        pickupEnabled: j['pickupEnabled'] != false,
        selfOrderEnabled: j['selfOrderEnabled'] != false,
        prepMinutes: j['prepMinutes'] == null ? 10 : _i(j['prepMinutes']),
        distanceKm: _dn(j['distanceKm']),
        openingHours: (j['openingHours'] as Map<String, dynamic>?) ?? const <String, dynamic>{},
        raw: j,
      );
}

class TableInfo {
  const TableInfo({required this.tableId, required this.outletId, required this.outletName, required this.label});

  final String tableId;
  final String outletId;
  final String outletName;
  final String label;

  factory TableInfo.fromJson(Map<String, dynamic> j) => TableInfo(
        tableId: _s(j['tableId']),
        outletId: _s(j['outletId']),
        outletName: _s(j['outletName']),
        label: _s(j['label']),
      );
}

class PromotionRef {
  const PromotionRef({required this.id, required this.name});

  final String id;
  final String name;

  factory PromotionRef.fromJson(Map<String, dynamic> j) => PromotionRef(id: _s(j['id']), name: _s(j['name']));
}

class Promotion {
  const Promotion({
    required this.id,
    required this.title,
    required this.type,
    required this.value,
    required this.minOrder,
    required this.memberOnly,
    this.description,
    this.bannerUrl,
    this.startsAt,
    this.endsAt,
    this.products = const <PromotionRef>[],
    this.outlets = const <PromotionRef>[],
  });

  final String id;
  final String title;
  final String? description;
  final String? bannerUrl;
  final String type;
  final double value;
  final double minOrder;
  final bool memberOnly;
  final DateTime? startsAt;
  final DateTime? endsAt;

  /// Products and outlets the promotion is limited to. Empty means no limit. Only the detail endpoint fills them.
  final List<PromotionRef> products;
  final List<PromotionRef> outlets;

  factory Promotion.fromJson(Map<String, dynamic> j) => Promotion(
        id: _s(j['id']),
        title: _s(j['title']),
        description: _sn(j['description']),
        bannerUrl: _sn(j['bannerUrl']),
        type: _s(j['type']),
        value: _d(j['value']),
        minOrder: _d(j['minOrder']),
        memberOnly: j['memberOnly'] == true,
        startsAt: _dt(j['startsAt']),
        endsAt: _dt(j['endsAt']),
        products: _list(j['products'], PromotionRef.fromJson),
        outlets: _list(j['outlets'], PromotionRef.fromJson),
      );
}

class QuotedOption {
  const QuotedOption({required this.id, required this.group, required this.name, required this.priceDelta});

  final String id;
  final String group;
  final String name;
  final double priceDelta;

  factory QuotedOption.fromJson(Map<String, dynamic> j) => QuotedOption(
        id: _s(j['id']),
        group: _s(j['group']),
        name: _s(j['name']),
        priceDelta: _d(j['priceDelta']),
      );
}

class QuotedItem {
  const QuotedItem({
    required this.productId,
    required this.productName,
    required this.quantity,
    required this.unitPrice,
    required this.lineTotal,
    required this.options,
  });

  final String productId;
  final String productName;
  final int quantity;
  final double unitPrice;
  final double lineTotal;
  final List<QuotedOption> options;

  factory QuotedItem.fromJson(Map<String, dynamic> j) => QuotedItem(
        productId: _s(j['productId']),
        productName: _s(j['productName']),
        quantity: _i(j['quantity']),
        unitPrice: _d(j['unitPrice']),
        lineTotal: _d(j['lineTotal']),
        options: _list(j['options'], QuotedOption.fromJson),
      );
}

class Quote {
  const Quote({
    required this.items,
    required this.subtotal,
    required this.discountTotal,
    required this.pointsDiscount,
    required this.total,
    required this.currency,
    required this.bonusPoints,
    required this.pointsRedeemed,
    this.promotionTitle,
    this.rewardTitle,
    this.couponTitle,
  });

  final List<QuotedItem> items;
  final double subtotal;
  final double discountTotal;
  final double pointsDiscount;
  final double total;
  final String currency;
  final String? promotionTitle;
  final int bonusPoints;
  final String? rewardTitle;
  final String? couponTitle;
  final int pointsRedeemed;

  factory Quote.fromJson(Map<String, dynamic> j) => Quote(
        items: _list(j['items'], QuotedItem.fromJson),
        subtotal: _d(j['subtotal']),
        discountTotal: _d(j['discountTotal']),
        pointsDiscount: _d(j['pointsDiscount']),
        total: _d(j['total']),
        currency: _sn(j['currency']) ?? 'USD',
        promotionTitle: _sn(j['promotionTitle']),
        bonusPoints: _i(j['bonusPoints']),
        rewardTitle: _sn(j['rewardTitle']),
        couponTitle: _sn(j['couponTitle']),
        pointsRedeemed: _i(j['pointsRedeemed']),
      );
}

class OrderOptionLine {
  const OrderOptionLine({required this.id, required this.group, required this.name});

  final String id;
  final String group;
  final String name;

  factory OrderOptionLine.fromJson(Map<String, dynamic> j) =>
      OrderOptionLine(id: _s(j['id']), group: _s(j['group']), name: _s(j['name']));
}

class OrderItem {
  const OrderItem({
    required this.productId,
    required this.productName,
    required this.quantity,
    required this.unitPrice,
    required this.lineTotal,
    required this.options,
    this.note,
  });

  final String productId;
  final String productName;
  final int quantity;
  final double unitPrice;
  final double lineTotal;
  final List<OrderOptionLine> options;
  final String? note;

  factory OrderItem.fromJson(Map<String, dynamic> j) => OrderItem(
        productId: _s(j['productId']),
        productName: _s(j['productName']),
        quantity: _i(j['quantity']),
        unitPrice: _d(j['unitPrice']),
        lineTotal: _d(j['lineTotal']),
        options: _list(j['options'], OrderOptionLine.fromJson),
        note: _sn(j['note']),
      );
}

class TimelineEntry {
  const TimelineEntry({required this.status, required this.at});

  final String status;
  final DateTime? at;

  factory TimelineEntry.fromJson(Map<String, dynamic> j) => TimelineEntry(status: _s(j['status']), at: _dt(j['at']));
}

class Order {
  const Order({
    required this.id,
    required this.orderNumber,
    required this.type,
    required this.status,
    required this.items,
    required this.subtotal,
    required this.discountTotal,
    required this.pointsDiscount,
    required this.total,
    required this.currency,
    required this.timeline,
    this.outletId,
    this.outletName,
    this.pickupTime,
    this.note,
    this.createdAt,
    this.paidAt,
  });

  final String id;
  final String orderNumber;
  final String? outletId;
  final String? outletName;
  final String type;
  final String status;
  final DateTime? pickupTime;
  final List<OrderItem> items;
  final double subtotal;
  final double discountTotal;
  final double pointsDiscount;
  final double total;
  final String currency;
  final String? note;
  final DateTime? createdAt;
  final DateTime? paidAt;
  final List<TimelineEntry> timeline;

  bool get awaitingPayment => status == 'PENDING_PAYMENT';
  bool get isFinished => status == 'COMPLETED' || status == 'CANCELLED' || status == 'REFUNDED';

  factory Order.fromJson(Map<String, dynamic> j) => Order(
        id: _s(j['id']),
        orderNumber: _s(j['orderNumber']),
        outletId: _sn(j['outletId']),
        outletName: _sn(j['outletName']),
        type: _s(j['type']),
        status: _s(j['status']),
        pickupTime: _dt(j['pickupTime']),
        items: _list(j['items'], OrderItem.fromJson),
        subtotal: _d(j['subtotal']),
        discountTotal: _d(j['discountTotal']),
        pointsDiscount: _d(j['pointsDiscount']),
        total: _d(j['total']),
        currency: _sn(j['currency']) ?? 'USD',
        note: _sn(j['note']),
        createdAt: _dt(j['createdAt']),
        paidAt: _dt(j['paidAt']),
        timeline: _list(j['timeline'], TimelineEntry.fromJson),
      );
}

class OrderSummary {
  const OrderSummary({
    required this.id,
    required this.orderNumber,
    required this.type,
    required this.status,
    required this.total,
    required this.currency,
    this.createdAt,
    this.pickupTime,
  });

  final String id;
  final String orderNumber;
  final String type;
  final String status;
  final double total;
  final String currency;
  final DateTime? createdAt;
  final DateTime? pickupTime;

  factory OrderSummary.fromJson(Map<String, dynamic> j) => OrderSummary(
        id: _s(j['id']),
        orderNumber: _s(j['orderNumber']),
        type: _s(j['type']),
        status: _s(j['status']),
        total: _d(j['total']),
        currency: _sn(j['currency']) ?? 'USD',
        createdAt: _dt(j['createdAt']),
        pickupTime: _dt(j['pickupTime']),
      );
}

class Payment {
  const Payment({
    required this.id,
    required this.orderId,
    required this.method,
    required this.status,
    required this.amount,
    this.currency = 'USD',
    this.qrPayload,
    this.providerRef,
    this.failureReason,
    this.createdAt,
  });

  final String id;
  final String orderId;
  final String method;
  final String status;
  final double amount;
  final String currency;
  final String? qrPayload;

  /// The transaction id shown on the receipt (gateway reference, or the card transaction for card payments).
  final String? providerRef;
  final String? failureReason;
  final DateTime? createdAt;

  bool get failed => status == 'FAILED' || status == 'CANCELLED';
  bool get succeeded => status == 'SUCCESS' || status == 'REFUNDED' || status == 'REFUND_REQUIRED';

  factory Payment.fromJson(Map<String, dynamic> j) => Payment(
        id: _s(j['id']),
        orderId: _s(j['orderId']),
        method: _s(j['method']),
        status: _s(j['status']),
        amount: _d(j['amount']),
        currency: _sn(j['currency']) ?? 'USD',
        qrPayload: _sn(j['qrPayload']),
        providerRef: _sn(j['providerRef']),
        failureReason: _sn(j['failureReason']),
        createdAt: _dt(j['createdAt']),
      );
}

class LoyaltySummary {
  const LoyaltySummary({required this.points, required this.bubbles, required this.redeemPointsPerUnit});

  final int points;
  final int bubbles;
  final int redeemPointsPerUnit;

  factory LoyaltySummary.fromJson(Map<String, dynamic> j) => LoyaltySummary(
        points: _i(j['points']),
        bubbles: _i(j['bubbles']),
        redeemPointsPerUnit: j['redeemPointsPerUnit'] == null ? 100 : _i(j['redeemPointsPerUnit']),
      );
}

class LedgerEntry {
  const LedgerEntry({
    required this.id,
    required this.type,
    required this.amount,
    required this.balanceAfter,
    this.note,
    this.createdAt,
    this.expiresAt,
  });

  final String id;
  final String type;
  final int amount;
  final int balanceAfter;
  final String? note;
  final DateTime? createdAt;
  final DateTime? expiresAt;

  factory LedgerEntry.fromJson(Map<String, dynamic> j) => LedgerEntry(
        id: _s(j['id']),
        type: _s(j['type']),
        amount: _i(j['amount']),
        balanceAfter: _i(j['balanceAfter']),
        note: _sn(j['note']),
        createdAt: _dt(j['createdAt']),
        expiresAt: _dt(j['expiresAt']),
      );
}

class Reward {
  const Reward({
    required this.id,
    required this.name,
    required this.costBubbles,
    required this.type,
    required this.value,
    this.description,
  });

  final String id;
  final String name;
  final String? description;
  final int costBubbles;
  final String type;
  final double value;

  factory Reward.fromJson(Map<String, dynamic> j) => Reward(
        id: _s(j['id']),
        name: _s(j['name']),
        description: _sn(j['description']),
        costBubbles: _i(j['costBubbles']),
        type: _s(j['type']),
        value: _d(j['value']),
      );
}

class UserReward {
  const UserReward({
    required this.id,
    required this.name,
    required this.status,
    this.description,
    this.expiresAt,
  });

  final String id;
  final String name;
  final String? description;
  final String status;
  final DateTime? expiresAt;

  bool get usable => status == 'AVAILABLE';

  factory UserReward.fromJson(Map<String, dynamic> j) => UserReward(
        id: _s(j['id']),
        name: _s(j['name']),
        description: _sn(j['description']),
        status: _s(j['status']),
        expiresAt: _dt(j['expiresAt']),
      );
}

class MemberCard {
  const MemberCard({
    required this.id,
    required this.last4,
    required this.status,
    required this.balance,
    required this.defaultCard,
  });

  final String id;
  final String last4;
  final String status;
  final double balance;
  final bool defaultCard;

  bool get active => status == 'ACTIVE';

  factory MemberCard.fromJson(Map<String, dynamic> j) => MemberCard(
        id: _s(j['id']),
        last4: _s(j['last4']),
        status: _s(j['status']),
        balance: _d(j['balance']),
        defaultCard: j['defaultCard'] == true,
      );
}

class CardTransaction {
  const CardTransaction({
    required this.id,
    required this.type,
    required this.amount,
    required this.balanceAfter,
    this.note,
    this.createdAt,
  });

  final String id;
  final String type;
  final double amount;
  final double balanceAfter;
  final String? note;
  final DateTime? createdAt;

  factory CardTransaction.fromJson(Map<String, dynamic> j) => CardTransaction(
        id: _s(j['id']),
        type: _s(j['type']),
        amount: _d(j['amount']),
        balanceAfter: _d(j['balanceAfter']),
        note: _sn(j['note']),
        createdAt: _dt(j['createdAt']),
      );
}

class AppNotification {
  const AppNotification({
    required this.id,
    required this.category,
    required this.title,
    required this.body,
    required this.read,
    this.deepLink,
    this.createdAt,
  });

  final String id;
  final String category;
  final String title;
  final String body;
  final String? deepLink;
  final bool read;
  final DateTime? createdAt;

  factory AppNotification.fromJson(Map<String, dynamic> j) => AppNotification(
        id: _s(j['id']),
        category: _s(j['category']),
        title: _s(j['title']),
        body: _s(j['body']),
        deepLink: _sn(j['deepLink']),
        read: j['read'] == true,
        createdAt: _dt(j['createdAt']),
      );
}

class DeviceSession {
  const DeviceSession({required this.id, required this.deviceName, this.createdAt});

  final String id;
  final String deviceName;
  final DateTime? createdAt;

  factory DeviceSession.fromJson(Map<String, dynamic> j) => DeviceSession(
        id: _s(j['id']),
        deviceName: _sn(j['deviceName']) ?? _sn(j['deviceId']) ?? 'Unknown device',
        createdAt: _dt(j['createdAt']),
      );
}

class HomeBanner {
  const HomeBanner({required this.id, required this.title, required this.imageUrl, this.text, this.destination});

  final String id;
  final String title;
  final String? text;
  final String imageUrl;
  final String? destination;

  factory HomeBanner.fromJson(Map<String, dynamic> j) => HomeBanner(
        id: _s(j['id']),
        title: _s(j['title']),
        text: _sn(j['text']),
        imageUrl: _s(j['imageUrl']),
        destination: _sn(j['destination']),
      );
}

class HomeData {
  const HomeData({
    required this.loyalty,
    required this.unreadNotifications,
    required this.banners,
    required this.featuredProducts,
    required this.promotions,
    this.greetingName,
    this.defaultCard,
    this.recentOrder,
  });

  final String? greetingName;
  final LoyaltySummary loyalty;
  final MemberCard? defaultCard;
  final int unreadNotifications;
  final List<HomeBanner> banners;
  final List<ProductSummary> featuredProducts;
  final List<Promotion> promotions;
  final OrderSummary? recentOrder;

  factory HomeData.fromJson(Map<String, dynamic> j) => HomeData(
        greetingName: _sn(j['greetingName']),
        loyalty: LoyaltySummary.fromJson(j['loyalty'] as Map<String, dynamic>),
        defaultCard: j['defaultCard'] == null ? null : MemberCard.fromJson(j['defaultCard'] as Map<String, dynamic>),
        unreadNotifications: _i(j['unreadNotifications']),
        banners: _list(j['banners'], HomeBanner.fromJson),
        featuredProducts: _list(j['featuredProducts'], ProductSummary.fromJson),
        promotions: _list(j['promotions'], Promotion.fromJson),
        recentOrder:
            j['recentOrder'] == null ? null : OrderSummary.fromJson(j['recentOrder'] as Map<String, dynamic>),
      );
}

class GeoPoint {
  const GeoPoint(this.lat, this.lng);

  final double lat;
  final double lng;
}

// ------------------------------------------------------------------ membership tiers

class TierInfo {
  const TierInfo({
    required this.id,
    required this.name,
    required this.minSpend,
    required this.bonusPointsPercent,
    this.benefits,
  });

  final String id;
  final String name;
  final double minSpend;
  final int bonusPointsPercent;
  final String? benefits;

  factory TierInfo.fromJson(Map<String, dynamic> j) => TierInfo(
        id: _s(j['id']),
        name: _s(j['name']),
        minSpend: _d(j['minSpend']),
        bonusPointsPercent: _i(j['bonusPointsPercent']),
        benefits: _sn(j['benefits']),
      );
}

/// Where the customer stands on the tier ladder. [current] is null below the first tier; [next] is null at the top.
class TierStanding {
  const TierStanding({
    required this.spend,
    required this.tiers,
    this.current,
    this.next,
    this.remainingToNext,
  });

  final TierInfo? current;
  final TierInfo? next;
  final double spend;
  final double? remainingToNext;
  final List<TierInfo> tiers;

  /// 0..1 progress from the current tier's threshold to the next tier's, for a progress bar.
  double get progressToNext {
    final target = next;
    if (target == null) return 1;
    final from = current?.minSpend ?? 0;
    final span = target.minSpend - from;
    if (span <= 0) return 1;
    return ((spend - from) / span).clamp(0.0, 1.0);
  }

  factory TierStanding.fromJson(Map<String, dynamic> j) => TierStanding(
        current: j['current'] == null ? null : TierInfo.fromJson(j['current'] as Map<String, dynamic>),
        next: j['next'] == null ? null : TierInfo.fromJson(j['next'] as Map<String, dynamic>),
        spend: _d(j['spend']),
        remainingToNext: _dn(j['remainingToNext']),
        tiers: _list(j['tiers'], TierInfo.fromJson),
      );
}

// ------------------------------------------------------------------ coupons

/// A coupon the customer can still claim.
class CouponInfo {
  const CouponInfo({
    required this.id,
    required this.code,
    required this.title,
    required this.type,
    required this.value,
    required this.minOrder,
    required this.memberOnly,
    required this.products,
    required this.outlets,
    this.description,
    this.endsAt,
  });

  final String id;
  final String code;
  final String title;
  final String? description;
  final String type;
  final double value;
  final double minOrder;
  final DateTime? endsAt;
  final bool memberOnly;
  final List<String> products;
  final List<String> outlets;

  bool get isPercent => type == 'PERCENT_DISCOUNT';

  factory CouponInfo.fromJson(Map<String, dynamic> j) => CouponInfo(
        id: _s(j['id']),
        code: _s(j['code']),
        title: _s(j['title']),
        description: _sn(j['description']),
        type: _s(j['type']),
        value: _d(j['value']),
        minOrder: _d(j['minOrder']),
        endsAt: _dt(j['endsAt']),
        memberOnly: j['memberOnly'] == true,
        products: _strings(j['products']),
        outlets: _strings(j['outlets']),
      );
}

/// A coupon in the customer's wallet. [status] is AVAILABLE, USED or EXPIRED.
class UserCoupon {
  const UserCoupon({
    required this.id,
    required this.couponId,
    required this.code,
    required this.title,
    required this.type,
    required this.value,
    required this.minOrder,
    required this.memberOnly,
    required this.status,
    required this.products,
    required this.outlets,
    this.description,
    this.endsAt,
    this.claimedAt,
    this.usedAt,
  });

  final String id;
  final String couponId;
  final String code;
  final String title;
  final String? description;
  final String type;
  final double value;
  final double minOrder;
  final DateTime? endsAt;
  final bool memberOnly;
  final String status;
  final DateTime? claimedAt;
  final DateTime? usedAt;
  final List<String> products;
  final List<String> outlets;

  bool get usable => status == 'AVAILABLE';
  bool get isPercent => type == 'PERCENT_DISCOUNT';

  factory UserCoupon.fromJson(Map<String, dynamic> j) => UserCoupon(
        id: _s(j['id']),
        couponId: _s(j['couponId']),
        code: _s(j['code']),
        title: _s(j['title']),
        description: _sn(j['description']),
        type: _s(j['type']),
        value: _d(j['value']),
        minOrder: _d(j['minOrder']),
        endsAt: _dt(j['endsAt']),
        memberOnly: j['memberOnly'] == true,
        status: _s(j['status']),
        claimedAt: _dt(j['claimedAt']),
        usedAt: _dt(j['usedAt']),
        products: _strings(j['products']),
        outlets: _strings(j['outlets']),
      );
}

// ------------------------------------------------------------------ saved drinks

/// A customised drink saved for one-tap reordering. [unitPrice] is today's price (an estimate; the order is always
/// re-priced by the server) and [available] is false when the drink or one of its options was switched off.
class SavedDrink {
  const SavedDrink({
    required this.id,
    required this.productId,
    required this.productName,
    required this.name,
    required this.optionIds,
    required this.optionLabels,
    required this.quantity,
    required this.unitPrice,
    required this.available,
    this.imageUrl,
    this.note,
  });

  final String id;
  final String productId;
  final String productName;
  final String? imageUrl;
  final String name;
  final List<String> optionIds;
  final List<String> optionLabels;
  final int quantity;
  final String? note;
  final double unitPrice;
  final bool available;

  factory SavedDrink.fromJson(Map<String, dynamic> j) => SavedDrink(
        id: _s(j['id']),
        productId: _s(j['productId']),
        productName: _s(j['productName']),
        imageUrl: _sn(j['imageUrl']),
        name: _s(j['name']),
        optionIds: _strings(j['optionIds']),
        optionLabels: _strings(j['optionLabels']),
        quantity: _i(j['quantity']) == 0 ? 1 : _i(j['quantity']),
        note: _sn(j['note']),
        unitPrice: _d(j['unitPrice']),
        available: j['available'] == true,
      );
}

// ------------------------------------------------------------------ customer support

class FaqItem {
  const FaqItem({required this.id, required this.question, required this.answer});

  final String id;
  final String question;
  final String answer;

  factory FaqItem.fromJson(Map<String, dynamic> j) =>
      FaqItem(id: _s(j['id']), question: _s(j['question']), answer: _s(j['answer']));
}

class SupportContact {
  const SupportContact({this.phone = '', this.email = '', this.hours = ''});

  final String phone;
  final String email;
  final String hours;

  bool get isEmpty => phone.isEmpty && email.isEmpty && hours.isEmpty;

  factory SupportContact.fromJson(Map<String, dynamic> j) =>
      SupportContact(phone: _s(j['phone']), email: _s(j['email']), hours: _s(j['hours']));
}

/// Support request categories, in the order the "new request" form lists them.
const supportCategories = <String>['ORDER', 'PAYMENT', 'MEMBERSHIP', 'MISSING_POINTS', 'LOST_CARD', 'FEEDBACK', 'OTHER'];

class SupportTicketSummary {
  const SupportTicketSummary({
    required this.id,
    required this.ticketNumber,
    required this.category,
    required this.subject,
    required this.status,
    this.orderNumber,
    this.createdAt,
    this.updatedAt,
  });

  final String id;
  final String ticketNumber;
  final String category;
  final String subject;
  final String status;
  final String? orderNumber;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  bool get closed => status == 'CLOSED';

  factory SupportTicketSummary.fromJson(Map<String, dynamic> j) => SupportTicketSummary(
        id: _s(j['id']),
        ticketNumber: _s(j['ticketNumber']),
        category: _s(j['category']),
        subject: _s(j['subject']),
        status: _s(j['status']),
        orderNumber: _sn(j['orderNumber']),
        createdAt: _dt(j['createdAt']),
        updatedAt: _dt(j['updatedAt']),
      );
}

class SupportMessage {
  const SupportMessage({required this.id, required this.authorType, required this.body, this.createdAt});

  final String id;
  final String authorType;
  final String body;
  final DateTime? createdAt;

  bool get fromStaff => authorType == 'STAFF';

  factory SupportMessage.fromJson(Map<String, dynamic> j) => SupportMessage(
        id: _s(j['id']),
        authorType: _s(j['authorType']),
        body: _s(j['body']),
        createdAt: _dt(j['createdAt']),
      );
}

class SupportTicket {
  const SupportTicket({required this.summary, required this.messages});

  final SupportTicketSummary summary;
  final List<SupportMessage> messages;

  factory SupportTicket.fromJson(Map<String, dynamic> j) =>
      SupportTicket(summary: SupportTicketSummary.fromJson(j), messages: _list(j['messages'], SupportMessage.fromJson));
}

