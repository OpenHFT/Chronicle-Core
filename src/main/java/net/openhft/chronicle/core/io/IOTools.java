/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.io;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.OS;
import net.openhft.chronicle.core.cleaner.CleanerServiceLocator;
import net.openhft.chronicle.core.internal.util.DirectBufferUtil;
import net.openhft.chronicle.core.util.Time;
import org.jetbrains.annotations.NotNull;
import sun.nio.ch.IOStatus;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.Socket;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static net.openhft.chronicle.core.io.Closeable.closeQuietly;

/**
 * Utility methods for common IO tasks used throughout the tests and tools.
 * <p>
 * Methods are grouped by purpose:
 * <ul>
 *     <li><em>File operations</em> such as directory deletion and temporary file creation.</li>
 *     <li><em>Resource loading</em> utilities for locating and reading files.</li>
 *     <li><em>Buffer handling</em> helpers for working with {@link ByteBuffer} instances.</li>
 * </ul>
 * Typical usage is to call {@link #deleteDirWithFilesOrThrow(File...)} before a
 * test starts to ensure any previous state has been removed.
 */
public final class IOTools {
    public static final int IOSTATUS_INTERRUPTED = IOStatus.INTERRUPTED;
    private static final Map<Class<?>, AtomicInteger> COUNTER_MAP = new ConcurrentHashMap<>();
    private static final Set<String> CLOSED_MESSAGES =
            new HashSet<>(
                    Arrays.asList(
                            // isAWindowsEstablishedConnectionAbortedException
                            "An established connection was aborted by the software in your host machine",
                            // isAWindowsConnectionResetException
                            "An existing connection was forcibly closed by the remote host",
                            // isAnOSXBrokenPipeException
                            "Broken pipe",
                            // on Windows
                            "Broken pipe (Write failed)",
                            // isALinuxJava13OrGreaterConnectionResetException
                            "Connection reset",
                            // isALinuxJava12OrLessConnectionResetException
                            "Connection reset by peer",
                            // macOS reports this variant when a write detects the reset
                            "Connection reset by peer (Write failed)",
                            "Connection reset by peer: socket write error",
                            "Remotely Closed",
                            // Timeout of a WinSock write on Windows
                            "Software caused connection abort: socket write error",
                            // If you attempt to write to a closed socket
                            "Socket is closed",
                            // If you attempt to write to a closed stream
                            "Stream is closed",
                            // Non socket messages e.g. InflaterInputStream
                            "Stream closed"
                    )
            );

    // Suppresses default constructor, ensuring non-instantiability.
    private IOTools() {
    }

    /**
     * Tests whether an exception was thrown because a network channel was
     * already closed.
     * <p>
     * The check compares the message against a set of operating system specific
     * texts. It is therefore best-efforts and may return {@code false} even when
     * the connection is gone. It is intended only to quieten logging once the
     * application has detected a disconnect.
     *
     * @param e candidate exception
     * @return {@code true} if the message matches a known closed connection error
     */
    public static boolean isClosedException(Exception e) {
        Language.warnOnce();
        return e instanceof IOException
                && (CLOSED_MESSAGES.contains(e.getMessage())
                || e.getClass().getName().contains("Close"));
    }

    // File operations

    /**
     * Deletes the path using the depth and link rules of {@link #shallowDeleteDirWithFiles(File)}.
     *
     * @param directory directory or link to remove
     * @return true if the root entry was deleted
     * @throws AssertionError if a real directory occurs more than one level below the root
     * @throws IORuntimeException if removing a root symbolic link raises an I/O error
     */
    public static boolean shallowDeleteDirWithFiles(@NotNull String directory) throws IORuntimeException {
        return shallowDeleteDirWithFiles(new File(directory));
    }

    /**
     * Deletes the directory, its files and one level of subdirectories with their files.
     * Symbolic links are removed as directory entries. Their targets are preserved.
     * A root link is itself removed, even when its target is a directory.
     * <p>
     * If an immediate subdirectory contains a real directory, the call throws before deleting
     * files in that subdirectory or files directly under the root. Earlier siblings in
     * {@link File#listFiles()} order may already have been deleted.
     *
     * @param dir directory or link to remove
     * @return true if the root entry was deleted, false if its contents could not be listed
     *         or the root could not be deleted (for example, because an entry remains)
     * @throws AssertionError if a real directory occurs more than one level below the root
     * @throws IORuntimeException if removing a root symbolic link raises an I/O error
     */
    public static boolean shallowDeleteDirWithFiles(@NotNull File dir) throws IORuntimeException {
        return deleteDirWithFiles(dir, 1);
    }

