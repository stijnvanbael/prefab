package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.BinaryUpload;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StorageServiceTest {

    private final StorageService storageService = new StorageService();

    @Test
    void storesTheUploadAsABinary() throws Exception {
        var upload = BinaryUpload.of("manual.pdf", "application/pdf", new byte[] {1, 2, 3});

        var binary = storageService.store(upload);

        assertThat(binary.name()).isEqualTo("manual.pdf");
        assertThat(binary.contentType()).isEqualTo("application/pdf");
        assertThat(Files.readAllBytes(binary.data().toPath())).containsExactly(1, 2, 3);
    }
}
