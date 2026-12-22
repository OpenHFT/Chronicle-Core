/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import org.junit.jupiter.api.Test;

import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Map.Entry;

import static org.junit.jupiter.api.Assertions.*;

class WeakIdentityEntrySetTest {
    private final WeakIdentityHashMap<String, String> map = new WeakIdentityHashMap<>();
    private final String key = new String("key");
    private final String value = new String("value");

    @Test
    void containsTheReturnedEntryWhileItsMappingMatches() {
        map.put(key, value);
        Entry<String, String> entry = map.entrySet().iterator().next();
        assertTrue(map.entrySet().contains(entry));
        map.put(key, "replaced");
        assertFalse(map.entrySet().contains(entry));
    }

    @Test
    void anEqualDistinctKeyCannotMatchAnEntry() {
        map.put(key, value);
        assertFalse(map.entrySet().contains(new SimpleImmutableEntry<>(new String(key), value)));
    }

    @Test
    void anEqualDistinctKeyCannotRemoveAnEntry() {
        map.put(key, value);
        assertFalse(map.entrySet().remove(new SimpleImmutableEntry<>(new String(key), value)));
        assertSame(value, map.get(key));
    }

    @Test
    void valuesKeepEqualityAndRemovalChecksTheCurrentMapping() {
        map.put(key, value);
        Entry<String, String> equalValue = new SimpleImmutableEntry<>(key, new String(value));
        assertTrue(map.entrySet().contains(equalValue));
        assertFalse(map.entrySet().remove(new SimpleImmutableEntry<>(key, null)));
        assertTrue(map.entrySet().remove(equalValue));
        assertFalse(map.entrySet().contains(equalValue));
    }
}
