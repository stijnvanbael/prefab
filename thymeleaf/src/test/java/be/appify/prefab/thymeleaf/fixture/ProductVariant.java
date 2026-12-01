package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Parent;
import be.appify.prefab.core.annotations.rest.Security;
import be.appify.prefab.core.annotations.rest.SortOrder;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@DisplayField("sku")
@GetById(security = @Security(enabled = false))
@GetList(sorted = @SortOrder(property = "sku"), security = @Security(enabled = false))
public record ProductVariant(
        @Id Reference<ProductVariant> id,
        @Version long version,
        @Parent @NotNull Reference<Product> product,
        @NotBlank String sku,
        @NotBlank String label
) {
    @Create(security = @Security(enabled = false))
    public ProductVariant(@NotNull Reference<Product> product, @NotBlank String sku, @NotBlank String label) {
        this(Reference.create(), 0L, product, sku, label);
    }
}
