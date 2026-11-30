package be.appify.prefab.example.showcase.customer;

import be.appify.prefab.example.showcase.customer.application.CustomerRepository;
import be.appify.prefab.example.showcase.customer.infrastructure.http.CustomerResponse;
import be.appify.prefab.test.IntegrationTest;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code @Omit}: the internal note is stored and updatable, but it is never part of a response. */
@IntegrationTest
class CustomerInternalNoteIntegrationTest {

    @Autowired
    CustomerClient customers;

    @Autowired
    CustomerRepository repository;

    @Test
    void annotate_givenNote_isStoredButNotReturned() throws Exception {
        var customerId = customers.createCustomer("Grace", "Hopper", "grace@example.com");

        customers.annotate(customerId, "Prefers invoices by post");

        var stored = repository.findById(customerId).orElseThrow();
        assertThat(stored.internalNote()).isEqualTo("Prefers invoices by post");
        assertThat(customers.getCustomerById(customerId).firstName()).isEqualTo("Grace");
    }

    @Test
    void response_hasNoInternalNote() {
        assertThat(Arrays.stream(CustomerResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .contains("email")
                .doesNotContain("internalNote");
    }

    @Test
    void deactivate_keepsInternalNote() throws Exception {
        var customerId = customers.createCustomer("Alan", "Turing", "alan@example.com");
        customers.annotate(customerId, "Left a review");

        customers.deactivate(customerId);

        var stored = repository.findById(customerId).orElseThrow();
        assertThat(stored.active()).isFalse();
        assertThat(stored.internalNote()).isEqualTo("Left a review");
    }
}
