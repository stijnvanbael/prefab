package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Delete;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Streaming;
import be.appify.prefab.core.annotations.rest.Update;
import be.appify.prefab.processor.frontend.FrontendSelection;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import java.util.List;
import java.util.Locale;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;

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
        if (aggregate.isPolymorphic()) {
            return List.of();
        }
        var basePath = basePath(aggregate);
        return aggregate.operations(operation -> rest.exposes(operation, aggregate.frontends())).stream()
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
                var annotation = create.source().getAnnotation(Create.class);
                yield new Endpoint(annotation.method(), basePath + annotation.path(), "create", operation);
            }
            case Operation.AsyncCreate create -> {
                var annotation = create.source().getAnnotation(Create.class);
                yield new Endpoint(annotation.method(), basePath + annotation.path(),
                        "create via " + create.source().getSimpleName(), operation);
            }
            case Operation.GetList list -> {
                var annotation = list.source().getAnnotation(GetList.class);
                yield new Endpoint(annotation.method(), basePath + annotation.path(), "list", operation);
            }
            case Operation.GetById getById -> {
                var annotation = getById.source().getAnnotation(GetById.class);
                yield new Endpoint(annotation.method(), basePath + annotation.path(), "get by id", operation);
            }
            case Operation.Update update -> updateEndpoint(update.header(), update.command(), operation, basePath);
            case Operation.AsyncUpdate update -> updateEndpoint(update.header(), update.command(), operation, basePath);
            case Operation.Delete delete -> {
                var annotation = delete.source().getAnnotation(Delete.class);
                var description = delete.command().map(command -> "delete via " + command).orElse("delete");
                yield new Endpoint(annotation.method(), basePath + annotation.path(), description, operation);
            }
            case Operation.Download download -> new Endpoint("GET", basePath + "/{id}/" + download.field(),
                    "download " + download.field(), operation);
            case Operation.Streaming streaming -> {
                var annotation = streaming.source().getAnnotation(Streaming.class);
                yield new Endpoint("GET", basePath + "/{id}" + annotation.path(),
                        "stream via " + streaming.method(), operation);
            }
            case Operation.Autocomplete autocomplete -> new Endpoint("GET",
                    basePath + autocompletePath(autocomplete), "autocomplete " + autocomplete.field(), operation);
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
        var annotation = header.source().getAnnotationsByType(Update.class)[0];
        return new Endpoint(annotation.method(), basePath + "/{id}" + annotation.path(),
                "update via " + command, operation);
    }

    private static String autocompletePath(Operation.Autocomplete autocomplete) {
        var configured = autocomplete.source().getAnnotation(be.appify.prefab.core.annotations.rest.Autocomplete.class)
                .path();
        if (configured == null || configured.isBlank()) {
            return "/" + toKebabCase(autocomplete.field()) + "/autocomplete";
        }
        return configured.startsWith("/") ? configured : "/" + configured;
    }
}
