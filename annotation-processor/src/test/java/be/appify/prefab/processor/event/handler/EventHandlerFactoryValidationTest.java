package be.appify.prefab.processor.event.handler;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import javax.tools.JavaFileObject;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class EventHandlerFactoryValidationTest {
    @ParameterizedTest
    @CsvSource({"false, false", "false, true", "true, false", "true, true"})
    void missingStaticReportsTheFactoryFixOnTheSourceMethod(boolean optional, boolean platformEvent) {
        var user = JavaFileObjects.forSourceString("factory.User", userSource(optional, false));
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(user, eventSource(platformEvent));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorCount(1);
        assertThat(compilation).hadErrorContaining(
                        "[@EventHandler] createFrom: an event-driven factory on aggregate User must be static. "
                                + "Suggested fix: add 'static' to createFrom to create a new aggregate from the event; "
                                + "to update existing aggregates, use @ByReference or @Multicast on the instance handler.")
                .inFile(user)
                .onLine(16);
    }

    @ParameterizedTest
    @CsvSource({"false, false", "false, true", "true, false", "true, true"})
    void staticFactoriesStillGenerateTheServiceMethod(boolean optional, boolean platformEvent) {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("factory.User", userSource(optional, true)),
                        eventSource(platformEvent));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("factory.application.UserService")
                .contentsAsUtf8String().contains("User.createFrom(event)");
    }

    private static String userSource(boolean optional, boolean isStatic) {
        return """
                package factory;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.EventHandler;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.service.Reference;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                import java.util.Optional;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public record User(@Id Reference<User> id, long version) {
                    @EventHandler public %s%s createFrom(UserEvent event) {
                        return %s;
                    }
                }
                """.formatted(isStatic ? "static " : "", optional ? "Optional<User>" : "User",
                optional ? "Optional.of(new User(event.userId(), 0))" : "new User(event.userId(), 0)");
    }

    private static JavaFileObject eventSource(boolean platformEvent) {
        return JavaFileObjects.forSourceString("factory.UserEvent", """
                package factory;
                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.service.Reference;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                %s
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                public record UserEvent(Reference<User> userId) {}
                """.formatted(platformEvent ? "@Event(topic = \"users\", platform = Event.Platform.KAFKA)" : ""));
    }
}
