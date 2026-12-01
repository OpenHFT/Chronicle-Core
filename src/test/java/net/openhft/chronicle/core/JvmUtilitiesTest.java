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

    @AfterEach
    void clearTestProperties() {
        System.clearProperty(SIZE_PROPERTY);
        System.clearProperty(FLAG_PROPERTY);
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
