/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.util;

import net.openhft.chronicle.core.internal.ClassUtil;
import net.openhft.chronicle.core.io.Closeable;
import net.openhft.chronicle.core.io.InvalidMarshallableException;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.*;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;

/**
 * Abstract base class for invocation handlers, which provides a mechanism for dynamically
 * dispatching method calls to arbitrary targets.
 * <p>
 * Subclasses should override the {@link #doInvoke(Object, Method, Object[])} method to provide custom
 * handling for method invocations.
 */
public abstract class AbstractInvocationHandler implements InvocationHandler {
    /**
     * Lookup which allows access to default methods in another package.
     */
    private static final ClassLocal<MethodHandles.Lookup> PRIVATE_LOOKUP = ClassLocal.withInitial(AbstractInvocationHandler::acquireLookup);

    /**
     * Constant for representing no arguments.
     */
    private static final Object[] NO_ARGS = {};

    /**
     * The type for which this invocation handler is defined.
     */
    private final Type definedClass;

    /**
     * Closeable to be invoked when close() is called.
     */
    private Closeable closeable;

    /**
     * Constructs a new invocation handler for the specified type.
     *
     * @param definedClass The type for which the invocation handler is defined.
     */
    protected AbstractInvocationHandler(Type definedClass) {
        this.definedClass = definedClass;
    }

    /**
     * Acquires a MethodHandles.Lookup instance for the specified class.
     *
     * @param c The class to get a MethodHandles.Lookup instance for.
     * @return MethodHandles.Lookup instance.
     */
    @SuppressWarnings("java:S3011") // Justification: Access to private Lookup is required to bind default methods across packages.
    private static MethodHandles.Lookup acquireLookup(Class<?> c) {
        try {
            // try to create one using a constructor
            Constructor<MethodHandles.Lookup> lookupConstructor =
                    MethodHandles.Lookup.class.getDeclaredConstructor(Class.class, Integer.TYPE);
            @SuppressWarnings("deprecation")
            boolean accessible = lookupConstructor.isAccessible();
            if (!accessible) {
                ClassUtil.setAccessible(lookupConstructor);
            }
            return lookupConstructor.newInstance(c, MethodHandles.Lookup.PRIVATE);
        } catch (NoSuchMethodException | InstantiationException | IllegalAccessException | InvocationTargetException | IllegalArgumentException ignored) {
            // Do nothing. Continue below to recover.
        }
        try {
            // Try to grab an internal one,
            final Field field = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            ClassUtil.setAccessible(field);
            return (MethodHandles.Lookup) field.get(null);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            // use the default to produce an error message.
            return MethodHandles.lookup();
        }
    }

    /**
     * Handles method invocations on proxy instances.
     * When {@link #delegate()} returns a non-null backing delegate, {@link Object#equals(Object)}
     * short-circuits reflexivity ({@code proxy == arg}) and forwards other comparisons to the delegate,
     * and {@link Object#hashCode()} forwards to the delegate. Otherwise, the proxy uses reference identity
     * for equality and hashing. The handler supplies the string representation.
     *
     * @param proxy  The proxy instance.
     * @param method The method being called.
     * @param args   The arguments for the method call.
     * @return The result from the method call.
     * @throws Throwable if an error occurs during method invocation.
     */
    @Override
    public final Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Class<?> declaringClass = method.getDeclaringClass();
        if (declaringClass == Object.class) {
            Object delegate = delegate();
            if (method.getName().equals("equals")) {
                if (proxy == args[0])
                    return true;
                return delegate != null && delegate.equals(args[0]);
            }
            if (method.getName().equals("hashCode"))
                return delegate != null ? delegate.hashCode() : System.identityHashCode(proxy);
            return method.invoke(this, args);

        } else if (declaringClass == Closeable.class && method.getName().equals("close")) {
            Closeable.closeQuietly(closeable);
            return null;
        }

        if (args == null)
            args = NO_ARGS;

        Object o = doInvoke(proxy, method, args);
        if (o == null) {
            final Type returnType0 = GenericReflection.getReturnType(method, definedClass);
            Class<?> returnType = returnType0 instanceof Class ? (Class<?>) returnType0 : method.getReturnType();
            if (returnType.isInstance(proxy))
                return proxy; // assume it's a chained method.
            return ObjectUtils.defaultValue(method.getReturnType());
        }
        return o;
    }

    /**
     * Returns the backing delegate for this handler, or {@code null} when no delegate exists.
     * Subclasses that wrap a backing object can override this method so proxy equality short-circuits
     * reflexivity and forwards other comparisons and {@link Object#hashCode()} to the delegate.
     *
     * @return the backing delegate, or {@code null} if this handler has no delegate
     */
    protected Object delegate() {
        return null;
    }

    /**
     * Handles the actual invocation of the method. This method should be overridden by subclasses
     * to implement custom invocation behavior.
     *
     * @param proxy  The proxy instance.
     * @param method The method being called.
     * @param args   The arguments for the method call.
     * @return The result of the method invocation.
     * @throws InvocationTargetException    if the method being called throws an exception.
     * @throws IllegalAccessException       if this {@code InvocationHandler} does not have access to the method.
     * @throws IllegalStateException        if the proxy is in an inappropriate state for the method call.
     * @throws BufferOverflowException      if the buffer overflows during method invocation.
     * @throws BufferUnderflowException     if the buffer underflows during method invocation.
     * @throws IllegalArgumentException     if the method receives illegal arguments.
     * @throws ArithmeticException          if an arithmetic exception occurs during method invocation.
     * @throws InvalidMarshallableException if the object being marshaled is invalid.
     */
    protected abstract Object doInvoke(Object proxy, Method method, Object[] args)
            throws InvocationTargetException, IllegalAccessException, IllegalStateException, BufferOverflowException, BufferUnderflowException, IllegalArgumentException, ArithmeticException, InvalidMarshallableException;

    /**
     * Retrieves the MethodHandle for the specified method on the proxy.
     *
     * @param proxy The proxy instance.
     * @param m     The method to get the handle for.
     * @return The MethodHandle for the specified method on the proxy.
     */
    @SuppressWarnings("WeakerAccess")
    MethodHandle methodHandleForProxy(Object proxy, Method m) {
        try {
            Class<?> declaringClass = m.getDeclaringClass();
            final MethodHandles.Lookup lookup = PRIVATE_LOOKUP.get(declaringClass);
            return lookup
                    .in(declaringClass)
                    .unreflectSpecial(m, declaringClass)
                    .bindTo(proxy);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * Sets a Closeable that should be called when close() is called on this invocation handler.
     *
     * @param closeable The Closeable to be invoked when close() is called.
     */
    public void onClose(Closeable closeable) {
        this.closeable = closeable;
    }
}
