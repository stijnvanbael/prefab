package be.appify.prefab.example.showcase.customer;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/**
 * An item on the personal wishlist of a shopper. Only its owner, and an administrator, can see or change it: another
 * shopper's item answers {@code 404}, in lists, counts, suggestions and by id.
 *
 * @param id       unique reference of the item
 * @param version  optimistic locking version
 * @param shopper  owner of the item, set from the authenticated user and never part of a request
 * @param product  name of the wished product, offered as suggestion to its owner only
 * @param quantity number of items wished
 */
@Aggregate
@GetById
@GetList(sorted = @SortOrder(property = "product"))
public record WishlistItem(
        @Id Reference<WishlistItem> id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") @Size(max = 100) String shopper,
        @NotBlank @Size(max = 100) @Filter @Autocomplete String product,
        @Min(1) int quantity
) {
    /**
     * Adds an item to the wishlist of the authenticated shopper.
     *
     * @param product  name of the wished product
     * @param quantity number of items wished
     */
    @Create
    public WishlistItem(@NotBlank @Size(max = 100) String product, @Min(1) int quantity) {
        this(Reference.create(), 0L, null, product, quantity);
    }

    /**
     * Changes the number of items wished.
     *
     * @param quantity the new number of items
     * @return the updated item
     */
    @Update
    public WishlistItem changeQuantity(@Min(1) int quantity) {
        return new WishlistItem(id, version, shopper, product, quantity);
    }

    /** Removes the item from the wishlist. */
    @Delete
    public void remove() {
    }
}
