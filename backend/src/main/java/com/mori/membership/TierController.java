package com.mori.membership;

import com.mori.membership.TierDtos.TierStandingDto;
import com.mori.security.AuthUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/membership/tier")
@PreAuthorize("hasRole('CUSTOMER')")
public class TierController {

    private final TierService tierService;

    public TierController(TierService tierService) {
        this.tierService = tierService;
    }

    @GetMapping
    public TierStandingDto standing(@AuthenticationPrincipal AuthUser principal) {
        return tierService.standing(principal.id());
    }
}
