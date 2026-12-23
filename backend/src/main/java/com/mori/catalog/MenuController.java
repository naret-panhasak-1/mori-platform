package com.mori.catalog;

import com.mori.catalog.CatalogDtos.CategoryMenu;
import com.mori.catalog.CatalogDtos.ProductDetail;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/menu")
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping
    public List<CategoryMenu> menu(@RequestParam(required = false) UUID outletId) {
        return menuService.menu(outletId);
    }

    @GetMapping("/products/{productId}")
    public ProductDetail product(@PathVariable UUID productId) {
        return menuService.product(productId);
    }
}
