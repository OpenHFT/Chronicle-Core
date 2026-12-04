/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.time;

import net.openhft.chronicle.core.CoreTestCommon;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.LongUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class UniqueMicroTimeProviderTest extends CoreTestCommon {
    private UniqueMicroTimeProvider timeProvider;
    private SetTimeProvider setTimeProvider;

    @BeforeEach
    void setUp() {
        timeProvider = new UniqueMicroTimeProvider();
        setTimeProvider = new SetTimeProvider(0);
        timeProvider.provider(setTimeProvider);
    }

    @Test
    void shouldProvideUniqueTimeAcrossThreadsMillis() throws Exception {
        assertConcurrentTimestamps(100, 1, 100, 1, iteration -> {
            setTimeProvider.advanceMicros(iteration * 100);
            return timeProvider.currentTimeMillis();
        });
    }

    @Test
    void shouldProvideUniqueTimeAcrossThreadsMicros() throws Exception {
        assertConcurrentTimestamps(50, 50, 1000, 1, iteration -> {
            setTimeProvider.advanceMicros(iteration);
            return timeProvider.currentTimeMicros();
        });
    }

    @Test
    void shouldProvideUniqueTimeAcrossThreadsNanos() throws Exception {
        assertConcurrentTimestamps(50, 50, 500, 1000, iteration -> {
            setTimeProvider.advanceNanos(iteration);
            return timeProvider.currentTimeNanos();
        });
    }

    private void assertConcurrentTimestamps(int threads, int factor, int iterations, long resolution,
                                            LongUnaryOperator nextTimestamp) throws Exception {
        // Each task owns a disjoint slice. Primitive storage retains every sample without
        // the boxed values and hash-table nodes that exhaust a 512 MiB heap on Zing.
        long[] timestamps = new long[threads * factor * iterations];
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        List<Future<?>> workers = new ArrayList<>(threads * factor);
        long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(1);
        try {
            for (int task = 0; task < threads * factor; task++) {
                int offset = task * iterations;
                workers.add(executor.submit(() -> {
                    long previous = 0;
                    for (int iteration = 0; iteration < iterations; iteration++) {
                        long timestamp = nextTimestamp.applyAsLong(iteration);
                        assertTrue(timestamp / resolution > previous / resolution,
                                "Timestamps must increase at the required resolution");
                        timestamps[offset + iteration] = timestamp;
                        previous = timestamp;
                    }
                }));
            }
            executor.shutdown();
            // Future.get propagates assertion failures and allocation errors to JUnit.
            for (Future<?> worker : workers)
                worker.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "Timestamp workers did not stop");
        }
        Arrays.sort(timestamps);
        for (int i = 1; i < timestamps.length; i++)
            assertNotEquals(timestamps[i - 1], timestamps[i], "All generated timestamps must be unique");
    }

    @Test
    void shouldAdvanceTimeWhenExceedingCallsPerSecond() {
        final int iterations = 1_000_001;
        long lastTimeMicros = 0;

        for (int i = 0; i < iterations; i++) {
            setTimeProvider.advanceNanos(i);
            long currentTimeMicros = timeProvider.currentTimeMicros();
            assertTrue(currentTimeMicros > lastTimeMicros, "Each timestamp must be greater than the last");
            lastTimeMicros = currentTimeMicros;
        }
    }

    @Test
    void currentTimeMillisShouldBeCorrect() {
        int iterations = 1_000;
        long lastTimeMillis = 0;
        final long startTimeMillis = setTimeProvider.currentTimeMillis();

        for (int i = 0; i < iterations; i++) {
            setTimeProvider.advanceNanos(i);
            long currentTimeMillis = timeProvider.currentTimeMillis();
            assertTrue(currentTimeMillis >= startTimeMillis);
            assertTrue(currentTimeMillis <= startTimeMillis + iterations);
            assertTrue(currentTimeMillis > lastTimeMillis, "Millisecond timestamps must increase");
            lastTimeMillis = currentTimeMillis;
        }
    }

    @Test
    void currentTimeMicrosShouldBeCorrect() {
        long lastTimeMicros = 0;

        for (int i = 0; i < 4_000; i++) {
            setTimeProvider.advanceNanos(i);
            long currentTimeMicros = timeProvider.currentTimeMicros();
            assertTrue(currentTimeMicros > lastTimeMicros, "Microsecond timestamps must increase");
            lastTimeMicros = currentTimeMicros;
        }
    }

    @Test
    void currentTimeMicrosShouldBeCorrectBackwards() {
        long lastTimeMicros = 0;

        for (int i = 0; i < 4_000; i++) {
            setTimeProvider.advanceNanos(-i);
            long currentTimeMicros = timeProvider.currentTimeMicros();
            assertTrue(currentTimeMicros > lastTimeMicros, "Microsecond timestamps must increase");
            lastTimeMicros = currentTimeMicros;
        }
    }

    @Test
    void currentTimeNanosShouldBeCorrect() {
        long lastTimeMicros = 0;

        for (int i = 0; i < 4_000; i++) {
            setTimeProvider.advanceNanos(i);
            long currentTimeNanos = timeProvider.currentTimeNanos();
            assertTrue(currentTimeNanos / 1000 > lastTimeMicros, "Nanosecond timestamps adjusted to microsecond level should increase");
            lastTimeMicros = currentTimeNanos / 1000;
        }
    }
}
