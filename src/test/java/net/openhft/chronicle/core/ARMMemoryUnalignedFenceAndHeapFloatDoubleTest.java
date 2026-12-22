/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import net.openhft.chronicle.core.util.MisAlignedAssertionError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ARMMemoryUnalignedFenceAndHeapFloatDoubleTest {

    private long allocatedAddress;
    private int allocatedBytes;

    private long allocateZeroed(int size) {
        allocatedBytes = size;
        allocatedAddress = OS.memory().allocate(size);
        OS.memory().setMemory(allocatedAddress, size, (byte) 0);
        return allocatedAddress;
    }

    @AfterEach
    void tearDown() {
        if (allocatedAddress != 0L) {
            OS.memory().freeMemory(allocatedAddress, allocatedBytes);
            allocatedAddress = 0L;
            allocatedBytes = 0;
        }
    }

    @Test
    void declaresHeapVolatileFloatDoubleAndAddIntOverrides() throws Exception {
        Class<?> armCls = UnsafeMemory.ARMMemory.class;
        assertNotNull(armCls.getDeclaredMethod("readVolatileFloat", Object.class, long.class));
        assertNotNull(armCls.getDeclaredMethod("writeVolatileFloat", Object.class, long.class, float.class));
        assertNotNull(armCls.getDeclaredMethod("readVolatileDouble", Object.class, long.class));
        assertNotNull(armCls.getDeclaredMethod("writeVolatileDouble", Object.class, long.class, double.class));
        assertNotNull(armCls.getDeclaredMethod("addInt", Object.class, long.class, int.class));
    }

    @Test
    void allAlignmentResiduesWorkOffHeapAndOnHeapByteArray() {
        UnsafeMemory.ARMMemory arm = new UnsafeMemory.ARMMemory();
        long nativeBase = allocateZeroed(256);
        byte[] heap = new byte[256];
        long arrayBase = arm.arrayBaseOffset(byte[].class);

        for (int delta = 0; delta <= 7; delta++) {
            long natAddr = nativeBase + 32L + delta;
            long heapOff = arrayBase + 32L + delta;

            short sVal = (short) (0x3140 + delta * 0x0103);
            arm.writeVolatileShort(natAddr, sVal);
            arm.writeVolatileShort(heap, heapOff, sVal);
            assertEquals(sVal, arm.readVolatileShort(natAddr));
            assertEquals(sVal, arm.readVolatileShort(heap, heapOff));

            int iVal = 0x1357_9BD0 + delta * 0x0102_0304;
            arm.writeVolatileInt(natAddr, iVal);
            arm.writeVolatileInt(heap, heapOff, iVal);
            assertEquals(iVal, arm.readVolatileInt(natAddr));
            assertEquals(iVal, arm.readVolatileInt(heap, heapOff));

            arm.writeOrderedInt(natAddr, ~iVal);
            arm.writeOrderedInt(heap, heapOff, ~iVal);
            assertEquals(~iVal, arm.readVolatileInt(natAddr));
            assertEquals(~iVal, arm.readVolatileInt(heap, heapOff));

            long lVal = 0x0123_4567_89AB_CDE0L ^ (delta * 0x0101_0202_0303_0404L);
            arm.writeVolatileLong(natAddr, lVal);
            arm.writeVolatileLong(heap, heapOff, lVal);
            assertEquals(lVal, arm.readVolatileLong(natAddr));
            assertEquals(lVal, arm.readVolatileLong(heap, heapOff));

            arm.writeOrderedLong(natAddr, ~lVal);
            arm.writeOrderedLong(heap, heapOff, ~lVal);
            assertEquals(~lVal, arm.readVolatileLong(natAddr));
            assertEquals(~lVal, arm.readVolatileLong(heap, heapOff));

            float fVal = -512.625f + delta * 17.25f;
            arm.writeVolatileFloat(natAddr, fVal);
            arm.writeVolatileFloat(heap, heapOff, fVal);
            assertEquals(Float.floatToRawIntBits(fVal), Float.floatToRawIntBits(arm.readVolatileFloat(natAddr)));
            assertEquals(Float.floatToRawIntBits(fVal), Float.floatToRawIntBits(arm.readVolatileFloat(heap, heapOff)));

            double dVal = 123456.7890125d - delta * 257.125d;
            arm.writeVolatileDouble(natAddr, dVal);
            arm.writeVolatileDouble(heap, heapOff, dVal);
            assertEquals(Double.doubleToRawLongBits(dVal), Double.doubleToRawLongBits(arm.readVolatileDouble(natAddr)));
            assertEquals(Double.doubleToRawLongBits(dVal), Double.doubleToRawLongBits(arm.readVolatileDouble(heap, heapOff)));

            arm.writeInt(natAddr, 11);
            arm.testAndSetInt(natAddr, delta, 11, 29);
            assertEquals(29, arm.readVolatileInt(natAddr));

            arm.writeInt(heap, heapOff, 13);
            arm.testAndSetInt(heap, heapOff, 13, 31);
            assertEquals(31, arm.readVolatileInt(heap, heapOff));

            if ((delta & 3) != 0) {
                assertThrows(MisAlignedAssertionError.class, () -> arm.compareAndSwapInt(natAddr, 29, 30));
                assertThrows(MisAlignedAssertionError.class, () -> arm.compareAndSwapInt(heap, heapOff, 31, 32));
                assertThrows(MisAlignedAssertionError.class, () -> arm.getAndSetInt(natAddr, 40));
                assertThrows(MisAlignedAssertionError.class, () -> arm.getAndSetInt(heap, heapOff, 40));
                assertThrows(MisAlignedAssertionError.class, () -> arm.addInt(natAddr, 1));
                assertThrows(MisAlignedAssertionError.class, () -> arm.addInt(heap, heapOff, 1));
            }
            if (delta != 0) {
                assertThrows(MisAlignedAssertionError.class, () -> arm.compareAndSwapLong(natAddr, 0L, 1L));
                assertThrows(MisAlignedAssertionError.class, () -> arm.compareAndSwapLong(heap, heapOff, 0L, 1L));
                assertThrows(MisAlignedAssertionError.class, () -> arm.addLong(natAddr, 1L));
                assertThrows(MisAlignedAssertionError.class, () -> arm.addLong(heap, heapOff, 1L));
            }
        }
    }

    @Test
    void crossThreadUnalignedPublicationPreservesAcquireReleaseVisibility() throws Exception {
        UnsafeMemory.ARMMemory arm = new UnsafeMemory.ARMMemory();
        long nativeBase = allocateZeroed(512);
        byte[] heap = new byte[512];
        long arrayBase = arm.arrayBaseOffset(byte[].class);
        final int iterations = 2000;
        final int[] offsets = {1, 3, 5, 7};
        final AtomicReference<Throwable> error = new AtomicReference<>();
        final CountDownLatch start = new CountDownLatch(1);

        Thread producer = new Thread(() -> {
            try {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                for (int seq = 1; seq <= iterations && error.get() == null; seq++) {
                    int slot = (seq - 1) & 3;
                    int delta = offsets[slot];
                    long natPayload = nativeBase + 16L + slot * 32L + delta;
                    long natFlag = nativeBase + 176L + slot * 32L + delta;
                    long natAck = nativeBase + 336L + slot * 32L + delta;
                    long heapPayload = arrayBase + 16L + slot * 32L + delta;
                    long heapFlag = arrayBase + 176L + slot * 32L + delta;
                    long heapAck = arrayBase + 336L + slot * 32L + delta;
                    double expectedD = Double.longBitsToDouble(
                            0x3FF0_0000_0000_0000L ^ (seq * 0x0000_0001_0003_0005L));

                    if ((seq & 1) == 1) {
                        arm.writeVolatileDouble(natPayload, expectedD);
                        arm.writeOrderedInt(natFlag, seq);
                        arm.writeVolatileDouble(heap, heapPayload, expectedD);
                        arm.writeOrderedInt(heap, heapFlag, seq);
                    } else {
                        arm.writeDouble(natPayload, expectedD);
                        arm.writeVolatileInt(natFlag, seq);
                        arm.writeDouble(heap, heapPayload, expectedD);
                        arm.writeVolatileInt(heap, heapFlag, seq);
                    }
                    while (arm.readVolatileLong(natAck) != seq || arm.readVolatileLong(heap, heapAck) != seq) {
                        if (error.get() != null) return;
                        Thread.yield();
                    }
                }
            } catch (Throwable t) {
                error.compareAndSet(null, t);
            }
        });

        Thread consumer = new Thread(() -> {
            try {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                for (int seq = 1; seq <= iterations && error.get() == null; seq++) {
                    int slot = (seq - 1) & 3;
                    int delta = offsets[slot];
                    long natPayload = nativeBase + 16L + slot * 32L + delta;
                    long natFlag = nativeBase + 176L + slot * 32L + delta;
                    long natAck = nativeBase + 336L + slot * 32L + delta;
                    long heapPayload = arrayBase + 16L + slot * 32L + delta;
                    long heapFlag = arrayBase + 176L + slot * 32L + delta;
                    long heapAck = arrayBase + 336L + slot * 32L + delta;
                    double expectedD = Double.longBitsToDouble(
                            0x3FF0_0000_0000_0000L ^ (seq * 0x0000_0001_0003_0005L));

                    while (arm.readVolatileInt(natFlag) != seq) {
                        if (error.get() != null) return;
                        Thread.yield();
                    }
                    assertEquals(Double.doubleToRawLongBits(expectedD),
                            Double.doubleToRawLongBits(arm.readVolatileDouble(natPayload)));

                    while (arm.readVolatileInt(heap, heapFlag) != seq) {
                        if (error.get() != null) return;
                        Thread.yield();
                    }
                    assertEquals(Double.doubleToRawLongBits(expectedD),
                            Double.doubleToRawLongBits(arm.readVolatileDouble(heap, heapPayload)));

                    arm.writeOrderedLong(natAck, seq);
                    arm.writeOrderedLong(heap, heapAck, seq);
                }
            } catch (Throwable t) {
                error.compareAndSet(null, t);
            }
        });

        producer.start();
        consumer.start();
        start.countDown();
        producer.join(10_000L);
        consumer.join(10_000L);
        assertNull(error.get(), () -> "Cross-thread ARMMemory publication failed: " + error.get());
    }
}
