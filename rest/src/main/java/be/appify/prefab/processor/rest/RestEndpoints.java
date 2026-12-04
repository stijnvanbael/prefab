package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.HttpMethod;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.frontend.FrontendSelection;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.autocomplete.RestAutocomplete;
import java.util.List;
import java.util.Locale;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;

/**
 * Derives the HTTP endpoints the REST frontend exposes for an aggregate, without generating anything: the operations of
 * the {@linkplain AggregateOperations operation model} that REST exposes, each with the HTTP method and path that its
 * annotation declares. These two are the only REST-specific part, which is why they are read here and not in the model.
 *
 * <p>Shared by the agent context file, the hand-written code check and the security conformance tests, so that all
 * three describe the same surface.
 */
public final class RestEndpoints {

    /**
     * One HTTP endpoint exposed for an aggregate.
     *
     * @param method
     *         the HTTP method
     * @param path
     *         the full path, starting with {@code /}
     * @param description
     *         a short description of the operation, such as {@code create} or {@code update via rename}
     * @param operation
     *         the operation the endpoint exposes, which carries the access rule
     */
    public record Endpoint(String method, String path, String description, Operation operation) {

        /**
         * A name for the endpoint that is unique within its kind: the name of the annotated method, or the lower-case
         * HTTP method for endpoints that are declared on the aggregate type or on a constructor.
         *
         * @return the name
         */
        public String name() {
            return operation.source() instanceof ExecutableElement executable
                    && executable.getKind() != ElementKind.CONSTRUCTOR
                    ? executable.getSimpleName().toString()
                    : method.toLowerCase(Locale.ROOT);
        }
    }

    private RestEndpoints() {
    }

    /**
     * Lists the endpoints the REST frontend exposes for an aggregate, in model order.
     *
     * @param aggregate
     *         the operations of the aggregate
     * @param rest
     *         the REST selection rule, from {@code Frontends.selection(Frontend.REST)}
     * @return the endpoints; empty when REST exposes none, and for polymorphic aggregates, whose endpoints are
     *         described by their base path
     */
    public static List<Endpoint> of(AggregateOperations aggregate, FrontendSelection rest) {
        return of(new ExposedOperations(aggregate,
                aggregate.operations(operation -> rest.exposes(operation, aggregate.frontends()))));
    }

    /**
     * Lists endpoints for an aggregate using the operations already selected for REST.
     *
     * @param exposed the aggregate and its selected REST operations
     * @return endpoints in model order, or empty for polymorphic aggregates
     */
    public static List<Endpoint> of(ExposedOperations exposed) {
        var aggregate = exposed.aggregate();
        if (aggregate.isPolymorphic()) {
            return List.of();
        }
        var basePath = basePath(aggregate);
        return exposed.operations().stream()
                .map(operation -> endpoint(operation, basePath))
                .toList();
    }

    /**
     * Returns the base path of an aggregate's endpoints.
     *
     * @param aggregate
     *         the operations of the aggregate
     * @return the path, starting with {@code /}, including the path of the parent of a child aggregate
     */
    public static String basePath(AggregateOperations aggregate) {
        return "/" + ControllerUtil.pathOf(aggregate);
    }

    private static Endpoint endpoint(Operation operation, String basePath) {
        return switch (operation) {
            case Operation.Create create -> {
                var route = RestEndpointSettings.resolve(
                        create.source(), Create.class, HttpMethod.POST, "");
                yield new Endpoint(route.method(), basePath + route.path(), "create", operation);
            }
            case Operation.AsyncCreate create -> {
                var route = RestEndpointSettings.resolve(
                        create.source(), Create.class, HttpMethod.POST, "");
                yield new Endpoint(route.method(), basePath + route.path(),
                        "create via " + create.source().getSimpleName(), operation);
            }
            case Operation.GetList list -> {
                var route = RestEndpointSettings.resolve(list.source(), GetList.class, HttpMethod.GET, "");
                yield new Endpoint(route.method(), basePath + route.path(), "list", operation);
            }
            case Operation.GetById getById -> {
                var route = RestEndpointSettings.resolve(
                        getById.source(), GetById.class, HttpMethod.GET, "/{id}");
                yield new Endpoint(route.method(), basePath + route.path(), "get by id", operation);
            }
            case Operation.Update update -> updateEndpoint(update.header(), update.command(), operation, basePath);
            case Operation.AsyncUpdate update -> updateEndpoint(update.header(), update.command(), operation, basePath);
            case Operation.Delete delete -> {
                var route = RestEndpointSettings.resolve(
                        delete.source(), Delete.class, HttpMethod.DELETE, "/{id}");
                var description = delete.command().map(command -> "delete via " + command).orElse("delete");
                yield new Endpoint(route.method(), basePath + route.path(), description, operation);
            }
            case Operation.Download download -> {
                var defaultPath = "/{id}/" + download.field();
                var route = RestEndpointSettings.resolve(download.source(), Download.class, HttpMethod.GET, defaultPath);
                yield new Endpoint(route.method(), basePath + route.path(),
                        "download " + download.field(), operation);
            }
            case Operation.Streaming streaming -> {
                var route = RestEndpointSettings.resolve(
                        streaming.source(), Streaming.class, HttpMethod.GET, "/stream");
                yield new Endpoint(route.method(), basePath + "/{id}" + route.path(),
                        "stream via " + streaming.method(), operation);
            }
            case Operation.Autocomplete autocomplete -> {
                var route = RestAutocomplete.endpoint(autocomplete.source(), autocomplete.field());
                yield new Endpoint(route.method(), basePath + route.path(),
                        "autocomplete " + autocomplete.field(), operation);
            }
            case Operation.ViewQuery ignored -> throw new IllegalArgumentException(
                    "View operations do not belong to an aggregate");
            case Operation.ViewCommand ignored -> throw new IllegalArgumentException(
                    "View operations do not belong to an aggregate");
        };
    }

    private static Endpoint updateEndpoint(
            Operation.Header header,
            String command,
            Operation operation,
            String basePath
    ) {
        var route = RestEndpointSettings.resolve(header.source(), Update.class, HttpMethod.PUT, "");
        return new Endpoint(route.method(), basePath + "/{id}" + route.path(),
                "update via " + command, operation);
    }

}
