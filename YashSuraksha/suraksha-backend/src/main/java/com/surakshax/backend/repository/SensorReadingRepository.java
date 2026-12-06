package com.surakshax.backend.repository;

import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SensorReadingRepository extends JpaRepository<SensorReadingEntity, Long> {

    Optional<SensorReadingEntity> findTopByDeviceIdAndDataSourceOrderByRecordedAtDesc(
            String deviceId, DataSourceType dataSource);

    List<SensorReadingEntity> findByDeviceIdAndDataSourceOrderByRecordedAtDesc(
            String deviceId, DataSourceType dataSource, Pageable pageable);

    boolean existsByDeviceIdAndDataSourceAndRecordedAt(
            String deviceId, DataSourceType dataSource, Instant recordedAt);

    long countByDataSource(DataSourceType dataSource);
}
