package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateStreamBackendTest implements RewriteTest {
    /** The enum the previous release ships; it still exists on the classpath when the recipe runs. */
    private static final String OLD_BACKEND = """
            package be.appify.prefab.streams;
            public enum StreamBackend { KAFKA, CUSTOM }
            """;
    private static final String KAFKA_BACKEND = """
            package be.appify.prefab.streams.kafka;
            import be.appify.prefab.streams.StreamBackend;
            public final class KafkaStreamBackend {
                public static final StreamBackend KAFKA = StreamBackend.KAFKA;
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.MigrateStreamBackend"))
                .parser(JavaParser.fromJavaVersion().dependsOn(OLD_BACKEND, KAFKA_BACKEND));
    }

    @Test
    void replacesTheKafkaConstant() {
        rewriteRun(java("""
                package com.example.streams;

                import be.appify.prefab.streams.StreamBackend;

                class Topology {
                    StreamBackend backend = StreamBackend.KAFKA;
                }
                """, """
                package com.example.streams;

                import be.appify.prefab.streams.StreamBackend;
                import be.appify.prefab.streams.kafka.KafkaStreamBackend;

                class Topology {
                    StreamBackend backend = KafkaStreamBackend.KAFKA;
                }
                """));
    }

    @Test
    void leavesTheCustomConstantForAHandEdit() {
        rewriteRun(java("""
                package com.example.streams;

                import be.appify.prefab.streams.StreamBackend;

                class Topology {
                    StreamBackend backend = StreamBackend.CUSTOM;
                }
                """));
    }
}
