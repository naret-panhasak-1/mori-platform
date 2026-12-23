package com.mori.segment;

import com.mori.common.PageResponse;
import com.mori.security.AuthUser;
import com.mori.segment.SegmentDtos.PreviewDto;
import com.mori.segment.SegmentDtos.PreviewRequest;
import com.mori.segment.SegmentDtos.SegmentCustomerDto;
import com.mori.segment.SegmentDtos.SegmentDto;
import com.mori.segment.SegmentDtos.SegmentRequest;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/admin/segments")
@PreAuthorize("hasAuthority('PERM_MANAGE_CUSTOMERS')")
public class SegmentController {

    private final SegmentService service;

    public SegmentController(SegmentService service) {
        this.service = service;
    }

    @GetMapping
    public List<SegmentDto> list() {
        return service.list();
    }

    @PostMapping("/preview")
    public PreviewDto preview(@Valid @RequestBody PreviewRequest req) {
        return service.preview(req.rules());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SegmentDto create(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody SegmentRequest req) {
        return service.create(actor.id(), req);
    }

    @PutMapping("/{id}")
    public SegmentDto update(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                             @Valid @RequestBody SegmentRequest req) {
        return service.update(actor.id(), id, req);
    }

    @GetMapping("/{id}/customers")
    public PageResponse<SegmentCustomerDto> customers(@PathVariable UUID id,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return service.customers(id, page, size);
    }
}
