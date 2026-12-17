/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.io;

import net.openhft.chronicle.core.CoreTestCommon;
import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.onoes.ExceptionKey;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AbstractCloseableTest extends CoreTestCommon {

    @Test
    void independentObserversSeeTheSameOutcomeBeforeAndAfterClose() {
        MyCloseable resource = new MyCloseable();
        CompletableFuture<Void> pending = resource.closeCompletion().toCompletableFuture();
        resource.closeCompletion().toCompletableFuture().cancel(false);
        assertFalse(pending.isDone());
        resource.close();
        pending.join();
        resource.closeCompletion().toCompletableFuture().join();
        assertEquals(1, resource.performClose);
    }

    @Test
    void lateObserverReceivesOriginalBackgroundCloseFailure() throws Exception {
        expectException("Error occurred in close method");
        IllegalStateException fault = new IllegalStateException("injected close failure");
        AbstractCloseable resource = new AbstractCloseable() {
            @Override protected boolean shouldPerformCloseInBackground() { return true; }
            @Override protected void performClose() { throw fault; }
        };
        resource.close();
        BackgroundResourceReleaser.releasePendingResources();
        ExecutionException failed = assertThrows(ExecutionException.class, () ->
                resource.closeCompletion().toCompletableFuture().get(5, TimeUnit.SECONDS));
        assertSame(fault, failed.getCause());
        assertTrue(resource.isClosed());
    }

    @Test
    void close() throws IllegalStateException {
        MyCloseable mc = new MyCloseable();
        assertFalse(mc.isClosed());
        assertEquals(0, mc.performClose);

        mc.throwExceptionIfClosed();

        mc.close();
        assertTrue(mc.isClosed());
        assertEquals(1, mc.performClose);

        mc.close();
        assertTrue(mc.isClosed());
        assertEquals(1, mc.performClose);
    }

    @Test
    void throwExceptionIfClosed() throws IllegalStateException {
        MyCloseable mc = new MyCloseable();
        mc.close();

        assertThrows(IllegalStateException.class, mc::throwExceptionIfClosed);
    }

    @Test
    void warnAndCloseIfNotClosed() {
        Jvm.setResourceTracing(true);

        Map<ExceptionKey, Integer> map = Jvm.recordExceptions();
        MyCloseable mc = new MyCloseable();

        // not recorded for now.
        System.err.println("!!! The following warning is expected !!!");
        mc.warnAndCloseIfNotClosed();

        assertTrue(mc.isClosed());
        Jvm.resetExceptionHandlers();
        if (!AbstractCloseable.DISABLE_DISCARD_WARNING)
            assertEquals("Discarded without closing\n" +
                            "java.lang.IllegalStateException: net.openhft.chronicle.core.StackTrace: net.openhft.chronicle.core.io.AbstractCloseableTest$MyCloseable created here on main",
                    map.keySet().stream()
                            .map(e -> e.message() + "\n" + e.throwable())
                            .collect(Collectors.joining(", "))
                            .split(" at ")[0]);
    }

    @Test
    void assertCloseable() {

        final MyCloseable myCloseable = new MyCloseable() {
            int cnt = 0;

            @Override
            protected void assertCloseable() {
                if (cnt++ == 0)
                    throw new IllegalStateException("First close will always fail!");
            }
        };

        try {
            myCloseable.close();
            fail();
        } catch (IllegalStateException expected) {
            // do Nothing
        }
        assertEquals(0, myCloseable.performClose);

        myCloseable.close();
        assertEquals(1, myCloseable.performClose);
    }

    static class MyCloseable extends AbstractCloseable {
        int performClose;

        @Override
        protected void performClose() {
            assertTrue(isClosing());
            assertFalse(isClosed());
            performClose++;
        }
    }
}
