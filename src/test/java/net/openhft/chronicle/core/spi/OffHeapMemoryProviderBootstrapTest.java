/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.spi;

import net.openhft.chronicle.core.OS;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OffHeapMemoryProviderBootstrapTest {

    public static class StubProvider implements OffHeapMemoryProvider {
        @Override public int apiVersion() { return SPI_API_VERSION; }
        @Override public String providerId() { return "test:stub-provider:1.0"; }
        @Override public int minimumJavaMajorVersion() { return 25; }
        @Override public long allocate(long capacity) { return 0; }
        @Override public boolean freeMemory(long address, long size) { return false; }
        @Override public void setMemory(long address, long size, byte b) { }
        @Override public void copyMemory(long fromAddress, long toAddress, long length) { }
        @Override public void copyFromByteArray(byte[] src, int offset, long toAddress, int length) { }
        @Override public void copyToByteArray(long fromAddress, byte[] dst, int offset, int length) { }
        @Override public boolean copyFromPrimitiveArray(Object srcArray, long srcByteOffset, long toAddress, long byteLength) { return false; }
        @Override public boolean copyToPrimitiveArray(long fromAddress, Object dstArray, long dstByteOffset, long byteLength) { return false; }
        @Override public byte readByte(long address) { return 0; }
        @Override public void writeByte(long address, byte b) { }
        @Override public short readShort(long address) { return 0; }
        @Override public void writeShort(long address, short s) { }
        @Override public int readInt(long address) { return 0; }
        @Override public void writeInt(long address, int i) { }
        @Override public long readLong(long address) { return 0; }
        @Override public void writeLong(long address, long l) { }
        @Override public float readFloat(long address) { return 0; }
        @Override public void writeFloat(long address, float f) { }
        @Override public double readDouble(long address) { return 0; }
        @Override public void writeDouble(long address, double d) { }
        @Override public byte readVolatileByte(long address) { return 0; }
        @Override public void writeVolatileByte(long address, byte b) { }
        @Override public short readVolatileShort(long address) { return 0; }
        @Override public void writeVolatileShort(long address, short s) { }
        @Override public int readVolatileInt(long address) { return 0; }
        @Override public void writeVolatileInt(long address, int i) { }
        @Override public void writeOrderedInt(long address, int i) { }
        @Override public boolean compareAndSwapInt(long address, int expected, int value) { return false; }
        @Override public int getAndAddInt(long address, int increment) { return 0; }
        @Override public int getAndSetInt(long address, int value) { return 0; }
        @Override public long readVolatileLong(long address) { return 0; }
        @Override public void writeVolatileLong(long address, long l) { }
        @Override public void writeOrderedLong(long address, long l) { }
        @Override public boolean compareAndSwapLong(long address, long expected, long value) { return false; }
        @Override public long getAndAddLong(long address, long increment) { return 0; }
        @Override public float readVolatileFloat(long address) { return 0; }
        @Override public void writeVolatileFloat(long address, float f) { }
        @Override public double readVolatileDouble(long address) { return 0; }
        @Override public void writeVolatileDouble(long address, double d) { }
        @Override public byte readVolatileByte(byte[] bytes, int index) { return 0; }
        @Override public void writeVolatileByte(byte[] bytes, int index, byte b) { }
        @Override public int readVolatileInt(byte[] bytes, int byteOffset) { return 0; }
        @Override public void writeVolatileInt(byte[] bytes, int byteOffset, int v) { }
        @Override public void writeOrderedInt(byte[] bytes, int byteOffset, int v) { }
        @Override public boolean compareAndSwapInt(byte[] bytes, int byteOffset, int expected, int value) { return false; }
        @Override public int getAndAddInt(byte[] bytes, int byteOffset, int delta) { return 0; }
        @Override public long readVolatileLong(byte[] bytes, int byteOffset) { return 0; }
        @Override public void writeVolatileLong(byte[] bytes, int byteOffset, long v) { }
        @Override public void writeOrderedLong(byte[] bytes, int byteOffset, long v) { }
        @Override public boolean compareAndSwapLong(byte[] bytes, int byteOffset, long expected, long value) { return false; }
        @Override public long getAndAddLong(byte[] bytes, int byteOffset, long delta) { return 0; }
        @Override public byte readArrayByte(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayByte(Object array, long byteOffset, byte v) { }
        @Override public short readArrayShort(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayShort(Object array, long byteOffset, short v) { }
        @Override public int readArrayInt(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayInt(Object array, long byteOffset, int v) { }
        @Override public long readArrayLong(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayLong(Object array, long byteOffset, long v) { }
        @Override public float readArrayFloat(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayFloat(Object array, long byteOffset, float v) { }
        @Override public double readArrayDouble(Object array, long byteOffset) { return 0; }
        @Override public void writeArrayDouble(Object array, long byteOffset, double v) { }
        @Override public long map(FileChannel fileChannel, FileChannel.MapMode mode, long start, long size) throws IOException { return 0; }
        @Override public boolean unmap(long address, long size) throws IOException { return false; }
        @Override public boolean syncMappedMemory(long address, long length) { return false; }
        @Override public long directBufferAddress(ByteBuffer buffer) { return 0; }
        @Override public boolean cleanDirectBuffer(ByteBuffer buffer) { return false; }
        @Override public int activeAllocationCount() { return 0; }
        @Override public int activeMappingCount() { return 0; }
    }

    public static final class SecondStubProvider extends StubProvider {
        @Override
        public String providerId() {
            return "test:second-stub:1.0";
        }
    }

    public static final class IncompatibleApiProvider extends StubProvider {
        @Override
        public int apiVersion() {
            return 999;
        }
    }

    public static final class BrokenInitProvider extends StubProvider {
        public BrokenInitProvider() {
            throw new IllegalStateException("simulated provider init failure");
        }
    }

    private static URLClassLoader serviceLoaderWith(Path tempDir, String... implNames) throws IOException {
        Path svcFile = tempDir.resolve("META-INF/services/" + OffHeapMemoryProvider.class.getName());
        Files.createDirectories(svcFile.getParent());
        StringBuilder sb = new StringBuilder();
        for (String name : implNames) {
            sb.append(name).append('\n');
        }
        Files.write(svcFile, sb.toString().getBytes(StandardCharsets.UTF_8));
        return new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, OffHeapMemoryProviderBootstrapTest.class.getClassLoader());
    }

    @Test
    void spiDefinesExactlySeventyThreeMethods() {
        assertEquals(73, OffHeapMemoryProvider.class.getDeclaredMethods().length);
    }

    @Test
    void defaultAutoAndUnsafeModesRespectUnsafeAvailability() throws Exception {
        Path tmp = Files.createTempDirectory("core3-boot-allow-");
        try (URLClassLoader cl = serviceLoaderWith(tmp, StubProvider.class.getName())) {
            assertNull(OffHeapMemoryProviderBootstrap.resolveProvider("auto", false, 25, cl, null));
            assertNull(OffHeapMemoryProviderBootstrap.resolveProvider("auto", false, 21, cl, null));
            assertNull(OffHeapMemoryProviderBootstrap.resolveProvider("unsafe", false, 25, cl, null));
            assertThrows(IllegalStateException.class,
                    () -> OffHeapMemoryProviderBootstrap.resolveProvider("unsafe", true, 25, cl, null));
        } finally {
            Files.walk(tmp).sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
        }
    }

    @Test
    void explicitFfmOnOlderJdkAndMissingProviderFailFast() throws Exception {
        UnsupportedOperationException ex = assertThrows(
                UnsupportedOperationException.class,
                () -> OffHeapMemoryProviderBootstrap.resolveProvider("ffm", false, 21, getClass().getClassLoader(), null));
        assertTrue(ex.getMessage().contains("Java 25+"));

        Path tmp = Files.createTempDirectory("core3-boot-empty-");
        try (URLClassLoader emptyCl = new URLClassLoader(new URL[]{tmp.toUri().toURL()}, null)) {
            assertNull(OffHeapMemoryProviderBootstrap.resolveProvider("auto", true, 25, emptyCl, null));
            IllegalStateException missing = assertThrows(
                    IllegalStateException.class,
                    () -> OffHeapMemoryProviderBootstrap.resolveProvider("ffm", true, 25, emptyCl, null));
            assertTrue(missing.getMessage().contains("no OffHeapMemoryProvider"));
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Test
    void incompatibleDuplicateBrokenAndValidProvidersBehaveDeterministically() throws Exception {
        assertThrows(
                IllegalStateException.class,
                () -> OffHeapMemoryProviderBootstrap.resolveProvider(
                        IncompatibleApiProvider.class.getName(), true, 25, getClass().getClassLoader(), null));
        assertThrows(
                IllegalStateException.class,
                () -> OffHeapMemoryProviderBootstrap.resolveProvider(
                        BrokenInitProvider.class.getName(), true, 25, getClass().getClassLoader(), null));

        Path dupDir = Files.createTempDirectory("core3-boot-dup-");
        try (URLClassLoader dupCl = serviceLoaderWith(dupDir, StubProvider.class.getName(), SecondStubProvider.class.getName())) {
            IllegalStateException dup = assertThrows(
                    IllegalStateException.class,
                    () -> OffHeapMemoryProviderBootstrap.resolveProvider("auto", true, 25, dupCl, null));
            assertTrue(dup.getMessage().contains("Multiple OffHeapMemoryProvider"));
        } finally {
            Files.walk(dupDir).sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
        }

        Path okDir = Files.createTempDirectory("core3-boot-ok-");
        try (URLClassLoader cl = serviceLoaderWith(okDir, StubProvider.class.getName())) {
            OffHeapMemoryProvider autoSelected = OffHeapMemoryProviderBootstrap.resolveProvider("auto", true, 25, cl, null);
            assertNotNull(autoSelected);
            assertEquals("test:stub-provider:1.0", autoSelected.providerId());

            OffHeapMemoryProvider ffmSelected = OffHeapMemoryProviderBootstrap.resolveProvider("ffm", false, 25, cl, null);
            assertNotNull(ffmSelected);
            assertEquals("test:stub-provider:1.0", ffmSelected.providerId());
        } finally {
            Files.walk(okDir).sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
        }
        assertFalse(OS.syncMappedMemory(0L, 0L));
    }
}
