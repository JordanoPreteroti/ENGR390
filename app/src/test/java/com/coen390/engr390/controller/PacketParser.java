package com.coen390.engr390.controller;

import com.coen390.engr390.model.Reading;

/**
 * Turns one line from the ESP32's /data endpoint into a Reading.
 * Format: raw,volts,rawBAC,estBAC,temp,humidity
 * Pulled out of DeviceService so it can be unit tested without Android.
 */
public final class PacketParser {

    public enum Status { VALID, WRONG_FIELD_COUNT, NOT_A_NUMBER, OUT_OF_RANGE }

    public static final int FIELD_COUNT = 6;
    public static final int RAW_MAX = 1023;          // 10-bit scale used by the firmware
    public static final double VOLTS_MAX = 5.0;      // MQ-3 module range
    public static final double BAC_MAX = 1.0;
    public static final double TEMP_MIN_C = -40.0;
    public static final double TEMP_MAX_C = 85.0;
    public static final double HUMIDITY_MAX = 100.0;

    public static final class Result {
        private final Status status;
        private final Reading reading;

        private Result(Status status, Reading reading) {
            this.status = status;
            this.reading = reading;
        }

        public Status getStatus() { return status; }
        public Reading getReading() { return reading; }
        public boolean isValid() { return status == Status.VALID; }
    }

    private PacketParser() { }

    public static Result parse(String line) {
        if (line == null) {
            return new Result(Status.WRONG_FIELD_COUNT, null);
        }
        String[] f = line.trim().split(",", -1);
        if (f.length != FIELD_COUNT) {
            // e.g. "Failed to read from DHT sensor!" or a truncated line
            return new Result(Status.WRONG_FIELD_COUNT, null);
        }
        int raw;
        double[] v = new double[5];
        try {
            raw = Integer.parseInt(f[0].trim());
            for (int i = 0; i < 5; i++) {
                v[i] = Double.parseDouble(f[i + 1].trim());
                if (Double.isNaN(v[i]) || Double.isInfinite(v[i])) {
                    return new Result(Status.NOT_A_NUMBER, null);
                }
            }
        } catch (NumberFormatException e) {
            return new Result(Status.NOT_A_NUMBER, null);
        }
        double volts = v[0], rawBac = v[1], estBac = v[2], temp = v[3], hum = v[4];
        if (raw < 0 || raw > RAW_MAX
                || volts < 0 || volts > VOLTS_MAX
                || rawBac < 0 || rawBac > BAC_MAX
                || estBac < 0 || estBac > BAC_MAX
                || temp < TEMP_MIN_C || temp > TEMP_MAX_C
                || hum < 0 || hum > HUMIDITY_MAX) {
            return new Result(Status.OUT_OF_RANGE, null);
        }
        return new Result(Status.VALID, new Reading(raw, volts, rawBac, estBac, temp, hum));
    }
}