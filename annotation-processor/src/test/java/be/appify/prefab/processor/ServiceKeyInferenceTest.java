package be.appify.prefab.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class ServiceKeyInferenceTest {
    private static final String PREFIX = """
            package test.keys;
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.operation.*;
            import be.appify.prefab.core.annotations.rest.RestEndpoint;
            import be.appify.prefab.core.service.Reference;
            import org.springframework.data.annotation.Id;
            """;

    @Test
    void aStandaloneStringParameterNamedLikeAPlaceholderIsAServiceKey() {
        var result = compile("test.keys.Item", PREFIX + """
                @Aggregate public record Item(@Id String id, String zone, String label, long version) {
                    @Create @RestEndpoint(path = "/{zone}")
                    public Item(String zone, String label) { this("id", zone, label, 0L); }
                    @Update @RestEndpoint(path = "/{zone}/rename")
                    public Item rename(String zone, String label) { return this; }
                }
                """);

        assertThat(result).succeeded();
        assertThat(result).generatedSourceFile("test.keys.application.ItemService")
                .contentsAsUtf8String().contains("create(String zone, @Valid CreateItemRequest request)");
        assertThat(result).generatedSourceFile("test.keys.application.CreateItemRequest")
                .contentsAsUtf8String().doesNotContain("String zone");
        assertThat(result).generatedSourceFile("test.keys.application.ItemService")
                .contentsAsUtf8String().contains("String id, String zone, @Valid ItemRenameRequest request");
    }

    @Test
    void aTypeLevelEndpointSuppliesThePlaceholder() {
        var result = compile("test.keys.Item", PREFIX + """
                @Aggregate
                @RestEndpoint(operation = Create.class, path = "/{zone}")
                public record Item(@Id String id, String zone, String label, long version) {
                    @Create public Item(String zone, String label) { this("id", zone, label, 0L); }
                }
                """);

        assertThat(result).succeeded();
        assertThat(result).generatedSourceFile("test.keys.application.ItemService")
                .contentsAsUtf8String().contains("create(String zone, @Valid CreateItemRequest request)");
    }

    @Test
    void aParameterWithoutAPlaceholderStaysARequestField() {
        var result = compile("test.keys.Item", PREFIX + """
                @Aggregate public record Item(@Id String id, String zone, String label, long version) {
                    @Create public Item(String zone, String label) { this("id", zone, label, 0L); }
                }
                """);

        assertThat(result).succeeded();
        assertThat(result).generatedSourceFile("test.keys.application.ItemService")
                .contentsAsUtf8String().contains("create(@Valid CreateItemRequest request)");
    }

    @Test
    void groupedPolymorphicVariantsKeepPlaceholdersAsRequestFields() {
        var result = compile("test.keys.Shape", PREFIX + """
                @Aggregate public sealed interface Shape permits Shape.Circle, Shape.Square {
                    record Circle(@Id String id, String zone, String label, long version) implements Shape {
                        @Create @RequestGroup("create") @RestEndpoint(path = "/{zone}")
                        public Circle(String zone, String label) { this("id", zone, label, 0L); }
                    }
                    record Square(@Id String id, String zone, String label, long version) implements Shape {
                        @Create @RequestGroup("create") @RestEndpoint(path = "/{zone}")
                        public Square(String zone, String label) { this("id", zone, label, 0L); }
                    }
                }
                """);

        assertThat(result).succeeded();
        assertThat(result).generatedSourceFile("test.keys.application.ShapeService")
                .contentsAsUtf8String().doesNotContain("String zone");
        assertThat(result).generatedSourceFile("test.keys.application.CreateShapeRequest")
                .contentsAsUtf8String().contains("String zone");
    }

    @Test
    void anExplicitServiceKeyStillWorksWhereTheRouteWouldInferIt() {
        var result = compile("test.keys.Item", PREFIX + """
                @Aggregate public record Item(@Id String id, String zone, String label, long version) {
                    @Create @RestEndpoint(path = "/{zone}")
                    public Item(@ServiceKey String zone, String label) { this("id", zone, label, 0L); }
                }
                """);

        assertThat(result).succeeded();
        assertThat(result).generatedSourceFile("test.keys.application.ItemService")
                .contentsAsUtf8String().contains("create(String zone, @Valid CreateItemRequest request)");
    }

    private static Compilation compile(String name, String source) {
        return javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString(name, source));
    }
}
