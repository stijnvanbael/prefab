package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.MessageLineage;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/** Provides message lineage to Prefab transports and generated consumers. */
@AutoConfiguration
public class MessageLineageConfiguration {
    /** Creates the configured lineage service. */
    @Bean
    @ConditionalOnMissingBean
    MessageLineage messageLineage(Environment environment) {
        return new MessageLineage(environment.getProperty("prefab.lineage.enabled", Boolean.class, false));
    }
}
