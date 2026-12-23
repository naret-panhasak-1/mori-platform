package com.mori.admin;

import com.mori.admin.AdminDtos.AvailabilityRequest;
import com.mori.admin.AdminDtos.CategoryDto;
import com.mori.admin.AdminDtos.CategoryRequest;
import com.mori.admin.AdminDtos.OptionAdminDto;
import com.mori.admin.AdminDtos.OptionGroupDto;
import com.mori.admin.AdminDtos.OptionGroupRequest;
import com.mori.admin.AdminDtos.OptionRequest;
import com.mori.admin.AdminDtos.ProductDto;
import com.mori.admin.AdminDtos.ProductRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.common.JsonCache;
import com.mori.common.PageResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Menu management. Products and categories are disabled (active=false), never hard-deleted. */
@RestController
@RequestMapping("/api/v1/admin/catalog")
@PreAuthorize("hasAuthority('PERM_MANAGE_PRODUCTS')")
public class AdminCatalogController {

    private final AdminCatalogService service;
    private final JsonCache cache;

    public AdminCatalogController(AdminCatalogService service, JsonCache cache) {
        this.service = service;
        this.cache = cache;
    }

    @GetMapping("/categories")
    public List<CategoryDto> categories() {
        return service.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto createCategory(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody CategoryRequest req) {
        CategoryDto result = service.createCategory(actor.id(), req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/categories/{id}")
    public CategoryDto updateCategory(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                      @Valid @RequestBody CategoryRequest req) {
        CategoryDto result = service.updateCategory(actor.id(), id, req);
        cache.evictContent();
        return result;
    }

    @GetMapping("/products")
    public PageResponse<ProductDto> products(@RequestParam(required = false) String q,
                                             @RequestParam(required = false) UUID categoryId,
                                             @RequestParam(required = false) Boolean active,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return service.listProducts(q, categoryId, active, page, size);
    }

    @GetMapping("/products/{id}")
    public ProductDto product(@PathVariable UUID id) {
        return service.getProduct(id);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDto createProduct(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody ProductRequest req) {
        ProductDto result = service.createProduct(actor.id(), req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/products/{id}")
    public ProductDto updateProduct(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                    @Valid @RequestBody ProductRequest req) {
        ProductDto result = service.updateProduct(actor.id(), id, req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/products/{id}/availability")
    public MessageResponse availability(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                        @Valid @RequestBody AvailabilityRequest req) {
        service.setAvailability(actor.id(), id, req);
        cache.evictContent();
        return new MessageResponse("Availability updated");
    }

    @GetMapping("/option-groups")
    public List<OptionGroupDto> optionGroups() {
        return service.listOptionGroups();
    }

    @PostMapping("/option-groups")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionGroupDto createGroup(@AuthenticationPrincipal AuthUser actor,
                                      @Valid @RequestBody OptionGroupRequest req) {
        OptionGroupDto result = service.createOptionGroup(actor.id(), req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/option-groups/{id}")
    public OptionGroupDto updateGroup(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                      @Valid @RequestBody OptionGroupRequest req) {
        OptionGroupDto result = service.updateOptionGroup(actor.id(), id, req);
        cache.evictContent();
        return result;
    }

    @PostMapping("/option-groups/{groupId}/options")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionAdminDto createOption(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID groupId,
                                       @Valid @RequestBody OptionRequest req) {
        OptionAdminDto result = service.createOption(actor.id(), groupId, req);
        cache.evictContent();
        return result;
    }

    @PutMapping("/options/{optionId}")
    public OptionAdminDto updateOption(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID optionId,
                                       @Valid @RequestBody OptionRequest req) {
        OptionAdminDto result = service.updateOption(actor.id(), optionId, req);
        cache.evictContent();
        return result;
    }
}
