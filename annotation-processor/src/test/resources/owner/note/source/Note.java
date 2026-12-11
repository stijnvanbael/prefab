package owner.note;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetList
@GetById
public record Note(
        @Id String id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy,
        @Filter String title,
        String body) {

    @Create
    public Note(String title, String body) {
        this(UUID.randomUUID().toString(), 0L, null, title, body);
    }

    @Update
    public Note update(String title, String body) {
        return new Note(id, version, createdBy, title, body);
    }

    @Delete
    public void delete() {
    }
}
