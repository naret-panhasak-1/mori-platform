package com.mori.admin;

import com.mori.admin.AdminDtos.AdminPromotionDto;
import com.mori.admin.AdminDtos.AdminRewardDto;
import com.mori.admin.AdminDtos.BannerAdminDto;
import com.mori.admin.AdminDtos.BannerRequest;
import com.mori.admin.AdminDtos.LoyaltyRulesDto;
import com.mori.admin.AdminDtos.LoyaltyRulesRequest;
import com.mori.admin.AdminDtos.PromotionRequest;
import com.mori.admin.AdminDtos.RewardRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminMarketingController {

    private final AdminMarketingService service;

    public AdminMarketingController(AdminMarketingService service) {
        this.service = service;
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @GetMapping("/promotions")
    public List<AdminPromotionDto> promotions() {
        return service.listPromotions();
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @PostMapping("/promotions")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminPromotionDto createPromotion(@AuthenticationPrincipal AuthUser actor,
                                             @Valid @RequestBody PromotionRequest req) {
        return service.createPromotion(actor.id(), req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @PutMapping("/promotions/{id}")
    public AdminPromotionDto updatePromotion(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                             @Valid @RequestBody PromotionRequest req) {
        return service.updatePromotion(actor.id(), id, req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @GetMapping("/rewards")
    public List<AdminRewardDto> rewards() {
        return service.listRewards();
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @PostMapping("/rewards")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminRewardDto createReward(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody RewardRequest req) {
        return service.createReward(actor.id(), req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @PutMapping("/rewards/{id}")
    public AdminRewardDto updateReward(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                       @Valid @RequestBody RewardRequest req) {
        return service.updateReward(actor.id(), id, req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @GetMapping("/banners")
    public List<BannerAdminDto> banners() {
        return service.listBanners();
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @PostMapping("/banners")
    @ResponseStatus(HttpStatus.CREATED)
    public BannerAdminDto createBanner(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody BannerRequest req) {
        return service.createBanner(actor.id(), req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @PutMapping("/banners/{id}")
    public BannerAdminDto updateBanner(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                       @Valid @RequestBody BannerRequest req) {
        return service.updateBanner(actor.id(), id, req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
    @DeleteMapping("/banners/{id}")
    public MessageResponse deleteBanner(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id) {
        service.deleteBanner(actor.id(), id);
        return new MessageResponse("Banner deleted");
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @GetMapping("/loyalty/rules")
    public LoyaltyRulesDto loyaltyRules() {
        return service.loyaltyRules();
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @PutMapping("/loyalty/rules")
    public LoyaltyRulesDto updateLoyaltyRules(@AuthenticationPrincipal AuthUser actor,
                                              @Valid @RequestBody LoyaltyRulesRequest req) {
        return service.updateLoyaltyRules(actor.id(), req);
    }
}
