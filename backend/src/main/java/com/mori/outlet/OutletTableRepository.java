package com.mori.outlet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutletTableRepository extends JpaRepository<OutletTable, UUID> {

    Optional<OutletTable> findByQrToken(String qrToken);

    List<OutletTable> findByOutletIdOrderByLabelAsc(UUID outletId);

    boolean existsByOutletIdAndLabel(UUID outletId, String label);
}
