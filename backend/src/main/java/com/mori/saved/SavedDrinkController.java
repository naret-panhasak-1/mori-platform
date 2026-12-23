package com.mori.saved;

import com.mori.saved.SavedDrinkDtos.SavedDrinkDto;
import com.mori.saved.SavedDrinkDtos.SavedDrinkRequest;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/saved-drinks")
@PreAuthorize("hasRole('CUSTOMER')")
public class SavedDrinkController {

    private final SavedDrinkService service;

    public SavedDrinkController(SavedDrinkService service) {
        this.service = service;
    }

    @GetMapping
    public List<SavedDrinkDto> list(@AuthenticationPrincipal AuthUser principal) {
        return service.list(principal.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SavedDrinkDto create(@AuthenticationPrincipal AuthUser principal,
                                @Valid @RequestBody SavedDrinkRequest request) {
        return service.create(principal.id(), request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID id) {
        service.delete(principal.id(), id);
    }
}
