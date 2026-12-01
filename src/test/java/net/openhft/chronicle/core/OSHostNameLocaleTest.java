/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Windows host name comes from {@code COMPUTERNAME} and must be lower-cased independently of the default locale.
 * <p>
 * A fresh JVM supplies the environment and locale before the host name is cached.
 * It initializes the platform file system before setting the Windows OS name.
 */
class OSHostNameLocaleTest {

    private static final String PREFIX = "HOSTNAME=";

    @TempDir
    Path directory;

    public static void main(String[] args) {
        java.nio.file.FileSystems.getDefault();
        System.setProperty("os.name", "Windows 10");
        System.out.println(PREFIX + OS.getHostName());
    }

    @Test
    void windowsHostNameIsLowerCasedWithRootLocaleUnderTurkish() throws Exception {
        assertEquals("win-build01", hostNameInChildJvm("WIN-BUILD01", "tr", "TR"));
    }

    @Test
    void windowsHostNameIsLowerCasedUnderEnglish() throws Exception {
        assertEquals("win-build01", hostNameInChildJvm("WIN-BUILD01", "en", "US"));
    }

    private String hostNameInChildJvm(String computerName, String language, String country) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java");
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            // agents (e.g. coverage) and locale/OS overrides are not passed on
            if (arg.startsWith("-javaagent") || arg.startsWith("-agentlib") || arg.startsWith("-Duser.")
                    || arg.startsWith("-Dos.name"))
                continue;
            cmd.add(arg);
        }

        cmd.add("-Duser.language=" + language);
        cmd.add("-Duser.country=" + country);
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Dstdout.encoding=UTF-8");
        cmd.add("-cp");
        cmd.add(System.getProperty("java.class.path"));
        cmd.add(OSHostNameLocaleTest.class.getName());

        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().put("COMPUTERNAME", computerName);
        Path log = directory.resolve("host-name.log");
        Process process = pb.redirectOutput(log.toFile()).start();
        try {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "child JVM timed out");
        } finally {
            if (process.isAlive())
                process.destroyForcibly();
        }
        String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        for (String line : output.split("\\R")) {
            if (line.startsWith(PREFIX))
                return line.substring(PREFIX.length());
        }
        throw new AssertionError("no host name in child output: " + output);
    }
}
