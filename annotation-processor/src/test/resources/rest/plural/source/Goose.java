package rest.plural;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;

import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate(plural = "Geese")
@GetList
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Goose(
        @Id String id,
        @Version long version,
        @Filter String name
) {
    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Create.class, method = "PUT", path = "/{id}")
    @Create
    @CreateOrUpdate(update = "rename", lookupKey = "id")
    public Goose(String id, String name) {
        this(id, 0L, name);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Update.class, method = "PUT")
    @Update
    public Goose rename(String name) {
        return new Goose(id, version, name);
    }
}
