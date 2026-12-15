package be.appify.prefab.apiboundary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code configuration.md} lists every {@code prefab.*} application property that a runtime artifact reads, so that
 * a documented name is never missing and an undocumented alias is never introduced silently. The configuration
 * metadata that IDEs and the startup check read ({@link ConfigurationMetadata}) declares the same properties, with the
 * same defaults, and the renamed keys of the rewrite recipes as deprecated entries.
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

    private static final Path REWRITE_RECIPES = ROOT.resolve("rewrite/src/main/resources/META-INF/rewrite/prefab.yml");
    private static final Pattern RENAMED_KEY = Pattern.compile("(?m)^\\s*oldPropertyKey:\\s*(\\S+)\\s*$");
    private static final Pattern RENAMED_PAIR = Pattern.compile(
            "(?m)^\\s*oldPropertyKey:\\s*(\\S+)\\s*\\n\\s*newPropertyKey:\\s*(\\S+)\\s*$");
    private static final Pattern BACKTICKED = Pattern.compile("`([^`]+)`");
    private static final Pattern YAML_ENTRY = Pattern.compile("^( *)([A-Za-z0-9_.\\-]+):(?:\\s.*)?$");
    private static final List<String> SAMPLE_ROOTS = List.of("examples", "benchmark");

    /** String literals that start with {@code prefab.} but are not application properties. */
    private static final Set<String> NOT_PROPERTIES = Set.of(
            "prefab.boolean.true", "prefab.boolean.false", "prefab.event.consume",
            "prefab.security.events", "prefab.test.container-name",
            "prefab.aggregate", "prefab.operation", "prefab.event", "prefab.topic", "prefab.tenant",
            "prefab.service.operation", "prefab.event.publish");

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

    /**
     * Spring ignores unknown properties, so a configuration file that still sets a key the rewrite recipes rename
     * silently does nothing (TASK-498). Samples and benchmark starters are copied by applications, so they must not
     * carry such keys.
     */
    @Test
    void sampleConfigurationDoesNotSetRenamedProperties() {
        var renamed = renamedProperties();

        var offenders = sampleConfigurationFiles().stream()
                .flatMap(file -> configuredKeys(file).stream()
                        .filter(key -> isRenamed(key, renamed))
                        .map(key -> ROOT.relativize(file) + ": " + key))
                .toList();

        assertThat(renamed).as("renamed properties declared by the rewrite recipes").isNotEmpty();
        assertThat(offenders).as("configuration files that set a key a rewrite recipe renames").isEmpty();
    }

    @Test
    void everyPropertyReadByARuntimeArtifactHasMetadata() {
        var metadata = metadataProperties();

        var missing = readProperties().stream()
                .filter(property -> metadata.stream().noneMatch(declared -> declared.covers(property)
                        || declared.name().startsWith(property + ".")))
                .toList();

        assertThat(missing).as("properties read by runtime artifacts but missing from the configuration metadata")
                .isEmpty();
    }

    @Test
    void everyMetadataPropertyHasADescription() {
        var undescribed = ConfigurationMetadata.prefabProperties().stream()
                .filter(property -> property.description().isBlank())
                .map(ConfigurationMetadata.Property::name)
                .toList();

        assertThat(undescribed).as("configuration metadata without a description").isEmpty();
    }

    @Test
    void metadataAndConfigurationReferenceDeclareTheSameProperties() {
        var documented = tableProperties();
        var declared = metadataProperties().stream().map(ConfigurationMetadata.Property::name)
                .collect(Collectors.toCollection(TreeSet::new));

        var undocumented = declared.stream().filter(name -> !isListed(name, documented)).toList();
        var undeclared = documented.stream()
                .filter(name -> !declared.contains(name) && declared.stream().noneMatch(d -> d.startsWith(name + ".")))
                .toList();

        assertThat(undocumented).as("metadata properties missing from configuration.md").isEmpty();
        assertThat(undeclared).as("documented properties missing from the configuration metadata").isEmpty();
    }

    @Test
    void metadataDefaultsMatchTheConfigurationReference() {
        var rows = configurationRows();

        var mismatches = metadataProperties().stream()
                .flatMap(property -> Optional.ofNullable(rows.get(property.name())).stream()
                        .flatMap(row -> defaultMismatch(property, row).stream()))
                .toList();

        assertThat(mismatches).as("defaults of the metadata and of configuration.md").isEmpty();
    }

    @Test
    void renamedPropertiesAreDeprecatedInTheMetadata() {
        var deprecated = ConfigurationMetadata.prefabProperties().stream()
                .filter(ConfigurationMetadata.Property::deprecated)
                .collect(Collectors.toMap(ConfigurationMetadata.Property::name,
                        property -> property.replacement().orElse("")));

        assertThat(renamedKeys()).as("renames of the rewrite recipes").isNotEmpty()
                .allSatisfy((oldKey, newKey) -> assertThat(deprecated).containsEntry(oldKey, newKey));
        assertThat(deprecated.keySet()).as("deprecated properties are renames of a recipe")
                .isSubsetOf(renamedKeys().keySet());
    }

    /** Spring ignores unknown properties, so a sample that sets a key no module declares sets nothing (TASK-499). */
    @Test
    void sampleConfigurationOnlySetsDeclaredProperties() {
        var declared = ConfigurationMetadata.prefabProperties().stream()
                .filter(property -> !property.deprecated())
                .toList();

        var offenders = sampleConfigurationFiles().stream()
                .filter(file -> file.getFileName().toString().startsWith("application"))
                .flatMap(file -> leafKeys(configuredKeys(file)).stream()
                        .filter(key -> key.startsWith("prefab.") && !NOT_PROPERTIES.contains(key))
                        .filter(key -> declared.stream().noneMatch(property -> property.covers(key)))
                        .map(key -> ROOT.relativize(file) + ": " + key))
                .toList();

        assertThat(offenders).as("configuration files that set a prefab.* key no module declares").isEmpty();
    }

    @Test
    void leafKeysDropTheParentsOfNestedKeys() {
        assertThat(leafKeys(List.of("prefab", "prefab.dlt", "prefab.dlt.limit", "prefab.test", "other")))
                .containsExactly("prefab.dlt.limit", "prefab.test", "other");
    }

    private static List<ConfigurationMetadata.Property> metadataProperties() {
        return ConfigurationMetadata.prefabProperties().stream()
                .filter(property -> !property.deprecated())
                .toList();
    }

    private static List<String> leafKeys(List<String> keys) {
        return keys.stream()
                .filter(key -> keys.stream().noneMatch(other -> other.startsWith(key + ".")))
                .toList();
    }

    /** {@code prefab.test} stands for every property below it in the documentation of the test containers. */
    private static boolean isListed(String name, Set<String> listed) {
        return listed.contains(name) || listed.stream().anyMatch(prefix -> name.startsWith(prefix + "."));
    }

    /** The properties in the first column of the property table; the rest of the page also names processor options. */
    private static Set<String> tableProperties() {
        var properties = new TreeSet<String>();
        applicationPropertiesSection().lines().filter(line -> line.startsWith("| `"))
                .map(line -> line.split("\\|")[1])
                .forEach(cell -> DOCUMENTED.matcher(cell).results()
                        .forEach(match -> properties.add(match.group(1).replaceFirst("\\.<[a-z]+>$", ""))));
        return properties;
    }

    private static Optional<String> defaultMismatch(ConfigurationMetadata.Property property, String row) {
        var documented = BACKTICKED.matcher(row.split("\\|")[2]).results().map(match -> match.group(1)).toList();
        var literal = documented.size() == 1 && !documented.getFirst().contains("<");
        var declared = property.defaultValue();
        if (declared.isPresent() && documented.stream().noneMatch(value -> sameDefault(declared.get(), value))) {
            return Optional.of(property.name() + ": metadata default '" + declared.get() + "', documented "
                    + documented);
        }
        return declared.isEmpty() && literal
                ? Optional.of(property.name() + ": documented default " + documented + ", metadata has none")
                : Optional.empty();
    }

    private static boolean sameDefault(String metadataDefault, String documentedDefault) {
        return metadataDefault.equals(documentedDefault)
                || isDuration(metadataDefault) && isDuration(documentedDefault)
                && DurationStyle.detectAndParse(metadataDefault).equals(DurationStyle.detectAndParse(documentedDefault));
    }

    private static boolean isDuration(String text) {
        return text.matches("(?i)(PT.+|\\d+(ns|us|ms|s|m|h|d))");
    }

    /** The text between the headings of the application properties and of the annotation processor options. */
    private static String applicationPropertiesSection() {
        var text = read(CONFIGURATION);
        var start = text.indexOf("## Application Properties");
        return text.substring(start, text.indexOf("## Annotation Processor Options", start));
    }

    /** The rows of the property table of {@code configuration.md}, by the first property of the row. */
    private static Map<String, String> configurationRows() {
        var rows = new HashMap<String, String>();
        applicationPropertiesSection().lines().filter(line -> line.startsWith("| `")).forEach(line -> {
            var first = DOCUMENTED.matcher(line.split("\\|")[1]);
            if (first.find() && line.split("\\|").length > 3) {
                rows.putIfAbsent(first.group(1), line);
            }
        });
        return rows;
    }

    private static Map<String, String> renamedKeys() {
        var renamed = new TreeMap<String, String>();
        RENAMED_PAIR.matcher(read(REWRITE_RECIPES)).results()
                .forEach(match -> renamed.put(match.group(1), match.group(2)));
        return renamed;
    }

    @Test
    void yamlKeysAreFlattenedAcrossNestingAndDottedSegments() {
        var yaml = String.join("\n",
                "# comment: ignored",
                "prefab:",
                "  dlt.retries:",
                "    limit: 20",
                "    # initial-interval-ms: 5",
                "  test:",
                "    containers: true",
                "list:",
                "  - item: value",
                "other: value");

        assertThat(yamlKeys(yaml)).containsExactly(
                "prefab", "prefab.dlt.retries", "prefab.dlt.retries.limit", "prefab.test",
                "prefab.test.containers", "list", "other");
    }

    private static boolean isRenamed(String key, Set<String> renamed) {
        return renamed.stream().anyMatch(old -> key.equals(old) || key.startsWith(old + "."));
    }

    private static Set<String> renamedProperties() {
        return RENAMED_KEY.matcher(read(REWRITE_RECIPES)).results()
                .map(match -> match.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<Path> sampleConfigurationFiles() {
        return SAMPLE_ROOTS.stream()
                .map(ROOT::resolve)
                .filter(Files::isDirectory)
                .flatMap(ConfigurationReferenceTest::files)
                .filter(path -> !path.toString().contains("/target/") && !path.toString().contains("/node_modules/"))
                .filter(path -> path.getFileName().toString().matches(".*\\.(ya?ml|properties)"))
                .toList();
    }

    private static List<String> configuredKeys(Path file) {
        var text = read(file);
        return file.toString().endsWith(".properties") ? propertyKeys(text) : yamlKeys(text);
    }

    private static List<String> propertyKeys(String text) {
        return text.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#") && !line.startsWith("!"))
                .map(line -> line.split("[=:\\s]", 2)[0])
                .toList();
    }

    /** Flattens YAML mappings into dotted paths; deliberately minimal, enough for application configuration. */
    private static List<String> yamlKeys(String text) {
        var keys = new ArrayList<String>();
        var parents = new ArrayDeque<IndentedKey>();
        for (var line : text.lines().toList()) {
            var entry = YAML_ENTRY.matcher(line);
            if (!entry.matches()) {
                continue;
            }
            var indent = entry.group(1).length();
            while (!parents.isEmpty() && parents.peek().indent() >= indent) {
                parents.pop();
            }
            var key = parents.isEmpty() ? entry.group(2) : parents.peek().path() + "." + entry.group(2);
            parents.push(new IndentedKey(indent, key));
            keys.add(key);
        }
        return keys;
    }

    private record IndentedKey(int indent, String path) {
    }

    private static Stream<Path> files(Path directory) {
        try (var files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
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
