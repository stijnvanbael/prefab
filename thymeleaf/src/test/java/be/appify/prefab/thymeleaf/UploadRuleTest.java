package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import be.appify.prefab.core.domain.BinaryUpload;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class UploadRuleTest {
    private final UploadRule rule = new UploadRule(true, 10, List.of("image/png"));

    @Test
    void requiresAFileWhenTheOperationDoes() {
        assertThat(rule.violation(Optional.empty())).contains("Choose a file.");
        assertThat(new UploadRule(false, -1, List.of()).violation(Optional.empty())).isEmpty();
    }

    @Test
    void rejectsAFileThatIsTooLarge() {
        assertThat(rule.violation(Optional.of(BinaryUpload.of("a.png", "image/png", new byte[11]))))
                .hasValueSatisfying(message -> assertThat(message).contains("at most 10 bytes"));
        assertThat(rule.violation(Optional.of(BinaryUpload.of("a.png", "image/png", new byte[10])))).isEmpty();
    }

    @Test
    void rejectsAMediaTypeThatIsNotListedAndIgnoresParametersAndCase() {
        assertThat(rule.violation(Optional.of(BinaryUpload.of("a.txt", "text/plain", new byte[1]))))
                .hasValueSatisfying(message -> assertThat(message).contains("image/png"));
        assertThat(rule.violation(Optional.of(BinaryUpload.of("a.png", "IMAGE/PNG; q=1", new byte[1])))).isEmpty();
    }
}
