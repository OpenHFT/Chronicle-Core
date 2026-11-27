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
        double large = 90_071_992_547_409.95;
        assertEquals(Maths.roundN(large, 2), Maths.roundN(large, 2.0));
        assertEquals(Maths.roundN(-large, 2), Maths.roundN(-large, 2.0));
        assertEquals(0L, Double.doubleToRawLongBits(Maths.ceilN(0.0, 2)));
        assertTrue(Double.isNaN(Maths.roundNup(Double.NaN, 2)));
    }
}
