/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import net.openhft.chronicle.assertions.AssertUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ArraySliceDiagnosticsTest {
    @Test
    void copiesOnlyTheRequestedRangeAndAcceptsAnEmptyTail() {
        byte[] source = {0, 11, 13, 0};
        byte[] target = {17, 0, 0, 19};
        UnsafeMemory memory = UnsafeMemory.MEMORY;
        memory.copyMemory(source, 1, target, 1, 2);
        memory.copyMemory(source, source.length, target, target.length, 0);
        assertArrayEquals(new byte[]{17, 11, 13, 19}, target);
        assertTrue(memory.is7Bit(source, source.length, 0));
        assertTrue(memory.is7Bit(new char[]{'x'}, 1, 0));
    }

    @Test
    void emptyAsciiSliceChecksItsOffsetInTheDiagnosticBuild() {
        assumeTrue(!AssertUtil.SKIP_ASSERTIONS && UnsafeMemory.class.desiredAssertionStatus());
        UnsafeMemory memory = UnsafeMemory.MEMORY;
        byte[] bytes = {65};
        char[] chars = {'A'};
        assertAll(
                () -> assertThrows(AssertionError.class, () -> memory.is7Bit(bytes, 2, 0)),
                () -> assertThrows(AssertionError.class, () -> memory.is7Bit(chars, 2, 0)));
    }
}
