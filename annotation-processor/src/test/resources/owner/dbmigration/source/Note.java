package owner.dbmigration;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DbMigration;
import be.appify.prefab.core.annotations.Owner;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@DbMigration
public record Note(
        @Id String id,
        @Version long version,
        @Owner String createdBy,
        String title) {

    public Note(String title) {
        this(UUID.randomUUID().toString(), 0L, null, title);
    }
}
