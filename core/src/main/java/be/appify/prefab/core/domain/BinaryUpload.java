package be.appify.prefab.core.domain;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import be.appify.prefab.core.api.CallOnly;

/**
 * A file offered to the application by a frontend, before it is stored as a {@link Binary}.
 *
 * <p>Generated request records hold this type for {@link Binary} parameters, so an application service can be
 * called by any frontend (REST multipart, a GraphQL upload, a form post or a test) without a web framework type
 * on its signature. The frontend adapts its own representation, for example Spring's {@code MultipartFile}.
 */
@CallOnly
public interface BinaryUpload {

    /**
     * The file name as given by the client.
     *
     * @return the file name
     */
    String name();

    /**
     * The media type as given by the client.
     *
     * @return the content type
     */
    String contentType();

    /**
     * The number of bytes in the file.
     *
     * @return the size in bytes
     */
    long size();

    /**
     * Opens the file content. Every call returns a new stream that the caller closes.
     *
     * @return a stream over the content
     * @throws IOException if the content cannot be read
     */
    InputStream content() throws IOException;

    /**
     * Creates an upload from bytes held in memory.
     *
     * @param name        the file name
     * @param contentType the media type
     * @param bytes       the content
     * @return the upload
     */
    static BinaryUpload of(String name, String contentType, byte[] bytes) {
        return new InMemoryBinaryUpload(name, contentType, bytes.clone());
    }

    /** An upload whose content is held in memory. */
    record InMemoryBinaryUpload(String name, String contentType, byte[] bytes) implements BinaryUpload {

        @Override
        public long size() {
            return bytes.length;
        }

        @Override
        public InputStream content() {
            return new ByteArrayInputStream(bytes);
        }
    }
}
