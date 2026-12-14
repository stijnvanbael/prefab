package be.appify.prefab.apiboundary;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The configuration metadata of the runtime artifacts: what Spring Boot's configuration processor generated into
 * {@code spring-configuration-metadata.json} and what the modules declare by hand in
 * {@code additional-spring-configuration-metadata.json}. IDEs and the startup check of {@code prefab-core} read the
 * same files from the class path.
 */
final class ConfigurationMetadata {
    private static final List<String> FILES = List.of(
            "META-INF/spring-configuration-metadata.json", "META-INF/additional-spring-configuration-metadata.json");
    private static final String KAFKA_CLIENT_PROPERTIES = "spring.kafka.properties.prefab.";
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private ConfigurationMetadata() {
    }

    /**
     * One declared property.
     *
     * @param name         the canonical property name
     * @param type         the declared type
     * @param description  the description IDEs show
     * @param defaultValue the default that IDEs show, if the property has a literal one
     * @param replacement  the property that replaces a deprecated one
     * @param deprecated   whether the property is deprecated
     */
    record Property(String name, String type, String description, Optional<String> defaultValue,
                    Optional<String> replacement, boolean deprecated) {

        /** Whether keys or indexes below the property are properties too. */
        boolean isContainer() {
            return type.endsWith("[]") || Stream.of("java.util.Map", "java.util.List", "java.util.Set")
                    .anyMatch(type::startsWith);
        }

        /** Whether a configured key is this property, or an entry of it when it is a map, list or set. */
        boolean covers(String key) {
            return key.equals(name) || isContainer() && (key.startsWith(name + ".") || key.startsWith(name + "["));
        }
    }

    /** Reads every {@code prefab.*} property of the metadata on the class path, deprecated ones included. */
    static List<Property> prefabProperties() {
        var properties = new ArrayList<Property>();
        for (var file : FILES) {
            for (var resource : resources(file)) {
                properties.addAll(read(resource));
            }
        }
        return properties.stream().filter(property -> property.name().startsWith("prefab.")).toList();
    }

    private static List<URL> resources(String file) {
        try {
            return Collections.list(ConfigurationMetadata.class.getClassLoader().getResources(file));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + file, e);
        }
    }

    private static List<Property> read(URL resource) {
        try (InputStream stream = resource.openStream()) {
            var result = new ArrayList<Property>();
            MAPPER.readTree(stream).path("properties").forEach(node -> result.add(property(node)));
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + resource, e);
        }
    }

    /**
     * Prefab reads some keys from the Kafka client properties, so that they are set below
     * {@code spring.kafka.properties}; the documentation and the code know them by their own name.
     */
    private static String applicationName(String name) {
        return name.startsWith(KAFKA_CLIENT_PROPERTIES) ? name.substring(KAFKA_CLIENT_PROPERTIES.length() - "prefab.".length()) : name;
    }

    private static String defaultText(JsonNode defaultValue) {
        if (defaultValue.isArray()) {
            return String.join(",", defaultValue.valueStream().map(item -> item.asString("")).toList());
        }
        return defaultValue.asString("");
    }

    private static Property property(JsonNode node) {
        var deprecation = node.path("deprecation");
        var defaultValue = node.path("defaultValue");
        return new Property(
                applicationName(node.path("name").asString("")),
                node.path("type").asString(""),
                node.path("description").asString(""),
                Optional.of(defaultText(defaultValue)).filter(value -> !value.isEmpty()),
                Optional.of(deprecation.path("replacement").asString("")).filter(value -> !value.isEmpty()),
                !deprecation.isMissingNode());
    }
}
