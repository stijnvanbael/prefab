package test.minimal;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Note(@Id Reference<Note> id, @Version long version, @Size(max = 100) String text) {
    @Create
    public Note(String text) {
        this(Reference.create(), 0L, text);
    }
}
