package be.appify.prefab.processor;

import be.appify.prefab.processor.frontend.CapturingFrontend;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.ParameterSpec;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class SharedRequestFrontendIsolationTest {
    private static final String DOCUMENT = """
            package test.isolation;
            import be.appify.prefab.core.annotations.*;
            import be.appify.prefab.core.annotations.operation.*;
            import be.appify.prefab.core.domain.Binary;
            import org.springframework.data.annotation.Id;
            @Aggregate
            public record Document(@Id String id, String title, Binary file) {
                @Create public Document(@Doc("Document title") @Example("Sample") String title, Binary file) {
                    this("id", title, file);
                }
                @Update public Document rename(String title) { return new Document(id, title, file); }
            }
            """;
    private static final String SHAPE = """
            package test.isolation;
            import be.appify.prefab.core.annotations.*;
            import be.appify.prefab.core.annotations.operation.*;
            import org.springframework.data.annotation.Id;
            @Aggregate
            public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                record Circle(@Id String id, String label) implements Shape {
                    @Create @RequestGroup("create") public Circle(String label) { this("circle", label); }
                    @Update @RequestGroup("rename") public Circle rename(String label) { return new Circle(id, label); }
                }
                record Rectangle(@Id String id, String label) implements Shape {
                    @Create @RequestGroup("create") public Rectangle(String label) { this("rectangle", label); }
                    @Update @RequestGroup("rename") public Rectangle rename(String label) { return new Rectangle(id, label); }
                }
            }
            """;

    @Test
    void frontendMethodHooksDoNotChangeSharedRequestsOrServices() throws IOException {
        var frontend = new ParameterFrontend();
        var without = compile(FrontendTestProcessors.withoutRest());
        var with = compile(FrontendTestProcessors.with(frontend));

        assertThat(without).succeeded();
        assertThat(with).succeeded();
        for (var name : List.of("CreateDocumentRequest", "DocumentRenameRequest", "DocumentService",
                "CreateShapeRequest", "ShapeRenameRequest", "ShapeService")) {
            assertThat(source(with, name)).isEqualTo(source(without, name));
        }
        assertThat(source(with, "CreateDocumentRequest")).contains("withFile(").doesNotContain("withTitle(");
        assertThat(source(with, "DocumentRenameRequest")).doesNotContain("withTitle(");
        assertThat(with.generatedSourceFile("test.isolation.infrastructure.http.DocumentController"))
                .isPresent();
        assertThat(frontend.transportParameter).hasValue("frontendTitle");
    }

    @Test
    void nonFrontendParameterHooksStillContributeToSharedRequestsAndServices() throws IOException {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.add(new SharedParameterPlugin());

        var compilation = compile(new PrefabProcessor(plugins));

        assertThat(compilation).succeeded();
        assertThat(source(compilation, "CreateDocumentRequest"))
                .contains("public CreateDocumentRequest withTitle(String title)");
        assertThat(source(compilation, "DocumentService")).contains("request.title().trim()");
    }

    @Test
    void processorOnlySwaggerDoesNotLeakIntoNoRestCompilation() throws Exception {
        assertThat(Class.forName("io.swagger.v3.oas.annotations.media.Schema")).isNotNull();
        var classpath = Arrays.stream(System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.toLowerCase(Locale.ROOT).contains("swagger-annotations"))
                .collect(Collectors.joining(File.pathSeparator));
        var compilation = javac().withOptions("-classpath", classpath)
                .withProcessors(FrontendTestProcessors.withoutRest())
                .compile(JavaFileObjects.forSourceString("test.isolation.Document", DOCUMENT));

        assertThat(compilation).succeeded();
        assertThat(source(compilation, "CreateDocumentRequest")).doesNotContain("io.swagger", "@Schema");
        var withSwagger = compile(FrontendTestProcessors.withoutRest());
        assertThat(withSwagger).succeeded();
        assertThat(source(withSwagger, "CreateDocumentRequest"))
                .isEqualTo(source(compilation, "CreateDocumentRequest"));
    }

    @Test
    void polymorphicBinaryServiceHasStorageWithoutAFrontend() throws IOException {
        var source = """
                package test.isolation;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.domain.Binary;
                import org.springframework.data.annotation.Id;
                @Aggregate public sealed interface Document permits Document.Photo, Document.Note {
                    record Photo(@Id String id, Binary file) implements Document {
                        @Create public Photo(Binary file) { this("id", file); }
                    }
                    record Note(@Id String id) implements Document {}
                }
                """;
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest()).compile(
                JavaFileObjects.forSourceString("test.isolation.Document", source));
        assertThat(compilation).succeeded();
        assertThat(source(compilation, "DocumentService"))
                .contains("StorageService storageService", "storageService.store(request.file())");
        assertThat(compilation.generatedSourceFile("test.isolation.infrastructure.http.DocumentController"))
                .isEmpty();
    }

    @Test
    void binaryOperationParametersRequireStorageEvenWithoutBinaryFields() throws IOException {
        var ordinary = """
                package test.isolation;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.domain.Binary;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Document(@Id String id) {
                    @Create public Document(Binary file) { this("id"); }
                    @Update public Document replace(Binary file) { return this; }
                }
                """;
        var polymorphic = """
                package test.isolation;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.domain.Binary;
                import org.springframework.data.annotation.Id;
                @Aggregate public sealed interface Shape permits Shape.Photo, Shape.Note {
                    record Photo(@Id String id) implements Shape {
                        @Create public Photo(Binary file) { this("id"); }
                        @Update public Photo replace(Binary file) { return this; }
                    }
                    record Note(@Id String id) implements Shape {}
                }
                """;
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest()).compile(
                JavaFileObjects.forSourceString("test.isolation.Document", ordinary),
                JavaFileObjects.forSourceString("test.isolation.Shape", polymorphic));
        assertThat(compilation).succeeded();
        for (var name : List.of("DocumentService", "ShapeService")) {
            assertThat(source(compilation, name))
                    .contains("StorageService storageService", "storageService.store(request.file())");
        }
    }

    @Test
    void routeChangesThatKeepTheKeysDoNotChangeSharedServiceKeysOrRequestFields() throws IOException {
        var source = """
                package test.isolation;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String zone, String label, long version) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "%s")
                    public Parcel(@ServiceKey String tenant, String zone, String label) {
                        this(tenant, zone, label, 0L);
                    }
                    @Update
                    @RestEndpoint(operation = Update.class, path = "%s")
                    public Parcel rename(@ServiceKey String tenant, String zone, String label) {
                        return new Parcel(tenant, zone, label, version);
                    }
                }
                """;
        var first = javac().withProcessors(FrontendTestProcessors.withoutRest()).compile(
                JavaFileObjects.forSourceString("test.isolation.Parcel", source.formatted("/{tenant}", "/{tenant}/rename")));
        var second = javac().withProcessors(FrontendTestProcessors.withoutRest()).compile(
                JavaFileObjects.forSourceString("test.isolation.Parcel", source.formatted("/{tenant}/new", "/{tenant}")));

        assertThat(first).succeeded();
        assertThat(second).succeeded();
        for (var name : List.of("CreateParcelRequest", "ParcelRenameRequest", "ParcelService")) {
            assertThat(source(first, name)).isEqualTo(source(second, name));
        }
        assertThat(source(first, "CreateParcelRequest")).contains("String zone", "String label")
                .doesNotContain("String tenant");
        assertThat(source(first, "ParcelService"))
                .contains("create(String tenant, @Valid CreateParcelRequest request)")
                .contains("rename(String id, String tenant, @Valid ParcelRenameRequest request)");
    }

    private static Compilation compile(PrefabProcessor processor) {
        return javac().withProcessors(processor).compile(
                JavaFileObjects.forSourceString("test.isolation.Document", DOCUMENT),
                JavaFileObjects.forSourceString("test.isolation.Shape", SHAPE));
    }

    private static final class SharedParameterPlugin implements PrefabPlugin {
        @Override
        public int order() {
            return -1;
        }

        @Override
        public Optional<ParameterSpec> requestBodyParameter(VariableManifest parameter) {
            return parameter.name().equals("title")
                    ? Optional.of(ParameterSpec.builder(String.class, "title").build())
                    : Optional.empty();
        }

        @Override
        public Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
            return parameter.name().equals("title")
                    ? Optional.of(ParameterSpec.builder(String.class, "title").build())
                    : Optional.empty();
        }

        @Override
        public Optional<CodeBlock> mapRequestParameter(VariableManifest parameter) {
            return parameter.name().equals("title")
                    ? Optional.of(CodeBlock.of("request.title().trim()"))
                    : Optional.empty();
        }
    }

    private static String source(Compilation compilation, String simpleName) throws IOException {
        return compilation.generatedSourceFile("test.isolation.application." + simpleName)
                .orElseThrow().getCharContent(false).toString();
    }

    private static final class ParameterFrontend extends CapturingFrontend {
        private PrefabContext context;
        private Optional<String> transportParameter = Optional.empty();

        private ParameterFrontend() {
            super("isolation", FrontendPolicy.ALL_PUBLIC);
        }

        @Override
        public void initContext(PrefabContext context) {
            this.context = context;
        }

        @Override
        public Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
            return parameter.name().equals("title")
                    ? Optional.of(ParameterSpec.builder(String.class, "frontendTitle").build())
                    : Optional.empty();
        }

        @Override
        public Optional<ParameterSpec> requestBodyParameter(VariableManifest parameter) {
            return Optional.of(ParameterSpec.builder(String.class, "frontendBody").build());
        }

        @Override
        public Optional<CodeBlock> mapRequestParameter(VariableManifest parameter) {
            return Optional.of(CodeBlock.of("$S", "frontend mapping"));
        }

        @Override
        public void writeFrontend(AggregateOperations aggregate, List<Operation> operations) {
            operations.stream().filter(operation -> operation instanceof Operation.Create)
                    .map(operation -> (ExecutableElement) operation.source())
                    .flatMap(element -> element.getParameters().stream())
                    .filter(parameter -> parameter.getSimpleName().contentEquals("title"))
                    .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                    .findFirst()
                    .ifPresent(parameter -> transportParameter = context.requestParameterBuilder()
                            .buildMethodParameter(parameter).map(ParameterSpec::name));
        }
    }
}
