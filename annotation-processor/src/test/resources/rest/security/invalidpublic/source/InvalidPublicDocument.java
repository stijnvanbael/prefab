package rest.security.invalidpublic;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Security;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record InvalidPublicDocument(
        @Id String id,
        @Version long version,
        String title
) {
    @Create(security = @Security(publicAccess = true, role = "EDITOR"))
    public InvalidPublicDocument(String title) {
        this(UUID.randomUUID().toString(), 0L, title);
    }
}
