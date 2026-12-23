package com.mori.admin;

import com.mori.admin.AdminDtos.AdminOutletDto;
import com.mori.admin.AdminDtos.OutletRequest;
import com.mori.admin.AdminDtos.StaffDto;
import com.mori.admin.AdminDtos.TableAdminDto;
import com.mori.admin.AdminDtos.TableCreateRequest;
import com.mori.admin.AdminDtos.TableUpdateRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.common.JsonCache;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/outlets")
@PreAuthorize("hasAuthority('PERM_MANAGE_OUTLETS')")
public class AdminOutletController {

    private final AdminOutletService service;
    private final JsonCache cache;

    public AdminOutletController(AdminOutletService service, JsonCache cache) {
        this.service = service;
        this.cache = cache;
    }

    @GetMapping
    public List<AdminOutletDto> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public AdminOutletDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminOutletDto create(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody OutletRequest req) {
        AdminOutletDto result = service.create(actor.id(), req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/{id}")
    public AdminOutletDto update(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                 @Valid @RequestBody OutletRequest req) {
        AdminOutletDto result = service.update(actor.id(), id, req);
        cache.evictContent();
        return result;
    }

    @GetMapping("/{id}/tables")
    public List<TableAdminDto> tables(@PathVariable UUID id) {
        return service.tables(id);
    }

    @PostMapping("/{id}/tables")
    @ResponseStatus(HttpStatus.CREATED)
    public TableAdminDto createTable(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                     @Valid @RequestBody TableCreateRequest req) {
        return service.createTable(actor.id(), id, req.label());
    }

    @PutMapping("/tables/{tableId}")
    public TableAdminDto updateTable(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID tableId,
                                     @Valid @RequestBody TableUpdateRequest req) {
        return service.setTableActive(actor.id(), tableId, req.active());
    }

    @GetMapping("/{id}/staff")
    public List<StaffDto> staff(@PathVariable UUID id) {
        return service.staff(id);
    }

    @PutMapping("/{id}/staff/{userId}")
    public MessageResponse assign(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                  @PathVariable UUID userId) {
        service.assignStaff(actor.id(), id, userId);
        return new MessageResponse("Staff assigned");
    }

    @DeleteMapping("/{id}/staff/{userId}")
    public MessageResponse unassign(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                    @PathVariable UUID userId) {
        service.unassignStaff(actor.id(), id, userId);
        return new MessageResponse("Staff unassigned");
    }
}
