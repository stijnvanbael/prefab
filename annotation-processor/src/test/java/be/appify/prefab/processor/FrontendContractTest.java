package be.appify.prefab.processor;

import be.appify.prefab.processor.frontend.CapturingFrontend;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import com.google.testing.compile.Compilation;
import java.io.IOException;
import java.util.List;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static com.google.testing.compile.JavaFileObjects.forSourceString;
import static org.assertj.core.api.Assertions.assertThat;

class FrontendContractTest {
    private static final String IMPORTS = """
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Exposure;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.Delete;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.GetList;
            import be.appify.prefab.core.annotations.operation.Update;
            import java.util.UUID;
            import org.springframework.data.annotation.Id;
            import org.springframework.data.annotation.Version;
            """;

    private static JavaFileObject todo(String aggregateAttributes, String createAttributes, String renameAttributes,
            String deleteAttributes) {
        return forSourceString("frontends.Todo", """
                package frontends;

                %s

                @Aggregate%s
                @GetById
                @GetList
                @Delete%s
                public record Todo(@Id String id, @Version long version, String title) {

                    @Create%s
                    public Todo(String title) {
                        this(UUID.randomUUID().toString(), 0L, title);
                    }

                    @Update%s
                    public Todo rename(String title) {
                        return new Todo(id, version, title);
                    }

                    @be.appify.prefab.core.annotations.rest.RestEndpoint(
                            operation = Update.class, path = "/audit")
                    @Update(exposure = Exposure.INTERNAL)
                    public Todo audit(String title) {
                        return this;
                    }
                }
                """.formatted(IMPORTS, aggregateAttributes, deleteAttributes, createAttributes, renameAttributes));
    }

    private static Compilation compile(CapturingFrontend frontend, List<String> options, JavaFileObject... sources) {
        return javac().withProcessors(FrontendTestProcessors.with(frontend)).withOptions(options).compile(sources);
    }

    private static String controller(Compilation compilation) throws IOException {
        return compilation.generatedSourceFile("frontends.infrastructure.http.TodoController")
                .orElseThrow().getCharContent(true).toString();
    }

