package com.mori.catalog;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductOptionRepository extends JpaRepository<ProductOption, UUID> {

    List<ProductOption> findByGroupIdInAndActiveTrueOrderBySortOrderAsc(Collection<UUID> groupIds);

    List<ProductOption> findByGroupIdInOrderBySortOrderAsc(Collection<UUID> groupIds);
}
