/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.CoreTestCommon;
import net.openhft.chronicle.core.internal.ClassUtil;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringUtilsJava25Test extends CoreTestCommon {

    private static final class PrivateFieldHolder {
        private int secret = 42;
    }

    @Test
    void extractBytesAndCoderStayConsistentAcrossLatin1Utf16AndSurrogates() {
        String ascii = "Chronicle-25";
        byte[] asciiBytes = StringUtils.extractBytes(ascii);
        assertEquals(0, StringUtils.getStringCoder(ascii));
        assertEquals(ascii.length(), asciiBytes.length);
        for (int i = 0; i < ascii.length(); i++) {
            assertEquals((byte) ascii.charAt(i), asciiBytes[i]);
        }

        String latin1 = "caf\u00e9-\u00ff";
        byte[] latin1Bytes = StringUtils.extractBytes(latin1);
        assertEquals(0, StringUtils.getStringCoder(latin1));
        assertEquals(latin1.length(), latin1Bytes.length);
        assertEquals((byte) 0xe9, latin1Bytes[3]);
        assertEquals((byte) 0xff, latin1Bytes[latin1.length() - 1]);

        String[] utf16Cases = {"\u20ac", "\uD83D\uDE00", "a\uD83Db"};
        for (String s : utf16Cases) {
            byte[] bytes = StringUtils.extractBytes(s);
            assertEquals(1, StringUtils.getStringCoder(s));
            assertEquals(s.length() * 2, bytes.length);
            for (int i = 0; i < s.length(); i++) {
                char expected = s.charAt(i);
                int lo = bytes[i * 2] & 0xFF;
                int hi = bytes[i * 2 + 1] & 0xFF;
                char decoded = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN
                        ? (char) (lo | (hi << 8))
                        : (char) ((lo << 8) | hi);
                assertEquals(expected, decoded);
            }
        }
    }

    @Test
    void setCountExtractCharsAndEqualityWorkWithoutUnsafe() {
        StringBuilder sb = new StringBuilder("abcdef");
        StringUtils.setCount(sb, 3);
        assertEquals("abc", sb.toString());
        assertEquals(3, sb.length());

        assertTrue(StringUtils.isEqual(sb, "abc"));
        assertFalse(StringUtils.isEqual(sb, "abd"));
        assertTrue(StringUtils.endsWith("chronicle.cq4", ".cq4"));
        assertFalse(StringUtils.endsWith("chronicle.cq4", ".txt"));

        char[] chars = StringUtils.extractChars(sb);
        assertTrue(chars.length >= 3);
        assertEquals('a', chars[0]);
        assertEquals('b', chars[1]);
        assertEquals('c', chars[2]);
    }

    @Test
    void classUtilSetAccessibleHandlesApplicationPrivateField() throws Exception {
        Field field = PrivateFieldHolder.class.getDeclaredField("secret");
        ClassUtil.setAccessible(field);
        PrivateFieldHolder holder = new PrivateFieldHolder();
        assertEquals(42, field.getInt(holder));
    }
}
