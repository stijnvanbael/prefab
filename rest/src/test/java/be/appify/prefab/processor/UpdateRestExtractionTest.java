package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import com.google.testing.compile.JavaFileObjects;
import java.util.ArrayList;
import java.util.ServiceLoader;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class UpdateRestExtractionTest {
    private static final String SOURCE = """
            package test.update;

            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.AsyncCommit;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.Update;
            import be.appify.prefab.core.annotations.rest.RestEndpoint;
            import org.springframework.data.annotation.Id;

            @Aggregate
            @GetById(frontends = Frontend.REST)
            public record Item(@Id String id, String name) {
                @Update(frontends = Frontend.REST)
                @RestEndpoint(operation = Update.class, method = "POST", path = "/rename")
                public Item rename(String name) { return new Item(id, name); }

                @Update(frontends = Frontend.REST)
                @AsyncCommit
                @RestEndpoint(operation = Update.class, path = "/notify")
                public Item notifyChange() { return this; }

                @Update
                @RestEndpoint(operation = Update.class, path = "/hide")
                public Item hide(String name) { return new Item(id, name); }
            }
            """;

    @Test
    void selectedSynchronousAndAsynchronousUpdatesLeaveHiddenServiceIntact() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.update.Item", SOURCE));

        assertThat(compilation).succeeded();
        var service = assertThat(compilation).generatedSourceFile("test.update.application.ItemService")
                .contentsAsUtf8String();
        service.contains("rename(");
        service.contains("notifyChange(");
        service.contains("hide(");
        var controller = assertThat(compilation).generatedSourceFile("test.update.infrastructure.http.ItemController")
                .contentsAsUtf8String();
        controller.contains("path = \"/{id}/rename\"");
        controller.contains("path = \"/{id}/notify\"");
        controller.contains("ResponseEntity.accepted()");
        controller.doesNotContain("hide(");
        var client = assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/update/ItemClient.java")
                .contentsAsUtf8String();
        client.contains("/items/{id}/rename");
        client.contains("/items/{id}/notify");
        client.contains("isAccepted()");
        client.doesNotContain("hide(");
    }

    @Test
    void disablingUpdatePluginSuppressesRegularContributions() {
        var source = SOURCE.replace("@Aggregate\n", """
                @Aggregate
                @be.appify.prefab.core.annotations.Generate(
                    plugin = be.appify.prefab.processor.rest.update.UpdatePlugin.class, enabled = false)
                """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.update.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.update.application.ItemService")
                .contentsAsUtf8String().doesNotContain("rename(");
        assertThat(compilation).generatedSourceFile("test.update.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("rename(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/update/ItemClient.java")
                .contentsAsUtf8String().doesNotContain("rename(");
    }

    @Test
    void testTargetRoutesUpdateContributionToClientOnly() {
        var source = SOURCE.replace("@Aggregate\n", """
                @Aggregate
                @be.appify.prefab.core.annotations.Generate(
                    plugin = be.appify.prefab.processor.rest.update.UpdatePlugin.class,
                    target = be.appify.prefab.core.annotations.OutputTarget.TEST)
                """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.update.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.update.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("rename(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/update/ItemClient.java")
                .contentsAsUtf8String().contains("rename(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/update/application/ItemRenameRequest.java")
                .contentsAsUtf8String().contains("record ItemRenameRequest");
    }

    @Test
    void disablingUpdatePluginSuppressesPolymorphicContributions() {
        var source = """
                package test.update;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.processor.rest.update.UpdatePlugin;
                import org.springframework.data.annotation.Id;

                @Aggregate
                @GetById
                @Generate(plugin = UpdatePlugin.class, enabled = false)
                public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(@Id String id, double size) implements Shape {
                        @Update public Circle resize(double size) { return new Circle(id, size); }
                    }
                    record Rectangle(@Id String id, double size) implements Shape {
                        @Update public Rectangle resize(double size) { return new Rectangle(id, size); }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.update.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.update.application.ShapeService")
                .contentsAsUtf8String().doesNotContain("circleResize(");
        assertThat(compilation).generatedSourceFile("test.update.infrastructure.http.ShapeController")
                .contentsAsUtf8String().doesNotContain("resize(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/update/ShapeClient.java")
                .contentsAsUtf8String().doesNotContain("circleResize(");
    }

    @Test
    void updateServicesAndRequestsRemainAvailableWithoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = SOURCE.replace("frontends = Frontend.REST", "");
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.update.Item", source));

        assertThat(compilation).succeeded();
        var service = assertThat(compilation).generatedSourceFile("test.update.application.ItemService")
                .contentsAsUtf8String();
        service.contains("rename(");
        service.contains("notifyChange(");
        service.contains("hide(");
        assertThat(compilation).generatedSourceFile("test.update.application.ItemRenameRequest")
                .contentsAsUtf8String().contains("record ItemRenameRequest");
        org.assertj.core.api.Assertions.assertThat(compilation.generatedSourceFile(
                "test.update.infrastructure.http.ItemController")).isEmpty();
    }
}
