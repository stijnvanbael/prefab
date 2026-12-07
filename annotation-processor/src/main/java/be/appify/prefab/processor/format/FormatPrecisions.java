package be.appify.prefab.processor.format;

import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.event.EventBindings;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.stream.Stream;
import javax.lang.model.element.TypeElement;

/**
 * Resolves how precisely a serialization format carries temporal values, so that generated Object Mothers only create
 * values that survive the wire and generated conformance tests compare at exactly that precision.
 */
public final class FormatPrecisions {
    /**
     * Used when the plugin of a format cannot be read at generation time. Millisecond precision is the coarsest
     * precision of any format Prefab ships, so values truncated to it round-trip through all of them.
     */
    static final ChronoUnit UNKNOWN_FORMAT_FALLBACK = ChronoUnit.MILLIS;

    private FormatPrecisions() {
    }

    /**
     * The temporal precision of a format.
     *
     * @param format  the fully qualified class name of the format
     * @param context the processing context
     * @return the unit declared by the format's plugin, or millisecond precision when there is no such plugin
     */
    public static ChronoUnit of(String format, PrefabContext context) {
        return EventFormats.pluginFor(format, context)
                .map(SerializationFormatPlugin::temporalPrecision)
                .orElse(UNKNOWN_FORMAT_FALLBACK);
    }

    /**
     * The coarsest temporal precision of the formats of all events and stream states in the current compilation.
     * Object Mothers are shared between the events that contain a type, so one value per module keeps their output
     * independent of the order in which events are processed. A module without events stays lossless.
     *
     * @param context the processing context
     * @return the coarsest unit, {@link ChronoUnit#NANOS} when the module has no events or only lossless formats
     */
    public static ChronoUnit coarsestOfModule(PrefabContext context) {
        var events = context.eventElements()
                .flatMap(element -> EventBindings.typesOf(element, context))
                .map(binding -> EventFormats.formatOf(binding, context));
        var states = context.streamStateElementsFromCurrentCompilation()
                .map((TypeElement element) -> StreamStateFormats.formatOf(element, context));
        return Stream.concat(events, states)
                .distinct()
                .map(format -> of(format, context))
                .max(Comparator.naturalOrder())
                .orElse(ChronoUnit.NANOS);
    }
}
