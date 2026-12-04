package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.AggregateManifest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;

/** Resolves frontend-neutral polymorphic request-group declarations. */
@PrefabInternal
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

    /**
     * Groups subtype create constructors by shared request, preserving their order.
     *
     * @param creates subtype and constructor pairs
     * @return groups of constructors
     */
    public static Map<String, List<Map.Entry<AggregateManifest, ExecutableElement>>> groupCreates(
            List<Map.Entry<AggregateManifest, ExecutableElement>> creates
    ) {
        return creates.stream().collect(Collectors.groupingBy(
                entry -> declared(entry.getValue())
                        .map(name -> "group:" + name)
                        .orElseGet(() -> "operation:" + entry.getKey().qualifiedName()),
                LinkedHashMap::new,
                Collectors.toList()));
    }

    /**
     * Determines whether a create group needs a shared polymorphic request.
     *
     * @param entries subtype and constructor pairs in a group
     * @return whether the group uses a union
     */
    public static boolean usesCreateUnion(List<Map.Entry<AggregateManifest, ExecutableElement>> entries) {
        return entries.size() >= 2 && entries.stream().anyMatch(entry -> !entry.getValue().getParameters().isEmpty());
    }
}
