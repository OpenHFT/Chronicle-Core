/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.threads;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.io.Closeable;
import net.openhft.chronicle.core.util.ThrowingConsumer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static net.openhft.chronicle.core.Jvm.uncheckedCast;

/**
 * <h2>CleaningThreadLocal - a ThreadLocal that never leaks native resources</h2>
 *
 * <p>{@code CleaningThreadLocal} augments {@link ThreadLocal} with two additional
 * capabilities:</p>
 *
 * <ol>
 *   <li><b>In-thread cleanup for {@link CleaningThread}s.</b><br>
 *       A value attached to a {@code CleaningThread} is cleaned immediately
 *       (still on that same thread) when it is replaced or {@code remove()} is called.</li>
 *
 *   <li><b>Best-effort cleanup for <em>ordinary</em> threads.</b><br>
 *       Values produced by threads that are <em>not</em> instances of
 *       {@code CleaningThread} are registered globally. The static method
 *       {@link #cleanupNonCleaningThreads()} can be invoked-on a timer, in a
 *       background executor, or during JVM shutdown-to free resources that
 *       belong to threads which have already terminated.</li>
 * </ol>
 *
 * <p>This class is typically used for off-heap buffers, direct I/O handles,
 * {@link java.io.Closeable Closeable}s, or any resource that must be released
 * deterministically even when user code forgets to call {@code close()}.</p>
 *
 * <h3>Controlling orphan tracking</h3>
 *
 * <p>Orphan tracking can be toggled in two mutually-aware ways (highest
 * precedence first):</p>
 *
 * <ol>
 *   <li><b>System property</b><br>
 *       Setting <code>-Ddisable.ctl.orphan.tracking</code>
 *       <strong>globally disables</strong> orphan tracking for every
 *       {@code CleaningThreadLocal} in the JVM, regardless of assertions or
 *       constructor flags.  This is the easiest "set-and-forget" option for
 *       ultra-low-latency production deployments.</li>
 *
 *   <li><b>JVM assertions</b><br>
 *       When above mechanisms is not used, orphan tracking is
 *       enabled <em>only</em> when assertions are turned on ( {@code -ea} ).
 *       This keeps the production fast path allocation-free by default.</li>
 * </ol>
 *
 * <p>Summary of common launch options:</p>
 *
 * <pre>
 *   # production, no tracking
 *   java -Ddisable.ctl.orphan.tracking  ...
 *
 *   # production, tracking ON for diagnostics
 *   java -ea:net.openhft.chronicle.core.threads.CleaningThreadLocal -cp ...
 *
 *   # tests: assertions on, but tracking OFF for this one class
 *   java -ea -da:net.openhft.chronicle.core.threads.CleaningThreadLocal ...
 * </pre>
 *
 * @param <T> the type stored in the thread-local variable
 * @see CleaningThread
 * @see #cleanupNonCleaningThreads()
 */

public class CleaningThreadLocal<T> extends ThreadLocal<T> {
    private static final boolean ASSERTIONS_ENABLED = CleaningThreadLocal.class.desiredAssertionStatus();
    private static final boolean DISABLE_CTL_ORPHAN_TRACKING =
            Jvm.getBoolean("disable.ctl.orphan.tracking");
    /**
     * All {@code CleaningThreadLocal} instances that may currently hold orphan values.
     * Guarded by the set's intrinsic monitor; contention is minimal because items are
     * added only at construction time and removed when empty.
     */
    private static final Set<CleaningThreadLocal<?>> cleaningThreadLocals =
            Collections.synchronizedSet(new LinkedHashSet<>());

    /**
     * Factory for the initial value. Never returns {@code null}.
     */
    @NotNull
    private final Supplier<T> supplier;

    /**
     * Optional transformation applied by {@link #get()}.  A common use-case is
     * {@code ByteBuffer::duplicate} to hide internal position/limit mutations
     * from callers.
     */
    @NotNull
    private final Function<T, T> getWrapper;

    /**
     * Action that releases or closes the resource.
     */
    @NotNull
    private final ThrowingConsumer<T, Exception> cleanup;
    /**
     * {@code true} when we should record values belonging to non-CleaningThreads
     * so they can be cleaned up later.
     */
    private final boolean trackNonCleaningThreads;
    /**
     * Map &lt;Thread,value&gt; that holds the latest resource produced by each
     * <em>non-CleaningThread</em>.  Only initialised when tracking is enabled
     * to keep the memory overhead tiny in the common case.
     *
     * <p>Guarded by {@link #cleaningThreadLocals}.
     */
    private Map<Thread, Object> nonCleaningThreadValues;

    private CleaningThreadLocal(Supplier<T> supplier,
                                ThrowingConsumer<T, Exception> cleanup) {
        this(supplier, cleanup, UnaryOperator.identity());
    }

    private CleaningThreadLocal(Supplier<T> supplier,
                                ThrowingConsumer<T, Exception> cleanup,
                                UnaryOperator<T> getWrapper) {
        this(supplier, cleanup, getWrapper, null);
    }

