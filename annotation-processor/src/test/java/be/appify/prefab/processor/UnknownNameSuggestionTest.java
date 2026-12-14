package be.appify.prefab.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

/** An annotation that names something that does not exist points at the intended name, or lists the valid ones. */
class UnknownNameSuggestionTest {
    private static final String IMPORTS = """
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.ByReference;
            import be.appify.prefab.core.annotations.EventHandler;
            import be.appify.prefab.core.annotations.Generate;
            import be.appify.prefab.core.annotations.Multicast;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.Filter;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.GetList;
            import be.appify.prefab.core.annotations.operation.SortOrder;
            import be.appify.prefab.core.annotations.operation.Streaming;
            import be.appify.prefab.core.service.Reference;
            import be.appify.prefab.processor.assertion.AssertionPlugin;
            import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
            import be.appify.prefab.processor.mother.MotherPlugin;
            import org.springframework.data.annotation.Id;
            import org.springframework.data.annotation.Version;
            """;
    private static final String PLUGINS = """
            @Generate(plugin = MotherPlugin.class, enabled = false)
            @Generate(plugin = AssertionPlugin.class, enabled = false)
            @Generate(plugin = DbMigrationPlugin.class, enabled = false)
            """;

    @Test
    void sortedSuggestsTheClosestProperty() {
        var result = compile("test.sort.Note", aggregate("test.sort", """
                @GetList(sorted = @SortOrder(property = "titel"))
                """, "public record Note(@Id String id, @Version long version, String title, String author) {"
                + " @Create public Note(String title, String author) { this(\"id\", 0L, title, author); } }"));

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@GetList] sorted: unknown property 'titel' on Note. "
                + "Did you mean 'title'?");
    }

    @Test
    void sortedListsTheValidPropertiesWhenNoneIsClose() {
        var result = compile("test.sort.Note", aggregate("test.sort", """
                @GetList(sorted = @SortOrder(property = "priority"))
                """, "public record Note(@Id String id, @Version long version, String title) {"
                + " @Create public Note(String title) { this(\"id\", 0L, title); } }"));

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("[@GetList] sorted: unknown property 'priority' on Note. "
                + "Valid names: 'id', 'version', 'title'.");
    }

    @Test
    void multicastSuggestsTheClosestEventProperty() {
        var result = compileMulticast("chanel", "Channel channel, String content");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("Cannot find property 'chanel' on event MessageSent. "
                + "Did you mean 'channel'?");
    }

    @Test
    void multicastListsTheEventPropertiesWhenNoneIsClose() {
        var result = compileMulticast("recipient", "Channel channel, String content");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("Cannot find property 'recipient' on event MessageSent. "
                + "Valid names: 'channel', 'content'.");
    }

    @Test
    void streamingSuggestsTheClosestTerminalField() {
        var result = compileStreaming("finsihed");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("terminal field \"finsihed\" does not exist on event type TokenEvent. "
                + "Did you mean 'finished'?");
    }

    @Test
    void streamingListsTheEventFieldsWhenNoneIsClose() {
        var result = compileStreaming("done");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("terminal field \"done\" does not exist on event type TokenEvent. "
                + "Valid names: 'sessionId', 'token', 'finished'.");
    }

    @Test
    void fullTextLanguageSuggestsTheClosestConfiguration() {
        var result = compile("test.lang.Manual", aggregate("test.lang", "@GetList",
                "public record Manual(@Id String id, @Version long version,"
                        + " @Filter(operator = Filter.Operator.FULL_TEXT, language = \"englsh\") String title) {"
                        + " @Create public Manual(String title) { this(\"id\", 0L, title); } }"));

        assertThat(result).failed();
        assertThat(result).hadErrorContaining("unknown full-text language 'englsh'. Did you mean 'english'?");
    }

    private static Compilation compileMulticast(String parameter, String eventComponents) {
        var event = "package test.multicast; " + IMPORTS + PLUGINS
                + "public record MessageSent(" + eventComponents + ") {}";
        var channel = "package test.multicast; " + IMPORTS + "@Aggregate " + PLUGINS + """
                public record Channel(@Id Reference<Channel> id, @Version long version, int messageCount) {
                    @EventHandler
                    @Multicast(queryMethod = "findByChannel", parameters = "%s")
                    public Channel onMessageSent(MessageSent event) { return this; }
                }
                """.formatted(parameter);
        return javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.multicast.MessageSent", event),
                JavaFileObjects.forSourceString("test.multicast.Channel", channel));
    }

    private static Compilation compileStreaming(String terminal) {
        var event = "package test.streaming; " + IMPORTS + PLUGINS
                + "public record TokenEvent(String sessionId, String token, boolean finished) {}";
        var session = "package test.streaming; " + IMPORTS + "@Aggregate @GetById " + PLUGINS + """
                public record Session(@Id String id, @Version long version, String title) {
                    @EventHandler
                    @ByReference(property = "sessionId")
                    @be.appify.prefab.core.annotations.rest.RestEndpoint(
                            operation = Streaming.class, method = "POST", path = "/tokens")
                    @Streaming(event = "token", terminal = "%s")
                    public Session onToken(TokenEvent event) { return this; }
                }
                """.formatted(terminal);
        return javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.streaming.TokenEvent", event),
                JavaFileObjects.forSourceString("test.streaming.Session", session));
    }

    private static String aggregate(String packageName, String operations, String declaration) {
        return "package " + packageName + "; " + IMPORTS + "@Aggregate " + operations + PLUGINS + declaration;
    }

    private static Compilation compile(String name, String source) {
        return javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString(name, source));
    }
}
