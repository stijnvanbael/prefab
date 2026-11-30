package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class PrefabThemesTest {
    private final PathMatchingResourcePatternResolver classpath = new PathMatchingResourcePatternResolver();

    @Test
    void selectsTheBuiltInThemeByDefault() {
        var theme = PrefabThemes.select(classpath, PrefabThemes.DEFAULT_ID);

        assertThat(theme.id()).isEqualTo("default");
        assertThat(theme.name()).isEqualTo("Prefab default");
        assertThat(theme.stylesheets()).containsExactly("/prefab/theme/tokens.css", "/prefab/theme/components.css");
    }

    @Test
    void linksTheExtraStylesheetsOfAThemeAfterTheTokensAndComponents() {
        var theme = PrefabThemes.select(classpath, "test-theme");

        assertThat(theme.name()).isEqualTo("Test theme");
        assertThat(theme.stylesheets()).containsExactly(
                "/prefab/theme/tokens.css", "/prefab/theme/components.css", "/prefab/theme/extra.css");
    }

    @Test
    void looksUpStaticFilesInTheApplicationFirstThenTheThemeThenPrefab() {
        var theme = PrefabThemes.select(classpath, "test-theme");

        assertThat(theme.staticLocations()).containsExactly(
                "classpath:/static/prefab/theme/",
                "classpath:/META-INF/prefab/themes/test-theme/static/",
                "classpath:/META-INF/prefab/thymeleaf/static/");
        assertThat(theme.templateLocation()).isEqualTo("classpath:/META-INF/prefab/themes/test-theme/templates/");
    }

    @Test
    void failsNamingTheIdAndTheAvailableThemesWhenTheThemeIsUnknown() {
        assertThatThrownBy(() -> PrefabThemes.select(classpath, "midnight"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'midnight'")
                .hasMessageContaining("default, test-theme")
                .hasMessageContaining("META-INF/prefab/themes/midnight/theme.properties");
    }

    @Test
    void rejectsAnIdThatCouldEscapeTheThemeDirectory() {
        assertThatThrownBy(() -> PrefabThemes.select(classpath, "../secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'../secret'");
    }

    @Test
    void failsNamingTheIdWhenTwoJarsDefineTheSameTheme(@TempDir Path directory) throws IOException {
        var first = descriptor(directory.resolve("first"), "twin");
        var second = descriptor(directory.resolve("second"), "twin");

        try (var loader = new URLClassLoader(new URL[]{first.toUri().toURL(), second.toUri().toURL()}, null)) {
            var resolver = new PathMatchingResourcePatternResolver(loader);

            assertThatThrownBy(() -> PrefabThemes.select(resolver, "twin"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Duplicate Prefab theme 'twin'");
        }
    }

    private static Path descriptor(Path root, String id) throws IOException {
        var themes = root.resolve("META-INF/prefab/themes").resolve(id);
        Files.createDirectories(themes);
        Files.writeString(themes.resolve("theme.properties"), "name=" + id + "\n");
        return root;
    }
}
