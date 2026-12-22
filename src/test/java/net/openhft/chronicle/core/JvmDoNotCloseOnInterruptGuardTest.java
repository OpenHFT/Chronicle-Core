/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import net.openhft.chronicle.core.onoes.ExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JvmDoNotCloseOnInterruptGuardTest {

    @AfterEach
    void restoreHandlersAndFlag() {
        Jvm.resetExceptionHandlers();
        Jvm.resetInterruptCloseDisableEncapsulatedForTest();
    }

    @Test
    void encapsulationFailureIsDetectedAndCachedOnce() {
        Jvm.resetInterruptCloseDisableEncapsulatedForTest();
        assertFalse(Jvm.isInterruptCloseDisableEncapsulated());
        assertTrue(Jvm.isModuleEncapsulationFailure(new IllegalAccessException("encapsulated")));
        assertTrue(Jvm.isModuleEncapsulationFailure(new RuntimeException(new IllegalAccessException("wrapped"))));
        assertFalse(Jvm.isModuleEncapsulationFailure(new NoSuchFieldException("missing")));

        AtomicInteger debugCount = new AtomicInteger();
        AtomicInteger warnCount = new AtomicInteger();
        ExceptionHandler debugSpy = (c, msg, t) -> debugCount.incrementAndGet();
        ExceptionHandler warnSpy = (c, msg, t) -> warnCount.incrementAndGet();
        Jvm.setExceptionHandlers(null, warnSpy, debugSpy);

        IllegalAccessException encapsulated = new IllegalAccessException("module java.base does not open java.nio.channels.spi");
        Jvm.handleInterruptDisableFailure(JvmDoNotCloseOnInterruptGuardTest.class, encapsulated);
        Jvm.handleInterruptDisableFailure(JvmDoNotCloseOnInterruptGuardTest.class, encapsulated);

        assertTrue(Jvm.isInterruptCloseDisableEncapsulated());
        assertEquals(1, debugCount.get(), "Encapsulation failure must log at debug level at most once");
        assertEquals(0, warnCount.get(), "Encapsulation failure must not spam warn logs");

        Jvm.handleInterruptDisableFailure(JvmDoNotCloseOnInterruptGuardTest.class, new NoSuchFieldException("interruptor"));
        assertEquals(1, warnCount.get(), "Non-encapsulation failure should still log a warning");
    }

    @Test
    void doNotCloseOnInterruptSkipsReflectionOnceEncapsulatedFlagIsSet() throws IOException {
        Path tmp = Files.createTempFile("jvm-interrupt-guard-", ".dat");
        try (FileChannel fc = FileChannel.open(tmp, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            Jvm.handleInterruptDisableFailure(JvmDoNotCloseOnInterruptGuardTest.class,
                    new IllegalAccessException("simulated encapsulation"));
            assertTrue(Jvm.isInterruptCloseDisableEncapsulated());

            AtomicInteger warnCount = new AtomicInteger();
            Jvm.setExceptionHandlers(null, (c, msg, t) -> warnCount.incrementAndGet(), null);
            Jvm.doNotCloseOnInterrupt(JvmDoNotCloseOnInterruptGuardTest.class, fc);
            assertEquals(0, warnCount.get());
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
