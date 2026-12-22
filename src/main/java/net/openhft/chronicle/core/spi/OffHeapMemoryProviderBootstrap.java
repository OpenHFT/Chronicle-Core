/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.spi;

import net.openhft.chronicle.core.internal.Bootstrap;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

/**
 * Deterministic one-shot bootstrap for {@link OffHeapMemoryProvider}.
 * <p>
 * Controlled by {@code -Dchronicle.memory.provider=auto|ffm|unsafe} (default {@code auto}):
 * <ul>
 *     <li><b>{@code auto} with {@code Unsafe} allowed:</b> returns {@code null}
 *         even if a provider artifact is on the classpath, preserving stock {@code UnsafeMemory}.</li>
 *     <li><b>{@code auto} under {@code --sun-misc-unsafe-memory-access=deny}:</b> discovers a compatible
 *         {@link OffHeapMemoryProvider} via {@link ServiceLoader} on Java 25+ if installed; if absent,
 *         returns {@code null} so pure-heap callers run on {@code HeapOnlyMemory} while the first off-heap
 *         call fails lazily with an actionable configuration error.</li>
 *     <li><b>{@code unsafe}:</b> forces stock {@code Unsafe} mode and fails immediately if {@code Unsafe} is denied.</li>
 *     <li><b>{@code ffm} (or explicit {@code <fqcn>}):</b> fails immediately during bootstrap if the JVM is older
 *         than Java 25, or if the provider is missing, incompatible, ambiguous, or fails to initialize.</li>
 * </ul>
 */
public final class OffHeapMemoryProviderBootstrap {

    public static final String PROVIDER_PROPERTY = "chronicle.memory.provider";
    public static final int MINIMUM_MODERN_PROVIDER_JAVA = 25;

    private static final boolean UNSAFE_MEMORY_DENIED = probeUnsafeMemoryDenied();
    private static final OffHeapMemoryProvider ACTIVE_PROVIDER = initializeActiveProvider();

    private static final class ProbeHolder {
        @SuppressWarnings("unused")
        int probeField;
    }

    private OffHeapMemoryProviderBootstrap() {
    }

    @SuppressWarnings("deprecation")
    private static boolean probeUnsafeMemoryDenied() {
        try {
            Field theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Unsafe u = (Unsafe) theUnsafe.get(null);
            Field pf = ProbeHolder.class.getDeclaredField("probeField");
            u.objectFieldOffset(pf);
            return false;
        } catch (UnsupportedOperationException denied) {
            return true;
        } catch (Throwable unexpected) {
            return false;
        }
    }

    private static OffHeapMemoryProvider initializeActiveProvider() {
        String selector = System.getProperty(PROVIDER_PROPERTY, "auto").trim();
        int jvmMajor = Bootstrap.getJvmJavaMajorVersion();
        return resolveProvider(
                selector,
                UNSAFE_MEMORY_DENIED,
                jvmMajor,
                OffHeapMemoryProvider.class.getClassLoader(),
                Thread.currentThread().getContextClassLoader());
    }

    /**
     * @return {@code true} when {@code sun.misc.Unsafe} memory access is denied by the JVM.
     */
    public static boolean isUnsafeMemoryAccessDenied() {
        return UNSAFE_MEMORY_DENIED;
    }

    /**
     * @return the selected immutable {@link OffHeapMemoryProvider}, or {@code null} when stock
     *         {@code Unsafe} mode is active (or when {@code auto} mode found no provider under deny).
     */
    public static OffHeapMemoryProvider activeProvider() {
        return ACTIVE_PROVIDER;
    }