    @Test
    void anApplicationWithoutSelectionExposesEveryPublicOperationOverRestAndNothingOverExplicitFrontends()
            throws IOException {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), todo("", "", "", ""));

        assertThat(compilation).succeeded();
        assertThat(controller(compilation)).contains("create(").contains("rename(").contains("getList(")
                .contains("getById(").contains("delete(").doesNotContain("audit(");
        assertThat(mcp.writtenAggregates()).isEmpty();
    }

    @Test
    void anAggregateThatSelectsAnotherFrontendIsNoLongerExposedOverRest() throws IOException {

        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), todo("(frontends = Frontend.MCP)", "", "", ""));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("frontends.infrastructure.http.TodoController")).isEmpty();
        assertThat(mcp.exposedNames("Todo")).containsExactly("create", "getById", "getList", "rename", "delete");
        assertThat(mcp.testSupportNames("Todo")).isEqualTo(mcp.exposedNames("Todo"));
    }

    @Test
    void anOperationSelectionReplacesTheAggregateSelection() throws IOException {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), todo("(frontends = Frontend.REST)",
                "(frontends = {Frontend.REST, Frontend.MCP})", "(frontends = Frontend.MCP)", ""));

        assertThat(compilation).succeeded();
        assertThat(controller(compilation)).contains("create(").contains("getById(").contains("delete(")
                .doesNotContain("rename(");
        assertThat(mcp.exposedNames("Todo")).containsExactly("create", "rename");
    }

    @Test
    void anInternalOperationIsNeverExposedEvenWhenItSelectsAFrontend() {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);
        var source = forSourceString("frontends.Hidden", """
                package frontends;

                %s

                @Aggregate
                public record Hidden(@Id String id, String name) {
                    @Create(exposure = Exposure.INTERNAL, frontends = Frontend.MCP)
                    public Hidden(String name) {
                        this(UUID.randomUUID().toString(), name);
                    }
                }
                """.formatted(IMPORTS));

        var compilation = compile(mcp, List.of(), source);

        assertThat(compilation).succeeded();
        assertThat(mcp.writtenAggregates()).isEmpty();
        assertThat(mcp.modelOf("Hidden").operations()).hasSize(1);
    }

    @ParameterizedTest(name = "-Aprefab.frontend.{0}.default={1}: mcp exposes {2}")
    @CsvSource(delimiter = ';', value = {
            "mcp; all; create|getById|getList|rename|delete",
            "mcp; explicit; ''",
            "mcp; ALL; create|getById|getList|rename|delete"
    })
    void theDefaultPolicyOfAFrontendCanBeOverridden(String frontend, String value, String expected) {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of("-Aprefab.frontend.%s.default=%s".formatted(frontend, value)),
                todo("", "", "", ""));

        assertThat(compilation).succeeded();
        assertThat(mcp.exposedNames("Todo")).containsExactlyElementsOf(
                expected.isBlank() || expected.equals("''") ? List.of() : List.of(expected.split("\\|")));
    }

    @Test
    void restCanBeMadeExplicit() throws IOException {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of("-Aprefab.frontend.rest.default=explicit"), todo("", "",
                "(frontends = Frontend.REST)", ""));

        assertThat(compilation).succeeded();
        assertThat(controller(compilation)).contains("rename(").doesNotContain("create(")
                .doesNotContain("getById(").doesNotContain("delete(");
    }

    @Test
    void withoutRestTheApplicationServiceStillGeneratesButNoController() throws IOException {
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest())
                .compile(todo("", "", "", ""));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("frontends.infrastructure.http.TodoController")).isEmpty();
        assertThat(compilation.generatedSourceFile("frontends.application.TodoService")).isPresent();
    }

    @Test
    void withoutRestAsyncCreatesMayShareAnHttpMapping() {
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest())
                .compile(sourceOf("rest/asyncduplicatemapping/source/Order.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("rest.asyncduplicatemapping.infrastructure.http.OrderController"))
                .isEmpty();
        assertThat(compilation).generatedSourceFile("rest.asyncduplicatemapping.application.OrderService")
                .contentsAsUtf8String().contains("placeOrder(");
        assertThat(compilation).generatedSourceFile("rest.asyncduplicatemapping.application.OrderService")
                .contentsAsUtf8String().contains("quickOrder(");
    }

    @Test
    void internalAsyncCreateDoesNotConflictWithAnExposedHttpMapping() throws IOException {
        var source = sourceOf("rest/asyncduplicatemapping/source/Order.java").getCharContent(true).toString()
                .replaceAll("@Create\\s+public static void quickOrder",
                        "@Create(exposure = be.appify.prefab.core.annotations.Exposure.INTERNAL)\n"
                                + "    public static void quickOrder");
        assertThat(source).contains("@Create(exposure = be.appify.prefab.core.annotations.Exposure.INTERNAL)");

        var compilation = compile(new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT), List.of(),
                forSourceString("rest.asyncduplicatemapping.Order", source));

        assertThat(compilation).succeeded();
        var controller = compilation.generatedSourceFile("rest.asyncduplicatemapping.infrastructure.http.OrderController")
                .orElseThrow().getCharContent(true).toString();
        assertThat(controller).contains("placeOrder(").doesNotContain("quickOrder(");
        assertThat(compilation).generatedSourceFile("rest.asyncduplicatemapping.application.OrderService")
                .contentsAsUtf8String().contains("placeOrder(");
        assertThat(compilation).generatedSourceFile("rest.asyncduplicatemapping.application.OrderService")
                .contentsAsUtf8String().contains("quickOrder(");
    }

    @Test
    void withoutRestViewsAndCommandsGenerateServicesButNoHttpAdapters() {
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest()).compile(
                forSourceString("viewwithoutrest.Item", """
                        package viewwithoutrest;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        @GetById
                        public record Item(@Id String id, String name) {
                            @Create
                            public Item(String name) { this("generated", name); }
                        }
                        """),
                forSourceString("viewwithoutrest.ItemSummary", """
                        package viewwithoutrest;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.ViewOf;
                        @ViewOf(Item.class)
                        @GetById
                        public record ItemSummary(String name) {}
                        """),
                forSourceString("viewwithoutrest.ItemForm", """
                        package viewwithoutrest;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.ViewOf;
                        import be.appify.prefab.core.annotations.rest.RestEndpoint;
                        import viewwithoutrest.application.CreateItemRequest;
                        @ViewOf(Item.class)
                        @Create
                        @RestEndpoint(operation = Create.class, path = "/custom")
                        public record ItemForm(String name) {
                            public CreateItemRequest toRequest() { return new CreateItemRequest(name); }
                        }
                        """),
                forSourceString("viewwithoutrest.ItemEditor", """
                        package viewwithoutrest;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.Update;
                        import be.appify.prefab.core.view.ViewCommands;
                        import org.springframework.stereotype.Component;
                        @Component
                        public class ItemEditor implements ViewCommands<Item> {
                            @Update
                            public void rename(String id, String name) {}
                            @Create
                            public void create(String name, String description) {}
                            @Create
                            public void duplicateMapping(String name) {}
                        }
                        """));

        assertThat(compilation).succeeded();
        for (var type : List.of("ItemSummary", "ItemForm", "ItemEditor")) {
            assertThat(compilation.generatedSourceFile("viewwithoutrest.application." + type + "Service")).isPresent();
            assertThat(compilation.generatedSourceFile("viewwithoutrest.infrastructure.http." + type + "Controller"))
                    .isEmpty();
            assertThat(compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "viewwithoutrest/" + type + "Client.java"))
                    .isEmpty();
        }
        assertThat(compilation).generatedSourceFile("viewwithoutrest.application.ItemEditorService")
                .contentsAsUtf8String().contains("create(String name, String description)");
    }

    @Test
    void selectingRestWithoutItsModuleNamesTheMissingDependency() {
        var compilation = javac().withProcessors(FrontendTestProcessors.withoutRest())
                .compile(todo("(frontends = Frontend.REST)", "", "", ""));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("unknown frontend 'rest'");
        assertThat(compilation).hadErrorContaining("add the prefab-rest module to the annotation processor path");
    }

    @Test
    void anIdThatNoFrontendDeclaresIsACompileErrorNamingTheModuleToAdd() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(todo("(frontends = {Frontend.REST, Frontend.MCP})", "", "", ""));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("[@Aggregate] Todo: unknown frontend 'mcp'");
        assertThat(compilation).hadErrorContaining("add the prefab-mcp module to the annotation processor path");
    }

    @Test
    void aMisspelledIdOnAnOperationIsReportedOnThatOperation() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(todo("", "", "(frontends = \"rset\")", ""));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("[@Update] rename: unknown frontend 'rset'");
        assertThat(compilation).hadErrorContaining("check the spelling of the id");
    }

    @Test
    void invalidDefaultPolicyOptionsAreCompileErrors() {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of("-Aprefab.frontend.mcp.default=sometimes",
                "-Aprefab.frontend.graphql.default=all"), todo("", "", "", ""));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("the value must be 'all' or 'explicit'");
        assertThat(compilation).hadErrorContaining("-Aprefab.frontend.graphql.default");
    }

    @Test
    void everyFrontendContributesItsOwnSectionToTheAgentContext() throws IOException {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), todo("", "(frontends = Frontend.MCP)", "", ""));

        assertThat(compilation).succeeded();
        var markdown = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "prefab/agent-context.md")
                .orElseThrow().getCharContent(true).toString();
        assertThat(markdown)
                .contains("- Operations:")
                .contains("  - `create` (authenticated): mcp\n")
                .contains("  - `rename` (authenticated): rest\n")
                .contains("  - `audit` (authenticated): service only\n")
                .contains("## REST endpoints\n\n### Todo\n\n")
                .contains("- `PUT /todos/{id}` (update via rename)")
                .doesNotContain("`POST /todos` (create)")
                .contains("## mcp tools");
        assertThat(markdown.indexOf("## Aggregates")).isLessThan(markdown.indexOf("## REST endpoints"));
    }

    private static final String ORDER = """
            package frontends;

            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.GetById;
            import org.springframework.data.annotation.Id;

            @Aggregate
            @GetById(frontends = Frontend.MCP)
            public record Order(@Id String id, String customer) {
                @Create
                public Order(String customer) {
                    this(java.util.UUID.randomUUID().toString(), customer);
                }
            }
            """;

    private static JavaFileObject handler(String mapping) {
        return forSourceString("frontends.OrderHandler", """
                package frontends;

                import org.springframework.web.bind.annotation.*;

                @RestController
                @RequestMapping("/orders")
                class OrderHandler {
                    @%s
                    String handle() {
                        return "";
                    }
                }
                """.formatted(mapping));
    }

    @Test
    void aHandWrittenHandlerMayMapAnEndpointThatRestDoesNotExpose() {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), forSourceString("frontends.Order", ORDER),
                handler("GetMapping(\"/{id}\")"));

        assertThat(compilation).succeeded();
    }

    @Test
    void aHandWrittenHandlerIsStillReportedForAnEndpointThatRestExposes() {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(), forSourceString("frontends.Order", ORDER),
                handler("PostMapping"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("maps POST /orders");
    }

    @Test
    void theRestSectionOfTheAgentContextAlsoListsDownloadsStreamsAndAutocompletes() throws IOException {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);

        var compilation = compile(mcp, List.of(),
                forSourceString("frontends.Library", """
                        package frontends;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.operation.Autocomplete;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.Download;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.Streaming;
                        import be.appify.prefab.core.domain.Binary;
                        import org.springframework.data.annotation.Id;

                        @Aggregate
                        @GetById
                        public record Library(@Id String id, @Autocomplete String name, @Download Binary cover) {
                            @Create
                            public Library(String name, Binary cover) {
                                this(java.util.UUID.randomUUID().toString(), name, cover);
                            }

                            @be.appify.prefab.core.annotations.rest.RestEndpoint(
                                    operation = Streaming.class, path = "/updates")
                            @Streaming(event = "update")
                            public java.util.stream.Stream<String> updates() {
                                return java.util.stream.Stream.of("one");
                            }
                        }
                        """));

        assertThat(compilation).succeeded();
        var markdown = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "prefab/agent-context.md")
                .orElseThrow().getCharContent(true).toString();
        assertThat(markdown)
                .contains("- `GET /libraries/{id}/cover` (download cover)")
                .contains("- `GET /libraries/{id}/updates` (stream via updates)")
                .contains("- `GET /libraries/name/autocomplete` (autocomplete name)");
    }
}
