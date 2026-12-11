package owner.inupdate;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Product(
        @Id String id,
        @Version long version,
        @Owner String createdBy,
        String name) {

    @Create
    public Product(String name) {
        this(UUID.randomUUID().toString(), 0L, null, name);
    }

    @Update
    public Product transfer(String createdBy) {
        return new Product(id, version, createdBy, name);
    }
}
