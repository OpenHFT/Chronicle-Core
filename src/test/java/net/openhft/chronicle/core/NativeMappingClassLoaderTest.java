/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeMappingClassLoaderTest extends CoreTestCommon {
    @Test
    void onlyCoreLoaderCanResolveCoreClassesWithAnIsolatedContext() throws Exception {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        String name = OS.class.getName();
        try (URLClassLoader isolated = new URLClassLoader(new URL[0], null)) {
            thread.setContextClassLoader(isolated);
            IllegalStateException failure = assertThrows(IllegalStateException.class, () -> OS.findClass(name, false));
            assertTrue(failure.getCause() instanceof ClassNotFoundException);
            assertSame(OS.class, OS.findClass(name, true));
            thread.setContextClassLoader(null);
            assertSame(OS.class, OS.findClass(name, false));
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    void ordinaryMappingAndUnmappingStillWork() throws Exception {
        runChild("ordinary", null);
    }

    @Test
    void firstMappingWorksWithoutContextClassLoader() throws Exception {
        runChild("map", "false");
    }

    @Test
    void firstUnmapWorksWithoutContextClassLoader() throws Exception {
        runChild("unmap", "false");
    }

    @Test
    void earlyAccessEnablesCoreMappingLoaderUnlessDisabled() throws Exception {
        String key = "chronicle.core.useCoreMappingLoader";
        String prevKey = System.clearProperty(key);
        String prevEa = System.clearProperty("chronicle.ea");
        try {
            assertTrue(!OS.defaultUseCoreMappingLoader());
            System.setProperty("chronicle.ea", "true");
            assertTrue(OS.defaultUseCoreMappingLoader());
            System.setProperty(key, "false");
            assertTrue(!OS.defaultUseCoreMappingLoader());
        } finally {
            if (prevKey == null) System.clearProperty(key);
            else System.setProperty(key, prevKey);
            if (prevEa == null) System.clearProperty("chronicle.ea");
            else System.setProperty("chronicle.ea", prevEa);
        }
        runChild("ordinary", "ea");
    }

    private void runChild(String phase, String property) throws Exception {
        Path directory = Files.createTempDirectory("native-mapping-loader-");
        Path data = directory.resolve("mapped.dat");
        Path log = directory.resolve("child.log");
        Process child = null;
        try {
            List<String> command = new ArrayList<>();
            command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
            Collections.addAll(command, "-Xms32m", "-Xmx512m");
            for (String argument : ManagementFactory.getRuntimeMXBean().getInputArguments())
                if (argument.startsWith("--add-opens") || argument.startsWith("--add-exports"))
                    command.add(argument);
            if ("ea".equals(property))
                command.add("-Dchronicle.ea=true");
            else if (property != null)
                command.add("-Dchronicle.core.useCoreMappingLoader=" + property);
            Collections.addAll(command, "-ea", "-Dchronicle.analytics.disable=true", "-cp",
                    System.getProperty("java.class.path"), Child.class.getName(), phase, data.toString(),
                    property == null ? "unset" : property);
            child = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            boolean exited = child.waitFor(30, TimeUnit.SECONDS);
            if (!exited) {
                child.destroyForcibly();
                child.waitFor(10, TimeUnit.SECONDS);
            }
            String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
            assertTrue(exited, "Mapping child timed out: " + command + "\n" + output);
            assertEquals(0, child.exitValue(), output);
            assertTrue(output.contains("MAPPED AND UNMAPPED"), output);
        } finally {
            if (child != null) {
                child.destroyForcibly();
                child.waitFor(10, TimeUnit.SECONDS);
                child.getInputStream().close();
                child.getErrorStream().close();
                child.getOutputStream().close();
            }
            // The failed baseline may retain a mapping until its child JVM exits.
            Files.deleteIfExists(data);
            Files.deleteIfExists(log);
            Files.deleteIfExists(directory);
        }
    }

    public static class Child {
        public static void main(String[] args) throws Exception {
            System.out.println("STARTING " + args[0] + "; max heap=" + Runtime.getRuntime().maxMemory());
            if ("unset".equals(args[2])) {
                System.clearProperty("chronicle.core.useCoreMappingLoader");
                System.clearProperty("chronicle.ea");
            }
            Thread thread = Thread.currentThread();
            ClassLoader original = thread.getContextClassLoader();
            List<String> delegated = new ArrayList<>();
            if ("ordinary".equals(args[0]))
                thread.setContextClassLoader(new ClassLoader(original) {
                    @Override
                    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                        delegated.add(name);
                        return super.loadClass(name, resolve);
                    }
                });
            try (RandomAccessFile file = new RandomAccessFile(args[1], "rw")) {
                if ("map".equals(args[0]))
                    thread.setContextClassLoader(null);
                int size = OS.pageSize();
                file.setLength(size);
                System.out.println("MAPPING " + size + " bytes");
                long address = OS.map(file.getChannel(), FileChannel.MapMode.READ_WRITE, 0, size);
                System.out.println("MAPPED");
                try {
                    OS.memory().writeLong(address, 42L);
                    if (OS.memory().readLong(address) != 42L)
                        throw new AssertionError("Mapped memory round trip failed");
                    if ("unmap".equals(args[0]))
                        thread.setContextClassLoader(null);
                } finally {
                    System.out.println("UNMAPPING");
                    OS.unmap(address, size);
                }
                if ("ordinary".equals(args[0]) && Jvm.isJava20Plus()) {
                    boolean usedContextLoader = delegated.stream().anyMatch(name -> name.endsWith("FileDispatcherImpl"));
                    boolean expectCoreLoader = "true".equals(args[2]) || "ea".equals(args[2]);
                    if (expectCoreLoader == usedContextLoader)
                        throw new AssertionError(expectCoreLoader
                                ? "Core mapping loader policy still delegated to the context class loader"
                                : "The default lookup bypassed the context class loader");
                }
                System.out.println("MAPPED AND UNMAPPED");
            } finally {
                thread.setContextClassLoader(original);
            }
        }
    }
}
