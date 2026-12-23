package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.admin.AdminDtos.AdminPromotionDto;
import com.mori.admin.AdminDtos.BannerRequest;
import com.mori.admin.AdminDtos.PromotionRequest;
import com.mori.audit.AuditService;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.home.BannerRepository;
import com.mori.outlet.OutletRepository;
import com.mori.promotion.PromotionRepository;
import com.mori.promotion.PromotionType;
import com.mori.reward.RewardRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminMarketingServiceTest {

    private final PromotionRepository promotions = mock(PromotionRepository.class);
    private final AdminMarketingService service = new AdminMarketingService(promotions,
            mock(RewardRepository.class), mock(BannerRepository.class), mock(ProductRepository.class),
            mock(OutletRepository.class), mock(JdbcTemplate.class), mock(AuditService.class));

    private final UUID actor = UUID.randomUUID();

    private static PromotionRequest request(PromotionType type, String value, Instant start, Instant end) {
        return new PromotionRequest("  Weekend deal ", "desc", null, type, new BigDecimal(value), BigDecimal.ZERO,
                false, null, start, end, true, null, null);
    }

    private static PromotionRequest valid(PromotionType type, String value) {
        Instant now = Instant.now();
        return request(type, value, now, now.plus(Duration.ofDays(1)));
    }

    private void assertRejected(PromotionRequest req, String code) {
        AppException ex = assertThrows(AppException.class, () -> service.createPromotion(actor, req));
        assertEquals(code, ex.getCode());
    }

    @Test
    void percentageAboveOneHundredIsRejected() {
        assertRejected(valid(PromotionType.PERCENT_DISCOUNT, "150"), "INVALID_VALUE");
    }

    @Test
    void zeroPercentageIsRejected() {
        assertRejected(valid(PromotionType.PERCENT_DISCOUNT, "0"), "INVALID_VALUE");
    }

    @Test
    void fixedDiscountMustBePositive() {
        assertRejected(valid(PromotionType.FIXED_DISCOUNT, "0"), "INVALID_VALUE");
    }

    @Test
    void bonusPointsMustBeWholeNumbers() {
        assertRejected(valid(PromotionType.BONUS_POINTS, "10.5"), "INVALID_VALUE");
    }

    @Test
    void endMustBeAfterStart() {
        Instant now = Instant.now();
        assertRejected(request(PromotionType.PERCENT_DISCOUNT, "10", now, now.minus(Duration.ofHours(1))),
                "INVALID_DATES");
    }

    @Test
    void validPromotionIsSavedWithTrimmedTitle() {
        when(promotions.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        AdminPromotionDto created = service.createPromotion(actor, valid(PromotionType.PERCENT_DISCOUNT, "10"));

        assertEquals("Weekend deal", created.title());
        assertEquals(PromotionType.PERCENT_DISCOUNT, created.type());
    }

    @Test
    void bannerEndMustBeAfterStart() {
        Instant now = Instant.now();
        BannerRequest req = new BannerRequest("Title", null, "https://example.com/a.png", null, 1, true, now,
                now.minus(Duration.ofDays(1)));
        AppException ex = assertThrows(AppException.class, () -> service.createBanner(actor, req));
        assertEquals("INVALID_DATES", ex.getCode());
    }
}
