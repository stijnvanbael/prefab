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

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static com.google.testing.compile.JavaFileObjects.forSourceString;
import static org.assertj.core.api.Assertions.assertThat;

class FrontendContractTest {
    private static final String IMPORTS = """
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Exposure;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.rest.Create;
            import be.appify.prefab.core.annotations.rest.Delete;
            import be.appify.prefab.core.annotations.rest.GetById;
            import be.appify.prefab.core.annotations.rest.GetList;
            import be.appify.prefab.core.annotations.rest.Update;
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

                    @Update(path = "/audit", exposure = Exposure.INTERNAL)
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
        assertThat(controller(compilation)).doesNotContain("create(").doesNotContain("rename(")
                .doesNotContain("getList(").doesNotContain("getById(").doesNotContain("delete(");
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
            import be.appify.prefab.core.annotations.rest.Create;
            import be.appify.prefab.core.annotations.rest.GetById;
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
                        import be.appify.prefab.core.annotations.rest.Autocomplete;
                        import be.appify.prefab.core.annotations.rest.Create;
                        import be.appify.prefab.core.annotations.rest.Download;
                        import be.appify.prefab.core.annotations.rest.GetById;
                        import be.appify.prefab.core.annotations.rest.Streaming;
                        import be.appify.prefab.core.domain.Binary;
                        import org.springframework.data.annotation.Id;

                        @Aggregate
                        @GetById
                        public record Library(@Id String id, @Autocomplete String name, @Download Binary cover) {
                            @Create
                            public Library(String name, Binary cover) {
                                this(java.util.UUID.randomUUID().toString(), name, cover);
                            }

                            @Streaming(path = "/updates", event = "update")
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
