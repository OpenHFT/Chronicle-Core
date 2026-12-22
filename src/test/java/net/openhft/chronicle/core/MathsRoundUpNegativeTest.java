/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The fixed-digit round2up..round8up methods must treat negative values as the mirror image of
 * positive values, as {@link Maths#roundNup(double, int)} does, so 0.5 rounds away from zero.
 */
class MathsRoundUpNegativeTest {

    private static final DoubleUnaryOperator[] ROUND_UP = {
            null,
            Maths::round1up,
            Maths::round2up,
            Maths::round3up,
            Maths::round4up,
            Maths::round5up,
            Maths::round6up,
            Maths::round7up,
            Maths::round8up
    };

    @Test
    void round2upNegativeHalfRoundsAwayFromZero() {
        assertEquals(1.01, Maths.round2up(1.005), 0.0);
        assertEquals(-1.01, Maths.round2up(-1.005), 0.0);
        assertEquals(-0.29, Maths.round2up(-0.285), 0.0);
        assertEquals(-0.15, Maths.round2up(-0.145), 0.0);
    }

    @Test
    void round3upNegativeHalfRoundsAwayFromZero() {
        assertEquals(-0.501, Maths.round3up(-0.5005), 0.0);
    }

    @Test
    void roundXupIsSymmetricAndMatchesRoundNup() {
        StringBuilder failures = new StringBuilder();
        for (int n = 1; n <= 8; n++) {
            int mismatches = 0;
            String first = null;
            for (int i = 0; i < 20_000; i++) {
                double d = BigDecimal.valueOf(i).add(BigDecimal.valueOf(0.5)).movePointLeft(n).doubleValue();
                double up = ROUND_UP[n].applyAsDouble(d);
                double down = ROUND_UP[n].applyAsDouble(-d);
                if (Double.compare(down, -up) != 0 || Double.compare(down, Maths.roundNup(-d, n)) != 0) {
                    if (first == null)
                        first = "round" + n + "up(" + -d + ")=" + down + " expected " + -up
                                + " roundNup=" + Maths.roundNup(-d, n);
                    mismatches++;
                }
            }
            if (mismatches > 0)
                failures.append("n=").append(n).append(": ").append(mismatches)
                        .append(" mismatches, first ").append(first).append('\n');
        }
        assertEquals("", failures.toString());
    }
}
