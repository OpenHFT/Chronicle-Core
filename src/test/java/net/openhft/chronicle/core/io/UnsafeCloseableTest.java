/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.io;

import net.openhft.chronicle.core.OS;
import net.openhft.chronicle.core.UnsafeMemory;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class UnsafeCloseableTest {

    private final UnsafeCloseable uc;

    public UnsafeCloseableTest() {
        uc = new UnsafeCloseable() {
        };
        uc.close();
    }

    @Test
    void testGetLong() {
        try {
            uc.getLong();
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testSetLong() {
        try {
            uc.setLong(0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testGetVolatileLong() {
        assertEquals(128, uc.getVolatileLong(128));
    }

    @Test
    void testSetVolatileLong() {
        try {
            uc.setVolatileLong(0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testTestGetVolatileLong() {
        try {
            uc.getVolatileLong();
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testSetOrderedLong() {
        try {
            uc.setOrderedLong(0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testAddLong() {
        try {
            uc.addLong(0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testAddAtomicLong() {
        try {
            uc.addAtomicLong(0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testCompareAndSwapLong() {
        try {
            uc.compareAndSwapLong(0, 0);
            fail();
        } catch (IllegalStateException ise) {
            // expected.
        }
    }

    @Test
    void testLiveOffHeapOperationsAndClose() {
        final long addr = OS.memory().allocate(8);
        try {
            UnsafeCloseable live = new UnsafeCloseable() {
                {
                    address(addr);
                }
            };
            live.setLong(10L);
            assertEquals(10L, live.getLong());
            live.setVolatileLong(25L);
            assertEquals(25L, live.getVolatileLong());
            assertEquals(25L, live.getVolatileLong(-1L));
            live.setOrderedLong(40L);
            assertEquals(40L, live.getVolatileLong());
            assertEquals(47L, live.addLong(7L));
            assertEquals(50L, live.addAtomicLong(3L));
            assertTrue(live.compareAndSwapLong(50L, 99L));
            assertFalse(live.compareAndSwapLong(50L, 100L));
            assertEquals(99L, live.getVolatileLong());

            live.close();
            assertEquals(-1L, live.getVolatileLong(-1L));
            assertThrows(ClosedIllegalStateException.class, () -> live.compareAndSwapLong(99L, 100L));
        } finally {
            OS.memory().freeMemory(addr, 8);
        }
    }

    @Test
    void testUnattachedOpenThrowsNpeAndSubclassProtectedFields() {
        final long addr = OS.memory().allocate(8);
        try {
            class SubCloseable extends UnsafeCloseable {
                void bind(long a) {
                    address(a);
                }

                long rawAddress() {
                    return this.address;
                }

                Object rawUnsafe() {
                    return this.unsafe;
                }
            }
            SubCloseable sub = new SubCloseable();
            assertThrows(NullPointerException.class, sub::getLong);
            assertNull(sub.rawUnsafe());

            sub.bind(addr);
            assertEquals(addr, sub.rawAddress());
            assertSame(UnsafeMemory.UNSAFE, sub.rawUnsafe());
            sub.setLong(7L);
            assertEquals(7L, sub.getLong());

            sub.close();
            assertNull(sub.rawUnsafe());
            assertThrows(ClosedIllegalStateException.class, sub::getLong);
        } finally {
            OS.memory().freeMemory(addr, 8);
        }
    }

    @Test
    void testMultiThreadedContentionAndUpdatedReturnSemantics() throws Exception {
        final long addr = OS.memory().allocate(8);
        OS.memory().writeVolatileLong(addr, 0L);
        try {
            UnsafeCloseable shared = new UnsafeCloseable() {
                {
                    address(addr);
                }
            };
            final int threads = 8;
            final int iters = 2_000;
            final Set<Long> observedAdds = ConcurrentHashMap.newKeySet();
            final CyclicBarrier start = new CyclicBarrier(threads);
            final List<Thread> workers = new ArrayList<>();
            final AtomicReference<Throwable> error = new AtomicReference<>();

            for (int t = 0; t < threads; t++) {
                Thread worker = new Thread(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < iters; i++) {
                            long updated = shared.addLong(1L);
                            assertTrue(observedAdds.add(updated),
                                    "Duplicate updated value from addLong: " + updated);
                        }
                    } catch (Throwable ex) {
                        error.compareAndSet(null, ex);
                    }
                });
                workers.add(worker);
                worker.start();
            }
            for (Thread worker : workers) {
                worker.join(10_000L);
            }
            assertNull(error.get(), () -> "Contention failure: " + error.get());
            long expectedTotal = (long) threads * iters;
            assertEquals(expectedTotal, shared.getVolatileLong());
            assertEquals(expectedTotal, observedAdds.size());
            assertTrue(observedAdds.contains(1L));
            assertTrue(observedAdds.contains(expectedTotal));

            final CyclicBarrier casStart = new CyclicBarrier(threads);
            workers.clear();
            for (int t = 0; t < threads; t++) {
                Thread worker = new Thread(() -> {
                    try {
                        casStart.await();
                        for (int i = 0; i < iters; i++) {
                            long cur;
                            do {
                                cur = shared.getVolatileLong();
                            } while (!shared.compareAndSwapLong(cur, cur + 1L));
                        }
                    } catch (Throwable ex) {
                        error.compareAndSet(null, ex);
                    }
                });
                workers.add(worker);
                worker.start();
            }
            for (Thread worker : workers) {
                worker.join(10_000L);
            }
            assertNull(error.get(), () -> "CAS contention failure: " + error.get());
            assertEquals(expectedTotal * 2, shared.getVolatileLong());
            shared.close();
        } finally {
            OS.memory().freeMemory(addr, 8);
        }
    }

    @Test
    void testVanillaReferenceCountedFieldUpdaterLifecycle() {
        java.util.concurrent.atomic.AtomicInteger released = new java.util.concurrent.atomic.AtomicInteger();
        VanillaReferenceCounted rc = new VanillaReferenceCounted(released::incrementAndGet, Object.class);
        ReferenceOwner extra = ReferenceOwner.temporary("extra");
        rc.reserve(extra);
        assertEquals(2, rc.refCount());
        rc.release(extra);
        assertEquals(1, rc.refCount());
        rc.release(ReferenceOwner.INIT);
        assertEquals(0, rc.refCount());
        assertEquals(1, released.get());
    }
}
