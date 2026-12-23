package com.mori.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemRequest(
            @NotNull UUID productId,
            @Min(1) @Max(50) int quantity,
            List<UUID> optionIds,
            @Size(max = 255) String note) {
    }

    public record QuoteRequest(
            @NotNull UUID outletId,
            @NotNull OrderType type,
            UUID promotionId,
            UUID userRewardId,
            UUID userCouponId,
            @Min(0) int pointsToRedeem,
            @NotEmpty @Size(max = 50) List<@Valid OrderItemRequest> items) {
    }

    public record CreateOrderRequest(
            @NotNull UUID outletId,
            @NotNull OrderType type,
            UUID promotionId,
            UUID userRewardId,
            UUID userCouponId,
            @Min(0) int pointsToRedeem,
            @Size(max = 64) String tableToken,
            Instant pickupTime,
            @Size(max = 500) String note,
            @NotEmpty @Size(max = 50) List<@Valid OrderItemRequest> items) {
    }

    public record StatusChangeRequest(@NotNull OrderStatus status) {
    }

    public record QuotedOption(UUID id, String group, String groupType, String name, BigDecimal priceDelta) {
    }

    public record QuotedItem(UUID productId, String productName, int quantity, BigDecimal unitPrice,
                             BigDecimal lineTotal, List<QuotedOption> options, String note) {
    }

    public record Quote(UUID outletId, OrderType type, List<QuotedItem> items, BigDecimal subtotal,
                        BigDecimal discountTotal, BigDecimal pointsDiscount, BigDecimal total,
                        String currency, UUID promotionId, String promotionTitle, int bonusPoints,
                        UUID userRewardId, String rewardTitle, int pointsRedeemed,
                        UUID userCouponId, String couponTitle) {
    }

    public record OrderItemDto(UUID productId, String productName, int quantity, BigDecimal unitPrice,
                               BigDecimal lineTotal, List<Map<String, Object>> options, String note) {
    }

    public record TimelineEntry(OrderStatus status, Instant at) {
    }

    public record OrderResponse(UUID id, String orderNumber, UUID outletId, String outletName, OrderType type,
                                OrderStatus status, UUID tableId, Instant pickupTime, List<OrderItemDto> items,
                                BigDecimal subtotal, BigDecimal discountTotal, BigDecimal pointsDiscount,
                                BigDecimal total, String currency, String note, Instant createdAt,
                                Instant paidAt, List<TimelineEntry> timeline) {
    }

    public record OrderSummary(UUID id, String orderNumber, UUID outletId, OrderType type, OrderStatus status,
                               BigDecimal total, String currency, Instant pickupTime, Instant createdAt) {

        public static OrderSummary from(Order o) {
            return new OrderSummary(o.getId(), o.getOrderNumber(), o.getOutletId(), o.getType(), o.getStatus(),
                    o.getTotal(), o.getCurrency(), o.getPickupTime(), o.getCreatedAt());
        }
    }
}
