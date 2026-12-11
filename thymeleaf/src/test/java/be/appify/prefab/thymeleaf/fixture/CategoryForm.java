package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.ViewOf;
import be.appify.prefab.thymeleaf.fixture.application.CreateCategoryRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A create form of its own for a category: the view decides what a person fills in. */
@ViewOf(Category.class)
@Create(security = @Security(publicAccess = true))
public record CategoryForm(@NotBlank @Size(max = 40) String name) {

    /**
     * Maps the form to the request of the aggregate.
     *
     * @return the request
     */
    public CreateCategoryRequest toRequest() {
        return new CreateCategoryRequest(name);
    }
}
