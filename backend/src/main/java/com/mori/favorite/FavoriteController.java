package com.mori.favorite;

import com.mori.catalog.CatalogDtos.ProductSummary;
import com.mori.security.AuthUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/favorites")
@PreAuthorize("hasRole('CUSTOMER')")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @GetMapping
    public List<ProductSummary> list(@AuthenticationPrincipal AuthUser principal,
                                     @RequestParam(required = false) UUID outletId) {
        return favoriteService.list(principal.id(), outletId);
    }

    @GetMapping("/ids")
    public List<UUID> ids(@AuthenticationPrincipal AuthUser principal) {
        return favoriteService.ids(principal.id());
    }

    @PutMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID productId) {
        favoriteService.add(principal.id(), productId);
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID productId) {
        favoriteService.remove(principal.id(), productId);
    }
}
