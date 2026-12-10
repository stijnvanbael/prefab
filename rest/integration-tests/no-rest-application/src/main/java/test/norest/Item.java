package test.norest;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Item(@Id String id, @Version Long version, @Size(max = 100) String name) {
    @Create
    public Item(@Doc("Item name") @Example("persisted") String name) {
        this(UUID.randomUUID().toString(), null, name);
    }
}
