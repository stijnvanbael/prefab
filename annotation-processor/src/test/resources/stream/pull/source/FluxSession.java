package stream.pull;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Streaming;
import java.util.UUID;

import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import reactor.core.publisher.Flux;

@Aggregate
@GetById
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record FluxSession(
        @Id String id,
        @Version long version,
        String title) {

    public FluxSession(String title) {
        this(UUID.randomUUID().toString(), 0L, title);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Streaming.class, path = "/stream")
    @Streaming(event = "token")
    public Flux<String> streamTokens() {
        return Flux.just("hello", "world");
    }
}
