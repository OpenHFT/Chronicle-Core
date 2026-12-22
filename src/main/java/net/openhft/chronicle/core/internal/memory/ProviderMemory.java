/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.internal.util.DirectBufferUtil;
import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import net.openhft.chronicle.core.util.MisAlignedAssertionError;
import org.jetbrains.annotations.Nullable;
import sun.misc.Unsafe; // NOSONAR

import java.nio.ByteBuffer;

import static net.openhft.chronicle.assertions.AssertUtil.SKIP_ASSERTIONS;

/**
 * Package-private {@link net.openhft.chronicle.core.Memory} implementation delegating all
 * off-heap operations and non-{@code byte[]} primitive-array fast paths directly to an immutable
 * {@link OffHeapMemoryProvider} selected once at {@code UnsafeMemory.<clinit>}.
 */
class ProviderMemory extends HeapOnlyMemory {

    private static final long BYTE_BASE = Unsafe.ARRAY_BYTE_BASE_OFFSET;

    protected final OffHeapMemoryProvider provider;

    ProviderMemory(OffHeapMemoryProvider provider) {
        if (provider == null) {
            throw new NullPointerException("provider");
        }
        this.provider = provider;
    }

    /**
     * Provider atomics need natural alignment, unlike {@code sun.misc.Unsafe} on x86.
     */
    @Override
    public boolean safeAlignedInt(long addr) {
        return (addr & 3) == 0;
    }

    @Override
    public boolean safeAlignedLong(long addr) {
        return (addr & 7) == 0;
    }

    @Override
    public void setMemory(long address, long size, byte b) {
        assert SKIP_ASSERTIONS || address != 0;
        assert SKIP_ASSERTIONS || size >= 0;
        provider.setMemory(address, size, b);
    }

    @Override
    public void freeMemory(long address, long size) {
        assert SKIP_ASSERTIONS || size >= 0;
        if (address != 0 && provider.freeMemory(address, size)) {
            addNativeMemoryUsed(-size);
        }
    }

    @Override
    public long allocate(long capacity) {
        if (capacity <= 0) {
            throw new AssertionError("Invalid capacity: " + capacity);
        }
        long address = provider.allocate(capacity);
        if (address == 0) {
            throw new OutOfMemoryError("Not enough free native memory, capacity attempted: " + capacity / 1024 + " KiB");
        }
        addNativeMemoryUsed(capacity);
        return address;
    }

