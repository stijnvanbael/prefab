package be.appify.prefab.apiboundary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code configuration.md} lists every {@code prefab.*} application property that a runtime artifact reads, so that
 * a documented name is never missing and an undocumented alias is never introduced silently.
 */
class ConfigurationReferenceTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Path CONFIGURATION = ROOT.resolve("backlog/docs/configuration.md");
    private static final String KEY = "prefab(?:\\.[a-z0-9]+(?:-[a-z0-9]+)*)+";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{(" + KEY + ")");
    private static final Pattern CONSTANT = Pattern.compile("(?<!prefix = )\"(" + KEY + ")\"");
    private static final Pattern CONDITION = Pattern.compile(
            "@ConditionalOnProperty\\((?:prefix = \"(" + KEY + ")\", )?name = \"([a-z0-9.-]+)\"");
    private static final Pattern PROPERTIES_CLASS = Pattern.compile(
            "@ConfigurationProperties\\((?:prefix = )?\"(" + KEY + ")\"\\)");
    private static final Pattern DOCUMENTED = Pattern.compile("`(" + KEY + "(?:\\.<[a-z]+>)?)[`.=,]");

    /** String literals that start with {@code prefab.} but are not application properties. */
    private static final Set<String> NOT_PROPERTIES = Set.of(
            "prefab.boolean.true", "prefab.boolean.false", "prefab.event.consume",
            "prefab.security.events");

    @Test
    void everyPropertyReadByARuntimeArtifactIsDocumented() {
        var documented = documentedProperties();

        var missing = readProperties().stream()
                .filter(property -> !documented.contains(property))
                .toList();

        assertThat(missing).as("properties read by runtime artifacts but missing from configuration.md").isEmpty();
    }

    @Test
    void everyPropertiesClassHasDocumentedProperties() {
        var documented = documentedProperties();

        var undocumented = propertiesPrefixes().stream()
                .filter(prefix -> documented.stream().noneMatch(property -> property.startsWith(prefix + ".")))
                .toList();

        assertThat(undocumented).as("@ConfigurationProperties prefixes without documented properties").isEmpty();
    }

    @Test
    void theRetiredDeadLetterAliasesAreGone() {
        var documented = documentedProperties();
        var read = readProperties();

        assertThat(read).doesNotContain(
                "prefab.dlt.name", "prefab.dlt.retries.multiplier", "prefab.dlt.retries.initial-interval-ms",
                "prefab.dlt.retries.max-interval-ms");
        assertThat(documented).doesNotContain("prefab.dlt.name", "prefab.dlt.retries.multiplier");
    }

    private static Set<String> readProperties() {
        var properties = new TreeSet<String>();
        for (var source : runtimeSources()) {
            var text = read(source);
            PLACEHOLDER.matcher(text).results().forEach(match -> properties.add(match.group(1)));
            CONSTANT.matcher(text).results().forEach(match -> properties.add(match.group(1)));
            CONDITION.matcher(text).results().forEach(match ->
                    properties.add(match.group(1) == null ? match.group(2) : match.group(1) + "." + match.group(2)));
        }
        properties.removeAll(NOT_PROPERTIES);
        properties.removeAll(propertiesPrefixes());
        return properties;
    }

    private static Set<String> propertiesPrefixes() {
        var prefixes = new TreeSet<String>();
        for (var source : runtimeSources()) {
            PROPERTIES_CLASS.matcher(read(source)).results().forEach(match -> prefixes.add(match.group(1)));
        }
        return prefixes;
    }

    private static Set<String> documentedProperties() {
        var properties = new TreeSet<String>();
        DOCUMENTED.matcher(read(CONFIGURATION)).results().forEach(match -> properties.add(match.group(1)));
        return properties;
    }

    private static List<Path> runtimeSources() {
        return RuntimeArtifacts.ARTIFACTS.stream()
                .map(artifact -> ROOT.resolve(artifact).resolve("src/main/java"))
                .filter(Files::isDirectory)
                .flatMap(ConfigurationReferenceTest::javaFiles)
                .toList();
    }

    private static Stream<Path> javaFiles(Path directory) {
        try (var files = Files.walk(directory)) {
            return files.filter(path -> path.toString().endsWith(".java")).toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
