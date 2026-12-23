package com.mori.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record ProductSummary(UUID id, UUID categoryId, String name, String description, String imageUrl,
                                 BigDecimal basePrice, boolean featured) {
    }

    public record CategoryMenu(UUID id, String name, List<ProductSummary> products) {
    }

    public record OptionDto(UUID id, String name, BigDecimal priceDelta) {
    }

    public record OptionGroupDto(UUID id, String name, String type, int minSelect, int maxSelect,
                                 List<OptionDto> options) {
    }

    public record ProductDetail(UUID id, UUID categoryId, String name, String description, String imageUrl,
                                BigDecimal basePrice, List<OptionGroupDto> optionGroups) {
    }
}
