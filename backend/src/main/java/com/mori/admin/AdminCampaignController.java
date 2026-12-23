package com.mori.admin;

import com.mori.admin.AdminDtos.CampaignDto;
import com.mori.admin.AdminDtos.CampaignRequest;
import com.mori.common.PageResponse;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/campaigns")
@PreAuthorize("hasAuthority('PERM_SEND_NOTIFICATIONS')")
public class AdminCampaignController {

    private final AdminCampaignService service;

    public AdminCampaignController(AdminCampaignService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CampaignDto create(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody CampaignRequest req) {
        return service.create(actor.id(), req);
    }

    @GetMapping
    public PageResponse<CampaignDto> list(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @PostMapping("/{id}/cancel")
    public CampaignDto cancel(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id) {
        return service.cancel(actor.id(), id);
    }
}
