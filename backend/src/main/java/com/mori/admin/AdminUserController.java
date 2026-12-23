package com.mori.admin;

import com.mori.admin.AdminDtos.AdminUserDto;
import com.mori.admin.AdminDtos.CreateStaffRequest;
import com.mori.admin.AdminDtos.ResetPasswordRequest;
import com.mori.admin.AdminDtos.StaffStatusRequest;
import com.mori.admin.AdminDtos.UpdateStaffRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.common.PageResponse;
import com.mori.security.AuthUser;
import com.mori.user.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasAuthority('PERM_MANAGE_ADMINS')")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AdminUserDto> list(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) UserRole role,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return service.list(q, role, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUserDto create(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody CreateStaffRequest req) {
        return service.create(actor.id(), req);
    }

    @PutMapping("/{id}")
    public AdminUserDto update(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                               @Valid @RequestBody UpdateStaffRequest req) {
        return service.update(actor.id(), id, req);
    }

    @PostMapping("/{id}/status")
    public AdminUserDto setStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                  @Valid @RequestBody StaffStatusRequest req) {
        return service.setStatus(actor.id(), id, req.status());
    }

    @PostMapping("/{id}/reset-password")
    public MessageResponse resetPassword(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                         @Valid @RequestBody ResetPasswordRequest req) {
        service.resetPassword(actor.id(), id, req.newPassword());
        return new MessageResponse("Password reset; the user's sessions were ended");
    }
}
