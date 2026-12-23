package com.mori.home;

import com.mori.home.HomeDtos.HomeResponse;
import com.mori.security.AuthUser;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/home")
@PreAuthorize("hasRole('CUSTOMER')")
public class HomeController {

    private final HomeService homeService;

    public HomeController(HomeService homeService) {
        this.homeService = homeService;
    }

    @GetMapping
    public HomeResponse home(@AuthenticationPrincipal AuthUser principal,
                             @RequestParam(required = false) UUID outletId) {
        return homeService.home(principal.id(), outletId);
    }
}
