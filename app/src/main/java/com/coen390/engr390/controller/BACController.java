package com.coen390.engr390.controller;

import java.util.List;

/**
 * BAC logic used by the screens. The BAC estimate itself (voltage, baseline,
 * temperature/humidity correction) is calculated on the ESP32 in
 * calibrated_file.ino and sent to the app; this class turns those values into
 * a test result, a driving status, the time until sober and leaderboard points.
 */
public final class BACController {

    public static final double CAUTION_LIMIT = 0.05;
    public static final double LEGAL_LIMIT = 0.08;
    public static final double DANGER_LIMIT = 0.20;
    /** Average rate the body removes alcohol, in BAC % per hour. */
    public static final double ELIMINATION_PER_HOUR = 0.015;

    public enum Status { UNDER, CAUTION, OVER, DANGER }

    private BACController() { }

    /** Highest BAC the app will display or store. */
    public static final double MAX_BAC = 0.40;
    /** Number of consecutive device readings averaged when choosing the result. */
    public static final int SMOOTHING_WINDOW = 3;

    /**
     * Picks the test result from the estimated BAC values sent by the ESP32
     * (calibrated_file.ino) during one breath test.
     *
     * The BAC itself is calculated once, on the device. This method only chooses
     * which value to report: the highest average of SMOOTHING_WINDOW consecutive
     * readings. Averaging stops a single noisy spike from deciding the result,
     * which keeps repeated tests of the same sample consistent.
     *
     * @return the result in BAC %, between 0 and MAX_BAC, or 0 if there are no samples
     */
    public static double resultFromSamples(List<Double> deviceBacs) {
        if (deviceBacs == null || deviceBacs.isEmpty()) {
            return 0.0;
        }
        int window = Math.min(SMOOTHING_WINDOW, deviceBacs.size());
        double best = 0.0;
        for (int i = 0; i + window <= deviceBacs.size(); i++) {
            double sum = 0.0;
            for (int j = i; j < i + window; j++) {
                sum += clean(deviceBacs.get(j));
            }
            best = Math.max(best, sum / window);
        }
        return Math.min(best, MAX_BAC);
    }

    /** Treats missing, invalid or negative values from the device as 0. */
    private static double clean(Double value) {
        if (value == null || value.isNaN() || value.isInfinite() || value < 0) {
            return 0.0;
        }
        return value;
    }

    public static Status getStatus(double bac) {
        if (bac >= DANGER_LIMIT) return Status.DANGER;
        if (bac >= LEGAL_LIMIT) return Status.OVER;
        if (bac >= CAUTION_LIMIT) return Status.CAUTION;
        return Status.UNDER;
    }

    /** Estimates the BAC now, based on the last test and the time since then. */
    public static double currentBac(double lastBac, long lastTestTimeMs) {
        if (lastTestTimeMs <= 0) {
            return 0.0;
        }
        double hours = (System.currentTimeMillis() - lastTestTimeMs) / 3_600_000.0;
        return Math.max(0.0, lastBac - ELIMINATION_PER_HOUR * hours);
    }

    public static double hoursUntilSober(double bac) {
        return bac / ELIMINATION_PER_HOUR;
    }

    /** Leaderboard points reward staying under the limit, not drinking more. */
    public static int pointsFor(double bac) {
        switch (getStatus(bac)) {
            case UNDER:
                return 20;
            case CAUTION:
                return 5;
            default:
                return 0;
        }
    }
}