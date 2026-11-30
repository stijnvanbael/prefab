package be.appify.prefab.avro.processor;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.generatedSourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class AvroStreamStateTest {

    @Test
    void generatesTheAvroArtefactsOfAStateTypeThatIsNotAnEvent() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("state.OrderTotals", """
                        package state;
                        import be.appify.prefab.avro.format.AvroFormat;
                        import be.appify.prefab.core.annotations.StreamState;
                        @StreamState(format = AvroFormat.class)
                        public record OrderTotals(String customer, long total) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "state.infrastructure.avro.OrderTotalsSchemaFactory"))
                .contains("OrderTotals");
        assertThat(generatedSourceOf(compilation, "state.infrastructure.avro.OrderTotalsToGenericRecordConverter"))
                .contains("OrderTotals");
    }

    @Test
    void generatesNothingForJsonState() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("state.OrderTotals", """
                        package state;
                        import be.appify.prefab.core.annotations.StreamState;
                        @StreamState
                        public record OrderTotals(String customer, long total) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFiles()).isEmpty();
    }
}
