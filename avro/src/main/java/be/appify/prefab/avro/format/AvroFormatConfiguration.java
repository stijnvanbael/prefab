package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

/** Registers the Avro runtime format when {@code prefab-avro} is present. */
@AutoConfiguration
@ConditionalOnBean(PrefabCoreConfiguration.class)
public class AvroFormatConfiguration {

    /** Constructs a new AvroFormatConfiguration. */
    public AvroFormatConfiguration() {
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

}
