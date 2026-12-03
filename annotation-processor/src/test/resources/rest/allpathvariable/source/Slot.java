package rest.allpathvariable;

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
public record Slot(
        @Id String id,
        @Version long version,
        String day,
        String hour) {

    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Create.class, path = "/{day}/{hour}")
    @Create
    public Slot(@ServiceKey String day, @ServiceKey String hour) {
        this(UUID.randomUUID().toString(), 0L, day, hour);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Update.class, path = "/{day}/{hour}")
    @Update
    public Slot reschedule(@ServiceKey String day, @ServiceKey String hour) {
        return new Slot(id, version, day, hour);
    }
}
