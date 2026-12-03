package rest.childscope;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;

@Aggregate
@GetById
@Delete
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Step(
        @Id Reference<Step> id,
        @Parent Reference<Plan> planId,
        String title) {

    @Create
    public Step(Reference<Plan> planId, String title) {
        this(Reference.create(), planId, title);
    }

    @Update
    public Step rename(String title) {
        return new Step(id, planId, title);
    }
}
