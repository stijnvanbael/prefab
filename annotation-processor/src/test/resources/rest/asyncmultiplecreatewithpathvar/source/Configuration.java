package rest.asyncmultiplecreatewithpathvar;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;

@Aggregate
@AsyncCommit
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Configuration(
        @Id Reference<Configuration> id,
        String configurationId,
        String remark,
        String status
) {
    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Create.class, path = "/configurations/{configurationId}/disable")
    @Create
    public static void disable(String configurationId, String remark) {
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Create.class, path = "/configurations/{configurationId}/enable")
    @Create
    public static void enable(String configurationId, String remark) {
    }
}
