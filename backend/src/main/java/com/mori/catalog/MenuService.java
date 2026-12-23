package com.mori.catalog;

import com.mori.catalog.CatalogDtos.CategoryMenu;
import com.mori.catalog.CatalogDtos.OptionDto;
import com.mori.catalog.CatalogDtos.OptionGroupDto;
import com.mori.catalog.CatalogDtos.ProductDetail;
import com.mori.catalog.CatalogDtos.ProductSummary;
import com.fasterxml.jackson.core.type.TypeReference;
import com.mori.common.AppException;
import com.mori.common.JsonCache;
import java.time.Duration;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MenuService {

    /** Safety net: admin edits clear the cache at once, this only bounds staleness if that ever fails. */
    private static final Duration TTL = Duration.ofMinutes(5);

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductOptionRepository options;
    private final JsonCache cache;

    public MenuService(CategoryRepository categories, ProductRepository products,
                       ProductOptionRepository options, JsonCache cache) {
        this.categories = categories;
        this.products = products;
        this.options = options;
        this.cache = cache;
    }

    /** Active menu grouped by category; products switched off at the given outlet are hidden. */
    @Transactional(readOnly = true)
    public List<CategoryMenu> menu(UUID outletId) {
        return cache.get(JsonCache.MENU + (outletId == null ? "all" : outletId), TTL,
                new TypeReference<List<CategoryMenu>>() { }, () -> loadMenu(outletId));
    }

    private List<CategoryMenu> loadMenu(UUID outletId) {
        Set<UUID> hidden = outletId == null ? Set.of() : new HashSet<>(products.findUnavailableProductIds(outletId));
        Map<UUID, List<ProductSummary>> byCategory = products.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .filter(p -> !hidden.contains(p.getId()))
                .map(MenuService::summary)
                .collect(Collectors.groupingBy(ProductSummary::categoryId, LinkedHashMap::new, Collectors.toList()));
        return categories.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .filter(c -> byCategory.containsKey(c.getId()))
                .map(c -> new CategoryMenu(c.getId(), c.getName(), byCategory.get(c.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductDetail product(UUID productId) {
        return cache.get(JsonCache.PRODUCT + productId, TTL, new TypeReference<ProductDetail>() { },
                () -> loadProduct(productId));
    }

    private ProductDetail loadProduct(UUID productId) {
        Product product = products.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> AppException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        List<OptionGroup> groups = product.getOptionGroups().stream()
                .sorted(Comparator.comparing(OptionGroup::getType).thenComparing(OptionGroup::getName))
                .toList();
        Map<UUID, List<OptionDto>> optionsByGroup = options
                .findByGroupIdInAndActiveTrueOrderBySortOrderAsc(groups.stream().map(OptionGroup::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(ProductOption::getGroupId, LinkedHashMap::new,
                        Collectors.mapping(o -> new OptionDto(o.getId(), o.getName(), o.getPriceDelta()),
                                Collectors.toList())));
        List<OptionGroupDto> groupDtos = groups.stream()
                .map(g -> new OptionGroupDto(g.getId(), g.getName(), g.getType().name(), g.getMinSelect(),
                        g.getMaxSelect(), optionsByGroup.getOrDefault(g.getId(), List.of())))
                .toList();
        return new ProductDetail(product.getId(), product.getCategoryId(), product.getName(),
                product.getDescription(), product.getImageUrl(), product.getBasePrice(), groupDtos);
    }

    @Transactional(readOnly = true)
    public List<ProductSummary> featured(UUID outletId) {
        return cache.get(JsonCache.FEATURED + (outletId == null ? "all" : outletId), TTL,
                new TypeReference<List<ProductSummary>>() { }, () -> loadFeatured(outletId));
    }

    private List<ProductSummary> loadFeatured(UUID outletId) {
        Set<UUID> hidden = outletId == null ? Set.of() : new HashSet<>(products.findUnavailableProductIds(outletId));
        return products.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .filter(Product::isFeatured)
                .filter(p -> !hidden.contains(p.getId()))
                .map(MenuService::summary)
                .toList();
    }

    private static ProductSummary summary(Product p) {
        return new ProductSummary(p.getId(), p.getCategoryId(), p.getName(), p.getDescription(),
                p.getImageUrl(), p.getBasePrice(), p.isFeatured());
    }
}
