/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JvmUtilitiesTest extends CoreTestCommon {

    private static final String SIZE_PROPERTY = "chronicle.core.test.size";
    private static final String FLAG_PROPERTY = "chronicle.core.test.flag";
    private static final String NUMBER_PROPERTY = "chronicle.core.test.number";

    @AfterEach
    void clearTestProperties() {
        System.clearProperty(SIZE_PROPERTY);
        System.clearProperty(FLAG_PROPERTY);
        System.clearProperty(NUMBER_PROPERTY);
    }

    @Test
    void majorVersionMatchesSpecification() {
        assertEquals(detectMajorVersionFromSpecification(), Jvm.majorVersion());
    }

    @Test
    void getBooleanUnderstandsEmptyAndFalseValues() {
        System.clearProperty(FLAG_PROPERTY);
        assertFalse(Jvm.getBoolean(FLAG_PROPERTY));

        System.setProperty(FLAG_PROPERTY, "");
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY));
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY, false));
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY, true));

        System.setProperty(FLAG_PROPERTY, "   ");
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY));
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY, false));
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY, true));

        System.setProperty(FLAG_PROPERTY, "true");
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY));

        System.setProperty(FLAG_PROPERTY, "false");
        assertFalse(Jvm.getBoolean(FLAG_PROPERTY, true));
    }

    @Test
    void getBooleanReadsNumericAndOnOffValuesTheSameForEitherDefault() {
        for (String on : new String[]{"1", "on", "ON", " on ", "true", "yes", "Y", "t"}) {
            System.setProperty(FLAG_PROPERTY, on);
            assertTrue(Jvm.getBoolean(FLAG_PROPERTY, false), on);
            assertTrue(Jvm.getBoolean(FLAG_PROPERTY, true), on);
        }
        for (String off : new String[]{"0", "off", "Off", "false", "no", "N", "f"}) {
            System.setProperty(FLAG_PROPERTY, off);
            assertFalse(Jvm.getBoolean(FLAG_PROPERTY, false), off);
            assertFalse(Jvm.getBoolean(FLAG_PROPERTY, true), off);
        }
    }

    @Test
    void getBooleanWarnsAndUsesTheDefaultForAnUnknownValue() {
        expectException("Unable to parse the property " + FLAG_PROPERTY + "=fasle as a boolean");
        System.setProperty(FLAG_PROPERTY, "fasle");
        assertFalse(Jvm.getBoolean(FLAG_PROPERTY, false));
        assertTrue(Jvm.getBoolean(FLAG_PROPERTY, true));
    }

    // parseSize and getSize are covered by JvmParseSizeTest

    @Test
    void getPropertyFallsBackToDefault() {
        System.clearProperty("chronicle.test.prop");
        assertEquals("fallback", Jvm.getProperty("chronicle.test.prop", "fallback"));

        System.setProperty("chronicle.test.prop", "value");
        assertEquals("value", Jvm.getProperty("chronicle.test.prop", "fallback"));
    }

    @Test
    void getLongReturnsParsedValueOrDefault() {
        System.clearProperty("chronicle.test.long");
        assertEquals(Long.valueOf(42L), Jvm.getLong("chronicle.test.long", 42L));

        System.setProperty("chronicle.test.long", "1234");
        assertEquals(Long.valueOf(1234L), Jvm.getLong("chronicle.test.long", 0L));
    }

    @Test
    void getLongAndGetIntegerDecodeOctalAndHex() {
        System.setProperty(NUMBER_PROPERTY, "010");
        assertEquals(Integer.valueOf(8), Jvm.getInteger(NUMBER_PROPERTY, 1));
        assertEquals(Long.valueOf(8L), Jvm.getLong(NUMBER_PROPERTY, 1L));

        System.setProperty(NUMBER_PROPERTY, "0x10");
        assertEquals(Integer.valueOf(16), Jvm.getInteger(NUMBER_PROPERTY, 1));
    }

    @Test
    void getLongWarnsAndUsesTheDefaultForAnUnparseableValue() {
        expectException("Unable to parse the property " + NUMBER_PROPERTY + "=12abc as a long, using 1");
        System.setProperty(NUMBER_PROPERTY, "12abc");
        assertEquals(Long.valueOf(1L), Jvm.getLong(NUMBER_PROPERTY, 1L));
    }

    @Test
    void paddedLongWarnsAndReturnsItsDefault() {
        expectException("Unable to parse the property " + NUMBER_PROPERTY + "= 42  as a long, using 7");
        System.setProperty(NUMBER_PROPERTY, " 42 ");
        assertEquals(Long.valueOf(7), Jvm.getLong(NUMBER_PROPERTY, 7L));
    }

    @Test
    void getIntegerWarnsAndUsesTheDefaultForAnUnparseableValue() {
        expectException("Unable to parse the property " + NUMBER_PROPERTY + "=128k as an int, using 1");
        System.setProperty(NUMBER_PROPERTY, "128k");
        assertEquals(Integer.valueOf(1), Jvm.getInteger(NUMBER_PROPERTY, 1));
    }

    @Test
    void getIntegerWarnsAndUsesTheDefaultForAnOutOfRangeValue() {
        expectException("Unable to parse the property " + NUMBER_PROPERTY + "=4294967296 as an int, using 7");
        System.setProperty(NUMBER_PROPERTY, "4294967296");
        assertEquals(Integer.valueOf(7), Jvm.getInteger(NUMBER_PROPERTY, 7));
    }

    @Test
    void getLongAndGetIntegerReturnTheDefaultSilentlyWhenUnsetOrKeyIsInvalid() {
        assertEquals(Long.valueOf(3L), Jvm.getLong(NUMBER_PROPERTY, 3L));
        assertNull(Jvm.getInteger(NUMBER_PROPERTY, null));
        assertEquals(Long.valueOf(3L), Jvm.getLong("", 3L));
        assertEquals(Integer.valueOf(3), Jvm.getInteger(null, 3));
    }

    @Test
    void getDoubleWarnsAndUsesTheDefaultForAnUnparseableValue() {
        expectException("Unable to parse the property " + NUMBER_PROPERTY + "=1O.5 as a double, using 2.0");
        System.setProperty(NUMBER_PROPERTY, "1O.5");
        assertEquals(2.0, Jvm.getDouble(NUMBER_PROPERTY, 2.0));
    }

    @Test
    void getDoubleAcceptsJavaFloatingPointLiterals() {
        System.setProperty(NUMBER_PROPERTY, " 2.5 ");
        assertEquals(2.5, Jvm.getDouble(NUMBER_PROPERTY, 1.0));
        System.setProperty(NUMBER_PROPERTY, "10f");
        assertEquals(10.0, Jvm.getDouble(NUMBER_PROPERTY, 1.0));
        System.setProperty(NUMBER_PROPERTY, "0x1p3");
        assertEquals(8.0, Jvm.getDouble(NUMBER_PROPERTY, 1.0));
        System.setProperty(NUMBER_PROPERTY, "NaN");
        assertTrue(Double.isNaN(Jvm.getDouble(NUMBER_PROPERTY, 1.0)));
    }

    @Test
    void resourceTracingToggles() {
        boolean original = Jvm.isResourceTracing();
        try {
            Jvm.setResourceTracing(!original);
            assertEquals(!original, Jvm.isResourceTracing());
        } finally {
            Jvm.setResourceTracing(original);
        }
    }

    private int detectMajorVersionFromSpecification() {
        String specVersion = System.getProperty("java.specification.version", "8");
        int dotIndex = specVersion.indexOf('.');
        if (dotIndex >= 0) {
            return Integer.parseInt(specVersion.substring(dotIndex + 1));
        }
        return Integer.parseInt(specVersion);
    }
}
