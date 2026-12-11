package owner.putnote;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Note(
        @Id String id,
        @Version long version,
        @Owner String createdBy,
        String title) {

    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
    @Create
    @CreateOrUpdate(update = "update", lookupKey = "id")
    public Note(String id, String title) {
        this(id, 0L, null, title);
    }

    @RestEndpoint(operation = Update.class, method = "PUT")
    @Update
    public Note update(String title) {
        return new Note(id, version, createdBy, title);
    }
}
