package com.surakshax.backend;

import com.surakshax.backend.service.HeatStressCalculator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HeatStressCalculatorTest {

    private final HeatStressCalculator calculator = new HeatStressCalculator();

    @Test
    void returnsAmbientWhenBelowRothfuszRange() {
        assertEquals(24.5, calculator.calculateHeatIndexC(24.5, 55.0), 0.01);
    }

    @Test
    void calculatesElevatedHeatIndexForHotHumidConditions() {
        double hi = calculator.calculateHeatIndexC(35.0, 75.0);
        assertTrue(hi > 45.0, "Expected high heat index for 35C and 75% RH, got " + hi);
    }
}
