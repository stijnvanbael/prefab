package owner.nullable;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Product(
        @Id String id,
        @Version long version,
        @Owner @Nullable String createdBy,
        String name) {

    public Product(String name) {
        this(UUID.randomUUID().toString(), 0L, null, name);
    }
}
