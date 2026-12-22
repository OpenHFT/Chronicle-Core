/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.io.AbstractCloseable;
import net.openhft.chronicle.core.io.AbstractReferenceCounted;
import net.openhft.chronicle.core.io.ReferenceOwner;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class HeapArrayAccessAndLifecycleTest {

    @Test
    void byteArrayPlainVolatileAndAtomicRoundTrips() {
        byte[] buf = new byte[32];
        long base = Unsafe.ARRAY_BYTE_BASE_OFFSET;

        HeapArrayAccess.writeByte(buf, base + 1, (byte) 0x5A);
        assertEquals((byte) 0x5A, HeapArrayAccess.readByte(buf, base + 1));

        HeapArrayAccess.writeShort(buf, base + 2, (short) 0x1234);
        assertEquals((short) 0x1234, HeapArrayAccess.readShort(buf, base + 2));

        HeapArrayAccess.writeInt(buf, base + 4, 0x11223344);
        assertEquals(0x11223344, HeapArrayAccess.readInt(buf, base + 4));

        HeapArrayAccess.writeLong(buf, base + 8, 0x0102030405060708L);
        assertEquals(0x0102030405060708L, HeapArrayAccess.readLong(buf, base + 8));

        HeapArrayAccess.writeFloat(buf, base + 16, 3.25f);
        assertEquals(3.25f, HeapArrayAccess.readFloat(buf, base + 16));

        HeapArrayAccess.writeDouble(buf, base + 20, -42.5d);
        assertEquals(-42.5d, HeapArrayAccess.readDouble(buf, base + 20));

        HeapArrayAccess.writeVolatileByte(buf, base, (byte) 77);
        assertEquals((byte) 77, HeapArrayAccess.readVolatileByte(buf, base));

        HeapArrayAccess.writeOrderedInt(buf, base + 4, 100);
        assertEquals(100, HeapArrayAccess.readVolatileInt(buf, base + 4));
        assertTrue(HeapArrayAccess.compareAndSwapInt(buf, base + 4, 100, 120));
        assertFalse(HeapArrayAccess.compareAndSwapInt(buf, base + 4, 100, 130));
        assertEquals(125, HeapArrayAccess.addInt(buf, base + 4, 5));
        assertEquals(125, HeapArrayAccess.getAndSetInt(buf, base + 4, 200));
        assertEquals(200, HeapArrayAccess.readVolatileInt(buf, base + 4));

        HeapArrayAccess.writeOrderedLong(buf, base + 8, 1000L);
        assertTrue(HeapArrayAccess.compareAndSwapLong(buf, base + 8, 1000L, 2000L));
        assertEquals(2050L, HeapArrayAccess.addLong(buf, base + 8, 50L));
        assertEquals(2050L, HeapArrayAccess.readVolatileLong(buf, base + 8));
    }

    @Test
    void primitiveArraysSetAndOverlappingCopyWorkPureJava() {
        int[] ints = new int[4];
        long intBase = HeapArrayAccess.arrayBaseOffset(int[].class);
        HeapArrayAccess.writeInt(ints, intBase + 4, 0xCAFEBABE);
        assertEquals(0xCAFEBABE, ints[1]);
        assertEquals(0xCAFEBABE, HeapArrayAccess.readInt(ints, intBase + 4));

        long[] longs = new long[2];
        long longBase = HeapArrayAccess.arrayBaseOffset(long[].class);
        HeapArrayAccess.writeLong(longs, longBase + 8, 0x0123456789ABCDEFL);
        assertEquals(0x0123456789ABCDEFL, longs[1]);

        byte[] data = new byte[16];
        long byteBase = HeapArrayAccess.arrayBaseOffset(byte[].class);
        HeapArrayAccess.setMemory(data, byteBase + 2, 4, (byte) 9);
        assertEquals(9, data[2]);
        assertEquals(9, data[5]);
        HeapArrayAccess.copyMemory(data, byteBase + 2, data, byteBase + 4, 4);
        assertEquals(9, data[7]);
    }

    @Test
    void closeableAndVanillaReferenceCountedUseFieldUpdaters() {
        AtomicInteger closes = new AtomicInteger();
        AbstractCloseable closeable = new AbstractCloseable() {
            @Override
            protected void performClose() {
                closes.incrementAndGet();
            }
        };
        assertFalse(closeable.isClosed());
        closeable.close();
        closeable.close();
        assertTrue(closeable.isClosed());
        assertEquals(1, closes.get());

        AtomicInteger releases = new AtomicInteger();
        AbstractReferenceCounted rc = new AbstractReferenceCounted() {
            @Override
            protected void performRelease() {
                releases.incrementAndGet();
            }
        };
        ReferenceOwner extra = ReferenceOwner.temporary("extra");
        rc.reserve(extra);
        assertEquals(2, rc.refCount());
        rc.release(extra);
        assertEquals(1, rc.refCount());
        rc.releaseLast();
        assertEquals(0, rc.refCount());
        assertEquals(1, releases.get());
    }
}
