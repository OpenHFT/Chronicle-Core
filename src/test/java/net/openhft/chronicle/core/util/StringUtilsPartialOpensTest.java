/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.CoreTestCommon;
import net.openhft.chronicle.core.Jvm;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs in a separate JVM because the packages that are opened cannot be changed in this one.
 */
class StringUtilsPartialOpensTest extends CoreTestCommon {

    private static final String OPEN_MISC = "--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED";
    private static final String OPEN_LANG = "--add-opens=java.base/java.lang=ALL-UNNAMED";
    private static final String DENY = "--sun-misc-unsafe-memory-access=deny";

    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder("\u20acabc");
        sb.deleteCharAt(0);
        boolean arrayReadable = Boolean.parseBoolean(args[0]);
        assertEquals(1, StringUtils.getStringCoder(sb), "holds a UTF-16 array");
        if (arrayReadable) {
            assertEquals(sb.capacity() * 2, StringUtils.extractBytes(sb).length);

            StringBuilder latin1 = new StringBuilder("hello");
            assertEquals(latin1.capacity(), StringUtils.extractBytes(latin1).length);
            assertEquals(0, StringUtils.getStringCoder(latin1), "holds a Latin-1 array");
        } else {
            assertThrows(UnsupportedOperationException.class, () -> StringUtils.extractBytes(sb));
        }

        StringUtils.setLength(sb, 2);
        assertEquals("ab", sb.toString());

        // A caller only uses the arrays of a String or StringBuilder when this is above 0
        assertEquals(0, Jvm.maxDirectMemory());
    }

    @Test
    void coderDescribesTheArrayWhenJavaLangIsNotOpened(@TempDir File dir) throws Exception {
        assumeTrue(Jvm.isJava9Plus());
        runChild(dir, true, OPEN_MISC);
    }

    @Test
    void coderDescribesTheArrayWhenOnlyJavaLangIsOpened(@TempDir File dir) throws Exception {
        assumeTrue(Jvm.isJava9Plus());
        runChild(dir, true, OPEN_LANG);
    }

    @Test
    void coderDescribesTheArrayWhenOnlyJavaLangIsOpenedAndUnsafeIsDenied(@TempDir File dir) throws Exception {
        assumeTrue(Jvm.majorVersion() >= 25);
        runChild(dir, true, OPEN_LANG, DENY);
    }

    @Test
    void coderIsUtf16WhenTheArrayCannotBeRead(@TempDir File dir) throws Exception {
        assumeTrue(Jvm.majorVersion() >= 25);
        runChild(dir, false, OPEN_MISC, DENY);
    }

    private static void runChild(File dir, boolean arrayReadable, String... jvmArgs) throws Exception {
        File out = new File(dir, "child.log");
        List<String> cmd = new ArrayList<>();
        cmd.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java");
        // Before Java 17, everything is open to reflection by default, so opening one package would show nothing
        if (Jvm.majorVersion() < 17)
            cmd.add("--illegal-access=deny");
        Collections.addAll(cmd, jvmArgs);
        Collections.addAll(cmd, "-cp", System.getProperty("java.class.path"), StringUtilsPartialOpensTest.class.getName(),
                String.valueOf(arrayReadable));
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(out).start();
        try {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "child JVM did not finish");
        } finally {
            process.destroyForcibly();
        }
        assertEquals(0, process.exitValue(), () -> read(out));
    }

    private static String read(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return e.toString();
        }
    }
}
