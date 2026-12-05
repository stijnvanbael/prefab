package be.appify.prefab.core.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * A file stored as part of an aggregate: its name, media type and content.
 *
 * <p>Generated services create a {@code Binary} from a {@link BinaryUpload}, and persistence reads it back with its
 * content in memory, so no temporary files are involved. Create one yourself with {@link #of(String, String, byte[])}
 * or {@link #of(String, String, Path)}.
 *
 * <p>In JSON, for example in a generated response, a binary is {@code {"name", "contentType", "size"}}: the content
 * is never part of it, because a {@code @Download} endpoint serves it. A binary read from JSON knows its size, but
 * opening its content throws an {@link IllegalStateException}.
 *
 * @param name        the file name
 * @param contentType the media type of the content
 * @param data        the content
 */
@JsonPropertyOrder({"name", "contentType", "size"})
public record Binary(
        String name,
        String contentType,
        @JsonIgnore BinaryContent data
) {
    @JsonCreator
    private static Binary fromJson(
            @JsonProperty("name") String name,
            @JsonProperty("contentType") String contentType,
            @JsonProperty("size") long size
    ) {
        return new Binary(name, contentType, BinaryContent.detached(size));
    }

    /**
     * Creates a binary whose content is held in memory. The array is copied.
     *
     * @param name        the file name
     * @param contentType the media type of the content
     * @param content     the content
     * @return the binary
     */
    public static Binary of(String name, String contentType, byte[] content) {
        return new Binary(name, contentType, BinaryContent.of(content));
    }

    /**
     * Creates a binary whose content is read from a file whenever it is opened. The file stays owned by the caller.
     *
     * @param name        the file name
     * @param contentType the media type of the content
     * @param content     the file holding the content
     * @return the binary
     */
    public static Binary of(String name, String contentType, Path content) {
        return new Binary(name, contentType, BinaryContent.of(content));
    }

    /**
     * The number of bytes of the content.
     *
     * @return the size in bytes
     */
    @JsonProperty("size")
    public long size() {
        return data.size();
    }

    /**
     * Opens the content. Every call returns a new stream that the caller closes.
     *
     * @return a stream over the content
     * @throws IOException if the content cannot be read
     */
    public InputStream openStream() throws IOException {
        return data.openStream();
    }
}
