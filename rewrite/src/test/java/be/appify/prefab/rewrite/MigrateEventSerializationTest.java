package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateEventSerializationTest implements RewriteTest {
    /** The `@Event` annotation as the previous release declares it. */
    private static final String EVENT = """
            package be.appify.prefab.core.annotations;
            public @interface Event {
                Serialization serialization() default Serialization.JSON;
                Class<?> format() default Void.class;
                String topic() default "";
                enum Serialization { JSON, AVRO }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateEventSerialization())
                .parser(JavaParser.fromJavaVersion().dependsOn(EVENT));
    }

    @Test
    void replacesJsonSerializationWithTheJsonFormat() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.Event;

                @Event(topic = "orders", serialization = Event.Serialization.JSON)
                record OrderPlaced(String id) {}
                """, """
                package com.example;

                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.core.format.JsonFormat;

                @Event(topic = "orders", format = JsonFormat.class)
                record OrderPlaced(String id) {}
                """));
    }

    @Test
    void replacesAvroSerializationAndRemovesTheStaticImport() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.core.annotations.Event.Serialization;

                @Event(serialization = Serialization.AVRO)
                record OrderShipped(String id) {}
                """, """
                package com.example;

                import be.appify.prefab.avro.format.AvroFormat;
                import be.appify.prefab.core.annotations.Event;

                @Event(format = AvroFormat.class)
                record OrderShipped(String id) {}
                """));
    }

    @Test
    void leavesEventsWithoutTheDeprecatedAttributeUntouched() {
        rewriteRun(java("""
                package com.example;

                import be.appify.prefab.core.annotations.Event;

                @Event(topic = "orders")
                record OrderCancelled(String id) {}
                """));
    }
}
