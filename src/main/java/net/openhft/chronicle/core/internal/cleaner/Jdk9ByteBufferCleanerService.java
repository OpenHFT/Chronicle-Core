/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.cleaner;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.UnsafeMemory;
import net.openhft.chronicle.core.annotation.TargetMajorVersion;
import net.openhft.chronicle.core.cleaner.spi.ByteBufferCleanerService;
import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import net.openhft.chronicle.core.spi.OffHeapMemoryProviderBootstrap;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;

@TargetMajorVersion(majorVersion = 9, includeNewer = true)
public final class Jdk9ByteBufferCleanerService implements ByteBufferCleanerService {

    private static final boolean UNSAFE_CLEANER_DENIED = probeUnsafeCleanerDenied();
    private static final MethodHandle INVOKE_CLEANER_METHOD = getInvokeCleanerMethod();
    private static final ByteBufferCleanerService REFLECTION_FALLBACK = UNSAFE_CLEANER_DENIED
            ? new ReflectionBasedByteBufferCleanerService()
            : null;
    private static final ByteBufferCleanerService GC_MANAGED_CLEANER = new GcManagedByteBufferCleanerService();

    private static final class ProbeHolder {
        @SuppressWarnings("unused")
        int probeField;
    }

    @SuppressWarnings("deprecation")
    private static boolean probeUnsafeCleanerDenied() {
        try {
            Field probeField = ProbeHolder.class.getDeclaredField("probeField");
            UnsafeMemory.UNSAFE.objectFieldOffset(probeField);
            return false;
        } catch (UnsupportedOperationException denied) {
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * @return {@code true} when {@code sun.misc.Unsafe} memory access (including {@code invokeCleaner}) is denied.
     */
    public static boolean isUnsafeCleanerDenied() {
        return UNSAFE_CLEANER_DENIED;
    }

    private static MethodHandle getInvokeCleanerMethod() {
        if (!Jvm.isJava9Plus() || UNSAFE_CLEANER_DENIED) {
            return null;
        }
        // Access invokeCleaner() reflectively to support compilation with JDK 8
        MethodType signature = MethodType.methodType(void.class, ByteBuffer.class);
        try {
            return MethodHandles.publicLookup().findVirtual(UnsafeMemory.UNSAFE.getClass(), "invokeCleaner", signature);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * Returns a safe fallback cleaner for GC-managed direct {@link ByteBuffer}s when
     * {@code Unsafe.invokeCleaner} is denied and reflective cleaner access is unavailable.
     */
    public static ByteBufferCleanerService gcManagedCleaner() {
        return GC_MANAGED_CLEANER;
    }

    @Override
    public void clean(final ByteBuffer buffer) {
        if (UNSAFE_CLEANER_DENIED) {
            if (buffer == null) {
                throw new NullPointerException("buffer");
            }
            if (!buffer.isDirect()) {
                throw new IllegalArgumentException("buffer is not direct");
            }
            OffHeapMemoryProvider provider = OffHeapMemoryProviderBootstrap.activeProvider();
            if (provider != null && provider.cleanDirectBuffer(buffer)) {
                return;
            }
            if (REFLECTION_FALLBACK != null && REFLECTION_FALLBACK.impact() != Impact.UNAVAILABLE) {
                REFLECTION_FALLBACK.clean(buffer);
            }
            return;
        }
        try {
            INVOKE_CLEANER_METHOD.invokeExact(UnsafeMemory.UNSAFE, buffer);
        } catch (Throwable throwable) {
            throw Jvm.rethrow(throwable);
        }
    }

    @Override
    public Impact impact() {
        if (UNSAFE_CLEANER_DENIED) {
            return REFLECTION_FALLBACK != null && REFLECTION_FALLBACK.impact() != Impact.UNAVAILABLE
                    ? Impact.SOME_IMPACT
                    : Impact.UNAVAILABLE;
        }
        // invokeExact() on `static final` method handle is inlined to vanilla method call
        return Impact.NO_IMPACT;
    }

    private static final class GcManagedByteBufferCleanerService implements ByteBufferCleanerService {
        @Override
        public Impact impact() {
            return Impact.SOME_IMPACT;
        }

        @Override
        public void clean(final ByteBuffer buffer) {
            if (buffer == null) {
                throw new NullPointerException("buffer");
            }
            if (!buffer.isDirect()) {
                throw new IllegalArgumentException("buffer is not direct");
            }
            OffHeapMemoryProvider provider = OffHeapMemoryProviderBootstrap.activeProvider();
            if (provider != null) {
                provider.cleanDirectBuffer(buffer);
            }
        }
    }
}