    /**
     * Package-private constructor that allows unit tests (or power users) to
     * force orphan-tracking on or off regardless of the JVM's assertion flags.
     *
     * @param overrideTrackNonCleaningThreads {@code Boolean.TRUE} to force
     *                                        orphan-tracking ON, {@code Boolean.FALSE} to force it OFF,
     *                                        or {@code null} to accept the default "track only when -ea".
     */
    CleaningThreadLocal(Supplier<T> supplier,
                        ThrowingConsumer<T, Exception> cleanup,
                        UnaryOperator<T> getWrapper,
                        Boolean overrideTrackNonCleaningThreads) {

        this.supplier = Objects.requireNonNull(supplier, "supplier");
        this.cleanup = Objects.requireNonNull(cleanup, "cleanup");
        this.getWrapper = Objects.requireNonNull(getWrapper, "getWrapper");

        // decide whether to gather orphan values
        this.trackNonCleaningThreads =
                !DISABLE_CTL_ORPHAN_TRACKING &&
                        (overrideTrackNonCleaningThreads != null
                                ? overrideTrackNonCleaningThreads
                                : ASSERTIONS_ENABLED);
        if (ASSERTIONS_ENABLED || trackNonCleaningThreads)
            enableOrphanTracking();
    }

    /**
     * Creates a {@code CleaningThreadLocal} whose cleanup simply calls
     * {@link Closeable#closeQuietly}.
     *
     * @param supplier supplies the resource (may return {@code null})
     * @param <T>      any subtype of {@link Closeable}
     * @return a new {@code CleaningThreadLocal}
     */
    public static <T> CleaningThreadLocal<T> withCloseQuietly(Supplier<T> supplier) {
        return new CleaningThreadLocal<>(supplier, Closeable::closeQuietly);
    }

    /**
     * Creates a {@code CleaningThreadLocal} with a custom cleanup action but
     * without an initial-value supplier.
     *
     * @param cleanup The consumer that cleans up the resource.
     * @return A CleaningThreadLocal instance.
     */
    public static <T> CleaningThreadLocal<T> withCleanup(ThrowingConsumer<T, Exception> cleanup) {
        return new CleaningThreadLocal<>(() -> null, cleanup);
    }

    /**
     * Creates a CleaningThreadLocal with a supplier and a custom cleanup strategy.
     *
     * @param supplier The supplier that provides the resource.
     * @param cleanup  The consumer that cleans up the resource.
     * @return A CleaningThreadLocal instance.
     */
    public static <T> CleaningThreadLocal<T> withCleanup(Supplier<T> supplier, ThrowingConsumer<T, Exception> cleanup) {
        return new CleaningThreadLocal<>(supplier, cleanup);
    }

    /**
     * Creates a CleaningThreadLocal with a supplier, a custom cleanup strategy, and a function to apply when the get method is called.
     *
     * @param supplier   The supplier that provides the resource.
     * @param cleanup    The consumer that cleans up the resource.
     * @param getWrapper The function to apply when the get method is called.
     * @return A CleaningThreadLocal instance.
     */
    public static <T> CleaningThreadLocal<T> withCleanup(Supplier<T> supplier, ThrowingConsumer<T, Exception> cleanup, Function<T, T> getWrapper) {
        return new CleaningThreadLocal<>(supplier, cleanup, getWrapper::apply);
    }

    /**
     * Performs a single orphan-sweep:
     * <ol>
     *   <li>Iterates through all live {@code CleaningThreadLocal}s that track
     *       non-CleaningThreads.</li>
     *   <li>Identifies threads that have terminated.</li>
     *   <li>Invokes the configured cleanup for each stale value.</li>
     *   <li>Purges the entry from internal bookkeeping.</li>
     * </ol>
     *
     * <p>Call at whatever cadence suits your application (e.g.&nbsp;every few
     * seconds, once a minute, or only at JVM shutdown).</p>
     *
     * <p>Liveness is sampled once per distinct thread during each sweep. If a
     * thread terminates after being observed alive, its remaining values are
     * retained until the next sweep.</p>
     */
    public static void cleanupNonCleaningThreads() {
        cleanupNonCleaningThreads(Thread::isAlive);
    }

    static void cleanupNonCleaningThreads(Predicate<Thread> isThreadAlive) {
        // Drain stale entries under the lock, then run user cleanup
        // callbacks outside it so slow cleanup code never blocks
        // set()/remove()/initialValue() across the JVM.
        List<Runnable> pendingCleanups;
        synchronized (cleaningThreadLocals) {
            if (cleaningThreadLocals.isEmpty())
                return;
            pendingCleanups = new ArrayList<>();
            //! Cache across all locals because thread keys are unique within each local map.
            //! Keep the cache per sweep so a later sweep always refreshes liveness.
            Map<Thread, Boolean> livenessByThread = new IdentityHashMap<>();
            cleaningThreadLocals.removeIf(ctl ->
                    ctl.drainStaleInto(pendingCleanups, livenessByThread, isThreadAlive));
        }

        for (Runnable r : pendingCleanups)
            r.run();
    }

