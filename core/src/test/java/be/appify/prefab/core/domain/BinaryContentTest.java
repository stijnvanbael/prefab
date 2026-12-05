package be.appify.prefab.core.domain;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BinaryContentTest {

    @Test
    void keepsACopyOfTheBytesItWasGiven() throws IOException {
        var bytes = new byte[] {1, 2, 3};
        var content = BinaryContent.of(bytes);
        bytes[0] = 9;

        try (var stream = content.openStream()) {
            assertThat(stream.readAllBytes()).containsExactly(1, 2, 3);
        }
        assertThat(content.size()).isEqualTo(3);
    }

    @Test
    void handsOutCopiesOfItsBytes() {
        var content = BinaryContent.of(new byte[] {1, 2, 3});

        content.bytes()[0] = 9;

        assertThat(content.bytes()).containsExactly(1, 2, 3);
    }

    @Test
    void readsFileBackedContentWheneverItIsOpened(@TempDir Path tempDir) throws IOException {
        var file = Files.write(tempDir.resolve("data.bin"), new byte[] {1, 2});
        var content = BinaryContent.of(file);
        Files.write(file, new byte[] {4, 5, 6});

        try (var stream = content.openStream()) {
            assertThat(stream.readAllBytes()).containsExactly(4, 5, 6);
        }
        assertThat(content.size()).isEqualTo(3);
        assertThat(file).exists();
    }

    @Test
    void reportsAMissingFile(@TempDir Path tempDir) {
        var content = BinaryContent.of(tempDir.resolve("missing.bin"));

        assertThatThrownBy(content::size)
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("missing.bin");
    }

    @Test
    void comparesByBytesWhicheverWayTheContentIsHeld(@TempDir Path tempDir) throws IOException {
        var file = Files.write(tempDir.resolve("data.bin"), new byte[] {1, 2, 3});

        assertThat(BinaryContent.of(file))
                .isEqualTo(BinaryContent.of(new byte[] {1, 2, 3}))
                .hasSameHashCodeAs(BinaryContent.of(new byte[] {1, 2, 3}))
                .isNotEqualTo(BinaryContent.of(new byte[] {1, 2, 4}));
    }

    @Test
    void binaryDelegatesSizeAndStreamToItsContent() throws IOException {
        var binary = Binary.of("manual.pdf", "application/pdf", new byte[] {7, 8});

        try (var stream = binary.openStream()) {
            assertThat(stream.readAllBytes()).containsExactly(7, 8);
        }
        assertThat(binary.size()).isEqualTo(2);
        assertThat(binary).isEqualTo(Binary.of("manual.pdf", "application/pdf", new byte[] {7, 8}));
    }
}
