package stream.push;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.ByReference;
import be.appify.prefab.core.annotations.EventHandler;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.GetById;
import java.util.UUID;

import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record ChatSession(
        @Id String id,
        @Version long version,
        String title) {

    public ChatSession(String title) {
        this(UUID.randomUUID().toString(), 0L, title);
    }

    @EventHandler
    public static ChatSession onCreate(ChatSession event) {
        return event;
    }

    @EventHandler
    @ByReference(property = "sessionId")
    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = be.appify.prefab.core.annotations.operation.Streaming.class, method = "POST", path = "/tokens")
    @be.appify.prefab.core.annotations.operation.Streaming(event = "token", terminal = "done")
    public ChatSession onTokenEmitted(TokenEmitted event) {
        return new ChatSession(id, version, title);
    }
}
