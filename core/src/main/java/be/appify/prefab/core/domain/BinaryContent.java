package be.appify.prefab.core.domain;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;

/**
 * The content of a {@link Binary}: bytes that can be read as often as needed.
 *
 * <p>Prefab creates content from what it reads from the database and from uploads, so applications rarely create one
 * themselves; use {@link #of(byte[])} or {@link #of(Path)} when they do. How the content is held is not part of the
 * contract: Prefab keeps it in memory today and may load it lazily or from another store in a later 1.x release,
 * without changing this type's methods. Applications call this type; they never implement or subclass it.
 *
 * <p>Two contents are equal when their bytes are equal, whichever way they are held. Content read from the JSON form
 * of a {@link Binary} only knows its size: opening it throws an {@link IllegalStateException}, and it equals only
 * such content of the same size.
 */
public final class BinaryContent {
    private final Source source;

    private BinaryContent(Source source) {
        this.source = source;
    }

    /**
     * Creates content held in memory. The array is copied.
     *
     * @param bytes the content
     * @return the content
     */
    public static BinaryContent of(byte[] bytes) {
        return new BinaryContent(new InMemory(bytes.clone()));
    }

    /**
     * Creates content read from a file whenever it is opened. The file stays owned by the caller: Prefab never moves
     * or deletes it, and reads it completely when the {@link Binary} is stored.
     *
     * @param file the file holding the content
     * @return the content
     */
    public static BinaryContent of(Path file) {
        return new BinaryContent(new FileBacked(Objects.requireNonNull(file, "file")));
    }

    static BinaryContent detached(long size) {
        return new BinaryContent(new Detached(size));
    }

    /**
     * The number of bytes of the content.
     *
     * @return the size in bytes
     * @throws UncheckedIOException if the size of a file-backed content cannot be read
     */
    public long size() {
        return source.size();
    }

    /**
     * Opens the content. Every call returns a new stream that the caller closes.
     *
     * @return a stream over the content
     * @throws IOException if the content cannot be read
     * @throws IllegalStateException if the content was read from JSON and is not available
     */
    public InputStream openStream() throws IOException {
        return source.openStream();
    }

    /**
     * Reads the complete content into a new array.
     *
     * @return a copy of the content
     * @throws UncheckedIOException if the content cannot be read
     * @throws IllegalStateException if the content was read from JSON and is not available
     */
    public byte[] bytes() {
        return source.bytes();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BinaryContent that) || size() != that.size()) {
            return false;
        }
        if (source instanceof Detached || that.source instanceof Detached) {
            return source.equals(that.source);
        }
        return Arrays.equals(source.bytes(), that.source.bytes());
    }

    @Override
    public int hashCode() {
        return source instanceof Detached ? Long.hashCode(size()) : Arrays.hashCode(source.bytes());
    }

    @Override
    public String toString() {
        return "BinaryContent[" + size() + " bytes]";
    }

    private sealed interface Source permits InMemory, FileBacked, Detached {
        long size();

        InputStream openStream() throws IOException;

        byte[] bytes();
    }

    private record InMemory(byte[] content) implements Source {
        @Override
        public long size() {
            return content.length;
        }

        @Override
        public InputStream openStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public byte[] bytes() {
            return content.clone();
        }
    }

    private record FileBacked(Path file) implements Source {
        @Override
        public long size() {
            try {
                return Files.size(file);
            } catch (IOException e) {
                throw new UncheckedIOException("Could not read the size of " + file, e);
            }
        }

        @Override
        public InputStream openStream() throws IOException {
            return Files.newInputStream(file);
        }

        @Override
        public byte[] bytes() {
            try {
                return Files.readAllBytes(file);
            } catch (IOException e) {
                throw new UncheckedIOException("Could not read " + file, e);
            }
        }
    }

    private record Detached(long size) implements Source {
        private static final String MESSAGE =
                "The content of a Binary is not part of its JSON form; download it from its @Download endpoint";

        @Override
        public InputStream openStream() {
            throw new IllegalStateException(MESSAGE);
        }

        @Override
        public byte[] bytes() {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
