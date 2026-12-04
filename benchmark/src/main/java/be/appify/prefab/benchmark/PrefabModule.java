package be.appify.prefab.benchmark;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Prefab modules a benchmark task's starting project depends on, in addition to the annotation processor and
 * {@code prefab-test}, which every project gets. A persistence module is declared as its starter, which brings
 * {@code prefab-core} and {@code prefab-rest} along; without one the project declares those two itself.
 */
enum PrefabModule {
    POSTGRES("prefab-starter-postgres", "compile"),
    MONGODB("prefab-starter-mongodb", "compile"),
    KAFKA("prefab-kafka", "compile"),
    AVRO("prefab-avro", "compile"),
    AVRO_PROCESSOR("prefab-avro-processor", "provided"),
    STREAMS("prefab-streams", "compile"),
    STREAMS_ENGINE("prefab-streams-engine", "compile"),
    SECURITY("prefab-security", "compile"),
    OPENAPI("prefab-openapi", "compile"),
    THYMELEAF("prefab-thymeleaf", "compile");

    private final String artifactId;
    private final String scope;

    PrefabModule(String artifactId, String scope) {
        this.artifactId = artifactId;
        this.scope = scope;
    }

    @JsonCreator
    static PrefabModule fromName(String name) {
        return valueOf(name.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    }

    /** The dependencies of a project that declares no persistence starter. */
    static String coreDependenciesXml() {
        return Stream.of("prefab-core", "prefab-rest")
                .map(artifactId -> dependencyXml(artifactId, "compile"))
                .collect(Collectors.joining())
                .stripTrailing();
    }

    String dependencyXml() {
        return dependencyXml(artifactId, scope);
    }

    private static String dependencyXml(String artifactId, String scope) {
        var scopeXml = "compile".equals(scope) ? "" : "\n            <scope>" + scope + "</scope>";
        return """
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>%s</artifactId>%s
                        </dependency>
                """.formatted(artifactId, scopeXml);
    }
}
