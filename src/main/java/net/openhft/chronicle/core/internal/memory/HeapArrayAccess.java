/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.UnsafeMemory;
import sun.misc.Unsafe; // NOSONAR

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;

/**
 * Pure-Java on-heap primitive-array and {@code byte[]} memory access helpers used when
 * {@code sun.misc.Unsafe} memory access is denied on Java 25+.
 * <p>
 * Compiled strictly to Java 8 bytecode with zero Foreign Function &amp; Memory API references.
 */
public final class HeapArrayAccess {

    private static final long BYTE_BASE = Unsafe.ARRAY_BYTE_BASE_OFFSET;
    private static final long BOOLEAN_BASE = Unsafe.ARRAY_BOOLEAN_BASE_OFFSET;
    private static final long SHORT_BASE = Unsafe.ARRAY_SHORT_BASE_OFFSET;
    private static final long CHAR_BASE = Unsafe.ARRAY_CHAR_BASE_OFFSET;
    private static final long INT_BASE = Unsafe.ARRAY_INT_BASE_OFFSET;
    private static final long LONG_BASE = Unsafe.ARRAY_LONG_BASE_OFFSET;
    private static final long FLOAT_BASE = Unsafe.ARRAY_FLOAT_BASE_OFFSET;
    private static final long DOUBLE_BASE = Unsafe.ARRAY_DOUBLE_BASE_OFFSET;
    private static final boolean LE = UnsafeMemory.IS_LITTLE_ENDIAN;

    private static final int LOCK_MASK = 255;
    private static final Object[] BYTE_ARRAY_LOCKS = createLocks();
    private static final MethodHandle BYTE_ARRAY_GET_VOLATILE = bindByteArrayVarHandle("GET_VOLATILE");
    private static final MethodHandle BYTE_ARRAY_SET_VOLATILE = bindByteArrayVarHandle("SET_VOLATILE");

    private HeapArrayAccess() {
    }

