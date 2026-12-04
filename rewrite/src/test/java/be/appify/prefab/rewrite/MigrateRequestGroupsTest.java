package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class MigrateRequestGroupsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateRequestGroups())
                .afterTypeValidationOptions(TypeValidation.none())
                .parser(JavaParser.fromJavaVersion().dependsOn(
                        """
                        package be.appify.prefab.core.annotations.operation;
                        import java.lang.annotation.*;
                        @Target({ElementType.CONSTRUCTOR, ElementType.METHOD})
                        public @interface Create {}
                        """,
                        """
                        package be.appify.prefab.core.annotations.operation;
                        import java.lang.annotation.*;
                        @Target(ElementType.METHOD)
                        public @interface Update {}
                        """,
                        """
                        package be.appify.prefab.core.annotations.operation;
                        import java.lang.annotation.*;
                        @Target({ElementType.CONSTRUCTOR, ElementType.METHOD})
                        public @interface RequestGroup { String value(); }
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
                        """));
    }

    @Test
    void migratesNestedSubtypesWithMatchingDefaultRoutes() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(double radius) implements Shape {
                        @Create
                        Circle(double radius, String label) {}
                        @Update
                        Circle resize(double radius) { return this; }
                    }
                    record Rectangle(double width, double height) implements Shape {
                        @Create
                        Rectangle(double width, double height, String label) {}
                        @Update
                        Rectangle resize(double width, double height) { return this; }
                    }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(double radius) implements Shape {
                        @Create
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-create")
                        Circle(double radius, String label) {}
                        
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-update-resize")
                        @Update
                        Circle resize(double radius) { return this; }
                    }
                    record Rectangle(double width, double height) implements Shape {
                        @Create
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-create")
                        Rectangle(double width, double height, String label) {}
                        
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-update-resize")
                        @Update
                        Rectangle resize(double width, double height) { return this; }
                    }
                }
                """));
    }

    @Test
    void preservesMatchingExplicitRoutesAndExistingGroupNames() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(double radius) implements Shape {
                        @Create
                        @RequestGroup("create-shape")
                        @RestEndpoint(operation = Create.class, method = "POST", path = "/shapes")
                        Circle(double radius) {}
                    }
                    record Rectangle(double width) implements Shape {
                        @Create
                        @RestEndpoint(operation = Create.class, method = "POST", path = "/shapes")
                        Rectangle(double width) {}
                    }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(double radius) implements Shape {
                        @Create
                        @RequestGroup("create-shape")
                        @RestEndpoint(operation = Create.class, method = "POST", path = "/shapes")
                        Circle(double radius) {}
                    }
                    record Rectangle(double width) implements Shape {
                        @Create
                        @be.appify.prefab.core.annotations.operation.RequestGroup("create-shape")
                        @RestEndpoint(operation = Create.class, method = "POST", path = "/shapes")
                        Rectangle(double width) {}
                    }
                }
                """));
    }

    @Test
    void migratesNestedSubtypesWithMatchingTypeLevelRoutes() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    @RestEndpoint(operation = Create.class, path = "/shapes")
                    record Circle(double radius) implements Shape {
                        @Create
                        Circle(double radius, String label) {}
                    }
                    @RestEndpoint(operation = Create.class, path = "/shapes")
                    record Rectangle(double width) implements Shape {
                        @Create
                        Rectangle(double width, String label) {}
                    }
                }
                """, """
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    @RestEndpoint(operation = Create.class, path = "/shapes")
                    record Circle(double radius) implements Shape {
                        @Create
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-create")
                        Circle(double radius, String label) {}
                    }
                    @RestEndpoint(operation = Create.class, path = "/shapes")
                    record Rectangle(double width) implements Shape {
                        @Create
                        @be.appify.prefab.core.annotations.operation.RequestGroup("legacy-create")
                        Rectangle(double width, String label) {}
                    }
                }
                """));
    }

    @Test
    void doesNotGroupOperationsOnDifferentRoutes() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(double radius) implements Shape {
                        @Create
                        @RestEndpoint(operation = Create.class, path = "/circle")
                        Circle(double radius) {}
                    }
                    record Rectangle(double width) implements Shape {
                        @Create
                        @RestEndpoint(operation = Create.class, path = "/rectangle")
                        Rectangle(double width) {}
                    }
                }
                """));
    }

    @Test
    void doesNotTreatLongerInterfaceNamesAsRootSubtypes() {
        rewriteRun(java("""
                package example;
                import be.appify.prefab.core.annotations.operation.Create;
                interface MyShape {}
                interface Shape {
                    record Circle(double radius) implements Shape {
                        @Create Circle(double radius, String label) {}
                    }
                    record Unrelated(double width) implements MyShape {
                        @Create Unrelated(double width, String label) {}
                    }
                }
                """));
    }

    @Test
    void doesNotTreatSameNamedForeignInterfaceAsRoot() {
        rewriteRun(
                java("""
                        package other;
                        public interface Shape {}
                        """),
                java("""
                        package example;
                        import be.appify.prefab.core.annotations.operation.Create;
                        interface Shape {
                            record Circle(double radius) implements Shape {
                                @Create Circle(double radius, String label) {}
                            }
                            record Unrelated(double width) implements other.Shape {
                                @Create Unrelated(double width, String label) {}
                            }
                        }
                        """));
    }
}
