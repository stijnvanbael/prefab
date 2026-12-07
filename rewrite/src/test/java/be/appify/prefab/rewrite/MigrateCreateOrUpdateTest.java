package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.config.Environment;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class MigrateCreateOrUpdateTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateCreateOrUpdate())
                .afterTypeValidationOptions(TypeValidation.none())
                .parser(JavaParser.fromJavaVersion().dependsOn(
                        "package be.appify.prefab.core.annotations.operation; public @interface Create {}",
                        "package be.appify.prefab.core.annotations.operation; public @interface Update {}",
                        """
                        package be.appify.prefab.core.annotations.rest;
                        public @interface Create {
                            String method() default "POST";
                            String path() default "";
                        }
                        """,
                        """
                        package be.appify.prefab.core.annotations.rest;
                        public @interface Update {
                            String method() default "PUT";
                            String path() default "";
                        }
                        """,
                        """
                        package be.appify.prefab.core.annotations.operation;
                        public @interface CreateOrUpdate { String update(); String lookupKey(); }
                        """,
                        """
                        package be.appify.prefab.core.annotations.rest;
                        import java.lang.annotation.*;
                        @Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR})
                        @Repeatable(RestEndpoints.class)
                        public @interface RestEndpoint {
                            Class<? extends Annotation> operation();
                            String method() default "";
                            String path() default "";
                        }
                        """,
                        """
                        package be.appify.prefab.core.annotations.rest;
                        import java.lang.annotation.*;
                        @Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR})
                        public @interface RestEndpoints { RestEndpoint[] value(); }
                        """,
                        """
                        package be.appify.prefab.core.annotations.rest;
                        public interface HttpMethod { String PUT = "PUT"; }
                        """));
    }

    @Test
    void migratesUnambiguousRoutePair() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id, String name) {}
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT")
                    Product rename(String name) { return this; }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                class Product {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id, String name) {}
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT")
                    Product rename(String name) { return this; }
                }
                """));
    }

    @Test
    void doesNotGuessWhenSeveralUpdatesMatch() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product first() { return this; }
                    @Update
                    Product second() { return this; }
                }
                """));
    }

    @Test
    void preservesAnExistingBinding() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }

    @Test
    void resolvesClassLevelContainerAndHttpMethodConstant() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.HttpMethod;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.annotations.rest.RestEndpoints;
                @RestEndpoints({
                    @RestEndpoint(operation = Create.class, method = HttpMethod.PUT, path = "/{id}/rename"),
                    @RestEndpoint(operation = Update.class, path = "/rename")
                })
                class Product {
                    @Create
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.HttpMethod;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.annotations.rest.RestEndpoints;

                @RestEndpoints({
                    @RestEndpoint(operation = Create.class, method = HttpMethod.PUT, path = "/{id}/rename"),
                    @RestEndpoint(operation = Update.class, path = "/rename")
                })
                class Product {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }

    @Test
    void doesNotGuessNonLiteralOrMismatchedRoutes() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String METHOD = "PUT";
                    @Create
                    @RestEndpoint(operation = Create.class, method = METHOD, path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """), java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Order {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}/other")
                    Order(String id) {}
                    @Update
                    Order rename() { return this; }
                }
                """));
    }

    @Test
    void doesNotGuessWhenAnEndpointIsRepeatedForTheSameOperation() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{other}")
                    Product(String id, String other) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }

    @Test
    void methodEndpointOverridesTypeEndpointForTheSameOperation() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @RestEndpoint(operation = Create.class, method = "POST", path = "/elsewhere")
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                @RestEndpoint(operation = Create.class, method = "POST", path = "/elsewhere")
                class Product {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }

    @Test
    void ignoresEndpointsForUnrelatedOperations() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @RestEndpoint(operation = Deprecated.class, path = "/other")
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                @RestEndpoint(operation = Deprecated.class, path = "/other")
                class Product {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }

    @Test
    void doesNotGuessWhenAnotherUpdateRouteIsUnresolved() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String METHOD = "PUT";
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                    @Update
                    @RestEndpoint(operation = Update.class, method = METHOD)
                    Product other() { return this; }
                }
                """));
    }

    @Test
    void doesNotCreateAnAmbiguousNamedBinding() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/other")
                    Product rename(String name) { return this; }
                }
                """));
    }

    @Test
    void upgradesLegacyRoutePairInCompositeRecipe() {
        rewriteRun(spec -> spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.UpgradePrefab"))
                .cycles(4).expectedCyclesThatMakeChanges(1), java("""
                package example;
                import be.appify.prefab.core.annotations.rest.Create;
                import be.appify.prefab.core.annotations.rest.Update;
                class Product {
                    @Create(method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;

                class Product {
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    @Update
                    Product rename() { return this; }
                }
                """));
    }
}
