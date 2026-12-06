package com.surakshax.backend.repository;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RiskThresholdRepository extends JpaRepository<RiskThresholdEntity, Long> {
    Optional<RiskThresholdEntity> findByConfigKey(String configKey);
}
