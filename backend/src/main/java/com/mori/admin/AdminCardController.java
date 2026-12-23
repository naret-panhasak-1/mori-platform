package com.mori.admin;

import com.mori.admin.AdminDtos.AdminCardDto;
import com.mori.admin.AdminDtos.CardAdjustRequest;
import com.mori.admin.AdminDtos.CardStatusRequest;
import com.mori.admin.AdminDtos.IssueCardRequest;
import com.mori.common.PageResponse;
import com.mori.membership.CardStatus;
import com.mori.membership.MembershipDtos.CardTransactionDto;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/admin/cards")
@PreAuthorize("hasAuthority('PERM_MANAGE_CUSTOMERS')")
public class AdminCardController {

    private final AdminCardService service;

    public AdminCardController(AdminCardService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCardDto issue(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody IssueCardRequest req) {
        return service.issue(actor.id(), req);
    }

    @GetMapping
    public PageResponse<AdminCardDto> search(@RequestParam(required = false) String last4,
                                             @RequestParam(required = false) CardStatus status,
                                             @RequestParam(required = false) Boolean linked,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return service.search(last4, status, linked, page, size);
    }

    @PostMapping("/{id}/status")
    public AdminCardDto setStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                  @Valid @RequestBody CardStatusRequest req) {
        return service.setStatus(actor.id(), id, req);
    }

    @PostMapping("/{id}/adjust")
    public AdminCardDto adjust(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                               @Valid @RequestBody CardAdjustRequest req) {
        return service.adjust(actor.id(), id, req);
    }

    @GetMapping("/{id}/transactions")
    public List<CardTransactionDto> transactions(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "50") int size) {
        return service.transactions(id, page, size);
    }
}
