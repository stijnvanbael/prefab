package be.appify.prefab.spike.frontend;

import com.palantir.javapoet.ClassName;
import java.util.Optional;

/**
 * One operation of an aggregate as a frontend sees it: the generated service method it delegates to and its
 * frontend-neutral traits. Protocol bindings such as HTTP method and path are deliberately absent.
 */
public sealed interface AggregateOperation {

    /**
     * The name of the generated service method that implements the operation.
     *
     * @return the service method name
     */
    String serviceMethod();

    /**
     * The operation's access rule, exposure and frontend selection.
     *
     * @return the traits
     */
    OperationTraits traits();

    /**
     * A default description for documentation and tool listings.
     *
     * @param aggregate the aggregate's simple name
     * @return the description
     */
    String describe(String aggregate);

    /**
     * Creates an aggregate; the service returns its id.
     *
     * @param request the generated request record, absent for a parameterless constructor
     * @param traits  the operation traits
     */
    record Create(Optional<ClassName> request, OperationTraits traits) implements AggregateOperation {
        @Override
        public String serviceMethod() {
            return "create";
        }

        @Override
        public String describe(String aggregate) {
            return "Create a " + aggregate;
        }
    }

    /**
     * Applies a command to an existing aggregate; the service returns it, or empty when absent.
     *
     * @param serviceMethod the command method name
     * @param request       the generated request record, absent for a parameterless command
     * @param traits        the operation traits
     */
    record Update(String serviceMethod, Optional<ClassName> request, OperationTraits traits)
            implements AggregateOperation {
        @Override
        public String describe(String aggregate) {
            return "Apply %s to a %s".formatted(serviceMethod, aggregate);
        }
    }

    /**
     * Looks up an aggregate by id; the service returns it, or empty when absent.
     *
     * @param traits the operation traits
     */
    record GetById(OperationTraits traits) implements AggregateOperation {
        @Override
        public String serviceMethod() {
            return "getById";
        }

        @Override
        public String describe(String aggregate) {
            return "Get a %s by id".formatted(aggregate);
        }
    }

    /**
     * Lists aggregates with filters, sorting and paging through the generated query object, so that the default sort
     * of {@code @GetList(sorted)} is applied by the service rather than by a frontend.
     *
     * @param query  the generated {@code <Aggregate>Query} type
     * @param traits the operation traits
     */
    record GetList(ClassName query, OperationTraits traits) implements AggregateOperation {
        @Override
        public String serviceMethod() {
            return "getList";
        }

        @Override
        public String describe(String aggregate) {
            return "List %s records".formatted(aggregate);
        }
    }

    /**
     * Deletes an aggregate by id.
     *
     * @param traits the operation traits
     */
    record Delete(OperationTraits traits) implements AggregateOperation {
        @Override
        public String serviceMethod() {
            return "delete";
        }

        @Override
        public String describe(String aggregate) {
            return "Delete a " + aggregate;
        }
    }
}