    private static Object[] createLocks() {
        Object[] locks = new Object[LOCK_MASK + 1];
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new Object();
        }
        return locks;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static MethodHandle bindByteArrayVarHandle(String modeName) {
        try {
            Class<?> vhCls = Class.forName("java.lang.invoke.VarHandle");
            Class<?> modeCls = Class.forName("java.lang.invoke.VarHandle$AccessMode");
            Object vh = MethodHandles.class.getMethod("arrayElementVarHandle", Class.class)
                    .invoke(null, byte[].class);
            Object mode = Enum.valueOf((Class) modeCls, modeName);
            return (MethodHandle) vhCls.getMethod("toMethodHandle", modeCls).invoke(vh, mode);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object lockFor(byte[] arr) {
        return BYTE_ARRAY_LOCKS[System.identityHashCode(arr) & LOCK_MASK];
    }

    public static boolean isSupportedPrimitiveArray(Object obj) {
        if (obj == null) {
            return false;
        }
        Class<?> c = obj.getClass();
        return c == byte[].class || c == char[].class || c == short[].class
                || c == int[].class || c == long[].class || c == float[].class
                || c == double[].class || c == boolean[].class;
    }

    public static int arrayBaseOffset(Class<?> type) {
        if (type == byte[].class)
            return Unsafe.ARRAY_BYTE_BASE_OFFSET;
        if (type == boolean[].class)
            return Unsafe.ARRAY_BOOLEAN_BASE_OFFSET;
        if (type == short[].class)
            return Unsafe.ARRAY_SHORT_BASE_OFFSET;
        if (type == char[].class)
            return Unsafe.ARRAY_CHAR_BASE_OFFSET;
        if (type == int[].class)
            return Unsafe.ARRAY_INT_BASE_OFFSET;
        if (type == long[].class)
            return Unsafe.ARRAY_LONG_BASE_OFFSET;
        if (type == float[].class)
            return Unsafe.ARRAY_FLOAT_BASE_OFFSET;
        if (type == double[].class)
            return Unsafe.ARRAY_DOUBLE_BASE_OFFSET;
        if (type != null && type.isArray())
            return Unsafe.ARRAY_OBJECT_BASE_OFFSET;
        throw new IllegalArgumentException("Not an array type: " + type);
    }

    public static byte readByte(Object array, long offset) {
        if (array instanceof byte[]) {
            return ((byte[]) array)[(int) (offset - BYTE_BASE)];
        }
        return readPrimitiveArrayByte(array, offset);
    }

    public static void writeByte(Object array, long offset, byte value) {
        if (array instanceof byte[]) {
            ((byte[]) array)[(int) (offset - BYTE_BASE)] = value;
            return;
        }
        writePrimitiveArrayByte(array, offset, value);
    }

    public static short readShort(Object array, long offset) {
        if (array instanceof byte[]) {
            return readShortFromBytes((byte[]) array, (int) (offset - BYTE_BASE));
        }
        int b0 = readPrimitiveArrayByte(array, offset) & 0xFF;
        int b1 = readPrimitiveArrayByte(array, offset + 1) & 0xFF;
        return LE ? (short) (b0 | (b1 << 8)) : (short) ((b0 << 8) | b1);
    }

    public static void writeShort(Object array, long offset, short value) {
        if (array instanceof byte[]) {
            writeShortToBytes((byte[]) array, (int) (offset - BYTE_BASE), value);
            return;
        }
        if (LE) {
            writePrimitiveArrayByte(array, offset, (byte) value);
            writePrimitiveArrayByte(array, offset + 1, (byte) (value >>> 8));
        } else {
            writePrimitiveArrayByte(array, offset, (byte) (value >>> 8));
            writePrimitiveArrayByte(array, offset + 1, (byte) value);
        }
    }

    public static int readInt(Object array, long offset) {
        if (array instanceof byte[]) {
            return readIntFromBytes((byte[]) array, (int) (offset - BYTE_BASE));
        }
        int b0 = readPrimitiveArrayByte(array, offset) & 0xFF;
        int b1 = readPrimitiveArrayByte(array, offset + 1) & 0xFF;
        int b2 = readPrimitiveArrayByte(array, offset + 2) & 0xFF;
        int b3 = readPrimitiveArrayByte(array, offset + 3) & 0xFF;
        return LE ? (b0 | (b1 << 8) | (b2 << 16) | (b3 << 24))
                : ((b0 << 24) | (b1 << 16) | (b2 << 8) | b3);
    }

    public static void writeInt(Object array, long offset, int value) {
        if (array instanceof byte[]) {
            writeIntToBytes((byte[]) array, (int) (offset - BYTE_BASE), value);
            return;
        }
        if (LE) {
            writePrimitiveArrayByte(array, offset, (byte) value);
            writePrimitiveArrayByte(array, offset + 1, (byte) (value >>> 8));
            writePrimitiveArrayByte(array, offset + 2, (byte) (value >>> 16));
            writePrimitiveArrayByte(array, offset + 3, (byte) (value >>> 24));
        } else {
            writePrimitiveArrayByte(array, offset, (byte) (value >>> 24));
            writePrimitiveArrayByte(array, offset + 1, (byte) (value >>> 16));
            writePrimitiveArrayByte(array, offset + 2, (byte) (value >>> 8));
            writePrimitiveArrayByte(array, offset + 3, (byte) value);
        }
    }

    public static long readLong(Object array, long offset) {
        if (array instanceof byte[]) {
            return readLongFromBytes((byte[]) array, (int) (offset - BYTE_BASE));
        }
        long lo = readInt(array, offset) & 0xFFFFFFFFL;
        long hi = readInt(array, offset + 4) & 0xFFFFFFFFL;
        return LE ? (lo | (hi << 32)) : ((lo << 32) | hi);
    }

    public static void writeLong(Object array, long offset, long value) {
        if (array instanceof byte[]) {
            writeLongToBytes((byte[]) array, (int) (offset - BYTE_BASE), value);
            return;
        }
        if (LE) {
            writeInt(array, offset, (int) value);
            writeInt(array, offset + 4, (int) (value >>> 32));
        } else {
            writeInt(array, offset, (int) (value >>> 32));
            writeInt(array, offset + 4, (int) value);
        }
    }

    public static float readFloat(Object array, long offset) {
        return Float.intBitsToFloat(readInt(array, offset));
    }

    public static void writeFloat(Object array, long offset, float value) {
        writeInt(array, offset, Float.floatToRawIntBits(value));
    }

    public static double readDouble(Object array, long offset) {
        return Double.longBitsToDouble(readLong(array, offset));
    }

    public static void writeDouble(Object array, long offset, double value) {
        writeLong(array, offset, Double.doubleToRawLongBits(value));
    }

    public static byte readVolatileByte(byte[] arr, long offset) {
        int idx = (int) (offset - BYTE_BASE);
        if (BYTE_ARRAY_GET_VOLATILE != null) {
            try {
                return (byte) BYTE_ARRAY_GET_VOLATILE.invokeExact(arr, idx);
            } catch (Throwable t) {
                throw Jvm.rethrow(t);
            }
        }
        synchronized (lockFor(arr)) {
            return arr[idx];
        }
    }

    public static void writeVolatileByte(byte[] arr, long offset, byte value) {
        int idx = (int) (offset - BYTE_BASE);
        if (BYTE_ARRAY_SET_VOLATILE != null) {
            try {
                BYTE_ARRAY_SET_VOLATILE.invokeExact(arr, idx, value);
                return;
            } catch (Throwable t) {
                throw Jvm.rethrow(t);
            }
        }
        synchronized (lockFor(arr)) {
            arr[idx] = value;
        }
    }

    public static short readVolatileShort(byte[] arr, long offset) {
        synchronized (lockFor(arr)) {
            return readShortFromBytes(arr, (int) (offset - BYTE_BASE));
        }
    }

    public static void writeVolatileShort(byte[] arr, long offset, short value) {
        synchronized (lockFor(arr)) {
            writeShortToBytes(arr, (int) (offset - BYTE_BASE), value);
        }
    }

    public static int readVolatileInt(byte[] arr, long offset) {
        synchronized (lockFor(arr)) {
            return readIntFromBytes(arr, (int) (offset - BYTE_BASE));
        }
    }

    public static void writeVolatileInt(byte[] arr, long offset, int value) {
        synchronized (lockFor(arr)) {
            writeIntToBytes(arr, (int) (offset - BYTE_BASE), value);
        }
    }

    public static void writeOrderedInt(byte[] arr, long offset, int value) {
        synchronized (lockFor(arr)) {
            writeIntToBytes(arr, (int) (offset - BYTE_BASE), value);
        }
    }

    public static boolean compareAndSwapInt(byte[] arr, long offset, int expected, int value) {
        int idx = (int) (offset - BYTE_BASE);
        synchronized (lockFor(arr)) {
            if (readIntFromBytes(arr, idx) == expected) {
                writeIntToBytes(arr, idx, value);
                return true;
            }
            return false;
        }
    }

    public static int addInt(byte[] arr, long offset, int increment) {
        int idx = (int) (offset - BYTE_BASE);
        synchronized (lockFor(arr)) {
            int updated = readIntFromBytes(arr, idx) + increment;
            writeIntToBytes(arr, idx, updated);
            return updated;
        }
    }

    public static int getAndSetInt(byte[] arr, long offset, int value) {
        int idx = (int) (offset - BYTE_BASE);
        synchronized (lockFor(arr)) {
            int prev = readIntFromBytes(arr, idx);
            writeIntToBytes(arr, idx, value);
            return prev;
        }
    }

    public static long readVolatileLong(byte[] arr, long offset) {
        synchronized (lockFor(arr)) {
            return readLongFromBytes(arr, (int) (offset - BYTE_BASE));
        }
    }

    public static void writeVolatileLong(byte[] arr, long offset, long value) {
        synchronized (lockFor(arr)) {
            writeLongToBytes(arr, (int) (offset - BYTE_BASE), value);
        }
    }

    public static void writeOrderedLong(byte[] arr, long offset, long value) {
        synchronized (lockFor(arr)) {
            writeLongToBytes(arr, (int) (offset - BYTE_BASE), value);
        }
    }

    public static boolean compareAndSwapLong(byte[] arr, long offset, long expected, long value) {
        int idx = (int) (offset - BYTE_BASE);
        synchronized (lockFor(arr)) {
            if (readLongFromBytes(arr, idx) == expected) {
                writeLongToBytes(arr, idx, value);
                return true;
            }
            return false;
        }
    }

    public static long addLong(byte[] arr, long offset, long increment) {
        int idx = (int) (offset - BYTE_BASE);
        synchronized (lockFor(arr)) {
            long updated = readLongFromBytes(arr, idx) + increment;
            writeLongToBytes(arr, idx, updated);
            return updated;
        }
    }

    public static float readVolatileFloat(byte[] arr, long offset) {
        return Float.intBitsToFloat(readVolatileInt(arr, offset));
    }

    public static void writeVolatileFloat(byte[] arr, long offset, float value) {
        writeVolatileInt(arr, offset, Float.floatToRawIntBits(value));
    }

    public static double readVolatileDouble(byte[] arr, long offset) {
        return Double.longBitsToDouble(readVolatileLong(arr, offset));
    }

    public static void writeVolatileDouble(byte[] arr, long offset, double value) {
        writeVolatileLong(arr, offset, Double.doubleToRawLongBits(value));
    }

    public static void setMemory(Object array, long offset, long size, byte b) {
        if (array instanceof byte[]) {
            int idx = Math.toIntExact(offset - BYTE_BASE);
            Arrays.fill((byte[]) array, idx, idx + Math.toIntExact(size), b);
            return;
        }
        int len = Math.toIntExact(size);
        for (int i = 0; i < len; i++) {
            writePrimitiveArrayByte(array, offset + i, b);
        }
    }

    public static void copyMemory(Object src, long srcOffset, Object dest, long destOffset, int length) {
        if (length == 0) {
            return;
        }
        if (src instanceof byte[] && dest instanceof byte[]) {
            System.arraycopy(
                    (byte[]) src,
                    Math.toIntExact(srcOffset - BYTE_BASE),
                    (byte[]) dest,
                    Math.toIntExact(destOffset - BYTE_BASE),
                    length);
            return;
        }
        if (src == dest && srcOffset < destOffset) {
            for (int i = length - 1; i >= 0; i--) {
                writeByte(dest, destOffset + i, readByte(src, srcOffset + i));
            }
        } else {
            for (int i = 0; i < length; i++) {
                writeByte(dest, destOffset + i, readByte(src, srcOffset + i));
            }
        }
    }

    private static short readShortFromBytes(byte[] arr, int idx) {
        if (LE) {
            return (short) ((arr[idx] & 0xFF) | ((arr[idx + 1] & 0xFF) << 8));
        }
        return (short) (((arr[idx] & 0xFF) << 8) | (arr[idx + 1] & 0xFF));
    }

    private static void writeShortToBytes(byte[] arr, int idx, short value) {
        if (LE) {
            arr[idx] = (byte) value;
            arr[idx + 1] = (byte) (value >>> 8);
        } else {
            arr[idx] = (byte) (value >>> 8);
            arr[idx + 1] = (byte) value;
        }
    }

    private static int readIntFromBytes(byte[] arr, int idx) {
        if (LE) {
            return (arr[idx] & 0xFF)
                    | ((arr[idx + 1] & 0xFF) << 8)
                    | ((arr[idx + 2] & 0xFF) << 16)
                    | ((arr[idx + 3] & 0xFF) << 24);
        }
        return ((arr[idx] & 0xFF) << 24)
                | ((arr[idx + 1] & 0xFF) << 16)
                | ((arr[idx + 2] & 0xFF) << 8)
                | (arr[idx + 3] & 0xFF);
    }

    private static void writeIntToBytes(byte[] arr, int idx, int value) {
        if (LE) {
            arr[idx] = (byte) value;
            arr[idx + 1] = (byte) (value >>> 8);
            arr[idx + 2] = (byte) (value >>> 16);
            arr[idx + 3] = (byte) (value >>> 24);
        } else {
            arr[idx] = (byte) (value >>> 24);
            arr[idx + 1] = (byte) (value >>> 16);
            arr[idx + 2] = (byte) (value >>> 8);
            arr[idx + 3] = (byte) value;
        }
    }

    private static long readLongFromBytes(byte[] arr, int idx) {
        long lo = readIntFromBytes(arr, idx) & 0xFFFFFFFFL;
        long hi = readIntFromBytes(arr, idx + 4) & 0xFFFFFFFFL;
        return LE ? (lo | (hi << 32)) : ((lo << 32) | hi);
    }

    private static void writeLongToBytes(byte[] arr, int idx, long value) {
        if (LE) {
            writeIntToBytes(arr, idx, (int) value);
            writeIntToBytes(arr, idx + 4, (int) (value >>> 32));
        } else {
            writeIntToBytes(arr, idx, (int) (value >>> 32));
            writeIntToBytes(arr, idx + 4, (int) value);
        }
    }

    private static byte readPrimitiveArrayByte(Object array, long offset) {
        if (array instanceof char[]) {
            int rel = (int) (offset - CHAR_BASE);
            char c = ((char[]) array)[rel >>> 1];
            return (byte) (c >>> byteShift(rel & 1, 2));
        }
        if (array instanceof short[]) {
            int rel = (int) (offset - SHORT_BASE);
            short s = ((short[]) array)[rel >>> 1];
            return (byte) (s >>> byteShift(rel & 1, 2));
        }
        if (array instanceof int[]) {
            int rel = (int) (offset - INT_BASE);
            int v = ((int[]) array)[rel >>> 2];
            return (byte) (v >>> byteShift(rel & 3, 4));
        }
        if (array instanceof long[]) {
            int rel = (int) (offset - LONG_BASE);
            long v = ((long[]) array)[rel >>> 3];
            return (byte) (v >>> byteShift(rel & 7, 8));
        }
        if (array instanceof float[]) {
            int rel = (int) (offset - FLOAT_BASE);
            int v = Float.floatToRawIntBits(((float[]) array)[rel >>> 2]);
            return (byte) (v >>> byteShift(rel & 3, 4));
        }
        if (array instanceof double[]) {
            int rel = (int) (offset - DOUBLE_BASE);
            long v = Double.doubleToRawLongBits(((double[]) array)[rel >>> 3]);
            return (byte) (v >>> byteShift(rel & 7, 8));
        }
        if (array instanceof boolean[]) {
            int rel = (int) (offset - BOOLEAN_BASE);
            return ((boolean[]) array)[rel] ? (byte) 1 : (byte) 0;
        }
        throw new UnsupportedOperationException("Unsupported heap target under Unsafe-deny: "
                + (array == null ? "null" : array.getClass().getName()));
    }

    private static void writePrimitiveArrayByte(Object array, long offset, byte value) {
        if (array instanceof char[]) {
            int rel = (int) (offset - CHAR_BASE);
            int shift = byteShift(rel & 1, 2);
            char[] arr = (char[]) array;
            int idx = rel >>> 1;
            arr[idx] = (char) ((arr[idx] & ~(0xFF << shift)) | ((value & 0xFF) << shift));
            return;
        }
        if (array instanceof short[]) {
            int rel = (int) (offset - SHORT_BASE);
            int shift = byteShift(rel & 1, 2);
            short[] arr = (short[]) array;
            int idx = rel >>> 1;
            arr[idx] = (short) ((arr[idx] & ~(0xFF << shift)) | ((value & 0xFF) << shift));
            return;
        }
        if (array instanceof int[]) {
            int rel = (int) (offset - INT_BASE);
            int shift = byteShift(rel & 3, 4);
            int[] arr = (int[]) array;
            int idx = rel >>> 2;
            arr[idx] = (arr[idx] & ~(0xFF << shift)) | ((value & 0xFF) << shift);
            return;
        }
        if (array instanceof long[]) {
            int rel = (int) (offset - LONG_BASE);
            int shift = byteShift(rel & 7, 8);
            long[] arr = (long[]) array;
            int idx = rel >>> 3;
            arr[idx] = (arr[idx] & ~(0xFFL << shift)) | ((value & 0xFFL) << shift);
            return;
        }
        if (array instanceof float[]) {
            int rel = (int) (offset - FLOAT_BASE);
            int shift = byteShift(rel & 3, 4);
            float[] arr = (float[]) array;
            int idx = rel >>> 2;
            int bits = Float.floatToRawIntBits(arr[idx]);
            bits = (bits & ~(0xFF << shift)) | ((value & 0xFF) << shift);
            arr[idx] = Float.intBitsToFloat(bits);
            return;
        }
        if (array instanceof double[]) {
            int rel = (int) (offset - DOUBLE_BASE);
            int shift = byteShift(rel & 7, 8);
            double[] arr = (double[]) array;
            int idx = rel >>> 3;
            long bits = Double.doubleToRawLongBits(arr[idx]);
            bits = (bits & ~(0xFFL << shift)) | ((value & 0xFFL) << shift);
            arr[idx] = Double.longBitsToDouble(bits);
            return;
        }
        if (array instanceof boolean[]) {
            int rel = (int) (offset - BOOLEAN_BASE);
            ((boolean[]) array)[rel] = value != 0;
            return;
        }
        throw new UnsupportedOperationException("Unsupported heap target under Unsafe-deny: "
                + (array == null ? "null" : array.getClass().getName()));
    }

    private static int byteShift(int lane, int width) {
        return (LE ? lane : (width - 1 - lane)) << 3;
    }
}