    @Override
    public void writeByte(long address, byte b) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeByte(address, b);
    }

    @Override
    public void writeByte(Object object, long offset, byte b) {
        if (object == null) {
            provider.writeByte(offset, b);
            return;
        }
        if (object instanceof byte[]) {
            ((byte[]) object)[(int) (offset - BYTE_BASE)] = b;
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayByte(object, offset, b);
            return;
        }
        super.writeByte(object, offset, b);
    }

    @Override
    public byte readByte(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readByte(address);
    }

    @Override
    public byte readByte(Object object, long offset) {
        if (object == null) {
            return provider.readByte(offset);
        }
        if (object instanceof byte[]) {
            return ((byte[]) object)[(int) (offset - BYTE_BASE)];
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayByte(object, offset);
        }
        return super.readByte(object, offset);
    }

    @Override
    public void writeBytes(long address, byte[] b, int offset, int length) {
        if (offset < 0 || length < 0 || offset > b.length - (long) length) {
            throw new IllegalArgumentException("Invalid offset or length, array's length is " + b.length);
        }
        provider.copyFromByteArray(b, offset, address, length);
    }

    @Override
    public void readBytes(long address, byte[] b, long offset, int length) {
        if (offset < 0 || length < 0 || offset > b.length - (long) length) {
            throw new IllegalArgumentException("Invalid offset or length, array's length is " + b.length);
        }
        provider.copyToByteArray(address, b, Math.toIntExact(offset), length);
    }

    @Override
    public void writeShort(long address, short i16) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeShort(address, i16);
    }

    @Override
    public void writeShort(Object object, long offset, short i16) {
        if (object == null) {
            provider.writeShort(offset, i16);
            return;
        }
        if (object instanceof byte[]) {
            HeapArrayAccess.writeShort(object, offset, i16);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayShort(object, offset, i16);
            return;
        }
        super.writeShort(object, offset, i16);
    }

    @Override
    public short readShort(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readShort(address);
    }

    @Override
    public short readShort(Object object, long offset) {
        if (object == null) {
            return provider.readShort(offset);
        }
        if (object instanceof byte[]) {
            return HeapArrayAccess.readShort(object, offset);
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayShort(object, offset);
        }
        return super.readShort(object, offset);
    }

    @Override
    public void writeInt(long address, int i32) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeInt(address, i32);
    }

    @Override
    public void writeInt(Object object, long offset, int i32) {
        if (object == null) {
            provider.writeInt(offset, i32);
            return;
        }
        if (object instanceof byte[]) {
            HeapArrayAccess.writeInt(object, offset, i32);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayInt(object, offset, i32);
            return;
        }
        super.writeInt(object, offset, i32);
    }

    @Override
    public void writeOrderedInt(long address, int i32) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeOrderedInt(address, i32);
    }

    @Override
    public int readInt(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readInt(address);
    }

    @Override
    public int readInt(Object object, long offset) {
        if (object == null) {
            return provider.readInt(offset);
        }
        if (object instanceof byte[]) {
            return HeapArrayAccess.readInt(object, offset);
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayInt(object, offset);
        }
        return super.readInt(object, offset);
    }

    @Override
    public void writeLong(long address, long i64) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeLong(address, i64);
    }

    @Override
    public void writeLong(Object object, long offset, long i64) {
        if (object == null) {
            provider.writeLong(offset, i64);
            return;
        }
        if (object instanceof byte[]) {
            HeapArrayAccess.writeLong(object, offset, i64);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayLong(object, offset, i64);
            return;
        }
        super.writeLong(object, offset, i64);
    }

    @Override
    public long readLong(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readLong(address);
    }

    @Override
    public long readLong(Object object, long offset) {
        if (object == null) {
            return provider.readLong(offset);
        }
        if (object instanceof byte[]) {
            return HeapArrayAccess.readLong(object, offset);
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayLong(object, offset);
        }
        return super.readLong(object, offset);
    }

    @Override
    public void writeFloat(long address, float f) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeFloat(address, f);
    }

    @Override
    public void writeFloat(Object object, long offset, float f) {
        if (object == null) {
            provider.writeFloat(offset, f);
            return;
        }
        if (object instanceof byte[]) {
            HeapArrayAccess.writeFloat(object, offset, f);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayFloat(object, offset, f);
            return;
        }
        super.writeFloat(object, offset, f);
    }

    @Override
    public float readFloat(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readFloat(address);
    }

    @Override
    public float readFloat(Object object, long offset) {
        if (object == null) {
            return provider.readFloat(offset);
        }
        if (object instanceof byte[]) {
            return HeapArrayAccess.readFloat(object, offset);
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayFloat(object, offset);
        }
        return super.readFloat(object, offset);
    }

    @Override
    public void writeDouble(long address, double d) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeDouble(address, d);
    }

    @Override
    public void writeDouble(Object object, long offset, double d) {
        if (object == null) {
            provider.writeDouble(offset, d);
            return;
        }
        if (object instanceof byte[]) {
            HeapArrayAccess.writeDouble(object, offset, d);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            provider.writeArrayDouble(object, offset, d);
            return;
        }
        super.writeDouble(object, offset, d);
    }

    @Override
    public double readDouble(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readDouble(address);
    }

    @Override
    public double readDouble(Object object, long offset) {
        if (object == null) {
            return provider.readDouble(offset);
        }
        if (object instanceof byte[]) {
            return HeapArrayAccess.readDouble(object, offset);
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(object)) {
            return provider.readArrayDouble(object, offset);
        }
        return super.readDouble(object, offset);
    }

    @Override
    public void copyMemory(byte[] src, int srcOffset, long destAddress, int length) {
        provider.copyFromByteArray(src, srcOffset, destAddress, length);
    }

    @Override
    public void copyMemory(long srcAddress, long destAddress, long length) {
        assert SKIP_ASSERTIONS || srcAddress > 0;
        assert SKIP_ASSERTIONS || destAddress != 0;
        assert SKIP_ASSERTIONS || length >= 0;
        provider.copyMemory(srcAddress, destAddress, length);
    }

    @Override
    public void copyMemory(@Nullable Object src, long srcOffset, long destAddress, int length) {
        if (src == null) {
            provider.copyMemory(srcOffset, destAddress, length);
            return;
        }
        if (src instanceof byte[]) {
            provider.copyFromByteArray((byte[]) src, Math.toIntExact(srcOffset - BYTE_BASE), destAddress, length);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(src)
                && provider.copyFromPrimitiveArray(src, srcOffset, destAddress, length)) {
            return;
        }
        for (int i = 0; i < length; i++) {
            provider.writeByte(destAddress + i, readByte(src, srcOffset + i));
        }
    }

    @Override
    public void copyMemory(long srcAddress, @Nullable Object dest, long destOffset, int length) {
        if (dest == null) {
            provider.copyMemory(srcAddress, destOffset, length);
            return;
        }
        if (dest instanceof byte[]) {
            provider.copyToByteArray(srcAddress, (byte[]) dest, Math.toIntExact(destOffset - BYTE_BASE), length);
            return;
        }
        if (HeapArrayAccess.isSupportedPrimitiveArray(dest)
                && provider.copyToPrimitiveArray(srcAddress, dest, destOffset, length)) {
            return;
        }
        for (int i = 0; i < length; i++) {
            writeByte(dest, destOffset + i, provider.readByte(srcAddress + i));
        }
    }

    @Override
    public long partialRead(long addr, int length) {
        long value = 0;
        for (int i = 0; i < length; i++) {
            value |= (provider.readByte(addr + i) & 0xFFL) << (i << 3);
        }
        return value;
    }

    @Override
    public void partialWrite(long addr, long value, int length) {
        for (int i = 0; i < length; i++) {
            provider.writeByte(addr + i, (byte) (value >>> (i << 3)));
        }
    }

    @Override
    public boolean is7Bit(long address, int length) {
        for (int i = 0; i < length; i++) {
            if (provider.readByte(address + i) < 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void writeOrderedLong(long address, long i) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeOrderedLong(address, i);
    }

    @Override
    public void testAndSetInt(long address, long offset, int expected, int value) throws IllegalStateException {
        // address is already absolute, offset is only used in the message. See UnsafeMemory.testAndSetInt
        if (compareAndSwapInt(address, expected, value)) {
            return;
        }
        int actual = readVolatileInt(address);
        throw new IllegalStateException("Cannot change at " + offset + " expected " + expected + " was " + actual);
    }

    @Override
    public boolean compareAndSwapInt(long address, int expected, int value) throws MisAlignedAssertionError {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.compareAndSwapInt(address, expected, value);
    }

    @Override
    public boolean compareAndSwapLong(long address, long expected, long value) throws MisAlignedAssertionError {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.compareAndSwapLong(address, expected, value);
    }

    @Override
    public int getAndSetInt(long address, int value) throws MisAlignedAssertionError {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.getAndSetInt(address, value);
    }

    @Override
    public byte readVolatileByte(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileByte(address);
    }

    @Override
    public short readVolatileShort(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileShort(address);
    }

    @Override
    public int readVolatileInt(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileInt(address);
    }

    @Override
    public float readVolatileFloat(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileFloat(address);
    }

    @Override
    public long readVolatileLong(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileLong(address);
    }

    @Override
    public double readVolatileDouble(long address) {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.readVolatileDouble(address);
    }

    @Override
    public void writeVolatileByte(long address, byte b) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileByte(address, b);
    }

    @Override
    public void writeVolatileShort(long address, short i16) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileShort(address, i16);
    }

    @Override
    public void writeVolatileInt(long address, int i32) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileInt(address, i32);
    }

    @Override
    public void writeVolatileFloat(long address, float f) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileFloat(address, f);
    }

    @Override
    public void writeVolatileLong(long address, long i64) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileLong(address, i64);
    }

    @Override
    public void writeVolatileDouble(long address, double d) {
        assert SKIP_ASSERTIONS || address != 0;
        provider.writeVolatileDouble(address, d);
    }

    @Override
    public int addInt(long address, int increment) throws MisAlignedAssertionError {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.getAndAddInt(address, increment) + increment;
    }

    @Override
    public long addLong(long address, long increment) throws MisAlignedAssertionError {
        assert SKIP_ASSERTIONS || address != 0;
        return provider.getAndAddLong(address, increment) + increment;
    }

    @Override
    public void copy8bit(String s, int start, int length, long addr) {
        for (int i = 0; i < length; i++) {
            provider.writeByte(addr + i, (byte) s.charAt(start + i));
        }
    }

    @Override
    public boolean isEqual(long addr, String s, int length) {
        for (int i = 0; i < length; i++) {
            if ((provider.readByte(addr + i) & 0xFF) != s.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public long address(ByteBuffer bb) {
        return DirectBufferUtil.addressOrThrow(bb);
    }
}
