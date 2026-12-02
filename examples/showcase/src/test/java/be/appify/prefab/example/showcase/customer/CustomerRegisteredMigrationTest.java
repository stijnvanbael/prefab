package be.appify.prefab.example.showcase.customer;

import be.appify.prefab.core.service.Reference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Event versioning: a message published as version 1 of {@link CustomerRegistered} is migrated to version 2. The
 * migration is plain Java, so the test needs no broker and runs unchanged on every variant.
 */
class CustomerRegisteredMigrationTest {

    @Test
    void migration_givenFullName_splitsAtTheLastSpace() {
        var old = new CustomerRegisteredV1(Reference.fromId("c-1"), "Ada King Lovelace");

        var migrated = new CustomerRegisteredMigration().migrate(old);

        assertThat(migrated).isEqualTo(new CustomerRegistered(Reference.fromId("c-1"), "Ada King", "Lovelace"));
    }

    @Test
    void migration_givenSingleName_leavesTheLastNameEmpty() {
        var migrated = new CustomerRegisteredMigration().migrate(new CustomerRegisteredV1(Reference.fromId("c-1"), "Madonna"));

        assertThat(migrated).isEqualTo(new CustomerRegistered(Reference.fromId("c-1"), "Madonna", ""));
    }
}
