package be.appify.prefab.processor.format;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;

/**
 * The plugin of the built-in JSON format. JSON payloads are written by Jackson from the event type itself, so there is
 * nothing to generate.
 */
public class JsonFormatPlugin implements SerializationFormatPlugin {
    @Override
    public Class<? extends SerializationFormat> formatType() {
        return JsonFormat.class;
    }
}
