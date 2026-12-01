/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ObjectUtilsAdditionalTest {

    // --- Helpers used by conversion tests ---
    public static final class WithCtor {
        final String v; public WithCtor(String v) { this.v = v; }
        }
    public static final class WithValueOf { final String v; private WithValueOf(String v){this.v=v;} public static WithValueOf valueOf(String s){return new WithValueOf(s);} }
    public static final class WithParse { final String v; private WithParse(String v){this.v=v;} public static WithParse parse(CharSequence s){return new WithParse(s.toString());} }

    @Test
    void methodCallProxyEqualsItself() {
        Runnable one = ObjectUtils.onMethodCall((m, a) -> fail("unexpected callback"), Runnable.class);
        Runnable two = ObjectUtils.onMethodCall((m, a) -> fail("unexpected callback"), Runnable.class);
        assertTrue(one.equals(one));
        assertFalse(one.equals(two));
        assertFalse(two.equals(one));
        assertFalse(one.equals(null));
    }

    @Test
    void methodCallProxyUsesItsOwnHashCode() {
        Runnable proxy = ObjectUtils.onMethodCall((m, a) -> fail("unexpected callback"), Runnable.class);
        assertEquals(System.identityHashCode(proxy), proxy.hashCode());
        assertEquals(proxy.hashCode(), proxy.hashCode());
    }

    @Test
    void methodCallProxyDelegatesOnlyInterfaceCalls() {
        java.util.List<String> calls = new java.util.ArrayList<>();
        Runnable proxy = ObjectUtils.onMethodCall((method, args) -> {
            calls.add(method.getName());
            return null;
        }, Runnable.class);
        java.util.Set<Runnable> set = new java.util.HashSet<>();
        java.util.Map<Runnable, String> map = new java.util.HashMap<>();
        set.add(proxy);
        map.put(proxy, "stored");
        assertTrue(set.contains(proxy));
        assertEquals("stored", map.get(proxy));
        assertNotNull(proxy.toString());
        assertTrue(calls.isEmpty());
        proxy.run();
        assertEquals(java.util.Collections.singletonList("run"), calls);
    }

    @Test
    void booleanParsingAcceptsYesTrueAndNoFalse() {
        assertTrue(ObjectUtils.isTrue("t"));
        assertTrue(ObjectUtils.isTrue("y"));
        assertTrue(ObjectUtils.isTrue("yes"));
        assertTrue(ObjectUtils.isTrue("true"));
        assertFalse(ObjectUtils.isTrue("foo"));
        assertFalse(ObjectUtils.isTrue(null));

        assertTrue(ObjectUtils.isFalse("f"));
        assertTrue(ObjectUtils.isFalse("n"));
        assertTrue(ObjectUtils.isFalse("no"));
        assertTrue(ObjectUtils.isFalse("false"));
        assertFalse(ObjectUtils.isFalse("bar"));
        assertFalse(ObjectUtils.isFalse(null));
    }

    @Test
    void convertTextToBoolean() {
        assertEquals(Boolean.TRUE, ObjectUtils.convertTo(Boolean.class, "yes"));
        assertEquals(Boolean.FALSE, ObjectUtils.convertTo(Boolean.class, "no"));
    }

    @Test
    void convertTextUsingValueOfParseAndConstructor() {
        Object v1 = ObjectUtils.convertTo(WithValueOf.class, "x1");
        assertInstanceOf(WithValueOf.class, v1);

        Object v2 = ObjectUtils.convertTo(WithParse.class, "x2");
        assertInstanceOf(WithParse.class, v2);

        Object v3 = ObjectUtils.convertTo(WithCtor.class, "x3");
        assertInstanceOf(WithCtor.class, v3);
    }

    @Test
    void convertListToObjectArray() {
        List<Object> list = Arrays.asList("a", 1);
        Object[] arr = ObjectUtils.convertTo(Object[].class, list);
        assertArrayEquals(new Object[]{"a", 1}, arr);
    }

    @Test
    void requireNonNullThrowsOnNull() {
        assertThrows(NullPointerException.class, () -> ObjectUtils.requireNonNull(null));
        assertEquals("abc", ObjectUtils.requireNonNull("abc"));
    }

    @Test
    void convertNumberToBigDecimalFromNumberPath() {
        BigDecimal bd = (BigDecimal) ObjectUtils.convertToNumber(BigDecimal.class, 5L);
        assertEquals(BigDecimal.valueOf(5L), bd);
    }
}

