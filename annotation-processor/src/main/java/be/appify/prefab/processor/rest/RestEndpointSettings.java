package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.annotations.operation.Update;
import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.Optional;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.type.MirroredTypeException;

/** Resolves optional REST-specific overrides without adding transport metadata to the shared operation model. */
public final class RestEndpointSettings {
    private RestEndpointSettings() {
    }

    /**
     * Resolves the REST defaults for an operation kind and applies its optional override.
     *
     * @param source the element that declares the operation
     * @param operation the operation annotation type
     * @return the configured settings, applying REST defaults when an override is absent
     */
    public static Settings resolve(Element source, Class<? extends Annotation> operation) {
        var defaults = defaultsFor(operation);
        return resolve(source, operation, defaults.method(), defaults.path());
    }

    /**
     * Resolves the endpoint settings for one operation.
     *
     * @param source the element that declares the operation
     * @param operation the operation annotation type
     * @param defaultMethod the REST frontend's method for the operation kind
     * @param defaultPath the REST frontend's path for the operation kind
     * @return the configured settings, applying defaults when an override is absent
     */
    public static Settings resolve(
            Element source,
            Class<? extends Annotation> operation,
            String defaultMethod,
            String defaultPath
    ) {
        var override = findOverride(source, operation);
        if (override.isEmpty() && source.getKind() != ElementKind.CLASS
                && source.getKind() != ElementKind.INTERFACE
                && source.getKind() != ElementKind.ENUM
                && source.getKind() != ElementKind.RECORD) {
            override = findOverride(source.getEnclosingElement(), operation);
        }
        return override.map(endpoint -> new Settings(
                        endpoint.method().isBlank() ? defaultMethod : endpoint.method(),
                        endpoint.path().isBlank() ? defaultPath : endpoint.path()))
                .orElseGet(() -> new Settings(defaultMethod, defaultPath));
    }

    private static Optional<RestEndpoint> findOverride(Element source, Class<? extends Annotation> operation) {
        return Arrays.stream(source.getAnnotationsByType(RestEndpoint.class))
                .filter(endpoint -> operation.getCanonicalName().equals(operationType(endpoint)))
                .findFirst();
    }

    private static String operationType(RestEndpoint endpoint) {
        try {
            return endpoint.operation().getCanonicalName();
        } catch (MirroredTypeException exception) {
            return exception.getTypeMirror().toString();
        }
    }

    private static Settings defaultsFor(Class<? extends Annotation> operation) {
        if (operation == Create.class) {
            return new Settings("POST", "");
        }
        if (operation == Update.class) {
            return new Settings("PUT", "");
        }
        if (operation == Delete.class) {
            return new Settings("DELETE", "/{id}");
        }
        if (operation == GetById.class) {
            return new Settings("GET", "/{id}");
        }
        if (operation == GetList.class) {
            return new Settings("GET", "");
        }
        if (operation == Streaming.class) {
            return new Settings("GET", "/stream");
        }
        if (operation == Autocomplete.class || operation == Download.class) {
            return new Settings("GET", "");
        }
        throw new IllegalArgumentException("No REST endpoint defaults are defined for " + operation.getName());
    }

    /** The REST method and path after applying the operation defaults. */
    public record Settings(String method, String path) {
    }
}
