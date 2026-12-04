package com.example.shop.catalog;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.core.annotations.DbRename;
import be.appify.prefab.core.annotations.Text;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.audit.AuditInfo;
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

import static be.appify.prefab.core.annotations.operation.Filter.Operator.EQUAL;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.FULL_TEXT;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.GREATER_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.operation.Filter.Operator.LESS_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.operation.Filter.Weight.A;

/**
 * A product in the shop catalog.
 *
 * <p>{@code GET /products} lists products by name unless the request sorts otherwise, and filters them on a
 * full-text {@code query} over name and description, on manufacturer and category (equality) and on a price range.</p>
 *
 * @param id          unique reference of the product
 * @param version     optimistic locking version, incremented on every update
 * @param name        display name; weighs most in the full-text search
 * @param description optional long description, stored as unbounded text
 * @param manufacturer name of the manufacturer, offered as type-ahead suggestion through
 *                    {@code GET /products/manufacturer/autocomplete}; stored in the column that held the brand
 * @param category    the category the product belongs to
 * @param price       unit price
 * @param image       optional product image, served by {@code GET /products/{id}/image}
 * @param audit       when and by whom the product was created and last modified, maintained by Prefab
 */
@Aggregate
@GetById
@GetList(sorted = @SortOrder(property = "name"))
@Delete(security = @Security(authority = "ROLE_ADMIN"))
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotBlank @Size(max = 255)
        @Filter(operator = FULL_TEXT, parameter = "query", weight = A) String name,
        @Nullable @Text
        @Filter(operator = FULL_TEXT, parameter = "query") String description,
        @NotBlank @Size(max = 100) @DbRename("brand")
        @Filter(operator = EQUAL) @Autocomplete String manufacturer,
        @NotNull @Filter(operator = EQUAL) Reference<Category> category,
        @NotNull @Positive
        @Filter(operator = GREATER_THAN_OR_EQUAL)
        @Filter(operator = LESS_THAN_OR_EQUAL) BigDecimal price,
        @Nullable @Download Binary image,
        AuditInfo audit
) {
    /** Longest accepted description. The column is unbounded ({@code @Text}); the API sets the limit. */
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    /** Largest accepted product image: 1 MB. */
    public static final int MAX_IMAGE_SIZE = 1024 * 1024;

    /**
     * Adds a new product to the catalog, without an image.
     *
     * @param name        display name
     * @param description optional long description
     * @param manufacturer name of the manufacturer
     * @param category    the category the product belongs to
     * @param price       unit price
     */
    @Create(security = @Security(role = "ADMIN"))
    public Product(
            @NotBlank @Size(max = 255) String name,
            @Nullable @Size(max = MAX_DESCRIPTION_LENGTH) String description,
            @NotBlank @Size(max = 100) String manufacturer,
            @NotNull Reference<Category> category,
            @NotNull @Positive BigDecimal price
    ) {
        this(Reference.create(), 0L, name, description, manufacturer, category, price, null, new AuditInfo());
    }

    /**
     * Changes the name and description of the product.
     *
     * @param name        new display name
     * @param description new long description
     * @return the updated product
     */
    @Update(security = @Security(role = "ADMIN"))
    public Product describe(
            @NotBlank @Size(max = 255) String name,
            @Nullable @Size(max = MAX_DESCRIPTION_LENGTH) String description
    ) {
        return new Product(id, version, name, description, manufacturer, category, price, image, audit);
    }

    /**
     * Changes the unit price.
     *
     * @param price new unit price
     * @return the updated product
     */
    @Update(security = @Security(role = "ADMIN"))
    @RestEndpoint(operation = Update.class, path = "/price")
    public Product reprice(@NotNull @Positive BigDecimal price) {
        return new Product(id, version, name, description, manufacturer, category, price, image, audit);
    }

    /**
     * Replaces the product image.
     *
     * @param image a PNG or JPEG image of at most {@link #MAX_IMAGE_SIZE} bytes
     * @return the updated product
     */
    @Update(security = @Security(role = "ADMIN"))
    @RestEndpoint(operation = Update.class, path = "/image")
    public Product changeImage(
            @NotNull @ContentType({"image/png", "image/jpeg"}) @FileSize(max = MAX_IMAGE_SIZE) Binary image
    ) {
        return new Product(id, version, name, description, manufacturer, category, price, image, audit);
    }

    /**
     * The manufacturer under its old name, for clients written before the rename.
     *
     * @return the manufacturer
     * @deprecated read {@code manufacturer} instead
     */
    @Computed
    @Deprecated
    public String brand() {
        return manufacturer;
    }
}
