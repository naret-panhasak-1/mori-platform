package com.mori.admin;

import com.mori.admin.AdminSupportDtos.AdminFaqDto;
import com.mori.admin.AdminSupportDtos.AdminTicketDetail;
import com.mori.admin.AdminSupportDtos.AdminTicketRow;
import com.mori.admin.AdminSupportDtos.ContactRequest;
import com.mori.admin.AdminSupportDtos.FaqRequest;
import com.mori.admin.AdminSupportDtos.TicketStatusRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.common.PageResponse;
import com.mori.security.AuthUser;
import com.mori.support.SupportCategory;
import com.mori.support.SupportDtos.ContactDto;
import com.mori.support.SupportDtos.ReplyRequest;
import com.mori.support.SupportStatus;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/support")
@PreAuthorize("hasAuthority('PERM_MANAGE_CUSTOMERS')")
public class AdminSupportController {

    private final AdminSupportService service;

    public AdminSupportController(AdminSupportService service) {
        this.service = service;
    }

    @GetMapping("/tickets")
    public PageResponse<AdminTicketRow> tickets(@RequestParam(required = false) SupportStatus status,
                                                @RequestParam(required = false) SupportCategory category,
                                                @RequestParam(required = false) String q,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.search(status, category, q, page, size);
    }

    @GetMapping("/tickets/{id}")
    public AdminTicketDetail ticket(@PathVariable UUID id) {
        return service.detail(id);
    }

    @PostMapping("/tickets/{id}/messages")
    public AdminTicketDetail reply(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                   @Valid @RequestBody ReplyRequest req) {
        return service.reply(actor.id(), id, req.body());
    }

    @PostMapping("/tickets/{id}/status")
    public AdminTicketDetail setStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                       @Valid @RequestBody TicketStatusRequest req) {
        return service.setStatus(actor.id(), id, req.status());
    }

    @GetMapping("/faq")
    public List<AdminFaqDto> faq() {
        return service.faq();
    }

    @PostMapping("/faq")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminFaqDto createFaq(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody FaqRequest req) {
        return service.createFaq(actor.id(), req);
    }

    @PutMapping("/faq/{id}")
    public AdminFaqDto updateFaq(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                 @Valid @RequestBody FaqRequest req) {
        return service.updateFaq(actor.id(), id, req);
    }

    @DeleteMapping("/faq/{id}")
    public MessageResponse deleteFaq(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id) {
        service.deleteFaq(actor.id(), id);
        return new MessageResponse("FAQ entry deleted");
    }

    @GetMapping("/contact")
    public ContactDto contact() {
        return service.contact();
    }

    @PutMapping("/contact")
    public ContactDto updateContact(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody ContactRequest req) {
        return service.updateContact(actor.id(), req);
    }
}
