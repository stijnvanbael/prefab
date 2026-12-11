package owner.combined;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetList
@GetById
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Ticket(
        @Id String id,
        @Version long version,
        @TenantId String organisationId,
        @Owner String createdBy,
        @Filter String subject,
        @Filter(operator = Filter.Operator.GREATER_THAN) long priority) {

    @Create
    public Ticket(String subject, long priority) {
        this(UUID.randomUUID().toString(), 0L, null, null, subject, priority);
    }
}
