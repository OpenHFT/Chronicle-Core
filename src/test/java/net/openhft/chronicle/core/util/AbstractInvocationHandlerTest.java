/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.CoreTestCommon;
import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.io.Closeable;
import net.openhft.chronicle.core.test.RecordingCloseable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

class ConcreteInvocationHandler extends AbstractInvocationHandler {
    ConcreteInvocationHandler() {
        super(String.class); // Example type
    }

    @Override
    protected Object doInvoke(Object proxy, Method method, Object[] args) {
        return "MockResult";
    }
}

class AbstractInvocationHandlerTest extends CoreTestCommon {

    @Test
    void testCloseable() throws Throwable {
        AbstractInvocationHandler handler = new ConcreteInvocationHandler();
        RecordingCloseable closeable = new RecordingCloseable();
        handler.onClose(closeable);

        Method closeMethod = Closeable.class.getMethod("close");
        handler.invoke(closeable, closeMethod, null);

        assertEquals(1, closeable.closeCount());
    }

    @Test
    void testMethodHandleForProxy() throws Throwable {
        assumeTrue(Jvm.majorVersion() >= 17);
        AbstractInvocationHandler handler = new ConcreteInvocationHandler();
        Method exampleMethod = String.class.getMethod("length");

        assertNotNull(handler.methodHandleForProxy("example", exampleMethod));
    }

    @Test
    void testInvoke() {
        final List<String> messages = new ArrayList<>();
        final Consumer<String> consumer = messages::add;
        final CallMe mocked = Mocker.intercepting(CallMe.class, "", consumer);
        mocked.method1();
        mocked.method2();
        assertEquals(2, messages.size());
        assertEquals("method1[]", messages.get(0));
        assertEquals("method2[]", messages.get(1));
    }

    @Test
    void interceptingProxyWithIdentityDelegateIsReflexiveAndWorksInCollections() {
        List<String> logged = new ArrayList<>();
        List<String> calls = new ArrayList<>();
        CallMe delegate = () -> calls.add("called");
        CallMe proxy = Mocker.intercepting(CallMe.class, "", logged::add, delegate);
        CallMe other = Mocker.intercepting(CallMe.class, "", logged::add, () -> {
        });

        assertTrue(proxy.equals(proxy));
        assertFalse(proxy.equals(other));
        assertFalse(proxy.equals(null));
        assertEquals(delegate.hashCode(), proxy.hashCode());

        Set<CallMe> set = new HashSet<>();
        Map<CallMe, String> map = new HashMap<>();
        set.add(proxy);
        map.put(proxy, "delegated");
        assertTrue(set.contains(proxy));
        assertEquals("delegated", map.get(proxy));
        assertTrue(logged.isEmpty());

        proxy.method1();
        assertEquals(Collections.singletonList("called"), calls);
        assertEquals(Collections.singletonList("method1[]"), logged);
    }

    @Test
    void interceptingProxyWithValueDelegateForwardsEqualityAndHashCodeInMapAndSet() {
        List<String> logged = new ArrayList<>();
        SampleList delegate = new ArrayListSampleList(Collections.singletonList("alpha"));
        SampleList proxy = Mocker.intercepting(SampleList.class, "", logged::add, delegate);
        List<String> equalCopy = new ArrayList<>(Collections.singletonList("alpha"));
        List<String> differentCopy = new ArrayList<>(Collections.singletonList("beta"));

        assertTrue(proxy.equals(proxy));
        assertTrue(proxy.equals(equalCopy));
        assertFalse(proxy.equals(differentCopy));
        assertFalse(proxy.equals(null));
        assertEquals(equalCopy.hashCode(), proxy.hashCode());
        assertTrue(logged.isEmpty());

        assertTrue(equalCopy.equals(proxy));

        Map<List<String>, String> map = new HashMap<>();
        map.put(proxy, "found");
        assertEquals("found", map.get(equalCopy));
        assertEquals("found", map.get(proxy));
        map.clear();
        map.put(equalCopy, "found");
        assertEquals("found", map.get(proxy));

        Set<List<String>> set = new HashSet<>();
        set.add(proxy);
        assertTrue(set.contains(equalCopy));
        assertTrue(set.contains(proxy));
        assertFalse(set.contains(differentCopy));

        logged.clear();
        assertEquals("alpha", proxy.get(0));
        assertEquals(Collections.singletonList("get[0]"), logged);
    }

    public interface SampleList extends List<String> {
    }

    private static final class ArrayListSampleList extends ArrayList<String> implements SampleList {
        ArrayListSampleList(List<String> initial) {
            super(initial);
        }
    }

    @FunctionalInterface
    public interface CallMe {
        void method1();

        default void method2() {
            throw new AssertionError("Don't call me");
        }
    }
}
