package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import com.palantir.javapoet.CodeBlock;
import java.util.Optional;

/**
 * Finds out how a {@code @CustomType} is written in Avro. A {@link SerializationFormatPlugin} for the Avro format
 * answers through {@code customType}; the deprecated {@code PrefabPlugin} hooks ({@code avroSchemaOf},
 * {@code toAvroValueOf}, {@code fromAvroValueOf}) are still honoured when no format plugin does.
 */
final class AvroCustomTypes {
    private AvroCustomTypes() {
    }

    static Optional<CodeBlock> schema(PrefabContext context, TypeManifest type) {
        return codec(context, type).map(SerializationFormatPlugin.CustomTypeCodec::schema)
                .or(() -> legacy(context, plugin -> plugin.avroSchemaOf(type)));
    }

    static Optional<CodeBlock> encode(PrefabContext context, TypeManifest type, CodeBlock value) {
        return codec(context, type).map(codec -> codec.encode().apply(value))
                .or(() -> legacy(context, plugin -> plugin.toAvroValueOf(type, value)));
    }

    static Optional<CodeBlock> decode(PrefabContext context, TypeManifest type, CodeBlock value) {
        return codec(context, type).map(codec -> codec.decode().apply(value))
                .or(() -> legacy(context, plugin -> plugin.fromAvroValueOf(type, value)));
    }

    private static Optional<SerializationFormatPlugin.CustomTypeCodec> codec(PrefabContext context,
            TypeManifest type) {
        return context.plugins().stream()
                .filter(SerializationFormatPlugin.class::isInstance)
                .map(SerializationFormatPlugin.class::cast)
                .filter(plugin -> plugin.formatType().equals(AvroFormat.class))
                .map(plugin -> plugin.customType(type))
                .flatMap(Optional::stream)
                .findFirst();
    }

    @SuppressWarnings("deprecation")
    private static Optional<CodeBlock> legacy(PrefabContext context,
            java.util.function.Function<be.appify.prefab.processor.PrefabPlugin, Optional<CodeBlock>> hook) {
        return context.plugins().stream().map(hook).flatMap(Optional::stream).findFirst();
    }
}
