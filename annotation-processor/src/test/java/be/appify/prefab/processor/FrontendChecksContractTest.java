package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.processor.frontend.CapturingFrontend;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import be.appify.prefab.processor.operation.Operation;
import com.google.testing.compile.Compilation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.TypeElement;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static com.google.testing.compile.JavaFileObjects.forSourceString;
import static org.assertj.core.api.Assertions.assertThat;

class FrontendChecksContractTest {
    private static final String TODO = """
            package test.checkscontract;
            import be.appify.prefab.core.annotations.*;
            import be.appify.prefab.core.annotations.operation.*;
            import org.springframework.data.annotation.Id;
            @Aggregate(frontends = Frontend.MCP)
            %s
            @GetById(exposure = Exposure.INTERNAL)
            @GetList(frontends = Frontend.REST)
            public record Todo(@Id String id, String title) {
                @Create public Todo(String title) { this("id", title); }
            }
            """;
    private static final String SHAPE = """
            package test.checkscontract;
            import be.appify.prefab.core.annotations.*;
            import be.appify.prefab.core.annotations.operation.*;
            import org.springframework.data.annotation.Id;
            @Aggregate(frontends = Frontend.MCP)
            %s
            public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                record Circle(@Id String id, String label) implements Shape {
                    @Create public Circle(String label) { this("circle", label); }
                }
                record Rectangle(@Id String id, String label) implements Shape {
                    @Create public Rectangle(String label) { this("rectangle", label); }
                }
            }
            """;
    private static final String MARKER = """
            package be.appify.prefab.test;
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;
            @Target(ElementType.TYPE)
            public @interface IntegrationTest {}
            """;

    @Test
    void checksReceiveSelectedOperationsForRegularAndPolymorphicAggregates() {
        var frontend = new ChecksFrontend();

        var compilation = compile(frontend, "", "", List.of());

        assertThat(compilation).succeeded();
        for (var entries : List.of(frontend.handwritten, frontend.conformance)) {
            var todo = entry(entries, "Todo");
            assertThat(todo.aggregate().isPolymorphic()).isFalse();
            assertThat(todo.operations()).extracting(Operation::name).containsExactly("create");
            assertThat(todo.aggregate().operations()).extracting(Operation::name).contains("getById", "getList");
            var shape = entry(entries, "Shape");
            assertThat(shape.aggregate().isPolymorphic()).isTrue();
            assertThat(shape.operations()).isNotEmpty();
            assertThat(shape.operations()).allMatch(operation -> operation.exposure() == Exposure.PUBLIC);
        }
    }

    @Test
    void checksRespectEachAggregateOverrideWhenGloballyDisabled() {
        var frontend = new ChecksFrontend();
        var enableHandwritten = """
                @Generate(plugin = be.appify.prefab.processor.handwritten.HandWrittenCodePlugin.class,
                          target = OutputTarget.MAIN)
                """;
        var enableConformance = """
                @Generate(plugin = be.appify.prefab.processor.ConformanceTestPlugin.class, target = OutputTarget.TEST)
                """;

        var compilation = compile(frontend, enableHandwritten, enableConformance,
                List.of("-Aprefab.plugin.handwrittencode.enabled=false",
                        "-Aprefab.plugin.conformancetest.enabled=false"));

        assertThat(compilation).succeeded();
        assertThat(frontend.handwritten).extracting(exposed -> exposed.aggregate().simpleName())
                .containsExactly("Todo");
        assertThat(frontend.conformance).extracting(exposed -> exposed.aggregate().simpleName())
                .containsExactly("Shape");
        assertThat(frontend.handwrittenTargets).containsEntry("Todo", OutputTarget.MAIN);
        assertThat(frontend.conformanceTargets).containsEntry("Shape", OutputTarget.TEST);
    }

    @Test
    void aggregateConformanceOptOutDoesNotDisableHandwrittenChecks() {
        var frontend = new ChecksFrontend();
        var todo = TODO.formatted("").replace("@Aggregate(frontends = Frontend.MCP)",
                "@Aggregate(frontends = Frontend.MCP, conformanceTest = false)");

        var compilation = javac().withProcessors(FrontendTestProcessors.with(frontend)).compile(
                forSourceString("be.appify.prefab.test.IntegrationTest", MARKER),
                forSourceString("test.checkscontract.Todo", todo),
                forSourceString("test.checkscontract.Shape", SHAPE.formatted("")));

        assertThat(compilation).succeeded();
        assertThat(frontend.handwritten).extracting(exposed -> exposed.aggregate().simpleName()).contains("Todo");
        assertThat(frontend.conformance).extracting(exposed -> exposed.aggregate().simpleName()).doesNotContain("Todo");
    }

    private static Compilation compile(
            ChecksFrontend frontend, String todoOverride, String shapeOverride, List<String> options) {
        return javac().withProcessors(FrontendTestProcessors.with(frontend)).withOptions(options).compile(
                forSourceString("be.appify.prefab.test.IntegrationTest", MARKER),
                forSourceString("test.checkscontract.Todo", TODO.formatted(todoOverride)),
                forSourceString("test.checkscontract.Shape", SHAPE.formatted(shapeOverride)));
    }

    private static ExposedOperations entry(List<ExposedOperations> entries, String simpleName) {
        return entries.stream()
                .filter(exposed -> exposed.aggregate().simpleName().equals(simpleName))
                .findFirst().orElseThrow();
    }

    private static final class ChecksFrontend extends CapturingFrontend {
        private final List<ExposedOperations> handwritten = new ArrayList<>();
        private final List<ExposedOperations> conformance = new ArrayList<>();
        private final Map<String, OutputTarget> handwrittenTargets = new LinkedHashMap<>();
        private final Map<String, OutputTarget> conformanceTargets = new LinkedHashMap<>();

        private ChecksFrontend() {
            super("mcp", FrontendPolicy.EXPLICIT);
        }

        @Override
        public void checkHandWrittenTypes(List<TypeElement> types, List<ExposedOperations> aggregates) {
            handwritten.addAll(aggregates);
            recordTargets(aggregates, handwrittenTargets);
        }

        @Override
        public void writeConformanceTests(List<ExposedOperations> aggregates) {
            conformance.addAll(aggregates);
            recordTargets(aggregates, conformanceTargets);
        }

        private void recordTargets(List<ExposedOperations> aggregates, Map<String, OutputTarget> targets) {
            var target = PluginOutputScope.current().map(PluginOutputScope.State::target).orElse(OutputTarget.DEFAULT);
            aggregates.forEach(exposed -> targets.put(exposed.aggregate().simpleName(), target));
        }
    }
}
