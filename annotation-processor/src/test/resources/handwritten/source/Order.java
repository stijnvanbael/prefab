package handwritten.source;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import org.springframework.data.annotation.Id;

@Aggregate
@GetList
@GetById
@Delete
public record Order(@Id String id, String customer) {

    @Create
    public Order(String customer) {
        this(java.util.UUID.randomUUID().toString(), customer);
    }
}
