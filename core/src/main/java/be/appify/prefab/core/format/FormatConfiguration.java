package be.appify.prefab.core.format;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the built-in JSON {@link SerializationFormat} and the {@link SerializationFormats} that collects every
 * format bean of the application. A format module adds its own bean; a bean of the same class replaces the built-in.
 */
@AutoConfiguration
@ConditionalOnBean(PrefabCoreConfiguration.class)
public class FormatConfiguration {

    /** Constructs a new FormatConfiguration. */
    public FormatConfiguration() {
    }

    /**
     * The JSON format.
     *
     * @param jsonMapper the application's mapper
     * @return the format
     */
    @Bean
    @ConditionalOnMissingBean
    public JsonFormat jsonFormat(JsonMapper jsonMapper) {
        return new JsonFormat(jsonMapper);
    }

    /**
     * Collects the format beans.
     *
     * @param formats the format beans
     * @return the formats
     */
    @Bean
    @ConditionalOnMissingBean
    public SerializationFormats serializationFormats(ObjectProvider<SerializationFormat> formats) {
        return new SerializationFormats(formats.orderedStream().toList());
    }
}
