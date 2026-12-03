package be.appify.prefab.processor;

import com.google.testing.compile.JavaFileObjects;
import com.palantir.javapoet.ParameterSpec;
import java.util.ArrayList;
import java.util.Optional;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class PolymorphicCustomPartTest {
    @Test
    void rejectsUnsupportedCustomPartsForUngroupedVariants() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.add(new PrefabPlugin() {
            @Override
            public int order() {
                return -1;
            }

            @Override
            public Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
                return parameter.name().equals("token")
                        ? Optional.of(ParameterSpec.builder(String.class, parameter.name()).build())
                        : Optional.empty();
            }
        });
        var source = """
                package test.custompart;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public sealed interface Shape permits Shape.Circle, Shape.Square {
                    record Circle(@Id String id, String token) implements Shape {
                        @Create
                        @RestEndpoint(operation = Create.class, path = "/circle")
                        public Circle(String token) { this("circle", token); }
                        @Update
                        @RestEndpoint(operation = Update.class, path = "/circle")
                        public Circle change(String token) { return new Circle(id, token); }
                    }
                    record Square(@Id String id, String name) implements Shape {
                        @Create
                        @RestEndpoint(operation = Create.class, path = "/square")
                        public Square(String name) { this("square", name); }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.custompart.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Polymorphic REST create multipart part 'token'");
        assertThat(compilation).hadErrorContaining("Polymorphic REST update multipart part 'token'");
    }
}
