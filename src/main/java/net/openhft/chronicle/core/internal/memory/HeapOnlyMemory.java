/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.UnsafeMemory;
import net.openhft.chronicle.core.util.MisAlignedAssertionError;
import org.jetbrains.annotations.Nullable;
import sun.misc.Unsafe; // NOSONAR

import java.nio.ByteBuffer;

import static net.openhft.chronicle.assertions.AssertUtil.SKIP_ASSERTIONS;

/**
 * Package-private {@link net.openhft.chronicle.core.Memory} implementation selected at
 * {@code UnsafeMemory.<clinit>} when {@code sun.misc.Unsafe} memory access is denied and no
 * {@link net.openhft.chronicle.core.spi.OffHeapMemoryProvider} is installed.
 * <p>
 * On-heap array operations execute in pure Java via {@link HeapArrayAccess}; the first
 * off-heap or direct-buffer operation fails lazily with an actionable {@link IllegalStateException}.
 */
class HeapOnlyMemory extends UnsafeMemory {

    private static final long BYTE_BASE = Unsafe.ARRAY_BYTE_BASE_OFFSET;

    static IllegalStateException offHeapUnavailable() {
        return new IllegalStateException(
                "sun.misc.Unsafe memory access is denied and no OffHeapMemoryProvider is installed on the classpath");
    }

    private static byte[] requireByteArray(Object obj, String op) {
        if (obj instanceof byte[]) {
            return (byte[]) obj;
        }
        throw new UnsupportedOperationException(
                op + " on non-byte[] heap target is unavailable under Unsafe-deny: "
                        + (obj == null ? "null" : obj.getClass().getName()));
    }

    @Override
    public void setMemory(long address, long size, byte b) {
        throw offHeapUnavailable();
    }

    @Override
    public void setMemory(Object o, long offset, long size, byte b) {
        if (o == null) {
            setMemory(offset, size, b);
            return;
        }
        HeapArrayAccess.setMemory(o, offset, size, b);
    }

    @Override
    public void freeMemory(long address, long size) {
        throw offHeapUnavailable();
    }

    @Override
    public long allocate(long capacity) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeByte(long address, byte b) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeByte(Object object, long offset, byte b) {
        if (object == null) {
            writeByte(offset, b);
            return;
        }
        HeapArrayAccess.writeByte(object, offset, b);
    }

