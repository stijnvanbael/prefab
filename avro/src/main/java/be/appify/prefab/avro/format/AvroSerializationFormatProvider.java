package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormatProvider;
import be.appify.prefab.core.messaging.EventRegistry;
import org.springframework.core.convert.ConversionService;

/** Provides Avro to integrations that assemble their formats without Spring. */
public final class AvroSerializationFormatProvider implements SerializationFormatProvider {

    /** Constructs a new AvroSerializationFormatProvider. */
    public AvroSerializationFormatProvider() {
    }

    @Override
    public SerializationFormat create(ConversionService conversionService, EventRegistry eventRegistry) {
        return new AvroFormat(conversionService, eventRegistry);
    }
}
