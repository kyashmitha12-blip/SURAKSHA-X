package com.surakshax.backend.repository;

import com.surakshax.backend.model.entity.AlertEntity;
import com.surakshax.backend.model.enums.AlertCategory;
import com.surakshax.backend.model.enums.DataSourceType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AlertRepository extends JpaRepository<AlertEntity, Long> {

    List<AlertEntity> findByDataSourceOrderByCreatedAtDesc(DataSourceType dataSource, Pageable pageable);

    Optional<AlertEntity> findTopByDeviceIdAndAlertCategoryAndDataSourceOrderByCreatedAtDesc(
            String deviceId, AlertCategory alertCategory, DataSourceType dataSource);

    boolean existsByDeviceIdAndIncidentId(String deviceId, String incidentId);

    long countByDataSource(DataSourceType dataSource);

    long countByDataSourceAndAcknowledgedFalse(DataSourceType dataSource);
}
