package frontend.todo;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import be.appify.prefab.spike.frontend.Frontends;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Frontends({"rest", "tools"})
@GetById(security = @Security(role = "READER"))
@GetList(sorted = @SortOrder(property = "title"))
@Delete(security = @Security(role = "ADMIN"))
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Todo(@Id String id, @Version long version, String title, boolean done) {

    @Create(security = @Security(authority = "ROLE_PLANNER"))
    public Todo(@NotBlank String title) {
        this(UUID.randomUUID().toString(), 0L, title, false);
    }

    @Update(path = "/complete")
    public Todo complete() {
        return new Todo(id, version, title, true);
    }

    @Update(path = "/rename")
    @Frontends("rest")
    public Todo rename(@NotBlank String title) {
        return new Todo(id, version, title, done);
    }

    @Update(path = "/reopen", exposure = Exposure.INTERNAL)
    public Todo reopen() {
        return new Todo(id, version, title, false);
    }
}
