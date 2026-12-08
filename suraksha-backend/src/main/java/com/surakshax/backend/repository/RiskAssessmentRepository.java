package com.surakshax.backend.repository;

import com.surakshax.backend.model.entity.RiskAssessmentEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RiskAssessmentRepository extends JpaRepository<RiskAssessmentEntity, Long> {

    Optional<RiskAssessmentEntity> findTopByDeviceIdAndDataSourceOrderByAssessedAtDesc(
            String deviceId, DataSourceType dataSource);

    List<RiskAssessmentEntity> findByDeviceIdAndDataSourceOrderByAssessedAtDesc(
            String deviceId, DataSourceType dataSource, Pageable pageable);
}
