package com.mori.coupon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mori.order.OrderDtos.QuotedItem;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CouponCalculatorTest {

    private final UUID tea = UUID.randomUUID();
    private final UUID coffee = UUID.randomUUID();

    private static QuotedItem line(UUID product, String total) {
        BigDecimal t = new BigDecimal(total);
        return new QuotedItem(product, "Drink", 1, t, t, List.of(), null);
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void percentageOfTheWholeCart() {
        BigDecimal result = CouponCalculator.discount(CouponType.PERCENT_DISCOUNT, d("10"), Set.of(),
                List.of(line(tea, "5.00"), line(coffee, "5.00")), d("10.00"));
        assertEquals(d("1.00"), result);
    }

    @Test
    void percentageOnlyCountsQualifyingProducts() {
        BigDecimal result = CouponCalculator.discount(CouponType.PERCENT_DISCOUNT, d("50"), Set.of(tea),
                List.of(line(tea, "4.00"), line(coffee, "6.00")), d("10.00"));
        assertEquals(d("2.00"), result);
    }

    @Test
    void fixedAmountIsCappedByQualifyingLines() {
        BigDecimal result = CouponCalculator.discount(CouponType.FIXED_DISCOUNT, d("5.00"), Set.of(tea),
                List.of(line(tea, "3.00"), line(coffee, "6.00")), d("9.00"));
        assertEquals(d("3.00"), result);
    }

    @Test
    void neverExceedsWhatIsLeftToPay() {
        BigDecimal result = CouponCalculator.discount(CouponType.FIXED_DISCOUNT, d("5.00"), Set.of(),
                List.of(line(tea, "8.00")), d("2.50"));
        assertEquals(d("2.50"), result);
    }

    @Test
    void noQualifyingItemOrNothingLeftMeansNoDiscount() {
        assertEquals(d("0.00"), CouponCalculator.discount(CouponType.FIXED_DISCOUNT, d("1.00"), Set.of(coffee),
                List.of(line(tea, "4.00")), d("4.00")));
        assertEquals(d("0.00"), CouponCalculator.discount(CouponType.PERCENT_DISCOUNT, d("20"), Set.of(),
                List.of(line(tea, "4.00")), d("0.00")));
    }

    @Test
    void percentageRoundsToTheCent() {
        assertEquals(d("0.67"), CouponCalculator.discount(CouponType.PERCENT_DISCOUNT, d("15"), Set.of(),
                List.of(line(tea, "4.45")), d("4.45")));
    }
}
