package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class MigrateServiceKeysTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateServiceKeys())
                .afterTypeValidationOptions(TypeValidation.none())
                .parser(JavaParser.fromJavaVersion().dependsOn(
                        "package be.appify.prefab.core.annotations.operation; public @interface Create {}",
                        "package be.appify.prefab.core.annotations.operation; public @interface Update {}",
                        "package be.appify.prefab.core.annotations.operation; public @interface ServiceKey {}",
                        "package be.appify.prefab.core.annotations.operation; public @interface RequestGroup { String value(); }",
                        "package be.appify.prefab.core.annotations.operation; public @interface CreateOrUpdate { String update(); String lookupKey(); }",
                        "package be.appify.prefab.core.annotations.rest; public @interface Create { String path() default \"\"; String method() default \"POST\"; }",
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
                        """));
    }

    @Test
    void migratesStandaloneCreateAndUpdateKeys() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{region}/{tenant}")
                    Product(String tenant, String region, String name) {}
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{tenant}/rename")
                    void rename(String name, String tenant) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{region}/{tenant}")
                    Product(@be.appify.prefab.core.annotations.operation.ServiceKey String tenant, @be.appify.prefab.core.annotations.operation.ServiceKey String region, String name) {}
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{tenant}/rename")
                    void rename(String name, @be.appify.prefab.core.annotations.operation.ServiceKey String tenant) {}
                }
                """));
    }

    @Test
    void keepsGroupedCreateRouteFieldsInUnion() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    @Create
                    @RequestGroup("legacy-create")
                    @RestEndpoint(operation = Create.class, path = "/{tenant}")
                    Product(String tenant) {}
                }
                """));
    }

    @Test
    void marksUnsupportedAndUnresolvedRoutesForManualReview() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String PATH = "/{tenant}";
                    @Create
                    @RestEndpoint(operation = Create.class, path = PATH)
                    Product(String tenant) {}
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{count}")
                    void update(int count) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String PATH = "/{tenant}";
                    /*~~(Review legacy route-derived service keys manually: route is unresolved)~~>*/@Create
                    @RestEndpoint(operation = Create.class, path = PATH)
                    Product(String tenant) {}
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Update
                    @RestEndpoint(operation = Update.class, path = "/{count}")
                    void update(int count) {}
                }
                """));
    }

    @Test
    void preservesPersistedReviewMarkersOnAnotherInvocation() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String PATH = "/{tenant}";
                    // Existing explanation
                    /*~~(Review legacy route-derived service keys manually: route is unresolved)~~>*/@Create
                    @RestEndpoint(operation = Create.class, path = PATH)
                    Product(String tenant) {}
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Update
                    @RestEndpoint(operation = Update.class, path = "/{count}")
                    void update(int count) {}
                }
                """));
    }

    @Test
    void doesNotMistakeOrdinaryCommentsForReviewMarkers() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String PATH = "/{tenant}";
                    // Review legacy route-derived service keys manually: route is unresolved
                    @Create
                    @RestEndpoint(operation = Create.class, path = PATH)
                    Product(String tenant) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    static final String PATH = "/{tenant}";
                    // Review legacy route-derived service keys manually: route is unresolved
                    /*~~(Review legacy route-derived service keys manually: route is unresolved)~~>*/@Create
                    @RestEndpoint(operation = Create.class, path = PATH)
                    Product(String tenant) {}
                }
                """));
    }

    @Test
    void marksPotentialUpsertAndPolymorphicOperations() {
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
                    @RestEndpoint(operation = Update.class, path = "/{tenant}")
                    void rename(String tenant) {}
                }
                interface Shape {}
                class Circle implements Shape {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}")
                    Circle(String tenant) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                class Product {
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    Product(String id) {}
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Update
                    @RestEndpoint(operation = Update.class, path = "/{tenant}")
                    void rename(String tenant) {}
                }
                interface Shape {}
                class Circle implements Shape {
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}")
                    Circle(String tenant) {}
                }
                """));
    }

    @Test
    void marksUngroupedPolymorphicOperationsWithoutRouteParameters() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                interface Shape {}
                class Circle implements Shape {
                    @Create
                    Circle(String name) {}
                    @Update
                    void rename(String name) {}
                    @Update @RequestGroup("move")
                    void move(String position) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                interface Shape {}
                class Circle implements Shape {
                    /*~~(Review legacy polymorphic request grouping manually)~~>*/@Create
                    Circle(String name) {}
                    /*~~(Review legacy polymorphic request grouping manually)~~>*/@Update
                    void rename(String name) {}
                    @Update @RequestGroup("move")
                    void move(String position) {}
                }
                """));
    }

    @Test
    void migratesFactoryUsingMethodOverrideAndPreservesExistingKeys() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @RestEndpoint(operation = Create.class, path = "/{old}")
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}/{region}")
                    static void create(@ServiceKey String tenant, String region, String old) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @RestEndpoint(operation = Create.class, path = "/{old}")
                class Product {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}/{region}")
                    static void create(@ServiceKey String tenant, @be.appify.prefab.core.annotations.operation.ServiceKey String region, String old) {}
                }
                """));
    }

    @Test
    void marksParentAndUnsupportedStandaloneKeys() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @interface Parent {}
                class Product {
                    @Parent String parent;
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}")
                    Product(String tenant) {}
                }
                class Order {
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{count}")
                    void update(int count) {}
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                @interface Parent {}
                class Product {
                    @Parent String parent;
                    /*~~(Review legacy route-derived service keys manually: parent, polymorphic, or upsert binding)~~>*/@Create
                    @RestEndpoint(operation = Create.class, path = "/{tenant}")
                    Product(String tenant) {}
                }
                class Order {
                    /*~~(Review legacy route-derived service keys manually: unsupported or reserved parameter)~~>*/@Update
                    @RestEndpoint(operation = Update.class, path = "/{count}")
                    void update(int count) {}
                }
                """));
    }

    @Test
    void migratesLegacyRouteThroughCompositeRecipes() {
        rewriteRun(spec -> spec.recipes(new MigrateOperationAnnotations(), new MigrateCreateOrUpdate(),
                        new MigrateRequestGroups(), new MigrateServiceKeys()),
                java("""
                        package example;
                        import be.appify.prefab.core.annotations.rest.Create;
                        class Product {
                            @Create(path = "/{tenant}")
                            Product(String tenant, String name) {}
                            class Details {}
                        }
                        """, """
                        package example;

                        import be.appify.prefab.core.annotations.operation.Create;

                        class Product {
                            @Create
                            @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Create.class, path = "/{tenant}")
                            Product(@be.appify.prefab.core.annotations.operation.ServiceKey String tenant, String name) {}
                            class Details {}
                        }
                        """));
    }
}
