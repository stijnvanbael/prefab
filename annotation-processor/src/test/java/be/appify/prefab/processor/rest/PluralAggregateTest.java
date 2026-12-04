package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.generatedSourceContaining;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static com.palantir.javapoet.JavaFile.builder;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluralAggregateTest {

    private static final Compilation compilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(
                    sourceOf("rest/plural/source/Goose.java"),
                    sourceOf("rest/plural/source/Gosling.java"),
                    sourceOf("rest/plural/source/Fungus.java"));

    @Test
    void compiles() {
        assertThat(compilation).succeeded();
    }

    @Test
    void controllerPathUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.GooseController")
                .contentsAsUtf8String()
                .contains("path = \"geese\"");
    }

    @Test
    void childAggregatePathUsesParentsCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.GoslingController")
                .contentsAsUtf8String()
                .contains("geese/{gooseId}/goslings");
    }

    @Test
    void polymorphicRootPathUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.FungusController")
                .contentsAsUtf8String()
                .contains("path = \"fungi\"");
    }

    @Test
    void createOrUpdateRedirectPathUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.GooseController")
                .contentsAsUtf8String()
                .contains("/geese/");
    }

    @Test
    void polymorphicCreateRedirectPathUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.FungusController")
                .contentsAsUtf8String()
                .contains("/fungi/");
    }

    @Test
    void getListOperationSummaryUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.GooseController")
                .contentsAsUtf8String()
                .contains("List Geese");
    }

    @Test
    void polymorphicGetListOperationSummaryUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.infrastructure.http.FungusController")
                .contentsAsUtf8String()
                .contains("List Fungi");
    }

    @Test
    void serviceDebugLogUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.application.GooseService")
                .contentsAsUtf8String()
                .contains("Getting Geese by");
    }

    @Test
    void polymorphicServiceDebugLogUsesCustomPlural() {
        assertThat(compilation)
                .generatedSourceFile("rest.plural.application.FungusService")
                .contentsAsUtf8String()
                .contains("Getting Fungi");
    }

    @Test
    void testClientMethodNamesUseCustomPlural() {
        var testClientCompilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("rest/plural/source/Goose.java"),
                        sourceOf("rest/plural/source/Gosling.java"),
                        sourceOf("rest/plural/source/Fungus.java"));

        assertThat(testClientCompilation).succeeded();
        var gooseClientSource = generatedSourceContaining(testClientCompilation, "class GooseClient");
        assertTrue(gooseClientSource.contains("findGeese"),
                "Expected GooseClient to declare findGeese but got:\n" + gooseClientSource);

        var fungusClientSource = generatedSourceContaining(testClientCompilation, "class FungusClient");
        assertTrue(fungusClientSource.contains("findFungi"),
                "Expected FungusClient to declare findFungi but got:\n" + fungusClientSource);
    }

}
