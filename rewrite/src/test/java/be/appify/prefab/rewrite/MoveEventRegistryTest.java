package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MoveEventRegistryTest implements RewriteTest {
    /** The types of the previous release, which still exist when the recipe runs, and their new location. */
    private static final String[] CLASSPATH = {
            """
            package be.appify.prefab.core.messaging;
            public class EventRegistry {}
            """,
            """
            package be.appify.prefab.core.kafka;
            public class EventRegistry {}
            """,
            """
            package be.appify.prefab.core.kafka;
            public interface EventRegistryCustomizer {
                void customize(EventRegistry registry);
            }
            """
    };

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.MoveEventRegistry"))
                .parser(JavaParser.fromJavaVersion().dependsOn(CLASSPATH));
    }

    @Test
    void movesTheImportsOfTheRegistryAndItsCustomizer() {
        rewriteRun(java("""
                package com.example.legacy;

                import be.appify.prefab.core.kafka.EventRegistry;
                import be.appify.prefab.core.kafka.EventRegistryCustomizer;

                class LegacyTopics implements EventRegistryCustomizer {
                    @Override
                    public void customize(EventRegistry registry) {
                    }
                }
                """, """
                package com.example.legacy;

                import be.appify.prefab.core.messaging.EventRegistry;
                import be.appify.prefab.core.messaging.EventRegistryCustomizer;

                class LegacyTopics implements EventRegistryCustomizer {
                    @Override
                    public void customize(EventRegistry registry) {
                    }
                }
                """));
    }

    @Test
    void movesFullyQualifiedReferences() {
        rewriteRun(java("""
                package com.example.legacy;

                class Holder {
                    be.appify.prefab.core.kafka.EventRegistry registry;
                }
                """, """
                package com.example.legacy;

                import be.appify.prefab.core.messaging.EventRegistry;

                class Holder {
                    EventRegistry registry;
                }
                """));
    }

    @Test
    void leavesTheKafkaRuntimeAlone() {
        rewriteRun(java("""
                package com.example.legacy;

                import be.appify.prefab.core.messaging.EventRegistry;

                class Current {
                    EventRegistry registry;
                }
                """));
    }
}
