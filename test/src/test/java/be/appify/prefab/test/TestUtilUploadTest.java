package be.appify.prefab.test;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TestUtilUploadTest {
    @Test
    void adaptsMultipartFileWithoutTheRestFrontend() throws IOException {
        var file = new MockMultipartFile("image", "photo.png", "image/png", new byte[]{1, 2, 3});

        var upload = TestUtil.upload(file);

        assertThat(upload.name()).isEqualTo("photo.png");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.size()).isEqualTo(3);
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2, 3);
        }
    }

    @Test
    void reportsMultipartReadFailures() throws IOException {
        var file = mock(MultipartFile.class);
        var failure = new IOException("unreadable");
        when(file.getInputStream()).thenThrow(failure);

        assertThatThrownBy(() -> TestUtil.upload(file).content()).isSameAs(failure);
    }
}
