package be.appify.prefab.processor.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.TypeManifest;
import com.palantir.javapoet.CodeBlock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The compile-time half of a serialization format (decision-015). A format module ships a plugin that names the
 * runtime {@link SerializationFormat} it generates for; the plugin is found by {@link java.util.ServiceLoader} like
 * any other {@link PrefabPlugin}.
 *
 * <p>The processor resolves the format of every {@code @Event} (see {@code @Event.format}), and reports a compile
 * error when no plugin on the processor path handles it. A plugin generates the schemas, converters and registrars
 * that its format needs for the events that resolve to it in {@link #writeAdditionalFiles}, and nothing else:
 * transports and other plugins never branch on a format.
 *
 * <p>The {@code format} package is internal ({@code @PrefabInternal}), not part of the plugin API: an external format
 * plugin must be built against the exact Prefab version it runs with. Promoting the package to the plugin API later is
 * a compatible addition.
 */
public interface SerializationFormatPlugin extends PrefabPlugin {

    /**
     * The runtime format this plugin generates for.
     *
     * @return the format class
     */
    Class<? extends SerializationFormat> formatType();

    /**
     * The finest unit of time that survives a round trip through the runtime format, the compile-time counterpart of
     * {@link SerializationFormat#temporalPrecision()}. Generated Object Mothers truncate the temporal values they
     * create to it, and generated conformance tests compare temporal values at exactly this precision. Declare the same
     * unit as the runtime format; the processor cannot instantiate that format.
     *
     * @return {@link ChronoUnit#NANOS} (lossless) by default
     */
    default ChronoUnit temporalPrecision() {
        return ChronoUnit.NANOS;
    }

    /**
     * Whether a payload can only be decoded together with the metadata of its transport (a header with the schema id
     * or the message type, for example). State stores carry no transport metadata, so
     * {@code @StreamState(format = ...)} rejects such a format at compile time.
     *
     * @return {@code true} if decoding needs transport metadata; {@code false} by default
     */
    default boolean requiresMetadata() {
        return false;
    }

    /**
     * Supplies a format instance for a standalone generated event conformance test.
     *
     * @param payload the concrete event record or generic binding being tested
     * @return the fixture, or empty when the format cannot be tested without an application
     */
    default Optional<ConformanceFixture> conformanceFixture(TypeManifest payload) {
        return Optional.empty();
    }

    /**
     * Describes a standalone format fixture.
     *
     * @param format expression that creates a configured format
     * @param decodeAsPayload whether decoding must use the concrete payload rather than the declared event type
     */
    record ConformanceFixture(CodeBlock format, boolean decodeAsPayload) {
    }

    /**
     * How a {@link be.appify.prefab.core.annotations.CustomType} is written in this format. A plugin that supports a
     * custom type in a format it does not own (a plugin for an application's own type) implements this and returns
     * the format of the plugin that generates the converters.
     *
     * @param type the type of a field annotated with {@code @CustomType}
     * @return how the type is written, or empty if this plugin does not handle it
     */
    default Optional<CustomTypeCodec> customType(TypeManifest type) {
        return Optional.empty();
    }

    /**
     * How a custom type is written in a format.
     *
     * @param schema the format's schema for the type (for Avro a {@code Schema} expression); {@code null} when the
     *               format has no schema
     * @param encode turns an expression that evaluates to the value of the type into the format's representation
     * @param decode turns an expression that evaluates to the format's representation back into the value
     */
    record CustomTypeCodec(CodeBlock schema, UnaryOperator<CodeBlock> encode, UnaryOperator<CodeBlock> decode) {
    }
}
