/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.CoreTestCommon;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Covers per-code-unit case folding, including previously equal BMP pairs.
 */
class StringUtilsCaseFoldTest extends CoreTestCommon {

    private static final String SMALL_FINAL_SIGMA = "\u03c2";
    private static final String SMALL_SIGMA = "\u03c3";
    private static final String CAPITAL_SIGMA = "\u03a3";
    private static final String MICRO_SIGN = "\u00b5";
    private static final String SMALL_MU = "\u03bc";
    private static final String CAPITAL_MU = "\u039c";

    @Test
    void equalsCaseIgnoreMatchesJdkForFinalSigma() {
        assertTrue(SMALL_FINAL_SIGMA.equalsIgnoreCase(SMALL_SIGMA));
        assertTrue(StringUtils.equalsCaseIgnore(new StringBuilder(SMALL_FINAL_SIGMA), SMALL_SIGMA));
        assertTrue(StringUtils.equalsCaseIgnore(SMALL_FINAL_SIGMA, CAPITAL_SIGMA));
    }

    @Test
    void equalsCaseIgnoreMatchesJdkForMicroSign() {
        assertTrue(MICRO_SIGN.equalsIgnoreCase(SMALL_MU));
        assertTrue(StringUtils.equalsCaseIgnore(MICRO_SIGN, SMALL_MU));
        assertTrue(StringUtils.equalsCaseIgnore(MICRO_SIGN, CAPITAL_MU));
    }

    @Test
    void equalsCaseIgnoreAgreesWithJdkAcrossBmp() {
        StringBuilder mismatches = new StringBuilder();
        for (int c = 0; c <= Character.MAX_VALUE; c++) {
            char ch = (char) c;
            char[] variants = {Character.toUpperCase(ch), Character.toLowerCase(ch), Character.toTitleCase(ch)};
            for (char v : variants) {
                String a = String.valueOf(ch);
                String b = String.valueOf(v);
                if (a.equalsIgnoreCase(b) != StringUtils.equalsCaseIgnore(new StringBuilder(a), b))
                    mismatches.append(Integer.toHexString(c)).append('/').append(Integer.toHexString(v)).append(' ');
            }
        }
        assertEquals("", mismatches.toString());
    }

    @Test
    void preservesEveryPairWithTheSameLowercaseCodeUnit() {
        // Compare each new member with all earlier members of its lowercase bucket.
        int[] first = new int[Character.MAX_VALUE + 1];
        int[] next = new int[first.length];
        Arrays.fill(first, -1);
        for (int code = 0; code < first.length; code++) {
            char key = Character.toLowerCase((char) code);
            String value = Character.toString((char) code);
            for (int earlier = first[key]; earlier >= 0; earlier = next[earlier])
                assertTrue(StringUtils.equalsCaseIgnore(value, Character.toString((char) earlier)));
            next[code] = first[key];
            first[key] = code;
        }
    }

    @Test
    void supplementaryCharactersMatchOnlyTheirExactSurrogatePair() {
        String upper = new String(Character.toChars(0x10400));
        String lower = new String(Character.toChars(0x10428));
        assertTrue(StringUtils.equalsCaseIgnore(new StringBuilder(upper), upper));
        assertFalse(StringUtils.equalsCaseIgnore(new StringBuilder(upper), lower));
        assertFalse(StringUtils.startsWith(upper, lower));
        assertFalse(StringUtils.endsWith(upper, lower));
    }

    @Test
    void equalsCaseIgnoreStillRejectsDifferentText() {
        assertTrue(StringUtils.equalsCaseIgnore("Hello", "hELLO"));
        assertFalse(StringUtils.equalsCaseIgnore("Hello", "Help!"));
        assertFalse(StringUtils.equalsCaseIgnore(null, "a"));
        assertFalse(StringUtils.equalsCaseIgnore("ab", "a"));
        assertFalse(StringUtils.equalsCaseIgnore(SMALL_SIGMA, SMALL_MU));
    }

    @Test
    void startsWithMatchesRegionMatches() {
        assertTrue((SMALL_FINAL_SIGMA + "x").regionMatches(true, 0, SMALL_SIGMA, 0, 1));
        assertTrue(StringUtils.startsWith(SMALL_FINAL_SIGMA + "x", SMALL_SIGMA));
        assertTrue(StringUtils.startsWith(new StringBuilder(SMALL_FINAL_SIGMA + "x"), CAPITAL_SIGMA));
        assertTrue(StringUtils.startsWith(MICRO_SIGN + "x", SMALL_MU));
    }

    @Test
    void endsWithMatchesRegionMatches() {
        assertTrue(("x" + MICRO_SIGN).regionMatches(true, 1, SMALL_MU, 0, 1));
        assertTrue(StringUtils.endsWith("x" + MICRO_SIGN, SMALL_MU));
        assertTrue(StringUtils.endsWith(new StringBuilder("x" + SMALL_FINAL_SIGMA), SMALL_SIGMA));
    }

    @Test
    void startsWithAndEndsWithAsciiUnchanged() {
        assertTrue(StringUtils.startsWith("Hello", "hE"));
        assertTrue(StringUtils.endsWith("xHello", "LLO"));
        assertTrue(StringUtils.startsWith("0O17", "0o"));
        assertFalse(StringUtils.startsWith("Hello", "hx"));
        assertFalse(StringUtils.endsWith("Hello", "lLx"));
        assertFalse(StringUtils.startsWith("He", "Hello"));
        assertFalse(StringUtils.endsWith("lo", "Hello"));
    }
}
