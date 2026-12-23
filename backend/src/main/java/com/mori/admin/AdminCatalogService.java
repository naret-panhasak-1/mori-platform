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
import com.mori.audit.AuditService;
import com.mori.catalog.Category;
import com.mori.catalog.CategoryRepository;
import com.mori.catalog.OptionGroup;
import com.mori.catalog.OptionGroupRepository;
import com.mori.catalog.Product;
import com.mori.catalog.ProductOption;
import com.mori.catalog.ProductOptionRepository;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.outlet.OutletRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCatalogService {

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final OptionGroupRepository groups;
    private final ProductOptionRepository options;
    private final OutletRepository outlets;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminCatalogService(CategoryRepository categories, ProductRepository products,
                               OptionGroupRepository groups, ProductOptionRepository options,
                               OutletRepository outlets, JdbcTemplate jdbc, AuditService audit) {
        this.categories = categories;
        this.products = products;
        this.groups = groups;
        this.options = options;
        this.outlets = outlets;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------- categories ----------
    @Transactional(readOnly = true)
    public List<CategoryDto> listCategories() {
        return categories.findAll(Sort.by("sortOrder", "name")).stream().map(AdminCatalogService::categoryDto).toList();
    }

    @Transactional
    public CategoryDto createCategory(UUID actor, CategoryRequest req) {
        Category c = new Category();
        apply(c, req);
        c = categories.save(c);
        audit.record(actor, "CATEGORY_CREATE", "Category", c.getId(), null, audit.snapshot(c));
        return categoryDto(c);
    }

    @Transactional
    public CategoryDto updateCategory(UUID actor, UUID id, CategoryRequest req) {
        Category c = categories.findById(id)
                .orElseThrow(() -> AppException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
        Map<String, Object> before = audit.snapshot(c);
        apply(c, req);
        c = categories.save(c);
        audit.record(actor, "CATEGORY_UPDATE", "Category", id, before, audit.snapshot(c));
        return categoryDto(c);
    }

    // ---------- products ----------
    @Transactional(readOnly = true)
    public PageResponse<ProductDto> listProducts(String q, UUID categoryId, Boolean active, int page, int size) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                ps.add(cb.like(cb.lower(root.get("name")), "%" + q.trim().toLowerCase() + "%"));
            }
            if (categoryId != null) {
                ps.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (active != null) {
                ps.add(cb.equal(root.get("active"), active));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = products.findAll(spec, PageRequest.of(Math.max(page, 0), clamp(size),
                Sort.by("sortOrder", "name")));
        return PageResponse.of(result, AdminCatalogService::productDto);
    }

    @Transactional(readOnly = true)
    public ProductDto getProduct(UUID id) {
        return productDto(loadProduct(id));
    }

    @Transactional
    public ProductDto createProduct(UUID actor, ProductRequest req) {
        Product p = new Product();
        applyProduct(p, req);
        p = products.save(p);
        audit.record(actor, "PRODUCT_CREATE", "Product", p.getId(), null, productSnapshot(p));
        return productDto(p);
    }

    @Transactional
    public ProductDto updateProduct(UUID actor, UUID id, ProductRequest req) {
        Product p = loadProduct(id);
        Map<String, Object> before = productSnapshot(p);
        applyProduct(p, req);
        p = products.save(p);
        audit.record(actor, "PRODUCT_UPDATE", "Product", id, before, productSnapshot(p));
        return productDto(p);
    }

    @Transactional
    public void setAvailability(UUID actor, UUID productId, AvailabilityRequest req) {
        loadProduct(productId);
        outlets.findById(req.outletId())
                .orElseThrow(() -> AppException.notFound("OUTLET_NOT_FOUND", "Outlet not found"));
        jdbc.update("insert into outlet_product_availability (outlet_id, product_id, available) values (?, ?, ?) "
                + "on conflict (outlet_id, product_id) do update set available = excluded.available",
                req.outletId(), productId, req.available());
        audit.record(actor, "PRODUCT_AVAILABILITY", "Product", productId, null,
                Map.of("outletId", req.outletId(), "available", req.available()));
    }

    // ---------- option groups and options ----------
    @Transactional(readOnly = true)
    public List<OptionGroupDto> listOptionGroups() {
        List<OptionGroup> all = groups.findAll(Sort.by("name"));
        Map<UUID, List<OptionAdminDto>> byGroup = options
                .findByGroupIdInOrderBySortOrderAsc(all.stream().map(OptionGroup::getId).toList()).stream()
                .collect(Collectors.groupingBy(ProductOption::getGroupId,
                        Collectors.mapping(AdminCatalogService::optionDto, Collectors.toList())));
        return all.stream().sorted(Comparator.comparing(OptionGroup::getType).thenComparing(OptionGroup::getName))
                .map(g -> new OptionGroupDto(g.getId(), g.getName(), g.getType(), g.getMinSelect(),
                        g.getMaxSelect(), byGroup.getOrDefault(g.getId(), List.of())))
                .toList();
    }

    @Transactional
    public OptionGroupDto createOptionGroup(UUID actor, OptionGroupRequest req) {
        OptionGroup g = new OptionGroup();
        applyGroup(g, req);
        g = groups.save(g);
        audit.record(actor, "OPTION_GROUP_CREATE", "OptionGroup", g.getId(), null, audit.snapshot(g));
        return new OptionGroupDto(g.getId(), g.getName(), g.getType(), g.getMinSelect(), g.getMaxSelect(), List.of());
    }

    @Transactional
    public OptionGroupDto updateOptionGroup(UUID actor, UUID id, OptionGroupRequest req) {
        OptionGroup g = loadGroup(id);
        Map<String, Object> before = audit.snapshot(g);
        applyGroup(g, req);
        g = groups.save(g);
        audit.record(actor, "OPTION_GROUP_UPDATE", "OptionGroup", id, before, audit.snapshot(g));
        List<OptionAdminDto> opts = options.findByGroupIdInOrderBySortOrderAsc(List.of(id)).stream()
                .map(AdminCatalogService::optionDto).toList();
        return new OptionGroupDto(g.getId(), g.getName(), g.getType(), g.getMinSelect(), g.getMaxSelect(), opts);
    }

    @Transactional
    public OptionAdminDto createOption(UUID actor, UUID groupId, OptionRequest req) {
        loadGroup(groupId);
        ProductOption o = new ProductOption();
        o.setGroupId(groupId);
        applyOption(o, req);
        o = options.save(o);
        audit.record(actor, "OPTION_CREATE", "Option", o.getId(), null, audit.snapshot(o));
        return optionDto(o);
    }

    @Transactional
    public OptionAdminDto updateOption(UUID actor, UUID optionId, OptionRequest req) {
        ProductOption o = options.findById(optionId)
                .orElseThrow(() -> AppException.notFound("OPTION_NOT_FOUND", "Option not found"));
        Map<String, Object> before = audit.snapshot(o);
        applyOption(o, req);
        o = options.save(o);
        audit.record(actor, "OPTION_UPDATE", "Option", optionId, before, audit.snapshot(o));
        return optionDto(o);
    }

    // ---------- helpers ----------
    private Product loadProduct(UUID id) {
        return products.findById(id).orElseThrow(() -> AppException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
    }

    private OptionGroup loadGroup(UUID id) {
        return groups.findById(id)
                .orElseThrow(() -> AppException.notFound("OPTION_GROUP_NOT_FOUND", "Option group not found"));
    }

    private void apply(Category c, CategoryRequest req) {
        c.setName(req.name().trim());
        c.setSortOrder(req.sortOrder());
        if (req.active() != null) {
            c.setActive(req.active());
        }
    }

    private void applyProduct(Product p, ProductRequest req) {
        if (!categories.existsById(req.categoryId())) {
            throw AppException.badRequest("CATEGORY_NOT_FOUND", "Category not found");
        }
        Set<UUID> groupIds = new LinkedHashSet<>(req.optionGroupIds() == null ? List.of() : req.optionGroupIds());
        List<OptionGroup> found = groups.findAllById(groupIds);
        if (found.size() != groupIds.size()) {
            throw AppException.badRequest("OPTION_GROUP_NOT_FOUND", "One or more option groups do not exist");
        }
        p.setCategoryId(req.categoryId());
        p.setName(req.name().trim());
        p.setDescription(req.description());
        p.setImageUrl(req.imageUrl());
        p.setBasePrice(req.basePrice());
        p.setFeatured(req.featured());
        p.setSortOrder(req.sortOrder());
        if (req.active() != null) {
            p.setActive(req.active());
        }
        p.getOptionGroups().clear();
        p.getOptionGroups().addAll(found);
    }

    private static void applyGroup(OptionGroup g, OptionGroupRequest req) {
        if (req.maxSelect() < req.minSelect()) {
            throw AppException.badRequest("INVALID_SELECTION_RANGE", "maxSelect must be at least minSelect");
        }
        g.setName(req.name().trim());
        g.setType(req.type());
        g.setMinSelect(req.minSelect());
        g.setMaxSelect(req.maxSelect());
    }

    private static void applyOption(ProductOption o, OptionRequest req) {
        o.setName(req.name().trim());
        o.setPriceDelta(req.priceDelta());
        o.setSortOrder(req.sortOrder());
        if (req.active() != null) {
            o.setActive(req.active());
        }
    }

    private Map<String, Object> productSnapshot(Product p) {
        Map<String, Object> snapshot = audit.snapshot(p);
        snapshot.put("optionGroupIds", p.getOptionGroups().stream().map(OptionGroup::getId).toList());
        return snapshot;
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    private static CategoryDto categoryDto(Category c) {
        return new CategoryDto(c.getId(), c.getName(), c.getSortOrder(), c.isActive());
    }

    private static ProductDto productDto(Product p) {
        return new ProductDto(p.getId(), p.getCategoryId(), p.getName(), p.getDescription(), p.getImageUrl(),
                p.getBasePrice(), p.isActive(), p.isFeatured(), p.getSortOrder(),
                p.getOptionGroups().stream().map(OptionGroup::getId).toList());
    }

    private static OptionAdminDto optionDto(ProductOption o) {
        return new OptionAdminDto(o.getId(), o.getGroupId(), o.getName(), o.getPriceDelta(), o.getSortOrder(),
                o.isActive());
    }
}
