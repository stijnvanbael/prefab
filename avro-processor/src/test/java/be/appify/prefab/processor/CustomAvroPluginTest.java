package be.appify.prefab.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.avro.processor.AvroPlugin;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import com.google.testing.compile.JavaFileObjects;
import com.palantir.javapoet.CodeBlock;
import java.util.List;
import java.util.Optional;
import org.apache.avro.Schema;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.generatedSourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class CustomAvroPluginTest {

    @Test
    void customFormatPluginGeneratesSchemaAndBothConversions() {
        var amount = JavaFileObjects.forSourceString("sample.Amount", """
                package sample;
                import be.appify.prefab.core.annotations.CustomType;
                @CustomType
                public record Amount(String value) {}
                """);
        var event = JavaFileObjects.forSourceString("sample.Payment", """
                package sample;
                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.avro.format.AvroFormat;
                @Event(topic = "payments", format = AvroFormat.class)
                public record Payment(Amount amount) {}
                """);

        var compilation = javac()
                .withProcessors(new PrefabProcessor(List.of(new AvroPlugin(), new AmountPlugin())))
                .compile(amount, event);

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "sample.infrastructure.avro.PaymentSchemaFactory"))
                .contains("Schema.create(Schema.Type.STRING)");
        assertThat(generatedSourceOf(compilation, "sample.infrastructure.avro.PaymentToGenericRecordConverter"))
                .contains("event.amount().value()");
        assertThat(generatedSourceOf(compilation, "sample.infrastructure.avro.GenericRecordToPaymentConverter"))
                .contains("new Amount(");
    }

    private static class AmountPlugin implements SerializationFormatPlugin {
        @Override
        public Class<? extends SerializationFormat> formatType() {
            return AvroFormat.class;
        }

        @Override
        public Optional<CustomTypeCodec> customType(TypeManifest type) {
            if (!type.asTypeName().toString().equals("sample.Amount")) {
                return Optional.empty();
            }
            return Optional.of(new CustomTypeCodec(
                    CodeBlock.of("$T.create($T.Type.STRING)", Schema.class, Schema.class),
                    value -> CodeBlock.of("$L.value()", value),
                    value -> CodeBlock.of("new $T($L.toString())", type.asTypeName(), value)));
        }
    }
}
