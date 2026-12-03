package be.appify.prefab.processor;

import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.generatedSourceContaining;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultipleAsyncCreateTestClientTest {

    @Test
    void multipleAsyncCreateFactoriesGenerateBothMethodsInTestClient() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/asyncmultiplecreate/source/Order.java"));

        assertThat(compilation).succeeded();
        var client = generatedSourceContaining(compilation, "class OrderClient");
        assertTrue(client.contains("void placeOrder("), "Expected test client to contain placeOrder method");
        assertTrue(client.contains("void quickOrder("), "Expected test client to contain quickOrder method");
    }

    @Test
    void singleAsyncCreateFactoryGeneratesMethodInTestClient() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/asynccreate/source/Order.java"));

        assertThat(compilation).succeeded();
        assertTrue(generatedSourceContaining(compilation, "class OrderClient").contains("void placeOrder("),
                "Expected test client to contain placeOrder method");
    }
}
