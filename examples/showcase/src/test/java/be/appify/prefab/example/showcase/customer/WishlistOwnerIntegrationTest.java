package be.appify.prefab.example.showcase.customer;

import be.appify.prefab.example.showcase.customer.application.CreateWishlistItemRequest;
import be.appify.prefab.test.IntegrationTest;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code @Owner}: a record belongs to the shopper that created it. Another shopper cannot read, list, count, suggest,
 * change or delete it, and learns nothing about its existence; an administrator can reach every record.
 */
@IntegrationTest
class WishlistOwnerIntegrationTest {

    @Autowired
    WishlistItemClient wishlist;

    @Autowired
    MockMvc mockMvc;

    @Test
    void create_setsTheOwnerFromTheAuthenticatedUser() throws Exception {
        var alice = wishlist.as(user("alice"));

        var id = alice.createWishlistItem("Espresso machine", 1);

        assertThat(alice.getWishlistItemById(id).shopper()).isEqualTo("alice");
    }

    @Test
    void createRequest_hasNoOwner() {
        assertThat(Arrays.stream(CreateWishlistItemRequest.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactlyInAnyOrder("product", "quantity");
    }

    @Test
    void getById_givenAnotherShoppersItem_answersNotFound() throws Exception {
        var id = wishlist.as(user("alice")).createWishlistItem("Burr grinder", 1);

        assertThatThrownBy(() -> wishlist.as(user("bob")).getWishlistItemById(id))
                .hasMessageContaining("was:<404>");
    }

    @Test
    void getById_givenAnItemThatDoesNotExist_answersTheSameAsAnotherShoppersItem() throws Exception {
        var existing = wishlist.as(user("alice")).createWishlistItem("Kettle", 1);

        mockMvc.perform(get("/wishlist-items/{id}", existing).with(user("bob")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/wishlist-items/{id}", "missing").with(user("bob")))
                .andExpect(status().isNotFound());
    }

    @Test
    void list_returnsOnlyTheOwnItemsAndCountsOnlyThose() throws Exception {
        var alice = wishlist.as(user("alice"));
        var bob = wishlist.as(user("bob"));
        alice.createWishlistItem("Teapot", 1);
        alice.createWishlistItem("Tea strainer", 2);
        alice.createWishlistItem("Tea caddy", 3);
        bob.createWishlistItem("Mug", 1);

        var firstPage = alice.findWishlistItems(PageRequest.of(0, 2), null);
        var secondPage = alice.findWishlistItems(PageRequest.of(1, 2), null);

        assertThat(firstPage.content()).extracting("shopper").containsOnly("alice");
        assertThat(firstPage.page().totalElements()).isEqualTo(3);
        assertThat(secondPage.content()).hasSize(1);
        assertThat(bob.findWishlistItems(PageRequest.of(0, 10), null).page().totalElements()).isEqualTo(1);
    }

    @Test
    void list_givenAFilter_isStillRestrictedToTheOwnItems() throws Exception {
        wishlist.as(user("alice")).createWishlistItem("Teapot", 1);
        wishlist.as(user("bob")).createWishlistItem("Teapot", 1);

        var items = wishlist.as(user("alice")).findWishlistItems(PageRequest.of(0, 10), "Teapot");

        assertThat(items.content()).extracting("shopper").containsExactly("alice");
        assertThat(items.page().totalElements()).isEqualTo(1);
    }

    @Test
    void autocomplete_suggestsOnlyTheOwnItems() throws Exception {
        wishlist.as(user("alice")).createWishlistItem("Cocoa powder", 1);
        wishlist.as(user("bob")).createWishlistItem("Coconut milk", 1);

        assertThat(wishlist.as(user("alice")).autocompleteByProduct("co")).containsExactly("Cocoa powder");
        assertThat(wishlist.as(user("bob")).autocompleteByProduct("co")).containsExactly("Coconut milk");
    }

    @Test
    void update_givenAnotherShoppersItem_answersNotFoundAndLeavesItUnchanged() throws Exception {
        var alice = wishlist.as(user("alice"));
        var id = alice.createWishlistItem("Whisk", 1);

        assertThatThrownBy(() -> wishlist.as(user("bob")).changeQuantity(id, 9)).hasMessageContaining("was:<404>");

        assertThat(alice.getWishlistItemById(id).quantity()).isEqualTo(1);
    }

    @Test
    void update_givenTheOwnItem_keepsTheOwner() throws Exception {
        var alice = wishlist.as(user("alice"));
        var id = alice.createWishlistItem("Whisk", 1);

        alice.changeQuantity(id, 4);

        var item = alice.getWishlistItemById(id);
        assertThat(item.quantity()).isEqualTo(4);
        assertThat(item.shopper()).isEqualTo("alice");
    }

    @Test
    void delete_givenAnotherShoppersItem_answersNotFoundAndKeepsIt() throws Exception {
        var alice = wishlist.as(user("alice"));
        var id = alice.createWishlistItem("Ladle", 1);

        assertThatThrownBy(() -> wishlist.as(user("bob")).deleteWishlistItem(id)).hasMessageContaining("was:<404>");

        assertThat(alice.getWishlistItemById(id).product()).isEqualTo("Ladle");
    }

    @Test
    void administrator_canReachEveryShoppersItems() throws Exception {
        var admin = wishlist.as(user("admin").roles("ADMIN"));
        var id = wishlist.as(user("alice")).createWishlistItem("Spatula", 1);
        wishlist.as(user("bob")).createWishlistItem("Peeler", 1);

        assertThat(admin.getWishlistItemById(id).shopper()).isEqualTo("alice");
        assertThat(admin.findWishlistItems(PageRequest.of(0, 10), null).page().totalElements()).isEqualTo(2);
        assertThat(admin.autocompleteByProduct("")).containsExactlyInAnyOrder("Spatula", "Peeler");

        admin.changeQuantity(id, 5);
        admin.deleteWishlistItem(id);
        assertThatThrownBy(() -> wishlist.as(user("alice")).getWishlistItemById(id)).hasMessageContaining("was:<404>");
    }

    @Test
    void administrator_createsItemsOwnedByTheAdministrator() throws Exception {
        var admin = wishlist.as(user("admin").roles("ADMIN"));

        var id = admin.createWishlistItem("Apron", 1);

        assertThat(admin.getWishlistItemById(id).shopper()).isEqualTo("admin");
        assertThatThrownBy(() -> wishlist.as(user("alice")).getWishlistItemById(id)).hasMessageContaining("was:<404>");
    }

    @Test
    void anonymousUser_isNotAuthenticated() throws Exception {
        mockMvc.perform(get("/wishlist-items")).andExpect(status().isUnauthorized());
    }
}
