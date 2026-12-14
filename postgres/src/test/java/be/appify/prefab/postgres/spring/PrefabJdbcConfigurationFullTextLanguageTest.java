package be.appify.prefab.postgres.spring;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.data.jdbc.core.convert.JdbcConverter;
import org.springframework.data.jdbc.core.dialect.JdbcPostgresDialect;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class PrefabJdbcConfigurationFullTextLanguageTest {
    @TempDir
    Path directory;

    @Test
    void queriesUseTheLanguageOfTheGeneratedIndexesWhenOnlyTheCompilerOptionIsSet(CapturedOutput output) {
        var executor = executorFor(contextWith("dutch", null));

        assertThat(executor).hasFieldOrPropertyWithValue("configuration", "dutch");
        assertThat(output).doesNotContain("differs from the language of the generated full-text indexes");
    }

    @Test
    void warnsWhenThePropertyDiffersFromTheLanguageOfTheGeneratedIndexes(CapturedOutput output) {
        var executor = executorFor(contextWith("dutch", "english"));

        assertThat(executor).hasFieldOrPropertyWithValue("configuration", "english");
        assertThat(output)
                .contains("prefab.full-text.language=english differs from the language of the generated full-text "
                        + "indexes (dutch)")
                .contains("-Aprefab.fullText.language=english");
    }

    @Test
    void doesNotWarnWhenThePropertyEqualsTheLanguageOfTheGeneratedIndexes(CapturedOutput output) {
        executorFor(contextWith("dutch", "dutch"));

        assertThat(output).doesNotContain("differs from the language of the generated full-text indexes");
    }

    private Object executorFor(ApplicationContext context) {
        var jdbc = mock(NamedParameterJdbcOperations.class);
        when(jdbc.queryForObject(any(String.class), any(SqlParameterSource.class), eq(Boolean.class)))
                .thenReturn(true);
        var configuration = new PrefabJdbcConfiguration(List.of(), List.of(), mock(JsonMapper.class));
        return configuration.fullTextQueryExecutor(jdbc, mock(JdbcMappingContext.class), mock(JdbcConverter.class),
                JdbcPostgresDialect.INSTANCE, context);
    }

    private ApplicationContext contextWith(String generatedLanguage, String configuredLanguage) {
        var environment = new MockEnvironment();
        if (configuredLanguage != null) {
            environment.setProperty("prefab.full-text.language", configuredLanguage);
        }
        var context = mock(ApplicationContext.class);
        when(context.getEnvironment()).thenReturn(environment);
        when(context.getClassLoader()).thenReturn(classLoaderWith(generatedLanguage));
        return context;
    }

    private URLClassLoader classLoaderWith(String language) {
        try {
            var resource = directory.resolve("META-INF/prefab/full-text.properties");
            Files.createDirectories(resource.getParent());
            Files.writeString(resource, "language=" + language + "\n");
            return new URLClassLoader(new URL[]{directory.toUri().toURL()}, null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
