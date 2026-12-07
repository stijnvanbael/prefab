package be.appify.prefab.processor.format;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.TypeManifest;
import com.palantir.javapoet.CodeBlock;
import java.util.Optional;

/**
 * The plugin of the built-in JSON format. JSON payloads are written by Jackson from the event type itself, so there is
 * nothing to generate.
 */
public class JsonFormatPlugin implements SerializationFormatPlugin {
    @Override
    public Class<? extends SerializationFormat> formatType() {
        return JsonFormat.class;
    }

    @Override
    public Optional<ConformanceFixture> conformanceFixture(TypeManifest payload) {
        return Optional.of(new ConformanceFixture(CodeBlock.of("new $T()", JsonFormat.class), false));
    }
}
