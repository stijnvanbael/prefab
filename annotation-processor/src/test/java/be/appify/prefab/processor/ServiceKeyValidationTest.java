package be.appify.prefab.processor;

import be.appify.prefab.processor.frontend.FrontendPlugin;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.util.ArrayList;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class ServiceKeyValidationTest {
    private static final String SOURCE = """
            package test.keys;
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
            import be.appify.prefab.core.annotations.operation.ServiceKey;
            import be.appify.prefab.core.annotations.operation.Update;
            import org.springframework.data.annotation.Id;
            @Aggregate public record Item(@Id String id, String label) {
                @Create public Item(String label) { this("id", label); }
                %s
            }
            """;

    @Test
    void rejectsUnsupportedStandaloneKeyTypeWithoutAnyFrontend() {
        var result = compile("@Update public Item rename(@ServiceKey Integer region) { return this; }");
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] standalone operation keys must be String.");
    }

    @Test
    void rejectsImplicitIdentifierCollision() {
        var result = compile("@Update public Item rename(@ServiceKey String id) { return this; }");
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] 'id' conflicts with the generated update identifier.");
    }

    @Test
    void rejectsAnnotationOnUnrelatedMethod() {
        var result = compile("public void helper(@ServiceKey String value) {}");
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] may only annotate an @Create or @Update parameter.");
    }

    @Test
    void rejectsGeneratedLocalAndRequestNames() {
        var result = compile("@Update public Item rename(@ServiceKey String aggregate, @ServiceKey String request) "
                + "{ return this; }");
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] 'aggregate' is reserved by generated code.");
        assertThat(result).hadErrorContaining("[@ServiceKey] 'request' is reserved by generated code.");
    }

    @Test
    void rejectsCollisionWithTheParentBinding() {
        var source = """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                @Aggregate record Project(@Id String id) {}
                @Aggregate public record Task(@Id String id, @Parent Reference<Project> project) {
                    @Create public Task(Reference<Project> project, @ServiceKey String projectId) {
                        this(projectId, project);
                    }
                }
                """;
        var result = compileSource("test.keys.Task", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] 'projectId' conflicts with the generated parent identifier.");
    }

    @Test
    void rejectsCollisionWithTheParentDeclaredOnAPolymorphicRoot() {
        var source = """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                @Aggregate record Project(@Id String id) {}
                @Aggregate public sealed interface Item permits Item.Task {
                    @Parent Reference<Project> project();
                    record Task(@Id String id, Reference<Project> project) implements Item {
                        @Create public Task(Reference<Project> project, @ServiceKey String projectId) {
                            this(projectId, project);
                        }
                    }
                }
                """;
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@ServiceKey] 'projectId' conflicts with the generated parent identifier.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "aggregate"})
    void rejectsReservedUpsertLookupNamesWithoutAnyFrontend(String key) {
        var source = """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, String label, long version) {
                    @Create @CreateOrUpdate(update = "rename", lookupKey = "%1$s")
                    public Item(String %1$s, String label) { this(%1$s, label, 0L); }
                    @Update public Item rename(String label) { return this; }
                }
                """.formatted(key);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@CreateOrUpdate] lookupKey '" + key
                + "' is reserved by generated code.");
    }

    @Test
    void rejectsMissingUpsertUpdateWithoutAnyFrontend() {
        var source = upsertSource("missing", "code", """
                @Update public Item rename(String label) { return this; }
                """);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@CreateOrUpdate] update must name exactly one @Update method.");
    }

    @Test
    void rejectsAmbiguousUpsertUpdateWithoutAnyFrontend() {
        var source = upsertSource("rename", "code", """
                @Update public Item rename(String label) { return this; }
                @Update public Item rename(long label) { return this; }
                """);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@CreateOrUpdate] update must name exactly one @Update method.");
    }

    @Test
    void rejectsMissingUpsertLookupParameterWithoutAnyFrontend() {
        var source = upsertSource("rename", "unknown", """
                @Update public Item rename(String label) { return this; }
                """);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@CreateOrUpdate] lookupKey must name a create constructor parameter.");
    }

    @Test
    void suggestsTheClosestUpsertUpdateAndLookupParameter() {
        var source = upsertSource("renmae", "cod", """
                @Update public Item rename(String label) { return this; }
                """);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("update must name exactly one @Update method. Did you mean 'rename'?");
        assertThat(result).hadErrorContaining("lookupKey must name a create constructor parameter. Did you mean 'code'?");
    }

    @Test
    void listsTheValidUpsertNamesWhenNoneIsClose() {
        var source = upsertSource("missing", "unknown", """
                @Update public Item rename(String label) { return this; }
                """);
        var result = compileSource("test.keys.Item", source);
        assertThat(result).failed();
        assertThat(result).hadErrorContaining("update must name exactly one @Update method. Valid names: 'rename'.");
        assertThat(result).hadErrorContaining(
                "lookupKey must name a create constructor parameter. Valid names: 'code', 'label'.");
    }

    private static String upsertSource(String update, String lookupKey, String updateMethods) {
        return """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, String label, long version) {
                    @Create @CreateOrUpdate(update = "%1$s", lookupKey = "%2$s")
                    public Item(String code, String label) { this(code, label, 0L); }
                    %3$s
                }
                """.formatted(update, lookupKey, updateMethods);
    }

    private static Compilation compile(String method) {
        return compileSource("test.keys.Item", SOURCE.formatted(method));
    }

    private static Compilation compileSource(String name, String source) {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(FrontendPlugin.class::isInstance);
        return javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString(name, source));
    }
}
