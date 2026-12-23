package com.mori.promotion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PromotionDtos {

    private PromotionDtos() {
    }

    public record PromotionDto(UUID id, String title, String description, String bannerUrl, String type,
                               BigDecimal value, BigDecimal minOrder, boolean memberOnly, Instant startsAt,
                               Instant endsAt) {

        public static PromotionDto from(Promotion p) {
            return new PromotionDto(p.getId(), p.getTitle(), p.getDescription(), p.getBannerUrl(),
                    p.getType().name(), p.getValue(), p.getMinOrder(), p.isMemberOnly(), p.getStartsAt(),
                    p.getEndsAt());
        }
    }

    public record NamedRef(UUID id, String name) {
    }

    /** Full promotion page for the app: the list fields plus the products and outlets it is limited to. */
    public record PromotionDetailDto(UUID id, String title, String description, String bannerUrl, String type,
                                     BigDecimal value, BigDecimal minOrder, boolean memberOnly, Instant startsAt,
                                     Instant endsAt, List<NamedRef> products, List<NamedRef> outlets) {

        public static PromotionDetailDto from(Promotion p, List<NamedRef> products, List<NamedRef> outlets) {
            return new PromotionDetailDto(p.getId(), p.getTitle(), p.getDescription(), p.getBannerUrl(),
                    p.getType().name(), p.getValue(), p.getMinOrder(), p.isMemberOnly(), p.getStartsAt(),
                    p.getEndsAt(), products, outlets);
        }
    }

    public record Applied(UUID promotionId, String title, BigDecimal discount, int bonusPoints) {
    }
}
