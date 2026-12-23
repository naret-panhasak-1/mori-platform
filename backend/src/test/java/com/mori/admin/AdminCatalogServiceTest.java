package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.admin.AdminDtos.OptionGroupRequest;
import com.mori.admin.AdminDtos.ProductDto;
import com.mori.admin.AdminDtos.ProductRequest;
import com.mori.audit.AuditService;
import com.mori.catalog.CategoryRepository;
import com.mori.catalog.OptionGroup;
import com.mori.catalog.OptionGroupRepository;
import com.mori.catalog.OptionGroupType;
import com.mori.catalog.ProductOptionRepository;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.outlet.OutletRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminCatalogServiceTest {

    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final OptionGroupRepository groups = mock(OptionGroupRepository.class);
    private final AdminCatalogService service = new AdminCatalogService(categories, products, groups,
            mock(ProductOptionRepository.class), mock(OutletRepository.class), mock(JdbcTemplate.class),
            mock(AuditService.class));

    private final UUID actor = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();

    private ProductRequest product(List<UUID> groupIds) {
        return new ProductRequest(categoryId, " Taro Milk Tea ", "desc", null, new BigDecimal("3.50"), true, 1, null,
                groupIds);
    }

    @Test
    void optionGroupMaxMustNotBeBelowMin() {
        AppException ex = assertThrows(AppException.class,
                () -> service.createOptionGroup(actor, new OptionGroupRequest("Toppings", OptionGroupType.TOPPING, 3, 2)));
        assertEquals("INVALID_SELECTION_RANGE", ex.getCode());
    }

    @Test
    void productNeedsAnExistingCategory() {
        when(categories.existsById(categoryId)).thenReturn(false);
        AppException ex = assertThrows(AppException.class, () -> service.createProduct(actor, product(List.of())));
        assertEquals("CATEGORY_NOT_FOUND", ex.getCode());
    }

    @Test
    void productRejectsUnknownOptionGroups() {
        when(categories.existsById(categoryId)).thenReturn(true);
        when(groups.findAllById(any())).thenReturn(List.of());
        AppException ex = assertThrows(AppException.class,
                () -> service.createProduct(actor, product(List.of(UUID.randomUUID()))));
        assertEquals("OPTION_GROUP_NOT_FOUND", ex.getCode());
    }

    @Test
    void productIsCreatedWithItsOptionGroups() {
        OptionGroup size = new OptionGroup();
        size.setId(UUID.randomUUID());
        when(categories.existsById(categoryId)).thenReturn(true);
        when(groups.findAllById(any())).thenReturn(List.of(size));
        when(products.save(any())).thenAnswer(i -> i.getArgument(0));

        ProductDto created = service.createProduct(actor, product(List.of(size.getId())));

        assertEquals("Taro Milk Tea", created.name());
        assertEquals(new BigDecimal("3.50"), created.basePrice());
        assertEquals(List.of(size.getId()), created.optionGroupIds());
        assertEquals(true, created.active());
    }
}
