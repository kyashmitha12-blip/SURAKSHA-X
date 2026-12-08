package com.surakshax.backend.service;

import org.springframework.stereotype.Component;

/**
 * Calculates the NOAA / Steadman-Rothfusz Heat Index in Celsius.
 * Limitations: Valid primarily for T >= 27 C and RH >= 40%. Does not account for
 * solar radiation, wind speed, clothing, or metabolic workload, and is NOT a medical diagnosis.
 */
@Component
public class HeatStressCalculator {

    public static final String HEAT_METRIC_NOTE =
            "NOAA Rothfusz Heat Index (C) from DHT22 T & RH; excludes wind/solar/metabolic load; not a medical diagnosis.";

    public double calculateHeatIndexC(double tempC, double humidityPercent) {
        if (tempC < 27.0 || humidityPercent < 40.0) {
            // Below Rothfusz regression range, apparent temperature tracks ambient temperature closely
            return roundTwoDecimals(tempC);
        }

        double tempF = (tempC * 9.0 / 5.0) + 32.0;
        double rh = humidityPercent;

        double hiF = -42.379
                + 2.04901523 * tempF
                + 10.14333127 * rh
                - 0.22475541 * tempF * rh
                - 0.00683783 * tempF * tempF
                - 0.05481717 * rh * rh
                + 0.00122874 * tempF * tempF * rh
                + 0.00085282 * tempF * rh * rh
                - 0.00000199 * tempF * tempF * rh * rh;

        double hiC = (hiF - 32.0) * 5.0 / 9.0;
        return roundTwoDecimals(hiC);
    }

    private double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
