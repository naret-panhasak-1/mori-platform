package com.mori.admin;

import com.mori.admin.AdminDtos.DashboardResponse;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasAuthority('PERM_VIEW_REPORTS')")
public class AdminDashboardController {

    private final AdminDashboardService service;

    public AdminDashboardController(AdminDashboardService service) {
        this.service = service;
    }

    @GetMapping
    public DashboardResponse dashboard(@RequestParam(defaultValue = "7") int days,
                                       @RequestParam(required = false) UUID outletId) {
        return service.dashboard(days, outletId);
    }
}
