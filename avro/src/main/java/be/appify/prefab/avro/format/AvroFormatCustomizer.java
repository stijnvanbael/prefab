package be.appify.prefab.avro.format;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;

/**
 * Callback that registers the schemas and converters of generated Avro events with the {@link AvroFormat}. The
 * annotation processor generates one per Avro event; all beans of this type are applied when the format is created.
 */
@FunctionalInterface
@PrefabApi
@Implementable
public interface AvroFormatCustomizer {

    /**
     * Registers reader schemas and converters.
     *
     * @param format the format to customize
     */
    void customize(AvroFormat format);
}
