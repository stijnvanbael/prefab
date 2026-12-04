package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.contentsOf;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class UpdateDeprecationTest {
    private static final String ERROR = "method must return the updated aggregate instance";

    @Test
    void voidUpdateIsACompileError() {
        var source = contentsOf("rest/computed/source/Order.java")
                .replace("public Order addLine(@NotNull Line line)", "public void addLine(@NotNull Line line)")
                .replace("return new Order(id, version, updatedLines);", "return;");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("rest.computed.Order", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(ERROR);
    }

    @Test
    void nonAggregateUpdateIsACompileError() {
        var source = contentsOf("rest/computed/source/Order.java")
                .replace("public Order addLine(@NotNull Line line)", "public String addLine(@NotNull Line line)")
                .replace("return new Order(id, version, updatedLines);", "return \"updated\";");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("rest.computed.Order", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(ERROR);
    }

    @Test
    void aggregateReturningUpdateCompilesAndReassignsTheAggregate() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/createorupdate/source/Product.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("rest.createorupdate.application.ProductService")
                .contentsAsUtf8String().contains("aggregate = aggregate.update(");
    }

    @Test
    void pairedCreateOrUpdateVoidMethodIsACompileError() {
        var source = contentsOf("rest/createorupdate/source/Product.java")
                .replace("public Product update(String name, String price)",
                        "public void update(String name, String price)")
                .replace("return new Product(id, version, name, price);", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("rest.createorupdate.Product", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(ERROR);
    }
}
