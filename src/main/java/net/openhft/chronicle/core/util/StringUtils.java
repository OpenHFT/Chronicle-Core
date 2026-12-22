/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.Maths;
import net.openhft.chronicle.core.UnsafeMemory;
import net.openhft.chronicle.core.annotation.Java9;
import net.openhft.chronicle.core.internal.Bootstrap;
import net.openhft.chronicle.core.internal.ClassUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

import static java.lang.Character.toLowerCase;

/**
 * A utility class that provides a collection of static methods for advanced string manipulation.
 * <p>
 * This class contains methods for handling {@link CharSequence} and {@link StringBuilder} instances, including:
 * <ul>
 *   <li>Comparing {@link CharSequence}s for content equality.</li>
 *   <li>Checking if a {@link CharSequence} starts or ends with a specific substring.</li>
 *   <li>Setting the length and content of a {@link StringBuilder}.</li>
 *   <li>Transforming a string to Title Case.</li>
 *   <li>Reversing part of a StringBuilder's content.</li>
 *   <li>Generating {@link NumberFormatException} with custom messages.</li>
 * </ul>
 * <p>
 * Note: This class is not meant to be instantiated and therefore has a private constructor.
 */
public final class StringUtils {

    // Suppresses default constructor, ensuring non-instantiability.
    private StringUtils() {
    }

    private static final String VALUE_FIELD_NAME = "value";
    private static final String COUNT_FIELD_NAME = "count";
    private static final String CODER_FIELD_NAME = "coder";
    private static final byte LATIN1_CODER = 0; // java.lang.String.LATIN1
    private static final byte UTF16_CODER = 1; // java.lang.String.UTF16

    @Nullable
    private static final Field S_VALUE;
    @Nullable
    private static final Field SB_VALUE;
    @Nullable
    private static final Field SB_COUNT;
    @Nullable
    private static final Field S_CODER;
    @Nullable
    private static final Field SB_CODER;
    private static final boolean HAS_ONE_BYTE_PER_CHAR;
    private static final long S_VALUE_OFFSET;
    private static final long SB_VALUE_OFFSET;
    private static final long SB_COUNT_OFFSET;
    private static final long SB_CODER_OFFSET;
    private static final long S_COUNT_OFFSET;
    private static final long MAX_VALUE_DIVIDE_10 = Long.MAX_VALUE / 10;

