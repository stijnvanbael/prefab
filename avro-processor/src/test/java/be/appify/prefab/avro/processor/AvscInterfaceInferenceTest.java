package be.appify.prefab.avro.processor;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class AvscInterfaceInferenceTest {

    private static final String PACKAGE = "event.avsc.interfaceinference.";

    @Test
    void namespaceIsInferredForRecordsNestedRecordsAndEnumsAcrossSchemaFiles() {
        var compilation = compile("InferredAvsc");

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningCount(0);
        assertThat(compilation).generatedSourceFile(PACKAGE + "Started")
                .contentsAsUtf8String().contains("implements InferredAvsc, Marker");
        assertThat(compilation).generatedSourceFile(PACKAGE + "Stopped")
                .contentsAsUtf8String().contains("implements InferredAvsc, Marker");
        assertThat(compilation).generatedSourceFile(PACKAGE + "StartDetail")
                .contentsAsUtf8String().contains("implements Marker");
        assertThat(compilation).generatedSourceFile(PACKAGE + "StopReason")
                .contentsAsUtf8String().contains("enum StopReason implements Marker");
    }

    @Test
    void explicitNamespaceStillMatchesExactly() {
        var compilation = compile("ExplicitNamespaceAvsc");

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningCount(0);
        assertThat(compilation).generatedSourceFile(PACKAGE + "Started")
                .contentsAsUtf8String().contains("implements ExplicitNamespaceAvsc, Marker");
        assertThat(compilation).generatedSourceFile(PACKAGE + "Stopped")
                .contentsAsUtf8String().contains("implements ExplicitNamespaceAvsc, Marker");
        assertThat(compilation).generatedSourceFile(PACKAGE + "StartDetail")
                .contentsAsUtf8String().doesNotContain("Marker");
    }

    @Test
    void ambiguousNameFailsOnTheContractAndListsTheCandidates() {
        var compilation = compile("AmbiguousAvsc");

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("@AvscInterface(name = \"status\") is ambiguous")
                .inFile(sourceOf("event/avsc/interfaceinference/source/AmbiguousAvsc.java"));
        assertThat(compilation).hadErrorContaining("ambiguous.a.status, ambiguous.b.status");
        assertThat(compilation).hadErrorContaining("Specify namespace = ...");
    }

    @Test
    void unmatchedNameOrNamespaceIsReportedAsWarningWithSuggestion() {
        var compilation = compile("UnmatchedAvsc");

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningContaining(
                "@AvscInterface(name = \"startted\", namespace = \"\") matches no named type");
        assertThat(compilation).hadWarningContaining("Did you mean 'started'?");
        assertThat(compilation).hadWarningContaining(
                "@AvscInterface(name = \"stopped\", namespace = \"wrong.namespace\") matches no named type");
        assertThat(compilation).hadWarningContaining("Valid names: 'lifecycle.stopped.v1.stopped'.");
        assertThat(compilation).generatedSourceFile(PACKAGE + "Stopped")
                .contentsAsUtf8String().doesNotContain("Marker");
    }

    private static Compilation compile(String contract) {
        return javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/interfaceinference/source/" + contract + ".java"));
    }
}