    /**
     * Package-private deterministic resolver exposed for unit testing all bootstrap matrix cases.
     */
    static OffHeapMemoryProvider resolveProvider(
            String rawSelector,
            boolean unsafeDenied,
            int jvmMajor,
            ClassLoader primaryLoader,
            ClassLoader fallbackLoader) {
        String selector = (rawSelector == null || rawSelector.trim().isEmpty()) ? "auto" : rawSelector.trim();

        if ("unsafe".equalsIgnoreCase(selector) || "legacy".equalsIgnoreCase(selector)) {
            if (unsafeDenied) {
                throw new IllegalStateException(
                        PROVIDER_PROPERTY + "=" + selector
                                + " requested, but sun.misc.Unsafe memory access is denied by the JVM.");
            }
            return null;
        }

        boolean autoMode = "auto".equalsIgnoreCase(selector);
        if (autoMode && !unsafeDenied) {
            return null;
        }

        if (jvmMajor < MINIMUM_MODERN_PROVIDER_JAVA) {
            if (autoMode) {
                return null;
            }
            throw new UnsupportedOperationException(
                    "OffHeapMemoryProvider (" + PROVIDER_PROPERTY + "=" + selector
                            + ") requires Java " + MINIMUM_MODERN_PROVIDER_JAVA + "+, but running on Java " + jvmMajor);
        }

        boolean genericProviderRequest = autoMode
                || "ffm".equalsIgnoreCase(selector)
                || "provider".equalsIgnoreCase(selector)
                || "required".equalsIgnoreCase(selector);

        if (!genericProviderRequest) {
            OffHeapMemoryProvider explicit = instantiateExplicit(selector, primaryLoader, fallbackLoader);
            validateProvider(explicit, jvmMajor);
            return explicit;
        }

        List<OffHeapMemoryProvider> discovered = discoverViaServiceLoader(primaryLoader, fallbackLoader);
        if (discovered.isEmpty()) {
            if (autoMode) {
                return null;
            }
            throw new IllegalStateException(
                    "OffHeapMemoryProvider requested via -D" + PROVIDER_PROPERTY + "=" + selector
                            + ", but no OffHeapMemoryProvider implementation was found on the classpath.");
        }
        if (discovered.size() > 1) {
            StringBuilder ids = new StringBuilder();
            for (int i = 0; i < discovered.size(); i++) {
                if (i > 0) {
                    ids.append(", ");
                }
                OffHeapMemoryProvider p = discovered.get(i);
                ids.append(p.getClass().getName()).append(" [").append(p.providerId()).append("]");
            }
            throw new IllegalStateException(
                    "Multiple OffHeapMemoryProvider registrations found (" + ids
                            + "); specify an explicit class name via -D" + PROVIDER_PROPERTY + "=<fqcn>.");
        }

        OffHeapMemoryProvider selected = discovered.get(0);
        validateProvider(selected, jvmMajor);
        return selected;
    }

    static void validateProvider(OffHeapMemoryProvider provider, int jvmMajor) {
        if (provider == null) {
            throw new IllegalStateException("OffHeapMemoryProvider instance is null");
        }
        int apiVer = provider.apiVersion();
        if (apiVer != OffHeapMemoryProvider.SPI_API_VERSION) {
            throw new IllegalStateException(
                    "Incompatible OffHeapMemoryProvider API version for " + provider.getClass().getName()
                            + " (" + provider.providerId() + "): expected " + OffHeapMemoryProvider.SPI_API_VERSION
                            + ", got " + apiVer);
        }
        int minJava = provider.minimumJavaMajorVersion();
        if (jvmMajor < minJava) {
            throw new UnsupportedOperationException(
                    "OffHeapMemoryProvider " + provider.providerId() + " requires Java " + minJava
                            + "+, but running on Java " + jvmMajor);
        }
    }

    private static OffHeapMemoryProvider instantiateExplicit(
            String className, ClassLoader primaryLoader, ClassLoader fallbackLoader) {
        Class<?> cls = null;
        Throwable loadError = null;
        for (ClassLoader cl : new ClassLoader[]{primaryLoader, fallbackLoader}) {
            if (cl == null) {
                continue;
            }
            try {
                cls = Class.forName(className, true, cl);
                break;
            } catch (Throwable t) {
                loadError = t;
            }
        }
        if (cls == null) {
            throw new IllegalStateException(
                    "Cannot load explicit OffHeapMemoryProvider class '" + className + "'", loadError);
        }
        if (!OffHeapMemoryProvider.class.isAssignableFrom(cls)) {
            throw new IllegalStateException(
                    "Class '" + className + "' does not implement " + OffHeapMemoryProvider.class.getName());
        }
        try {
            return (OffHeapMemoryProvider) cls.getDeclaredConstructor().newInstance();
        } catch (Throwable t) {
            throw new IllegalStateException(
                    "Failed to initialize OffHeapMemoryProvider '" + className + "'", t);
        }
    }

    private static List<OffHeapMemoryProvider> discoverViaServiceLoader(
            ClassLoader primaryLoader, ClassLoader fallbackLoader) {
        List<OffHeapMemoryProvider> found = new ArrayList<>();
        List<String> seenClasses = new ArrayList<>();
        for (ClassLoader cl : new ClassLoader[]{primaryLoader, fallbackLoader}) {
            if (cl == null) {
                continue;
            }
            try {
                ServiceLoader<OffHeapMemoryProvider> loader = ServiceLoader.load(OffHeapMemoryProvider.class, cl);
                Iterator<OffHeapMemoryProvider> it = loader.iterator();
                while (it.hasNext()) {
                    OffHeapMemoryProvider p = it.next();
                    String cname = p.getClass().getName();
                    if (!seenClasses.contains(cname)) {
                        seenClasses.add(cname);
                        found.add(p);
                    }
                }
            } catch (ServiceConfigurationError | RuntimeException | LinkageError e) {
                throw new IllegalStateException("Failed to load OffHeapMemoryProvider via ServiceLoader", e);
            }
            if (!found.isEmpty()) {
                break;
            }
        }
        return found;
    }
}
