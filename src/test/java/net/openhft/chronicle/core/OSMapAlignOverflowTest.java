/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OSMapAlignOverflowTest {

    @Test
    void alignsValidOffsetsWithoutOverflow() {
        assertEquals(0L, OS.mapAlign(0L, 4096));
        assertEquals(4096L, OS.mapAlign(1L, 4096));
        assertEquals(4096L, OS.mapAlign(4096L, 4096));
        assertEquals(8192L, OS.mapAlign(4097L, 4096));
        long maxAligned = (Long.MAX_VALUE / 4096L) * 4096L;
        assertEquals(maxAligned, OS.mapAlign(maxAligned, 4096));
    }

    @Test
    void throwsArithmeticExceptionWhenRoundingPastLongMax() {
        assertThrows(ArithmeticException.class, () -> OS.mapAlign(Long.MAX_VALUE, 4096));
        assertThrows(ArithmeticException.class, () -> OS.mapAlign(Long.MAX_VALUE - 1L, 4096));
        assertThrows(ArithmeticException.class, () -> OS.mapAlign(Long.MAX_VALUE - 4094L, 4096));
    }
}
