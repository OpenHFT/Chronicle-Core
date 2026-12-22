/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.CoreTestCommon;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistogramLocaleFormatTest extends CoreTestCommon {

    @Test
    void toMicrosFormatUsesRootLocaleUnderGermanyFormatLocale() {
        Locale previousFormat = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);

            Histogram h = new Histogram(32, 7);
            h.sample(8_070);

            String f3Summary = h.toMicrosFormat(v -> 0.500);
            assertTrue(f3Summary.contains("0.500"), () -> "Expected root F3 decimal separator in: " + f3Summary);
            assertFalse(f3Summary.contains("0,500"), () -> "Unexpected locale decimal comma in: " + f3Summary);

            String f2Summary = h.toMicrosFormat(v -> 8.07);
            assertTrue(f2Summary.contains("8.07"), () -> "Expected root F2 decimal separator in: " + f2Summary);
            assertFalse(f2Summary.contains("8,07"), () -> "Unexpected locale decimal comma in: " + f2Summary);

            String f1Summary = h.toMicrosFormat(v -> 50.2);
            assertTrue(f1Summary.contains("50.2"), () -> "Expected root F1 decimal separator in: " + f1Summary);
            assertFalse(f1Summary.contains("50,2"), () -> "Unexpected locale decimal comma in: " + f1Summary);

            String groupedSummary = h.toMicrosFormat(v -> 10_000.0);
            assertTrue(groupedSummary.contains("10,000"), () -> "Expected root grouping comma in: " + groupedSummary);
            assertFalse(groupedSummary.contains("10.000"), () -> "Unexpected locale grouping dot in: " + groupedSummary);
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previousFormat);
        }
    }

    @Test
    void toLongMicrosFormatUsesRootLocaleUnderGermanyFormatLocale() {
        Locale previousFormat = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);

            Histogram histogram = new Histogram(32, 7);
            histogram.sample(8_070);
            String summary = histogram.toLongMicrosFormat(v -> 8.07);
            assertTrue(summary.contains("8.07"), () -> "Expected root decimal separator in: " + summary);
            assertFalse(summary.contains("8,07"), () -> "Unexpected locale decimal comma in: " + summary);
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previousFormat);
        }
    }
}
