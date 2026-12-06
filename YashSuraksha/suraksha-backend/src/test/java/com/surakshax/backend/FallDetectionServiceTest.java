package com.surakshax.backend;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.model.enums.MovementState;
import com.surakshax.backend.service.FallDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class FallDetectionServiceTest {

    private FallDetectionService service;
    private RiskThresholdEntity thresholds;

    @BeforeEach
    void setUp() {
        service = new FallDetectionService();
        thresholds = new RiskThresholdEntity();
    }

    @Test
    void singleImpactWithoutConfirmationIsNotConfirmedFall() {
        Instant t0 = Instant.parse("2026-12-04T10:00:00Z");
        // Free-fall
        service.evaluateMovement("DEV1", DataSourceType.HARDWARE, 2.5, 1.0, t0, thresholds);
        // Impact + rotation -> POTENTIAL_FALL
        var eval = service.evaluateMovement("DEV1", DataSourceType.HARDWARE, 26.0, 3.2, t0.plusSeconds(1), thresholds);
        assertEquals(MovementState.POTENTIAL_FALL, eval.state());
        assertTrue(eval.pendingConfirmation());
    }

    @Test
    void potentialFallConfirmedAfterPostImpactStillness() {
        Instant t0 = Instant.parse("2026-12-04T10:00:00Z");
        service.evaluateMovement("DEV2", DataSourceType.HARDWARE, 2.2, 0.8, t0, thresholds);
        var potential = service.evaluateMovement("DEV2", DataSourceType.HARDWARE, 25.0, 3.0, t0.plusSeconds(1), thresholds);
        assertEquals(MovementState.POTENTIAL_FALL, potential.state());

        // Stillness after confirmation window (4s)
        var confirmed = service.evaluateMovement("DEV2", DataSourceType.HARDWARE, 9.8, 0.02, t0.plusSeconds(6), thresholds);
        assertEquals(MovementState.CONFIRMED_FALL, confirmed.state());
        assertFalse(confirmed.pendingConfirmation());
    }

    @Test
    void potentialFallResetsWhenActiveMovementResumes() {
        Instant t0 = Instant.parse("2026-12-04T10:00:00Z");
        service.evaluateMovement("DEV3", DataSourceType.HARDWARE, 2.5, 0.8, t0, thresholds);
        service.evaluateMovement("DEV3", DataSourceType.HARDWARE, 25.0, 3.0, t0.plusSeconds(1), thresholds);

        // Wearer walks/moves normally 3s later -> false positive cancelled
        var recovered = service.evaluateMovement("DEV3", DataSourceType.HARDWARE, 11.4, 1.1, t0.plusSeconds(4), thresholds);
        assertEquals(MovementState.NORMAL_MOVEMENT, recovered.state());
    }
}
