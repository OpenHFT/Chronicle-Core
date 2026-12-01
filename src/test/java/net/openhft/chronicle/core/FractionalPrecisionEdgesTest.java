/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FractionalPrecisionEdgesTest {
    @Test
    void fractionalFactorMustFitInAPositiveLong() {
        assertEquals(8_000_000_000_000_000_000L, Maths.roundingFactor(18.9));
        assertThrows(IllegalArgumentException.class, () -> Maths.ceilN(0.25, 18.96));
        assertThrows(IllegalArgumentException.class, () -> Maths.floorN(0.25, 18.96));
        assertThrows(IllegalArgumentException.class, () -> Maths.roundingFactor(-0.25));
        assertThrows(IllegalArgumentException.class, () -> Maths.roundingFactor(Double.NaN));
    }

    @Test
    void roundingOverloadsAgreeForIntegralPrecision() {
        double large = 51_087_223_870_870.25;
        for (double value : new double[]{large, -large}) {
            assertEquals(value, Maths.roundN(value, 2));
            assertEquals(value, Maths.roundN(value, 2.0));
        }
    }

    @Test
    void integralPrecisionCeilingPreservesSignedZero() {
        assertEquals(0L, Double.doubleToRawLongBits(Maths.ceilN(0.0, 2)));
        assertEquals(Long.MIN_VALUE, Double.doubleToRawLongBits(Maths.ceilN(-0.0, 2)));
    }

    @Test
    void roundUpPreservesNaN() {
        assertTrue(Double.isNaN(Maths.roundNup(Double.NaN, 2)));
    }

    @Test
    void fractionalFactorsUseTheRepresentedPrecisionAtTenthsBoundaries() {
        assertEquals(800L, Maths.roundingFactor(2.85));
        assertEquals(8_000_000_000_000_000_000L, Maths.roundingFactor(18.95));
        assertThrows(IllegalArgumentException.class, () -> Maths.roundingFactor(Math.nextUp(18.95)));
    }

    @Test
    void largeFractionalPrecisionUsesTheIntegralOverloadTolerance() {
        double input = 0x1.0000000000002p45;
        assertEquals(0.78125, Math.ulp(input) * 100);
        assertEquals(Maths.ceilN(input, 2), Maths.ceilN(input, 2.0));
        assertEquals(Maths.floorN(input, 2), Maths.floorN(input, 2.0));
    }
}
