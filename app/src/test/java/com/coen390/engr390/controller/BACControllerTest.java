package com.coen390.engr390.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Unit tests for BACController: result selection and BAC-3.1 thresholds. */
public class BACControllerTest {

    private static final double DELTA = 1e-9;

    // ---------- Choosing the result from the ESP32's estimated BAC ----------
    // The BAC formula and the temperature/humidity correction run on the ESP32
    // (calibrated_file.ino); these tests cover how the app picks the result.

    @Test
    public void noSamples_givesZero() {
        assertEquals(0.0, BACController.resultFromSamples(Collections.emptyList()), DELTA);
        assertEquals(0.0, BACController.resultFromSamples(null), DELTA);
    }

    @Test
    public void cleanBreath_allZeros_givesZero() {
        assertEquals(0.0, BACController.resultFromSamples(Arrays.asList(0.0, 0.0, 0.0, 0.0)), DELTA);
    }

    @Test
    public void result_isHighestAverageOfThreeConsecutiveReadings() {
        // Windows: (0.02+0.06+0.08)/3, (0.06+0.08+0.07)/3 = 0.07, (0.08+0.07+0.03)/3
        List<Double> samples = Arrays.asList(0.02, 0.06, 0.08, 0.07, 0.03);
        assertEquals(0.07, BACController.resultFromSamples(samples), 1e-9);
    }

    @Test
    public void singleSpike_doesNotDecideTheResult() {
        List<Double> samples = Arrays.asList(0.05, 0.05, 0.30, 0.05, 0.05);
        double result = BACController.resultFromSamples(samples);
        assertTrue(result < 0.30);
        assertEquals(0.40 / 3, result, 1e-9);
    }

    @Test
    public void fewerSamplesThanWindow_areAveraged() {
        assertEquals(0.06, BACController.resultFromSamples(Arrays.asList(0.05, 0.07)), 1e-9);
    }

    @Test
    public void invalidOrNegativeValues_countAsZero() {
        List<Double> samples = Arrays.asList(-0.1, Double.NaN, 0.09, 0.09, 0.09);
        assertEquals(0.09, BACController.resultFromSamples(samples), 1e-9);
    }

    @Test
    public void result_isCappedAt040() {
        assertEquals(0.40, BACController.resultFromSamples(Arrays.asList(0.6, 0.6, 0.6)), DELTA);
    }

    // ---------- BAC-3.1: safe / caution / not-safe thresholds ----------

    @Test
    public void status_belowCautionLimit_isUnder() {
        assertEquals(BACController.Status.UNDER, BACController.getStatus(0.0));
        assertEquals(BACController.Status.UNDER, BACController.getStatus(0.049));
    }

    @Test
    public void status_atCautionLimit_isCaution() {
        assertEquals(BACController.Status.CAUTION, BACController.getStatus(0.05));
        assertEquals(BACController.Status.CAUTION, BACController.getStatus(0.079));
    }

    @Test
    public void status_atLegalLimit_isOver() {
        assertEquals(BACController.Status.OVER, BACController.getStatus(0.08));
        assertEquals(BACController.Status.OVER, BACController.getStatus(0.199));
    }

    @Test
    public void status_atDangerLimit_isDanger() {
        assertEquals(BACController.Status.DANGER, BACController.getStatus(0.20));
        assertEquals(BACController.Status.DANGER, BACController.getStatus(0.40));
    }

    // ---------- Result screen helpers ----------

    @Test
    public void hoursUntilSober_usesEliminationRate() {
        assertEquals(4.0, BACController.hoursUntilSober(0.06), DELTA);
        assertEquals(0.0, BACController.hoursUntilSober(0.0), DELTA);
    }

    @Test
    public void currentBac_withNoPreviousTest_isZero() {
        assertEquals(0.0, BACController.currentBac(0.10, 0), DELTA);
    }

    @Test
    public void currentBac_dropsOverTime() {
        long twoHoursAgo = System.currentTimeMillis() - 2L * 3_600_000L;
        assertEquals(0.07, BACController.currentBac(0.10, twoHoursAgo), 1e-3);
    }

    @Test
    public void currentBac_neverGoesBelowZero() {
        long tenHoursAgo = System.currentTimeMillis() - 10L * 3_600_000L;
        assertEquals(0.0, BACController.currentBac(0.05, tenHoursAgo), DELTA);
    }

    @Test
    public void points_rewardStayingUnderTheLimit() {
        assertEquals(20, BACController.pointsFor(0.0));
        assertEquals(5, BACController.pointsFor(0.05));
        assertEquals(0, BACController.pointsFor(0.08));
        assertEquals(0, BACController.pointsFor(0.20));
    }
}