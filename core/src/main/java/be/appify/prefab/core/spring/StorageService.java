package be.appify.prefab.core.spring;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Service for storing files temporarily. */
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
     * @throws RuntimeException if an I/O error occurs during file storage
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
            throw new RuntimeException("Could not store file: " + upload.name(), e);
        }
    }
}
