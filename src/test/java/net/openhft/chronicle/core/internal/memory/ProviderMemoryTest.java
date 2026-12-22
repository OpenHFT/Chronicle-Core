/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.memory;

import net.openhft.chronicle.core.spi.OffHeapMemoryProvider;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProviderMemoryTest {

    private final Map<Long, Integer> ints = new HashMap<>();

    private final ProviderMemory memory = new ProviderMemory((OffHeapMemoryProvider) Proxy.newProxyInstance(
            OffHeapMemoryProvider.class.getClassLoader(),
            new Class<?>[]{OffHeapMemoryProvider.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "compareAndSwapInt":
                        return ints.replace((Long) args[0], (Integer) args[1], (Integer) args[2]);
                    case "readVolatileInt":
                        return ints.get((Long) args[0]);
                    default:
                        throw new UnsupportedOperationException(method.toString());
                }
            }));

    @Test
    void testAndSetIntUsesTheAddressAndOnlyReportsTheOffset() {
        long base = 1024;
        long offset = 16;
        ints.put(base + offset, 7);
        ints.put(base + 2 * offset, 7);

        memory.testAndSetInt(base + offset, offset, 7, 9);

        assertEquals(9, ints.get(base + offset));
        assertEquals(7, ints.get(base + 2 * offset));
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> memory.testAndSetInt(base + offset, offset, 7, 10));
        assertEquals("Cannot change at 16 expected 7 was 9", e.getMessage());
    }

    @Test
    void onlyNaturallyAlignedAddressesAreSafeForAtomics() {
        for (int i = 0; i < 16; i++) {
            assertEquals(i % 4 == 0, memory.safeAlignedInt(1024 + i), "int " + i);
            assertEquals(i % 8 == 0, memory.safeAlignedLong(1024 + i), "long " + i);
        }
    }
}
