/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import net.openhft.chronicle.core.util.MisAlignedAssertionError;

/**
 * Package-private ARM64-aligned {@link ProviderMemory} subclass selected once at
 * {@code UnsafeMemory.<clinit>} when running on ARM64 with an active {@link OffHeapMemoryProvider}.
 */
class ARMProviderMemory extends ProviderMemory {

    ARMProviderMemory(OffHeapMemoryProvider provider) {
        super(provider);
    }

    @Override
    public boolean safeAlignedInt(long addr) {
        return (addr & 3) == 0;
    }

    @Override
    public boolean safeAlignedLong(long addr) {
        return (addr & 7) == 0;
    }

    @Override
    public short readVolatileShort(long address) {
        if ((address & 1) == 0) {
            return super.readVolatileShort(address);
        }
        loadFence();
        short value = super.readShort(address);
        loadFence();
        return value;
    }

    @Override
    public void writeVolatileShort(long address, short i16) {
        if ((address & 1) == 0) {
            super.writeVolatileShort(address, i16);
        } else {
            storeFence();
            super.writeShort(address, i16);
            storeFence();
        }
    }

    @Override
    public int readVolatileInt(long address) {
        if (safeAlignedInt(address)) {
            return super.readVolatileInt(address);
        }
        loadFence();
        int value = super.readInt(address);
        loadFence();
        return value;
    }

    @Override
    public void writeVolatileInt(long address, int i32) {
        if (safeAlignedInt(address)) {
            super.writeVolatileInt(address, i32);
        } else {
            storeFence();
            super.writeInt(address, i32);
            storeFence();
        }
    }

    @Override
    public void writeOrderedInt(long address, int i32) {
        if (safeAlignedInt(address)) {
            super.writeOrderedInt(address, i32);
        } else {
            storeFence();
            super.writeInt(address, i32);
        }
    }

    @Override
    public float readVolatileFloat(long address) {
        if (safeAlignedInt(address)) {
            return super.readVolatileFloat(address);
        }
        loadFence();
        int bits = super.readInt(address);
        loadFence();
        return Float.intBitsToFloat(bits);
    }

    @Override
    public void writeVolatileFloat(long address, float f) {
        if (safeAlignedInt(address)) {
            super.writeVolatileFloat(address, f);
        } else {
            storeFence();
            super.writeInt(address, Float.floatToRawIntBits(f));
            storeFence();
        }
    }

    @Override
    public long readVolatileLong(long address) {
        if (safeAlignedLong(address)) {
            return super.readVolatileLong(address);
        }
        loadFence();
        long value = super.readLong(address);
        loadFence();
        return value;
    }

    @Override
    public void writeVolatileLong(long address, long i64) {
        if (safeAlignedLong(address)) {
            super.writeVolatileLong(address, i64);
        } else {
            storeFence();
            super.writeLong(address, i64);
            storeFence();
        }
    }

    @Override
    public void writeOrderedLong(long address, long i64) {
        if (safeAlignedLong(address)) {
            super.writeOrderedLong(address, i64);
        } else {
            storeFence();
            super.writeLong(address, i64);
        }
    }

    @Override
    public double readVolatileDouble(long address) {
        if (safeAlignedLong(address)) {
            return super.readVolatileDouble(address);
        }
        loadFence();
        long bits = super.readLong(address);
        loadFence();
        return Double.longBitsToDouble(bits);
    }

    @Override
    public void writeVolatileDouble(long address, double d) {
        if (safeAlignedLong(address)) {
            super.writeVolatileDouble(address, d);
        } else {
            storeFence();
            super.writeLong(address, Double.doubleToRawLongBits(d));
            storeFence();
        }
    }

    @Override
    public int addInt(long address, int increment) throws MisAlignedAssertionError {
        if (safeAlignedInt(address)) {
            return super.addInt(address, increment);
        }
        throw new MisAlignedAssertionError();
    }

    @Override
    public long addLong(long address, long increment) throws MisAlignedAssertionError {
        if (safeAlignedLong(address)) {
            return super.addLong(address, increment);
        }
        throw new MisAlignedAssertionError();
    }

    @Override
    public boolean compareAndSwapInt(long address, int expected, int value) throws MisAlignedAssertionError {
        if (safeAlignedInt(address)) {
            return super.compareAndSwapInt(address, expected, value);
        }
        throw new MisAlignedAssertionError();
    }

    @Override
    public boolean compareAndSwapLong(long address, long expected, long value) throws MisAlignedAssertionError {
        if (safeAlignedLong(address)) {
            return super.compareAndSwapLong(address, expected, value);
        }
        throw new MisAlignedAssertionError();
    }

    @Override
    public int getAndSetInt(long address, int value) throws MisAlignedAssertionError {
        if (safeAlignedInt(address)) {
            return super.getAndSetInt(address, value);
        }
        throw new MisAlignedAssertionError();
    }
}
