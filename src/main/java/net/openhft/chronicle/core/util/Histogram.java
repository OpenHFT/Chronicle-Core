/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.annotation.SingleThreaded;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;

/**
 * A {@link Histogram} class represents a histogram of samples. The histogram is defined by a set of buckets,
 * each of which counts the number of samples that fall into its range of values. The range of values for each
 * bucket is determined by a combination of the number of powers of 2 and the number of fraction bits.
 * <p>
 * Note that this class is marked as {@link SingleThreaded}, which means it is not safe for use by multiple threads
 * simultaneously.
 * <p>
 * This class implements the {@link NanoSampler} interface, which provides a method for sampling values in nanoseconds.
 */
@SingleThreaded
public class Histogram implements NanoSampler {
    private static final DecimalFormatSymbols ROOT_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.ROOT);
    private static final DecimalFormat F3 = new DecimalFormat("0.000", ROOT_SYMBOLS);
    private static final DecimalFormat F2 = new DecimalFormat("0.00", ROOT_SYMBOLS);
    private static final DecimalFormat F1 = new DecimalFormat("0.0", ROOT_SYMBOLS);
    private int fractionBits;
    private int powersOf2;
    private long overRange;
    private long totalCount;
    private long floor;
    private int[] sampleCount;

    /**
     * Creates a new Histogram with default parameters. The default number of powers of 2 is 42 and the default
     * number of fraction bits is 8.
     */
    public Histogram() {
        this(42, 8);
    }

    /**
     * Creates a new Histogram with the specified number of powers of 2 and fraction bits.
     *
     * @param powersOf2    the number of powers of 2 to use in the histogram
     * @param fractionBits the number of fraction bits to use in the histogram
     */
    public Histogram(int powersOf2, int fractionBits) {
        this(powersOf2, fractionBits, 1.0);
    }

    /**
     * Creates a new Histogram with the specified number of powers of 2, fraction bits, and minimum value.
     *
     * @param powersOf2    the number of powers of 2 to use in the histogram
     * @param fractionBits the number of fraction bits to use in the histogram
     * @param minValue     the minimum value for the histogram
     */
    public Histogram(int powersOf2, int fractionBits, double minValue) {
        this.powersOf2 = powersOf2;
        this.fractionBits = fractionBits;
        sampleCount = new int[powersOf2 << fractionBits];
        floor = Double.doubleToRawLongBits(minValue) >> (52 - fractionBits);
    }

    /**
     * @return Histogram for use with System.nanoTime() up to 4 second delay.
     */
    @NotNull
    public static Histogram timeMicros() {
        return new Histogram(22 /* 4 seconds */, 3 /* 2 decimal places */, 1000.0 /* nano-seconds */);
    }

    /**
     * Calculates the percentiles for a given count.
     *
     * @param count the count of values
     * @return an array of doubles representing the calculated percentiles
     */
    public static double[] percentilesFor(long count) {
        List<Double> values = new ArrayList<>();
        values.add(50 / 100.0);
        values.add(90 / 100.0);
        values.add(99 / 100.0);
        if (count > 10_000)
            values.add(0.997);
        for (int x = 1000; x <= 10_000_000; x *= 10) {
            if (count < 100L * x)
                break;
            values.add(1 - 1.0 / x);
            if (count < 300L * x)
                break;
            values.add(1 - 3.0 / (10 * x));
        }
        values.add(100 / 100.0);
        return values.stream().mapToDouble(d -> d).toArray();
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof Histogram))
            return false;
        @NotNull Histogram h = (Histogram) obj;
        if (!(powersOf2 == h.powersOf2
                && fractionBits == h.fractionBits
                && floor == h.floor))
            return false;
        return Arrays.equals(sampleCount, h.sampleCount);
    }

    @Override
    public int hashCode() {
        int result = fractionBits;
        result = 31 * result + powersOf2;
        result = 31 * result + (int) (overRange ^ (overRange >>> 32));
        result = 31 * result + (int) (totalCount ^ (totalCount >>> 32));
        result = 31 * result + (int) (floor ^ (floor >>> 32));
        result = 31 * result + Arrays.hashCode(sampleCount);
        return result;
    }

    @NotNull
    @Override
    public String toString() {
        return "Histogram{" +
                "fractionBits=" + fractionBits +
                ", powersOf2=" + powersOf2 +
                ", overRange=" + overRange +
                ", totalCount=" + totalCount +
                ", floor=" + floor +
                ", sampleCount=" + Arrays.toString(sampleCount) +
                '}';
    }

    /**
     * Re initialise this histogram from deserialized data
     */
    public void init(int powersOf2, int fractionBits, long overRange, long totalCount, long floor) {
        this.powersOf2 = powersOf2;
        this.fractionBits = fractionBits;
        this.overRange = overRange;
        this.totalCount = totalCount;
        this.floor = floor;

        int minSampleCountLength = powersOf2 << fractionBits;
        if (sampleCount.length < minSampleCountLength)
            sampleCount = new int[minSampleCountLength];
    }

    /**
     * Restores the exact bucket range of a recorded histogram, including a partial final power of two.
     * The supplied counts become this histogram's live storage. The caller must relinquish the array.
     *
     * @param fractionBits number of fraction bits per bucket, from zero through thirty
     * @param overRange recorded number of above-range samples
     * @param totalCount recorded sample total
     * @param floor recorded floor in bucket units
     * @param counts recorded buckets in ascending order, empty for an overflow-only histogram
     * @throws IllegalArgumentException if the fraction bit count is outside zero through thirty
     */
    public void initFromSamples(int fractionBits, long overRange, long totalCount, long floor, @NotNull int[] counts) {
        if (fractionBits < 0 || fractionBits > 30)
            throw new IllegalArgumentException("Invalid histogram range: fractionBits=" + fractionBits + ", buckets=" + counts.length);
        this.powersOf2 = 1 + ((counts.length - 1) >> fractionBits);
        this.fractionBits = fractionBits;
        this.overRange = overRange;
        this.totalCount = totalCount;
        this.floor = floor;
        this.sampleCount = counts;
    }

    public int fractionBits() {
        return fractionBits;
    }

    public int powersOf2() {
        return powersOf2;
    }

    /**
     * Returns how many samples exceeded the top bucket.
     */
    public long overRange() {
        return overRange;
    }

    public int[] sampleCount() {
        return sampleCount;
    }

    /**
     * Adds the contents of another histogram to this one. The other histogram must have the same number of powers of 2
     * and fraction bits as this one.
     *
     * @param h the other histogram
     * @throws IllegalArgumentException if the two histograms have different physical bucket counts
     * @throws AssertionError if the other histogram does not have the same number of powers of 2 and fraction bits
     * @throws IllegalStateException if a merged bucket would exceed {@link Integer#MAX_VALUE}.
     *                               The destination retains its previous counts.
     */
    public void add(@NotNull Histogram h) {
        if (sampleCount.length != h.sampleCount.length)
            throw new IllegalArgumentException("Histograms cover different bucket ranges");
        assert powersOf2 == h.powersOf2;
        assert fractionBits == h.fractionBits;
        for (int i = 0; i < sampleCount.length; i++) {
            if ((long) sampleCount[i] + h.sampleCount[i] > Integer.MAX_VALUE)
                throw bucketOverflow(i);
        }
        totalCount += h.totalCount;
        overRange += h.overRange;
        for (int i = 0; i < sampleCount.length; i++)
            sampleCount[i] += h.sampleCount[i];
    }

    /**
     * Samples a value and updates the histogram accordingly. The value is placed into a bucket based on its size,
     * with the bucket ranges determined by the powers of 2 and fraction bits specified when the histogram was created.
     *
     * @param time the value to sample
     * @return the bucket that the value was placed in
     * @throws IllegalStateException if the selected bucket already contains {@link Integer#MAX_VALUE}
     *                               samples. The sample is excluded from the total.
     */
    public int sample(double time) {
        long bucket = bucketFor(time);
        if (bucket >= sampleCount.length)
            overRange++;
        else if (bucket >= 0) {
            int index = (int) bucket;
            if (sampleCount[index] == Integer.MAX_VALUE)
                throw bucketOverflow(index);
            sampleCount[index]++;
        }
        totalCount++;
        return clampBucketIndex(bucket);
    }

    private static IllegalStateException bucketOverflow(int bucket) {
        return new IllegalStateException("Histogram bucket " + bucket + " would exceed " + Integer.MAX_VALUE + " samples");
    }

    /**
     * Gets the minimum value in the histogram.
     *
     * @return the minimum value
     */
    public double min() {
        return percentile(0.0);
    }

    /**
     * Gets the median value in the histogram.
     *
     * @return the median value
     */
    public double typical() {
        return percentile(0.5);
    }

    /**
     * Gets the maximum value in the histogram.
     *
     * @return the maximum value
     */
    public double max() {
        return percentile(1.0);
    }

    public double percentile(double fraction) {
        if (fraction <= 0) {
            for (int i = 0; i < sampleCount.length; i++) {
                if (sampleCount[i] <= 0)
                    continue;
                long bits = ((((i + floor) << 1) + 1) << (51 - fractionBits));
                return Double.longBitsToDouble(bits);
            }
            return 1;
        }
        long value = (long) (totalCount * (1 - fraction));
        value -= overRange;
        if (value < 0)
            return Double.POSITIVE_INFINITY;
        for (int i = sampleCount.length - 1; i >= 0; i--) {
            value -= sampleCount[i];
            if (value < 0) {
                long bits = ((((i + floor) << 1) + 1) << (51 - fractionBits));
                return Double.longBitsToDouble(bits);
            }
        }
        return 1;
    }

    /**
     * Calculates the percentage of values that are less than the given time.
     *
     * @param time the time to compare the values against
     * @return the percentage of values less than the given time
     */
    public double percentageLessThan(double time) {
        long bucket = bucketFor(time);
        long count = (bucket < 0 || sampleCount.length == 0)
                ? 0L
                : IntStream.rangeClosed(0, (int) Math.min(bucket, (long) sampleCount.length - 1))
                .mapToLong(i -> sampleCount[i])
                .sum();
        long perthousand = 1000L * count / totalCount;
        return perthousand / 10.0;
    }

    private long bucketFor(double time) {
        return (Double.doubleToRawLongBits(time) >> (52 - fractionBits)) - floor;
    }

    private static int clampBucketIndex(long bucket) {
        if (bucket > Integer.MAX_VALUE)
            return Integer.MAX_VALUE;
        if (bucket < Integer.MIN_VALUE)
            return Integer.MIN_VALUE;
        return (int) bucket;
    }

    /**
     * Calculates an array of percentiles based on the total count.
     *
     * @return an array of percentiles
     */
    public double @NotNull [] getPercentiles() {
        return getPercentiles(percentilesFor(totalCount));
    }

    /**
     * Calculates an array of percentiles for the given set of values.
     *
     * @param percentileFor an array of values for which to calculate percentiles
     * @return an array of calculated percentiles
     */
    public double @NotNull [] getPercentiles(double[] percentileFor) {
        return DoubleStream.of(percentileFor).map(this::percentile).toArray();
    }

    /**
     * Returns a string representation of the histogram in a format suitable for display in microseconds.
     * This is a convenience method that uses a default function to convert the values to microseconds.
     *
     * @return a string representation of the histogram
     */
    @NotNull
    public String toMicrosFormat() {
        return toMicrosFormat(t -> t / 1e3);
    }

    /**
     * Returns a string representation of the histogram in a format suitable for display in microseconds,
     * using {@link Locale#ROOT} numeric formatting.
     * The given function is used to convert the values to microseconds.
     *
     * @param toMicros a function that converts a value to microseconds
     * @return a string representation of the histogram
     */
    @NotNull
    public String toMicrosFormat(@NotNull DoubleFunction<Double> toMicros) {
        if (totalCount < 1_000_000)
            return "50/90 99/99.9 99.99 - worst " + was() +
                    p(toMicros.apply(percentile(0.5))) + " / " +
                    p(toMicros.apply(percentile(0.9))) + "  " +
                    p(toMicros.apply(percentile(0.99))) + " / " +
                    p(toMicros.apply(percentile(0.999))) + "  " +
                    p(toMicros.apply(percentile(0.9999))) + " - " +
                    p(toMicros.apply(percentile(1)));

        if (totalCount < 10_000_000)
            return "50/90 99/99.9 99.99/99.999 - worst " + was() +
                    p(toMicros.apply(percentile(0.5))) + " / " +
                    p(toMicros.apply(percentile(0.9))) + "  " +
                    p(toMicros.apply(percentile(0.99))) + " / " +
                    p(toMicros.apply(percentile(0.999))) + "  " +
                    p(toMicros.apply(percentile(0.9999))) + " / " +
                    p(toMicros.apply(percentile(0.99999))) + " - " +
                    p(toMicros.apply(percentile(1)));

        return "50/90 99/99.9 99.99/99.999 99.9999/worst " + was() +
                p(toMicros.apply(percentile(0.5))) + " / " +
                p(toMicros.apply(percentile(0.9))) + "  " +
                p(toMicros.apply(percentile(0.99))) + " / " +
                p(toMicros.apply(percentile(0.999))) + "  " +
                p(toMicros.apply(percentile(0.9999))) + " / " +
                p(toMicros.apply(percentile(0.99999))) + "  " +
                p(toMicros.apply(percentile(0.999999))) + " / " +
                p(toMicros.apply(percentile(1)));
    }

    /**
     * Returns a string representation of the histogram in a long format suitable for display in microseconds.
     * This is a convenience method that uses a default function to convert the values to microseconds.
     *
     * @return a string representation of the histogram
     */
    @NotNull
    public String toLongMicrosFormat() {
        return toLongMicrosFormat(t -> t / 1e3);
    }

    /**
     * Returns a string representation of the histogram in a long format suitable for display in microseconds,
     * using {@link Locale#ROOT} numeric formatting.
     * The given function is used to convert the values to microseconds.
     *
     * @param toMicros a function that converts a value to microseconds
     * @return a string representation of the histogram
     */
    @NotNull
    public String toLongMicrosFormat(@NotNull DoubleFunction<Double> toMicros) {
        if (totalCount < 1_000_000)
            return "50/90 97/99 99.7/99.9 99.97/99.99 - worst " + was() +
                    first4nines(toMicros) + " - " +
                    p(toMicros.apply(percentile(1)));

        if (totalCount < 10_000_000)
            return "50/90 97/99 99.7/99.9 99.97/99.99 99.997/99.999 - worst " + was() +
                    first4nines(toMicros) + "  " +
                    p(toMicros.apply(percentile(0.99997))) + " / " +
                    p(toMicros.apply(percentile(0.99999))) + " - " +
                    p(toMicros.apply(percentile(1)));

        return "50/90 97/99 99.7/99.9 99.97/99.99 99.997/99.999 99.9997/99.9999 - worst " + was() +
                first4nines(toMicros) + "  " +
                p(toMicros.apply(percentile(0.99997))) + " / " +
                p(toMicros.apply(percentile(0.99999))) + "  " +
                p(toMicros.apply(percentile(0.999997))) + " / " +
                p(toMicros.apply(percentile(0.999999))) + " - " +
                p(toMicros.apply(percentile(1)));
    }

    protected String was() {
        return "was ";
    }

    @NotNull
    private String first4nines(@NotNull DoubleFunction<Double> toMicros) {
        return p(toMicros.apply(percentile(0.5))) + " / " +
                p(toMicros.apply(percentile(0.9))) + "  " +
                p(toMicros.apply(percentile(0.97))) + " / " +
                p(toMicros.apply(percentile(0.99))) + "  " +
                p(toMicros.apply(percentile(0.997))) + " / " +
                p(toMicros.apply(percentile(0.999))) + "  " +
                p(toMicros.apply(percentile(0.9997))) + " / " +
                p(toMicros.apply(percentile(0.9999)));
    }

    @NotNull
    private String p(double v) {
        double v2 = v * 100 / (1 << fractionBits);
        // Uses non thread safe static fields.
        synchronized (Histogram.class) {
            return v2 < 1 ? F3.format(v) :
                    v2 < 10 ? F2.format(v) :
                            v2 < 100 ? F1.format(v) :
                                    v2 < 1000 ? Long.toString(Math.round(v)) :
                                            String.format(Locale.ROOT, "%,d", Math.round(v / 10) * 10);
        }
    }

    public long totalCount() {
        return totalCount;
    }

    public long floor() {
        return floor;
    }

    public void reset() {
        totalCount = overRange = 0;

        Arrays.fill(sampleCount, 0);
    }

    @Override
    public void sampleNanos(long durationNs) {
        sample(durationNs);
    }
}
