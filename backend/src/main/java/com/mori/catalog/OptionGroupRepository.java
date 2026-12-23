package com.mori.catalog;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OptionGroupRepository extends JpaRepository<OptionGroup, UUID> {
}
