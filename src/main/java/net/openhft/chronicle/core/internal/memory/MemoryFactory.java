/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.UnsafeMemory;
import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import org.jetbrains.annotations.Nullable;

/**
 * Internal factory selecting the dedicated per-combination {@link UnsafeMemory} subclass once at
 * {@code UnsafeMemory.<clinit>} so hot paths carry zero runtime provider-routing branches.
 */
public final class MemoryFactory {

    private MemoryFactory() {
    }

    /**
     * Selects a dedicated internal {@link UnsafeMemory} subclass when an {@link OffHeapMemoryProvider}
     * is active or {@code sun.misc.Unsafe} memory access is denied, or returns {@code null} to let
     * {@code UnsafeMemory} use stock {@code UnsafeMemory}/{@code ARMMemory}.
     */
    @Nullable
    public static UnsafeMemory selectMemory(boolean isArm,
                                            boolean unsafeDenied,
                                            @Nullable OffHeapMemoryProvider provider) {
        if (provider != null) {
            return isArm ? new ARMProviderMemory(provider) : new ProviderMemory(provider);
        }
        if (unsafeDenied) {
            return new HeapOnlyMemory();
        }
        return null;
    }
}
