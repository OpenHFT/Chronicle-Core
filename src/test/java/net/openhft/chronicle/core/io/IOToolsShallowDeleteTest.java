/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins the documented contract of {@link IOTools#shallowDeleteDirWithFiles(java.io.File)}:
 * the root, its files and its immediate subdirectories with their files are deleted.
 */
class IOToolsShallowDeleteTest {
    @TempDir
    Path temporary;

    @Test
    void deletesImmediateSubdirectoriesWithTheirFiles() throws IOException {
        Path root = Files.createDirectory(temporary.resolve("root"));
        Path sub = Files.createDirectory(root.resolve("sub"));
        Files.write(sub.resolve("data.txt"), new byte[]{42});
        Files.write(root.resolve("top.txt"), new byte[]{42});

        assertTrue(IOTools.shallowDeleteDirWithFiles(root.toFile()));

        assertFalse(Files.exists(sub, LinkOption.NOFOLLOW_LINKS), "the first-layer directory is deleted");
        assertFalse(Files.exists(root, LinkOption.NOFOLLOW_LINKS));
    }

    @Test
    void stringOverloadDeletesImmediateSubdirectories() throws IOException {
        Path root = Files.createDirectory(temporary.resolve("root"));
        Path sub = Files.createDirectory(root.resolve("sub"));
        Files.write(sub.resolve("data.txt"), new byte[]{42});

        assertTrue(IOTools.shallowDeleteDirWithFiles(root.toString()));

        assertFalse(Files.exists(root, LinkOption.NOFOLLOW_LINKS));
    }

    @Test
    void missingRootReturnsFalse() {
        assertFalse(IOTools.shallowDeleteDirWithFiles(temporary.resolve("missing").toFile()));
    }

    @Test
    void throwsAssertionErrorForNestedDirectory() throws IOException {
        Path root = Files.createDirectory(temporary.resolve("root"));
        Path nested = Files.createDirectories(root.resolve("sub").resolve("nested"));
        Path nestedFile = Files.write(nested.resolve("data.txt"), new byte[]{42});
        Path childFile = Files.write(nested.getParent().resolve("child.txt"), new byte[]{7});
        Path top = Files.write(root.resolve("top.txt"), new byte[]{42});

        assertThrows(AssertionError.class, () -> IOTools.shallowDeleteDirWithFiles(root.toFile()));

        assertArrayEquals(new byte[]{42}, Files.readAllBytes(nestedFile));
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(top), "root files are deleted only after all subdirectories");
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(childFile));
        assertTrue(Files.isDirectory(root));
    }
}
