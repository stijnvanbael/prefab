package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.RequestGroup;
import java.util.Optional;
import javax.lang.model.element.ExecutableElement;

/** Resolves frontend-neutral polymorphic request-group declarations. */
public final class RequestGroups {
    private RequestGroups() {
    }

    /**
     * Returns the declared group name, if the operation has one.
     *
     * @param operation the create constructor or update method
     * @return its declared group name
     */
    public static Optional<String> declared(ExecutableElement operation) {
        return Optional.ofNullable(operation.getAnnotation(RequestGroup.class)).map(RequestGroup::value);
    }
}
