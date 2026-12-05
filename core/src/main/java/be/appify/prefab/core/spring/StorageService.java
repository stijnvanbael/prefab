package be.appify.prefab.core.spring;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Turns an upload received by a generated endpoint into a {@link Binary} with its content in memory, ready to be
 * stored with the aggregate. No temporary file is written.
 *
 * <p>This is generated-code support, not an extension point: it has no storage backend to configure.
 */
@Component
@GeneratedCodeSupport
public class StorageService {

    StorageService() {
    }

    /**
     * Reads the given upload into a Binary.
     *
     * @param upload the upload to store
     * @return a Binary holding the uploaded content
     * @throws UncheckedIOException if the upload cannot be read
     */
    public Binary store(BinaryUpload upload) {
        try (var content = upload.content()) {
            return Binary.of(upload.name(), upload.contentType(), content.readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store file: " + upload.name(), e);
        }
    }
}
