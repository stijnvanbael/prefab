package be.appify.prefab.core.diagnostics;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The {@code prefab.*} properties that the Prefab modules on the classpath declare in their configuration metadata.
 *
 * <p>Spring Boot's configuration processor writes {@code META-INF/spring-configuration-metadata.json}, and a module
 * adds what the processor cannot see (keys read through {@code @Value}, {@code Environment} or generated code) in
 * {@code META-INF/additional-spring-configuration-metadata.json}. IDEs read the same files, so what this class
 * recognises is what they offer for completion.</p>
 */
final class PrefabPropertyMetadata {
    static final String GENERATED = "META-INF/spring-configuration-metadata.json";
    static final String ADDITIONAL = "META-INF/additional-spring-configuration-metadata.json";

    private static final ConfigurationPropertyName ROOT = ConfigurationPropertyName.of("prefab");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Map<ConfigurationPropertyName, Entry> entries;

    private PrefabPropertyMetadata(Map<ConfigurationPropertyName, Entry> entries) {
        this.entries = entries;
    }

    /**
     * Declared property.
     *
     * @param name        the canonical name of the property
     * @param container   whether the property is a map, collection or array, which accepts keys and indexes below it
     * @param replacement the name that replaces a deprecated property
     */
    record Entry(ConfigurationPropertyName name, boolean container, Optional<String> replacement,
                 boolean deprecated) {
    }

    /**
     * Reads the metadata of every Prefab module on the class path.
     *
     * @param classLoader the class loader that sees the application's modules
     * @return the declared properties
     */
    static PrefabPropertyMetadata load(ClassLoader classLoader) {
        var entries = new TreeMap<ConfigurationPropertyName, Entry>();
        for (var file : List.of(GENERATED, ADDITIONAL)) {
            for (var resource : resources(classLoader, file)) {
                read(resource, entries);
            }
        }
        return new PrefabPropertyMetadata(entries);
    }

    /**
     * Recognises a property name.
     *
     * @param name the name an application configures
     * @return {@code true} when a module declares it, or declares the map, collection or array it is part of
     */
    boolean recognises(ConfigurationPropertyName name) {
        return entries.values().stream()
                .filter(entry -> !entry.deprecated())
                .anyMatch(entry -> entry.name().equals(name) || entry.container() && entry.name().isAncestorOf(name));
    }

    /**
     * Finds the entry of a property that was renamed or removed.
     *
     * @param name the name an application configures
     * @return the deprecated entry, if the name is one
     */
    Optional<Entry> deprecation(ConfigurationPropertyName name) {
        return Optional.ofNullable(entries.get(name)).filter(Entry::deprecated);
    }

    /**
     * Finds the declared property that looks most like a name.
     *
     * @param name the name an application configures
     * @return the nearest declared property, unless none is close enough to be a likely typo
     */
    Optional<String> closest(ConfigurationPropertyName name) {
        var wanted = name.toString().toLowerCase(Locale.ROOT);
        var tolerance = Math.max(3, wanted.length() / 4);
        return entries.values().stream()
                .filter(entry -> !entry.deprecated())
                .map(entry -> entry.name().toString())
                .map(candidate -> new Candidate(candidate, EditDistance.between(wanted, candidate)))
                .filter(candidate -> candidate.distance() <= tolerance)
                .min((left, right) -> Integer.compare(left.distance(), right.distance()))
                .map(Candidate::name);
    }

    /**
     * Tells whether a name is below {@code prefab}.
     *
     * @param name the name to test
     * @return {@code true} for a Prefab property name
     */
    static boolean isPrefabName(ConfigurationPropertyName name) {
        return ROOT.isAncestorOf(name);
    }

    private record Candidate(String name, int distance) {
    }

    private static List<URL> resources(ClassLoader classLoader, String file) {
        try {
            return Collections.list(classLoader.getResources(file));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + file + " on the class path", e);
        }
    }

    private static void read(URL resource, Map<ConfigurationPropertyName, Entry> entries) {
        try (InputStream stream = resource.openStream()) {
            for (var property : properties(MAPPER.readTree(stream))) {
                entry(property).ifPresent(entry -> entries.merge(entry.name(), entry, PrefabPropertyMetadata::merge));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the configuration metadata " + resource, e);
        }
    }

    private static List<JsonNode> properties(JsonNode document) {
        var result = new ArrayList<JsonNode>();
        document.path("properties").forEach(result::add);
        return result;
    }

    private static Optional<Entry> entry(JsonNode property) {
        var text = property.path("name").asString("");
        if (!ConfigurationPropertyName.isValid(text)) {
            return Optional.empty();
        }
        var name = ConfigurationPropertyName.of(text);
        if (!isPrefabName(name)) {
            return Optional.empty();
        }
        var deprecation = property.path("deprecation");
        var replacement = Optional.of(deprecation.path("replacement").asString(""))
                .filter(value -> !value.isEmpty());
        return Optional.of(new Entry(name, isContainer(property.path("type").asString("")), replacement,
                !deprecation.isMissingNode()));
    }

    private static boolean isContainer(String type) {
        return type.endsWith("[]") || type.startsWith("java.util.Map") || type.startsWith("java.util.List")
                || type.startsWith("java.util.Set") || type.startsWith("java.util.Collection");
    }

    /** A module that declares the replacement of a renamed key must not hide that the old key is deprecated. */
    private static Entry merge(Entry first, Entry second) {
        return first.deprecated() ? first : second;
    }
}
