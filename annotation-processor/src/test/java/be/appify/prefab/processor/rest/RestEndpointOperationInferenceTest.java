package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class RestEndpointOperationInferenceTest {
    private static final String SOURCE = """
            package test.inference;
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.operation.*;
            import be.appify.prefab.core.annotations.rest.RestEndpoint;
            import be.appify.prefab.core.service.Reference;
            import org.springframework.data.annotation.Id;
            import org.springframework.data.annotation.Version;
            %s
            @Aggregate
            public record Order(@Id Reference<Order> id, @Version long version, String status) {
                @Create
                public Order(String status) {
                    this(Reference.create(), 0L, status);
                }
                %s
            }
            """;

    @Test
    void methodUsesItsOnlyOperationAndTheDefaultMethodOfThatOperation() {
        var result = compile("", """
                @Update
                @RestEndpoint(path = "/cancellation")
                public Order cancel() { return this; }
                """);

        assertThat(result).succeeded();
        assertThat(mapping(result)).contains("method=RequestMethod.PUT,path=\"/{id}/cancellation\"");
    }

    @Test
    void methodKeepsAnExplicitHttpMethod() {
        var result = compile("", """
                @Update
                @RestEndpoint(path = "/cancellation", method = "POST")
                public Order cancel() { return this; }
                """);

        assertThat(result).succeeded();
        assertThat(mapping(result)).contains("method=RequestMethod.POST,path=\"/{id}/cancellation\"");
    }

    @Test
    void constructorUsesItsOnlyOperation() {
        var result = javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString(
                "test.inference.Order", SOURCE.formatted("", "").replace("@Create\n",
                        "@Create @RestEndpoint(path = \"/quick\")\n")));

        assertThat(result).succeeded();
        assertThat(mapping(result)).contains("method=RequestMethod.POST,path=\"/quick\"");
    }

    @Test
    void typeWithOneOperationUsesIt() {
        var result = compile("@GetList @RestEndpoint(path = \"/open\")", "");

        assertThat(result).succeeded();
        assertThat(mapping(result)).contains("method=RequestMethod.GET,path=\"/open\"");
    }

    @Test
    void anExplicitOperationStillWinsOverInference() {
        var result = compile("@GetList @GetById", """
                @Update
                @RestEndpoint(operation = Update.class, path = "/cancellation")
                public Order cancel() { return this; }
                """);

        assertThat(result).succeeded();
    }

    @Test
    void rejectsAnEndpointOnAnElementWithoutOperation() {
        var result = compile("", """
                @RestEndpoint(path = "/cancellation")
                public Order cancel() { return this; }
                """);

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@RestEndpoint] 'cancel' declares no operation annotation");
        assertThat(result).hadErrorContaining("@RestEndpoint(operation = Update.class, path = \"...\")");
    }

    @Test
    void rejectsAnEndpointOnAnElementWithSeveralOperations() {
        var result = compile("@GetList @GetById @RestEndpoint(path = \"/all\")", "");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining(
                "[@RestEndpoint] 'Order' declares several operations (@GetById, @GetList)");
        assertThat(result).hadErrorContaining("@RestEndpoint(operation = GetById.class, path = \"...\")");
    }

    @Test
    void rejectsTheSameOperationConfiguredTwice() {
        var result = compile("", """
                @Update
                @RestEndpoint(path = "/cancellation")
                @RestEndpoint(operation = Update.class, path = "/cancel")
                public Order cancel() { return this; }
                """);

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@RestEndpoint] 'cancel' configures @Update more than once");
    }

    /** The generated controller without whitespace, so assertions do not depend on JavaPoet's formatting. */
    private static String mapping(Compilation result) {
        return result.generatedSourceFile("test.inference.infrastructure.http.OrderController")
                .map(file -> {
                    try {
                        return file.getCharContent(true).toString().replaceAll("\\s+", "");
                    } catch (IOException exception) {
                        throw new UncheckedIOException("Cannot read the generated controller", exception);
                    }
                })
                .orElseThrow();
    }

    private static Compilation compile(String typeAnnotations, String member) {
        return javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString(
                "test.inference.Order", SOURCE.formatted(typeAnnotations, member)));
    }
}