    // holds lock on cleaningThreadLocals
    private boolean drainStaleInto(List<Runnable> sink,
                                   Map<Thread, Boolean> livenessByThread,
                                   Predicate<Thread> isThreadAlive) {
        if (!trackNonCleaningThreads)
            return true;

        for (Iterator<Map.Entry<Thread, Object>> mapIt =
             nonCleaningThreadValues.entrySet().iterator();
             mapIt.hasNext(); ) {

            Map.Entry<Thread, Object> e = mapIt.next();
            boolean isAlive = livenessByThread.computeIfAbsent(e.getKey(), isThreadAlive::test);
            if (!isAlive) {
                Object staleValue = e.getValue();
                sink.add(() -> cleanup(uncheckedCast(staleValue)));
                mapIt.remove();
            }
        }
        return nonCleaningThreadValues.isEmpty();
    }

    /**
     * Returns the initial value and records it for later cleanup when the
     * thread is not a {@link CleaningThread}.
     */
    @Override
    protected T initialValue() {
        T value = supplier.get();
        if (trackNonCleaningThreads &&
                !(Thread.currentThread() instanceof CleaningThread)) {
            putTrackedValue(Thread.currentThread(), value);
        }
        return value;
    }

    /**
     * Returns the value of this CleaningThreadLocal.
     *
     * @return The current value.
     */
    @Override
    public T get() {
        return getWrapper.apply(super.get());
    }

    /**
     * Sets the raw value for this thread. On a cleaning thread, or an ordinary thread
     * with orphan tracking enabled, replacing the previous non-null object cleans it.
     * Assigning the same object retains it. Identity is compared before the wrapper
     * used by {@link #get()} is applied.
     *
     * @param value The new value to be set.
     */
    @Override
    public void set(T value) {
        final Thread thread = Thread.currentThread();
        if (thread instanceof CleaningThread) {
            CleaningThread.performCleanup(thread, this, value);
        } else if (trackNonCleaningThreads) {
            T previous = putTrackedValue(thread, value);
            if (previous != value)
                cleanup(previous);
        }
        super.set(value);
    }

    /**
     * Removes the value for this CleaningThreadLocal from the current thread and performs cleanup.
     */
    @Override
    public void remove() {
        final Thread thread = Thread.currentThread();
        if (thread instanceof CleaningThread) {
            CleaningThread.performCleanup(thread, this);
        } else if (trackNonCleaningThreads) {
            T previous = removeTrackedValue(thread);
            cleanup(previous);
        }
        super.remove();
    }

    /**
     * Initialises the orphan map and registers this instance for diagnostic cleanup.
     */
    private void enableOrphanTracking() {
        // prune any stale CTLs before adding a new one
        cleanupNonCleaningThreads();

        synchronized (cleaningThreadLocals) {
            cleaningThreadLocals.add(this);
            nonCleaningThreadValues = Collections.synchronizedMap(new LinkedHashMap<>());
        }
    }

    private T putTrackedValue(Thread thread, T value) {
        synchronized (cleaningThreadLocals) {
            cleaningThreadLocals.add(this);
            Object previous = nonCleaningThreadValues.put(thread, value);
            return uncheckedCast(previous);
        }
    }

    private T removeTrackedValue(Thread thread) {
        synchronized (cleaningThreadLocals) {
            Object previous = nonCleaningThreadValues.remove(thread);
            if (nonCleaningThreadValues.isEmpty())
                cleaningThreadLocals.remove(this);
            return uncheckedCast(previous);
        }
    }

    // Explicit cleanup of a live ordinary thread must also detach its orphan entry:
    // otherwise the registry retains supplier/fixture graphs and later cleans the value twice.
    // Tests: CleaningThreadExplicitCleanupTest, including quiescent-peer and null-value cases.
    void cleanupForThread(Thread thread, @Nullable T value) {
        if (trackNonCleaningThreads && !(thread instanceof CleaningThread))
            value = removeTrackedValue(thread);
        cleanup(value);
    }

    /**
     * Idempotent helper that applies {@link #cleanup} to {@code value}.
     * Any exception thrown by user code is swallowed and logged so that
     * cleanup can never compromise the core invariant of this class.
     */
    public synchronized void cleanup(@Nullable T value) {
        if (value == null) return;
        try {
            cleanup.accept(value);
            // CSCatchThrowable keep this catch-all cleanup boundary because this is the last attempt to clean up resources when a cleaning thread dies or when a test finishes and cleanup tracking must continue
        } catch (Throwable ex) {
            Jvm.warn().on(getClass(),
                    "Throwable during cleanup of " + value.getClass(), ex);
        }
    }

    @Override
    public String toString() {
        return "CleaningThreadLocal{" +
                "trackedNonCleaningThreads=" +
                (nonCleaningThreadValues == null ? 0 : nonCleaningThreadValues.size()) +
                ", tracking=" + trackNonCleaningThreads +
                '}';
    }
}
