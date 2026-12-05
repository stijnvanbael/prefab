package be.appify.prefab.core.format;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.messaging.EventRegistry;
import org.springframework.core.convert.ConversionService;

/**
 * Creates a serialization format for non-Spring integrations that assemble their own event registry, such as the
 * Kafka Streams test harness.
 */
@PrefabApi
@Implementable
public interface SerializationFormatProvider {

    /**
     * Creates the format.
     *
     * @param conversionService the application's converters
     * @param eventRegistry     the event registry
     * @return the format instance
     */
    SerializationFormat create(ConversionService conversionService, EventRegistry eventRegistry);
}
