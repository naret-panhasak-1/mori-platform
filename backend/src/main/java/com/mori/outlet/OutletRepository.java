package com.mori.outlet;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutletRepository extends JpaRepository<Outlet, UUID> {

    List<Outlet> findByStatusOrderByNameAsc(OutletStatus status);
}
