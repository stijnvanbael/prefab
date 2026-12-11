package rest.security.legacypublic;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Security;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById(security = @Security(enabled = false))
public record LegacyDocument(
        @Id String id,
        @Version long version,
        String title
) {
    @Create
    public LegacyDocument(String title) {
        this(UUID.randomUUID().toString(), 0L, title);
    }
}
