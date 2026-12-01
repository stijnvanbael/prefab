package be.appify.prefab.thymeleaf.fixture;

import static be.appify.prefab.core.annotations.rest.Filter.Operator.EQUAL;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.FULL_TEXT;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.GREATER_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.LESS_THAN_OR_EQUAL;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Delete;
import be.appify.prefab.core.annotations.rest.Download;
import be.appify.prefab.core.annotations.rest.Filter;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Security;
import be.appify.prefab.core.annotations.rest.SortOrder;
import be.appify.prefab.core.annotations.rest.Update;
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
@Delete(security = @Security(enabled = false))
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

    @Update(security = @Security(enabled = false))
    public Product rename(@NotBlank @Size(max = 80) String name, @NotBlank String brand) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }

    @Update(path = "/price", security = @Security(role = "PRICE_EDITOR"))
    public Product reprice(@NotNull @Positive BigDecimal price) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }

    @Update(path = "/clear-note", security = @Security(enabled = false))
    public Product clearNote() {
        return new Product(id, version, name, brand, category, price, image, null);
    }

    @Update(path = "/image", security = @Security(enabled = false))
    public Product changeImage(@NotNull @ContentType({"image/png", "image/jpeg"}) @FileSize(max = 1024) Binary image) {
        return new Product(id, version, name, brand, category, price, image, internalNote);
    }
}
