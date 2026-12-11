package owner.autocomplete;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Contact(
        @Id String id,
        @Version long version,
        @TenantId String organisationId,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy,
        @Autocomplete String name) {

    @Create
    public Contact(String name) {
        this(UUID.randomUUID().toString(), 0L, null, null, name);
    }
}
