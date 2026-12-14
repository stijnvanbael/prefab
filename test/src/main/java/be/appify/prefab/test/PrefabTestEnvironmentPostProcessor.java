package be.appify.prefab.test;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.ClassUtils;

/**
 * Contributes the defaults that every Prefab test wants, with the lowest precedence: a property of the application,
 * a profile file, an environment variable or an annotation always wins.
 * <p>
 * The Flyway clean defaults are not here. They only hold for a database that Prefab started, so
 * {@code PostgresTestAutoConfiguration} registers them next to the connection to that container.
 */
public final class PrefabTestEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "prefabTestDefaults";
    static final String MINIMUM_BACKOFF_PROPERTY = "prefab.dlt.retries.minimum-backoff-ms";
    static final String SCHEMA_REGISTRY_PROPERTY = "prefab.test.schema-registry.enabled";

    /**
     * Retries must not outlive the test that published the failing message. The production default is a second.
     */
    private static final String TEST_MINIMUM_BACKOFF_MS = "10";

    private static final String AVRO_FORMAT_CLASS = "be.appify.prefab.avro.format.AvroFormat";
    private static final String KAFKA_CONFIGURATION_CLASS = "be.appify.prefab.kafka.KafkaConfiguration";

    /** Constructs a new PrefabTestEnvironmentPostProcessor. */
    public PrefabTestEnvironmentPostProcessor() {
    }

    /** Runs after Spring Boot has loaded the configuration files, so these defaults rank below all of them. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        var classLoader = application.getClassLoader();
        var defaults = defaults(className -> ClassUtils.isPresent(className, classLoader));
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
    }

    static Map<String, Object> defaults(Predicate<String> classPresent) {
        var defaults = new HashMap<String, Object>();
        defaults.put(MINIMUM_BACKOFF_PROPERTY, TEST_MINIMUM_BACKOFF_MS);
        if (classPresent.test(AVRO_FORMAT_CLASS) && classPresent.test(KAFKA_CONFIGURATION_CLASS)) {
            defaults.put(SCHEMA_REGISTRY_PROPERTY, "true");
        }
        return Map.copyOf(defaults);
    }
}
