package rest.asynccreatewithparent;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;

@Aggregate
@AsyncCommit
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Task(
        @Id Reference<Task> id,
        @Parent Reference<Project> project,
        @NotNull String title
) {
    private static final EventPublisher<TaskCreated> CREATED = EventPublisher.bind(TaskCreated.class);

    @Create
    public static void create(Reference<Project> project, @NotNull String title) {
        CREATED.publish(new TaskCreated(Reference.create(), project, title));
    }

    @Event(topic = "tasks")
    public record TaskCreated(Reference<Task> id, Reference<Project> project, String title) {
    }
}
