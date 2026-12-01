/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins the nested field path syntax of {@link Jvm#getValue(Object, String)}: path segments are
 * separated by '/', not '.'.
 */
class JvmGetValuePathTest extends CoreTestCommon {

    @SuppressWarnings("unused")
    static final class Inner {
        private final int z = 42;
    }

    @SuppressWarnings("unused")
    static final class Outer {
        private final Inner inner = new Inner();
        private final Inner none = null;
    }

    @Test
    void singleFieldIsReturned() {
        final Inner inner = Jvm.getValue(new Outer(), "inner");
        assertNotNull(inner);
    }

    @Test
    void slashSeparatedPathTraversesNestedFields() {
        final Integer z = Jvm.getValue(new Outer(), "inner/z");
        assertEquals(42, z.intValue());
    }

    @Test
    void dotIsNotAPathSeparator() {
        final AssertionError e = assertThrows(AssertionError.class, () -> Jvm.getValue(new Outer(), "inner.z"));
        assertTrue(e.getCause() instanceof NoSuchFieldException, String.valueOf(e.getCause()));
    }

    @Test
    void missingFieldThrowsAssertionError() {
        final AssertionError e = assertThrows(AssertionError.class, () -> Jvm.getValue(new Outer(), "inner/missing"));
        assertTrue(e.getCause() instanceof NoSuchFieldException, String.valueOf(e.getCause()));
    }

    @Test
    void nullIntermediateValueReturnsNull() {
        assertNull(Jvm.getValue(new Outer(), "none/z"));
    }
}
