package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryUpload;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;

class BinaryUploadTest {

    @Test
    void multipartFileIsAdaptedWithoutLosingItsMetadata() throws Exception {
        var file = new MockMultipartFile("image", "grinder.png", "image/png", new byte[] {1, 2, 3});

        var upload = BinaryControllerUtil.toUpload(file);

        assertThat(upload.name()).isEqualTo("grinder.png");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.size()).isEqualTo(3);
        assertThat(upload.content().readAllBytes()).containsExactly(1, 2, 3);
    }

    @Test
    void uploadFromBytesCanBeReadRepeatedly() throws Exception {
        var upload = BinaryUpload.of("a.txt", "text/plain", new byte[] {4, 5});

        assertThat(upload.size()).isEqualTo(2);
        assertThat(upload.content().readAllBytes()).containsExactly(4, 5);
        assertThat(upload.content().readAllBytes()).containsExactly(4, 5);
    }
}
