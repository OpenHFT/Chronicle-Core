/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.io.Closeable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bounded Windows process enumeration. Only a complete, successful enumeration
 * can establish absence: access denial, malformed output and timeout are unknown.
 */
public final class WindowsProcessProbe {
    // Cap tasklist output so verbose or corrupt responses cannot allocate unbounded memory.
    private static final int MAX_OUTPUT = 1024 * 1024;
    // Use possessive quantifiers (*+) to keep matching iterative; greedy repetition
    // overflows the regex stack on long CSV fields below MAX_OUTPUT.
    private static final Pattern ROW = Pattern.compile(
            "\"(?:[^\"]|\"\")*+\",\"([0-9]+)\",\"(?:[^\"]|\"\")*+\",\"[0-9]+\",\"(?:[^\"]|\"\")*+\"");

    public enum Result { ALIVE, DEAD, UNKNOWN }

    private enum UnknownReason {
        INTERRUPTED, DEADLINE, OUTPUT_LIMIT, NONZERO_EXIT, IO_FAILURE, ACCESS_DENIED, INVALID_OUTPUT
    }

    private WindowsProcessProbe() {
    }

    public static Result query(long pid) {
        // Enumerate CSV rows directly because filtered no-match responses are localized prose.
        return query(pid, TimeUnit.SECONDS.toNanos(5), () -> tasklistCommand(System.getenv("SystemRoot")).start());
    }

    static ProcessBuilder tasklistCommand(String systemRoot) throws IOException {
        // Resolve tasklist.exe strictly under an absolute SystemRoot to avoid loading a binary
        // from the working directory or PATH; fail as UNKNOWN if unavailable.
        if (systemRoot == null || !new File(systemRoot).isAbsolute())
            throw new IOException("SystemRoot must name an absolute Windows directory");
        File executable = new File(new File(systemRoot, "System32"), "tasklist.exe");
        return new ProcessBuilder(executable.getPath(), "/FO", "CSV", "/NH").redirectErrorStream(true);
    }

    static Result query(long pid, long timeoutNanos, Starter starter) {
        Process process = null;
        long started = System.nanoTime();
        try {
            process = starter.start();
            InputStream input = process.getInputStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (;;) {
                // Check interruption explicitly because buffered output or an already-exited child
                // can bypass waitFor() and its InterruptedException.
                if (Thread.currentThread().isInterrupted())
                    return unknown(pid, UnknownReason.INTERRUPTED);
                // Enforce the collection deadline to avoid blocking indefinitely on a stalled or trickling pipe.
                if (System.nanoTime() - started >= timeoutNanos)
                    return unknown(pid, UnknownReason.DEADLINE);
                int available = input.available();
                if (available > 0) {
                    int read = input.read(buffer, 0, Math.min(available, buffer.length));
                    if (read > 0) {
                        if (output.size() + read > MAX_OUTPUT)
                            return unknown(pid, UnknownReason.OUTPUT_LIMIT);
                        output.write(buffer, 0, read);
                    }
                } else if (!process.isAlive()) {
                    // Drain output that arrived between the availability and exit checks before classifying.
                    if (input.available() > 0)
                        continue;
                    if (process.exitValue() != 0)
                        return unknown(pid, UnknownReason.NONZERO_EXIT);
                    return parse(pid, new String(output.toByteArray(), StandardCharsets.US_ASCII));
                } else {
                    long remaining = timeoutNanos - (System.nanoTime() - started);
                    if (remaining <= 0)
                        return unknown(pid, UnknownReason.DEADLINE);
                    process.waitFor(Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(10)), TimeUnit.NANOSECONDS);
                }
            }
        } catch (IOException | SecurityException failure) {
            // Treat failed queries and interruptions as UNKNOWN so we never authorise lock recovery without proof.
            return unknown(pid, failure instanceof SecurityException ? UnknownReason.ACCESS_DENIED : UnknownReason.IO_FAILURE, failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return unknown(pid, UnknownReason.INTERRUPTED);
        } finally {
            if (process != null)
                destroyAndClose(process);
        }
    }

    private static void destroyAndClose(Process process) {
        // On Windows, destroying a process does not close its pipe handles.
        // Terminate writers before closing all streams, without waiting for exit.
        try {
            process.destroyForcibly();
        } finally {
            Closeable.closeQuietly(process.getInputStream(), process.getErrorStream(), process.getOutputStream());
        }
    }

    static Result parse(long pid, String output) {
        // Match exact PIDs rather than substrings, which can collide with image names, sizes, or other PIDs.
        // Validate every nonblank row so malformed output cannot be mistaken for confirmed absence.
        boolean found = false;
        boolean any = false;
        for (String line : output.split("\\r?\\n")) {
            if (line.trim().isEmpty())
                continue;
            Matcher row = ROW.matcher(line.trim());
            if (!row.matches())
                return unknown(pid, UnknownReason.INVALID_OUTPUT);
            any = true;
            try {
                found |= Long.parseLong(row.group(1)) == pid;
            } catch (NumberFormatException malformedPid) {
                return unknown(pid, UnknownReason.INVALID_OUTPUT);
            }
        }
        if (!any)
            return unknown(pid, UnknownReason.INVALID_OUTPUT);
        return found ? Result.ALIVE : Result.DEAD;
    }

    private static Result unknown(long pid, UnknownReason reason) {
        return unknown(pid, reason, null);
    }

    private static Result unknown(long pid, UnknownReason reason, Throwable failure) {
        // Log at DEBUG to preserve the reason for skipped lock recovery without spamming WARN in polling loops.
        try {
            if (Jvm.isDebugEnabled(WindowsProcessProbe.class))
                Jvm.debug().on(WindowsProcessProbe.class,
                        "Process " + pid + " liveness UNKNOWN: " + reason + "; treating as alive", failure);
        } catch (RuntimeException ignored) {
            // Never let a faulty logging handler override UNKNOWN or skip cleanup.
        }
        return Result.UNKNOWN;
    }

    @FunctionalInterface
    interface Starter {
        Process start() throws IOException;
    }
}
