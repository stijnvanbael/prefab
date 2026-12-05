package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MoveMessagingRuntimePackagesTest implements RewriteTest {
    /** The types of the previous release, which still exist when the recipe runs. */
    private static final String[] CLASSPATH = {
            """
            package be.appify.prefab.core.pubsub;
            public record PubSubConnectionDetails(String projectId) {}
            """,
            """
            package be.appify.prefab.core.security;
            public interface HttpSecurityCustomizer {
                void customize(Object http);
            }
            """,
            """
            package be.appify.prefab.core.security.diagnostics;
            public class JwtDecoderFailureAnalyzer {}
            """,
            """
            package be.appify.prefab.core.sns;
            public class SnsSerializer {}
            """,
            """
            package be.appify.prefab.core.kafka;
            public class KafkaConfiguration {}
            """,
            """
            package be.appify.prefab.pubsub;
            public record PubSubConnectionDetails(String projectId) {}
            """
    };

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.MoveMessagingRuntimePackages"))
                .parser(JavaParser.fromJavaVersion().dependsOn(CLASSPATH));
    }

    @Test
    void movesTheImportsOfTheApiTypes() {
        rewriteRun(java("""
                package com.example.legacy;

                import be.appify.prefab.core.pubsub.PubSubConnectionDetails;
                import be.appify.prefab.core.security.HttpSecurityCustomizer;

                class Legacy implements HttpSecurityCustomizer {
                    PubSubConnectionDetails details;

                    @Override
                    public void customize(Object http) {
                    }
                }
                """, """
                package com.example.legacy;

                import be.appify.prefab.pubsub.PubSubConnectionDetails;
                import be.appify.prefab.security.HttpSecurityCustomizer;

                class Legacy implements HttpSecurityCustomizer {
                    PubSubConnectionDetails details;

                    @Override
                    public void customize(Object http) {
                    }
                }
                """));
    }

    @Test
    void movesFullyQualifiedReferencesOfEveryPlatform() {
        rewriteRun(java("""
                package com.example.legacy;

                class Holder {
                    be.appify.prefab.core.kafka.KafkaConfiguration kafka;
                    be.appify.prefab.core.sns.SnsSerializer sns;
                    be.appify.prefab.core.security.diagnostics.JwtDecoderFailureAnalyzer analyzer;
                }
                """, """
                package com.example.legacy;

                class Holder {
                    be.appify.prefab.kafka.KafkaConfiguration kafka;
                    be.appify.prefab.sns.SnsSerializer sns;
                    be.appify.prefab.security.diagnostics.JwtDecoderFailureAnalyzer analyzer;
                }
                """));
    }

    @Test
    void leavesCurrentImportsAlone() {
        rewriteRun(java("""
                package com.example.legacy;

                import be.appify.prefab.pubsub.PubSubConnectionDetails;

                class Current {
                    PubSubConnectionDetails details;
                }
                """));
    }
}
