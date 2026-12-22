/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.util;

import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import net.openhft.chronicle.core.spi.OffHeapMemoryProviderBootstrap;
import sun.nio.ch.DirectBuffer;

import java.nio.ByteBuffer;

import static net.openhft.chronicle.core.util.ObjectUtils.requireNonNull;

/**
 * This utility class provides centralized access to the
 * internal class sun.nio.ch.DirectBuffer in order to reduce
 * compile time warnings.
 */
public final class DirectBufferUtil {

    // Suppresses default constructor, ensuring non-instantiability.
    private DirectBufferUtil() {
    }

    /**
     * Returns the class of sun.nio.ch.DirectBuffer.
     *
     * @return the class of sun.nio.ch.DirectBuffer
     */
    public static Class<?> directBufferClass() {
        return sun.nio.ch.DirectBuffer.class;
    }

    /**
     * Cleans the provided {@code buffer} if and only if it is an
     * instance of sun.nio.ch.DirectBuffer
     *
     * @param buffer to clean
     * @throws NullPointerException if the provided {@code buffer } is {@code null}
     */
    public static void cleanIfInstanceOfDirectBuffer(final ByteBuffer buffer) {
        requireNonNull(buffer);
        OffHeapMemoryProvider provider = OffHeapMemoryProviderBootstrap.activeProvider();
        if (provider != null && buffer.isDirect() && provider.cleanDirectBuffer(buffer)) {
            return;
        }
        if (buffer instanceof DirectBuffer) {
            ((DirectBuffer) buffer).cleaner().clean();
        }
    }

    /**
     * Returns the address of the provided {@code buffer} if and only if it is an
     * instance of sun.nio.ch.DirectBuffer, otherwise throws an exception.
     *
     * @param buffer to clean
     * @throws NullPointerException if the provided {@code buffer } is {@code null}
     * @throws ClassCastException   if the provided {@code buffer } is not an instance of sun.nio.ch.DirectBuffer
     */
    public static long addressOrThrow(final ByteBuffer buffer) {
        requireNonNull(buffer);
        OffHeapMemoryProvider provider = OffHeapMemoryProviderBootstrap.activeProvider();
        if (provider != null) {
            if (!buffer.isDirect()) {
                throw new ClassCastException("ByteBuffer is not direct: " + buffer.getClass().getName());
            }
            return provider.directBufferAddress(buffer);
        }
        try {
            return ((DirectBuffer) buffer).address();
        } catch (IllegalAccessError e) {
            if (OffHeapMemoryProviderBootstrap.isUnsafeMemoryAccessDenied() && buffer.isDirect()) {
                throw new IllegalStateException(
                        "sun.misc.Unsafe / DirectBuffer access is denied and no OffHeapMemoryProvider is installed", e);
            }
            throw new ClassCastException(e.toString());
        }
    }
}
