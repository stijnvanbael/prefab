package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.DefaultResourceLoader;

class TemplateEjectorTest {
    @ParameterizedTest
    @ValueSource(strings = {"list", "detail", "form", "confirm"})
    void copiesTheBuiltInPageToTheTypeSpecificOverride(String kind, @TempDir Path resources) throws IOException {
        TemplateEjector.main(new String[]{"com.example.Product", kind, resources.toString()});

        var page = resources.resolve("templates").resolve("prefab").resolve("screens")
                .resolve("com.example.Product").resolve(kind + ".html");
        try (var original = Objects.requireNonNull(TemplateEjector.class.getResourceAsStream(
                "/META-INF/prefab/thymeleaf/templates/prefab/screens/" + kind + ".html"))) {
            assertThat(Files.readAllBytes(page)).isEqualTo(original.readAllBytes());
        }
        var views = new ScreenViews(new DefaultResourceLoader(), List.of(resources.resolve("templates").toUri().toString()));
        var resolved = switch (kind) {
            case "list" -> views.list("com.example.Product");
            case "detail" -> views.detail("com.example.Product");
            case "form" -> views.form("com.example.Product");
            case "confirm" -> views.confirm("com.example.Product");
            default -> throw new IllegalStateException("Unexpected screen kind: " + kind);
        };
        assertThat(resolved).isEqualTo("prefab/screens/com.example.Product/" + kind);
    }

    @Test
    void refusesToOverwriteAnExistingPage(@TempDir Path resources) throws IOException {
        var arguments = new String[]{"com.example.Product", "list", resources.toString()};
        TemplateEjector.main(arguments);
        var target = resources.resolve("templates").resolve("prefab").resolve("screens")
                .resolve("com.example.Product").resolve("list.html");
        Files.writeString(target, "custom");

        assertThatThrownBy(() -> TemplateEjector.main(arguments)).isInstanceOf(FileAlreadyExistsException.class);
        assertThat(Files.readString(target)).isEqualTo("custom");
    }

    @Test
    void rejectsPathsAndUnknownScreens(@TempDir Path resources) {
        assertThatThrownBy(() -> TemplateEjector.main(new String[]{"../Product", "list", resources.toString()}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TemplateEjector.main(new String[]{"com.example.Product", "../list", resources.toString()}))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
