package be.appify.prefab.core.format;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.util.ClassUtils;

/**
 * The {@link SerializationFormat} beans of the application, by class. Transports look a format up here from the
 * format class that the event registry holds for a topic.
 */
@PrefabApi
public final class SerializationFormats {
    private final Map<Class<?>, SerializationFormat> formats = new LinkedHashMap<>();

    /**
     * Collects the formats, one per class.
     *
     * @param formats the format beans
     */
    public SerializationFormats(Collection<? extends SerializationFormat> formats) {
        formats.forEach(format -> this.formats.put(ClassUtils.getUserClass(format), format));
    }

    /**
     * Collects the given formats.
     *
     * @param formats the formats
     * @return the formats
     */
    public static SerializationFormats of(SerializationFormat... formats) {
        return new SerializationFormats(List.of(formats));
    }

    /**
     * Looks up the format of a class.
     *
     * @param type the format class
     * @return the format bean
     * @throws IllegalStateException if no bean of that class exists
     */
    public SerializationFormat get(Class<? extends SerializationFormat> type) {
        var format = formats.get(type);
        if (format == null) {
            throw new IllegalStateException(("No SerializationFormat bean of type %s. Add the module that provides "
                    + "it to the application and make sure its auto-configuration is active.")
                    .formatted(type.getName()));
        }
        return format;
    }

    /**
     * Encodes a publication with a format and adds what every transport stamps next to the payload: the content
     * type of the format, next to the metadata that the format itself returned.
     *
     * @param type        the format class
     * @param topic       the destination topic
     * @param publication the event, or a typed event for a generic binding
     * @param wire        the transport the payload travels on
     * @return the payload and the metadata for the transport to pass on
     */
    public SerializationFormat.Encoded encode(
            Class<? extends SerializationFormat> type, String topic, Object publication, Wire wire) {
        var format = get(type);
        var encoded = format.encode(topic, publication, wire);
        var metadata = new LinkedHashMap<>(encoded.metadata());
        metadata.put(SerializationFormat.CONTENT_TYPE_HEADER, format.contentType());
        return new SerializationFormat.Encoded(encoded.payload(), metadata);
    }

    /**
     * All formats.
     *
     * @return the formats
     */
    public Collection<SerializationFormat> all() {
        return List.copyOf(formats.values());
    }
}
