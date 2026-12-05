package be.appify.prefab.core.internal.validation;

import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.domain.Binary;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class FileSizeValidatorTest {

    @FileSize(max = 100)
    private static final class SmallSizeAnnotationHolder {}

    @FileSize(max = 0)
    private static final class ZeroSizeAnnotationHolder {}

    private static final FileSize SMALL_SIZE_ANNOTATION =
            SmallSizeAnnotationHolder.class.getDeclaredAnnotation(FileSize.class);

    private static final FileSize ZERO_SIZE_ANNOTATION =
            ZeroSizeAnnotationHolder.class.getDeclaredAnnotation(FileSize.class);

    @ParameterizedTest
    @CsvSource({"5, true", "100, true", "101, false"})
    void comparesTheContentSizeWithTheMaximum(int size, boolean valid) {
        var validator = new FileSizeValidator();
        validator.initialize(SMALL_SIZE_ANNOTATION);

        var result = validator.isValid(Binary.of("file.txt", "text/plain", new byte[size]), null);

        assertThat(result).isEqualTo(valid);
    }

    @Test
    void measuresFileBackedContent(@TempDir Path tempDir) throws IOException {
        var file = Files.writeString(tempDir.resolve("large.txt"), "a".repeat(101));
        var validator = new FileSizeValidator();
        validator.initialize(SMALL_SIZE_ANNOTATION);

        var result = validator.isValid(Binary.of("large.txt", "text/plain", file), null);

        assertThat(result).isFalse();
    }

    @Test
    void missingFileIsLeftToNotNull() {
        var validator = new FileSizeValidator();
        validator.initialize(SMALL_SIZE_ANNOTATION);

        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    void emptyFileIsValidWhenMaxIsZero() {
        var validator = new FileSizeValidator();
        validator.initialize(ZERO_SIZE_ANNOTATION);

        assertThat(validator.isValid(Binary.of("empty.txt", "text/plain", new byte[0]), null)).isTrue();
    }
}
