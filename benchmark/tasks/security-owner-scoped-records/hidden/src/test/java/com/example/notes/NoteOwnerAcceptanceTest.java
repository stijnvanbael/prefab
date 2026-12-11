package com.example.notes;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class NoteOwnerAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    private Api as(String name, String... authorities) {
        var granted = Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList();
        return new Api(mockMvc).with(user(name).authorities(granted));
    }

    private static String newUser() {
        return "user-" + UUID.randomUUID();
    }

    private String note(Api api, String title) throws Exception {
        return api.create("/notes", "{\"title\": \"%s\", \"text\": \"Milk\"}".formatted(title));
    }

    @Test
    void ownerReadsOwnNotes() throws Exception {
        var alice = as(newUser());
        var id = note(alice, "Groceries");

        alice.get("/notes/{id}", id).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Groceries"))
                .andExpect(jsonPath("$.text").value("Milk"));
    }

    @Test
    void titleIsRequired() throws Exception {
        as(newUser()).post("/notes", "{\"text\": \"Milk\"}").andExpect(status().isBadRequest());
    }

    @Test
    void listShowsOnlyOwnNotesAndFilters() throws Exception {
        var alice = as(newUser());
        var bob = as(newUser());
        var groceries = note(alice, "Groceries");
        note(alice, "Chores");
        var bobs = note(bob, "Groceries");

        List<String> all = Api.read(alice.get("/notes").andExpect(status().isOk()), "$.content[*].id");
        List<String> filtered = Api.read(alice.get("/notes?title=Groceries"), "$.content[*].id");

        assertThat(all).hasSize(2).doesNotContain(bobs);
        assertThat(filtered).containsExactly(groceries);
    }

    @Test
    void otherUsersNotesAreNotFound() throws Exception {
        var alice = as(newUser());
        var bob = as(newUser());
        var id = note(alice, "Private");

        bob.get("/notes/{id}", id).andExpect(status().isNotFound());
        bob.put("/notes/{id}", "{\"title\": \"Stolen\", \"text\": \"x\"}", id).andExpect(status().isNotFound());
        bob.delete("/notes/{id}", id).andExpect(status().isNotFound());
        alice.get("/notes/{id}", id).andExpect(jsonPath("$.title").value("Private"));
    }

    @Test
    void ownerChangesAndDeletesOwnNotes() throws Exception {
        var alice = as(newUser());
        var id = note(alice, "Draft");

        alice.put("/notes/{id}", "{\"title\": \"Final\", \"text\": \"Done\"}", id).andExpect(status().isOk());
        alice.get("/notes/{id}", id).andExpect(jsonPath("$.title").value("Final"));
        alice.delete("/notes/{id}", id).andExpect(status().isNoContent());
        alice.get("/notes/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    void adminsManageEveryonesNotes() throws Exception {
        var alice = as(newUser());
        var admin = as(newUser(), "ROLE_ADMIN");
        var id = note(alice, "Alice's");

        admin.get("/notes/{id}", id).andExpect(status().isOk());
        List<String> ids = Api.read(admin.get("/notes").andExpect(status().isOk()), "$.content[*].id");
        assertThat(ids).contains(id);
        admin.delete("/notes/{id}", id).andExpect(status().isNoContent());
    }

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        var id = note(as(newUser()), "Private");

        new Api(mockMvc).get("/notes/{id}", id).andExpect(status().isUnauthorized());
        new Api(mockMvc).get("/notes").andExpect(status().isUnauthorized());
    }
}
