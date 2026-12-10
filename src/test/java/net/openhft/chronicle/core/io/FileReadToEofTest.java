/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FileReadToEofTest {
    @TempDir
    Path directory;

    private byte[] content(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++)
            bytes[i] = (byte) (i * 31 + i / 251);
        return bytes;
    }

    private FileInputStream withHint(byte[] bytes, int hint) throws IOException {
        Path path = Files.write(directory.resolve("input"), bytes);
        return new FileInputStream(path.toFile()) {
            @Override
            public int available() {
                return hint;
            }
        };
    }

    @Test
    void zeroHintReadsTheWholeFileAndClosesIt() throws IOException {
        byte[] expected = content(20003);
        FileInputStream in = withHint(expected, 0);
        assertArrayEquals(expected, IOTools.readAsBytes(in));
        assertFalse(in.getFD().valid());
    }

    @Test
    void partialHintJoinsThePrefixAndSeveralTailChunks() throws IOException {
        byte[] expected = content(29013);
        assertArrayEquals(expected, IOTools.readAsBytes(withHint(expected, 1025)));
    }

    @Test
    void earlyEofReturnsOnlyTheBytesActuallyRead() throws IOException {
        byte[] expected = content(17);
        assertArrayEquals(expected, IOTools.readAsBytes(withHint(expected, 40)));
        assertArrayEquals(new byte[0], IOTools.readAsBytes(withHint(new byte[0], 0)));
    }

    @Test
    void resumesAfterZeroProgressInPrefixAndTail() throws IOException {
        byte[] expected = content(19001);
        Path path = Files.write(directory.resolve("short-reads"), expected);
        try (FileInputStream in = new FileInputStream(path.toFile()) {
            int zeroReads;

            @Override
            public int available() {
                return 17;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                if (zeroReads == 0 || (zeroReads == 1 && len > 17)) {
                    zeroReads++;
                    return 0;
                }
                return super.read(b, off, Math.min(53, len));
            }
        }) {
            assertArrayEquals(expected, IOTools.readAsBytes(in));
        }
    }

    @Test
    void failedTailReadClosesTheFile() throws IOException {
        Path path = Files.write(directory.resolve("failure"), content(50));
        IOException failure = new IOException("tail read");
        FileInputStream in = new FileInputStream(path.toFile()) {
            @Override
            public int available() {
                return 0;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                throw failure;
            }
        };
        assertSame(failure, assertThrows(IOException.class, () -> IOTools.readAsBytes(in)));
        assertFalse(in.getFD().valid());
    }

    @Test
    void readsLinuxProcessStatus() throws IOException {
        Path status = Paths.get("/proc/self/status");
        assumeTrue(Files.isReadable(status));
        byte[] data = IOTools.readAsBytes(new FileInputStream(status.toFile()));
        assertTrue(new String(data, StandardCharsets.US_ASCII).startsWith("Name:"));
    }
}
