/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.threads;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CleaningThreadLocalIdentityTest {
    @Test
    void cleaningThreadKeepsTheSameRawResource() throws Exception {
        FutureTask<Void> task = new FutureTask<>(this::checkReassignment, null);
        Thread thread = new CleaningThread(task);
        thread.start();
        task.get(10, TimeUnit.SECONDS);
        thread.join(10000);
        assertFalse(thread.isAlive());
    }

    @Test
    void trackedOrdinaryThreadKeepsTheSameRawResource() {
        checkReassignment();
    }

    private void checkReassignment() {
        List<String> cleaned = new ArrayList<>();
        CleaningThreadLocal<String> local = new CleaningThreadLocal<>(() -> {
            throw new AssertionError("set must not initialise the local");
        }, cleaned::add, raw -> raw == null ? null : new String(raw), true);
        String first = "resource";
        String equalButDistinct = new String(first);
        try {
            local.set(null);
            local.set(null);
            assertNull(local.get());
            local.set(first);
            assertNotSame(first, local.get());
            local.set(first);
            assertTrue(cleaned.isEmpty());
            local.set(equalButDistinct);
            assertEquals(1, cleaned.size());
            assertSame(first, cleaned.get(0));
            local.set(null);
            assertEquals(2, cleaned.size());
            assertSame(equalButDistinct, cleaned.get(1));
        } finally {
            local.remove();
        }
        assertEquals(2, cleaned.size());
    }

    @Test
    void ordinaryThreadHonoursTheDefaultTrackingMode() {
        List<Object> cleaned = new ArrayList<>();
        CleaningThreadLocal<Object> local = CleaningThreadLocal.withCleanup(cleaned::add);
        Object value = new Object();
        try {
            local.set(value);
            local.set(value);
            assertTrue(cleaned.isEmpty());
        } finally {
            local.remove();
        }
        boolean tracking = CleaningThreadLocal.class.desiredAssertionStatus()
                && !net.openhft.chronicle.core.Jvm.getBoolean("disable.ctl.orphan.tracking");
        assertEquals(tracking ? 1 : 0, cleaned.size());
    }
}
