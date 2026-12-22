/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.spi;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Provider-neutral SPI for off-heap memory allocation, atomic/ordered access,
 * primitive-array fast paths, file mapping, mapped-region synchronization, and
 * direct {@link ByteBuffer} base-address resolution when {@code sun.misc.Unsafe}
 * memory access is denied or an alternative native memory backend is explicitly selected.
 * <p>
 * Compiled strictly to Java 8 bytecode with zero Foreign Function &amp; Memory API references.
 * Implementations are discovered via {@link java.util.ServiceLoader}.
 */
public interface OffHeapMemoryProvider {

    /**
     * SPI contract version checked at bootstrap before activating a provider.
     */
    int SPI_API_VERSION = 1;

    /**
     * @return the SPI contract version implemented by this provider.
     */
    int apiVersion();

    /**
     * @return human-readable provider identifier (for provenance and diagnostics).
     */
    String providerId();

    /**
     * @return minimum Java major version required by this provider (e.g. {@code 25}).
     */
    int minimumJavaMajorVersion();

    long allocate(long capacity);

    /**
     * Releases a provider-owned off-heap allocation at {@code address}.
     *
     * @param address base address previously returned by {@link #allocate(long)}.
     * @param size    requested size in bytes (informational).
     * @return {@code true} if and only if a live provider-owned allocation was removed and freed.
     */
    boolean freeMemory(long address, long size);

    void setMemory(long address, long size, byte b);

    void copyMemory(long fromAddress, long toAddress, long length);

    void copyFromByteArray(byte[] src, int offset, long toAddress, int length);

    void copyToByteArray(long fromAddress, byte[] dst, int offset, int length);

    boolean copyFromPrimitiveArray(Object srcArray, long srcByteOffset, long toAddress, long byteLength);

    boolean copyToPrimitiveArray(long fromAddress, Object dstArray, long dstByteOffset, long byteLength);

    byte readByte(long address);

    void writeByte(long address, byte b);

    short readShort(long address);

    void writeShort(long address, short s);

    int readInt(long address);

    void writeInt(long address, int i);

    long readLong(long address);

    void writeLong(long address, long l);

    float readFloat(long address);

    void writeFloat(long address, float f);

    double readDouble(long address);

    void writeDouble(long address, double d);

    byte readVolatileByte(long address);

    void writeVolatileByte(long address, byte b);

    short readVolatileShort(long address);

    void writeVolatileShort(long address, short s);

    int readVolatileInt(long address);

    void writeVolatileInt(long address, int i);

    void writeOrderedInt(long address, int i);

    boolean compareAndSwapInt(long address, int expected, int value);

    int getAndAddInt(long address, int increment);

    int getAndSetInt(long address, int value);

    long readVolatileLong(long address);

    void writeVolatileLong(long address, long l);

    void writeOrderedLong(long address, long l);

    boolean compareAndSwapLong(long address, long expected, long value);

    long getAndAddLong(long address, long increment);

    float readVolatileFloat(long address);

    void writeVolatileFloat(long address, float f);

    double readVolatileDouble(long address);

    void writeVolatileDouble(long address, double d);

    byte readVolatileByte(byte[] bytes, int index);

    void writeVolatileByte(byte[] bytes, int index, byte b);

    int readVolatileInt(byte[] bytes, int byteOffset);

    void writeVolatileInt(byte[] bytes, int byteOffset, int v);

    void writeOrderedInt(byte[] bytes, int byteOffset, int v);

    boolean compareAndSwapInt(byte[] bytes, int byteOffset, int expected, int value);

    int getAndAddInt(byte[] bytes, int byteOffset, int delta);

    long readVolatileLong(byte[] bytes, int byteOffset);

    void writeVolatileLong(byte[] bytes, int byteOffset, long v);

    void writeOrderedLong(byte[] bytes, int byteOffset, long v);

    boolean compareAndSwapLong(byte[] bytes, int byteOffset, long expected, long value);

    long getAndAddLong(byte[] bytes, int byteOffset, long delta);

    byte readArrayByte(Object array, long byteOffset);

    void writeArrayByte(Object array, long byteOffset, byte v);

    short readArrayShort(Object array, long byteOffset);

    void writeArrayShort(Object array, long byteOffset, short v);

    int readArrayInt(Object array, long byteOffset);

    void writeArrayInt(Object array, long byteOffset, int v);

    long readArrayLong(Object array, long byteOffset);

    void writeArrayLong(Object array, long byteOffset, long v);

    float readArrayFloat(Object array, long byteOffset);

    void writeArrayFloat(Object array, long byteOffset, float v);

    double readArrayDouble(Object array, long byteOffset);

    void writeArrayDouble(Object array, long byteOffset, double v);

    /**
     * Maps {@code [start, start + size)} of {@code fileChannel} and retains ownership of the live mapping.
     * <p>
     * A {@link FileChannel.MapMode#READ_ONLY} region may go past the end of the file, where the platform allows it, so
     * that a reader sees data that another process adds later. It must not extend the file, even when the channel is
     * writable. This is what {@code OS.map} does without a provider.
     */
    long map(FileChannel fileChannel, FileChannel.MapMode mode, long start, long size) throws IOException;

    /**
     * Unmaps a region previously mapped via {@link #map(FileChannel, FileChannel.MapMode, long, long)}.
     *
     * @return {@code true} if and only if a live provider-owned mapping at {@code address} was removed and closed.
     */
    boolean unmap(long address, long size) throws IOException;

    /**
     * Flushes dirty pages of a provider-owned mapped region covering {@code [address, address + length)}.
     *
     * @return {@code true} if {@code address} belongs to a live provider-owned mapping (and was flushed if writable);
     *         {@code false} if {@code address} is not owned by this provider.
     */
    boolean syncMappedMemory(long address, long length);

    /**
     * Resolves the index-0 native base address of a direct {@link ByteBuffer} without taking ownership of its lifetime.
     */
    long directBufferAddress(ByteBuffer buffer);

    /**
     * Attempts to clean a direct {@link ByteBuffer} if supported by this provider.
     *
     * @return {@code true} if handled by the provider; {@code false} to use standard cleaner fallbacks.
     */
    boolean cleanDirectBuffer(ByteBuffer buffer);

    /**
     * @return count of currently live raw off-heap allocations owned by this provider.
     */
    int activeAllocationCount();

    /**
     * @return count of currently live mapped file regions owned by this provider.
     */
    int activeMappingCount();
}
