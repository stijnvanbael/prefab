package be.appify.prefab.processor;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.rest.PrefabRestAutoConfiguration;
import com.google.testing.compile.JavaFileObjects;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springdoc.core.converters.PropertyCustomizingConverter;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

class GeneratedRequestOpenApiTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import(PrefabCoreConfiguration.class)
    static class TestApplication {
    }

    @Test
    void documentsGeneratedSharedAndRestAdapterRecords() throws Exception {
        var source = """
                package test.openapi;
                import be.appify.prefab.core.annotations.*;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String tenant, String zone, String title) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{zone}")
                    public Parcel(@ServiceKey String tenant, String zone,
                            @Doc("Parcel title") @Example("Sample") String title) {
                        this("id", tenant, zone, title);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.openapi.Parcel", source));
        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var shared = loader.loadClass("test.openapi.application.CreateParcelRequest");
        var adapter = loader.loadClass("test.openapi.infrastructure.http.CreateParcelHttpRequest");

        new ApplicationContextRunner()
                .withUserConfiguration(PrefabCoreConfiguration.class)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class))
                .run(context -> {
                    var converters = new ModelConverters();
                    converters.addConverter(new PropertyCustomizingConverter(Optional.of(
                            List.of(context.getBean(PropertyCustomizer.class)))));
                    for (var type : List.of(shared, adapter)) {
                        var schema = converters.readAll(type).get(type.getSimpleName());
                        assertThat(schema).isNotNull();
                        var title = (Schema<?>) schema.getProperties().get("title");
                        assertThat(title.getDescription()).isEqualTo("Parcel title");
                        assertThat(title.getExample()).isEqualTo("Sample");
                    }
                });
    }

    @Test
    void servesGeneratedRequestMetadataThroughSpringDoc() throws Exception {
        var aggregate = """
                package test.openapi;
                import be.appify.prefab.core.annotations.*;
                import be.appify.prefab.core.annotations.operation.*;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String title) {
                    @Create
                    public Parcel(@Doc("Parcel title") @Example("Sample") String title) {
                        this("id", title);
                    }
                }
                """;
        var controller = """
                package test.openapi;
                import org.springframework.web.bind.annotation.*;
                import test.openapi.application.CreateParcelRequest;
                @RestController
                public class DocsController {
                    @PostMapping("/docs-test")
                    public void create(@RequestBody CreateParcelRequest request) {}
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.openapi.Parcel", aggregate),
                JavaFileObjects.forSourceString("test.openapi.DocsController", controller));
        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var controllerClass = loader.loadClass("test.openapi.DocsController");

        new WebApplicationContextRunner()
                .withClassLoader(loader)
                .withUserConfiguration(TestApplication.class)
                .withBean(controllerClass)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    webAppContextSetup(context).build().perform(get("/v3/api-docs"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.components.schemas.CreateParcelRequest.properties.title.description")
                                    .value("Parcel title"))
                            .andExpect(jsonPath("$.components.schemas.CreateParcelRequest.properties.title.example")
                                    .value("Sample"));
                });
    }

    @Test
    void documentsGeneratedPolymorphicSharedAndRestVariants() throws Exception {
        var source = """
                package test.shapes;
                import be.appify.prefab.core.annotations.*;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public sealed interface Shape permits Shape.Circle, Shape.Square {
                    record Circle(@Id String id, String zone, String label) implements Shape {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Circle(String zone, @Doc("Circle label") @Example("Round") String label) {
                            this("id", zone, label);
                        }
                    }
                    record Square(@Id String id, String zone, String label) implements Shape {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Square(String zone, @Doc("Square label") @Example("Box") String label) {
                            this("id", zone, label);
                        }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.shapes.Shape", source));
        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var shared = loader.loadClass("test.shapes.application.CreateShapeRequest$CreateCircleRequest");
        var adapter = loader.loadClass("test.shapes.infrastructure.http.CreateRequest$CreateCircleRequest");
        var converters = new ModelConverters();
        new ApplicationContextRunner()
                .withUserConfiguration(PrefabCoreConfiguration.class)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class))
                .run(context -> {
                    converters.addConverter(new PropertyCustomizingConverter(Optional.of(
                            List.of(context.getBean(PropertyCustomizer.class)))));
                    for (var type : List.of(shared, adapter)) {
                        var schema = converters.readAll(type).get(type.getSimpleName());
                        assertThat(schema).isNotNull();
                        var label = (Schema<?>) schema.getProperties().get("label");
                        assertThat(label.getDescription()).isEqualTo("Circle label");
                        assertThat(label.getExample()).isEqualTo("Round");
                    }
                });
    }
}
