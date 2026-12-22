/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.UnsafeMemory;
import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import net.openhft.chronicle.core.util.MisAlignedAssertionError;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class HeapOnlyMemoryTest {

    private static final class RecordingProvider implements OffHeapMemoryProvider {
        final byte[] backing = new byte[256];
        static final long BASE_ADDR = 0x1000_0000L;
        final AtomicInteger arrayIntReads = new AtomicInteger();
        final AtomicInteger arrayIntWrites = new AtomicInteger();
        final AtomicInteger allocated = new AtomicInteger();

        private int idx(long addr) {
            return (int) (addr - BASE_ADDR);
        }

        @Override public int apiVersion() { return SPI_API_VERSION; }
        @Override public String providerId() { return "test:recording"; }
        @Override public int minimumJavaMajorVersion() { return 25; }
        @Override public long allocate(long capacity) { allocated.incrementAndGet(); return BASE_ADDR; }
        @Override public boolean freeMemory(long address, long size) { return address == BASE_ADDR; }
        @Override public void setMemory(long address, long size, byte b) {
            for (int i = 0; i < size; i++) backing[idx(address + i)] = b;
        }
        @Override public void copyMemory(long from, long to, long length) {
            System.arraycopy(backing, idx(from), backing, idx(to), (int) length);
        }
        @Override public void copyFromByteArray(byte[] src, int offset, long to, int length) {
            System.arraycopy(src, offset, backing, idx(to), length);
        }
        @Override public void copyToByteArray(long from, byte[] dst, int offset, int length) {
            System.arraycopy(backing, idx(from), dst, offset, length);
        }
        @Override public boolean copyFromPrimitiveArray(Object src, long srcOff, long to, long len) { return false; }
        @Override public boolean copyToPrimitiveArray(long from, Object dst, long dstOff, long len) {
            if (dst instanceof byte[]) {
                int rel = (int) (dstOff - Unsafe.ARRAY_BYTE_BASE_OFFSET);
                System.arraycopy(backing, idx(from), (byte[]) dst, rel, (int) len);
                return true;
            }
            return false;
        }
        @Override public byte readByte(long address) { return backing[idx(address)]; }
        @Override public void writeByte(long address, byte b) { backing[idx(address)] = b; }
        @Override public short readShort(long address) { return HeapArrayAccess.readShort(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address)); }
        @Override public void writeShort(long address, short s) { HeapArrayAccess.writeShort(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address), s); }
        @Override public int readInt(long address) { return HeapArrayAccess.readInt(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address)); }
        @Override public void writeInt(long address, int i) { HeapArrayAccess.writeInt(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address), i); }
        @Override public long readLong(long address) { return HeapArrayAccess.readLong(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address)); }
        @Override public void writeLong(long address, long l) { HeapArrayAccess.writeLong(backing, Unsafe.ARRAY_BYTE_BASE_OFFSET + idx(address), l); }
        @Override public float readFloat(long address) { return Float.intBitsToFloat(readInt(address)); }
        @Override public void writeFloat(long address, float f) { writeInt(address, Float.floatToRawIntBits(f)); }
        @Override public double readDouble(long address) { return Double.longBitsToDouble(readLong(address)); }
        @Override public void writeDouble(long address, double d) { writeLong(address, Double.doubleToRawLongBits(d)); }
        @Override public byte readVolatileByte(long address) { return readByte(address); }
        @Override public void writeVolatileByte(long address, byte b) { writeByte(address, b); }
        @Override public short readVolatileShort(long address) { return readShort(address); }
        @Override public void writeVolatileShort(long address, short s) { writeShort(address, s); }
        @Override public int readVolatileInt(long address) { return readInt(address); }
        @Override public void writeVolatileInt(long address, int i) { writeInt(address, i); }
        @Override public void writeOrderedInt(long address, int i) { writeInt(address, i); }
        @Override public boolean compareAndSwapInt(long address, int expected, int value) {
            if (readInt(address) == expected) { writeInt(address, value); return true; }
            return false;
        }
        @Override public int getAndAddInt(long address, int inc) { int p = readInt(address); writeInt(address, p + inc); return p; }
        @Override public int getAndSetInt(long address, int v) { int p = readInt(address); writeInt(address, v); return p; }
        @Override public long readVolatileLong(long address) { return readLong(address); }
        @Override public void writeVolatileLong(long address, long l) { writeLong(address, l); }
        @Override public void writeOrderedLong(long address, long l) { writeLong(address, l); }
        @Override public boolean compareAndSwapLong(long address, long expected, long value) {
            if (readLong(address) == expected) { writeLong(address, value); return true; }
            return false;
        }
        @Override public long getAndAddLong(long address, long inc) { long p = readLong(address); writeLong(address, p + inc); return p; }
        @Override public float readVolatileFloat(long address) { return readFloat(address); }
        @Override public void writeVolatileFloat(long address, float f) { writeFloat(address, f); }
        @Override public double readVolatileDouble(long address) { return readDouble(address); }
        @Override public void writeVolatileDouble(long address, double d) { writeDouble(address, d); }
        @Override public byte readVolatileByte(byte[] bytes, int index) { return bytes[index]; }
        @Override public void writeVolatileByte(byte[] bytes, int index, byte b) { bytes[index] = b; }
        @Override public int readVolatileInt(byte[] bytes, int byteOffset) { return HeapArrayAccess.readInt(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset); }
        @Override public void writeVolatileInt(byte[] bytes, int byteOffset, int v) { HeapArrayAccess.writeInt(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset, v); }
        @Override public void writeOrderedInt(byte[] bytes, int byteOffset, int v) { HeapArrayAccess.writeInt(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset, v); }
        @Override public boolean compareAndSwapInt(byte[] bytes, int byteOffset, int expected, int value) {
            long off = Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset;
            if (HeapArrayAccess.readInt(bytes, off) == expected) { HeapArrayAccess.writeInt(bytes, off, value); return true; }
            return false;
        }
        @Override public int getAndAddInt(byte[] bytes, int byteOffset, int delta) {
            long off = Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset;
            int p = HeapArrayAccess.readInt(bytes, off); HeapArrayAccess.writeInt(bytes, off, p + delta); return p;
        }
        @Override public long readVolatileLong(byte[] bytes, int byteOffset) { return HeapArrayAccess.readLong(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset); }
        @Override public void writeVolatileLong(byte[] bytes, int byteOffset, long v) { HeapArrayAccess.writeLong(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset, v); }
        @Override public void writeOrderedLong(byte[] bytes, int byteOffset, long v) { HeapArrayAccess.writeLong(bytes, Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset, v); }
        @Override public boolean compareAndSwapLong(byte[] bytes, int byteOffset, long expected, long value) {
            long off = Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset;
            if (HeapArrayAccess.readLong(bytes, off) == expected) { HeapArrayAccess.writeLong(bytes, off, value); return true; }
            return false;
        }
        @Override public long getAndAddLong(byte[] bytes, int byteOffset, long delta) {
            long off = Unsafe.ARRAY_BYTE_BASE_OFFSET + byteOffset;
            long p = HeapArrayAccess.readLong(bytes, off); HeapArrayAccess.writeLong(bytes, off, p + delta); return p;
        }
        @Override public byte readArrayByte(Object array, long byteOffset) { return HeapArrayAccess.readByte(array, byteOffset); }
        @Override public void writeArrayByte(Object array, long byteOffset, byte v) { HeapArrayAccess.writeByte(array, byteOffset, v); }
        @Override public short readArrayShort(Object array, long byteOffset) { return HeapArrayAccess.readShort(array, byteOffset); }
        @Override public void writeArrayShort(Object array, long byteOffset, short v) { HeapArrayAccess.writeShort(array, byteOffset, v); }
        @Override public int readArrayInt(Object array, long byteOffset) { arrayIntReads.incrementAndGet(); return HeapArrayAccess.readInt(array, byteOffset); }
        @Override public void writeArrayInt(Object array, long byteOffset, int v) { arrayIntWrites.incrementAndGet(); HeapArrayAccess.writeInt(array, byteOffset, v); }
        @Override public long readArrayLong(Object array, long byteOffset) { return HeapArrayAccess.readLong(array, byteOffset); }
        @Override public void writeArrayLong(Object array, long byteOffset, long v) { HeapArrayAccess.writeLong(array, byteOffset, v); }
        @Override public float readArrayFloat(Object array, long byteOffset) { return HeapArrayAccess.readFloat(array, byteOffset); }
        @Override public void writeArrayFloat(Object array, long byteOffset, float v) { HeapArrayAccess.writeFloat(array, byteOffset, v); }
        @Override public double readArrayDouble(Object array, long byteOffset) { return HeapArrayAccess.readDouble(array, byteOffset); }
        @Override public void writeArrayDouble(Object array, long byteOffset, double v) { HeapArrayAccess.writeDouble(array, byteOffset, v); }
        @Override public long map(FileChannel ch, FileChannel.MapMode mode, long start, long size) { return BASE_ADDR; }
        @Override public boolean unmap(long address, long size) { return true; }
        @Override public boolean syncMappedMemory(long address, long length) { return address == BASE_ADDR; }
        @Override public long directBufferAddress(ByteBuffer buffer) { return BASE_ADDR; }
        @Override public boolean cleanDirectBuffer(ByteBuffer buffer) { return false; }
        @Override public int activeAllocationCount() { return allocated.get(); }
        @Override public int activeMappingCount() { return 0; }
    }

    @Test
    void dedicatedSubclassesArePackagePrivateAndSelectedPerCombination() {
        assertFalse(Modifier.isPublic(HeapOnlyMemory.class.getModifiers()));
        assertFalse(Modifier.isPublic(ProviderMemory.class.getModifiers()));
        assertFalse(Modifier.isPublic(ARMProviderMemory.class.getModifiers()));

        RecordingProvider provider = new RecordingProvider();
        assertNull(MemoryFactory.selectMemory(false, false, null));
        assertNull(MemoryFactory.selectMemory(true, false, null));
        assertInstanceOf(HeapOnlyMemory.class, MemoryFactory.selectMemory(false, true, null));
        assertInstanceOf(HeapOnlyMemory.class, MemoryFactory.selectMemory(true, true, null));
        UnsafeMemory x86Provider = MemoryFactory.selectMemory(false, true, provider);
        assertEquals(ProviderMemory.class, x86Provider.getClass());
        UnsafeMemory armProvider = MemoryFactory.selectMemory(true, true, provider);
        assertEquals(ARMProviderMemory.class, armProvider.getClass());
    }

    @Test
    void heapOnlyMemoryRunsOnHeapOpsAndFailsLazilyOnOffHeap() {
        UnsafeMemory heapOnly = MemoryFactory.selectMemory(false, true, null);
        assertNotNull(heapOnly);

        byte[] buf = new byte[32];
        long base = heapOnly.arrayBaseOffset(byte[].class);
        heapOnly.writeLong(buf, base + 8, 0x0102030405060708L);
        assertEquals(0x0102030405060708L, heapOnly.readLong(buf, base + 8));
        assertTrue(heapOnly.compareAndSwapLong(buf, base + 8, 0x0102030405060708L, 42L));
        assertEquals(52L, heapOnly.addLong(buf, base + 8, 10L));

        IllegalStateException allocFail = assertThrows(IllegalStateException.class, () -> heapOnly.allocate(64));
        assertTrue(allocFail.getMessage().contains("OffHeapMemoryProvider"));
        assertThrows(IllegalStateException.class, () -> heapOnly.readLong(0x1000L));
        assertThrows(IllegalStateException.class, () -> heapOnly.address(ByteBuffer.allocateDirect(8)));
    }

    @Test
    void providerMemoryAndArmProviderMemoryDelegateCleanly() {
        RecordingProvider provider = new RecordingProvider();
        UnsafeMemory pm = MemoryFactory.selectMemory(false, true, provider);
        assertNotNull(pm);

        long addr = pm.allocate(64);
        assertEquals(RecordingProvider.BASE_ADDR, addr);
        assertEquals(64, pm.nativeMemoryUsed());
        pm.writeInt(addr + 8, 0x12345678);
        assertEquals(0x12345678, pm.readInt(addr + 8));
        assertEquals(0x12345679, pm.addInt(addr + 8, 1));

        byte[] out = new byte[4];
        pm.readBytes(addr + 8, out, 0, 4);
        assertEquals(0x12345679, HeapArrayAccess.readInt(out, Unsafe.ARRAY_BYTE_BASE_OFFSET));

        int[] ints = new int[4];
        long intBase = pm.arrayBaseOffset(int[].class);
        pm.writeInt(ints, intBase + 4, 999);
        assertEquals(999, pm.readInt(ints, intBase + 4));
        assertEquals(1, provider.arrayIntWrites.get());
        assertEquals(1, provider.arrayIntReads.get());

        pm.freeMemory(addr, 64);
        assertEquals(0, pm.nativeMemoryUsed());

        UnsafeMemory arm = MemoryFactory.selectMemory(true, true, provider);
        assertNotNull(arm);
        arm.writeVolatileInt(addr + 1, 0x0A0B0C0D);
        assertEquals(0x0A0B0C0D, arm.readVolatileInt(addr + 1));
        assertThrows(MisAlignedAssertionError.class, () -> arm.compareAndSwapInt(addr + 1, 0, 1));
        assertThrows(MisAlignedAssertionError.class, () -> arm.addLong(addr + 3, 1L));
    }
}
