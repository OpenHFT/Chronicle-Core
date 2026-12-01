/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import org.jetbrains.annotations.NotNull;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A map with weak keys compared by identity. For a live key, entry-set membership
 * and removal require the same key object and an equal value.
 */
public class WeakIdentityHashMap<K, V> extends AbstractMap<K, V> {
    private final Map<WeakKey<K>, V> map;
    private final transient ReferenceQueue<K> queue = new ReferenceQueue<>();

    /**
     * Constructs a new, empty identity hash map with a default initial
     * size (16).
     */
    public WeakIdentityHashMap() {
        map = new ConcurrentHashMap<>(16);
    }

    private Map<WeakKey<K>, V> getMap() {
        for (Reference<? extends K> ref; (ref = this.queue.poll()) != null; ) {
            map.remove(ref);
        }
        return map;
    }

    @Override
    public boolean isEmpty() {
        return getMap().isEmpty();
    }

    @Override
    public boolean containsKey(Object key) {
        return getMap().containsKey(new WeakKey<>(key, null));
    }

    @Override
    public V get(Object key) {
        return getMap().get(new WeakKey<>(key, null));
    }

    @Override
    public V put(K key, V value) {
        return getMap().put(new WeakKey<>(key, queue), value);
    }

    @Override
    public V remove(Object key) {
        return getMap().remove(new WeakKey<>(key, null));
    }

    @NotNull
    @Override
    public Set<K> keySet() {
        return new AbstractSet<K>() {
            @NotNull
            @Override
            public Iterator<K> iterator() {
                return new Iterator<K>() {
                    private K next;
                    private WeakKey<K> pending;
                    private WeakKey<K> lastReturned;
                    final Iterator<WeakKey<K>> iterator = getMap().keySet().iterator();

                    @Override
                    public void remove() {
                        if (lastReturned == null)
                            throw new IllegalStateException();
                        getMap().remove(lastReturned);
                        lastReturned = null;
                    }

                    @Override
                    public boolean hasNext() {
                        if (next != null)
                            return true;
                        while (iterator.hasNext()) {
                            pending = iterator.next();
                            if ((next = pending.get()) != null) {
                                return true;
                            }
                        }
                        return false;
                    }

                    @Override
                    public K next() {
                        if (next == null && !hasNext()) {
                            throw new NoSuchElementException();
                        }
                        K ret = next;
                        lastReturned = pending;
                        pending = null;
                        next = null;
                        return ret;
                    }
                };
            }

            @Override
            public boolean contains(Object key) {
                return containsKey(key);
            }

            @Override
            public boolean remove(Object key) {
                return WeakIdentityHashMap.this.remove(key) != null;
            }

            @Override
            public int size() {
                return getMap().keySet().size();
            }
        };
    }

    @NotNull
    @Override
    public Set<Entry<K, V>> entrySet() {
        return new AbstractSet<Entry<K, V>>() {
            @NotNull
            @Override
            public Iterator<Entry<K, V>> iterator() {
                final Iterator<Entry<WeakKey<K>, V>> iterator = getMap().entrySet().iterator();
                return new Iterator<Entry<K, V>>() {
                    @Override
                    public boolean hasNext() {
                        return iterator.hasNext();
                    }

                    @Override
                    public void remove() {
                        iterator.remove();
                    }

                    @Override
                    public Entry<K, V> next() {
                        return new Entry<K, V>() {
                            final Entry<WeakKey<K>, V> entry = iterator.next();
                            V currentValue = entry.getValue();

                            @Override
                            public K getKey() {
                                return entry.getKey().get();
                            }

                            @Override
                            public V getValue() {
                                return currentValue;
                            }

                            @Override
                            public V setValue(V value) {
                                // A removed mapping must stay removed, even while its entry is held.
                                getMap().replace(entry.getKey(), value);
                                V previous = currentValue;
                                currentValue = value;
                                return previous;
                            }
                        };
                    }
                };
            }

            @Override
            public boolean contains(Object candidate) {
                if (!(candidate instanceof Entry))
                    return false;
                Entry<?, ?> entry = (Entry<?, ?>) candidate;
                Object key = entry.getKey();
                if (key == null)
                    return super.contains(candidate);
                V current = getMap().get(new WeakKey<>(key, null));
                return current != null && Objects.equals(entry.getValue(), current);
            }

            @Override
            public boolean remove(Object candidate) {
                if (!(candidate instanceof Entry))
                    return false;
                Entry<?, ?> entry = (Entry<?, ?>) candidate;
                Object key = entry.getKey();
                if (key == null)
                    return super.remove(candidate);
                return getMap().remove(new WeakKey<>(key, null), entry.getValue());
            }

            @Override
            public int size() {
                return getMap().entrySet().size();
            }
        };
    }

    private static final class WeakKey<K> extends WeakReference<K> {
        private final int hash;

        WeakKey(K key, ReferenceQueue<K> q) {
            super(key, q);
            hash = System.identityHashCode(key);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            } else if (o instanceof WeakKey) {
                return super.get() == ((WeakKey<?>) o).get();
            } else {
                return false;
            }
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }
}
