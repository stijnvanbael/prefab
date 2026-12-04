package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.api.PrefabInternal;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.lang.model.element.ExecutableElement;

/** Resolves service keys from frontend-neutral operation declarations. */
@PrefabInternal
public final class ServiceKeys {
    private ServiceKeys() {
    }

    /**
     * Returns explicitly declared key names in parameter order, including an upsert lookup key.
     *
     * @param operation the operation declaration
     * @return the declared service key names
     */
    public static Set<String> names(ExecutableElement operation) {
        var binding = operation.getAnnotation(CreateOrUpdate.class);
        var names = new LinkedHashSet<String>();
        operation.getParameters().stream()
                .filter(parameter -> parameter.getAnnotation(ServiceKey.class) != null
                        || binding != null && parameter.getSimpleName().contentEquals(binding.lookupKey()))
                .map(parameter -> parameter.getSimpleName().toString())
                .forEach(names::add);
        return names;
    }

    /**
     * Checks names used internally by generated service methods.
     *
     * @param name a proposed service-key name
     * @return whether the name is reserved
     */
    public static boolean isReserved(String name) {
        return name.equals("aggregate") || name.equals("request");
    }
}
