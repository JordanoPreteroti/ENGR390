package com.coen390.engr390.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** BAC-1.4, BAC-2.3 and BAC-3.1: unit tests for BACController. */
public class BACControllerTest {

    private static final double DELTA = 1e-9;

    // ---------- BAC-1.4: BAC calculator ----------

    @Test
    public void cleanAir_givesZero() {
        assertEquals(0.0, BACController.estimateBac(0.40, 20, 65, 0.40), DELTA);
    }

    @Test
    public void voltageBelowBaseline_givesZero_notNegative() {
        assertEquals(0.0, BACController.estimateBac(0.30, 20, 65, 0.40), DELTA);
    }

    @Test
    public void noBaselineYet_isTreatedAsZeroBaseline() {
        double withNegative = BACController.estimateBac(1.0, 20, 65, -1);
        double withZero = BACController.estimateBac(1.0, 20, 65, 0.0);
        assertEquals(withZero, withNegative, DELTA);
        assertTrue(withZero > 0);
    }

    @Test
    public void higherVoltage_givesHigherBac() {
        double low = BACController.estimateBac(1.0, 20, 65, 0.4);
        double high = BACController.estimateBac(2.0, 20, 65, 0.4);
        assertTrue(high > low);
    }

    @Test
    public void currentFormula_atStandardConditions() {
        // (2.0 - 0.4) V x 0.67 mg/L per V x 0.1 = 0.1072. Update if the SIM-1 curve fit replaces it.
        assertEquals(0.1072, BACController.estimateBac(2.0, 20, 65, 0.4), 1e-6);
    }

    @Test
    public void result_isCappedAt040() {
        assertEquals(0.40, BACController.estimateBac(5.0, 0, 30, 0), DELTA);
    }

    // ---------- BAC-2.3: temperature / humidity correction ----------

    @Test
    public void sameSample_atTwoTemperatures_givesSameResult() {
        // At 30 C the sensor output is 15 % higher for the same breath (factor 1.15).
        double at20 = BACController.estimateBac(0.4 + 1.6, 20, 65, 0.4);
        double at30 = BACController.estimateBac(0.4 + 1.6 * 1.15, 30, 65, 0.4);
        assertEquals(at20, at30, 1e-6);
    }

    @Test
    public void sameSample_atTwoHumidities_givesSameResult() {
        // At 85 % RH the output is 16 % higher (factor 1 + 0.008 x 20 = 1.16).
        double at65 = BACController.estimateBac(0.4 + 1.6, 20, 65, 0.4);
        double at85 = BACController.estimateBac(0.4 + 1.6 * 1.16, 20, 85, 0.4);
        assertEquals(at65, at85, 1e-6);
    }

    @Test
    public void sameVoltage_isCorrectedDownWhenHotterOrMoreHumid() {
        double standard = BACController.estimateBac(2.0, 20, 65, 0.4);
        assertTrue(BACController.estimateBac(2.0, 35, 65, 0.4) < standard);
        assertTrue(BACController.estimateBac(2.0, 20, 85, 0.4) < standard);
        assertTrue(BACController.estimateBac(2.0, 5, 65, 0.4) > standard);
    }

    @Test
    public void correction_worksAcrossFullRange_0to40C_30to85RH() {
        for (int t = 0; t <= 40; t += 5) {
            double previous = Double.MAX_VALUE;
            for (int h = 30; h <= 85; h += 5) {
                double bac = BACController.estimateBac(2.0, t, h, 0.4);
                assertTrue("not finite at " + t + " C, " + h + " %RH",
                        !Double.isNaN(bac) && !Double.isInfinite(bac));
                assertTrue("negative at " + t + " C, " + h + " %RH", bac >= 0);
                assertTrue("BAC should fall as humidity rises", bac <= previous);
                previous = bac;
            }
        }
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