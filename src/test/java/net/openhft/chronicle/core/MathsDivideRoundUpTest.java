/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MathsDivideRoundUpTest {

    private static final long[] EDGE_VALUES = {
            Long.MIN_VALUE, Long.MIN_VALUE + 1, Long.MIN_VALUE + 2,
            -(1L << 62) - 1, -(1L << 62), -(1L << 62) + 1,
            -1000, -11, -10, -5, -2, -1, 0, 1, 2, 5, 10, 11, 1000,
            (1L << 62) - 1, 1L << 62, (1L << 62) + 1,
            Long.MAX_VALUE - 2, Long.MAX_VALUE - 1, Long.MAX_VALUE
    };

    /**
     * Reference: divide exactly, then round the magnitude up (away from zero).
     */
    private static long expected(long dividend, long divisor) {
        BigInteger a = BigInteger.valueOf(dividend);
        BigInteger b = BigInteger.valueOf(divisor);
        BigInteger[] qr = a.divideAndRemainder(b);
        BigInteger q = qr[0];
        if (qr[1].signum() != 0)
            q = q.add(BigInteger.valueOf(a.signum() * b.signum()));
        return q.longValue();
    }

    // S163: the contract is rounding away from zero, not towards positive infinity (Math.ceilDiv)
    @Test
    void roundsAwayFromZeroNotTowardsPositiveInfinity() {
        assertEquals(-3, Maths.divideRoundUp(-11, 5));
        assertEquals(-3, Maths.divideRoundUp(11, -5));
        assertEquals(-1, Maths.divideRoundUp(-1, 5));
        assertEquals(1, Maths.divideRoundUp(1, 5));
        assertEquals(3, Maths.divideRoundUp(-11, -5));
        assertEquals(0, Maths.divideRoundUp(0, 5));
        assertEquals(0, Maths.divideRoundUp(0, -5));
    }

    // S032: |dividend| + |divisor| - 1 overflowed for large operands
    @Test
    void largeDividendDoesNotOverflow() {
        assertEquals(4611686018427387904L, Maths.divideRoundUp(Long.MAX_VALUE, 2));
        assertEquals(2305843009213693952L, Maths.divideRoundUp(Long.MAX_VALUE - 1, 4));
        assertEquals(1, Maths.divideRoundUp(Long.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(-4611686018427387904L, Maths.divideRoundUp(Long.MAX_VALUE, -2));
    }

    // S032: Math.abs(Long.MIN_VALUE) is negative
    @Test
    void minValueOperands() {
        assertEquals(-4611686018427387904L, Maths.divideRoundUp(Long.MIN_VALUE, 2));
        assertEquals(4611686018427387904L, Maths.divideRoundUp(Long.MIN_VALUE, -2));
        assertEquals(-1, Maths.divideRoundUp(10, Long.MIN_VALUE));
        assertEquals(1, Maths.divideRoundUp(-10, Long.MIN_VALUE));
        assertEquals(1, Maths.divideRoundUp(Long.MIN_VALUE, Long.MIN_VALUE));
        assertEquals(0, Maths.divideRoundUp(0, Long.MIN_VALUE));
    }

    @Test
    void matchesReferenceForEdgeValues() {
        for (long a : EDGE_VALUES) {
            for (long b : EDGE_VALUES) {
                if (b == 0 || (a == Long.MIN_VALUE && b == -1))
                    continue;
                assertEquals(expected(a, b), Maths.divideRoundUp(a, b), a + " / " + b);
            }
        }
    }

    @Test
    void matchesReferenceForSmallValues() {
        for (long a = -50; a <= 50; a++) {
            for (long b = -12; b <= 12; b++) {
                if (b == 0)
                    continue;
                assertEquals(expected(a, b), Maths.divideRoundUp(a, b), a + " / " + b);
            }
        }
    }

    @Test
    void minValueDividedByMinusOneWrapsLikeDivision() {
        assertEquals(Long.MIN_VALUE / -1, Maths.divideRoundUp(Long.MIN_VALUE, -1));
    }

    @Test
    void zeroDivisorThrows() {
        assertThrows(ArithmeticException.class, () -> Maths.divideRoundUp(0, 0));
        assertThrows(ArithmeticException.class, () -> Maths.divideRoundUp(Long.MIN_VALUE, 0));
    }
}