    /**
     * Deletes each supplied directory and its contents. This is commonly used
     * by tests to clear previous output before recreating files.
     */
    public static boolean deleteDirWithFiles(@NotNull String... dirs) throws IORuntimeException {
        boolean result = true;
        for (String dir : dirs) {
            boolean r = deleteDirWithFiles(dir, 20);
            result &= r;
        }
        return result;
    }

    /**
     * Attempts deletion using {@link #deleteDirWithFiles(File, int)} with a depth of {@code maxDepth}.
     *
     * @param dir directory or link to remove
     * @param maxDepth permitted number of directory levels below the root
     * @return true if the root entry was deleted
     * @throws AssertionError if a real directory occurs below the permitted depth
     * @throws IORuntimeException if removing a root symbolic link raises an I/O error
     */
    public static boolean deleteDirWithFiles(@NotNull String dir, int maxDepth) throws IORuntimeException {
        return deleteDirWithFiles(new File(dir), maxDepth);
    }

    /**
     * Attempts deletion using {@link #deleteDirWithFiles(File, int)} with a depth of {@code 20}.
     *
     * @param dir directory or link to remove
     * @return true if the root entry was deleted
     * @throws AssertionError if a real directory occurs below the permitted depth
     * @throws IORuntimeException if removing a root symbolic link raises an I/O error
     */
    public static boolean deleteDirWithFiles(@NotNull File dir) throws IORuntimeException {
        return deleteDirWithFiles(dir, 20);
    }

