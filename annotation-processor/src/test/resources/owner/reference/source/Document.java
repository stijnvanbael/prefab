package owner.reference;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.service.Reference;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetList
@GetById
public record Document(
        @Id Reference<Document> id,
        @Version long version,
        @Owner Reference<Document> owner,
        String title) {

    @Create
    public Document(String title) {
        this(Reference.create(), 0L, null, title);
    }
}
