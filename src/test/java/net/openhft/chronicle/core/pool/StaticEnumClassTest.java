/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.pool;

import net.openhft.chronicle.core.CoreTestCommon;
import net.openhft.chronicle.core.Maths;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class StaticEnumClassTest extends CoreTestCommon {

    @Test
    void testInitialSize() throws IllegalArgumentException {
        EnumCache<Ecn> ecnEnumCache = EnumCache.of(Ecn.class);
        assertEquals(32, Maths.nextPower2(ecnEnumCache.size(), 1));
    }

    @Test
    void valueOfReturnsKnownConstant() {
        EnumCache<TimeUnit> cache = EnumCache.of(TimeUnit.class);
        assertTrue(cache instanceof StaticEnumClass);
        assertSame(TimeUnit.HOURS, cache.valueOf("HOURS"));
        assertSame(TimeUnit.HOURS, cache.get("HOURS"));
    }

    @Test
    void valueOfNullOrEmptyReturnsNull() {
        EnumCache<TimeUnit> cache = EnumCache.of(TimeUnit.class);
        assertNull(cache.valueOf(null));
        assertNull(cache.valueOf(""));
        assertNull(cache.get(""));
        assertNull(cache.get(null));
    }

    @Test
    void valueOfUnknownNameThrows() {
        EnumCache<TimeUnit> cache = EnumCache.of(TimeUnit.class);
        assertThrows(IllegalArgumentException.class, () -> cache.valueOf("BOGUS"));
        assertThrows(IllegalArgumentException.class, () -> cache.get("BOGUS"));
        assertThrows(IllegalArgumentException.class, () -> cache.valueOf(" "));
    }

    @Test
    void valueOfIsCaseSensitive() {
        EnumCache<TimeUnit> cache = EnumCache.of(TimeUnit.class);
        assertThrows(IllegalArgumentException.class, () -> cache.valueOf("hours"));
        assertThrows(IllegalArgumentException.class, () -> cache.valueOf(" HOURS "));
    }
}
