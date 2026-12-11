package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.view.ViewCommands;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Component;

/** Commands on categories that do not go through the aggregate's own operations. */
@Component
public class CategoryEditor implements ViewCommands<Category> {

    /**
     * Renames a category.
     *
     * @param id      the category
     * @param request the new name
     */
    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, path = "/rename")
    @Update(security = @Security(publicAccess = true))
    public void rename(String id, @Valid Rename request) {
    }

    /**
     * Removes a category.
     *
     * @param id the category
     */
    @Delete(security = @Security(publicAccess = true))
    public void remove(String id) {
    }

    /**
     * The new name of a category.
     *
     * @param name the name
     */
    public record Rename(@NotBlank String name) {
    }
}
