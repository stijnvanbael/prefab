package be.appify.prefab.core.diagnostics;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.ClassUtils;

/**
 * Registers the check that warns about {@code prefab.*} properties no Prefab module reads.
 */
@AutoConfiguration
public class UnknownPropertiesConfiguration {

    /** Constructs a new UnknownPropertiesConfiguration. */
    public UnknownPropertiesConfiguration() {
    }

    /**
     * Registers the check.
     *
     * @param environment the environment whose {@code prefab.*} properties are checked
     * @return the check
     */
    @Bean
    static UnknownPropertiesCheck unknownPropertiesCheck(ConfigurableEnvironment environment) {
        return new UnknownPropertiesCheck(environment, PrefabPropertyMetadata.load(ClassUtils.getDefaultClassLoader()));
    }
}
