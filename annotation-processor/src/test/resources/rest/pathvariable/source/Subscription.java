package rest.pathvariable;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.annotations.operation.Update;
import java.util.UUID;

import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Subscription(
        @Id String id,
        @Version long version,
        String plan,
        String email) {

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Create.class, path = "/{plan}")
    @Create
    public Subscription(@ServiceKey String plan, String email) {
        this(UUID.randomUUID().toString(), 0L, plan, email);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Update.class, path = "/{section}")
    @Update
    public Subscription updateSection(@ServiceKey String section, String email) {
        return new Subscription(id, version, plan, email);
    }
}
