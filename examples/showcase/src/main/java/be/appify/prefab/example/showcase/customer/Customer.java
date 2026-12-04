package be.appify.prefab.example.showcase.customer;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/**
 * A customer of the shop. Registering and deactivating a customer publish events that other aggregates react to.
 *
 * @param id        unique reference of the customer
 * @param version   optimistic locking version
 * @param firstName first name
 * @param lastName  last name
 * @param email     contact address
 * @param active    whether the customer can still place orders
 * @param internalNote note of the shop staff about the customer; stored, but never returned to clients
 */
@Aggregate
@GetById
@GetList
public record Customer(
        @Id Reference<Customer> id,
        @Version long version,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        boolean active,
        @Omit String internalNote
) {
    private static final EventPublisher<CustomerRegistered> REGISTERED = EventPublisher.bind(CustomerRegistered.class);
    private static final EventPublisher<CustomerDeactivated> DEACTIVATED = EventPublisher.bind(CustomerDeactivated.class);

    /**
     * Registers a new customer and publishes {@link CustomerRegistered}.
     *
     * @param firstName first name
     * @param lastName  last name
     * @param email     contact address
     */
    @Create
    public Customer(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 255) String email
    ) {
        this(Reference.create(), 0L, firstName, lastName, email, true, "");
        REGISTERED.publish(new CustomerRegistered(id, firstName, lastName));
    }

    /**
     * Closes the account of the customer and publishes {@link CustomerDeactivated}.
     *
     * @return the deactivated customer
     */
    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, method = "POST", path = "/deactivation")
    @Update
    public Customer deactivate() {
        if (!active) {
            return this;
        }
        DEACTIVATED.publish(new CustomerDeactivated(id));
        return new Customer(id, version, firstName, lastName, email, false, internalNote);
    }

    /**
     * Records a note about the customer for the shop staff. The note is not part of any response.
     *
     * @param note the note, replacing the previous one
     * @return the customer with the note
     */
    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, method = "PUT", path = "/internal-note")
    @Update
    public Customer annotate(@NotNull @Size(max = 500) String note) {
        return new Customer(id, version, firstName, lastName, email, active, note);
    }
}
