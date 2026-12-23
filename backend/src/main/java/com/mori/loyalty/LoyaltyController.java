package com.mori.loyalty;

import com.mori.loyalty.LoyaltyDtos.LedgerEntryDto;
import com.mori.loyalty.LoyaltyDtos.LoyaltySummary;
import com.mori.security.AuthUser;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/loyalty")
public class LoyaltyController {

    private final LoyaltyService loyaltyService;

    public LoyaltyController(LoyaltyService loyaltyService) {
        this.loyaltyService = loyaltyService;
    }

    @GetMapping("/summary")
    public LoyaltySummary summary(@AuthenticationPrincipal AuthUser principal) {
        return loyaltyService.summary(principal.id());
    }

    @GetMapping("/history")
    public List<LedgerEntryDto> history(@AuthenticationPrincipal AuthUser principal,
                                        @RequestParam(defaultValue = "POINTS") BalanceType type,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return loyaltyService.history(principal.id(), type, page, size);
    }
}
