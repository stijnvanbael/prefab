package agentcontext.source;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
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

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Update.class, path = "/rename")
    @Update
    public Order rename(String customer) {
        return new Order(id, customer);
    }
}
