package be.appify.prefab.core.diagnostics;

import java.util.List;
import java.util.TreeMap;
import java.util.stream.StreamSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * Warns about {@code prefab.*} properties that no Prefab module reads.
 *
 * <p>Spring ignores a property that nothing binds, so a typo, or a key that a release renamed, silently does
 * nothing. Once all beans exist this check compares the {@code prefab.*} properties of the environment with the
 * configuration metadata of the modules on the class path ({@link PrefabPropertyMetadata}) and logs one warning that
 * lists the unknown ones, each with the closest known property or, for a renamed key, its replacement. Set
 * {@value #ENABLED} to {@code false} to switch the check off.</p>
 *
 * <p>Environment variables are not checked: Spring cannot map {@code PREFAB_STREAMS_SNS_SQS_VISIBILITY_TIMEOUT} back
 * to the dashed key reliably.</p>
 */
final class UnknownPropertiesCheck implements SmartInitializingSingleton {
    static final String ENABLED = "prefab.configuration.warn-unknown";

    private static final Logger log = LoggerFactory.getLogger(UnknownPropertiesCheck.class);

    private final ConfigurableEnvironment environment;
    private final PrefabPropertyMetadata metadata;

    UnknownPropertiesCheck(ConfigurableEnvironment environment, PrefabPropertyMetadata metadata) {
        this.environment = environment;
        this.metadata = metadata;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!environment.getProperty(ENABLED, Boolean.class, true)) {
            return;
        }
        var findings = findings();
        if (!findings.isEmpty()) {
            log.warn("{}\n{}\nFix the key, or set {}=false to switch this check off.", headline(findings.size()),
                    String.join("\n", findings), ENABLED);
        }
    }

    private static String headline(int count) {
        return count == 1
                ? "A prefab.* property is not read by any Prefab module on the class path, so it has no effect:"
                : "These prefab.* properties are not read by any Prefab module on the class path, so they have no effect:";
    }

    List<String> findings() {
        var unknown = new TreeMap<String, ConfigurationPropertyName>();
        configuredNames().stream()
                .filter(PrefabPropertyMetadata::isPrefabName)
                .filter(name -> !metadata.recognises(name))
                .forEach(name -> unknown.putIfAbsent(name.toString(), name));
        return unknown.values().stream().map(this::describe).toList();
    }

    private String describe(ConfigurationPropertyName name) {
        var advice = metadata.deprecation(name)
                .map(entry -> entry.replacement()
                        .map(replacement -> "renamed: use " + replacement)
                        .orElse("no longer read"))
                .or(() -> metadata.closest(name).map(closest -> "did you mean " + closest + "?"));
        return "  " + name + advice.map(text -> " (" + text + ")").orElse("");
    }

    private List<ConfigurationPropertyName> configuredNames() {
        return StreamSupport.stream(ConfigurationPropertySources.from(environment.getPropertySources()).spliterator(), false)
                .filter(IterableConfigurationPropertySource.class::isInstance)
                .map(IterableConfigurationPropertySource.class::cast)
                .filter(source -> !isEnvironmentVariables(source))
                .flatMap(IterableConfigurationPropertySource::stream)
                .toList();
    }

    private static boolean isEnvironmentVariables(IterableConfigurationPropertySource source) {
        return source.getUnderlyingSource() instanceof SystemEnvironmentPropertySource;
    }
}