    static {
        Field sValue = null;
        Field sCoder = null;
        boolean hasOneBytePerChar = false;
        long sValueOffset = -1L;
        try {
            Field declaredValue = String.class.getDeclaredField(VALUE_FIELD_NAME);
            ClassUtil.setAccessible(declaredValue);
            sValueOffset = tryFieldOffset(declaredValue);
            if (Bootstrap.isJava9Plus() && Jvm.maxDirectMemory() > 0) {
                Object a = declaredValue.get("A");
                sValue = declaredValue;
                hasOneBytePerChar = Array.getLength(a) == 1;
                sCoder = probeAccessibleByteField(
                        ClassUtil.getField0(String.class, CODER_FIELD_NAME, true, true), "");
            } else {
                sValue = probeAccessibleObjectField(declaredValue, "A");
            }
        } catch (IllegalAccessException ignored) {
            // Reflection into java.lang.String unavailable (e.g. no --add-opens): fall back to pure Java paths.
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        S_VALUE = sValue;
        S_CODER = sCoder;
        HAS_ONE_BYTE_PER_CHAR = hasOneBytePerChar;
        S_VALUE_OFFSET = sValueOffset;

        long sCountOffset = -1L;
        try {
            Field sCount = String.class.getDeclaredField(COUNT_FIELD_NAME);
            ClassUtil.setAccessible(sCount);
            sCountOffset = tryFieldOffset(sCount);
        } catch (Exception ignored) {
            // Do nothing
        }
        S_COUNT_OFFSET = sCountOffset;

        try {
            final SbFields sbFields = new SbFields();
            SB_VALUE = sbFields.sbValue;
            SB_COUNT = sbFields.sbCount;
            SB_VALUE_OFFSET = sbFields.sbValOffset;
            SB_COUNT_OFFSET = sbFields.sbCountOffset;
            // Read in the same way as the array, so that getStringCoder describes the array from extractBytes.
            Field sbCoder = Bootstrap.isJava9Plus()
                    ? ClassUtil.getField0(StringBuilder.class.getSuperclass(), CODER_FIELD_NAME, true, true)
                    : null;
            SB_CODER = probeAccessibleByteField(sbCoder, new StringBuilder());
            SB_CODER_OFFSET = tryFieldOffset(sbCoder);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static long tryFieldOffset(@Nullable Field field) {
        if (field == null)
            return -1L;
        try {
            return getMemory().getFieldOffset(field);
        } catch (UnsupportedOperationException e) {
            return -1L;
        }
    }

    @Nullable
    private static Field probeAccessibleObjectField(@Nullable Field field, @NotNull Object target) {
        if (field == null)
            return null;
        try {
            field.get(target);
            return field;
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static Field probeAccessibleIntField(@Nullable Field field, @NotNull Object target) {
        if (field == null)
            return null;
        try {
            field.getInt(target);
            return field;
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static Field probeAccessibleByteField(@Nullable Field field, @NotNull Object target) {
        if (field == null)
            return null;
        try {
            field.getByte(target);
            return field;
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    @NotNull
    private static UnsafeMemory getMemory() {
        return UnsafeMemory.INSTANCE;
    }

    /**
     * Compares a {@link StringBuilder} and a {@link CharSequence} for content equality.
     *
     * @param s  the {@link StringBuilder} to be compared.
     * @param cs the {@link CharSequence} to be compared.
     * @return {@code true} if both character sequences are equal, {@code false} otherwise.
     */
    public static boolean isEqual(@Nullable StringBuilder s, @Nullable CharSequence cs) {
        if (s == cs)
            return true;
        if (s == null) return false;
        if (cs == null) return false;
        int length = cs.length();
        if (s.length() != length) return false;

        return Bootstrap.isJava9Plus()
                ? isEqualJava9(s, cs, length)
                : isEqualJava8(s, cs, length);
    }

    /**
     * Sets the length of a {@link StringBuilder} without altering its content.
     * This operation has performance benefits compared to {@link StringBuilder#setLength(int)}.
     *
     * @param sb     the {@link StringBuilder} whose length needs to be set.
     * @param length the new length.
     * @throws AssertionError if there is an IllegalAccessException or IllegalArgumentException.
     */
    public static void setLength(@NotNull StringBuilder sb, int length) {
        if (SB_CODER == null || SB_COUNT == null || Jvm.maxDirectMemory() == 0) {
            sb.setLength(length);
            return;
        }
        // A StringBuilder reused after holding a non-latin1 char keeps UTF-16 storage (2 bytes/char)
        // filling that as 8-bit would otherwise corrupt the result (see StringUtilsTest).
        forceLatin1Coder(sb);
        sb.ensureCapacity(length);
        try {
            SB_COUNT.setInt(sb, length);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new AssertionError(e);
        }
    }

    private static void forceLatin1Coder(@NotNull StringBuilder sb) {
        if (SB_CODER == null)
            return; // pre-Java 9: no compact-string coder
        try {
            if (SB_CODER.getByte(sb) != LATIN1_CODER)
                SB_CODER.setByte(sb, LATIN1_CODER);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * Sets the content of a {@link StringBuilder} to the content of the given {@link CharSequence}.
     *
     * @param sb the {@link StringBuilder} to be modified.
     * @param cs the {@link CharSequence} whose content will be set in the {@link StringBuilder}.
     */
    public static void set(@NotNull StringBuilder sb, CharSequence cs) {
        sb.setLength(0);
        sb.append(cs);
    }

    /**
     * Checks if the given {@link CharSequence} ends with the specified string, in a case-insensitive way.
     *
     * @param source   the {@link CharSequence} to be checked.
     * @param endsWith the string to check if the {@link CharSequence} ends with.
     * @return {@code true} if the {@link CharSequence} ends with the specified string, {@code false} otherwise.
     */
    public static boolean endsWith(@NotNull final CharSequence source,
                                   @NotNull final String endsWith) {
        if (endsWith.length() > source.length()) return false;
        for (int i = 1; i <= endsWith.length(); i++) {
            if (toLowerCase(charAt(source, source.length() - i)) !=
                    toLowerCase(endsWith.charAt(endsWith.length() - i))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Checks if the given {@link CharSequence} starts with the specified string, in a case-insensitive way.
     *
     * @param source     the {@link CharSequence} to be checked.
     * @param startsWith the string to check if the {@link CharSequence} starts with.
     * @return {@code true} if the {@link CharSequence} starts with the specified string, {@code false} otherwise.
     */
    public static boolean startsWith(@NotNull final CharSequence source,
                                     @NotNull final String startsWith) {
        if (startsWith.length() > source.length()) return false;
        for (int i = 0; i < startsWith.length(); i++) {
            if (toLowerCase(charAt(source, i)) != toLowerCase(startsWith.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Compares two {@link CharSequence}s for content equality.
     *
     * @param s  the first {@link CharSequence} to be compared.
     * @param cs the second {@link CharSequence} to be compared.
     * @return {@code true} if both character sequences are equal, {@code false} otherwise.
     */
    public static boolean isEqual(@Nullable CharSequence s, @Nullable CharSequence cs) {
        if (s instanceof StringBuilder) {
            return isEqual((StringBuilder) s, cs);
        }
        if (s == cs)
            return true;
        if (s == null) return false;
        if (cs == null) return false;
        int sLength = s.length();
        int csLength = cs.length();
        if (sLength != csLength) return false;
        for (int i = 0; i < csLength; i++)
            if (charAt(s, i) != charAt(cs, i))
                return false;
        return true;
    }

    private static char charAt(@NotNull CharSequence s, int i) {
        return s.charAt(i);
    }

    public static char[] extractChars(StringBuilder sb) {
        if (Bootstrap.isJava9Plus() || SB_VALUE_OFFSET < 0) {
            final char[] data = new char[sb.length()];
            sb.getChars(0, sb.length(), data, 0);
            return data;
        }

        return getMemory().getObject(sb, SB_VALUE_OFFSET);
    }

    private static boolean isEqualJava8(@NotNull StringBuilder s, @NotNull CharSequence cs, int length) {
        char[] chars = StringUtils.extractChars(s);
        for (int i = 0; i < length; i++)
            if (chars[i] != charAt(cs, i))
                return false;
        return true;
    }

    private static boolean isEqualJava9(@NotNull StringBuilder s, @NotNull CharSequence cs, int length) {
        for (int i = 0; i < length; i++)
            // This is not as fast as it could be.
            if (s.charAt(i) != charAt(cs, i))
                return false;
        return true;
    }

    /**
     * Compares two {@link CharSequence}s1 for equality ignoring case considerations.
     *
     * @param s1  the first {@link CharSequence} to be compared.
     * @param s2 the second {@link CharSequence} to be compared.
     * @return {@code true} if the {@link CharSequence}s1 are equal irrespective of case, {@code false} otherwise.
     */
    public static boolean equalsCaseIgnore(@Nullable CharSequence s1, @NotNull CharSequence s2) {
        if (s1 == null) return false;
        if (s1.length() != s2.length()) return false;
        for (int i = 0; i < s2.length(); i++) {
            char c1 = charAt(s1, i);
            char c2 = charAt(s2, i);
            if (c1 == c2)
                continue;
            if (Character.toLowerCase(c1) != Character.toLowerCase(c2))
                return false;
        }
        return true;
    }

    /**
     * Returns the string representation of the specified object.
     *
     * @param o the object whose string representation is to be returned.
     * @return the string representation of the specified object or null if the object is null.
     */
    @Nullable
    public static String toString(@Nullable Object o) {
        return o == null ? null : o.toString();
    }

    @Java9
    private static byte getStringCoderForStringOrStringBuilder(@NotNull CharSequence charSequence) {
        try {
            Field coder;
            if (charSequence instanceof StringBuilder && SB_CODER == null)
                return stringBuilderCoderWithoutReflection((StringBuilder) charSequence);
            if (charSequence instanceof String)
                coder = S_CODER;
            else if (charSequence instanceof StringBuilder)
                coder = SB_CODER;
            else
                coder = ClassUtil.getField0(charSequence.getClass(), CODER_FIELD_NAME, true, true);
            if (coder == null)
                return isLatin1(charSequence) ? LATIN1_CODER : UTF16_CODER;
            return coder.getByte(charSequence);
        } catch (IllegalAccessException e) {
            return isLatin1(charSequence) ? LATIN1_CODER : UTF16_CODER;
        } catch (IllegalArgumentException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * The coder must describe the array {@link #extractBytes(StringBuilder)} returns. It cannot be derived from the
     * text, as a builder that once held a non-Latin-1 character keeps its UTF-16 array. When that array cannot be
     * read either, UTF-16 is reported so that callers use the methods of the builder.
     */
    private static byte stringBuilderCoderWithoutReflection(@NotNull StringBuilder sb) {
        return SB_CODER_OFFSET >= 0 ? getMemory().readByte(sb, SB_CODER_OFFSET) : UTF16_CODER;
    }

    private static boolean isLatin1(@NotNull CharSequence cs) {
        for (int i = 0, len = cs.length(); i < len; i++) {
            if (cs.charAt(i) > 0xFF)
                return false;
        }
        return true;
    }

    private static byte[] encodeNativeUtf16(@NotNull CharSequence cs) {
        int len = cs.length();
        byte[] out = new byte[len << 1];
        if (UnsafeMemory.IS_LITTLE_ENDIAN) {
            for (int i = 0; i < len; i++) {
                char c = cs.charAt(i);
                out[i << 1] = (byte) c;
                out[(i << 1) + 1] = (byte) (c >>> 8);
            }
        } else {
            for (int i = 0; i < len; i++) {
                char c = cs.charAt(i);
                out[i << 1] = (byte) (c >>> 8);
                out[(i << 1) + 1] = (byte) c;
            }
        }
        return out;
    }

    @Java9
    public static byte getStringCoder(@NotNull String str) {
        return getStringCoderForStringOrStringBuilder(str);
    }

    @Java9
    public static byte getStringCoder(@NotNull StringBuilder str) {
        return getStringCoderForStringOrStringBuilder(str);
    }

    @Java9
    public static byte[] extractBytes(@NotNull StringBuilder sb) {
        ensureJava9Plus();
        if (SB_VALUE_OFFSET >= 0)
            return getMemory().getObject(sb, SB_VALUE_OFFSET);
        if (SB_VALUE != null) {
            try {
                return (byte[]) SB_VALUE.get(sb);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        throw new UnsupportedOperationException(
                "Direct StringBuilder buffer access requires --add-opens=java.base/java.lang=ALL-UNNAMED");
    }

    public static char[] extractChars(@NotNull String s) {
        if (Bootstrap.isJava9Plus() || S_VALUE_OFFSET < 0) {
            return s.toCharArray();
        }
        return getMemory().getObject(s, S_VALUE_OFFSET);
    }

    @Java9
    public static byte[] extractBytes(@NotNull String s) {
        if (HAS_ONE_BYTE_PER_CHAR) {
            ensureJava9Plus();
            if (S_VALUE_OFFSET >= 0)
                return getMemory().getObject(s, S_VALUE_OFFSET);
            if (S_VALUE != null) {
                try {
                    return (byte[]) S_VALUE.get(s);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        return isLatin1(s) ? s.getBytes(StandardCharsets.ISO_8859_1) : encodeNativeUtf16(s);
    }

    public static void setCount(@NotNull StringBuilder sb, int count) {
        if (SB_COUNT_OFFSET >= 0) {
            getMemory().writeInt(sb, SB_COUNT_OFFSET, count);
            return;
        }
        if (SB_COUNT != null) {
            try {
                SB_COUNT.setInt(sb, count);
                return;
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        sb.setLength(count);
    }

    @NotNull
    @SuppressWarnings("java:S3011") // Justification: On legacy JDKs, reflection avoids extra copy; guarded by property.
    public static String newString(char @NotNull [] chars) {
        if (Bootstrap.isJava9Plus() || S_VALUE == null) {
            return new String(chars);
        }
        //noinspection RedundantStringConstructorCall
        @NotNull String str = new String();
        try {
            S_VALUE.set(str, chars);
            if (S_COUNT_OFFSET > -1)
                getMemory().writeInt(str, S_COUNT_OFFSET, chars.length);
            return str;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static void ensureJava9Plus() {
        if (!Bootstrap.isJava9Plus()) {
            throw new UnsupportedOperationException("This method is only supported on Java9+ runtimes");
        }
    }

    @Java9
    @NotNull
    public static String newStringFromBytes(byte @NotNull [] bytes) {
        if (!HAS_ONE_BYTE_PER_CHAR || S_VALUE == null)
            return new String(bytes, StandardCharsets.ISO_8859_1);
        ensureJava9Plus();
        //noinspection RedundantStringConstructorCall
        @NotNull String str = new String();
        try {
            S_VALUE.set(str, bytes);
            return str;
        } catch (Exception e) {
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }

    @Nullable
    public static String firstLowerCase(@Nullable String str) {
        if (str == null || str.isEmpty())
            return str;
        final char ch = str.charAt(0);
        final char c2 = Character.toLowerCase(ch);
        return ch == c2 ? str : c2 + str.substring(1);
    }

    /**
     * Parses a decimal number from a character sequence.
     *
     * <p>This parser is intentionally lenient for empty input and returns
     * {@code 0}. Downstream callers in Chronicle-Bytes rely on that behaviour
     * when handling optional or empty numeric scalars in YAML and JSON
     * materialisation paths.</p>
     *
     * @param in the characters to parse
     * @return the parsed value, or {@code 0} for an empty input
     */
    public static double parseDouble(@NotNull CharSequence in) {
        long value = 0;
        int exp = 0;
        boolean negative = false;
        int decimalPlaces = Integer.MIN_VALUE;

        if (in.length() == 0)
            return 0;
        int ch = charAt(in, 0);
        int pos = 1;
        switch (ch) {
            case 'N':
                if (compareRest(in, 1, "aN"))
                    return Double.NaN;
                return Double.NaN;
            case 'I':
                //noinspection SpellCheckingInspection
                if (compareRest(in, 1, "nfinity"))
                    return Double.POSITIVE_INFINITY;

                return Double.NaN;
            case '-':
                if (compareRest(in, 1, "Infinity"))
                    return Double.NEGATIVE_INFINITY;
                negative = true;
                ch = charAt(in, pos++);
                break;
            default:
                // Continue below
        }
        while (true) {
            if (ch >= '0' && ch <= '9') {
                while (value >= MAX_VALUE_DIVIDE_10) {
                    value >>>= 1;
                    exp++;
                }
                value = value * 10 + (ch - '0');
                decimalPlaces++;

            } else if (ch == '.') {
                decimalPlaces = 0;

            } else {
                break;
            }
            if (pos == in.length())
                break;
            ch = charAt(in, pos++);
        }

        if (decimalPlaces < 0)
            decimalPlaces = 0;

        return Maths.asDouble(value, exp, negative, decimalPlaces);
    }

    private static final class SbFields {

        @Nullable
        private final Field sbValue;
        private final long sbValOffset;
        @Nullable
        private final Field sbCount;
        private final long sbCountOffset;

        public SbFields() throws ClassNotFoundException, NoSuchFieldException {
            Field rawValue;
            Field rawCount;
            try {
                rawValue = Class.forName("java.lang.AbstractStringBuilder").getDeclaredField(VALUE_FIELD_NAME);
                ClassUtil.setAccessible(rawValue);
                rawCount = Class.forName("java.lang.AbstractStringBuilder").getDeclaredField(COUNT_FIELD_NAME);
                ClassUtil.setAccessible(rawCount);
            } catch (NoSuchFieldException e) {
                rawValue = Class.forName("java.lang.StringBuilder").getDeclaredField(VALUE_FIELD_NAME);
                ClassUtil.setAccessible(rawValue);
                rawCount = Class.forName("java.lang.StringBuilder").getDeclaredField(COUNT_FIELD_NAME);
                ClassUtil.setAccessible(rawCount);
            }
            StringBuilder probe = new StringBuilder();
            this.sbValOffset = tryFieldOffset(rawValue);
            this.sbCountOffset = tryFieldOffset(rawCount);
            this.sbValue = probeAccessibleObjectField(rawValue, probe);
            this.sbCount = probeAccessibleIntField(rawCount, probe);
        }
    }

    private static boolean compareRest(@NotNull CharSequence in,
                                       final int pos,
                                       @NotNull String s) {

        if (s.length() > in.length() - pos)
            return false;

        for (int i = 0; i < s.length(); i++) {
            if (charAt(in, i + pos) != s.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Converts the given string to title case. It will capitalise the first
     * letter of the string and then replace spaces with underscores and adjust
     * casing for subsequent characters.
     *
     * <p>Case-stable letters are treated as neutral boundary followers. Some
     * Unicode letters, such as U+02C1, are lower-case according to
     * {@link Character#isLowerCase(char)} but have no distinct simple
     * upper-case, lower-case, or title-case mapping. Treating those letters as
     * neutral avoids inserting extra underscores on a second title-case pass.</p>
     *
     * @param name the input string to be converted.
     * @return the converted string in title case with underscores, or null if the input is null.
     */
    @Nullable
    public static String toTitleCase(@Nullable String name) {
        if (name == null || name.isEmpty())
            return name;
        @NotNull StringBuilder sb = new StringBuilder();
        sb.append(Character.toUpperCase(name.charAt(0)));
        boolean wasUnder = false;
        for (int i = 1; i < name.length(); i++) {
            char ch0 = name.charAt(i);
            char ch1 = i + 1 < name.length() ? name.charAt(i + 1) : ' ';
            char uch0 = Character.toUpperCase(ch0);
            if (ch0 != uch0) {
                sb.append(uch0);
                char lch1 = Character.toLowerCase(ch1);
                if (lch1 != ch1) {
                    sb.append('_');
                    wasUnder = true;
                } else {
                    wasUnder = false;
                }
            } else if (Character.toLowerCase(ch0) != ch0) {
                if (!wasUnder && Character.toUpperCase(ch1) != ch1) {
                    sb.append('_');
                }
                sb.append(ch0);
                wasUnder = false;
            } else {
                sb.append(ch0);
                wasUnder = ch0 == '_';
            }
        }
        return sb.toString();
    }

    /**
     * Reverses a portion of the content of a {@link StringBuilder} in place, from the given start index to the end.
     *
     * @param text  the {@link StringBuilder} whose content needs to be partially reversed.
     * @param start the index from which to start the reverse operation.
     */
    public static void reverse(StringBuilder text, int start) {
        int end = text.length() - 1;
        int mid = (start + end + 1) / 2;
        for (int i = 0; i < mid - start; i++) {
            char ch = text.charAt(start + i);
            text.setCharAt(start + i, text.charAt(end - i));
            text.setCharAt(end - i, ch);
        }
    }

    public static int parseInt(CharSequence s, int radix)
            throws NumberFormatException {
        /*
         * WARNING: This method may be invoked early during VM initialization
         * before IntegerCache is initialized. Care must be taken to not use
         * the valueOf method.
         */

        if (s == null) {
            throw new NumberFormatException("null");
        }

        if (radix < Character.MIN_RADIX) {
            throw forRadix(radix, true);
        }

        if (radix > Character.MAX_RADIX) {
            throw forRadix(radix, false);
        }

        int result = 0;
        boolean negative = false;
        int i = 0, len = s.length();
        int limit = -Integer.MAX_VALUE;
        int multmin;
        int digit;

        if (len > 0) {
            char firstChar = charAt(s, 0);
            if (firstChar < '0') { // Possible leading "+" or "-"
                if (firstChar == '-') {
                    negative = true;
                    limit = Integer.MIN_VALUE;
                } else if (firstChar != '+')
                    throw forInputString(s);

                if (len == 1) // Cannot have lone "+" or "-"
                    throw forInputString(s);
                i++;
            }
            multmin = limit / radix;
            while (i < len) {
                // Accumulating negatively avoids surprises near MAX_VALUE
                digit = Character.digit(charAt(s, i++), radix);
                if (digit < 0) {
                    throw forInputString(s);
                }
                if (result < multmin) {
                    throw forInputString(s);
                }
                result *= radix;
                if (result < limit + digit) {
                    throw forInputString(s);
                }
                result -= digit;
            }
        } else {
            throw forInputString(s);
        }
        return negative ? result : -result;
    }

    /**
     * Constructs a {@link NumberFormatException} with the message "For input string: '[input]'"
     * where [input] is the content of the input CharSequence.
     *
     * @param s the input CharSequence that was attempted to be parsed.
     * @return a {@link NumberFormatException} with a detail message.
     */
    static NumberFormatException forInputString(CharSequence s) {
        return new NumberFormatException("For input string: \"" + s + "\"");
    }

    /**
     * Constructs a {@link NumberFormatException} with a message indicating that the given
     * radix is either less than {@link Character#MIN_RADIX} or greater than {@link Character#MAX_RADIX}.
     *
     * @param radix the radix value.
     * @param less  if true, indicates that the radix is less than {@link Character#MIN_RADIX},
     *              otherwise it indicates that the radix is greater than {@link Character#MAX_RADIX}.
     * @return a {@link NumberFormatException} with a detail message.
     */
    static NumberFormatException forRadix(int radix, boolean less) {
        if (less)
            return new NumberFormatException("radix " + radix +
                    " less than Character.MIN_RADIX");
        else
            return new NumberFormatException("radix " + radix +
                    " greater than Character.MAX_RADIX");
    }

    public static long parseLong(CharSequence s, int radix)
            throws NumberFormatException {
        if (s == null) {
            throw new NumberFormatException("null");
        }

        if (radix < Character.MIN_RADIX) {
            throw forRadix(radix, true);
        }
        if (radix > Character.MAX_RADIX) {
            throw forRadix(radix, false);
        }

        long result = 0;
        boolean negative = false;
        int i = 0, len = s.length();
        long limit = -Long.MAX_VALUE;
        long multmin;
        int digit;

        if (len > 0) {
            char firstChar = charAt(s, 0);
            if (firstChar < '0') { // Possible leading "+" or "-"
                if (firstChar == '-') {
                    negative = true;
                    limit = Long.MIN_VALUE;
                } else if (firstChar != '+')
                    throw forInputString(s);

                if (len == 1) // Cannot have lone "+" or "-"
                    throw forInputString(s);
                i++;
            }
            multmin = limit / radix;
            while (i < len) {
                // Accumulating negatively avoids surprises near MAX_VALUE
                digit = Character.digit(charAt(s, i++), radix);
                if (digit < 0) {
                    throw forInputString(s);
                }
                if (result < multmin) {
                    throw forInputString(s);
                }
                result *= radix;
                if (result < limit + digit) {
                    throw forInputString(s);
                }
                result -= digit;
            }
        } else {
            throw forInputString(s);
        }
        return negative ? result : -result;
    }
}
