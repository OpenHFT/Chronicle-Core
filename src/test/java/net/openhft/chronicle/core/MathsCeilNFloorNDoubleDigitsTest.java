/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link Maths#ceilN(double, double)} and {@link Maths#floorN(double, double)} must accept the same
 * digit range as the {@code int} overloads. Coarse inputs keep their original representation.
 */
class MathsCeilNFloorNDoubleDigitsTest extends CoreTestCommon {

    @Test
    void doubleDigitsAcceptElevenToEighteen() {
        for (int digits = 11; digits <= 18; digits++) {
            assertEquals(Maths.ceilN(1.234, digits), Maths.ceilN(1.234, (double) digits), 0.0, "ceilN digits=" + digits);
            assertEquals(Maths.floorN(1.234, digits), Maths.floorN(1.234, (double) digits), 0.0, "floorN digits=" + digits);
            assertEquals(1.234, Maths.ceilN(1.234, (double) digits), 0.0, "ceilN digits=" + digits);
            assertEquals(1.234, Maths.floorN(1.234, (double) digits), 0.0, "floorN digits=" + digits);
        }
    }

    @Test
    void fractionalDigitsAboveTen() {
        // 12.3 digits means a factor of 2e12, i.e. steps of 5e-13
        assertEquals(1.2345, Maths.ceilN(1.2345, 12.3), 0.0);
        assertEquals(1.2345, Maths.floorN(1.2345, 12.3), 0.0);
    }

    @Test
    void highDigitsRoundInsteadOfReturningInput() {
        assertEquals(1.000000001, Maths.ceilN(1.0000000001, 9.0), 0.0);
        assertEquals(Maths.ceilN(1.0000000001, 9), Maths.ceilN(1.0000000001, 9.0), 0.0);
        assertEquals(5.1234567, Maths.floorN(5.12345678, 7.0), 0.0);
        assertEquals(Maths.floorN(5.12345678, 7), Maths.floorN(5.12345678, 7.0), 0.0);
    }

    @Test
    void largeValuesRoundInsteadOfReturningInput() {
        assertEquals(123456789.13, Maths.ceilN(123456789.123, 2.0), 0.0);
        assertEquals(123456789.12, Maths.floorN(123456789.127, 2.0), 0.0);
        assertEquals(-123456789.12, Maths.ceilN(-123456789.127, 2.0), 0.0);
        assertEquals(-123456789.13, Maths.floorN(-123456789.123, 2.0), 0.0);
    }

    @Test
    void matchesBigDecimalForEveryWholeDigitCount() {
        double d = 64.0915946999999;
        BigDecimal bd = BigDecimal.valueOf(d);
        for (int i = 0; i < 19; i++) {
            boolean coarse = Math.ulp(d) * Maths.roundingFactor(i) >= 0.001;
            assertEquals(coarse ? d : bd.setScale(i, RoundingMode.CEILING).doubleValue(), Maths.ceilN(d, (double) i), 0.0, "ceilN i: " + i);
            assertEquals(coarse ? d : bd.setScale(i, RoundingMode.FLOOR).doubleValue(), Maths.floorN(d, (double) i), 0.0, "floorN i: " + i);
        }
    }

    @Test
    void keepsToleranceForValuesJustOffTheGrid() {
        // existing behaviour: values within about 5e-9 of a step are treated as on the step
        assertEquals(1.1, Maths.ceilN(1.1 + 1e-10, 1.0), 0.0);
        assertEquals(1.2, Maths.floorN(1.2 - 1e-10, 1.0), 0.0);
        assertEquals(2.0, Maths.ceilN(1.5 + 5.1e-9, 0.3), 0.0);
        assertEquals(1.5, Maths.ceilN(1.5, 0.3), 0.0);
        assertEquals(1.0, Maths.floorN(1.5 - 5.1e-9, 0.3), 0.0);
    }
}
