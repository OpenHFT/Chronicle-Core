/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

import static org.junit.jupiter.api.Assertions.*;

class MockerFacadeTest {

    interface Sample {
        void run(String value);
    }

    @Test
    void loggingProxyEqualsItself() {
        StringWriter log = new StringWriter();
        Sample first = Mocker.logging(Sample.class, "", log);
        Sample second = Mocker.logging(Sample.class, "", log);
        assertTrue(first.equals(first));
        assertFalse(first.equals(second));
        assertFalse(first.equals(null));
        Set<Sample> set = new HashSet<>();
        Map<Sample, String> map = new HashMap<>();
        set.add(first);
        map.put(first, "logged");
        assertTrue(set.contains(first));
        assertFalse(set.contains(second));
        assertEquals("logged", map.get(first));
        assertNull(map.get(second));
        assertEquals("", log.toString());
    }

    @Test
    void loggingProxyUsesItsOwnHashCode() {
        StringWriter log = new StringWriter();
        Sample sample = Mocker.logging(Sample.class, "", log);
        assertEquals(System.identityHashCode(sample), sample.hashCode());
        assertNotNull(sample.toString());
        assertEquals("", log.toString());
        sample.run("sample");
        assertTrue(log.toString().contains("sample"));
    }

    @Test
    void loggingToStringWriterDelegates() {
        StringWriter writer = new StringWriter();
        Sample sample = Mocker.logging(Sample.class, "sample-", writer);
        sample.run("value");

        assertTrue(writer.toString().contains("sample-run"));
        assertTrue(writer.toString().contains("value"));
    }

    @Test
    void loggingToPrintStreamDelegates() {
        ByteArrayOutputStream backing = new ByteArrayOutputStream();
        PrintStream stream = new PrintStream(backing, true);
        Sample sample = Mocker.logging(Sample.class, "ps-", stream);
        sample.run("data");

        String logged = backing.toString();
        assertTrue(logged.contains("ps-run"));
        assertTrue(logged.contains("data"));
    }

    @Test
    void queuingAddsEntries() throws InterruptedException {
        BlockingQueue<String> queue = new ArrayBlockingQueue<>(2);
        Sample sample = Mocker.queuing(Sample.class, "queue-", queue);
        sample.run("payload");

        assertEquals("queue-run[payload]", queue.take());
    }

    @Test
    void ignoredProxySupportsCalls() {
        Sample sample = Mocker.ignored(Sample.class);
        sample.run("whatever");
        assertNotNull(sample);
    }
}
