package com.coen390.engr390.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.coen390.engr390.model.Reading;

import org.junit.Test;

/** CON-1.16: unit tests for the packet parser. */
public class PacketParserTest {

    private static final String VALID = "512,2.50,0.1675,0.1500,21.5,44.0";

    @Test
    public void validLine_isClassifiedValid_andDecoded() {
        PacketParser.Result r = PacketParser.parse(VALID);
        assertEquals(PacketParser.Status.VALID, r.getStatus());
        assertTrue(r.isValid());
        Reading reading = r.getReading();
        assertNotNull(reading);
        assertEquals(512, reading.getRaw());
        assertEquals(2.50, reading.getVolts(), 1e-9);
        assertEquals(0.1675, reading.getDeviceRawBac(), 1e-9);
        assertEquals(0.1500, reading.getDeviceEstBac(), 1e-9);
        assertEquals(21.5, reading.getTempC(), 1e-9);
        assertEquals(44.0, reading.getHumidity(), 1e-9);
    }

    @Test
    public void validLine_withSpacesAndNewline_isStillValid() {
        assertTrue(PacketParser.parse("  512, 2.50, 0.1675, 0.1500, 21.5, 44.0\r\n").isValid());
    }

    @Test
    public void truncatedLine_missingFields_isInvalid() {
        PacketParser.Result r = PacketParser.parse("512,2.50,0.1675");
        assertEquals(PacketParser.Status.WRONG_FIELD_COUNT, r.getStatus());
        assertFalse(r.isValid());
        assertNull(r.getReading());
    }

    @Test
    public void truncatedLine_cutOffAfterComma_isInvalid() {
        PacketParser.Result r = PacketParser.parse("512,2.50,0.1675,0.1500,21.5,");
        assertFalse(r.isValid());
        assertNull(r.getReading());
    }

    @Test
    public void tooManyFields_isInvalid() {
        assertEquals(PacketParser.Status.WRONG_FIELD_COUNT,
                PacketParser.parse(VALID + ",7").getStatus());
    }

    @Test
    public void deviceErrorMessage_isInvalid() {
        assertEquals(PacketParser.Status.WRONG_FIELD_COUNT,
                PacketParser.parse("Failed to read from DHT sensor!").getStatus());
    }

    @Test
    public void emptyAndNullLines_areInvalid() {
        assertFalse(PacketParser.parse("").isValid());
        assertFalse(PacketParser.parse(null).isValid());
    }

    @Test
    public void nonNumericField_isInvalid() {
        PacketParser.Result r = PacketParser.parse("512,abc,0.1675,0.1500,21.5,44.0");
        assertEquals(PacketParser.Status.NOT_A_NUMBER, r.getStatus());
        assertNull(r.getReading());
    }

    @Test
    public void nanField_isInvalid() {
        assertEquals(PacketParser.Status.NOT_A_NUMBER,
                PacketParser.parse("512,NaN,0.1675,0.1500,21.5,44.0").getStatus());
    }

    @Test
    public void outOfRange_rawAdc_isInvalid() {
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("5000,2.50,0.1675,0.1500,21.5,44.0").getStatus());
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("-1,2.50,0.1675,0.1500,21.5,44.0").getStatus());
    }

    @Test
    public void outOfRange_voltage_isInvalid() {
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("512,9.99,0.1675,0.1500,21.5,44.0").getStatus());
    }

    @Test
    public void outOfRange_temperature_isInvalid() {
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("512,2.50,0.1675,0.1500,200.0,44.0").getStatus());
    }

    @Test
    public void outOfRange_humidity_isInvalid() {
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("512,2.50,0.1675,0.1500,21.5,150.0").getStatus());
        assertEquals(PacketParser.Status.OUT_OF_RANGE,
                PacketParser.parse("512,2.50,0.1675,0.1500,21.5,-5.0").getStatus());
    }

    @Test
    public void boundaryValues_areValid() {
        assertTrue(PacketParser.parse("0,0.00,0.0000,0.0000,-40.0,0.0").isValid());
        assertTrue(PacketParser.parse("1023,5.00,1.0000,1.0000,85.0,100.0").isValid());
    }
}