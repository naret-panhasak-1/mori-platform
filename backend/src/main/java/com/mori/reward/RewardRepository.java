package com.mori.reward;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardRepository extends JpaRepository<Reward, UUID> {

    List<Reward> findByActiveTrueOrderByCostBubblesAsc();
}
