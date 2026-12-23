package com.mori.catalog;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    List<Product> findByActiveTrueOrderBySortOrderAscNameAsc();

    @Query(value = "select product_id from outlet_product_availability "
            + "where outlet_id = :outletId and available = false", nativeQuery = true)
    List<UUID> findUnavailableProductIds(@Param("outletId") UUID outletId);
}
