/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HistogramRecordedRangeTest {
    @Test
    void zeroRecordedBucketsRemainOverflowOnly() {
        Histogram h = new Histogram(16, 2);
        h.initFromSamples(2, 1, 1, h.floor(), new int[0]);
        assertEquals(0, h.powersOf2());
        h.sample(144);
        assertEquals(0, h.sampleCount().length);
        assertEquals(2, h.totalCount());
        assertEquals(2, h.overRange());
        assertEquals(Double.POSITIVE_INFINITY, h.max());
        assertEquals(0.0, h.percentageLessThan(144), 0.0);
    }

    @Test
    void partialFinalPowerKeepsItsExactSamplingBoundary() {
        Histogram h = new Histogram(16, 2);
        long floor = h.floor();
        int[] bins = new int[10];
        bins[9] = 1;
        h.initFromSamples(2, 0, 1, floor, bins);
        assertSame(bins, h.sampleCount());
        assertEquals(3, h.powersOf2());
        assertEquals(9, h.sample(5.0));
        assertEquals(10, h.sample(6.0));
        assertEquals(2, h.sampleCount()[9]);
        assertEquals(1, h.overRange());
        assertEquals(3, h.totalCount());
        assertEquals(66.6, h.percentageLessThan(100.0), 0.01);
        Histogram other = new Histogram();
        other.initFromSamples(2, 1, 3, floor, bins.clone());
        assertEquals(h, other);
        other.add(h);
        assertEquals(4, other.sampleCount()[9]);
        assertEquals(2, other.overRange());
    }

    @Test
    void invalidRangeLeavesPreviousStateIntact() {
        Histogram h = new Histogram(2, 2);
        h.sample(1.625);
        int[] existing = h.sampleCount();
        assertThrows(IllegalArgumentException.class, () -> h.initFromSamples(-1, 0, 9, 0, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> h.initFromSamples(31, 0, 9, 0, new int[1]));
        assertSame(existing, h.sampleCount());
        assertEquals(1.625, h.max());
        assertEquals(1, h.totalCount());
    }

    @Test
    void largeBucketOffsetAboveRangeDoesNotWrapIntoBucketZero() {
        long floor = Double.doubleToRawLongBits(1.0) >> (52 - 30);
        Histogram h = new Histogram();
        h.initFromSamples(30, 0, 0, floor, new int[1]);

        // Offset for 16.0 at fractionBits=30 is 4L << 30 == 2^32, which narrows to 0 as an int.
        assertEquals(Integer.MAX_VALUE, h.sample(16.0));
        assertEquals(1, h.overRange());
        assertEquals(1, h.totalCount());
        assertEquals(0, h.sampleCount()[0]);
        assertEquals(Double.POSITIVE_INFINITY, h.max());
        assertEquals(0.0, h.percentageLessThan(1.0), 0.0);
        assertEquals(0.0, h.percentageLessThan(16.0), 0.0);

        // With a sample in bucket 1, percentageLessThan(16.0) must include all in-range buckets
        // rather than wrapping 2^32 to bucket 0 and omitting bucket 1.
        Histogram twoBucket = new Histogram();
        twoBucket.initFromSamples(30, 1, 2, floor, new int[]{0, 1});
        assertEquals(0.0, twoBucket.percentageLessThan(1.0), 0.0);
        assertEquals(50.0, twoBucket.percentageLessThan(16.0), 0.0);
    }

    @Test
    void largeNegativeBucketOffsetBelowFloorDoesNotWrapPositive() {
        long floor = Double.doubleToRawLongBits(1.0) >> (52 - 30);
        Histogram h = new Histogram();
        h.initFromSamples(30, 0, 1, floor, new int[]{1});

        // Offset for 0.0 at fractionBits=30 is -(1023L << 30), which narrows to a positive int.
        assertEquals(Integer.MIN_VALUE, h.sample(0.0));
        assertEquals(0, h.overRange());
        assertEquals(2, h.totalCount());
        assertEquals(1, h.sampleCount()[0]);
        assertEquals(0.0, h.percentageLessThan(0.0), 0.0);
        assertEquals(50.0, h.percentageLessThan(1.0), 0.0);
    }
}
