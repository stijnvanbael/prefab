package be.appify.prefab.test.conformance;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.processor.PrefabProcessor;
import be.appify.prefab.test.IntegrationTest;
import be.appify.prefab.test.inmemory.TestInfrastructureMode;
import be.appify.prefab.test.inmemory.messaging.InMemoryEventBus;
import be.appify.prefab.test.inmemory.messaging.InMemoryMessagingAutoConfiguration;
import be.appify.prefab.test.inmemory.messaging.KafkaMessageCodec;
import be.appify.prefab.test.inmemory.messaging.TestMessageCodecAutoConfiguration;
import be.appify.prefab.test.kafka.KafkaTestcontainerAutoConfiguration;
import java.io.File;
import java.io.StringWriter;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GeneratedConformanceInfrastructureTest {
    @TempDir
    static Path classes;

    @BeforeAll
    static void compileGeneratedTest() throws Exception {
        var application = Files.writeString(classes.resolve("FixtureApplication.java"), """
                package fixture.conformance;

                import org.springframework.boot.SpringBootConfiguration;

                @SpringBootConfiguration
                public class FixtureApplication {}
                """);
        var source = Files.writeString(classes.resolve("OrderPlaced.java"), """
                package fixture.conformance;

                import be.appify.prefab.core.annotations.Event;

                @Event(topic = "orders", platform = Event.Platform.KAFKA)
                public record OrderPlaced(String orderId) {}
                """);
        compile(true, application, source);

        var generated = classes.resolve(Path.of("fixture", "conformance"));
        var applicationTest = generated.resolve("OrderPlacedEventConformanceTest.java");
        assertThat(applicationTest).isRegularFile();
        assertThat(generated.resolve("OrderPlacedEventFormatConformanceTest.java")).doesNotExist();
        compile(false, applicationTest);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"false", "true"})
    void generatedEventTestUsesTheConfiguredInfrastructure(String configuredMode) throws Exception {
        var urls = new URL[]{classes.toUri().toURL()};
        try (var loader = new URLClassLoader(urls, getClass().getClassLoader())) {
            var generated = loader.loadClass("fixture.conformance.OrderPlacedEventConformanceTest");
            assertThat(generated.getAnnotation(IntegrationTest.class).containers()).isFalse();
            assertThat(AnnotatedElementUtils.findMergedAnnotation(generated, TestPropertySource.class)).isNull();
            assertThat(ImportCandidates.load(AutoConfiguration.class, loader).getCandidates())
                    .contains(KafkaTestcontainerAutoConfiguration.class.getName(),
                            TestMessageCodecAutoConfiguration.class.getName());

            var registry = new EventRegistry();
            registry.register("orders", loader.loadClass("fixture.conformance.OrderPlaced"), JsonFormat.class);
            var runner = runner(registry).withClassLoader(loader);
            if (configuredMode != null) {
                runner = runner.withPropertyValues(TestInfrastructureMode.PROPERTY + "=" + configuredMode);
            }
            var containers = "true".equals(configuredMode);
            if (containers) {
                var properties = new KafkaProperties();
                var formats = SerializationFormats.of(new JsonFormat());
                runner = runner.withBean("kafkaContainer", KafkaContainer.class, () -> mock(KafkaContainer.class))
                        .withBean(DynamicSerializer.class, () -> new DynamicSerializer(properties, formats, registry))
                        .withBean(DynamicDeserializer.class,
                                () -> new DynamicDeserializer(properties, formats, registry, EventMigrator.none()));
            }
            runner.run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(KafkaMessageCodec.class);
                assertThat(TestInfrastructureMode.containersEnabled(context)).isEqualTo(containers);
                if (containers) {
                    assertThat(context).hasBean("kafkaNetwork").doesNotHaveBean(InMemoryEventBus.class);
                } else {
                    assertThat(context).doesNotHaveBean("kafkaNetwork").hasSingleBean(InMemoryEventBus.class);
                }
                var test = generated.getConstructor().newInstance();
                context.getAutowireCapableBeanFactory().autowireBean(test);
                generated.getMethod("roundTripsOrderPlacedOnTopic0").invoke(test);
            });
        }
    }

    private static ApplicationContextRunner runner(EventRegistry registry) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(InMemoryMessagingAutoConfiguration.class,
                        TestMessageCodecAutoConfiguration.class, KafkaTestcontainerAutoConfiguration.class))
                .withBean(PrefabCoreConfiguration.class, () -> mock(PrefabCoreConfiguration.class))
                .withBean(EventRegistry.class, () -> registry)
                .withBean(SerializationFormats.class, () -> SerializationFormats.of(new JsonFormat()))
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build());
    }

    private static void compile(boolean process, Path... sources) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var output = new StringWriter();
        try (var files = compiler.getStandardFileManager(null, null, null)) {
            var task = compiler.getTask(output, files, null, List.of("-d", classes.toString(),
                            "-classpath", classes + File.pathSeparator + System.getProperty("java.class.path"),
                            process ? "-proc:full" : "-proc:none"),
                    null, files.getJavaFileObjects(sources));
            if (process) {
                task.setProcessors(List.of(new PrefabProcessor()));
            }
            assertThat(task.call()).as("javac output: %s", output).isTrue();
        }
    }
}
