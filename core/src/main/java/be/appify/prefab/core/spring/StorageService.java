package be.appify.prefab.core.spring;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Stages an upload received by a generated endpoint as a {@link Binary} backed by a temporary file.
 *
 * <p>This is generated-code support, not an extension point: it has no storage backend to configure. The file lives in
 * the JVM's temporary directory and is deleted when the JVM exits.
 */
@Component
@GeneratedCodeSupport
public class StorageService {

    StorageService() {
    }

    /**
     * Stores the given upload as a temporary Binary file.
     *
     * @param upload the upload to store
     * @return a Binary representing the stored file
     * @throws UncheckedIOException if the upload cannot be written to the temporary file
     */
    public Binary store(BinaryUpload upload) {
        try {
            var tempFile = File.createTempFile("prefab-", ".tmp");
            tempFile.deleteOnExit();
            try (var content = upload.content()) {
                Files.copy(content, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return new Binary(upload.name(), upload.contentType(), tempFile);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store file: " + upload.name(), e);
        }
    }
}
