package be.appify.prefab.thymeleaf.fixture;

import static be.appify.prefab.core.annotations.operation.Filter.Operator.EQUAL;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.FULL_TEXT;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.GREATER_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.LESS_THAN_OR_EQUAL;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById(security = @Security(role = "CATALOG_READER"))
@GetList(sorted = @SortOrder(property = "name"), security = @Security(role = "CATALOG_READER"))
@Delete(security = @Security(publicAccess = true))
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotBlank @Filter(operator = FULL_TEXT, parameter = "query") String name,
        @NotBlank @Filter(operator = EQUAL) String brand,
        @NotNull @Filter(operator = EQUAL) Reference<Category> category,
        @NotNull @Filter(operator = GREATER_THAN_OR_EQUAL) @Filter(operator = LESS_THAN_OR_EQUAL) BigDecimal price,
        @Nullable @Download Binary image,
        @Omit String internalNote
) {
    @Create(security = @Security(role = "CATALOG_WRITER"))
    public Product(
            @NotBlank @Doc("The name shown in the catalog") String name,
            @NotBlank String brand,
            @NotNull Reference<Category> category,
            @NotNull BigDecimal price
    ) {
        this(Reference.create(), 0L, name, brand, category, price, null, null);
    }

    @Update(security = @Security(publicAccess = true))
    public Product rename(@NotBlank @Size(max = 80) String name, @NotBlank String brand) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, path = "/price")
    @Update(security = @Security(role = "PRICE_EDITOR"))
    public Product reprice(@NotNull @Positive BigDecimal price) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, path = "/clear-note")
    @Update(security = @Security(publicAccess = true))
    public Product clearNote() {
        return new Product(id, version, name, brand, category, price, image, null);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, path = "/image")
    @Update(security = @Security(publicAccess = true))
    public Product changeImage(@NotNull @ContentType({"image/png", "image/jpeg"}) @FileSize(max = 1024) Binary image) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }
}
