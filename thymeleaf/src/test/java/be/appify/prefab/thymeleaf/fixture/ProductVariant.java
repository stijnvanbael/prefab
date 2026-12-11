package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@DisplayField("sku")
@GetById(security = @Security(publicAccess = true))
@GetList(sorted = @SortOrder(property = "sku"), security = @Security(publicAccess = true))
public record ProductVariant(
        @Id Reference<ProductVariant> id,
        @Version long version,
        @Parent @NotNull Reference<Product> product,
        @NotBlank String sku,
        @NotBlank String label
) {
    @Create(security = @Security(publicAccess = true))
    public ProductVariant(@NotNull Reference<Product> product, @NotBlank String sku, @NotBlank String label) {
        this(Reference.create(), 0L, product, sku, label);
    }
}
