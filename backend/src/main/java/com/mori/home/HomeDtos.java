package com.mori.home;

import com.mori.catalog.CatalogDtos.ProductSummary;
import com.mori.loyalty.LoyaltyDtos.LoyaltySummary;
import com.mori.membership.MembershipDtos.CardDto;
import com.mori.order.OrderDtos.OrderSummary;
import com.mori.promotion.PromotionDtos.PromotionDto;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class HomeDtos {

    private HomeDtos() {
    }

    public record BannerDto(UUID id, String title, String text, String imageUrl, String destination) {

        public static BannerDto from(Banner b) {
            return new BannerDto(b.getId(), b.getTitle(), b.getText(), b.getImageUrl(), b.getDestination());
        }
    }

    public record HomeResponse(String greetingName, LoyaltySummary loyalty, CardDto defaultCard,
                               long unreadNotifications, List<BannerDto> banners,
                               List<ProductSummary> featuredProducts, List<PromotionDto> promotions,
                               OrderSummary recentOrder) {
    }

    public record AppConfigResponse(String market, boolean supported, String currency, String timezone,
                                    String defaultLanguage, Map<String, Object> features, boolean maintenance,
                                    String minimumVersion, String latestVersion, boolean forceUpdate,
                                    boolean updateAvailable) {
    }
}
