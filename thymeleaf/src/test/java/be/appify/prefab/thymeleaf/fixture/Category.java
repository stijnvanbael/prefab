package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById(security = @Security(enabled = false))
@GetList(sorted = @SortOrder(property = "name"), security = @Security(enabled = false))
public record Category(
        @Id Reference<Category> id,
        @Version long version,
        @NotBlank String name
) {
    @Create(security = @Security(enabled = false))
    public Category(@NotBlank String name) {
        this(Reference.create(), 0L, name);
    }
}
