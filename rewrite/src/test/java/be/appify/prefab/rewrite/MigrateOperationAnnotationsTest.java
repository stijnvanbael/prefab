package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class MigrateOperationAnnotationsTest implements RewriteTest {
    private static final String OLD_CREATE = """
            package be.appify.prefab.core.annotations.rest;
            public @interface Create {
                String method() default "POST";
                String path() default "";
                String description() default "";
            }
            """;
    private static final String OLD_GET_BY_ID = """
            package be.appify.prefab.core.annotations.rest;
            public @interface GetById {
                String method() default "GET";
                String path() default "/{id}";
            }
            """;
    private static final String OLD_GET_LIST = """
            package be.appify.prefab.core.annotations.rest;
            public @interface GetList {
                String method() default "GET";
                String path() default "";
            }
            """;
    private static final String NEW_CREATE = """
            package be.appify.prefab.core.annotations.operation;
            public @interface Create {
                String description() default "";
            }
            """;
    private static final String NEW_GET_BY_ID = """
            package be.appify.prefab.core.annotations.operation;
            public @interface GetById {}
            """;
    private static final String NEW_GET_LIST = """
            package be.appify.prefab.core.annotations.operation;
            public @interface GetList {}
            """;
    private static final String REST_ENDPOINT = """
            package be.appify.prefab.core.annotations.rest;
            import java.lang.annotation.*;
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
            @Retention(RetentionPolicy.SOURCE)
            @Repeatable(RestEndpoints.class)
            public @interface RestEndpoint {
                Class<? extends Annotation> operation();
                String method() default "";
                String path() default "";
            }
            """;
    private static final String REST_ENDPOINTS = """
            package be.appify.prefab.core.annotations.rest;
            import java.lang.annotation.*;
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
            @Retention(RetentionPolicy.SOURCE)
            public @interface RestEndpoints {
                RestEndpoint[] value();
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateOperationAnnotations())
                .cycles(2)
                .expectedCyclesThatMakeChanges(1)
                .afterTypeValidationOptions(TypeValidation.none())
                .parser(JavaParser.fromJavaVersion().dependsOn(
                        OLD_CREATE, OLD_GET_BY_ID, OLD_GET_LIST, NEW_CREATE, NEW_GET_BY_ID, NEW_GET_LIST,
                        REST_ENDPOINT, REST_ENDPOINTS));
    }

    @Test
    void movesExplicitRouteAttributesToRestEndpoint() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.rest.Create;

                @Create(method = "PUT", path = "/{key}", description = "create")
                class Order {}
                """, """
                package com.example;

                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                @Create(description = "create")
                @RestEndpoint(operation = Create.class, method = "PUT", path = "/{key}")
                class Order {}
                """));
    }

    @Test
    void keepsDistinctOverridesForMultipleTypeLevelOperations() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.rest.GetById;
                import be.appify.prefab.core.annotations.rest.GetList;

                @GetById(path = "/{key}")
                @GetList(path = "/search")
                class Order {}
                """, """
                package com.example;

                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                @GetById
                @GetList
                @RestEndpoint(operation = GetById.class, path = "/{key}")
                @RestEndpoint(operation = GetList.class, path = "/search")
                class Order {}
                """));
    }

    @Test
    void leavesOperationAnnotationsWithoutExplicitRouteAttributesAlone() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.rest.Create;

                @Create
                class Order {}
                """, """
                package com.example;

                import be.appify.prefab.core.annotations.operation.Create;

                @Create
                class Order {}
                """));
    }
}