    @Override
    public byte readByte(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public byte readByte(Object object, long offset) {
        if (object == null) {
            return readByte(offset);
        }
        return HeapArrayAccess.readByte(object, offset);
    }

    @Override
    public void writeBytes(long address, byte[] b, int offset, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void readBytes(long address, byte[] b, long offset, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeShort(long address, short i16) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeShort(Object object, long offset, short i16) {
        if (object == null) {
            writeShort(offset, i16);
            return;
        }
        HeapArrayAccess.writeShort(object, offset, i16);
    }

    @Override
    public short readShort(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public short readShort(Object object, long offset) {
        if (object == null) {
            return readShort(offset);
        }
        return HeapArrayAccess.readShort(object, offset);
    }

    @Override
    public void writeInt(long address, int i32) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeInt(Object object, long offset, int i32) {
        if (object == null) {
            writeInt(offset, i32);
            return;
        }
        HeapArrayAccess.writeInt(object, offset, i32);
    }

    @Override
    public void writeOrderedInt(long address, int i32) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeOrderedInt(Object object, long offset, int i32) {
        if (object == null) {
            writeOrderedInt(offset, i32);
            return;
        }
        HeapArrayAccess.writeOrderedInt(requireByteArray(object, "writeOrderedInt"), offset, i32);
    }

    @Override
    public int readInt(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public int readInt(Object object, long offset) {
        if (object == null) {
            return readInt(offset);
        }
        return HeapArrayAccess.readInt(object, offset);
    }

    @Override
    public void writeLong(long address, long i64) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeLong(Object object, long offset, long i64) {
        if (object == null) {
            writeLong(offset, i64);
            return;
        }
        HeapArrayAccess.writeLong(object, offset, i64);
    }

    @Override
    public long readLong(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public long readLong(Object object, long offset) {
        if (object == null) {
            return readLong(offset);
        }
        return HeapArrayAccess.readLong(object, offset);
    }

    @Override
    public void writeFloat(long address, float f) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeFloat(Object object, long offset, float f) {
        if (object == null) {
            writeFloat(offset, f);
            return;
        }
        HeapArrayAccess.writeFloat(object, offset, f);
    }

    @Override
    public float readFloat(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public float readFloat(Object object, long offset) {
        if (object == null) {
            return readFloat(offset);
        }
        return HeapArrayAccess.readFloat(object, offset);
    }

    @Override
    public void writeDouble(long address, double d) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeDouble(Object object, long offset, double d) {
        if (object == null) {
            writeDouble(offset, d);
            return;
        }
        HeapArrayAccess.writeDouble(object, offset, d);
    }

    @Override
    public double readDouble(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public double readDouble(Object object, long offset) {
        if (object == null) {
            return readDouble(offset);
        }
        return HeapArrayAccess.readDouble(object, offset);
    }

    @Override
    public void copyMemory(byte[] src, int srcOffset, long destAddress, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void copyMemory(long srcAddress, long destAddress, long length) {
        throw offHeapUnavailable();
    }

    @Override
    public void copyMemory(byte[] src, int srcOffset, byte[] dest, int destOffset, int length) {
        System.arraycopy(src, srcOffset, dest, destOffset, length);
    }

    @Override
    public void copyMemory(@Nullable Object src, long srcOffset, long destAddress, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void copyMemory(long srcAddress, @Nullable Object dest, long destOffset, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void copyMemory(@Nullable Object src, long srcOffset, @Nullable Object dest, long destOffset, int length) {
        if (src == null) {
            if (dest == null) {
                copyMemory(srcOffset, destOffset, (long) length);
            } else {
                copyMemory(srcOffset, dest, destOffset, length);
            }
            return;
        }
        if (dest == null) {
            copyMemory(src, srcOffset, destOffset, length);
            return;
        }
        HeapArrayAccess.copyMemory(src, srcOffset, dest, destOffset, length);
    }

    @Override
    public long partialRead(byte[] bytes, int offset, int length) {
        long value = 0;
        for (int i = 0; i < length; i++) {
            value |= (bytes[offset + i] & 0xFFL) << (i << 3);
        }
        return value;
    }

    @Override
    public long partialRead(long addr, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void partialWrite(byte[] bytes, int offset, long value, int length) {
        for (int i = 0; i < length; i++) {
            bytes[offset + i] = (byte) (value >>> (i << 3));
        }
    }

    @Override
    public void partialWrite(long addr, long value, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public boolean is7Bit(byte[] bytes, int offset, int length) {
        for (int i = 0; i < length; i++) {
            if (bytes[offset + i] < 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean is7Bit(char[] chars, int offset, int length) {
        for (int i = 0; i < length; i++) {
            if (chars[offset + i] > 0x7F) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean is7Bit(long address, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeOrderedLong(long address, long i) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeOrderedLong(Object object, long offset, long i) {
        if (object == null) {
            writeOrderedLong(offset, i);
            return;
        }
        HeapArrayAccess.writeOrderedLong(requireByteArray(object, "writeOrderedLong"), offset, i);
    }

    @Override
    public void testAndSetInt(long address, long offset, int expected, int value) throws IllegalStateException {
        throw offHeapUnavailable();
    }

    @Override
    public void testAndSetInt(Object object, long offset, int expected, int value) throws IllegalStateException {
        if (object == null) {
            testAndSetInt(0L, offset, expected, value);
            return;
        }
        if (compareAndSwapInt(object, offset, expected, value)) {
            return;
        }
        int actual = readVolatileInt(object, offset);
        throw new IllegalStateException("Cannot change " + object.getClass().getSimpleName()
                + " at " + offset + " expected " + expected + " was " + actual);
    }

    @Override
    public boolean compareAndSwapInt(long address, int expected, int value) throws MisAlignedAssertionError {
        throw offHeapUnavailable();
    }

    @Override
    public boolean compareAndSwapInt(Object object, long offset, int expected, int value) throws MisAlignedAssertionError {
        if (object == null) {
            return compareAndSwapInt(offset, expected, value);
        }
        return HeapArrayAccess.compareAndSwapInt(requireByteArray(object, "compareAndSwapInt"), offset, expected, value);
    }

    @Override
    public boolean compareAndSwapLong(long address, long expected, long value) throws MisAlignedAssertionError {
        throw offHeapUnavailable();
    }

    @Override
    public boolean compareAndSwapLong(Object object, long offset, long expected, long value) throws MisAlignedAssertionError {
        if (object == null) {
            return compareAndSwapLong(offset, expected, value);
        }
        return HeapArrayAccess.compareAndSwapLong(requireByteArray(object, "compareAndSwapLong"), offset, expected, value);
    }

    @Override
    public int getAndSetInt(long address, int value) throws MisAlignedAssertionError {
        throw offHeapUnavailable();
    }

    @Override
    public int getAndSetInt(Object object, long offset, int value) throws MisAlignedAssertionError {
        if (object == null) {
            return getAndSetInt(offset, value);
        }
        return HeapArrayAccess.getAndSetInt(requireByteArray(object, "getAndSetInt"), offset, value);
    }

    @Override
    public byte readVolatileByte(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public byte readVolatileByte(Object object, long offset) {
        if (object == null) {
            return readVolatileByte(offset);
        }
        return HeapArrayAccess.readVolatileByte(requireByteArray(object, "readVolatileByte"), offset);
    }

    @Override
    public short readVolatileShort(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public short readVolatileShort(Object object, long offset) {
        if (object == null) {
            return readVolatileShort(offset);
        }
        return HeapArrayAccess.readVolatileShort(requireByteArray(object, "readVolatileShort"), offset);
    }

    @Override
    public int readVolatileInt(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public int readVolatileInt(Object object, long offset) {
        if (object == null) {
            return readVolatileInt(offset);
        }
        return HeapArrayAccess.readVolatileInt(requireByteArray(object, "readVolatileInt"), offset);
    }

    @Override
    public float readVolatileFloat(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public float readVolatileFloat(Object object, long offset) {
        if (object == null) {
            return readVolatileFloat(offset);
        }
        return HeapArrayAccess.readVolatileFloat(requireByteArray(object, "readVolatileFloat"), offset);
    }

    @Override
    public long readVolatileLong(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public long readVolatileLong(Object object, long offset) {
        if (object == null) {
            return readVolatileLong(offset);
        }
        return HeapArrayAccess.readVolatileLong(requireByteArray(object, "readVolatileLong"), offset);
    }

    @Override
    public double readVolatileDouble(long address) {
        throw offHeapUnavailable();
    }

    @Override
    public double readVolatileDouble(Object object, long offset) {
        if (object == null) {
            return readVolatileDouble(offset);
        }
        return HeapArrayAccess.readVolatileDouble(requireByteArray(object, "readVolatileDouble"), offset);
    }

    @Override
    public void writeVolatileByte(long address, byte b) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileByte(Object object, long offset, byte b) {
        if (object == null) {
            writeVolatileByte(offset, b);
            return;
        }
        HeapArrayAccess.writeVolatileByte(requireByteArray(object, "writeVolatileByte"), offset, b);
    }

    @Override
    public void writeVolatileShort(long address, short i16) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileShort(Object object, long offset, short i16) {
        if (object == null) {
            writeVolatileShort(offset, i16);
            return;
        }
        HeapArrayAccess.writeVolatileShort(requireByteArray(object, "writeVolatileShort"), offset, i16);
    }

    @Override
    public void writeVolatileInt(long address, int i32) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileInt(Object object, long offset, int i32) {
        if (object == null) {
            writeVolatileInt(offset, i32);
            return;
        }
        HeapArrayAccess.writeVolatileInt(requireByteArray(object, "writeVolatileInt"), offset, i32);
    }

    @Override
    public void writeVolatileFloat(long address, float f) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileFloat(Object object, long offset, float f) {
        if (object == null) {
            writeVolatileFloat(offset, f);
            return;
        }
        HeapArrayAccess.writeVolatileFloat(requireByteArray(object, "writeVolatileFloat"), offset, f);
    }

    @Override
    public void writeVolatileLong(long address, long i64) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileLong(Object object, long offset, long i64) {
        if (object == null) {
            writeVolatileLong(offset, i64);
            return;
        }
        HeapArrayAccess.writeVolatileLong(requireByteArray(object, "writeVolatileLong"), offset, i64);
    }

    @Override
    public void writeVolatileDouble(long address, double d) {
        throw offHeapUnavailable();
    }

    @Override
    public void writeVolatileDouble(Object object, long offset, double d) {
        if (object == null) {
            writeVolatileDouble(offset, d);
            return;
        }
        HeapArrayAccess.writeVolatileDouble(requireByteArray(object, "writeVolatileDouble"), offset, d);
    }

    @Override
    public int addInt(long address, int increment) throws MisAlignedAssertionError {
        throw offHeapUnavailable();
    }

    @Override
    public int addInt(Object object, long offset, int increment) {
        if (object == null) {
            return addInt(offset, increment);
        }
        return HeapArrayAccess.addInt(requireByteArray(object, "addInt"), offset, increment);
    }

    @Override
    public long addLong(long address, long increment) throws MisAlignedAssertionError {
        throw offHeapUnavailable();
    }

    @Override
    public long addLong(Object object, long offset, long increment) throws MisAlignedAssertionError {
        if (object == null) {
            return addLong(offset, increment);
        }
        return HeapArrayAccess.addLong(requireByteArray(object, "addLong"), offset, increment);
    }

    @Override
    public void copy8bit(String s, int start, int length, long addr) {
        throw offHeapUnavailable();
    }

    @Override
    public void write8bit(String s, int start, Object object, long offset, int length) {
        if (object == null) {
            copy8bit(s, start, length, offset);
            return;
        }
        if (object instanceof byte[]) {
            byte[] arr = (byte[]) object;
            int idx = (int) (offset - BYTE_BASE);
            for (int i = 0; i < length; i++) {
                arr[idx + i] = (byte) s.charAt(start + i);
            }
            return;
        }
        for (int i = 0; i < length; i++) {
            writeByte(object, offset + i, (byte) s.charAt(start + i));
        }
    }

    @Override
    public boolean isEqual(long addr, String s, int length) {
        throw offHeapUnavailable();
    }

    @Override
    public int arrayBaseOffset(Class<?> type) {
        return HeapArrayAccess.arrayBaseOffset(type);
    }

    @Override
    public long address(ByteBuffer bb) {
        assert SKIP_ASSERTIONS || bb != null;
        throw offHeapUnavailable();
    }
}
