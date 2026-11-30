package be.appify.prefab.core.format;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.avro.format.AvroFormatCustomizer;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the built-in {@link SerializationFormat} beans and the {@link SerializationFormats} that collects every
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
     * The Avro format, with the schemas and converters that the generated customizers register.
     *
     * @param conversionService the conversion service that holds the generated Avro converters
     * @param eventRegistry     the event registry
     * @param customizers       the generated customizers
     * @return the format
     */
    @Bean
    @ConditionalOnMissingBean
    public AvroFormat avroFormat(
            ObjectProvider<ConversionService> conversionService,
            ObjectProvider<EventRegistry> eventRegistry,
            ObjectProvider<AvroFormatCustomizer> customizers
    ) {
        var format = new AvroFormat(conversionService.getIfAvailable(DefaultConversionService::getSharedInstance),
                eventRegistry::getIfAvailable);
        customizers.orderedStream().forEach(customizer -> customizer.customize(format));
        return format;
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
