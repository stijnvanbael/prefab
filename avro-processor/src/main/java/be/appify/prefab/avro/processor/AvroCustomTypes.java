package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import com.palantir.javapoet.CodeBlock;
import java.util.Optional;

/**
 * Finds out how a {@code @CustomType} is written in Avro through the Avro {@link SerializationFormatPlugin}.
 */
final class AvroCustomTypes {
    private AvroCustomTypes() {
    }

    static Optional<CodeBlock> schema(PrefabContext context, TypeManifest type) {
        return codec(context, type).map(SerializationFormatPlugin.CustomTypeCodec::schema);
    }

    static Optional<CodeBlock> encode(PrefabContext context, TypeManifest type, CodeBlock value) {
        return codec(context, type).map(codec -> codec.encode().apply(value));
    }

    static Optional<CodeBlock> decode(PrefabContext context, TypeManifest type, CodeBlock value) {
        return codec(context, type).map(codec -> codec.decode().apply(value));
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

}
