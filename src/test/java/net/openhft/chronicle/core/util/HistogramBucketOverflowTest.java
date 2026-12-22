/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HistogramBucketOverflowTest {
    private static final int MAX = Integer.MAX_VALUE;

    @Test
    void overflowingSamplePreservesBucketAndTotal() {
        Histogram histogram = new Histogram(4, 2);
        int bucket = histogram.sample(3);
        seed(histogram, bucket, MAX - 1);
        histogram.sample(3);
        assertEquals(MAX, histogram.sampleCount()[bucket]);
        double median = histogram.typical();
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> histogram.sample(3));
        assertTrue(error.getMessage().contains("bucket " + bucket));
        assertEquals(MAX, histogram.totalCount());
        assertEquals(MAX, histogram.sampleCount()[bucket]);
        assertEquals(median, histogram.typical());
        histogram.sample(2);
        histogram.sample(32);
        histogram.sample(0.5);
        assertEquals(MAX + 3L, histogram.totalCount());
        assertEquals(1, histogram.overRange());
    }

    @Test
    void overflowingMergePreservesBothHistograms() {
        Histogram destination = new Histogram(4, 2);
        Histogram source = new Histogram(4, 2);
        int bucket = destination.sample(3);
        seed(destination, bucket, MAX - 1);
        source.sample(2);
        source.sample(3);
        source.sample(3);
        source.sample(32);
        int[] before = destination.sampleCount().clone();
        int[] increments = source.sampleCount().clone();
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> destination.add(source));
        assertTrue(error.getMessage().contains("bucket " + bucket));
        assertArrayEquals(before, destination.sampleCount());
        assertEquals(MAX - 1L, destination.totalCount());
        assertEquals(0, destination.overRange());
        assertArrayEquals(increments, source.sampleCount());
        assertEquals(4, source.totalCount());
        assertEquals(1, source.overRange());
    }

    @Test
    void overflowingSelfMergeIsAtomic() {
        Histogram histogram = new Histogram(4, 2);
        int bucket = histogram.sample(3);
        seed(histogram, bucket, MAX / 2 + 1);
        histogram.sample(2);
        int[] before = histogram.sampleCount().clone();
        long total = histogram.totalCount();
        assertThrows(IllegalStateException.class, () -> histogram.add(histogram));
        assertArrayEquals(before, histogram.sampleCount());
        assertEquals(total, histogram.totalCount());
    }

    @Test
    void mergeCanExactlyFillACombinedBucketAndUseOtherBuckets() {
        Histogram destination = new Histogram(4, 2);
        int bucket = destination.sample(3);
        seed(destination, bucket, MAX - 1);
        Histogram source = new Histogram(4, 2);
        source.sample(3);
        source.sample(2);
        source.sample(32);
        destination.add(source);
        assertEquals(MAX, destination.sampleCount()[bucket]);
        assertEquals(MAX + 2L, destination.totalCount());
        destination.add(new Histogram(4, 2));
        assertEquals(1, destination.overRange());
        assertEquals(MAX + 2L, destination.totalCount());
    }

    private static void seed(Histogram histogram, int bucket, int count) {
        histogram.init(histogram.powersOf2(), histogram.fractionBits(), 0, count, histogram.floor());
        histogram.sampleCount()[bucket] = count;
    }
}
