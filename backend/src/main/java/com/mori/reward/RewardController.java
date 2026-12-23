package com.mori.reward;

import com.mori.reward.RewardDtos.RewardDto;
import com.mori.reward.RewardDtos.UserRewardDto;
import com.mori.security.AuthUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rewards")
@PreAuthorize("hasRole('CUSTOMER')")
public class RewardController {

    private final RewardService rewardService;

    public RewardController(RewardService rewardService) {
        this.rewardService = rewardService;
    }

    @GetMapping
    public List<RewardDto> catalog() {
        return rewardService.catalog();
    }

    @PostMapping("/{rewardId}/redeem")
    @ResponseStatus(HttpStatus.CREATED)
    public UserRewardDto redeem(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID rewardId) {
        return rewardService.redeem(principal.id(), rewardId);
    }

    @GetMapping("/mine")
    public List<UserRewardDto> mine(@AuthenticationPrincipal AuthUser principal) {
        return rewardService.mine(principal.id());
    }
}
