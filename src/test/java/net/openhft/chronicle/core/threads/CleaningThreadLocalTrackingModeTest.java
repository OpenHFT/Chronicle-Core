/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.threads;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CleaningThreadLocalTrackingModeTest {
    @Test
    void explicitTrackingInitialisesTheMapInEitherAssertionMode() {
        List<Object> released = new ArrayList<>();
        CleaningThreadLocal<Object> local = new CleaningThreadLocal<>(Object::new, released::add, UnaryOperator.identity(), true);
        Object value = new Object();
        try {
            local.set(value);
        } finally {
            local.remove();
        }
        assertEquals(Collections.singletonList(value), released);
    }
}
