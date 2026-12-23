package com.mori.support;

import com.mori.security.AuthUser;
import com.mori.support.SupportDtos.ContactDto;
import com.mori.support.SupportDtos.CreateTicketRequest;
import com.mori.support.SupportDtos.FaqDto;
import com.mori.support.SupportDtos.ReplyRequest;
import com.mori.support.SupportDtos.TicketDetailDto;
import com.mori.support.SupportDtos.TicketSummaryDto;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support")
@PreAuthorize("hasRole('CUSTOMER')")
public class SupportController {

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @GetMapping("/faq")
    public List<FaqDto> faq() {
        return supportService.faq();
    }

    @GetMapping("/contact")
    public ContactDto contact() {
        return supportService.contact();
    }

    @GetMapping("/tickets")
    public List<TicketSummaryDto> tickets(@AuthenticationPrincipal AuthUser principal) {
        return supportService.list(principal.id());
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetailDto create(@AuthenticationPrincipal AuthUser principal,
                                  @Valid @RequestBody CreateTicketRequest request) {
        return supportService.create(principal.id(), request);
    }

    @GetMapping("/tickets/{id}")
    public TicketDetailDto get(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID id) {
        return supportService.get(principal.id(), id);
    }

    @PostMapping("/tickets/{id}/messages")
    public TicketDetailDto reply(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID id,
                                 @Valid @RequestBody ReplyRequest request) {
        return supportService.reply(principal.id(), id, request.body());
    }

    @PostMapping("/tickets/{id}/close")
    public TicketDetailDto close(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID id) {
        return supportService.close(principal.id(), id);
    }
}
