package be.appify.prefab.avro.processor;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class GenericAvroBindingTest {
    @Test
    void detectsPayloadSchemaCollisionsInAnOverriddenNamespaceAcrossJavaPackages() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("generic.Changed", """
                        package generic;
                        import be.appify.prefab.core.annotations.Event;
                        import be.appify.prefab.avro.format.AvroFormat;
                        @Event(topic = "first", format = AvroFormat.class, typeArguments = a.Payload.class)
                        @Event(topic = "second", format = AvroFormat.class, typeArguments = b.Payload.class)
                        public record Changed<T>(T payload) {}
                        """),
                JavaFileObjects.forSourceString("a.Payload", """
                        package a;
                        @be.appify.prefab.core.annotations.AvroSchema(namespace = "shared", name = "Payload")
                        public record Payload(String value, int count) {}
                        """),
                JavaFileObjects.forSourceString("b.Payload", """
                        package b;
                        @be.appify.prefab.core.annotations.AvroSchema(namespace = "shared", name = "Payload")
                        public record Payload(String value, int count) {}
                        """));
        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Avro schema name collision between");
    }

    @Test
    void generatesIndependentSchemasConvertersAndRegistrations() throws Exception {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("generic.Changed", """
                        package generic;
                        import be.appify.prefab.core.annotations.Event;
                        import be.appify.prefab.avro.format.AvroFormat;
                        @Event(topic = "strings", format = AvroFormat.class, typeArguments = String.class)
                        @Event(topic = "numbers", format = AvroFormat.class, typeArguments = Integer.class)
                        public record Changed<T>(T payload) {}
                        """));
        assertThat(compilation).succeeded();
        var schemas = compilation.generatedSourceFiles().stream()
                .filter(file -> file.getName().endsWith("SchemaFactory.java")).toList();
        assertThat(schemas).hasSize(2);
        for (var schema : schemas) {
            var source = schema.getCharContent(false).toString();
            assertThat(source).contains("Schema.createRecord(\"Changed_")
                    .containsAnyOf("Schema.Type.STRING", "Schema.Type.INT");
        }
        var registrars = compilation.generatedSourceFiles().stream()
                .filter(file -> file.getName().endsWith("ReaderSchemaRegistrar.java")).toList();
        assertThat(registrars).hasSize(2);
        for (var registrar : registrars) {
            assertThat(registrar.getCharContent(false).toString())
                    .contains("format.registerConverters(type, writer::convert, reader::convert)")
                    .contains("new EventType<Changed<").doesNotContain("Changed.class");
        }
    }

    @Test
    void generatesAvroInfrastructureOnlyForBindingsThatSelectAvro() throws Exception {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("generic.Mixed", """
                        package generic;
                        import be.appify.prefab.core.annotations.Event;
                        import be.appify.prefab.avro.format.AvroFormat;
                        @Event(topic = "json", typeArguments = String.class)
                        @Event(topic = "avro", format = AvroFormat.class, typeArguments = Integer.class)
                        public record Mixed<T>(T payload) {}
                        """),
                JavaFileObjects.forSourceString("generic.Reversed", """
                        package generic;
                        import be.appify.prefab.core.annotations.Event;
                        import be.appify.prefab.avro.format.AvroFormat;
                        @Event(topic = "avro", format = AvroFormat.class, typeArguments = Integer.class)
                        @Event(topic = "json", typeArguments = String.class)
                        public record Reversed<T>(T payload) {}
                        """));

        assertThat(compilation).succeeded();
        var schemas = compilation.generatedSourceFiles().stream()
                .filter(file -> file.getName().endsWith("SchemaFactory.java")).toList();
        assertThat(schemas).hasSize(2);
        for (var schema : schemas) {
            assertThat(schema.getCharContent(false).toString()).contains("Schema.Type.INT");
        }
    }

    @Test
    void rejectsGenericAvroInterfacesRatherThanGeneratingErasedConverters() {
        var source = JavaFileObjects.forSourceString("example.Changed", """
                package example;
                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.avro.format.AvroFormat;
                @Event(topic = "changes", format = AvroFormat.class, typeArguments = String.class)
                public interface Changed<T> {}
                """);

        var compilation = javac().withProcessors(new PrefabProcessor()).compile(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Generic Avro bindings require code-first records");
    }
}
