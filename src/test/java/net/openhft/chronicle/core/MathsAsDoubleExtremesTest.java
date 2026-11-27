/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression tests for {@link Maths#asDouble(long, int, boolean, int)} at a zero mantissa and at
 * extreme decimal scales.
 * <p>
 * A zero mantissa with {@code decimalPlaces <= -442} used to compute {@code 0 * 5^442}, which is
 * {@code 0 * Infinity = NaN}, and lost the sign. {@code decimalPlaces == Integer.MIN_VALUE} used to
 * negate to itself, so a non-zero mantissa returned {@code 0.0} instead of {@code Infinity}.
 * <p>
 * {@code assertEquals(double, double)} compares bit patterns, so {@code -0.0} and {@code 0.0} are
 * distinguished.
 */
class MathsAsDoubleExtremesTest extends CoreTestCommon {

    @ParameterizedTest
    @ValueSource(ints = {-441, -442, -500, -100_000, Integer.MIN_VALUE + 1, Integer.MIN_VALUE,
            0, 1, 30, 500, Integer.MAX_VALUE})
    void zeroMantissaIsSignedZeroAtAnyScale(int decimalPlaces) {
        assertEquals(0.0, Maths.asDouble(0, 0, false, decimalPlaces), "decimalPlaces=" + decimalPlaces);
        assertEquals(-0.0, Maths.asDouble(0, 0, true, decimalPlaces), "decimalPlaces=" + decimalPlaces);
    }

    @Test
    void zeroMantissaWithBinaryExponentIsZero() {
        assertEquals(0.0, Maths.asDouble(0, 3, false, -500));
        assertEquals(-0.0, Maths.asDouble(0, 3, true, -500));
    }

    @Test
    void minValueDecimalPlacesOverflowsToInfinity() {
        assertEquals(Double.POSITIVE_INFINITY, Maths.asDouble(1, 0, false, Integer.MIN_VALUE));
        assertEquals(Double.NEGATIVE_INFINITY, Maths.asDouble(1, 0, true, Integer.MIN_VALUE));
        assertEquals(Double.POSITIVE_INFINITY, Maths.asDouble(Long.MAX_VALUE, 0, false, Integer.MIN_VALUE));
        assertEquals(Double.POSITIVE_INFINITY, Maths.asDouble(1, 5, false, Integer.MIN_VALUE));
    }

    @Test
    void extremeScalesKeepTheirExistingResults() {
        assertEquals(Double.POSITIVE_INFINITY, Maths.asDouble(1, 0, false, -500));
        assertEquals(Double.POSITIVE_INFINITY, Maths.asDouble(1, 0, false, Integer.MIN_VALUE + 1));
        assertEquals(0.0, Maths.asDouble(1, 0, false, 500));
        assertEquals(0.0, Maths.asDouble(1, 0, false, Integer.MAX_VALUE));
        assertEquals(-0.0, Maths.asDouble(1, 0, true, Integer.MAX_VALUE));
        assertEquals(0.0, Maths.asDouble(Long.MAX_VALUE, 0, false, Integer.MAX_VALUE));
        assertEquals(1e300, Maths.asDouble(1, 0, false, -300));
        assertEquals(1e-300, Maths.asDouble(1, 0, false, 300));
    }
}
