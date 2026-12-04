package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.BinaryUpload;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void reportsAnUnreadableUploadAsAnUncheckedIoException() {
        var upload = new BinaryUpload() {
            @Override
            public String name() {
                return "broken.pdf";
            }

            @Override
            public String contentType() {
                return "application/pdf";
            }

            @Override
            public long size() {
                return 0;
            }

            @Override
            public InputStream content() throws IOException {
                throw new IOException("disk unavailable");
            }
        };

        assertThatThrownBy(() -> storageService.store(upload))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("broken.pdf")
                .hasCauseInstanceOf(IOException.class);
    }
}
