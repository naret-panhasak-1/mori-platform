package com.mori.home;

import com.mori.home.HomeDtos.AppConfigResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public: called by the splash screen before the user logs in. */
@RestController
@RequestMapping("/api/v1/app")
public class AppConfigController {

    private final AppConfigService appConfigService;

    public AppConfigController(AppConfigService appConfigService) {
        this.appConfigService = appConfigService;
    }

    @GetMapping("/config")
    public AppConfigResponse config(@RequestParam(required = false) String market,
                                    @RequestParam(required = false) String version) {
        return appConfigService.get(market, version);
    }
}
