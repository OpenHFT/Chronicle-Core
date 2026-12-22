/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import java.util.Iterator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WeakIdentityMapViewsTest {
    private final WeakIdentityHashMap<Object, Integer> map = new WeakIdentityHashMap<>();

    @Test
    void repeatedLookaheadKeepsTheSameKey() {
        Object key = new Object();
        map.put(key, 1);
        Iterator<Object> keys = map.keySet().iterator();
        assertTrue(keys.hasNext());
        assertTrue(keys.hasNext());
        assertSame(key, keys.next());
        assertFalse(keys.hasNext());
    }

    @Test
    void removeAfterLookaheadRemovesTheLastReturnedKey() {
        Object a = new Object();
        Object b = new Object();
        map.put(a, 1);
        map.put(b, 2);
        Iterator<Object> keys = map.keySet().iterator();
        Object first = keys.next();
        assertTrue(keys.hasNext());
        keys.remove();
        assertThrows(IllegalStateException.class, keys::remove);
        assertEquals(1, map.size());
        assertNull(map.get(first));
        assertNotNull(map.get(keys.next()));
    }

    @Test
    void entryUpdatesAndReplaceAllWriteThrough() {
        Object key = new Object();
        map.put(key, 5);
        Map.Entry<Object, Integer> entry = map.entrySet().iterator().next();
        assertEquals(Integer.valueOf(5), entry.setValue(8));
        map.replaceAll((k, n) -> n + 1);
        assertEquals(Integer.valueOf(9), map.get(key));
    }

    @Test
    void equalButDistinctKeysStayDistinctInTheViews() {
        String key = new String("equal");
        String other = new String("equal");
        map.put(key, 1);
        assertNull(map.get(other));
        assertFalse(map.containsKey(other));
        assertFalse(map.keySet().contains(other));
        assertFalse(map.keySet().remove(other));
        assertTrue(map.containsKey(key));
    }
    @Test
    void detachedEntryRetainsItsValueWithoutRestoringAMapping() {
        Object key = new Object();
        map.put(key, 1);
        Map.Entry<Object, Integer> entry = map.entrySet().iterator().next();
        assertEquals(Integer.valueOf(1), map.remove(key));

        assertEquals(Integer.valueOf(1), entry.setValue(2));
        assertEquals(Integer.valueOf(2), entry.getValue());
        assertFalse(map.containsKey(key));
        assertEquals(0, map.size());
    }

    @Test
    void removingTheIdenticalKeyThroughTheViewRemovesItsMapping() {
        Object key = new Object();
        map.put(key, 1);
        assertTrue(map.keySet().remove(key));
        assertFalse(map.keySet().remove(key));
        assertEquals(0, map.size());
    }

}
