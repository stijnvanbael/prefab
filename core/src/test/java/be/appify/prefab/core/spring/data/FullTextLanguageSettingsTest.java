package be.appify.prefab.core.spring.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class FullTextLanguageSettingsTest {
    @TempDir
    Path directory;

    @Test
    void generatedLanguageIsTheDefaultWhenNothingIsConfigured() {
        var settings = FullTextLanguageSettings.of(new MockEnvironment(), classpathWith("dutch"));

        assertThat(settings.language()).isEqualTo("dutch");
        assertThat(settings.mismatch()).isEmpty();
    }

    @Test
    void neutralLanguageIsTheDefaultWithoutGeneratedIndexes() {
        var settings = FullTextLanguageSettings.of(new MockEnvironment(), classpathWith());

        assertThat(settings.language()).isEqualTo("simple");
        assertThat(settings.generated()).isEmpty();
        assertThat(settings.mismatch()).isEmpty();
    }

    @Test
    void propertyThatEqualsTheGeneratedLanguageIsNoMismatch() {
        var environment = new MockEnvironment().withProperty("prefab.full-text.language", "Dutch");

        var settings = FullTextLanguageSettings.of(environment, classpathWith("dutch"));

        assertThat(settings.mismatch()).isEmpty();
    }

    @Test
    void propertyThatDiffersFromTheGeneratedLanguageIsAMismatch() {
        var environment = new MockEnvironment().withProperty("prefab.full-text.language", "english");

        var settings = FullTextLanguageSettings.of(environment, classpathWith("dutch"));

        assertThat(settings.language()).isEqualTo("english");
        assertThat(settings.mismatch()).hasValue("english");
    }

    @Test
    void propertyWithoutGeneratedIndexesIsNoMismatch() {
        var environment = new MockEnvironment().withProperty("prefab.full-text.language", "english");

        var settings = FullTextLanguageSettings.of(environment, classpathWith());

        assertThat(settings.language()).isEqualTo("english");
        assertThat(settings.mismatch()).isEmpty();
    }

    @Test
    void modulesWithDifferentGeneratedLanguagesHaveNoCommonDefault() {
        var settings = FullTextLanguageSettings.of(new MockEnvironment(), classpathWith("dutch", "french"));

        assertThat(settings.generated()).isEmpty();
        assertThat(settings.language()).isEqualTo("simple");
    }

    private URLClassLoader classpathWith(String... languages) {
        try {
            var roots = new ArrayList<URL>();
            for (var i = 0; i < languages.length; i++) {
                var root = Files.createDirectories(directory.resolve("module" + i));
                var resource = root.resolve(FullTextLanguageSettings.RESOURCE);
                Files.createDirectories(resource.getParent());
                Files.writeString(resource, "language=" + languages[i] + "\n");
                roots.add(root.toUri().toURL());
            }
            return new URLClassLoader(roots.toArray(URL[]::new), null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
