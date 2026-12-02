package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateSseRegistryTest implements RewriteTest {
    /** The type the previous release generates; it still exists on the classpath when the recipe runs. */
    private static final String REGISTRY = """
            package com.example.session.infrastructure.http;
            public class ChatSessionSseRegistry {}
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateSseRegistry())
                .parser(JavaParser.fromJavaVersion().dependsOn(REGISTRY));
    }

    @Test
    void renamesTheImportedRegistryAndItsUsages() {
        rewriteRun(java("""
                package com.example.session;

                import com.example.session.infrastructure.http.ChatSessionSseRegistry;

                class ChatSessionTest {
                    ChatSessionSseRegistry registry;
                }
                """, """
                package com.example.session;

                import com.example.session.application.ChatSessionStreamPublisher;

                class ChatSessionTest {
                    ChatSessionStreamPublisher registry;
                }
                """));
    }

    @Test
    void renamesRegistriesThatAreUsedThroughAWildcardImport() {
        rewriteRun(java("""
                package com.example.session;

                import com.example.session.infrastructure.http.*;

                class ChatSessionTest {
                    ChatSessionSseRegistry registry;
                }
                """, """
                package com.example.session;

                import com.example.session.application.ChatSessionStreamPublisher;

                class ChatSessionTest {
                    ChatSessionStreamPublisher registry;
                }
                """));
    }

    @Test
    void renamesFullyQualifiedRegistryReferences() {
        rewriteRun(java("""
                package com.example.session;

                class ChatSessionTest {
                    com.example.session.infrastructure.http.ChatSessionSseRegistry registry;
                }
                """, """
                package com.example.session;

                import com.example.session.application.ChatSessionStreamPublisher;

                class ChatSessionTest {
                    ChatSessionStreamPublisher registry;
                }
                """));
    }

    @Test
    void leavesOtherTypesUntouched() {
        rewriteRun(java("""
                package com.example.session;

                import java.util.List;

                class Unrelated {
                    List<String> names;
                }
                """));
    }
}
