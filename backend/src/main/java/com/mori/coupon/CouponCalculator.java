package com.mori.coupon;

import com.mori.order.OrderDtos.QuotedItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The money rules of a coupon, kept pure so they can be tested without a database. */
public final class CouponCalculator {

    private CouponCalculator() {
    }

    /** Total of the cart lines the coupon applies to. An empty restriction means every line qualifies. */
    public static BigDecimal eligibleSubtotal(Set<UUID> restrictedProducts, List<QuotedItem> items) {
        return items.stream()
                .filter(i -> restrictedProducts.isEmpty() || restrictedProducts.contains(i.productId()))
                .map(QuotedItem::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The discount for a priced cart: a percentage or fixed amount of the qualifying lines, never more than
     * those lines cost and never more than what is still left to pay after other discounts.
     *
     * @param remaining what is left to pay after the promotion and reward voucher
     */
    public static BigDecimal discount(CouponType type, BigDecimal value, Set<UUID> restrictedProducts,
                                      List<QuotedItem> items, BigDecimal remaining) {
        BigDecimal eligible = eligibleSubtotal(restrictedProducts, items);
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        if (eligible.signum() <= 0 || remaining.signum() <= 0) {
            return zero;
        }
        BigDecimal raw = type == CouponType.PERCENT_DISCOUNT
                ? eligible.multiply(value).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : value;
        return raw.min(eligible).min(remaining).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
