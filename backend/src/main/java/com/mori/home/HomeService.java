package com.mori.home;

import com.mori.catalog.MenuService;
import com.mori.home.HomeDtos.BannerDto;
import com.mori.home.HomeDtos.HomeResponse;
import com.mori.loyalty.LoyaltyService;
import com.mori.membership.MembershipService;
import com.mori.notification.NotificationService;
import com.mori.order.OrderService;
import com.mori.promotion.PromotionService;
import com.mori.user.User;
import com.mori.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Assembles everything the home screen needs in one call; content is driven from the database, not the app. */
@Service
public class HomeService {

    private final UserRepository users;
    private final LoyaltyService loyalty;
    private final MembershipService membership;
    private final NotificationService notifications;
    private final BannerRepository banners;
    private final MenuService menu;
    private final PromotionService promotions;
    private final OrderService orders;

    public HomeService(UserRepository users, LoyaltyService loyalty, MembershipService membership,
                       NotificationService notifications, BannerRepository banners, MenuService menu,
                       PromotionService promotions, OrderService orders) {
        this.users = users;
        this.loyalty = loyalty;
        this.membership = membership;
        this.notifications = notifications;
        this.banners = banners;
        this.menu = menu;
        this.promotions = promotions;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public HomeResponse home(UUID userId, UUID outletId) {
        String name = users.findById(userId).map(User::getFullName).orElse(null);
        var recent = orders.list(userId, 0, 1);
        return new HomeResponse(
                name,
                loyalty.summary(userId),
                membership.defaultCard(userId),
                notifications.unreadCount(userId),
                banners.findActiveAt(Instant.now()).stream().map(BannerDto::from).toList(),
                menu.featured(outletId),
                promotions.list(outletId).stream().limit(5).toList(),
                recent.isEmpty() ? null : recent.get(0));
    }
}
