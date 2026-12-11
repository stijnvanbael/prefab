package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/** A record that belongs to the user that created it, to check that the screens inherit the owner scoping. */
@Aggregate
@GetById
@GetList
public record Note(
        @Id Reference<Note> id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String author,
        String title
) {
    @Create
    public Note(String title) {
        this(Reference.create(), 0L, null, title);
    }
}
