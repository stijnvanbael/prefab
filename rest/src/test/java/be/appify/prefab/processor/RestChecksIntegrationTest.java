package be.appify.prefab.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class RestChecksIntegrationTest {
    private static final String AGGREGATE = """
            package test.checks;
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.GetList;
            import org.springframework.data.annotation.Id;
            %s
            @GetById
            @GetList
            public record Order(@Id String id, String customer) {
                @Create public Order(String customer) { this("id", customer); }
            }
            """;
    private static final String INTEGRATION_TEST = """
            package be.appify.prefab.test;
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Target;
            @Target(ElementType.TYPE)
            public @interface IntegrationTest {}
            """;
    private static final String CONTROLLER = """
            package test.checks;
            import org.springframework.web.bind.annotation.*;
            %s
            @RestController
            @RequestMapping("/orders")
            class %s {
                %s
            }
            """;
    private static final String CLASH = """
            @GetMapping("/{orderId}") String get() { return ""; }
            @PostMapping String create() { return ""; }
            """;
    private static final String HANDWRITTEN = "be.appify.prefab.processor.handwritten.HandWrittenCodePlugin";
    private static final String CONFORMANCE = "be.appify.prefab.processor.ConformanceTestPlugin";

    @Test
    void reportsCollisionsWithExposedEndpointsAndNormalisesVariables() {
        var compilation = compile("@Aggregate", "LegacyController", "", CLASH, List.of());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("GET /orders/{id}");
        assertThat(compilation).hadErrorContaining("aggregate Order (get by id)");
        assertThat(compilation).hadErrorContaining("POST /orders");
        assertThat(compilation).hadErrorContaining("Suggested fix: remove the handler and use the generated OrderController");
    }

    @Test
    void detectsAnyMethodMappingAndHonoursSeverity() {
        var compilation = compile("@Aggregate", "LegacyController", "",
                "@RequestMapping String any() { return \"\"; }", List.of("-Aprefab.handwritten.severity=warning"));

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningContaining("maps GET /orders");
    }

    @Test
    void permitsOverridesDistinctRoutesAndSuppressedHandlers() {
        assertThat(compile("@Aggregate", "OrderController", "", CLASH, List.of())).succeeded();
        assertThat(compile("@Aggregate", "LegacyController", "",
                "@GetMapping(\"/summary\") String summary() { return \"\"; }", List.of())).succeeded();
        assertThat(compile("@Aggregate", "LegacyController", "@SuppressWarnings(\"prefab.handwritten\")",
                CLASH, List.of())).succeeded();
        assertThat(compile("@Aggregate", "LegacyController", "",
                "@SuppressWarnings(\"prefab.handwritten\") @GetMapping(\"/{id}\") String get() { return \"\"; }",
                List.of())).succeeded();
    }

    @Test
    void handwrittenCheckRespectsPluginDisableAndPerAggregateOverrides() {
        var disabled = List.of("-Aprefab.plugin.handwrittencode.enabled=false");
        assertThat(compile("@Aggregate", "LegacyController", "", CLASH, disabled)).succeeded();
        var forceEnabled = compile("@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = "
                + HANDWRITTEN + ".class)", "LegacyController", "", CLASH, disabled);
        assertThat(forceEnabled).hadErrorContaining("GET /orders/{id}");
        var forceDisabled = compile("@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = "
                + HANDWRITTEN + ".class, enabled = false)", "LegacyController", "", CLASH, List.of());
        assertThat(forceDisabled).succeeded();
    }

    @Test
    void handwrittenCheckUsesFrontendSelection() {
        var compilation = compile("@Aggregate", "LegacyController", "", CLASH,
                List.of("-Aprefab.frontend.rest.default=explicit"));
        assertThat(compilation).succeeded();
    }

    @Test
    void checksUseOnlyOperationsSelectedForRest() {
        var source = AGGREGATE.formatted("@Aggregate").replace("@GetById\n",
                "@GetById(frontends = be.appify.prefab.core.annotations.Frontend.REST)\n");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit", "-Aprefab.handwritten.severity=warning")
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", INTEGRATION_TEST),
                        JavaFileObjects.forSourceString("test.checks.Order", source),
                        JavaFileObjects.forSourceString("test.checks.LegacyController",
                                CONTROLLER.formatted("", "LegacyController", CLASH)));

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningContaining("GET /orders/{id}");
        assertThat(compilation.warnings()).noneMatch(warning -> warning.getMessage(null).contains("POST /orders"));
        var test = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/checks/OrderSecurityConformanceTest.java")
                .contentsAsUtf8String();
        test.contains("assertEndpointSecurity(\"GET\", \"/orders/conformance-test-id\"");
        test.doesNotContain("assertEndpointSecurity(\"POST\", \"/orders\"");
    }

    @Test
    void polymorphicAggregatesKeepExistingRestCheckLimitations() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", INTEGRATION_TEST),
                JavaFileObjects.forSourceString("test.polymorphicchecks.Shape", """
                        package test.polymorphicchecks;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.RequestGroup;
                        import org.springframework.data.annotation.Id;
                        @Aggregate @GetById
                        public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                            record Circle(@Id String id, String label) implements Shape {
                                @RequestGroup("create") @Create public Circle(String label) { this("circle", label); }
                            }
                            record Rectangle(@Id String id, String label) implements Shape {
                                @RequestGroup("create") @Create public Rectangle(String label) { this("rectangle", label); }
                            }
                        }
                        """),
                JavaFileObjects.forSourceString("test.polymorphicchecks.LegacyController", """
                        package test.polymorphicchecks;
                        import org.springframework.web.bind.annotation.*;
                        @RestController class LegacyController {
                            @GetMapping("/shapes/{id}") String get() { return ""; }
                        }
                        """));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedFiles()).noneMatch(file -> file.getName().contains("ShapeSecurityConformanceTest"));
    }

    @Test
    void handwrittenCheckFiltersEachAggregateByItsPluginOverride() {
        var disabled = "@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = " + HANDWRITTEN
                + ".class, enabled = false)";
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.checks.Order", AGGREGATE.formatted("@Aggregate")),
                JavaFileObjects.forSourceString("test.checks.Invoice", AGGREGATE.replace("Order", "Invoice")
                        .formatted(disabled)),
                JavaFileObjects.forSourceString("test.checks.LegacyController", """
                        package test.checks;
                        import org.springframework.web.bind.annotation.*;
                        @RestController class LegacyController {
                            @GetMapping("/orders/{id}") String order() { return ""; }
                            @GetMapping("/invoices/{id}") String invoice() { return ""; }
                        }
                        """));

        assertThat(compilation).hadErrorContaining("GET /orders/{id}");
        assertThat(compilation.errors()).noneMatch(error -> error.getMessage(null).contains("GET /invoices/{id}"));
    }

    @Test
    void generatesSecurityConformanceForExposedEndpoints() {
        var compilation = compile("@Aggregate", null, "", "", List.of());
        assertThat(compilation).succeeded();
        var generated = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/checks/OrderSecurityConformanceTest.java")
                .contentsAsUtf8String();
        generated.contains("assertEndpointSecurity(\"POST\", \"/orders\", false, false, \"\", \"\")");
        generated.contains(
                "assertEndpointSecurity(\"GET\", \"/orders/conformance-test-id\", false, false, \"\", \"\")");
        generated.contains("requires authentication but is reachable anonymously. Fix:");
        generated.contains("@IntegrationTest\n");
        generated.doesNotContain("prefab.test.containers");
    }

    @Test
    void securityConformanceDistinguishesDeclaredPublicFromUndeclaredAnonymousEndpoints() {
        var source = AGGREGATE.formatted("@Aggregate")
                .replace("@GetById\n", "@GetById(security = @be.appify.prefab.core.annotations.operation.Security"
                        + "(publicAccess = true))\n")
                .replace("@GetList\n", "@GetList(security = @be.appify.prefab.core.annotations.operation.Security"
                        + "(enabled = false))\n");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", INTEGRATION_TEST),
                        JavaFileObjects.forSourceString("test.checks.Order", source));

        assertThat(compilation).succeeded();
        var generated = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/checks/OrderSecurityConformanceTest.java")
                .contentsAsUtf8String();
        generated.contains(
                "assertEndpointSecurity(\"GET\", \"/orders/conformance-test-id\", true, true, \"\", \"\")");
        generated.contains("assertEndpointSecurity(\"GET\", \"/orders\", true, false, \"\", \"\")");
        generated.contains("was declared public with @Security(publicAccess = true), but it was rejected");
        generated.contains("is reachable anonymously but is not declared public");
        generated.contains("Fix: if the endpoint is public on purpose, set @Security(publicAccess = true)");
    }

    @Test
    void securityConformanceRespectsSelectionAndAggregateOptOut() {
        var explicit = compile("@Aggregate", null, "", "",
                List.of("-Aprefab.frontend.rest.default=explicit"));
        assertThat(explicit).succeeded();
        assertNoSecurityTest(explicit);
        var optedOut = compile("@Aggregate(conformanceTest = false)", null, "", "", List.of());
        assertThat(optedOut).succeeded();
        assertNoSecurityTest(optedOut);
    }

    @Test
    void securityConformanceRespectsPluginDisableAndPerAggregateOverrides() {
        var disabled = List.of("-Aprefab.plugin.conformancetest.enabled=false");
        var defaultDisabled = compile("@Aggregate", null, "", "", disabled);
        assertThat(defaultDisabled).succeeded();
        assertNoSecurityTest(defaultDisabled);
        var forceEnabled = compile("@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = "
                + CONFORMANCE + ".class)", null, "", "", disabled);
        assertThat(forceEnabled).succeeded();
        assertThat(forceEnabled).generatedFile(StandardLocation.CLASS_OUTPUT,
                "test/checks/OrderSecurityConformanceTest.java");
        var forceDisabled = compile("@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = "
                + CONFORMANCE + ".class, enabled = false)", null, "", "", List.of());
        assertThat(forceDisabled).succeeded();
        assertNoSecurityTest(forceDisabled);
    }

    @Test
    void securityConformanceUsesConformancePluginOutputTarget() {
        var compilation = compile("@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = "
                + CONFORMANCE + ".class, target = be.appify.prefab.core.annotations.OutputTarget.TEST)",
                null, "", "", List.of());
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT,
                "test/checks/OrderSecurityConformanceTest.java");
    }

    @Test
    void securityConformanceFiltersEachAggregateAcrossTargetGroups() {
        var target = "@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = " + CONFORMANCE
                + ".class, target = be.appify.prefab.core.annotations.OutputTarget.TEST)";
        var disabled = "@Aggregate @be.appify.prefab.core.annotations.Generate(plugin = " + CONFORMANCE
                + ".class, enabled = false)";
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", INTEGRATION_TEST),
                JavaFileObjects.forSourceString("test.checks.Order", AGGREGATE.formatted(target)),
                JavaFileObjects.forSourceString("test.checks.Invoice", AGGREGATE.replace("Order", "Invoice")
                        .formatted(disabled)));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT,
                "test/checks/OrderSecurityConformanceTest.java");
        assertThat(compilation.generatedFiles()).noneMatch(file -> file.getName().contains("InvoiceSecurityConformanceTest"));
    }

    private static void assertNoSecurityTest(Compilation compilation) {
        assertThat(compilation.generatedFiles()).noneMatch(file -> file.getName().contains("OrderSecurityConformanceTest"));
    }

    private static Compilation compile(
            String annotation, String controllerName, String controllerAnnotation, String handlers, List<String> options) {
        var sources = new ArrayList<JavaFileObject>();
        sources.add(JavaFileObjects.forSourceString("test.checks.Order", AGGREGATE.formatted(annotation)));
        sources.add(JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", INTEGRATION_TEST));
        if (controllerName != null) {
            sources.add(JavaFileObjects.forSourceString("test.checks." + controllerName,
                    CONTROLLER.formatted(controllerAnnotation, controllerName, handlers)));
        }
        return javac().withProcessors(new PrefabProcessor()).withOptions(options).compile(sources);
    }
}