    /**
     * Attempts to delete a directory and its files without traversing symbolic links.
     * Links, including a root link, are deleted as entries. Their targets are preserved.
     * A failure to list the root or delete it produces a false return. Deletion of sibling
     * entries continues after an I/O error when deleting an entry.
     *
     * @param dir      The directory or symbolic link to be deleted
     * @param maxDepth The maximum number of directory levels below the root
     * @return true if deletion is successful, false otherwise
     * @throws AssertionError if a real directory is encountered below the permitted depth
     * @throws IORuntimeException if removing a root symbolic link raises an I/O error
     */
    public static boolean deleteDirWithFiles(@NotNull File dir, int maxDepth) throws IORuntimeException {
        //! A root link must be removed before listFiles can enumerate its target, including for dangling links.
        if (Files.isSymbolicLink(dir.toPath())) {
            try {
                return Files.deleteIfExists(dir.toPath());
            } catch (IOException e) {
                throw new IORuntimeException(e);
            }
        }
        final File[] entries = dir.listFiles();
        if (entries == null) return false;
        //! Keep the existing depth check for real directories; a link is a leaf even when its target is a directory.
        Stream.of(entries).filter(f -> Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS)).forEach(f -> {
            if (maxDepth < 1) {
                throw new AssertionError("Contains directory " + f);
            } else {
                deleteDirWithFiles(f, maxDepth - 1);
            }
        });
        Stream.of(entries).forEach(f -> {
            try {
                Files.delete(f.toPath());
            } catch (NoSuchFileException fe) {
                // ignored
            } catch (IOException e) {
                Jvm.debug().on(Closeable.class, "Failed to delete " + f, e);
            }
        });
        return dir.delete();
    }

    /**
     * Removes the supplied directories and throws if any remain. Tests usually
     * invoke this at start-up to clean the output of a previous run.
     *
     * @param dirs directories to remove
     */
    public static void deleteDirWithFilesOrThrow(@NotNull String... dirs) throws IORuntimeException {
        final File[] files = Arrays.stream(dirs).map(File::new).toArray(File[]::new);
        deleteDirWithFilesOrThrow(files);
    }

    /**
     * Variant accepting {@link File} objects. Behaviour matches the
     * string-based method.
     *
     * @param dirs directories to remove
     */
    public static void deleteDirWithFilesOrThrow(@NotNull File... dirs) throws IORuntimeException {
        for (File dir : dirs) {
            if (!deleteDirWithFiles(dir) && dir.exists())
                throw new AssertionError("Could not delete " + dir);
        }
    }

    /**
     * Polls until the supplied directory disappears or the timeout elapses.
     * Useful when another process might still hold a handle to a file.
     *
     * @param timeoutMs maximum time in milliseconds to wait
     * @param dir       directory to remove
     * @throws AssertionError if the directory remains after the timeout
     */
    public static void deleteDirWithFilesOrWait(long timeoutMs, @NotNull File dir) {
        long startTs = System.currentTimeMillis();

        do {
            if (deleteDirWithFiles(dir))
                return;

            if (dir.exists())
                Jvm.pause(50);
            else
                return;
        } while (System.currentTimeMillis() - startTs < timeoutMs);

        throw new AssertionError("Failed to delete dir " + dir + " within " + timeoutMs + "ms");
    }

    /**
     * Writes the given byte array to a file with the specified name.
     *
     * @param filename The name of the file to write to
     * @param bytes    The byte array to write to the file
     * @throws IOException If an I/O error occurs
     */
    public static void writeFile(@NotNull String filename, byte @NotNull [] bytes) throws IOException {
        try (@NotNull OutputStream out0 = new FileOutputStream(filename)) {
            OutputStream out = out0;
            if (filename.endsWith(".gz"))
                out = new GZIPOutputStream(out);
            out.write(bytes);
            out.close();
        }
    }

    /**
     * Ensures that directory is absent or deleted, awaits for given timeout if necessary.
     *
     * @param clazz file to use to determine the class loader.
     * @param name  Name of the file to find.
     * @return URL of the file.
     * @throws FileNotFoundException if the file is not found.
     */
    @NotNull
    public static URL urlFor(Class<?> clazz, String name) throws FileNotFoundException {
        return urlFor(clazz.getClassLoader(), name);
    }

    /**
     * Ensures that directory is absent or deleted, awaits for given timeout if necessary.
     *
     * @param classLoader Class loader to use to find the file.
     * @param name        Name of the file to find.
     * @return URL of the file.
     * @throws FileNotFoundException if the file is not found.
     */
    @NotNull
    public static URL urlFor(ClassLoader classLoader, String name) throws FileNotFoundException {
        URL url = classLoader.getResource(name);
        if (url == null && name.startsWith("/"))
            url = classLoader.getResource(name.substring(1));
        if (url == null)
            url = classLoader.getResource(name + ".gz");
        if (url == null && new File(name).exists())
            try {
                //! URI encoding keeps filename characters such as '#' out of the URL fragment without resolving links.
                url = Paths.get(name).toAbsolutePath().toUri().toURL();
            } catch (MalformedURLException e) {
                FileNotFoundException fnfe = new FileNotFoundException(name);
                fnfe.initCause(e);
                throw fnfe;
            }
        if (url == null)
            throw new FileNotFoundException(name);
        return url;
    }

    /**
     * Creates and returns a new InputStream from the provided {@code url}.
     * <p>
     * It is up to the caller to close the returned InputStream after being used.
     * If this method throws, no resources remain open.
     *
     * <p>Gzip detection uses {@link URL#getPath()} so that a query string
     * (for example, {@code .../foo.gz?token=abc}) does not defeat the suffix
     * match. Unexpected throwables from {@link GZIPInputStream}'s constructor
     * (for example, {@link OutOfMemoryError}) are deliberately allowed to
     * propagate after the underlying stream has been closed; they are not
     * silently swallowed.
     *
     * @param url to create an InputStream from
     * @return an InputStream
     * @throws IOException if the URL cannot be opened
     */
    // Ownership transfers on success; every close failure must be suppressed behind the original error.
    @SuppressWarnings({"java:S2095", "java:S1181"})
    public static InputStream open(URL url) throws IOException {
        final InputStream in = url.openStream();
        if (url.getPath().endsWith(".gz")) {
            try {
                return new GZIPInputStream(in);
            } catch (IOException | RuntimeException | Error t) {
                try {
                    in.close();
                } catch (Throwable closeFailure) {
                    if (closeFailure != t)
                        t.addSuppressed(closeFailure);
                }
                throw t;
            }
        }
        return in;
    }

    /**
     * This method first looks for the file in the classpath. If this is not found it
     * appends the suffix .gz and looks again in the classpath to see if it is present.
     * If it is still not found it looks for the file on the file system. If it not found
     * it appends the suffix .gz and looks again on the file system.
     * If it still not found a FileNotFoundException is thrown.
     *
     * @param clazz file to use to determine the class loader.
     * @param name  Name of the file
     * @return A byte[] containing the contents of the file
     * @throws IOException FileNotFoundException thrown if file is not found
     */
    public static byte[] readFile(Class<?> clazz, @NotNull String name) throws IOException {
        URL url = urlFor(clazz, name);
        // readAsBytes closes the stream
        InputStream is = open(url);

        return readAsBytes(is);
    }

    /**
     * Reads a finite stream to end of input and closes it.
     * <p>
     * A file stream's {@link InputStream#available()} is an initial size estimate.
     * Reading a pipe waits for its writer to close. The complete content must fit in a byte array.
     *
     * @param is The input stream to read data from
     * @return A byte array containing the data read from the input stream
     * @throws IOException If an I/O error occurs
     */
    public static byte[] readAsBytes(InputStream is) throws IOException {
        if (is instanceof FileInputStream) {
            try (FileInputStream fis = (FileInputStream) is) {
                byte[] prefix = new byte[fis.available()];
                int used = 0;
                while (used < prefix.length) {
                    int count = readFileChunk(fis, prefix, used, prefix.length - used);
                    if (count < 0)
                        return Arrays.copyOf(prefix, used);
                    used += count;
                }
                int next = fis.read();
                if (next < 0)
                    return prefix;

                byte[] chunk = new byte[8192];
                int capacity = (int) Math.min(Integer.MAX_VALUE, (long) used + chunk.length);
                ByteArrayOutputStream out = new ByteArrayOutputStream(capacity);
                out.write(prefix);
                out.write(next);
                for (int count; (count = readFileChunk(fis, chunk, 0, chunk.length)) >= 0; )
                    out.write(chunk, 0, count);
                return out.toByteArray();
            }
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(512, is.available()))) {
            byte[] bytes = new byte[1024];
            for (int len; (len = is.read(bytes)) > 0; )
                out.write(bytes, 0, len);
            return out.toByteArray();
        } finally {
            closeQuietly(is);
        }
    }

    // Called with a positive length. A file stream subclass can occasionally report no progress.
    private static int readFileChunk(FileInputStream in, byte[] buffer, int offset, int length) throws IOException {
        int count = in.read(buffer, offset, length);
        if (count != 0)
            return count;
        int next = in.read();
        if (next < 0)
            return -1;
        buffer[offset] = (byte) next;
        return 1;
    }

    /**
     * Creates a temporary name for a file by appending the system's current
     * nanosecond time to the file name.
     *
     * @param filename The original file name
     * @return A temporary file name
     */
    @NotNull
    public static String tempName(@NotNull String filename) {
        int ext = filename.lastIndexOf('.');
        if (ext > 0 && ext > filename.length() - 5) {
            return filename.substring(0, ext) + System.nanoTime() + filename.substring(ext);
        }
        return filename + System.nanoTime();
    }

    /**
     * Creates a directory at the specified path, including any necessary
     * but nonexistent parent directories.
     *
     * @param dir The path of the directory to create
     * @throws IOException If an I/O error occurs
     */
    public static void createDirectories(Path dir) throws IOException {
        if (dir == null || dir.getNameCount() == 0 || Files.isDirectory(dir))
            return;
        createDirectories(dir.getParent());
        try {
            Files.createDirectory(dir);
        } catch (FileAlreadyExistsException e) {
            if (Files.isSymbolicLink(dir))
                throw new IOException("Symbolic link from " + dir + " to " + Files.readSymbolicLink(dir) + " is broken", e);
            if (Files.isRegularFile(dir))
                throw new IOException("Cannot create a directory with the same name as a file " + dir, e);
        } catch (AccessDeniedException e) {
            if (!dir.toFile().canWrite())
                throw new IOException("Cannot write to " + dir, e);
        }
    }

    /**
     * Gets the atomic counter associated with a specific class.
     *
     * @param type The class for which to get the counter
     * @return An AtomicInteger that is the counter for the specified class
     */
    static AtomicInteger counter(final Class<?> type) {
        return COUNTER_MAP.computeIfAbsent(type, k -> new AtomicInteger());
    }

    /**
     * Creates a temporary file in a temporary directory with the specified name.
     *
     * @param s The name of the temporary file to create
     * @return The temporary file that was created
     */
    public static File createTempFile(String s) {
        Path path = Paths.get(OS.getTarget(), s + "-" + Time.uniqueId() + ".tmp");
        // make the directory
        try {
            Files.createDirectories(path.getParent());
        } catch (IOException e) {
            throw new IORuntimeException(e);
        }
        File file = path.toFile();
        file.deleteOnExit();
        return file;
    }

    /**
     * Creates a temporary directory with the specified name.
     *
     * @param s The name of the temporary directory to create
     * @return The path to the temporary directory that was created
     */
    public static Path createTempDirectory(String s) {
        Path path = Paths.get(OS.getTarget(), s + "-" + Time.uniqueId() + ".tmp");
        // make the directory
        try {
            Files.createDirectories(path);
        } catch (IOException e) {
            throw new IORuntimeException(e);
        }
        return path;
    }

    /**
     * Stops the monitoring of the specified object.
     *
     * @param t The object to stop monitoring
     */
    public static void unmonitor(final Object t) {
        Monitorable.unmonitor(t);
    }

    // Buffer handling

    /**
     * Calls the system's Cleaner Service to clean the given ByteBuffer.
     *
     * @param bb The ByteBuffer to clean
     */
    public static void clean(ByteBuffer bb) {
        CleanerServiceLocator.cleanerService().clean(bb);
    }

    /**
     * Checks if a ByteBuffer is a direct buffer.
     *
     * @param byteBuffer The ByteBuffer to check
     * @return true if the ByteBuffer is a direct buffer, false otherwise
     */
    public static boolean isDirectBuffer(ByteBuffer byteBuffer) {
        return byteBuffer.isDirect();
    }

    /**
     * Gets the memory address of the given ByteBuffer.
     *
     * @param byteBuffer The ByteBuffer for which to get the memory address
     * @return The memory address of the ByteBuffer
     */
    public static long addressFor(ByteBuffer byteBuffer) {
        return DirectBufferUtil.addressOrThrow(byteBuffer);
    }

    /**
     * Normalizes an I/O operation status code.
     *
     * @param n The I/O status code to normalize
     * @return The normalized I/O status code
     */
    public static int normaliseIOStatus(int n) {
        return IOStatus.normalize(n);
    }

    // has to be moved to another class to avoid a live lock
    @NotNull
    static Runnable close3(SocketChannel sc, SocketChannel s2) {
        return () -> {
            Jvm.pause(50);
            System.out.println("Close " + sc);
            closeQuietly(sc);
            Jvm.pause(10);
            closeQuietly(s2);
        };
    }

    // has to be moved to another class to avoid a live lock
    @NotNull
    static Runnable close4(SocketChannel sc, SocketChannel s2, Thread main) {
        return () -> {
            Jvm.pause(50);
            main.interrupt();
            Jvm.pause(10);
            closeQuietly(sc);
            closeQuietly(s2);
        };
    }

    /**
     * Best-effort cleanup of a child {@link Process}: waits up to one second
     * for the process to exit, calls {@link Process#destroy()}, waits up to
     * another second, and finally escalates to {@link Process#destroyForcibly()}
     * if the child is still alive. When destruction is needed the pipe streams
     * are closed so file descriptors are not held until the {@link Process}
     * object is reaped. If the current thread is interrupted while waiting,
     * the interrupt flag is restored before destruction is attempted.
     *
     * @param process the child process to tear down; must not be {@code null}
     */
    public static void destroyProcess(@NotNull Process process) {
        Objects.requireNonNull(process, "process");
        if (waitForProcess(process))
            return;
        closeQuietly(
                process.getOutputStream(),
                process.getInputStream(),
                process.getErrorStream());
        process.destroy();
        if (!waitForProcess(process))
            process.destroyForcibly();
    }

    private static boolean waitForProcess(@NotNull Process process) {
        try {
            if (process.waitFor(1, TimeUnit.SECONDS))
                return true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
        return false;
    }

    // Keep the worker lambda outside Language: its class initialiser waits for this worker,
    // so a worker method on Language would deadlock on the class initialisation lock.
    // Propagate all worker failures, including Errors, back to the initialising caller.
    @SuppressWarnings({"java:S3398", "java:S1181"})
    private static void collectRegionalMessages() {
        // The interrupted-channel probe must never interrupt an application thread.
        Throwable[] failure = {null};
        Thread collector = new Thread(() -> {
            try {
                addRegionalMessages();
            } catch (Throwable t) {
                failure[0] = t;
            }
        }, "chronicle-io-locale");
        collector.setDaemon(true);
        collector.start();
        boolean interrupted = false;
        try {
            while (collector.isAlive()) {
                try {
                    collector.join();
                } catch (InterruptedException e) {
                    interrupted = true;
                    collector.interrupt();
                }
            }
        } finally {
            if (interrupted)
                Thread.currentThread().interrupt();
        }
        if (failure[0] instanceof IOException) {
            Jvm.warn().on(IOTools.class,
                    "Running under non-English locale '" + Locale.getDefault().getLanguage() +
                            "', transient exceptions will be reported with higher level than necessary.", failure[0]);
        } else if (failure[0] != null) {
            throw Jvm.rethrow(failure[0]);
        }
    }

    private static void addRegionalMessages() throws IOException {
        try (ServerSocketChannel ssc = ServerSocketChannel.open()) {
            ssc.bind(new InetSocketAddress(0));
            final int port = ssc.socket().getLocalPort();
            final InetSocketAddress address = new InetSocketAddress("localhost", port);
            try (Socket s = new Socket("localhost", port);
                 SocketChannel s2 = ssc.accept()) {
                final OutputStream os = s.getOutputStream();
                closeQuietly(s2);
                final byte[] bytes = new byte[512];
                try {
                    for (int i = 0; i < 100; i++) {
                        os.write(bytes);
                    }
                } catch (IOException ioe) {
                    CLOSED_MESSAGES.add(ioe.getMessage());
                } finally {
                    closeQuietly(s);
                }
                try {
                    s.getOutputStream().write(bytes);
                } catch (IOException ioe) {
                    CLOSED_MESSAGES.add(ioe.getMessage());
                }
            }
            try (Socket s = new Socket("localhost", port);
                 SocketChannel s2 = ssc.accept()) {
                assert s2 != null;
                OutputStream os = s.getOutputStream();
                os.close();
                os.write(1);
            } catch (IOException ioe) {
                CLOSED_MESSAGES.add(ioe.getMessage());
            }
            ByteBuffer bytes = ByteBuffer.allocateDirect(1024);
            try (SocketChannel sc = SocketChannel.open(address);
                 SocketChannel s2 = ssc.accept()) {
                assert s2 != null;
                try {
                    for (int i = 0; i < 100; i++) {
                        bytes.clear();
                        sc.write(bytes);
                    }
                } catch (IOException ioe) {
                    CLOSED_MESSAGES.add(ioe.getMessage());
                }
            }
            try (SocketChannel sc = SocketChannel.open(address);
                 SocketChannel s2 = ssc.accept()) {
                Thread t = new Thread(close3(sc, s2), "close~3");
                t.setDaemon(true);
                t.start();
                try {
                    for (int i = 0; i < 10000; i++) {
                        bytes.clear();
                        final int write = sc.write(bytes);
                        assert write > 0;
                    }
                } catch (IOException ioe) {
                    CLOSED_MESSAGES.add(ioe.getMessage());
                }
            }
            try (SocketChannel sc = SocketChannel.open(address);
                 SocketChannel s2 = ssc.accept()) {
                Thread main = Thread.currentThread();
                Thread t = new Thread(close4(sc, s2, main), "close~4");
                t.setDaemon(true);
                t.start();
                try {
                    for (int i = 0; i < 10000; i++) {
                        bytes.clear();
                        final int write = sc.write(bytes);
                        assert write > 0;
                    }
                } catch (IOException ioe) {
                    CLOSED_MESSAGES.add(ioe.getMessage());
                }
            }
        }
    }

    private static final class Language {
        static {
            if (!Locale.getDefault().getLanguage().equals(Locale.ENGLISH.getLanguage()))
                collectRegionalMessages();
        }


        @SuppressWarnings("EmptyMethod")
        static void warnOnce() {
            // required to trigger the static block
        }
    }
}
