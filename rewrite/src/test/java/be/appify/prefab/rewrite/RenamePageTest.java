package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RenamePageTest implements RewriteTest {
    /** The type the previous release ships; it still exists on the classpath when the recipe runs. */
    private static final String PAGE = """
            package be.appify.prefab.core.spring;
            public record Page<T>(java.util.List<T> content) {}
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.RenamePage"))
                .parser(JavaParser.fromJavaVersion().dependsOn(PAGE));
    }

    @Test
    void renamesTheImportAndItsUsages() {
        rewriteRun(java("""
                package com.example.product;

                import be.appify.prefab.core.spring.Page;

                class ProductTest {
                    Page<String> names;
                }
                """, """
                package com.example.product;

                import be.appify.prefab.core.spring.PrefabPage;

                class ProductTest {
                    PrefabPage<String> names;
                }
                """));
    }

    @Test
    void leavesTheSpringDataPageAlone() {
        rewriteRun(java("""
                package com.example.product;

                import org.springframework.data.domain.Page;

                class ProductRepository {
                    Page<String> names;
                }
                """));
    }
}
