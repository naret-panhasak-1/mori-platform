package com.mori.membership;

import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.membership.MembershipDtos.CardDto;
import com.mori.membership.MembershipDtos.CardTransactionDto;
import com.mori.membership.MembershipDtos.LinkCardRequest;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/membership/cards")
@PreAuthorize("hasRole('CUSTOMER')")
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CardDto link(@AuthenticationPrincipal AuthUser principal, @Valid @RequestBody LinkCardRequest request) {
        return membershipService.link(principal.id(), request.cardNumber(), request.pin());
    }

    @GetMapping
    public List<CardDto> list(@AuthenticationPrincipal AuthUser principal) {
        return membershipService.list(principal.id());
    }

    @PostMapping("/{cardId}/default")
    public CardDto setDefault(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID cardId) {
        return membershipService.setDefault(principal.id(), cardId);
    }

    @DeleteMapping("/{cardId}")
    public MessageResponse unlink(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID cardId) {
        membershipService.unlink(principal.id(), cardId);
        return new MessageResponse("Card unlinked");
    }

    @GetMapping("/{cardId}/transactions")
    public List<CardTransactionDto> transactions(@AuthenticationPrincipal AuthUser principal,
                                                 @PathVariable UUID cardId,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return membershipService.history(principal.id(), cardId, page, size);
    }
}
